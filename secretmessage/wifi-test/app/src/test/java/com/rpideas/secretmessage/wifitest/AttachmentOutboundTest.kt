package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

class AttachmentOutboundTest {
    private val peer = VerifiedAttachmentChannel.Handle(1, "0123456789abcdef", "a".repeat(64))
    private val stale = peer.copy(generation = 2)
    private val id = "0123456789abcdef0123456789abcdef"
    private val data = ByteArray(AttachmentReceiveGuard.MAX_CHUNK * 2 + 53) { it.toByte() }
    private fun offer() = AttachmentSignalCodec.Frame.Offer(id, "file.bin", "application/octet-stream", data.size.toLong(),
        MessageDigest.getInstance("SHA-256").digest(data), false)

    @Test fun consentOneChunkAtATimeAndVerifiedReceipt() {
        var opens = 0; val sender = AttachmentOutbound(peer, offer(), { opens++; ByteArrayInputStream(data) }, 10)
        val receiver = AttachmentInbound(peer, offer()); val output = ByteArrayOutputStream(); var deleted = 0
        assertNull(sender.nextChunk(11)); assertEquals(0, opens)
        assertFalse(sender.accept(stale, id, 11)); assertEquals(0, opens)
        assertTrue(receiver.accept(output) { deleted++ }); assertTrue(sender.accept(peer, id, 11)); assertEquals(1, opens)
        var count = 0
        while (true) {
            val chunk = sender.nextChunk(12) ?: break
            count++
            assertNull(sender.nextChunk(12)) // backpressure until the exact ACK
            assertTrue(receiver.chunk(peer, chunk))
            val ack = AttachmentSignalCodec.Frame.Progress(id, chunk.offset + chunk.data.size)
            assertFalse(sender.acknowledge(stale, ack, 12))
            assertFalse(sender.acknowledge(peer, ack.copy(nextOffset = ack.nextOffset + 1), 12))
            assertTrue(sender.acknowledge(peer, ack, 12))
            assertFalse(sender.acknowledge(peer, ack, 12))
        }
        assertEquals(3, count)
        assertNotNull(sender.finishFrame(12))
        assertTrue(receiver.complete(peer, id))
        assertFalse(sender.received(stale, id, 12)); assertTrue(sender.received(peer, id, 12))
        assertEquals(AttachmentOutbound.Phase.COMPLETE, sender.phase)
        assertArrayEquals(data, output.toByteArray()); assertEquals(0, deleted)
    }

    @Test fun cancellationDeclineAndTimeoutDoNotOpenOrContinueAFile() {
        var opens = 0; val declined = AttachmentOutbound(peer, offer(), { opens++; ByteArrayInputStream(data) }, 0)
        assertTrue(declined.declined(peer, id)); assertFalse(declined.accept(peer, id, 1)); assertEquals(0, opens)
        val timedOut = AttachmentOutbound(peer, offer(), { opens++; ByteArrayInputStream(data) }, 0)
        assertTrue(timedOut.expire(90_000)); assertFalse(timedOut.accept(peer, id, 90_001)); assertEquals(0, opens)
        val cancelled = AttachmentOutbound(peer, offer(), { ByteArrayInputStream(data) }, 0)
        assertTrue(cancelled.accept(peer, id, 1)); assertNotNull(cancelled.nextChunk(2))
        cancelled.cancel(); assertEquals(AttachmentOutbound.Phase.CANCELLED, cancelled.phase)
        assertFalse(cancelled.acknowledge(peer, AttachmentSignalCodec.Frame.Progress(id, 1), 3))
    }

    @Test fun changedShortOrExtendedSnapshotCannotFinish() {
        for (wrong in listOf(data.copyOf(data.size - 1), data + byteArrayOf(1), ByteArray(data.size))) {
            val sender = AttachmentOutbound(peer, offer(), { ByteArrayInputStream(wrong) }, 0)
            assertTrue(sender.accept(peer, id, 1))
            while (true) {
                val chunk = sender.nextChunk(2) ?: break
                assertTrue(sender.acknowledge(peer, AttachmentSignalCodec.Frame.Progress(id, chunk.offset + chunk.data.size), 2))
            }
            assertNull(sender.finishFrame(2)); assertEquals(AttachmentOutbound.Phase.FAILED, sender.phase)
        }
    }
}
