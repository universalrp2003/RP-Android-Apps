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

    @Test fun consentWindowedChunksAndVerifiedReceipt() {
        var opens = 0; val sender = AttachmentOutbound(peer, offer(), { opens++; ByteArrayInputStream(data) }, 10)
        val receiver = AttachmentInbound(peer, offer()); val output = ByteArrayOutputStream(); var deleted = 0
        assertNull(sender.nextChunk(11)); assertEquals(0, opens)
        assertFalse(sender.accept(stale, id, 11)); assertEquals(0, opens)
        assertTrue(receiver.accept(output) { deleted++ }); assertTrue(sender.accept(peer, id, 11)); assertEquals(1, opens)
        // The whole (small) file fits in one window, so the sender may run ahead of the receiver.
        // That is the fix: waiting for each acknowledgement capped a transfer at one chunk per RTT.
        val chunks = generateSequence { sender.nextChunk(12) }.toList()
        assertEquals(3, chunks.size)
        assertEquals(listOf(0L, AttachmentReceiveGuard.MAX_CHUNK.toLong(), 2L * AttachmentReceiveGuard.MAX_CHUNK),
            chunks.map { it.offset })
        // Nothing is acknowledged yet, so FINISH must wait even though every byte was read.
        assertNull(sender.finishFrame(12))
        for (chunk in chunks) assertTrue(receiver.chunk(peer, chunk))
        val last = AttachmentSignalCodec.Frame.Progress(id, data.size.toLong())
        assertFalse(sender.acknowledge(stale, last, 12))
        assertFalse(sender.acknowledge(peer, last.copy(nextOffset = last.nextOffset + 1), 12))
        // One cumulative acknowledgement releases everything below it, and a duplicate changes nothing.
        assertTrue(sender.acknowledge(peer, last, 12))
        assertFalse(sender.acknowledge(peer, last, 12))
        assertNull(sender.nextChunk(12))
        assertNotNull(sender.finishFrame(12))
        assertTrue(receiver.complete(peer, id))
        assertFalse(sender.received(stale, id, 12)); assertTrue(sender.received(peer, id, 12))
        assertEquals(AttachmentOutbound.Phase.COMPLETE, sender.phase)
        assertArrayEquals(data, output.toByteArray()); assertEquals(0, deleted)
    }

    @Test fun cancellationDeclineAndTimeoutDoNotOpenOrContinueAFile() {
        var opens = 0; val declined = AttachmentOutbound(peer, offer(), { opens++; ByteArrayInputStream(data) }, 0)
        assertTrue(declined.declined(peer, id)); assertFalse(declined.accept(peer, id, 1)); assertEquals(0, opens)
        // The offer waits ten minutes, not ninety seconds: the other phone only answers when its
        // chat screen is open, and a 90-second offer used to be thrown away while the person was
        // simply somewhere else in the app. Nothing opens a file either way.
        val timedOut = AttachmentOutbound(peer, offer(), { opens++; ByteArrayInputStream(data) }, 0)
        assertFalse(timedOut.expire(90_000))
        assertTrue(timedOut.expire(600_000)); assertFalse(timedOut.accept(peer, id, 600_001)); assertEquals(0, opens)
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
    @Test fun windowNeverExceedsOneMebibyteEvenAfterPartialAcknowledgement() {
        val big = ByteArray(1024 * 1024 + AttachmentReceiveGuard.MAX_CHUNK) { it.toByte() }
        val bigOffer = offer().copy(size = big.size.toLong(), sha256 = MessageDigest.getInstance("SHA-256").digest(big))
        val sender = AttachmentOutbound(peer, bigOffer, { ByteArrayInputStream(big) }, 0)
        try {
            assertTrue(sender.accept(peer, id, 1))
            val first = generateSequence { sender.nextChunk(2) }.toList()
            assertEquals(1024 * 1024, first.sumOf { it.data.size })
            assertNull(sender.nextChunk(2))
            assertTrue(sender.acknowledge(peer, AttachmentSignalCodec.Frame.Progress(id, 1), 3))
            val oneByte = checkNotNull(sender.nextChunk(3))
            assertEquals(1024 * 1024L, oneByte.offset)
            assertEquals(1, oneByte.data.size)
            assertNull(sender.nextChunk(3))
        } finally { sender.close() }
    }
}
