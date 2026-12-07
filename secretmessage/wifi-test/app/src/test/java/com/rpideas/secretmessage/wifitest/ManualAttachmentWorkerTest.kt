package com.rpideas.secretmessage.wifitest

import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Exercises real serial workers, encrypted stores and transfer frames, without Android. */
class ManualAttachmentWorkerTest {
    @get:Rule val temp = TemporaryFolder()
    private val aPin = "aaaaaaaaaaaaaaaa " + "a".repeat(64)
    private val bPin = "bbbbbbbbbbbbbbbb " + "b".repeat(64)
    private val aKey = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")
    private val bKey = SecretKeySpec(ByteArray(32) { (it + 40).toByte() }, "AES")
    private val manual = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 9, 1, 2))
    private val resume = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 9, 1, 1))

    @Test fun severalOffersDoNotTransferUntilRequestedAndOtherOffersRemainVisible() = runBlocking {
        val clock = AtomicLong(1)
        val wires = LinkedBlockingQueue<Pair<Int, String>>()
        val a = VerifiedAttachmentChannel { wires.offer(0 to it) }
        val b = VerifiedAttachmentChannel { wires.offer(1 to it) }
        val ah = a.openVerified(bPin)!!; val bh = b.openVerified(aPin)!!
        val outbox = EncryptedAttachmentOutbox(temp.newFolder(), { aKey })
        val bOutbox = EncryptedAttachmentOutbox(temp.newFolder(), { bKey })
        val aOffers = EncryptedAttachmentOffers(temp.newFolder(), { aKey })
        val offerRoot = temp.newFolder()
        val bOffers = EncryptedAttachmentOffers(offerRoot, { bKey })
        val checkpointRoot = temp.newFolder()
        val owner = DurableAttachmentReceiver { offer -> EncryptedAttachmentCheckpoint(checkpointRoot, { bKey }, bh, offer) }
        val first = outbox.enqueue(bPin, "first.bin", "application/octet-stream", false, byteArrayOf(1, 2, 3).inputStream())
        val second = outbox.enqueue(bPin, "second.bin", "application/octet-stream", false, byteArrayOf(4, 5, 6).inputStream())
        val sender = AttachmentTransferWorker(a, ah, queuedOutbox = { outbox }, manualOffers = { aOffers }, tickIntervalMillis = 10, now = clock::get)
        val receiver = AttachmentTransferWorker(b, bh, queuedOutbox = { bOutbox }, manualOffers = { bOffers },
            beforeReceipt = owner::commitBeforeReceipt, autoDurableTarget = owner::openTarget,
            onCompleted = { snapshot -> checkNotNull(owner.completed(snapshot)); check(owner.release(snapshot)); null },
            retireDurableIncoming = true, tickIntervalMillis = 10, now = clock::get)
        fun deliver(side: Int, wire: String) = if (side == 0) b.receive(wire) else a.receive(wire)
        try {
            assertTrue(sender.start()); assertTrue(receiver.start())
            assertTrue(a.receiveCapability(ah, manual)); assertTrue(a.receiveCapability(ah, resume))
            assertTrue(b.receiveCapability(bh, manual)); assertTrue(b.receiveCapability(bh, resume))
            assertTrue(sender.wakeOutbox())
            repeat(2) {
                val (side, wire) = wires.poll(5, TimeUnit.SECONDS) ?: error("missing announcement")
                val offer = AttachmentSignalCodec.decode(wire) as AttachmentSignalCodec.Frame.Offer
                assertEquals(0, side); assertTrue(offer.manifest); assertTrue(deliver(side, wire))
            }
            withTimeout(5_000) { while (bOffers.list(aPin).size != 2) delay(10) }
            assertEquals(AttachmentTransferEngine.Phase.IDLE, sender.state.value.phase)
            assertEquals(AttachmentTransferEngine.Phase.IDLE, receiver.state.value.phase)
            assertNull(wires.poll(150, TimeUnit.MILLISECONDS)) // no chunks or requests before the tap
            // The request survives reopening and names just one of the two offers.
            assertTrue(EncryptedAttachmentOffers(offerRoot, { bKey }).request(aPin, second.offer.id))
            assertTrue(receiver.wakeManual())
            withTimeout(10_000) {
                while (outbox.list(bPin).any { it.offer.id == second.offer.id }) {
                    val (side, wire) = wires.poll(1, TimeUnit.SECONDS) ?: continue
                    assertTrue(deliver(side, wire))
                }
            }
            assertEquals(listOf(first.offer.id), outbox.list(bPin).map { it.offer.id })
            val received = EncryptedAttachmentCheckpoint.completed(checkpointRoot, { bKey }, aPin).single()
            assertEquals(second.offer.id, received.id)
            assertArrayEquals(byteArrayOf(4, 5, 6), EncryptedAttachmentCheckpoint.openCompleted(checkpointRoot, { bKey }, aPin, received).use { it.readBytes() })
            withTimeout(5_000) { while (bOffers.list(aPin).any { it.offer.id == second.offer.id }) delay(10) }
            assertEquals(first.offer.id, bOffers.list(aPin).single().offer.id)
        } finally { sender.close(); receiver.close(); a.close(); b.close() }
    }

    @Test fun oldCapabilityDoesNotCauseAutomaticSendToAnOldReceiver() = runBlocking {
        val clock = AtomicLong(1); val wires = LinkedBlockingQueue<String>()
        val channel = VerifiedAttachmentChannel { wires.offer(it) }
        val handle = channel.openVerified(bPin)!!
        val outbox = EncryptedAttachmentOutbox(temp.newFolder(), { aKey })
        outbox.enqueue(bPin, "private.bin", "application/octet-stream", false, byteArrayOf(1).inputStream())
        val offers = EncryptedAttachmentOffers(temp.newFolder(), { aKey })
        val worker = AttachmentTransferWorker(channel, handle, queuedOutbox = { outbox }, manualOffers = { offers }, tickIntervalMillis = 10, now = clock::get)
        try {
            assertTrue(worker.start()); assertTrue(channel.receiveCapability(handle, resume)); assertTrue(worker.wakeOutbox())
            assertNull(wires.poll(200, TimeUnit.MILLISECONDS))
            assertEquals(AttachmentTransferEngine.Phase.IDLE, worker.state.value.phase)
            assertEquals(1, outbox.list(bPin).size)
        } finally { worker.close(); channel.close() }
    }

    @Test fun cancelledWaitingFileIsRemovedAndWithdrawalIsSent() = runBlocking {
        val wires = LinkedBlockingQueue<String>(); val channel = VerifiedAttachmentChannel { wires.offer(it) }
        val handle = channel.openVerified(bPin)!!
        val outbox = EncryptedAttachmentOutbox(temp.newFolder(), { aKey })
        val item = outbox.enqueue(bPin, "cancel.bin", "application/octet-stream", false, byteArrayOf(1).inputStream())
        val offers = EncryptedAttachmentOffers(temp.newFolder(), { aKey })
        val worker = AttachmentTransferWorker(channel, handle, queuedOutbox = { outbox }, manualOffers = { offers }, now = { 1 })
        val result = LinkedBlockingQueue<Boolean>()
        try {
            assertTrue(worker.start()); assertTrue(channel.receiveCapability(handle, manual))
            assertTrue(worker.cancelQueued(item.offer.id) { result.offer(it) })
            assertEquals(true, result.poll(5, TimeUnit.SECONDS)); assertTrue(outbox.list(bPin).isEmpty())
            val withdrawn = AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!)
            assertEquals(AttachmentSignalCodec.Frame.Control(item.offer.id, AttachmentSignalCodec.ControlKind.WITHDRAW), withdrawn)
        } finally { worker.close(); channel.close() }
    }
    @Test fun autoOffStopsNewAutomaticAcceptanceButPreservesExplicitChoice() = runBlocking {
        val wires = LinkedBlockingQueue<String>(); val channel = VerifiedAttachmentChannel { wires.offer(it) }
        val handle = channel.openVerified(aPin)!!
        val incoming = EncryptedAttachmentOffers(temp.newFolder(), { bKey })
        val outgoing = EncryptedAttachmentOutbox(temp.newFolder(), { bKey })
        val source = EncryptedAttachmentOutbox(temp.newFolder(), { aKey })
        val item = source.enqueue(bPin, "file.bin", "application/octet-stream", false, byteArrayOf(4).inputStream())
        val automatic = AtomicBoolean(false)
        val root = temp.newFolder()
        val owner = DurableAttachmentReceiver { offer -> EncryptedAttachmentCheckpoint(root, { bKey }, handle, offer) }
        val worker = AttachmentTransferWorker(channel, handle, queuedOutbox = { outgoing }, manualOffers = { incoming },
            automaticDownload = automatic::get, beforeReceipt = owner::commitBeforeReceipt,
            autoDurableTarget = owner::openTarget, tickIntervalMillis = 10, now = { 1 })
        try {
            assertTrue(worker.start()); assertTrue(channel.receiveCapability(handle, manual))
            assertTrue(channel.receive(AttachmentSignalCodec.encode(item.offer.copy(manifest = true))))
            withTimeout(5_000) { while (incoming.list(aPin).isEmpty()) delay(10) }
            assertNull(wires.poll(100, TimeUnit.MILLISECONDS))
            automatic.set(true); assertTrue(worker.wakeManual())
            assertEquals(AttachmentSignalCodec.Frame.Control(item.offer.id, AttachmentSignalCodec.ControlKind.REQUEST),
                AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!))
            assertFalse(incoming.list(aPin).single().requested) // auto is not a permanent manual tap
            automatic.set(false)
            assertTrue(channel.receive(AttachmentSignalCodec.encode(item.offer)))
            assertEquals(AttachmentSignalCodec.Frame.Control(item.offer.id, AttachmentSignalCodec.ControlKind.BUSY),
                AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!))
            assertEquals(AttachmentTransferEngine.Phase.IDLE, worker.state.value.phase)
            assertTrue(incoming.request(aPin, item.offer.id))
            assertTrue(channel.receive(AttachmentSignalCodec.encode(item.offer)))
            assertEquals(AttachmentSignalCodec.Frame.Resume(item.offer.id, 0),
                AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!))
        } finally { worker.close(); channel.close() }
    }
    @Test fun clearBarrierRefusesEnabledTransfersAndCancelsBeforeCleanup() {
        val wires = LinkedBlockingQueue<String>(); val channel = VerifiedAttachmentChannel { wires.offer(it) }
        val handle = channel.openVerified(bPin)!!
        val outbox = EncryptedAttachmentOutbox(temp.newFolder(), { aKey })
        val item = outbox.enqueue(bPin, "active.bin", "application/octet-stream", false, byteArrayOf(1, 2).inputStream())
        val offers = EncryptedAttachmentOffers(temp.newFolder(), { aKey })
        val enabled = AtomicBoolean(true)
        val worker = AttachmentTransferWorker(channel, handle, queuedOutbox = { outbox }, manualOffers = { offers },
            enabled = enabled::get, now = { 1 })
        val results = LinkedBlockingQueue<Boolean>()
        var cleaned = false
        try {
            assertTrue(worker.start()); assertTrue(channel.receiveCapability(handle, manual)); assertTrue(channel.receiveCapability(handle, resume))
            assertTrue(worker.wakeOutbox()); assertNotNull(wires.poll(5, TimeUnit.SECONDS))
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(item.offer.id, AttachmentSignalCodec.ControlKind.REQUEST))))
            assertNotNull(wires.poll(5, TimeUnit.SECONDS))
            assertTrue(worker.quiesceForClear(cleanup = { cleaned = true; true }) { results.offer(it) })
            assertEquals(false, results.poll(5, TimeUnit.SECONDS)); assertFalse(cleaned)
            enabled.set(false)
            assertTrue(worker.quiesceForClear(cleanup = { cleaned = true; true }) { results.offer(it) })
            assertEquals(true, results.poll(5, TimeUnit.SECONDS)); assertTrue(cleaned)
            assertEquals(AttachmentSignalCodec.Frame.Control(item.offer.id, AttachmentSignalCodec.ControlKind.CANCEL),
                AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!))
            assertEquals(AttachmentTransferEngine.Phase.IDLE, worker.state.value.phase)
            assertEquals(1, outbox.allForPeer(bPin).size) // barrier never claims it erased the stored snapshot
        } finally { worker.close(); channel.close() }
    }

    @Test fun cancellingAnActiveOfferClosesItBeforeRemovingTheQueueItem() = runBlocking {
        val wires = LinkedBlockingQueue<String>(); val channel = VerifiedAttachmentChannel { wires.offer(it) }
        val handle = channel.openVerified(bPin)!!
        val outbox = EncryptedAttachmentOutbox(temp.newFolder(), { aKey })
        val item = outbox.enqueue(bPin, "active.bin", "application/octet-stream", false, byteArrayOf(1, 2).inputStream())
        val offers = EncryptedAttachmentOffers(temp.newFolder(), { aKey })
        val worker = AttachmentTransferWorker(channel, handle, queuedOutbox = { outbox }, manualOffers = { offers }, now = { 1 })
        val result = LinkedBlockingQueue<Boolean>()
        try {
            assertTrue(worker.start()); assertTrue(channel.receiveCapability(handle, manual)); assertTrue(channel.receiveCapability(handle, resume))
            assertTrue(worker.wakeOutbox())
            val manifest = AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!) as AttachmentSignalCodec.Frame.Offer
            assertTrue(manifest.manifest)
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(item.offer.id, AttachmentSignalCodec.ControlKind.REQUEST))))
            val transfer = AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!) as AttachmentSignalCodec.Frame.Offer
            assertFalse(transfer.manifest)
            assertTrue(worker.cancelQueued(item.offer.id) { result.offer(it) })
            assertEquals(AttachmentSignalCodec.Frame.Control(item.offer.id, AttachmentSignalCodec.ControlKind.CANCEL),
                AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!))
            assertEquals(AttachmentSignalCodec.Frame.Control(item.offer.id, AttachmentSignalCodec.ControlKind.WITHDRAW),
                AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!))
            assertEquals(true, result.poll(5, TimeUnit.SECONDS)); assertTrue(outbox.list(bPin).isEmpty())
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(item.offer.id, AttachmentSignalCodec.ControlKind.REQUEST))))
            assertEquals(AttachmentSignalCodec.Frame.Control(item.offer.id, AttachmentSignalCodec.ControlKind.WITHDRAW),
                AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!))
        } finally { worker.close(); channel.close() }
    }
}
