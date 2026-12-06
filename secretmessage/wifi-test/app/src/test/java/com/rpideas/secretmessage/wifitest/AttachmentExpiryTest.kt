package com.rpideas.secretmessage.wifitest

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AttachmentExpiryTest {
    @get:Rule val temp = TemporaryFolder()
    private val key = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")
    private val pin = "aaaaaaaaaaaaaaaa " + "a".repeat(64)
    private val peer = VerifiedAttachmentChannel.Handle(1, "aaaaaaaaaaaaaaaa", "a".repeat(64))
    private val bytes = byteArrayOf(1, 2, 3, 4)
    private fun offer(id: String = "a".repeat(32), lifetime: Long = 10_080L) =
        AttachmentSignalCodec.Frame.Offer(id, "note.m4a", "audio/mp4", bytes.size.toLong(),
            MessageDigest.getInstance("SHA-256").digest(bytes), true, durable = true, lifetimeSeconds = lifetime)

    @Test fun expiryUsesTheOriginalCompletionTimeAndLeavesOnlyAuthenticatedReceipt() {
        for ((index, lifetime) in listOf(10_080L, 86_400L, 604_800L).withIndex()) {
            val root = temp.newFolder("root-$index")
            val offer = offer(lifetime = lifetime)
            val first = EncryptedAttachmentCheckpoint(root, { key }, peer, offer, nowMillis = { 1_000L })
            first.openAppender().use { it.write(bytes) }
            assertTrue(first.markComplete())
            assertFalse(first.expireIfDue(1_000L + lifetime * 1_000L - 1))
            assertArrayEquals(bytes, EncryptedAttachmentCheckpoint.openCompleted(root, { key }, pin, offer,
                1_000L + lifetime * 1_000L - 1).use { it.readBytes() })
            // A retry does not reset the clock by rewriting the completion marker.
            val retry = EncryptedAttachmentCheckpoint(root, { key }, peer.copy(generation = 2), offer,
                nowMillis = { 999_999L })
            assertTrue(retry.markComplete())
            assertTrue(retry.expireIfDue(1_000L + lifetime * 1_000L))
            assertFalse(File(root, "${offer.id}/data").exists())
            assertTrue(retry.isTombstoned())
            assertTrue(retry.isComplete())
            assertTrue(EncryptedAttachmentCheckpoint.completed(root, { key }, pin, 1_000L + lifetime * 1_000L).isEmpty())
            assertThrows(IOException::class.java) {
                EncryptedAttachmentCheckpoint.openCompleted(root, { key }, pin, offer, 1_000L + lifetime * 1_000L)
            }
            val reopened = EncryptedAttachmentCheckpoint(root, { key }, peer.copy(generation = 3), offer)
            assertTrue(reopened.isTombstoned())
            assertThrows(IOException::class.java) { reopened.openPrefix() }
            assertThrows(IllegalStateException::class.java) { reopened.openAppender() }
        }
    }

    @Test fun sweepExpiresAllPeersWithoutTouchingActiveOrPartialReceives() {
        val root = temp.newFolder()
        val other = peer.copy(peerId = "bbbbbbbbbbbbbbbb", peerKey = "b".repeat(64))
        val firstOffer = offer("1".repeat(32), 10_080L)
        val secondOffer = offer("2".repeat(32), 86_400L)
        val partialOffer = offer("3".repeat(32), 10_080L)
        val first = EncryptedAttachmentCheckpoint(root, { key }, peer, firstOffer, nowMillis = { 0L })
        first.openAppender().use { it.write(bytes) }; assertTrue(first.markComplete())
        val second = EncryptedAttachmentCheckpoint(root, { key }, other, secondOffer, nowMillis = { 0L })
        second.openAppender().use { it.write(bytes) }; assertTrue(second.markComplete())
        val partial = EncryptedAttachmentCheckpoint(root, { key }, peer, partialOffer, nowMillis = { 0L })
        val appender = partial.openAppender()
        try {
            appender.write(bytes, 0, 2)
            assertEquals(1, EncryptedAttachmentCheckpoint.sweepExpired(root, { key }, 10_080_000L))
            assertFalse(File(root, "${firstOffer.id}/data").exists())
            assertTrue(File(root, "${secondOffer.id}/data").exists())
            assertTrue(File(root, "${partialOffer.id}/data").exists())
            assertEquals(1, EncryptedAttachmentCheckpoint.sweepExpired(root, { key }, 86_400_000L))
            assertTrue(File(root, "${partialOffer.id}/data").exists())
        } finally { appender.close() }
    }

    @Test fun corruptItemDoesNotStopAnotherPeersExpiry() {
        val root = temp.newFolder()
        val brokenOffer = offer("1".repeat(32))
        val goodOffer = offer("2".repeat(32))
        for (item in listOf(brokenOffer, goodOffer)) {
            val checkpoint = EncryptedAttachmentCheckpoint(root, { key }, peer, item, nowMillis = { 0L })
            checkpoint.openAppender().use { it.write(bytes) }
            assertTrue(checkpoint.markComplete())
        }
        val receipt = File(root, "${brokenOffer.id}/receipt")
        receipt.writeBytes(receipt.readBytes().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() })
        assertThrows(IOException::class.java) { EncryptedAttachmentCheckpoint.sweepExpired(root, { key }, 10_080_000L) }
        assertTrue(File(root, "${brokenOffer.id}/data").exists())
        assertFalse(File(root, "${goodOffer.id}/data").exists())
        assertTrue(File(root, "${goodOffer.id}/expired").exists())
    }

    @Test fun partialAndCorruptDataAreNeverTurnedIntoSuccessfulExpiryReceipts() {
        val root = temp.newFolder()
        val offer = offer()
        val partial = EncryptedAttachmentCheckpoint(root, { key }, peer, offer, nowMillis = { 0L })
        partial.openAppender().use { it.write(bytes, 0, 2) }
        assertFalse(partial.expireIfDue(Long.MAX_VALUE))
        assertFalse(partial.isTombstoned())
        partial.openAppender().use { it.write(bytes, 2, 2) }
        assertTrue(partial.markComplete())
        val data = File(root, "${offer.id}/data")
        val damaged = data.readBytes().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
        data.writeBytes(damaged)
        assertThrows(IOException::class.java) { partial.expireIfDue(Long.MAX_VALUE) }
        assertTrue(data.exists())
        assertFalse(File(root, "${offer.id}/expired").exists())
    }

    @Test fun expiredTombstoneIsPeerBoundAndCrashCleanupDoesNotTouchOtherItems() {
        val root = temp.newFolder()
        val offer = offer()
        val checkpoint = EncryptedAttachmentCheckpoint(root, { key }, peer, offer, maxCheckpoints = 1, nowMillis = { 0L })
        checkpoint.openAppender().use { it.write(bytes) }
        assertTrue(checkpoint.markComplete()); assertTrue(checkpoint.expireIfDue(10_080_000L))
        val stale = File(root, "${offer.id}/data")
        stale.writeBytes(byteArrayOf(9, 8)) // crash immediately after committing the marker
        assertThrows(IOException::class.java) {
            EncryptedAttachmentCheckpoint(root, { key }, peer.copy(peerKey = "b".repeat(64)), offer)
        }
        assertTrue(stale.exists())
        assertTrue(EncryptedAttachmentCheckpoint(root, { key }, peer, offer).isTombstoned())
        assertFalse(stale.exists())
        val next = EncryptedAttachmentCheckpoint(root, { key }, peer, offer("b".repeat(32)), maxCheckpoints = 1)
        assertEquals(0L, next.offset()) // tombstones do not consume the active-transfer count
    }
}
