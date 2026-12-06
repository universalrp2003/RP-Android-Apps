package com.rpideas.secretmessage.wifitest

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.IOException
import java.security.KeyStore
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real Android Keystore and private files, without network or a second phone. */
@RunWith(AndroidJUnit4::class)
class AttachmentQueueKeystoreNativeTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val peerPin = "aaaaaaaaaaaaaaaa " + "a".repeat(64)
    private val peer = VerifiedAttachmentChannel.Handle(1, "aaaaaaaaaaaaaaaa", "a".repeat(64))

    @Test fun nonExportableKeyReopensEncryptedSenderAndReceiverData() {
        val unique = UUID.randomUUID().toString()
        val alias = "test_attachment_queue_$unique"
        val root = File(app.noBackupFilesDir, "test-attachment-queue-$unique")
        val data = ByteArray(20_000) { (it * 11).toByte() }
        try {
            val secret = AndroidAttachmentQueueKey(root, alias).loadOrCreate()
            assertNull("Android Keystore key must not be exportable", secret.encoded)
            val first = AndroidAttachmentQueueStorage.openAt(root, alias)
            val item = first.outbox().enqueue(peerPin, "private-name.bin", "application/octet-stream", false, data.inputStream())
            val partial = first.checkpoint(peer, item.offer)
            partial.openAppender().use { it.write(data, 0, 100) }

            val reopened = AndroidAttachmentQueueStorage.openAt(root, alias)
            assertArrayEquals(data, reopened.outbox().open(peerPin, item.offer.id).use { it.readBytes() })
            val checkpoint = reopened.checkpoint(peer.copy(generation = 2), item.offer)
            assertEquals(100L, checkpoint.offset())
            assertArrayEquals(data.copyOf(100), checkpoint.openPrefix().use { it.readBytes() })
            checkpoint.openAppender().use { output ->
                output.write(data, 100, 16 * 1024)
                output.write(data, 100 + 16 * 1024, data.size - 100 - 16 * 1024)
            }
            assertTrue(checkpoint.markComplete())
            val afterRestart = AndroidAttachmentQueueStorage.openAt(root, alias)
            val completed = afterRestart.completed(peerPin)
            assertEquals(listOf(item.offer.id), completed.map { it.id })
            assertArrayEquals(data, afterRestart.openCompleted(peerPin, completed.single()).use { it.readBytes() })
            assertTrue(afterRestart.completed("aaaaaaaaaaaaaaaa " + "b".repeat(64)).isEmpty())
            val metadata = File(root, "outbox/${item.offer.id}/meta").readBytes().toString(Charsets.ISO_8859_1)
            assertFalse(metadata.contains("private-name.bin"))
            assertFalse(metadata.contains(peerPin))
        } finally {
            root.deleteRecursively()
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
        }
    }

    @Test fun lostKeyDoesNotReplaceOrRemoveQueuedData() {
        val unique = UUID.randomUUID().toString()
        val alias = "test_attachment_queue_$unique"
        val root = File(app.noBackupFilesDir, "test-attachment-queue-$unique")
        try {
            val first = AndroidAttachmentQueueStorage.openAt(root, alias)
            val item = first.outbox().enqueue(peerPin, "file.bin", "application/octet-stream", false, byteArrayOf(1, 2, 3).inputStream())
            val metadata = File(root, "outbox/${item.offer.id}/meta")
            val before = metadata.readBytes()
            val keystore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            keystore.deleteEntry(alias)
            assertThrows(IOException::class.java) { AndroidAttachmentQueueStorage.openAt(root, alias) }
            assertFalse(keystore.containsAlias(alias))
            assertArrayEquals(before, metadata.readBytes())
        } finally {
            root.deleteRecursively()
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
        }
    }
}
