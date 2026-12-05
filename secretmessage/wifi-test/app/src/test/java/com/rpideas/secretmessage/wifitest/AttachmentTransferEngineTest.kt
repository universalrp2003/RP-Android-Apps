package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

class AttachmentTransferEngineTest {
    private val alice = VerifiedAttachmentChannel.Handle(1, "aaaaaaaaaaaaaaaa", "a".repeat(64))
    private val bob = VerifiedAttachmentChannel.Handle(1, "bbbbbbbbbbbbbbbb", "b".repeat(64))
    private val id = "0123456789abcdef0123456789abcdef"
    private val data = ByteArray(AttachmentReceiveGuard.MAX_CHUNK * 2 + 17) { (it * 7).toByte() }
    private fun offer() = AttachmentSignalCodec.Frame.Offer(id, "test.bin", "application/octet-stream", data.size.toLong(),
        MessageDigest.getInstance("SHA-256").digest(data), false)
    private fun wire(frame: AttachmentSignalCodec.Frame) = AttachmentSignalCodec.decode(AttachmentSignalCodec.encode(frame))!!

    @Test fun verifiedPeersTransferOnlyAfterConsentAndAcknowledgements() {
        val sender = AttachmentTransferEngine(bob); val receiver = AttachmentTransferEngine(alice)
        var opens = 0; var deleted = 0; val out = ByteArrayOutputStream()
        val announcement = sender.offer(offer(), { opens++; ByteArrayInputStream(data) }, 10).single()
        assertTrue(receiver.receive(alice.copy(generation = 2), wire(announcement), 11).isEmpty())
        assertEquals(AttachmentTransferEngine.Phase.IDLE, receiver.state.phase)
        assertTrue(receiver.receive(alice, wire(announcement), 11).isEmpty())
        assertEquals(AttachmentTransferEngine.Phase.OFFER_RECEIVED, receiver.state.phase); assertEquals(0, opens)
        var toSender = receiver.accept(out, { deleted++ }, 12)
        var frames = 0
        while (toSender.isNotEmpty()) {
            val toReceiver = toSender.flatMap { sender.receive(bob, wire(it), 13) }
            toSender = toReceiver.flatMap { receiver.receive(alice, wire(it), 13) }
            // Fewer round trips than before: the whole file travels in one burst rather than
            // one chunk per exchange. The bound still catches a protocol that never terminates.
            assertTrue(++frames < 6)
        }
        assertEquals(1, opens); assertEquals(0, deleted); assertArrayEquals(data, out.toByteArray())
        assertEquals(AttachmentTransferEngine.Phase.COMPLETE, sender.state.phase)
        assertEquals(AttachmentTransferEngine.Phase.COMPLETE, receiver.state.phase)
        assertEquals(data.size.toLong(), receiver.state.transferred)
        assertTrue(sender.reset()); assertTrue(receiver.reset())
    }

    @Test fun declineTimeoutAndTransportFailureStopAndRemovePartial() {
        val sender = AttachmentTransferEngine(bob); val receiver = AttachmentTransferEngine(alice)
        var opens = 0; var deleted = 0
        val announcement = sender.offer(offer(), { opens++; ByteArrayInputStream(data) }, 0).single()
        receiver.receive(alice, wire(announcement), 0)
        sender.receive(bob, wire(receiver.decline().single()), 1)
        assertEquals(0, opens); assertEquals(AttachmentTransferEngine.Phase.DECLINED, sender.state.phase)
        sender.reset(); receiver.reset()
        receiver.receive(alice, wire(sender.offer(offer(), { opens++; ByteArrayInputStream(data) }, 10).single()), 10)
        val ack = receiver.accept(ByteArrayOutputStream(), { deleted++ }, 11).single()
        // The pump hands over everything the window allows, which for this small file is all of it.
        val chunks = sender.receive(bob, wire(ack), 11)
        assertTrue(chunks.size > 1)
        receiver.receive(alice, wire(chunks.first()), 11)
        receiver.transportFailed(); assertEquals(1, deleted); assertEquals(AttachmentTransferEngine.Phase.FAILED, receiver.state.phase)
        assertEquals(1, sender.tick(30_011).size); assertEquals(AttachmentTransferEngine.Phase.FAILED, sender.state.phase)
    }

    @Test fun wrongDigestOrOutOfOrderNeverCompleteAndTerminalCancelCannotUndoSuccess() {
        val receiver = AttachmentTransferEngine(alice); var deleted = 0
        receiver.receive(alice, offer(), 0); receiver.accept(ByteArrayOutputStream(), { deleted++ }, 1)
        val bad = AttachmentSignalCodec.Frame.Chunk(id, 1, byteArrayOf(1))
        assertEquals(1, receiver.receive(alice, bad, 2).size); assertEquals(1, deleted)
        assertEquals(AttachmentTransferEngine.Phase.FAILED, receiver.state.phase)
        receiver.receive(alice, AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.CANCEL), 3)
        assertEquals(AttachmentTransferEngine.Phase.FAILED, receiver.state.phase)
    }
}
