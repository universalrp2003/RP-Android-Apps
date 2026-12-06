package com.rpideas.secretmessage.wifitest

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import javax.crypto.spec.SecretKeySpec
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class AttachmentTransferWorkerTest {
    @get:Rule val temp = TemporaryFolder()
    @Test fun temporaryCleanupDoesNotResetOrCancelAnActiveTransfer() = runBlocking {
        val outgoing = LinkedBlockingQueue<String>()
        val channel = VerifiedAttachmentChannel { outgoing.offer(it) }
        val handle = channel.openVerified("bbbbbbbbbbbbbbbb " + "b".repeat(64))!!
        val worker = AttachmentTransferWorker(channel, handle, now = { 10L })
        val file = temp.newFile("old-voice")
        val data = byteArrayOf(1, 2, 3)
        val offer = AttachmentSignalCodec.Frame.Offer("0123456789abcdef0123456789abcdef", "next.bin",
            "application/octet-stream", data.size.toLong(), MessageDigest.getInstance("SHA-256").digest(data), false)
        val cleaned = LinkedBlockingQueue<Boolean>()
        try {
            assertTrue(worker.start())
            assertTrue(worker.offer(offer) { data.inputStream() })
            assertEquals(offer.id, (AttachmentSignalCodec.decode(outgoing.poll(5, TimeUnit.SECONDS)!!) as AttachmentSignalCodec.Frame.Offer).id)
            withTimeout(5_000) { worker.state.first { it.phase == AttachmentTransferEngine.Phase.OFFER_SENT } }
            assertTrue(worker.cleanupTemporary { cleaned.offer(file.delete()) })
            assertEquals(true, cleaned.poll(5, TimeUnit.SECONDS))
            assertEquals(AttachmentTransferEngine.Phase.OFFER_SENT, worker.state.value.phase)
            assertEquals(offer.id, worker.state.value.transferId)
        } finally { worker.close(); channel.close() }
    }

    @Test fun disabledTransfersDeclineOffersWithoutOpeningFiles() {
        val outgoing = LinkedBlockingQueue<String>()
        val channel = VerifiedAttachmentChannel { outgoing.offer(it) }
        val handle = channel.openVerified("bbbbbbbbbbbbbbbb " + "b".repeat(64))!!
        val worker = AttachmentTransferWorker(channel, handle, enabled = { false }, now = { 10L })
        val bytes = byteArrayOf(1, 2, 3)
        val offer = AttachmentSignalCodec.Frame.Offer("0123456789abcdef0123456789abcdef", "file.bin", "application/octet-stream", 3,
            MessageDigest.getInstance("SHA-256").digest(bytes), false)
        try {
            assertTrue(worker.start())
            assertTrue(channel.receive(AttachmentSignalCodec.encode(offer)))
            val response = AttachmentSignalCodec.decode(outgoing.poll(5, TimeUnit.SECONDS)!!)
            assertEquals(AttachmentSignalCodec.Frame.Control(offer.id, AttachmentSignalCodec.ControlKind.DECLINE), response)
            assertEquals(AttachmentTransferEngine.Phase.IDLE, worker.state.value.phase)
            var prepared = false
            assertFalse(worker.prepareAndOffer(prepare = { prepared = true; error("must not prepare") }, discard = {}))
            assertFalse(prepared)
        } finally { worker.close(); channel.close() }
    }
    @Test fun queuedWorkersExchangeMultipleChunksAndVerifiedReceipt() = runBlocking {
        val queue = LinkedBlockingQueue<Pair<Int, String>>()
        val a = VerifiedAttachmentChannel { wire -> queue.offer(0 to wire) }
        val b = VerifiedAttachmentChannel { wire -> queue.offer(1 to wire) }
        val pinA = "aaaaaaaaaaaaaaaa " + "a".repeat(64)
        val pinB = "bbbbbbbbbbbbbbbb " + "b".repeat(64)
        val aHandle = a.openVerified(pinB)!!; val bHandle = b.openVerified(pinA)!!
        var senderCompletions = 0
        val sender = AttachmentTransferWorker(a, aHandle, onCompleted = { senderCompletions++; null }, now = { 10L })
        val receiver = AttachmentTransferWorker(b, bHandle) { 10L }
        val bytes = ByteArray(AttachmentReceiveGuard.MAX_CHUNK * 2 + 51) { it.toByte() }
        val id = "0123456789abcdef0123456789abcdef"
        val offer = AttachmentSignalCodec.Frame.Offer(id, "file.bin", "application/octet-stream", bytes.size.toLong(),
            MessageDigest.getInstance("SHA-256").digest(bytes), false)
        val output = ByteArrayOutputStream()
        var deleted = 0
        try {
            assertTrue(sender.start()); assertTrue(receiver.start())
            assertTrue(sender.offer(offer) { ByteArrayInputStream(bytes) })
            val first = queue.poll(5, TimeUnit.SECONDS)!!
            assertEquals(0, first.first); assertTrue(b.receive(first.second))
            withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.OFFER_RECEIVED } }
            assertTrue(receiver.accept { AttachmentTransferWorker.ReceiveTarget(output) { deleted++ } })
            var count = 0
            while (true) {
                val item = queue.poll(5, TimeUnit.SECONDS) ?: throw AssertionError("Transfer stalled")
                if (item.first == 0) assertTrue(b.receive(item.second)) else assertTrue(a.receive(item.second))
                assertTrue(++count <= 12)
                val frame = AttachmentSignalCodec.decode(item.second)
                if (item.first == 1 && frame is AttachmentSignalCodec.Frame.Control &&
                    frame.kind == AttachmentSignalCodec.ControlKind.RECEIVED) break
            }
            withTimeout(5_000) { sender.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE } }
            withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE } }
            assertArrayEquals(bytes, output.toByteArray()); assertEquals(0, deleted)
            assertEquals(0, senderCompletions)
        } finally { sender.close(); receiver.close(); a.close(); b.close() }
    }

    @Test fun completionRunsOnceOnlyAfterConsentAndVerifiedDigest() = runBlocking {
        for (saveFails in listOf(false, true)) {
            val queue = LinkedBlockingQueue<Pair<Int, String>>()
            val a = VerifiedAttachmentChannel { wire -> queue.offer(0 to wire) }
            val b = VerifiedAttachmentChannel { wire -> queue.offer(1 to wire) }
            val aHandle = a.openVerified("bbbbbbbbbbbbbbbb " + "b".repeat(64))!!
            val bHandle = b.openVerified("aaaaaaaaaaaaaaaa " + "a".repeat(64))!!
            var completions = 0
            val sender = AttachmentTransferWorker(a, aHandle, now = { 10L })
            val receiver = AttachmentTransferWorker(b, bHandle, onCompleted = {
                completions++
                if (saveFails) error("storage unavailable")
                "saved"
            }, now = { 10L })
            val bytes = byteArrayOf(1, 2, 3)
            val id = "0123456789abcdef0123456789abcdef"
            val offer = AttachmentSignalCodec.Frame.Offer(id, "file.bin", "application/octet-stream", bytes.size.toLong(),
                MessageDigest.getInstance("SHA-256").digest(bytes), false)
            try {
                assertTrue(sender.start()); assertTrue(receiver.start())
                assertTrue(sender.offer(offer) { ByteArrayInputStream(bytes) })
                assertTrue(b.receive(queue.poll(5, TimeUnit.SECONDS)!!.second))
                withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.OFFER_RECEIVED } }
                assertEquals(0, completions)
                assertTrue(receiver.accept { AttachmentTransferWorker.ReceiveTarget(ByteArrayOutputStream()) {} })
                while (true) {
                    val item = queue.poll(5, TimeUnit.SECONDS) ?: error("transfer stalled")
                    if (item.first == 0) assertTrue(b.receive(item.second)) else assertTrue(a.receive(item.second))
                    val frame = AttachmentSignalCodec.decode(item.second)
                    if (item.first == 1 && frame is AttachmentSignalCodec.Frame.Control && frame.kind == AttachmentSignalCodec.ControlKind.RECEIVED) break
                }
                withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE } }
                assertEquals(1, completions)
                assertEquals(if (saveFails) "Could not save to Downloads. Use Save file to retry." else "saved", receiver.issue.value)
                // A duplicate FINISH must not cause a second export.
                assertTrue(b.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.FINISH))))
                Thread.sleep(100); assertEquals(1, completions)
            } finally { sender.close(); receiver.close(); a.close(); b.close() }
        }
    }

    @Test fun wrongDigestNeverInvokesDownloadCompletion() = runBlocking {
        val channel = VerifiedAttachmentChannel { true }
        val handle = channel.openVerified("aaaaaaaaaaaaaaaa " + "a".repeat(64))!!
        var completions = 0
        val receiver = AttachmentTransferWorker(channel, handle, onCompleted = { completions++; "saved" }, now = { 10L })
        val id = "0123456789abcdef0123456789abcdef"
        val correct = byteArrayOf(1, 2, 3)
        val offer = AttachmentSignalCodec.Frame.Offer(id, "bad.bin", "application/octet-stream", 3,
            MessageDigest.getInstance("SHA-256").digest(correct), false)
        try {
            assertTrue(receiver.start())
            assertTrue(channel.receive(AttachmentSignalCodec.encode(offer)))
            withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.OFFER_RECEIVED } }
            assertTrue(receiver.accept { AttachmentTransferWorker.ReceiveTarget(ByteArrayOutputStream()) {} })
            withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.RECEIVING } }
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Chunk(id, 0, byteArrayOf(9, 9, 9)))))
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.FINISH))))
            withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.FAILED } }
            assertEquals(0, completions)
        } finally { receiver.close(); channel.close() }
    }

    @Test fun wrongOrAlreadyAttachedHandleCannotStartWorker() {
        val channel = VerifiedAttachmentChannel { true }
        val handle = channel.openVerified("aaaaaaaaaaaaaaaa " + "a".repeat(64))!!
        val first = AttachmentTransferWorker(channel, handle) { 0L }
        val second = AttachmentTransferWorker(channel, handle) { 0L }
        try {
            assertTrue(first.start()); assertFalse(second.start())
        } finally { first.close(); second.close(); channel.close() }
    }
    @Test fun checkpointResumeRequiresPeerCapabilityAndCommitsBeforeReceipt() = runBlocking {
        val outgoing = LinkedBlockingQueue<String>()
        val durable = java.util.concurrent.atomic.AtomicBoolean(false)
        val receiptBeforeCommit = java.util.concurrent.atomic.AtomicBoolean(false)
        val channel = VerifiedAttachmentChannel { encoded ->
            val frame = AttachmentSignalCodec.decode(encoded)
            if (frame is AttachmentSignalCodec.Frame.Control && frame.kind == AttachmentSignalCodec.ControlKind.RECEIVED && !durable.get()) {
                receiptBeforeCommit.set(true)
            }
            outgoing.offer(encoded)
        }
        val handle = channel.openVerified("aaaaaaaaaaaaaaaa " + "a".repeat(64))!!
        val id = "0123456789abcdef0123456789abcdef"
        val bytes = byteArrayOf(1, 2, 3, 4, 5)
        val offer = AttachmentSignalCodec.Frame.Offer(id, "file.bin", "application/octet-stream", bytes.size.toLong(),
            MessageDigest.getInstance("SHA-256").digest(bytes), false)
        val output = ByteArrayOutputStream().also { it.write(bytes, 0, 2) }
        val receiver = AttachmentTransferWorker(channel, handle, beforeReceipt = { snapshot ->
            assertEquals(id, snapshot.transferId)
            assertFalse(snapshot.outgoing)
            durable.set(true)
            true
        }, now = { 10L })
        try {
            assertTrue(receiver.start())
            assertTrue(channel.receive(AttachmentSignalCodec.encode(offer)))
            withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.OFFER_RECEIVED } }
            var opened = false
            assertFalse(receiver.resume(false) { opened = true; error("legacy peer must not get resume") })
            assertFalse(opened)
            assertTrue(receiver.resume(true) { selected ->
                assertEquals(id, selected.id)
                AttachmentTransferWorker.ResumeTarget(output, ByteArrayInputStream(bytes.copyOf(2)), 2) {}
            })
            val resume = AttachmentSignalCodec.decode(outgoing.poll(5, TimeUnit.SECONDS)!!)
            assertEquals(AttachmentSignalCodec.Frame.Resume(id, 2), resume)
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Chunk(id, 2, bytes.copyOfRange(2, 5)))))
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.FINISH))))
            assertEquals(AttachmentSignalCodec.Frame.Progress(id, 5), AttachmentSignalCodec.decode(outgoing.poll(5, TimeUnit.SECONDS)!!))
            assertEquals(AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.RECEIVED),
                AttachmentSignalCodec.decode(outgoing.poll(5, TimeUnit.SECONDS)!!))
            withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE } }
            assertTrue(durable.get()); assertFalse(receiptBeforeCommit.get())
            assertArrayEquals(bytes, output.toByteArray())
        } finally { receiver.close(); channel.close() }
    }

    @Test fun failedDurableCommitWithholdsReceiptSoSenderKeepsItsCopy() = runBlocking {
        val outgoing = LinkedBlockingQueue<String>()
        val channel = VerifiedAttachmentChannel { outgoing.offer(it) }
        val handle = channel.openVerified("aaaaaaaaaaaaaaaa " + "a".repeat(64))!!
        val id = "0123456789abcdef0123456789abcdef"
        val bytes = byteArrayOf(1, 2, 3)
        val offer = AttachmentSignalCodec.Frame.Offer(id, "file.bin", "application/octet-stream", 3,
            MessageDigest.getInstance("SHA-256").digest(bytes), false)
        val receiver = AttachmentTransferWorker(channel, handle, beforeReceipt = { false }, now = { 10L })
        try {
            assertTrue(receiver.start())
            assertTrue(channel.receive(AttachmentSignalCodec.encode(offer)))
            withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.OFFER_RECEIVED } }
            assertTrue(receiver.resume(true) { AttachmentTransferWorker.ResumeTarget(ByteArrayOutputStream(), ByteArrayInputStream(byteArrayOf()), 0) {} })
            assertEquals(AttachmentSignalCodec.Frame.Resume(id, 0), AttachmentSignalCodec.decode(outgoing.poll(5, TimeUnit.SECONDS)!!))
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Chunk(id, 0, bytes))))
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.FINISH))))
            assertEquals(AttachmentSignalCodec.Frame.Progress(id, 3), AttachmentSignalCodec.decode(outgoing.poll(5, TimeUnit.SECONDS)!!))
            withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.FAILED } }
            assertNull(outgoing.poll(300, TimeUnit.MILLISECONDS))
            assertTrue(receiver.issue.value!!.contains("retried"))
        } finally { receiver.close(); channel.close() }
    }
    @Test fun workerResumesEncryptedCheckpointAndCommitsBeforeSendingReceipt() = runBlocking {
        val outgoing = LinkedBlockingQueue<String>()
        val channel = VerifiedAttachmentChannel { outgoing.offer(it) }
        val handle = channel.openVerified("aaaaaaaaaaaaaaaa " + "a".repeat(64))!!
        val key = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")
        val root = temp.newFolder("worker-checkpoint")
        val id = "0123456789abcdef0123456789abcdef"
        val bytes = byteArrayOf(1, 2, 3, 4, 5)
        val offer = AttachmentSignalCodec.Frame.Offer(id, "file.bin", "application/octet-stream", bytes.size.toLong(),
            MessageDigest.getInstance("SHA-256").digest(bytes), false)
        val prior = EncryptedAttachmentCheckpoint(root, { key }, handle, offer)
        prior.openAppender().use { it.write(bytes, 0, 2) }
        val restored = EncryptedAttachmentCheckpoint(root, { key }, handle, offer)
        val receiver = AttachmentTransferWorker(channel, handle, beforeReceipt = {
            assertTrue(restored.markComplete())
            assertTrue(EncryptedAttachmentCheckpoint(root, { key }, handle, offer).isComplete())
            true
        }, now = { 10L })
        try {
            assertTrue(receiver.start())
            assertTrue(channel.receive(AttachmentSignalCodec.encode(offer)))
            withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.OFFER_RECEIVED } }
            assertTrue(receiver.resume(true) { selected ->
                assertEquals(id, selected.id)
                AttachmentTransferWorker.ResumeTarget(restored.openAppender(), restored.openPrefix(), restored.offset()) {}
            })
            assertEquals(AttachmentSignalCodec.Frame.Resume(id, 2), AttachmentSignalCodec.decode(outgoing.poll(5, TimeUnit.SECONDS)!!))
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Chunk(id, 2, bytes.copyOfRange(2, 5)))))
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.FINISH))))
            assertEquals(AttachmentSignalCodec.Frame.Progress(id, 5), AttachmentSignalCodec.decode(outgoing.poll(5, TimeUnit.SECONDS)!!))
            assertEquals(AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.RECEIVED),
                AttachmentSignalCodec.decode(outgoing.poll(5, TimeUnit.SECONDS)!!))
            withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE } }
            assertTrue(restored.isComplete())
            assertArrayEquals(bytes, restored.openPrefix().use { it.readBytes() })
        } finally { receiver.close(); channel.close() }
    }
    @Test fun resumeCannotStartWithoutDurableReceiptHook() {
        val channel = VerifiedAttachmentChannel { true }
        val handle = channel.openVerified("aaaaaaaaaaaaaaaa " + "a".repeat(64))!!
        val receiver = AttachmentTransferWorker(channel, handle, now = { 10L })
        try {
            assertTrue(receiver.start())
            var opened = false
            assertFalse(receiver.resume(true) { opened = true; error("no durable commit hook") })
            assertFalse(opened)
        } finally { receiver.close(); channel.close() }
    }
    @Test fun checkpointSurvivesChannelCloseAndFailedProgressSend() = runBlocking {
        for (failProgress in listOf(false, true)) {
            val outgoing = LinkedBlockingQueue<String>()
            val channel = VerifiedAttachmentChannel { wire ->
                val frame = AttachmentSignalCodec.decode(wire)
                if (failProgress && frame is AttachmentSignalCodec.Frame.Progress) false else outgoing.offer(wire)
            }
            val handle = channel.openVerified("aaaaaaaaaaaaaaaa " + "a".repeat(64))!!
            val key = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")
            val root = temp.newFolder("lost-link-$failProgress")
            val id = "0123456789abcdef0123456789abcdef"
            val bytes = byteArrayOf(1, 2, 3, 4, 5)
            val offer = AttachmentSignalCodec.Frame.Offer(id, "file.bin", "application/octet-stream", bytes.size.toLong(),
                MessageDigest.getInstance("SHA-256").digest(bytes), false)
            val checkpoint = EncryptedAttachmentCheckpoint(root, { key }, handle, offer)
            var discarded = false
            val receiver = AttachmentTransferWorker(channel, handle, beforeReceipt = { checkpoint.markComplete() }, now = { 10L })
            try {
                assertTrue(receiver.start())
                assertTrue(channel.receive(AttachmentSignalCodec.encode(offer)))
                withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.OFFER_RECEIVED } }
                assertTrue(receiver.resume(true) {
                    AttachmentTransferWorker.ResumeTarget(checkpoint.openAppender(), checkpoint.openPrefix(), 0) {
                        discarded = true; check(checkpoint.delete())
                    }
                })
                assertEquals(AttachmentSignalCodec.Frame.Resume(id, 0), AttachmentSignalCodec.decode(outgoing.poll(5, TimeUnit.SECONDS)!!))
                assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Chunk(id, 0, bytes.copyOf(2)))))
                if (!failProgress) {
                    assertEquals(AttachmentSignalCodec.Frame.Progress(id, 2), AttachmentSignalCodec.decode(outgoing.poll(5, TimeUnit.SECONDS)!!))
                    channel.close()
                }
                withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.PAUSED } }
                val restored = EncryptedAttachmentCheckpoint(root, { key }, handle.copy(generation = 2), offer)
                assertFalse(discarded)
                assertEquals(2L, restored.offset())
                assertArrayEquals(bytes.copyOf(2), restored.openPrefix().use { it.readBytes() })
            } finally { receiver.close(); channel.close() }
        }
    }
    @Test fun senderOutboxIsRemovedOnlyAfterMatchingReceiptAndDeleteFailureRetainsIt() = runBlocking {
        for (deleteFails in listOf(false, true)) {
            val wires = LinkedBlockingQueue<String>()
            val channel = VerifiedAttachmentChannel { wires.offer(it) }
            val pin = "aaaaaaaaaaaaaaaa " + "a".repeat(64)
            val handle = channel.openVerified(pin)!!
            val key = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")
            val outbox = EncryptedAttachmentOutbox(temp.newFolder("sender-receipt-$deleteFails"), { key })
            val bytes = byteArrayOf(1, 2, 3)
            val item = outbox.enqueue(pin, "file.bin", "application/octet-stream", false, bytes.inputStream())
            var deliveries = 0
            val sender = AttachmentTransferWorker(channel, handle, onDelivered = { state ->
                deliveries++
                assertTrue(state.outgoing)
                assertEquals(item.offer.id, state.transferId)
                if (deleteFails) error("simulated storage failure")
                check(outbox.delete(pin, state.transferId))
            }, now = { 10L })
            try {
                assertTrue(sender.start())
                assertTrue(sender.offer(item.offer) { outbox.open(pin, item.offer.id) })
                assertTrue(AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!) is AttachmentSignalCodec.Frame.Offer)
                assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(item.offer.id, AttachmentSignalCodec.ControlKind.ACCEPT))))
                val chunk = AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!) as AttachmentSignalCodec.Frame.Chunk
                assertArrayEquals(bytes, chunk.data)
                assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Progress(item.offer.id, bytes.size.toLong()))))
                assertEquals(AttachmentSignalCodec.Frame.Control(item.offer.id, AttachmentSignalCodec.ControlKind.FINISH),
                    AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!))
                // A receipt for another transfer must not release this sender copy.
                assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control("f".repeat(32), AttachmentSignalCodec.ControlKind.RECEIVED))))
                assertEquals(1, outbox.list(pin).size)
                assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(item.offer.id, AttachmentSignalCodec.ControlKind.RECEIVED))))
                withTimeout(5_000) { sender.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE } }
                assertEquals(1, deliveries)
                assertEquals(if (deleteFails) 1 else 0, outbox.list(pin).size)
                if (deleteFails) assertTrue(sender.issue.value!!.contains("waiting queue"))
                assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(item.offer.id, AttachmentSignalCodec.ControlKind.RECEIVED))))
                // Repeated receipts cannot call the deletion handler a second time.
                Thread.sleep(100)
                assertEquals(1, deliveries)
            } finally { sender.close(); channel.close() }
        }
    }
    @Test fun preparedOfferReportsSuccessOnlyAfterChannelAcceptsIt() {
        for (channelAccepts in listOf(false, true)) {
            val channel = VerifiedAttachmentChannel { channelAccepts }
            val handle = channel.openVerified("aaaaaaaaaaaaaaaa " + "a".repeat(64))!!
            val storage = AttachmentStorage(temp.newFolder())
            val result = LinkedBlockingQueue<Boolean>()
            val worker = AttachmentTransferWorker(channel, handle, now = { 10L })
            try {
                assertTrue(worker.start())
                assertTrue(worker.prepareAndOffer(
                    prepare = { storage.prepare(byteArrayOf(1).inputStream(), "1".repeat(32), "voice.m4a", "audio/mp4", true) },
                    discard = { storage.remove(it.file) },
                    finished = { result.offer(it) },
                ))
                assertEquals(channelAccepts, result.poll(5, TimeUnit.SECONDS))
                assertFalse(worker.preparing.value)
                assertEquals(if (channelAccepts) AttachmentTransferEngine.Phase.OFFER_SENT else AttachmentTransferEngine.Phase.FAILED,
                    worker.state.value.phase)
            } finally { worker.close(); channel.close(); storage.close() }
        }
    }

    @Test fun closingWhilePreparingReportsFailureAndDiscardsOnlyTheTemporarySnapshot() {
        val channel = VerifiedAttachmentChannel { error("A closed worker must not send") }
        val handle = channel.openVerified("aaaaaaaaaaaaaaaa " + "a".repeat(64))!!
        val storage = AttachmentStorage(temp.newFolder())
        val preparing = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val result = LinkedBlockingQueue<Boolean>()
        val discarded = java.util.concurrent.atomic.AtomicBoolean(false)
        val worker = AttachmentTransferWorker(channel, handle, now = { 10L })
        try {
            assertTrue(worker.start())
            assertTrue(worker.prepareAndOffer(
                prepare = {
                    preparing.countDown()
                    check(release.await(5, TimeUnit.SECONDS))
                    storage.prepare(byteArrayOf(1).inputStream(), "2".repeat(32), "voice.m4a", "audio/mp4", true)
                },
                discard = { storage.remove(it.file); discarded.set(true) },
                finished = { result.offer(it) },
            ))
            assertTrue(preparing.await(5, TimeUnit.SECONDS))
            worker.close()
            release.countDown()
            assertEquals(false, result.poll(5, TimeUnit.SECONDS))
            assertTrue(discarded.get())
            assertFalse(worker.preparing.value)
        } finally { release.countDown(); worker.close(); channel.close(); storage.close() }
    }

    @Test fun closingBeforeQueuedPreparationStillCallsFinished() {
        val entered = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val channel = VerifiedAttachmentChannel { true }
        val handle = channel.openVerified("aaaaaaaaaaaaaaaa " + "a".repeat(64))!!
        val worker = AttachmentTransferWorker(channel, handle, now = {
            entered.countDown()
            check(release.await(5, TimeUnit.SECONDS))
            10L
        })
        val bytes = byteArrayOf(1)
        val offer = AttachmentSignalCodec.Frame.Offer("3".repeat(32), "a.bin", "application/octet-stream", 1,
            MessageDigest.getInstance("SHA-256").digest(bytes), false)
        val result = LinkedBlockingQueue<Boolean>()
        val prepared = java.util.concurrent.atomic.AtomicBoolean(false)
        try {
            assertTrue(worker.start())
            assertTrue(worker.offer(offer) { bytes.inputStream() })
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            assertTrue(worker.prepareAndOffer(
                prepare = { prepared.set(true); error("closed worker must not prepare") },
                discard = {}, finished = { result.offer(it) },
            ))
            worker.close()
            release.countDown()
            assertEquals(false, result.poll(5, TimeUnit.SECONDS))
            assertFalse(prepared.get())
            assertFalse(worker.preparing.value)
        } finally { release.countDown(); worker.close(); channel.close() }
    }
}
