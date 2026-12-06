package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.MessageDigest

class AttachmentInboundTest {
    private val peer = VerifiedAttachmentChannel.Handle(1, "0123456789abcdef", "a".repeat(64))
    private val stale = peer.copy(generation = 2)
    private val id = "0123456789abcdef0123456789abcdef"
    private val data = "sample attachment".toByteArray()
    private fun offer() = AttachmentSignalCodec.Frame.Offer(id, "file.txt", "text/plain", data.size.toLong(),
        MessageDigest.getInstance("SHA-256").digest(data), false)
    private fun chunk(offset: Long = 0, bytes: ByteArray = data, transferId: String = id) =
        AttachmentSignalCodec.Frame.Chunk(transferId, offset, bytes)

    @Test fun noWriteBeforeConsentAndOnlyBoundSessionMayComplete() {
        val inbound = AttachmentInbound(peer, offer()); val out = ByteArrayOutputStream(); var deleted = 0
        assertFalse(inbound.chunk(peer, chunk())); assertEquals(0, out.size())
        assertTrue(inbound.accept(out) { deleted++ })
        assertFalse(inbound.chunk(stale, chunk())); assertFalse(inbound.chunk(peer, chunk(transferId = "b".repeat(32))))
        assertEquals(0, out.size()); assertFalse(inbound.complete(stale, id))
        assertTrue(inbound.chunk(peer, chunk())); assertTrue(inbound.complete(peer, id))
        assertArrayEquals(data, out.toByteArray()); assertEquals(AttachmentInbound.Phase.COMPLETE, inbound.phase)
        inbound.close(); assertEquals(0, deleted); assertFalse(inbound.complete(peer, id))
    }

    @Test fun badChunksOrDigestDeletePartialExactlyOnce() {
        val inbound = AttachmentInbound(peer, offer()); var deleted = 0
        assertTrue(inbound.accept(ByteArrayOutputStream()) { deleted++ })
        assertFalse(inbound.chunk(peer, chunk(offset = 1))); assertEquals(AttachmentInbound.Phase.FAILED, inbound.phase)
        inbound.cancel(); assertEquals(1, deleted)
        val mismatch = AttachmentInbound(peer, offer()); var mismatchDeleted = 0
        assertTrue(mismatch.accept(ByteArrayOutputStream()) { mismatchDeleted++ })
        assertTrue(mismatch.chunk(peer, chunk(bytes = ByteArray(data.size))))
        assertFalse(mismatch.complete(peer, id)); assertEquals(1, mismatchDeleted)
    }

    @Test fun declineCancelAndCloseFailureCannotPublishPartialData() {
        val declined = AttachmentInbound(peer, offer()); assertTrue(declined.decline())
        assertFalse(declined.accept(ByteArrayOutputStream()) { }); assertEquals(AttachmentInbound.Phase.DECLINED, declined.phase)
        val cancelled = AttachmentInbound(peer, offer()); var deleted = 0
        assertTrue(cancelled.accept(ByteArrayOutputStream()) { deleted++ }); cancelled.close(); cancelled.close()
        assertEquals(1, deleted); assertEquals(AttachmentInbound.Phase.CANCELLED, cancelled.phase)
        val brokenOutput = object : ByteArrayOutputStream() { override fun close() { throw IOException() } }
        val broken = AttachmentInbound(peer, offer()); var brokenDeleted = 0
        assertTrue(broken.accept(brokenOutput) { brokenDeleted++ }); assertTrue(broken.chunk(peer, chunk()))
        assertFalse(broken.complete(peer, id)); assertEquals(1, brokenDeleted); assertEquals(AttachmentInbound.Phase.FAILED, broken.phase)
        val cleanup = AttachmentInbound(peer, offer())
        assertTrue(cleanup.accept(ByteArrayOutputStream()) { throw IOException() }); cleanup.cancel()
        assertTrue(cleanup.cleanupFailed)
    }
    @Test fun pauseCloseFailurePreservesPartialUntilExplicitCancellation() {
        val inbound = AttachmentInbound(peer, offer())
        var discarded = 0
        val output = object : ByteArrayOutputStream() { override fun close() { throw IOException("disk error") } }
        assertTrue(inbound.resume(output, data.copyOf(0).inputStream(), 0) { discarded++ })
        assertTrue(inbound.chunk(peer, chunk(bytes = data.copyOf(2))))
        assertFalse(inbound.pause())
        assertEquals(AttachmentInbound.Phase.PAUSED, inbound.phase)
        assertEquals(0, discarded)
        assertFalse(inbound.complete(peer, id))
        inbound.cancel()
        assertEquals(1, discarded)
        assertEquals(AttachmentInbound.Phase.CANCELLED, inbound.phase)
    }
}
