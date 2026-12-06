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
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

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
    @Test fun keystoreOutboxWorkerWaitsForCapabilityAndRemovesOnlyOnReceipt() = runBlocking {
        val unique = UUID.randomUUID().toString()
        val alias = "test_attachment_queue_$unique"
        val root = File(app.noBackupFilesDir, "test-attachment-queue-$unique")
        val wires = LinkedBlockingQueue<String>()
        val channel = VerifiedAttachmentChannel { wires.offer(it) }
        val handle = channel.openVerified(peerPin)!!
        val store = AndroidAttachmentQueueStorage.openAt(root, alias).outbox()
        val data = byteArrayOf(1, 2, 3, 4)
        val item = store.enqueue(peerPin, "file.bin", "application/octet-stream", false, data.inputStream())
        val worker = AttachmentTransferWorker(channel, handle,
            queuedOutbox = { AndroidAttachmentQueueStorage.openAt(root, alias).outbox() },
            now = android.os.SystemClock::elapsedRealtime)
        try {
            assertTrue(worker.start()); assertTrue(worker.wakeOutbox())
            assertNull(wires.poll(300, TimeUnit.MILLISECONDS))
            val capability = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 9, 1, 1))
            assertTrue(channel.receiveCapability(handle, capability))
            assertTrue(worker.wakeOutbox())
            val offer = AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!) as AttachmentSignalCodec.Frame.Offer
            assertEquals(item.offer.id, offer.id)
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(offer.id, AttachmentSignalCodec.ControlKind.ACCEPT))))
            val chunk = AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!) as AttachmentSignalCodec.Frame.Chunk
            assertArrayEquals(data, chunk.data)
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Progress(offer.id, data.size.toLong()))))
            assertEquals(AttachmentSignalCodec.Frame.Control(offer.id, AttachmentSignalCodec.ControlKind.FINISH),
                AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!))
            assertEquals(1, store.list(peerPin).size)
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(offer.id, AttachmentSignalCodec.ControlKind.RECEIVED))))
            withTimeout(5_000) { worker.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE } }
            assertTrue(store.list(peerPin).isEmpty())
        } finally {
            worker.close(); channel.close()
            root.deleteRecursively()
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
        }
    }
    @Test fun documentAndVoiceDraftAreEncryptedOnWorkerAndPinnedBeforeCallback() {
        val unique = UUID.randomUUID().toString()
        val alias = "test_attachment_queue_$unique"
        val root = File(app.noBackupFilesDir, "test-attachment-queue-$unique")
        val voiceDirectory = File(app.cacheDir, "secret-voice-notes").apply { mkdirs() }
        val draft = File.createTempFile("voice-note-", ".m4a", voiceDirectory)
        val bytes = byteArrayOf(12, 34, 56, 78)
        draft.writeBytes(bytes)
        val uri = androidx.core.content.FileProvider.getUriForFile(app, "${app.packageName}.files", draft)
        val callbacks = LinkedBlockingQueue<OfflineAttachmentQueue.Result>()
        val callbackOnMain = java.util.concurrent.atomic.AtomicBoolean(false)
        val queue = OfflineAttachmentQueue(app) { AndroidAttachmentQueueStorage.openAt(root, alias).outbox() }
        try {
            val done: (OfflineAttachmentQueue.Result) -> Unit = { result ->
                if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) callbackOnMain.set(true)
                callbacks.offer(result)
            }
            assertFalse(queue.enqueueDocument("bad pin", uri, done))
            assertFalse(queue.enqueueDocument(peerPin, android.net.Uri.fromFile(draft), done))
            assertTrue(queue.enqueueDocument(peerPin, uri, done))
            assertTrue(queue.enqueueVoice(peerPin, draft, done))
            queue.close() // accepted work must still drain
            assertFalse(queue.enqueueVoice(peerPin, draft, done))
            val document = callbacks.poll(10, TimeUnit.SECONDS) as OfflineAttachmentQueue.Result.Saved
            val voice = callbacks.poll(10, TimeUnit.SECONDS) as OfflineAttachmentQueue.Result.Saved
            assertFalse(callbackOnMain.get())
            assertEquals(peerPin, document.peerPin)
            assertEquals(peerPin, voice.peerPin)
            assertNotEquals(document.transferId, voice.transferId)
            val store = AndroidAttachmentQueueStorage.openAt(root, alias).outbox()
            assertArrayEquals(bytes, store.open(peerPin, document.transferId).use { it.readBytes() })
            assertArrayEquals(bytes, store.open(peerPin, voice.transferId).use { it.readBytes() })
            assertEquals(setOf(false, true), store.list(peerPin).map { it.offer.voice }.toSet())
            assertTrue(store.list("aaaaaaaaaaaaaaaa " + "b".repeat(64)).isEmpty())
            assertTrue("queue must not delete the caller's draft", draft.exists())
        } finally {
            queue.close(); draft.delete(); root.deleteRecursively()
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
        }
    }
}
