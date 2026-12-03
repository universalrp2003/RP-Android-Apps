package com.rpideas.secretmessage.wifitest

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class AttachmentTransferWorkerTest {
    @Test fun queuedWorkersExchangeMultipleChunksAndVerifiedReceipt() = runBlocking {
        val queue = LinkedBlockingQueue<Pair<Int, String>>()
        val a = VerifiedAttachmentChannel { wire -> queue.offer(0 to wire) }
        val b = VerifiedAttachmentChannel { wire -> queue.offer(1 to wire) }
        val pinA = "aaaaaaaaaaaaaaaa " + "a".repeat(64)
        val pinB = "bbbbbbbbbbbbbbbb " + "b".repeat(64)
        val aHandle = a.openVerified(pinB)!!; val bHandle = b.openVerified(pinA)!!
        val sender = AttachmentTransferWorker(a, aHandle) { 10L }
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
        } finally { sender.close(); receiver.close(); a.close(); b.close() }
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
}
