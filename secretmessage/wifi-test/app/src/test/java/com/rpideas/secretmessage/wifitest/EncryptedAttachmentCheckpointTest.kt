package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.security.MessageDigest
import javax.crypto.spec.SecretKeySpec

class EncryptedAttachmentCheckpointTest {
    @get:Rule val temp = TemporaryFolder()
    private val key = SecretKeySpec(ByteArray(32) { (it + 8).toByte() }, "AES")
    private val peer = VerifiedAttachmentChannel.Handle(1, "0123456789abcdef", "a".repeat(64))
    private val bytes = ByteArray(16 * 1024 + 21) { (it * 7).toByte() }
    private val offer = AttachmentSignalCodec.Frame.Offer(
        "0123456789abcdef0123456789abcdef", "private.txt", "text/plain", bytes.size.toLong(),
        MessageDigest.getInstance("SHA-256").digest(bytes), false,
    )
    private fun open(handle: VerifiedAttachmentChannel.Handle = peer, sent: AttachmentSignalCodec.Frame.Offer = offer) =
        EncryptedAttachmentCheckpoint(temp.root, { key }, handle, sent)

    @Test fun durablePrefixSurvivesNewSessionAndCanBeAppended() {
        val first = open()
        first.openAppender().use { it.write(bytes, 0, 16 * 1024) }
        assertEquals(16 * 1024L, first.offset())
        val reopened = open(peer.copy(generation = 2))
        assertEquals(16 * 1024L, reopened.offset())
        assertArrayEquals(bytes.copyOf(16 * 1024), reopened.openPrefix().use { it.readBytes() })
        reopened.openAppender().use { it.write(bytes, 16 * 1024, 21) }
        assertEquals(bytes.size.toLong(), reopened.offset())
        assertArrayEquals(bytes, open().openPrefix().use { it.readBytes() })
    }

    @Test fun interruptedTrailingRecordIsDiscardedWithoutLosingDurablePrefix() {
        val first = open()
        first.openAppender().use { it.write(bytes, 0, 100) }
        val file = temp.root.resolve(offer.id).resolve("data")
        val previousLength = file.length()
        file.appendBytes(byteArrayOf(0, 0, 0, 20, 1, 2, 3))
        val reopened = open()
        assertEquals(100L, reopened.offset())
        assertEquals(previousLength, file.length())
        assertArrayEquals(bytes.copyOf(100), reopened.openPrefix().use { it.readBytes() })
    }

    @Test fun alteredChunkOrMetadataIsNeverSilentlyAccepted() {
        val first = open()
        first.openAppender().use { it.write(bytes, 0, 100) }
        val file = temp.root.resolve(offer.id).resolve("data")
        val encrypted = file.readBytes()
        encrypted[encrypted.lastIndex] = (encrypted.last().toInt() xor 1).toByte()
        file.writeBytes(encrypted)
        assertThrows(IOException::class.java) { open() }
        assertTrue(file.exists())
    }

    @Test fun checkpointCannotBeReusedForAnotherKeyPeerOrOffer() {
        open()
        assertThrows(IOException::class.java) { open(peer.copy(peerKey = "b".repeat(64))) }
        assertThrows(IOException::class.java) { open(peer.copy(peerId = "fedcba9876543210")) }
        assertThrows(IOException::class.java) { open(sent = offer.copy(size = offer.size - 1)) }
    }

    @Test fun outputIsBoundedAndDoesNotRevealPlaintext() {
        val checkpoint = open()
        checkpoint.openAppender().use { output ->
            assertThrows(IOException::class.java) { output.write(ByteArray(16 * 1024 + 1)) }
            output.write(bytes, 0, 100)
            assertFalse(checkpoint.delete())
        }
        val folder = temp.root.resolve(offer.id)
        assertFalse(folder.resolve("meta").readBytes().toString(Charsets.ISO_8859_1).contains("private.txt"))
        assertFalse(folder.resolve("data").readBytes().toString(Charsets.ISO_8859_1).contains(bytes.copyOf(30).toString(Charsets.ISO_8859_1)))
        assertTrue(checkpoint.delete())
    }
    @Test fun quotaAndCountLimitsNeverDiscardAnExistingCheckpoint() {
        val first = EncryptedAttachmentCheckpoint(temp.root, { key }, peer, offer, maxStoredBytes = 1024, maxCheckpoints = 1)
        first.openAppender().use { it.write(bytes, 0, 100) }
        assertThrows(IOException::class.java) {
            EncryptedAttachmentCheckpoint(temp.root, { key }, peer, offer.copy(id = "f".repeat(32)),
                maxStoredBytes = 1024, maxCheckpoints = 1)
        }
        first.openAppender().use { output ->
            assertThrows(IOException::class.java) { output.write(bytes, 0, 1024) }
        }
        assertEquals(100L, open().offset())
        assertArrayEquals(bytes.copyOf(100), open().openPrefix().use { it.readBytes() })
    }

    @Test fun staleConcurrentAppenderCannotWriteOverAnotherSession() {
        val first = open()
        val stale = open(peer.copy(generation = 2))
        first.openAppender().use { it.write(bytes, 0, 100) }
        stale.openAppender().use { output ->
            assertThrows(IOException::class.java) { output.write(bytes, 0, 100) }
        }
        assertEquals(100L, open().offset())
    }
    @Test fun completionMarkerSurvivesLostReceiptButNotCorruption() {
        val checkpoint = open()
        assertFalse(checkpoint.markComplete())
        checkpoint.openAppender().use { out ->
            out.write(bytes, 0, 16 * 1024)
            out.write(bytes, 16 * 1024, 21)
        }
        assertTrue(checkpoint.markComplete())
        assertTrue(open(peer.copy(generation = 2)).isComplete())
        val marker = temp.root.resolve(offer.id).resolve("receipt")
        val altered = marker.readBytes()
        altered[altered.lastIndex] = (altered.last().toInt() xor 1).toByte()
        marker.writeBytes(altered)
        assertThrows(IOException::class.java) { open().isComplete() }
    }

    @Test fun incorrectFullContentsCannotGetCompletionMarker() {
        val checkpoint = open()
        val wrong = bytes.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() }
        checkpoint.openAppender().use { out ->
            out.write(wrong, 0, 16 * 1024)
            out.write(wrong, 16 * 1024, 21)
        }
        assertFalse(checkpoint.markComplete())
        assertFalse(checkpoint.isComplete())
    }
    @Test fun staleInstanceCannotOpenOrDeleteAnotherSessionsLiveCheckpoint() {
        val older = open()
        val newer = open(peer.copy(generation = 2))
        newer.openAppender().use { output ->
            assertThrows(IllegalStateException::class.java) { older.openAppender() }
            assertFalse(older.delete())
            assertFalse(older.markComplete())
            assertThrows(IOException::class.java) { older.isComplete() }
            output.write(bytes, 0, 100)
        }
        assertEquals(100L, open().offset())
        assertTrue(older.delete())
    }
    @Test fun markerCannotBeCommittedWhileAnotherSessionHasTheAppender() {
        val older = open()
        older.openAppender().use { output ->
            output.write(bytes, 0, 16 * 1024)
            output.write(bytes, 16 * 1024, 21)
        }
        val newer = open(peer.copy(generation = 2))
        newer.openAppender().use {
            assertFalse(older.markComplete())
            assertThrows(IOException::class.java) { older.isComplete() }
        }
        assertTrue(older.markComplete())
        assertTrue(newer.isComplete())
    }
    @Test fun completedInboxCanBeRediscoveredAndStreamedForTheSameFullPin() {
        val pin = peer.peerId + " " + peer.peerKey
        assertTrue(EncryptedAttachmentCheckpoint.completed(temp.root, { key }, pin).isEmpty())
        val partial = open()
        partial.openAppender().use { it.write(bytes, 0, 100) }
        assertTrue(EncryptedAttachmentCheckpoint.completed(temp.root, { key }, pin).isEmpty())
        assertThrows(IOException::class.java) {
            EncryptedAttachmentCheckpoint.openCompleted(temp.root, { key }, pin, offer)
        }
        partial.openAppender().use { it.write(bytes, 100, bytes.size - 100) }
        assertTrue(partial.markComplete())
        val list = EncryptedAttachmentCheckpoint.completed(temp.root, { key }, pin)
        assertEquals(listOf(offer.id), list.map { it.id })
        assertArrayEquals(bytes, EncryptedAttachmentCheckpoint.openCompleted(temp.root, { key }, pin, list.single()).use { it.readBytes() })
        assertTrue(EncryptedAttachmentCheckpoint.completed(temp.root, { key }, peer.peerId + " " + "b".repeat(64)).isEmpty())
        assertTrue(EncryptedAttachmentCheckpoint.completed(temp.root, { key }, "fedcba9876543210 " + peer.peerKey).isEmpty())
        assertThrows(IOException::class.java) {
            EncryptedAttachmentCheckpoint.openCompleted(temp.root, { key }, peer.peerId + " " + "b".repeat(64), offer)
        }
        val changed = offer.copy(name = "different.txt")
        assertThrows(IOException::class.java) {
            EncryptedAttachmentCheckpoint.openCompleted(temp.root, { key }, pin, changed)
        }
        list.single().sha256[0] = (list.single().sha256[0].toInt() xor 1).toByte()
        assertArrayEquals(offer.sha256, EncryptedAttachmentCheckpoint.completed(temp.root, { key }, pin).single().sha256)
        assertTrue(open().isComplete())
    }

    @Test fun completedInboxFailsClosedOnCorruptionAndDoesNotCreateOnRead() {
        val pin = peer.peerId + " " + peer.peerKey
        val missing = temp.root.resolve("missing")
        assertThrows(IOException::class.java) {
            EncryptedAttachmentCheckpoint.openCompleted(missing, { key }, pin, offer)
        }
        assertFalse(missing.exists())
        val checkpoint = open()
        checkpoint.openAppender().use { output ->
            output.write(bytes, 0, 16 * 1024)
            output.write(bytes, 16 * 1024, bytes.size - 16 * 1024)
        }
        assertTrue(checkpoint.markComplete())
        checkpoint.openAppender().use {
            assertTrue(EncryptedAttachmentCheckpoint.completed(temp.root, { key }, pin).isEmpty())
        }
        assertEquals(1, EncryptedAttachmentCheckpoint.completed(temp.root, { key }, pin).size)
        val stored = temp.root.resolve(offer.id).resolve("data")
        val ciphertext = stored.readBytes()
        ciphertext[ciphertext.lastIndex] = (ciphertext.last().toInt() xor 1).toByte()
        stored.writeBytes(ciphertext)
        assertThrows(IOException::class.java) { EncryptedAttachmentCheckpoint.completed(temp.root, { key }, pin) }
        assertThrows(IOException::class.java) { EncryptedAttachmentCheckpoint.openCompleted(temp.root, { key }, pin, offer) }
        assertArrayEquals(ciphertext, stored.readBytes())
    }
    @Test fun completedInboxRejectsTamperedMarkerOrWrongStorageKey() {
        val pin = peer.peerId + " " + peer.peerKey
        val checkpoint = open()
        checkpoint.openAppender().use { output ->
            output.write(bytes, 0, 16 * 1024)
            output.write(bytes, 16 * 1024, bytes.size - 16 * 1024)
        }
        assertTrue(checkpoint.markComplete())
        val wrongKey = SecretKeySpec(ByteArray(32) { 42 }, "AES")
        assertThrows(IOException::class.java) { EncryptedAttachmentCheckpoint.completed(temp.root, { wrongKey }, pin) }
        val marker = temp.root.resolve(offer.id).resolve("receipt")
        val sealed = marker.readBytes()
        sealed[sealed.lastIndex] = (sealed.last().toInt() xor 1).toByte()
        marker.writeBytes(sealed)
        assertThrows(IOException::class.java) { EncryptedAttachmentCheckpoint.completed(temp.root, { key }, pin) }
        assertTrue(marker.exists())
        assertTrue(temp.root.resolve(offer.id).resolve("data").exists())
    }
}
