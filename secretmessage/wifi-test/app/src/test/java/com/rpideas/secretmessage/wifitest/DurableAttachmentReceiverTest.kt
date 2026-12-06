package com.rpideas.secretmessage.wifitest

import java.security.MessageDigest
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DurableAttachmentReceiverTest {
    @get:Rule val temp = TemporaryFolder()
    private val key = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")
    private val bytes = byteArrayOf(1, 2, 3, 4, 5)
    private val pin = "aaaaaaaaaaaaaaaa " + "a".repeat(64)
    private val id = "0123456789abcdef0123456789abcdef"
    private fun offer() = AttachmentSignalCodec.Frame.Offer(id, "file.bin", "application/octet-stream", bytes.size.toLong(),
        MessageDigest.getInstance("SHA-256").digest(bytes), false)

    @Test fun lostReceiptReopensCompletedCheckpointWithoutRetransmitting() = runBlocking {
        val root = temp.newFolder("checkpoint")
        for (lostReceipt in listOf(true, false)) {
            val outgoing = LinkedBlockingQueue<String>()
            val channel = VerifiedAttachmentChannel { wire ->
                val frame = AttachmentSignalCodec.decode(wire)
                if (lostReceipt && frame is AttachmentSignalCodec.Frame.Control &&
                    frame.kind == AttachmentSignalCodec.ControlKind.RECEIVED) false else outgoing.offer(wire)
            }
            val handle = channel.openVerified(pin)!!
            val owner = DurableAttachmentReceiver { item -> EncryptedAttachmentCheckpoint(root, { key }, handle, item) }
            var observed: DurableAttachmentReceiver.Result? = null
            val worker = AttachmentTransferWorker(channel, handle, beforeReceipt = owner::commitBeforeReceipt,
                onCompleted = { snapshot ->
                    observed = owner.completed(snapshot) ?: error("completion without durable marker")
                    null
                }, now = { 10L })
            try {
                assertTrue(worker.start())
                assertTrue(channel.receive(AttachmentSignalCodec.encode(offer())))
                withTimeout(5_000) { worker.state.first { it.phase == AttachmentTransferEngine.Phase.OFFER_RECEIVED } }
                assertTrue(worker.resume(true, owner::openTarget))
                val expected = if (lostReceipt) 0L else bytes.size.toLong()
                assertEquals(AttachmentSignalCodec.Frame.Resume(id, expected), AttachmentSignalCodec.decode(outgoing.poll(5, TimeUnit.SECONDS)!!))
                if (lostReceipt) {
                    assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Chunk(id, 0, bytes))))
                    assertEquals(AttachmentSignalCodec.Frame.Progress(id, bytes.size.toLong()),
                        AttachmentSignalCodec.decode(outgoing.poll(5, TimeUnit.SECONDS)!!))
                }
                assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.FINISH))))
                if (!lostReceipt) {
                    assertEquals(AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.RECEIVED),
                        AttachmentSignalCodec.decode(outgoing.poll(5, TimeUnit.SECONDS)!!))
                }
                withTimeout(5_000) { worker.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE } }
                val result = checkNotNull(observed)
                assertEquals(!lostReceipt, result.hadCompletionMarker)
                assertArrayEquals(bytes, result.open().use { it.readBytes() })
                assertTrue(owner.release(worker.state.value))
            } finally { worker.close(); channel.close() }
        }
    }

    @Test fun wrongPeerOrChangedOfferCannotOpenOrEraseCompletedCheckpoint() {
        val root = temp.newFolder("bound")
        val peer = VerifiedAttachmentChannel.Handle(1, "aaaaaaaaaaaaaaaa", "a".repeat(64))
        val initial = EncryptedAttachmentCheckpoint(root, { key }, peer, offer())
        initial.openAppender().use { it.write(bytes) }
        assertTrue(initial.markComplete())
        val changed = offer().copy(name = "different.bin")
        val samePeer = DurableAttachmentReceiver { item -> EncryptedAttachmentCheckpoint(root, { key }, peer, item) }
        assertThrows(java.io.IOException::class.java) { samePeer.openTarget(changed) }
        val changedPeer = peer.copy(peerKey = "b".repeat(64))
        val otherPeer = DurableAttachmentReceiver { item -> EncryptedAttachmentCheckpoint(root, { key }, changedPeer, item) }
        assertThrows(java.io.IOException::class.java) { otherPeer.openTarget(offer()) }
        assertTrue(initial.isComplete())
        assertArrayEquals(bytes, initial.openPrefix().use { it.readBytes() })
    }
    @Test fun maliciousRetryCannotDeleteAnAlreadyCompletedFile() = runBlocking {
        val root = temp.newFolder("complete-misuse")
        val channel = VerifiedAttachmentChannel { true }
        val handle = channel.openVerified(pin)!!
        val checkpoint = EncryptedAttachmentCheckpoint(root, { key }, handle, offer())
        checkpoint.openAppender().use { it.write(bytes) }
        assertTrue(checkpoint.markComplete())
        val owner = DurableAttachmentReceiver { item -> EncryptedAttachmentCheckpoint(root, { key }, handle, item) }
        val worker = AttachmentTransferWorker(channel, handle, beforeReceipt = owner::commitBeforeReceipt, now = { 10L })
        try {
            assertTrue(worker.start())
            assertTrue(channel.receive(AttachmentSignalCodec.encode(offer())))
            withTimeout(5_000) { worker.state.first { it.phase == AttachmentTransferEngine.Phase.OFFER_RECEIVED } }
            assertTrue(worker.resume(true, owner::openTarget))
            withTimeout(5_000) { worker.state.first { it.phase == AttachmentTransferEngine.Phase.RECEIVING } }
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Chunk(id, bytes.size.toLong(), byteArrayOf(9)))))
            withTimeout(5_000) { worker.state.first { it.phase == AttachmentTransferEngine.Phase.FAILED } }
            assertTrue(EncryptedAttachmentCheckpoint(root, { key }, handle, offer()).isComplete())
            assertArrayEquals(bytes, checkpoint.openPrefix().use { it.readBytes() })
        } finally { worker.close(); channel.close() }
    }
    @Test fun resultIsUnavailableBeforeTheCorrectDurableCommit() {
        val root = temp.newFolder("commit-check")
        val peer = VerifiedAttachmentChannel.Handle(1, "aaaaaaaaaaaaaaaa", "a".repeat(64))
        val owner = DurableAttachmentReceiver { item -> EncryptedAttachmentCheckpoint(root, { key }, peer, item) }
        val target = owner.openTarget(offer())
        target.prefix.close()
        target.output.write(bytes)
        target.output.close()
        val done = AttachmentTransferEngine.Snapshot(phase = AttachmentTransferEngine.Phase.COMPLETE, transferId = id)
        assertNull(owner.completed(done))
        assertFalse(owner.commitBeforeReceipt(done.copy(transferId = "f".repeat(32))))
        assertFalse(owner.commitBeforeReceipt(done.copy(outgoing = true)))
        assertTrue(owner.commitBeforeReceipt(done))
        assertArrayEquals(bytes, checkNotNull(owner.completed(done)).open().use { it.readBytes() })
        assertFalse(owner.release(done.copy(phase = AttachmentTransferEngine.Phase.RECEIVING)))
        assertTrue(owner.release(done))
    }
    @Test fun staleCancellationCannotClearANewerTransferOwner() {
        val root = temp.newFolder("stale-owner")
        val peer = VerifiedAttachmentChannel.Handle(1, "aaaaaaaaaaaaaaaa", "a".repeat(64))
        val owner = DurableAttachmentReceiver { item -> EncryptedAttachmentCheckpoint(root, { key }, peer, item) }
        val old = owner.openTarget(offer())
        old.prefix.close()
        old.output.close()
        val paused = AttachmentTransferEngine.Snapshot(phase = AttachmentTransferEngine.Phase.PAUSED, transferId = id)
        assertTrue(owner.release(paused))
        val newerId = "f".repeat(32)
        val next = owner.openTarget(offer().copy(id = newerId))
        next.prefix.close()
        next.output.write(bytes)
        next.output.close()
        old.discard()
        val done = AttachmentTransferEngine.Snapshot(phase = AttachmentTransferEngine.Phase.COMPLETE, transferId = newerId)
        assertTrue(owner.commitBeforeReceipt(done))
        assertArrayEquals(bytes, checkNotNull(owner.completed(done)).open().use { it.readBytes() })
    }
}
