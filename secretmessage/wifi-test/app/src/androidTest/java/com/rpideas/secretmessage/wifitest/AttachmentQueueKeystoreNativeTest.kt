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
            first.offers().remember(peerPin, item.offer)
            assertTrue(first.offers().request(peerPin, item.offer.id))
            val partial = first.checkpoint(peer, item.offer)
            partial.openAppender().use { it.write(data, 0, 100) }

            val reopened = AndroidAttachmentQueueStorage.openAt(root, alias)
            assertArrayEquals(data, reopened.outbox().open(peerPin, item.offer.id).use { it.readBytes() })
            assertTrue(reopened.offers().list(peerPin).single().requested)
            assertFalse(File(root, "offers/${item.offer.id}").readBytes().toString(Charsets.ISO_8859_1).contains("private-name.bin"))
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

    @Test fun clearingAKeyRemovesItsEncryptedRecordsButNotAnotherKey() {
        val unique = UUID.randomUUID().toString()
        val alias = "test_attachment_queue_$unique"
        val root = File(app.noBackupFilesDir, "test-attachment-queue-$unique")
        val otherPin = "bbbbbbbbbbbbbbbb " + "b".repeat(64)
        try {
            val store = AndroidAttachmentQueueStorage.openAt(root, alias)
            val mine = store.outbox().enqueue(peerPin, "mine.bin", "application/octet-stream", false, byteArrayOf(1, 2, 3).inputStream())
            val other = store.outbox().enqueue(otherPin, "other.bin", "application/octet-stream", false, byteArrayOf(4, 5, 6).inputStream())
            store.offers().remember(peerPin, mine.offer)
            val checkpoint = store.checkpoint(peer, mine.offer)
            val writer = checkpoint.openAppender()
            assertFalse(store.deletePeer(peerPin))
            assertTrue(store.outbox().allForPeer(peerPin).isNotEmpty())
            writer.close()
            assertTrue(store.deletePeer(peerPin))
            assertTrue(store.outbox().allForPeer(peerPin).isEmpty())
            assertTrue(store.offers().list(peerPin).isEmpty())
            assertFalse(File(root, "checkpoints/${mine.offer.id}").exists())
            assertArrayEquals(byteArrayOf(4, 5, 6), store.outbox().open(otherPin, other.offer.id).use { it.readBytes() })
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
            assertTrue(offer.durable)
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Resume(offer.id, 0))))
            val chunk = AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!) as AttachmentSignalCodec.Frame.Chunk
            assertArrayEquals(data, chunk.data)
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Progress(offer.id, data.size.toLong()))))
            assertEquals(AttachmentSignalCodec.Frame.Control(offer.id, AttachmentSignalCodec.ControlKind.FINISH),
                AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!))
            assertEquals(1, store.list(peerPin).size)
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(offer.id, AttachmentSignalCodec.ControlKind.RECEIVED))))
            withTimeout(5_000) { worker.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE } }
            assertTrue(store.list(peerPin).isEmpty())
            val sent = store.sent(peerPin).single()
            assertEquals(item.offer.id, sent.offer.id)
            assertArrayEquals(data, store.open(peerPin, sent.offer.id).use { it.readBytes() })
        } finally {
            worker.close(); channel.close()
            root.deleteRecursively()
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
        }
    }
    @Test fun mailboxRecoversOnlyTheSelectedFullPinAndWakesAfterCommittedCapture() = runBlocking {
        val unique = UUID.randomUUID().toString()
        val alias = "test_attachment_queue_$unique"
        val root = File(app.noBackupFilesDir, "test-attachment-queue-$unique")
        val otherPin = "bbbbbbbbbbbbbbbb " + "b".repeat(64)
        val otherPeer = VerifiedAttachmentChannel.Handle(1, "bbbbbbbbbbbbbbbb", "b".repeat(64))
        val bytes = byteArrayOf(5, 6, 7)
        val store = AndroidAttachmentQueueStorage.openAt(root, alias)
        val waiting = store.outbox().enqueue(peerPin, "waiting.bin", "application/octet-stream", false, bytes.inputStream())
        val incoming = store.outbox().enqueue(otherPin, "received.bin", "application/octet-stream", false, bytes.inputStream())
        val checkpoint = store.checkpoint(otherPeer, incoming.offer)
        checkpoint.openAppender().use { it.write(bytes) }
        assertTrue(checkpoint.markComplete())
        val entered = java.util.concurrent.CountDownLatch(1)
        val unblock = java.util.concurrent.CountDownLatch(1)
        val first = java.util.concurrent.atomic.AtomicBoolean(true)
        val wakes = LinkedBlockingQueue<String>()
        val queue = OfflineAttachmentQueue(app) { AndroidAttachmentQueueStorage.openAt(root, alias).outbox() }
        val mailbox = AttachmentMailbox(app, wake = { wakes.offer(it) }, storageFactory = {
            if (first.compareAndSet(true, false)) { entered.countDown(); check(unblock.await(5, TimeUnit.SECONDS)) }
            AndroidAttachmentQueueStorage.openAt(root, alias)
        }, capture = queue)
        val directory = File(app.cacheDir, "secret-voice-notes").apply { mkdirs() }
        val voice = File.createTempFile("voice-note-", ".m4a", directory).apply { writeBytes(bytes) }
        val callbacks = LinkedBlockingQueue<OfflineAttachmentQueue.Result>()
        try {
            mailbox.select(peerPin)
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            mailbox.select(otherPin)
            unblock.countDown()
            withTimeout(10_000) { mailbox.state.first { it.peerPin == otherPin && !it.loading } }
            assertEquals(listOf(incoming.offer.id), mailbox.state.value.received.map { it.id })
            assertEquals(listOf(incoming.offer.id), mailbox.state.value.waiting.map { it.id })
            val viewed = LinkedBlockingQueue<File>()
            assertTrue(mailbox.materializeForView(otherPin, incoming.offer, false) { file -> if (file != null) viewed.offer(file) })
            val temporary = viewed.poll(10, TimeUnit.SECONDS) ?: error("view copy unavailable")
            assertArrayEquals(bytes, temporary.readBytes())
            val uri = androidx.core.content.FileProvider.getUriForFile(app, "${app.packageName}.files", temporary)
            assertEquals("content", uri.scheme)
            assertTrue(mailbox.clearViewFiles()); assertFalse(temporary.exists())
            assertTrue(mailbox.enqueueVoice(peerPin, voice) { callbacks.offer(it) })
            val result = callbacks.poll(10, TimeUnit.SECONDS) as OfflineAttachmentQueue.Result.Saved
            assertEquals(peerPin, wakes.poll(5, TimeUnit.SECONDS))
            assertEquals(peerPin, result.peerPin)
            // A delayed completion for the old chat cannot put its data into the selected chat.
            assertEquals(otherPin, mailbox.state.value.peerPin)
            assertFalse(mailbox.state.value.waiting.any { it.id == waiting.offer.id || it.id == result.transferId })
            mailbox.select(peerPin)
            withTimeout(10_000) { mailbox.state.first { it.peerPin == peerPin && !it.loading } }
            assertEquals(setOf(waiting.offer.id, result.transferId), mailbox.state.value.waiting.map { it.id }.toSet())
            assertTrue(mailbox.state.value.received.isEmpty())
        } finally {
            unblock.countDown(); mailbox.close(); voice.delete(); root.deleteRecursively()
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
        }
    }

    @Test fun controllerRecoversDurableInboxAndDoesNotRepublishLostReceipt() = runBlocking {
        val unique = UUID.randomUUID().toString()
        val alias = "test_attachment_queue_$unique"
        val root = File(app.noBackupFilesDir, "test-attachment-queue-$unique")
        val data = byteArrayOf(7, 8, 9)
        val id = "0123456789abcdef0123456789abcdef"
        val offer = AttachmentSignalCodec.Frame.Offer(id, "recording.m4a", "audio/mp4", data.size.toLong(),
            java.security.MessageDigest.getInstance("SHA-256").digest(data), true, durable = true)
        val wires = LinkedBlockingQueue<String>()
        val events = LinkedBlockingQueue<Boolean>()
        val channel = VerifiedAttachmentChannel { wires.offer(it) }
        val handle = channel.openVerified(peerPin)!!
        val controller = AttachmentUiController(app, channel, handle,
            durableReceiverFactory = { AndroidAttachmentQueueStorage.openAt(root, alias).receiver(handle) },
            manualStorageFactory = { AndroidAttachmentQueueStorage.openAt(root, alias) },
            automaticDownload = { true },
            onDurableArrived = { snapshot, duplicate -> assertEquals(id, snapshot.transferId); events.offer(duplicate) })
        try {
            for (duplicate in listOf(false, true)) {
                assertTrue(channel.receive(AttachmentSignalCodec.encode(offer)))
                val offset = if (duplicate) data.size.toLong() else 0L
                assertEquals(AttachmentSignalCodec.Frame.Resume(id, offset),
                    AttachmentSignalCodec.decode(wires.poll(10, TimeUnit.SECONDS)!!))
                if (!duplicate) {
                    assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Chunk(id, 0, data))))
                    assertEquals(AttachmentSignalCodec.Frame.Progress(id, data.size.toLong()),
                        AttachmentSignalCodec.decode(wires.poll(10, TimeUnit.SECONDS)!!))
                }
                assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.FINISH))))
                assertEquals(AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.RECEIVED),
                    AttachmentSignalCodec.decode(wires.poll(10, TimeUnit.SECONDS)!!))
                assertEquals(duplicate, events.poll(10, TimeUnit.SECONDS))
                withTimeout(10_000) { controller.worker.state.first { it.phase == AttachmentTransferEngine.Phase.IDLE } }
            }
            val store = AndroidAttachmentQueueStorage.openAt(root, alias)
            val inbox = store.completed(peerPin)
            assertEquals(listOf(id), inbox.map { it.id })
            assertArrayEquals(data, store.openCompleted(peerPin, inbox.single()).use { it.readBytes() })
        } finally {
            controller.close(); channel.close(); root.deleteRecursively()
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
        }
    }

    @Test fun durableOfferWaitsForAnExplicitPersistedRequestByDefault() = runBlocking {
        val unique = UUID.randomUUID().toString()
        val alias = "test_attachment_queue_$unique"
        val root = File(app.noBackupFilesDir, "test-attachment-queue-$unique")
        val data = byteArrayOf(7, 8, 9)
        val id = "fedcba9876543210fedcba9876543210"
        val offer = AttachmentSignalCodec.Frame.Offer(id, "manual.bin", "application/octet-stream", data.size.toLong(),
            java.security.MessageDigest.getInstance("SHA-256").digest(data), false, durable = true)
        val wires = LinkedBlockingQueue<String>()
        val channel = VerifiedAttachmentChannel { wires.offer(it) }
        val handle = channel.openVerified(peerPin)!!
        val controller = AttachmentUiController(app, channel, handle,
            durableReceiverFactory = { AndroidAttachmentQueueStorage.openAt(root, alias).receiver(handle) },
            manualStorageFactory = { AndroidAttachmentQueueStorage.openAt(root, alias) })
        try {
            assertTrue(channel.receive(AttachmentSignalCodec.encode(offer)))
            assertEquals(AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.BUSY),
                AttachmentSignalCodec.decode(wires.poll(10, TimeUnit.SECONDS)!!))
            assertEquals(AttachmentTransferEngine.Phase.IDLE, controller.worker.state.value.phase)
            val offers = AndroidAttachmentQueueStorage.openAt(root, alias).offers()
            assertFalse(offers.list(peerPin).single().requested)
            assertTrue(offers.request(peerPin, id))
            assertTrue(channel.receive(AttachmentSignalCodec.encode(offer)))
            assertEquals(AttachmentSignalCodec.Frame.Resume(id, 0),
                AttachmentSignalCodec.decode(wires.poll(10, TimeUnit.SECONDS)!!))
            withTimeout(10_000) { controller.worker.state.first { it.phase == AttachmentTransferEngine.Phase.RECEIVING } }
            assertTrue(controller.worker.cancel())
            withTimeout(10_000) { controller.worker.state.first { it.phase == AttachmentTransferEngine.Phase.IDLE } }
            Unit
        } finally {
            controller.close(); channel.close(); root.deleteRecursively()
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
        }
    }

    @Test fun privateVoiceDataSupportsSeekingAndWipesOnClose() {
        val bytes = byteArrayOf(1, 2, 3, 4)
        val source = PrivateVoiceData(bytes)
        val target = ByteArray(3)
        assertEquals(4L, source.getSize())
        assertEquals(2, source.readAt(2, target, 0, 3))
        assertArrayEquals(byteArrayOf(3, 4, 0), target)
        assertEquals(-1, source.readAt(4, target, 0, 1))
        source.close()
        assertArrayEquals(ByteArray(4), bytes)
        assertEquals(-1, source.readAt(0, target, 0, 1))
    }

    @Test fun captureBarrierWaitsForAcceptedWorkAndRejectsNewWorkForTheSameKey() {
        val unique = UUID.randomUUID().toString()
        val alias = "test_attachment_queue_$unique"
        val root = File(app.noBackupFilesDir, "test-attachment-queue-$unique")
        val voiceDirectory = File(app.cacheDir, "secret-voice-notes").apply { mkdirs() }
        val draft = File.createTempFile("voice-note-", ".m4a", voiceDirectory).apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val entered = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val results = LinkedBlockingQueue<String>()
        val queue = OfflineAttachmentQueue(app) {
            entered.countDown(); check(release.await(10, TimeUnit.SECONDS))
            AndroidAttachmentQueueStorage.openAt(root, alias).outbox()
        }
        try {
            assertTrue(queue.enqueueVoice(peerPin, draft) { results.offer("captured") })
            assertTrue(entered.await(10, TimeUnit.SECONDS))
            assertTrue(queue.pauseAndDrain(peerPin) { results.offer("drained") })
            assertFalse(queue.enqueueVoice(peerPin, draft) { results.offer("unexpected") })
            assertNull(results.poll(100, TimeUnit.MILLISECONDS))
            release.countDown()
            assertEquals("captured", results.poll(10, TimeUnit.SECONDS))
            assertEquals("drained", results.poll(10, TimeUnit.SECONDS))
            queue.resume(peerPin)
            assertTrue(queue.enqueueVoice(peerPin, draft) { results.offer("resumed") })
            assertEquals("resumed", results.poll(10, TimeUnit.SECONDS))
        } finally {
            release.countDown(); queue.close(); draft.delete(); root.deleteRecursively()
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
