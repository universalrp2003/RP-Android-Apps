package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import javax.crypto.spec.SecretKeySpec

/** Exercises the protocol and both encrypted stores without a network or Android lifecycle. */
class ResumableAttachmentIntegrationTest {
    @get:Rule val temp = TemporaryFolder()
    private val senderKey = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")
    private val receiverKey = SecretKeySpec(ByteArray(32) { (it + 40).toByte() }, "AES")
    private val alice = VerifiedAttachmentChannel.Handle(1, "aaaaaaaaaaaaaaaa", "a".repeat(64))
    private val bob = VerifiedAttachmentChannel.Handle(1, "bbbbbbbbbbbbbbbb", "b".repeat(64))
    private val payload = ByteArray(16 * 1024 * 3 + 19) { (it * 13).toByte() }

    @Test fun lossAndProcessRestartResumeFromDurableOffsetAndWaitForReceipt() {
        val senderRoot = temp.newFolder("sender")
        val receiverRoot = temp.newFolder("receiver")
        val outbox = EncryptedAttachmentOutbox(senderRoot, { senderKey })
        val queued = outbox.enqueue(bob.peerId + " " + bob.peerKey, "file.bin", "application/octet-stream", false, payload.inputStream())
        var checkpoint = EncryptedAttachmentCheckpoint(receiverRoot, { receiverKey }, alice, queued.offer)
        val sender = AttachmentTransferEngine(bob)
        val receiver = AttachmentTransferEngine(alice)
        val offer = sender.offer(queued.offer, { outbox.open(bob.peerId + " " + bob.peerKey, queued.offer.id) }, 0).single()
        receiver.receive(alice, offer, 1)
        val start = receiver.resume(checkpoint.openAppender(), checkpoint.openPrefix(), checkpoint.offset(), { check(checkpoint.delete()) }, 2).single()
        val burst = sender.receive(bob, start, 3).filterIsInstance<AttachmentSignalCodec.Frame.Chunk>()
        assertTrue(burst.size > 1)
        val acknowledged = receiver.receive(alice, burst.first(), 4).single() as AttachmentSignalCodec.Frame.Progress
        assertEquals(16 * 1024L, acknowledged.nextOffset)
        sender.receive(bob, acknowledged, 5)
        // Both processes disappear. The old session and in-flight frames are gone, but the
        // sender snapshot and receiver prefix survive; no receipt means no outbox deletion.
        sender.close()
        assertTrue(receiver.pauseForDisconnect())
        assertEquals(AttachmentTransferEngine.Phase.PAUSED, receiver.state.phase)
        assertFalse(receiver.reset())
        receiver.close() // pause is distinct from cancellation; the durable prefix survives
        assertEquals(1, EncryptedAttachmentOutbox(senderRoot, { senderKey }).list(bob.peerId + " " + bob.peerKey).size)
        val aliceAgain = alice.copy(generation = 2)
        val bobAgain = bob.copy(generation = 2)
        checkpoint = EncryptedAttachmentCheckpoint(receiverRoot, { receiverKey }, aliceAgain, queued.offer)
        assertEquals(acknowledged.nextOffset, checkpoint.offset())
        val retriedSender = AttachmentTransferEngine(bobAgain)
        val retriedReceiver = AttachmentTransferEngine(aliceAgain)
        retriedReceiver.receive(aliceAgain,
            retriedSender.offer(queued.offer, { outbox.open(bob.peerId + " " + bob.peerKey, queued.offer.id) }, 10).single(), 11)
        val resume = retriedReceiver.resume(checkpoint.openAppender(), checkpoint.openPrefix(), checkpoint.offset(), {}, 12).single()
        var toReceiver = retriedSender.receive(bobAgain, resume, 13)
        val firstChunk = toReceiver.filterIsInstance<AttachmentSignalCodec.Frame.Chunk>().first()
        assertEquals(acknowledged.nextOffset, firstChunk.offset)
        var rounds = 0
        while (toReceiver.isNotEmpty()) {
            val toSender = toReceiver.flatMap { retriedReceiver.receive(aliceAgain, it, 14) }
            toReceiver = toSender.flatMap { retriedSender.receive(bobAgain, it, 15) }
            assertTrue(++rounds < 8)
        }
        assertEquals(AttachmentTransferEngine.Phase.COMPLETE, retriedSender.state.phase)
        assertEquals(AttachmentTransferEngine.Phase.COMPLETE, retriedReceiver.state.phase)
        assertArrayEquals(payload, checkpoint.openPrefix().use { it.readBytes() })
        assertTrue(checkpoint.markComplete())
        assertTrue(EncryptedAttachmentCheckpoint(receiverRoot, { receiverKey }, aliceAgain, queued.offer).isComplete())
        assertTrue(outbox.delete(bob.peerId + " " + bob.peerKey, queued.offer.id))
        assertTrue(outbox.list(bob.peerId + " " + bob.peerKey).isEmpty())
    }
    @Test fun lostReceiptCanBeReissuedWithoutRetransmittingTheCompletedFile() {
        val senderRoot = temp.newFolder("sender-lost-receipt")
        val receiverRoot = temp.newFolder("receiver-lost-receipt")
        val outbox = EncryptedAttachmentOutbox(senderRoot, { senderKey })
        val item = outbox.enqueue(bob.peerId + " " + bob.peerKey, "file.bin", "application/octet-stream", false, payload.inputStream())
        var checkpoint = EncryptedAttachmentCheckpoint(receiverRoot, { receiverKey }, alice, item.offer)
        val sender = AttachmentTransferEngine(bob)
        val receiver = AttachmentTransferEngine(alice)
        receiver.receive(alice, sender.offer(item.offer, { outbox.open(bob.peerId + " " + bob.peerKey, item.offer.id) }, 0).single(), 1)
        var frames = sender.receive(bob, receiver.resume(checkpoint.openAppender(), checkpoint.openPrefix(), 0, {}, 2).single(), 3)
        var withheldReceipt: AttachmentSignalCodec.Frame.Control? = null
        var rounds = 0
        while (frames.isNotEmpty()) {
            val replies = frames.flatMap { receiver.receive(alice, it, 4) }
            withheldReceipt = replies.filterIsInstance<AttachmentSignalCodec.Frame.Control>()
                .firstOrNull { it.kind == AttachmentSignalCodec.ControlKind.RECEIVED } ?: withheldReceipt
            frames = replies.filterNot { it is AttachmentSignalCodec.Frame.Control && it.kind == AttachmentSignalCodec.ControlKind.RECEIVED }
                .flatMap { sender.receive(bob, it, 5) }
            assertTrue(++rounds < 8)
        }
        assertNotNull(withheldReceipt)
        assertEquals(AttachmentTransferEngine.Phase.SENDING, sender.state.phase)
        assertTrue(checkpoint.markComplete())
        sender.close(); receiver.close()
        assertEquals(1, outbox.list(bob.peerId + " " + bob.peerKey).size)

        val aliceAgain = alice.copy(generation = 2)
        val bobAgain = bob.copy(generation = 2)
        checkpoint = EncryptedAttachmentCheckpoint(receiverRoot, { receiverKey }, aliceAgain, item.offer)
        assertTrue(checkpoint.isComplete()) // UI can suppress a second completed item
        val senderAgain = AttachmentTransferEngine(bobAgain)
        val receiverAgain = AttachmentTransferEngine(aliceAgain)
        receiverAgain.receive(aliceAgain, senderAgain.offer(item.offer, { outbox.open(bob.peerId + " " + bob.peerKey, item.offer.id) }, 10).single(), 11)
        val resume = receiverAgain.resume(checkpoint.openAppender(), checkpoint.openPrefix(), checkpoint.offset(), {}, 12).single()
        val finish = senderAgain.receive(bobAgain, resume, 13)
        assertTrue(finish.none { it is AttachmentSignalCodec.Frame.Chunk })
        val receipt = receiverAgain.receive(aliceAgain, finish.single(), 14).single()
        senderAgain.receive(bobAgain, receipt, 15)
        assertEquals(AttachmentTransferEngine.Phase.COMPLETE, senderAgain.state.phase)
        assertTrue(outbox.delete(bob.peerId + " " + bob.peerKey, item.offer.id))
    }
    @Test fun explicitCancellationOfPausedReceiveDeletesItsCheckpoint() {
        val root = temp.newFolder("cancel-paused")
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(payload)
        val offer = AttachmentSignalCodec.Frame.Offer("0123456789abcdef0123456789abcdef", "file.bin",
            "application/octet-stream", payload.size.toLong(), digest, false)
        val checkpoint = EncryptedAttachmentCheckpoint(root, { receiverKey }, alice, offer)
        val receiver = AttachmentTransferEngine(alice)
        receiver.receive(alice, offer, 0)
        receiver.resume(checkpoint.openAppender(), checkpoint.openPrefix(), 0, { check(checkpoint.delete()) }, 1)
        receiver.receive(alice, AttachmentSignalCodec.Frame.Chunk(offer.id, 0, payload.copyOf(10)), 2)
        assertTrue(receiver.pauseForDisconnect())
        assertEquals(10L, EncryptedAttachmentCheckpoint(root, { receiverKey }, alice, offer).offset())
        assertEquals(listOf(AttachmentSignalCodec.Frame.Control(offer.id, AttachmentSignalCodec.ControlKind.CANCEL)), receiver.cancel())
        assertEquals(AttachmentTransferEngine.Phase.CANCELLED, receiver.state.phase)
        assertFalse(root.resolve(offer.id).exists())
        assertTrue(receiver.reset())
    }
    @Test fun ordinaryCacheReceiveCannotBePausedAsIfItWereDurable() {
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(payload)
        val offer = AttachmentSignalCodec.Frame.Offer("0123456789abcdef0123456789abcdef", "file.bin",
            "application/octet-stream", payload.size.toLong(), digest, false)
        val receiver = AttachmentTransferEngine(alice)
        var deleted = false
        receiver.receive(alice, offer, 0)
        receiver.accept(java.io.ByteArrayOutputStream(), { deleted = true }, 1)
        assertFalse(receiver.pauseForDisconnect())
        receiver.close()
        assertTrue(deleted)
    }
    @Test fun stalledCheckpointTransferPausesInsteadOfDiscardingThePrefix() {
        val root = temp.newFolder("timeout-paused")
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(payload)
        val offer = AttachmentSignalCodec.Frame.Offer("0123456789abcdef0123456789abcdef", "file.bin",
            "application/octet-stream", payload.size.toLong(), digest, false)
        val checkpoint = EncryptedAttachmentCheckpoint(root, { receiverKey }, alice, offer)
        val receiver = AttachmentTransferEngine(alice)
        var discarded = false
        receiver.receive(alice, offer, 0)
        receiver.resume(checkpoint.openAppender(), checkpoint.openPrefix(), 0, { discarded = true; check(checkpoint.delete()) }, 1)
        receiver.receive(alice, AttachmentSignalCodec.Frame.Chunk(offer.id, 0, payload.copyOf(10)), 2)
        assertTrue(receiver.tick(30_002).isEmpty())
        assertEquals(AttachmentTransferEngine.Phase.PAUSED, receiver.state.phase)
        assertFalse(discarded)
        assertTrue(receiver.receive(alice, AttachmentSignalCodec.Frame.Control(offer.id, AttachmentSignalCodec.ControlKind.FINISH), 30_003).isEmpty())
        receiver.close()
        assertEquals(10L, EncryptedAttachmentCheckpoint(root, { receiverKey }, alice, offer).offset())
    }
}
