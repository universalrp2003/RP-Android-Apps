package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.IOException
import javax.crypto.spec.SecretKeySpec

class EncryptedAttachmentOutboxTest {
    @get:Rule val temp = TemporaryFolder()
    private val secret = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")
    private val alice = "0123456789abcdef " + "a".repeat(64)
    private val bob = "abcdef0123456789 " + "b".repeat(64)
    private fun outbox(quota: Long = 1024 * 1024, items: Int = 32) =
        EncryptedAttachmentOutbox(temp.root, { secret }, maxStoredBytes = quota, maxItems = items, now = { 42L })
    private val payload = ByteArray(16 * 1024 * 2 + 37) { (it * 23).toByte() }

    @Test fun receiptRetainsEncryptedSentCopyForItsLifetimeAndNeverPurgesWaiting() {
        var clock = 1_000L
        val store = EncryptedAttachmentOutbox(temp.root, { secret }, now = { clock })
        val sent = store.enqueue(alice, "sent.bin", "application/octet-stream", false, payload.inputStream(), 10_080L)
        val pending = store.enqueue(alice, "pending.bin", "application/octet-stream", false, byteArrayOf(8).inputStream())
        assertThrows(IllegalArgumentException::class.java) { store.markDelivered(bob, sent.offer.id) }
        assertEquals(2, store.list(alice).size)
        assertTrue(store.markDelivered(alice, sent.offer.id))
        assertTrue(store.markDelivered(alice, sent.offer.id))
        val reopened = EncryptedAttachmentOutbox(temp.root, { secret }, now = { clock })
        assertEquals(listOf(pending.offer.id), reopened.list(alice).map { it.offer.id })
        assertEquals(listOf(sent.offer.id), reopened.sent(alice).map { it.offer.id })
        assertTrue(reopened.sent(bob).isEmpty())
        assertArrayEquals(payload, reopened.open(alice, sent.offer.id).use { it.readBytes() })
        clock += 10_080_000L
        assertTrue(reopened.sent(alice).isEmpty())
        assertThrows(IOException::class.java) { reopened.open(alice, sent.offer.id) }
        assertEquals(1, reopened.sweepSent(clock))
        assertEquals(listOf(pending.offer.id), reopened.list(alice).map { it.offer.id })
    }

    @Test fun corruptedDeliveryMarkerNeverSilentlyRetiresTheQueue() {
        val store = outbox()
        val item = store.enqueue(alice, "f.bin", "application/octet-stream", false, payload.inputStream())
        assertTrue(store.markDelivered(alice, item.offer.id))
        val marker = temp.root.resolve(item.offer.id).resolve("delivered")
        val bytes = marker.readBytes(); bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte(); marker.writeBytes(bytes)
        assertThrows(IOException::class.java) { store.list(alice) }
        assertThrows(IOException::class.java) { store.sweepSent(Long.MAX_VALUE) }
        assertTrue(temp.root.resolve(item.offer.id).exists())
    }

    @Test fun lifetimeIsPinnedInTheEncryptedWaitingSnapshot() {
        val directory = temp.newFolder()
        val store = EncryptedAttachmentOutbox(directory, { secret })
        val item = store.enqueue(alice, "note.bin", "application/octet-stream", false,
            byteArrayOf(1).inputStream(), lifetimeSeconds = 604_800L)
        assertTrue(item.offer.durable)
        assertEquals(604_800L, EncryptedAttachmentOutbox(directory, { secret }).list(alice).single().offer.lifetimeSeconds)
        assertThrows(IllegalArgumentException::class.java) {
            store.enqueue(alice, "bad.bin", "application/octet-stream", false, byteArrayOf(1).inputStream(), 60L)
        }
        assertEquals(1, store.list(alice).size)
    }

    @Test fun snapshotSurvivesReopeningAndIsBoundToItsPeer() {
        val store = outbox()
        val item = store.enqueue(alice, "private-name.txt", "text/plain", false, ByteArrayInputStream(payload))
        val reopened = outbox()
        assertEquals(item.offer.id, reopened.list(alice).single().offer.id)
        assertTrue(reopened.list(bob).isEmpty())
        assertArrayEquals(payload, reopened.open(alice, item.offer.id).use { it.readBytes() })
        assertThrows(IllegalArgumentException::class.java) { reopened.open(bob, item.offer.id) }
        assertThrows(IllegalArgumentException::class.java) { reopened.delete(bob, item.offer.id) }
        assertTrue(reopened.delete(alice, item.offer.id))
        assertTrue(reopened.list(alice).isEmpty())
    }

    @Test fun deleteDeliveredNeverCancelsAWaitingItem() {
        val store = outbox()
        val item = store.enqueue(alice, "f.bin", "application/octet-stream", false, byteArrayOf(1).inputStream())
        assertFalse(store.deleteDelivered(alice, item.offer.id))
        assertEquals(1, store.allForPeer(alice).size)
        assertTrue(store.markDelivered(alice, item.offer.id))
        assertTrue(store.deleteDelivered(alice, item.offer.id))
        assertTrue(store.allForPeer(alice).isEmpty())
    }

    @Test fun noPlaintextAndTamperingIsRejected() {
        val store = outbox()
        val message = "a distinctive private message".toByteArray()
        val item = store.enqueue(alice, "secret-name.txt", "text/plain", false, message.inputStream())
        val folder = temp.root.resolve(item.offer.id)
        val metadata = folder.resolve("meta").readBytes().toString(Charsets.ISO_8859_1)
        val data = folder.resolve("data").readBytes().toString(Charsets.ISO_8859_1)
        assertFalse(metadata.contains("secret-name.txt")); assertFalse(metadata.contains(alice))
        assertFalse(data.contains(String(message)))
        val encrypted = folder.resolve("data").readBytes()
        encrypted[encrypted.lastIndex] = (encrypted.last().toInt() xor 1).toByte()
        folder.resolve("data").writeBytes(encrypted)
        assertThrows(IOException::class.java) { store.open(alice, item.offer.id).use { it.readBytes() } }
        assertEquals(1, store.list(alice).size) // no silent deletion on corruption
    }

    @Test fun truncatedOrReorderedChunksCannotBeAccepted() {
        val store = outbox()
        val item = store.enqueue(alice, "file.bin", "application/octet-stream", false, payload.inputStream())
        val file = temp.root.resolve(item.offer.id).resolve("data")
        val bytes = file.readBytes()
        file.writeBytes(bytes.copyOf(bytes.size - 5))
        assertThrows(IOException::class.java) { store.open(alice, item.offer.id).use { it.readBytes() } }
    }

    @Test fun fullQuotaOrBrokenInputLeavesNoCommittedOrPartialItem() {
        val store = outbox(quota = 100)
        var closed = false
        val input = object : ByteArrayInputStream(payload) { override fun close() { closed = true; super.close() } }
        assertThrows(IOException::class.java) { store.enqueue(alice, "f.bin", "application/octet-stream", false, input) }
        assertTrue(closed); assertTrue(store.list(alice).isEmpty())
        assertTrue(temp.root.listFiles()!!.isEmpty())
    }

    @Test fun cleanupRemovesOnlyAbandonedStagingDirectories() {
        val store = outbox()
        val item = store.enqueue(alice, "f.bin", "application/octet-stream", false, payload.inputStream())
        val staging = temp.root.resolve("." + "a".repeat(32) + ".pending")
        assertTrue(staging.mkdir()); staging.resolve("partial").writeText("unfinished")
        assertTrue(store.removeIncomplete())
        assertFalse(staging.exists()); assertEquals(item.offer.id, store.list(alice).single().offer.id)
    }

    @Test fun queueLimitRefusesAnotherItemWithoutDeletingTheFirst() {
        val store = outbox(items = 1)
        val item = store.enqueue(alice, "f.bin", "application/octet-stream", false, payload.inputStream())
        assertThrows(IOException::class.java) { store.enqueue(alice, "g.bin", "application/octet-stream", false, payload.inputStream()) }
        assertEquals(item.offer.id, store.list(alice).single().offer.id)
    }
    @Test fun queueLimitIsSharedAcrossConcurrentInstances() {
        val gate = java.util.concurrent.CountDownLatch(1)
        val results = java.util.Collections.synchronizedList(mutableListOf<Boolean>())
        val threads = (1..2).map { index ->
            Thread {
                gate.await()
                results.add(runCatching {
                    outbox(items = 1).enqueue(alice, "f$index.bin", "application/octet-stream", false, payload.inputStream())
                }.isSuccess)
            }.also { it.start() }
        }
        gate.countDown()
        threads.forEach { it.join(5_000) }
        assertTrue(threads.none { it.isAlive })
        assertEquals(1, results.count { it })
        assertEquals(1, results.count { !it })
        assertEquals(1, outbox().list(alice).size)
    }
    @Test fun aChangedPublicKeyCannotAccessOrDeleteTheOldQueue() {
        val store = outbox()
        val item = store.enqueue(alice, "f.bin", "application/octet-stream", false, payload.inputStream())
        val changedKey = "0123456789abcdef " + "c".repeat(64)
        assertTrue(store.list(changedKey).isEmpty())
        assertThrows(IllegalArgumentException::class.java) { store.open(changedKey, item.offer.id) }
        assertThrows(IllegalArgumentException::class.java) { store.delete(changedKey, item.offer.id) }
        assertThrows(IllegalArgumentException::class.java) { store.list("0123456789abcdef") }
        assertEquals(item.offer.id, store.list(alice).single().offer.id)
        assertArrayEquals(payload, store.open(alice, item.offer.id).use { it.readBytes() })
    }
    @Test fun closeFailureAfterCommitDoesNotReportASecondCopyIsNeeded() {
        val store = outbox()
        val input = object : ByteArrayInputStream(payload) {
            override fun close() { throw IOException("provider close failed") }
        }
        val item = store.enqueue(alice, "f.bin", "application/octet-stream", false, input)
        assertEquals(item.offer.id, store.list(alice).single().offer.id)
        assertArrayEquals(payload, store.open(alice, item.offer.id).use { it.readBytes() })
    }

    @Test fun closeFailureIsSuppressedWhenSnapshotItselfFails() {
        val store = outbox()
        val input = object : ByteArrayInputStream(payload) {
            override fun read(b: ByteArray, off: Int, len: Int): Int = throw IOException("read failed")
            override fun close() { throw IOException("close failed") }
        }
        val error = assertThrows(IOException::class.java) {
            store.enqueue(alice, "f.bin", "application/octet-stream", false, input)
        }
        assertEquals("read failed", error.message)
        assertEquals("close failed", error.suppressed.single().message)
        assertTrue(store.list(alice).isEmpty())
    }

    @Test fun streamingVoiceLimitRejectsGrowthWithoutPublishingAnItem() {
        val store = outbox()
        val bounded = BoundedAttachmentInput(payload.inputStream(), payload.size.toLong() - 1)
        assertThrows(IOException::class.java) { store.enqueue(alice, "voice.m4a", "audio/mp4", true, bounded) }
        assertTrue(store.list(alice).isEmpty())
        val exact = BoundedAttachmentInput(payload.inputStream(), payload.size.toLong())
        val item = store.enqueue(alice, "voice.m4a", "audio/mp4", true, exact)
        assertArrayEquals(payload, store.open(alice, item.offer.id).use { it.readBytes() })
    }
    @Test fun cancelPendingNeverDeletesDeliveredHistoryOrAnotherPeer() {
        val store = outbox()
        val pending = store.enqueue(alice, "pending.bin", "application/octet-stream", false, byteArrayOf(1).inputStream())
        val delivered = store.enqueue(alice, "delivered.bin", "application/octet-stream", false, byteArrayOf(2).inputStream())
        assertTrue(store.markDelivered(alice, delivered.offer.id))
        assertThrows(IllegalArgumentException::class.java) { store.deletePending(bob, pending.offer.id) }
        assertFalse(store.deletePending(alice, delivered.offer.id))
        assertEquals(delivered.offer.id, store.sent(alice).single().offer.id)
        assertTrue(store.deletePending(alice, pending.offer.id))
        assertTrue(store.list(alice).isEmpty())
        assertEquals(delivered.offer.id, store.sent(alice).single().offer.id)
    }
}
