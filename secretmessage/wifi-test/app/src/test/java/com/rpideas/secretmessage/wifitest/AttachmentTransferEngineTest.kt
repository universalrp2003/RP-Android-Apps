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

    @Test fun durableOfferCannotUseLegacyAcceptanceOrReceipt() {
        val sender = AttachmentTransferEngine(bob)
        val receiver = AttachmentTransferEngine(alice)
        var opened = false
        val durable = offer().copy(durable = true)
        val announcement = sender.offer(durable, { opened = true; ByteArrayInputStream(data) }, 0).single()
        receiver.receive(alice, wire(announcement), 1)
        val output = ByteArrayOutputStream()
        assertTrue(receiver.accept(output, {}, 2).isEmpty())
        assertEquals(AttachmentTransferEngine.Phase.OFFER_RECEIVED, receiver.state.phase)
        val cancel = sender.receive(bob, AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.ACCEPT), 2)
        assertEquals(listOf(AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.CANCEL)), cancel)
        assertEquals(AttachmentTransferEngine.Phase.FAILED, sender.state.phase)
        assertFalse(opened)
        sender.receive(bob, AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.RECEIVED), 3)
        assertEquals(AttachmentTransferEngine.Phase.FAILED, sender.state.phase)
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

    @Test fun durableSenderTimeoutDoesNotCancelReceiversResumablePrefix() {
        val sender = AttachmentTransferEngine(bob)
        val receiver = AttachmentTransferEngine(alice)
        var deleted = 0
        val durable = offer().copy(durable = true)
        receiver.receive(alice, wire(sender.offer(durable, { ByteArrayInputStream(data) }, 0).single()), 0)
        val out = ByteArrayOutputStream()
        val reply = receiver.resume(out, ByteArrayInputStream(byteArrayOf()), 0, { deleted++ }, 1).single()
        val chunks = sender.receive(bob, wire(reply), 1).filterIsInstance<AttachmentSignalCodec.Frame.Chunk>()
        assertTrue(chunks.isNotEmpty())
        receiver.receive(alice, wire(chunks.first()), 2)
        // The sender lost progress, but the channel still accepted control messages. A timeout
        // must not be translated to CANCEL, or it would erase the receiver's partial file.
        assertTrue(sender.tick(30_001).isEmpty())
        assertEquals(AttachmentTransferEngine.Phase.FAILED, sender.state.phase)
        assertTrue(receiver.tick(30_002).isEmpty())
        assertEquals(AttachmentTransferEngine.Phase.PAUSED, receiver.state.phase)
        assertEquals(0, deleted)
        assertEquals(chunks.first().data.size, out.size())
        // An actual local cancel still removes the partial.
        assertEquals(AttachmentSignalCodec.ControlKind.CANCEL,
            (receiver.cancel().single() as AttachmentSignalCodec.Frame.Control).kind)
        assertEquals(1, deleted)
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
    @Test fun reconnectResumesFromTheReceiversDurablePrefixWithoutResendingIt() {
        val checkpoint = AttachmentReceiveGuard.MAX_CHUNK
        val sender = AttachmentTransferEngine(bob)
        val receiver = AttachmentTransferEngine(alice)
        val sentOffer = sender.offer(offer(), { ByteArrayInputStream(data) }, 0).single()
        receiver.receive(alice, wire(sentOffer), 1)
        val output = ByteArrayOutputStream().also { it.write(data, 0, checkpoint) }
        val resume = receiver.resume(output, ByteArrayInputStream(data.copyOf(checkpoint)), checkpoint.toLong(), {}, 2).single()
        assertEquals(AttachmentSignalCodec.Frame.Resume(id, checkpoint.toLong()), wire(resume))
        var frames = sender.receive(bob, wire(resume), 3)
        val chunks = frames.filterIsInstance<AttachmentSignalCodec.Frame.Chunk>()
        assertTrue(chunks.isNotEmpty())
        assertEquals(checkpoint.toLong(), chunks.first().offset)
        var iterations = 0
        while (frames.isNotEmpty()) {
            val acknowledgements = frames.flatMap { receiver.receive(alice, wire(it), 4) }
            frames = acknowledgements.flatMap { sender.receive(bob, wire(it), 5) }
            assertTrue(++iterations < 8)
        }
        assertEquals(AttachmentTransferEngine.Phase.COMPLETE, sender.state.phase)
        assertEquals(AttachmentTransferEngine.Phase.COMPLETE, receiver.state.phase)
        assertArrayEquals(data, output.toByteArray())
    }

    @Test fun badPrefixAndForgedCheckpointCannotProduceACompletedTransfer() {
        val sender = AttachmentTransferEngine(bob)
        val receiver = AttachmentTransferEngine(alice)
        val sentOffer = sender.offer(offer(), { ByteArrayInputStream(data) }, 0).single()
        receiver.receive(alice, wire(sentOffer), 1)
        var removed = false
        val output = ByteArrayOutputStream()
        val cancel = receiver.resume(output, ByteArrayInputStream(byteArrayOf(1)), 2, { removed = true }, 2)
        assertEquals(listOf(AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.CANCEL)), cancel)
        assertEquals(AttachmentTransferEngine.Phase.FAILED, receiver.state.phase)
        assertTrue(removed)
        val foreign = AttachmentSignalCodec.Frame.Resume(id, 1L)
        assertTrue(sender.receive(bob.copy(generation = 2), foreign, 3).isEmpty())
        assertTrue(sender.receive(bob, foreign.copy(nextOffset = data.size + 1L), 3).isEmpty())
        assertEquals(AttachmentTransferEngine.Phase.OFFER_SENT, sender.state.phase)
    }

    @Test fun corruptedRetainedPrefixCannotPassFinalHash() {
        val checkpoint = AttachmentReceiveGuard.MAX_CHUNK
        val sender = AttachmentTransferEngine(bob)
        val receiver = AttachmentTransferEngine(alice)
        receiver.receive(alice, wire(sender.offer(offer(), { ByteArrayInputStream(data) }, 0).single()), 1)
        val corrupt = data.copyOf(checkpoint).also { it[0] = (it[0].toInt() xor 1).toByte() }
        val output = ByteArrayOutputStream().also { it.write(corrupt) }
        var removed = false
        var frames = sender.receive(bob, wire(receiver.resume(output, ByteArrayInputStream(corrupt), checkpoint.toLong(), { removed = true }, 2).single()), 3)
        var iterations = 0
        while (frames.isNotEmpty()) {
            val replies = frames.flatMap { receiver.receive(alice, wire(it), 4) }
            frames = replies.flatMap { sender.receive(bob, wire(it), 5) }
            assertTrue(++iterations < 8)
        }
        assertTrue(removed)
        assertEquals(AttachmentTransferEngine.Phase.FAILED, receiver.state.phase)
    }
}
