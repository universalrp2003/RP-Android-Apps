package com.rpideas.secretmessage.wifitest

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

/** Worker-level exercises of the peer-bound encrypted queue and receive checkpoints. */
class DurableAttachmentOutboxWorkerTest {
    @get:Rule val temp = TemporaryFolder()
    private val pinA = "aaaaaaaaaaaaaaaa " + "a".repeat(64)
    private val pinB = "bbbbbbbbbbbbbbbb " + "b".repeat(64)
    private val senderKey = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")
    private val receiverKey = SecretKeySpec(ByteArray(32) { (it + 40).toByte() }, "AES")

    @Test fun savedFileRequiresRecipientConsentBeforeOpeningAndReceiptsFollowDurableCommit() = runBlocking {
        val wires = LinkedBlockingQueue<Pair<Int, String>>()
        val a = VerifiedAttachmentChannel { wires.offer(0 to it) }
        val b = VerifiedAttachmentChannel { wires.offer(1 to it) }
        val ah = a.openVerified(pinB)!!; val bh = b.openVerified(pinA)!!
        val outbox = EncryptedAttachmentOutbox(temp.newFolder(), { senderKey })
        val root = temp.newFolder()
        val bytes = ByteArray(8192) { it.toByte() }
        val item = outbox.enqueue(pinB, "photo.jpg", "image/jpeg", false, bytes.inputStream(), 86_400L)
        val owner = DurableAttachmentReceiver { offer -> EncryptedAttachmentCheckpoint(root, { receiverKey }, bh, offer) }
        val sender = AttachmentTransferWorker(a, ah, queuedOutbox = { outbox }, now = { 1L })
        val receiver = AttachmentTransferWorker(b, bh, beforeReceipt = owner::commitBeforeReceipt,
            autoDurableTarget = owner::openTarget, autoDurableReceipt = { owner.alreadyReceived(it) },
            onCompleted = { state -> checkNotNull(owner.completed(state)); check(owner.release(state)); null },
            now = { 1L }, autoAcceptDurable = false)
        try {
            assertTrue(sender.start()); assertTrue(receiver.start())
            val capability = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 9, 1, 1))
            assertTrue(a.receiveCapability(ah, capability)); assertTrue(sender.wakeOutbox())
            val offer = wires.poll(5, TimeUnit.SECONDS) ?: error("offer missing")
            assertEquals(0, offer.first); assertTrue(b.receive(offer.second))
            withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.OFFER_RECEIVED && it.durable } }
            assertTrue(outbox.list(pinB).any { it.offer.id == item.offer.id })
            assertTrue(root.listFiles().orEmpty().isEmpty())
            assertNull("No response before explicit consent", wires.poll(150, TimeUnit.MILLISECONDS))
            assertTrue(receiver.acceptDurable("f".repeat(32)))
            assertNull("A stale selection cannot accept a new offer", wires.poll(150, TimeUnit.MILLISECONDS))
            assertTrue(root.listFiles().orEmpty().isEmpty())
            assertTrue(receiver.acceptDurable(item.offer.id))
            var rounds = 0
            while (true) {
                val (side, wire) = wires.poll(5, TimeUnit.SECONDS) ?: error("transfer stalled")
                val frame = AttachmentSignalCodec.decode(wire)
                if (side == 0) assertTrue(b.receive(wire)) else {
                    if (frame is AttachmentSignalCodec.Frame.Control && frame.kind == AttachmentSignalCodec.ControlKind.RECEIVED) {
                        assertNotNull("Receipt must follow durable commit", EncryptedAttachmentCheckpoint.completed(root, { receiverKey }, pinA).singleOrNull())
                        assertTrue(outbox.list(pinB).isNotEmpty())
                        assertTrue(a.receive(wire)); break
                    }
                    assertTrue(a.receive(wire))
                }
                assertTrue(++rounds < 30)
            }
            withTimeout(5_000) { while (outbox.list(pinB).isNotEmpty()) kotlinx.coroutines.delay(10) }
            val saved = EncryptedAttachmentCheckpoint.completed(root, { receiverKey }, pinA).single()
            assertEquals(86_400L, saved.lifetimeSeconds)
            assertArrayEquals(bytes, EncryptedAttachmentCheckpoint.openCompleted(root, { receiverKey }, pinA, saved).use { it.readBytes() })
        } finally { sender.close(); receiver.close(); a.close(); b.close() }
    }

    @Test fun quietSameSessionAutomaticallyRetriesFromTheDurablePrefix() = runBlocking {
        val clock = java.util.concurrent.atomic.AtomicLong(1)
        val wires = LinkedBlockingQueue<Pair<Int, String>>()
        val a = VerifiedAttachmentChannel { wires.offer(0 to it) }
        val b = VerifiedAttachmentChannel { wires.offer(1 to it) }
        val senderHandle = a.openVerified(pinB)!!
        val receiverHandle = b.openVerified(pinA)!!
        val outbox = EncryptedAttachmentOutbox(temp.newFolder(), { senderKey })
        val root = temp.newFolder()
        val bytes = ByteArray(25_000) { it.toByte() }
        val item = outbox.enqueue(pinB, "file.bin", "application/octet-stream", false, bytes.inputStream())
        val owner = DurableAttachmentReceiver { offer -> EncryptedAttachmentCheckpoint(root, { receiverKey }, receiverHandle, offer) }
        val sender = AttachmentTransferWorker(a, senderHandle, queuedOutbox = { outbox }, tickIntervalMillis = 10, now = clock::get)
        val receiver = AttachmentTransferWorker(b, receiverHandle, beforeReceipt = owner::commitBeforeReceipt,
            autoDurableTarget = owner::openTarget, releasePaused = owner::release,
            onCompleted = { snapshot -> checkNotNull(owner.completed(snapshot)); check(owner.release(snapshot)); null },
            tickIntervalMillis = 10, now = clock::get)
        fun next(): Pair<Int, AttachmentSignalCodec.Frame> {
            val (side, wire) = wires.poll(5, TimeUnit.SECONDS) ?: error("transfer stalled")
            return side to checkNotNull(AttachmentSignalCodec.decode(wire))
        }
        try {
            assertTrue(sender.start()); assertTrue(receiver.start())
            val capability = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 9, 1, 1))
            assertTrue(a.receiveCapability(senderHandle, capability)); assertTrue(sender.wakeOutbox())
            val firstOffer = next(); assertEquals(0, firstOffer.first)
            assertEquals(item.offer.id, (firstOffer.second as AttachmentSignalCodec.Frame.Offer).id)
            assertTrue(b.receive(AttachmentSignalCodec.encode(firstOffer.second)))
            val resume = next(); assertEquals(AttachmentSignalCodec.Frame.Resume(item.offer.id, 0), resume.second)
            assertTrue(a.receive(AttachmentSignalCodec.encode(resume.second)))
            val first = next(); assertEquals(0, first.first)
            val chunk = first.second as AttachmentSignalCodec.Frame.Chunk
            assertEquals(0L, chunk.offset)
            assertTrue(b.receive(AttachmentSignalCodec.encode(chunk)))
            // Drop all outstanding traffic, including progress, but leave the channels open.
            withTimeout(5_000) { receiver.state.first { it.transferred == chunk.data.size.toLong() } }
            clock.set(30_001)
            withTimeout(5_000) { sender.state.first { it.phase == AttachmentTransferEngine.Phase.FAILED } }
            withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.PAUSED } }
            wires.clear()
            clock.set(40_002)
            val retry = next(); assertEquals(0, retry.first)
            assertEquals(item.offer.id, (retry.second as AttachmentSignalCodec.Frame.Offer).id)
            assertTrue(b.receive(AttachmentSignalCodec.encode(retry.second)))
            val recovered = next(); assertEquals(1, recovered.first)
            assertEquals(AttachmentSignalCodec.Frame.Resume(item.offer.id, chunk.data.size.toLong()), recovered.second)
            assertTrue(a.receive(AttachmentSignalCodec.encode(recovered.second)))
            var rounds = 0
            while (true) {
                val (side, frame) = next()
                assertTrue(if (side == 0) b.receive(AttachmentSignalCodec.encode(frame)) else a.receive(AttachmentSignalCodec.encode(frame)))
                if (side == 1 && frame is AttachmentSignalCodec.Frame.Control && frame.kind == AttachmentSignalCodec.ControlKind.RECEIVED) break
                assertTrue(++rounds < 20)
            }
            withTimeout(5_000) {
                while (outbox.list(pinB).isNotEmpty()) kotlinx.coroutines.delay(10)
            }
            val saved = EncryptedAttachmentCheckpoint.completed(root, { receiverKey }, pinA).single()
            assertArrayEquals(bytes, EncryptedAttachmentCheckpoint.openCompleted(root, { receiverKey }, pinA, saved).use { it.readBytes() })
        } finally { sender.close(); receiver.close(); a.close(); b.close() }
    }

    @Test fun expiredReceiveReplaysReceiptWithoutRestoringOrRepublishingBytes() = runBlocking {
        val outbox = EncryptedAttachmentOutbox(temp.newFolder(), { senderKey })
        val data = byteArrayOf(2, 4, 6)
        val item = outbox.enqueue(pinB, "file.bin", "application/octet-stream", false, data.inputStream())
        val root = temp.newFolder()
        val wires = LinkedBlockingQueue<Pair<Int, String>>()
        val a = VerifiedAttachmentChannel { wires.offer(0 to it) }
        val b = VerifiedAttachmentChannel { wires.offer(1 to it) }
        val senderHandle = a.openVerified(pinB)!!
        val receiverHandle = b.openVerified(pinA)!!
        val old = EncryptedAttachmentCheckpoint(root, { receiverKey }, receiverHandle, item.offer, nowMillis = { 0L })
        old.openAppender().use { it.write(data) }
        assertTrue(old.markComplete()); assertTrue(old.expireIfDue(10_080_000L))
        val owner = DurableAttachmentReceiver { offer -> EncryptedAttachmentCheckpoint(root, { receiverKey }, receiverHandle, offer) }
        var published = false
        val sender = AttachmentTransferWorker(a, senderHandle, queuedOutbox = { outbox }, now = { 10L })
        val receiver = AttachmentTransferWorker(b, receiverHandle, beforeReceipt = owner::commitBeforeReceipt,
            autoDurableTarget = { error("expired bytes must not be reopened") },
            autoDurableReceipt = { owner.alreadyReceived(it, 10_080_000L) },
            onCompleted = { published = true; null }, now = { 10L })
        try {
            assertTrue(sender.start()); assertTrue(receiver.start())
            val capability = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 9, 1, 1))
            assertTrue(a.receiveCapability(senderHandle, capability)); assertTrue(sender.wakeOutbox())
            val offer = wires.poll(5, TimeUnit.SECONDS)!!
            assertEquals(0, offer.first); assertTrue(b.receive(offer.second))
            val receipt = wires.poll(5, TimeUnit.SECONDS)!!
            assertEquals(1, receipt.first)
            assertEquals(AttachmentSignalCodec.Frame.Control(item.offer.id, AttachmentSignalCodec.ControlKind.ALREADY_RECEIVED),
                AttachmentSignalCodec.decode(receipt.second))
            assertTrue(a.receive(receipt.second))
            withTimeout(5_000) { sender.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE } }
            assertTrue(outbox.list(pinB).isEmpty())
            assertFalse(published)
            assertFalse(java.io.File(root, "${item.offer.id}/data").exists())
            assertNull(wires.poll(150, TimeUnit.MILLISECONDS))
        } finally { sender.close(); receiver.close(); a.close(); b.close() }
    }

    @Test fun crossingOutboxOffersDeliverBothEvenWhenBusyArrivesFirst() = runBlocking {
        val clock = java.util.concurrent.atomic.AtomicLong(1)
        val wires = LinkedBlockingQueue<Pair<Int, String>>()
        val a = VerifiedAttachmentChannel { wires.offer(0 to it) }
        val b = VerifiedAttachmentChannel { wires.offer(1 to it) }
        val ah = a.openVerified(pinB)!!; val bh = b.openVerified(pinA)!!
        val aOut = EncryptedAttachmentOutbox(temp.newFolder(), { senderKey })
        val bOut = EncryptedAttachmentOutbox(temp.newFolder(), { receiverKey })
        val aBytes = byteArrayOf(1, 2, 3); val bBytes = byteArrayOf(7, 8, 9)
        val aItem = aOut.enqueue(pinB, "a.bin", "application/octet-stream", false, aBytes.inputStream())
        val bItem = bOut.enqueue(pinA, "b.bin", "application/octet-stream", false, bBytes.inputStream())
        assertNotEquals(aItem.offer.id, bItem.offer.id)
        val aRoot = temp.newFolder(); val bRoot = temp.newFolder()
        val aOwner = DurableAttachmentReceiver { offer -> EncryptedAttachmentCheckpoint(aRoot, { senderKey }, ah, offer) }
        val bOwner = DurableAttachmentReceiver { offer -> EncryptedAttachmentCheckpoint(bRoot, { receiverKey }, bh, offer) }
        fun worker(channel: VerifiedAttachmentChannel, handle: VerifiedAttachmentChannel.Handle,
                   store: EncryptedAttachmentOutbox, owner: DurableAttachmentReceiver) =
            AttachmentTransferWorker(channel, handle, queuedOutbox = { store }, beforeReceipt = owner::commitBeforeReceipt,
                autoDurableTarget = owner::openTarget, autoDurableReceipt = { owner.alreadyReceived(it) },
                releasePaused = owner::release, retireDurableIncoming = true,
                onCompleted = { snapshot -> checkNotNull(owner.completed(snapshot)); check(owner.release(snapshot)); null },
                tickIntervalMillis = 10, now = clock::get)
        val aw = worker(a, ah, aOut, aOwner); val bw = worker(b, bh, bOut, bOwner)
        try {
            assertTrue(aw.start()); assertTrue(bw.start())
            val capability = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 9, 1, 1))
            assertTrue(a.receiveCapability(ah, capability)); assertTrue(b.receiveCapability(bh, capability))
            assertTrue(aw.wakeOutbox()); assertTrue(bw.wakeOutbox())
            val first = checkNotNull(wires.poll(5, TimeUnit.SECONDS)); val second = checkNotNull(wires.poll(5, TimeUnit.SECONDS))
            val offers = listOf(first, second).associateBy { it.first }
            val smallerSide = if (aItem.offer.id < bItem.offer.id) 0 else 1
            val largerSide = 1 - smallerSide
            fun deliver(side: Int, wire: String) = if (side == 0) b.receive(wire) else a.receive(wire)
            // Force the more difficult ordering: BUSY reaches the losing sender before it sees
            // the winner's offer. Its item must remain on disk until the later real receipt.
            assertTrue(deliver(largerSide, checkNotNull(offers[largerSide]).second))
            val busy = checkNotNull(wires.poll(5, TimeUnit.SECONDS))
            assertEquals(smallerSide, busy.first)
            assertEquals(AttachmentSignalCodec.ControlKind.BUSY,
                (AttachmentSignalCodec.decode(busy.second) as AttachmentSignalCodec.Frame.Control).kind)
            assertTrue(deliver(busy.first, busy.second))
            val losingWorker = if (largerSide == 0) aw else bw
            withTimeout(5_000) { losingWorker.state.first { it.phase == AttachmentTransferEngine.Phase.FAILED } }
            assertEquals(1, if (largerSide == 0) aOut.list(pinB).size else bOut.list(pinA).size)
            assertTrue(deliver(smallerSide, checkNotNull(offers[smallerSide]).second))
            val firstReceipt = java.util.concurrent.atomic.AtomicBoolean(false)
            withTimeout(10_000) {
                while (aOut.list(pinB).isNotEmpty() || bOut.list(pinA).isNotEmpty()) {
                    val event = wires.poll(100, TimeUnit.MILLISECONDS)
                    if (event != null) {
                        val frame = AttachmentSignalCodec.decode(event.second)
                        assertTrue(deliver(event.first, event.second))
                        if (frame is AttachmentSignalCodec.Frame.Control && frame.kind == AttachmentSignalCodec.ControlKind.RECEIVED && firstReceipt.compareAndSet(false, true)) {
                            clock.set(20_000)
                        }
                    } else kotlinx.coroutines.delay(5)
                }
            }
            val aReceived = EncryptedAttachmentCheckpoint.completed(aRoot, { senderKey }, pinB).single()
            val bReceived = EncryptedAttachmentCheckpoint.completed(bRoot, { receiverKey }, pinA).single()
            assertArrayEquals(bBytes, EncryptedAttachmentCheckpoint.openCompleted(aRoot, { senderKey }, pinB, aReceived).use { it.readBytes() })
            assertArrayEquals(aBytes, EncryptedAttachmentCheckpoint.openCompleted(bRoot, { receiverKey }, pinA, bReceived).use { it.readBytes() })
        } finally { aw.close(); bw.close(); a.close(); b.close() }
    }

    @Test fun completedQueuedSendDoesNotBlockAnImmediateIncomingOffer() = runBlocking {
        val outbox = EncryptedAttachmentOutbox(temp.newFolder(), { senderKey })
        val item = outbox.enqueue(pinB, "out.bin", "application/octet-stream", false, byteArrayOf(1).inputStream())
        val root = temp.newFolder()
        val wires = LinkedBlockingQueue<String>()
        val channel = VerifiedAttachmentChannel { wires.offer(it) }
        val handle = channel.openVerified(pinB)!!
        val owner = DurableAttachmentReceiver { offer -> EncryptedAttachmentCheckpoint(root, { senderKey }, handle, offer) }
        val worker = AttachmentTransferWorker(channel, handle, queuedOutbox = { outbox },
            beforeReceipt = owner::commitBeforeReceipt, autoDurableTarget = owner::openTarget,
            autoDurableReceipt = { owner.alreadyReceived(it) }, tickIntervalMillis = 60_000, now = { 1L })
        try {
            assertTrue(worker.start())
            val capability = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 9, 1, 1))
            assertTrue(channel.receiveCapability(handle, capability)); assertTrue(worker.wakeOutbox())
            val sentOffer = AttachmentSignalCodec.decode(checkNotNull(wires.poll(5, TimeUnit.SECONDS))) as AttachmentSignalCodec.Frame.Offer
            assertEquals(item.offer.id, sentOffer.id)
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(sentOffer.id,
                AttachmentSignalCodec.ControlKind.ALREADY_RECEIVED))))
            withTimeout(5_000) { worker.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE } }
            assertTrue(outbox.list(pinB).isEmpty())
            // No timer runs between receipt and offer; the incoming offer must not get BUSY.
            val incoming = sentOffer.copy(id = if (sentOffer.id == "0".repeat(32)) "1".repeat(32) else "0".repeat(32))
            assertTrue(channel.receive(AttachmentSignalCodec.encode(incoming)))
            assertEquals(AttachmentSignalCodec.Frame.Resume(incoming.id, 0),
                AttachmentSignalCodec.decode(checkNotNull(wires.poll(5, TimeUnit.SECONDS))))
        } finally { worker.close(); channel.close() }
    }

    @Test fun retryWithNoCurrentOfferWakesTheMatchingQueue() {
        val outbox = EncryptedAttachmentOutbox(temp.newFolder(), { senderKey })
        val item = outbox.enqueue(pinB, "file.bin", "application/octet-stream", false, byteArrayOf(4).inputStream())
        val wires = LinkedBlockingQueue<String>()
        val channel = VerifiedAttachmentChannel { wires.offer(it) }
        val handle = channel.openVerified(pinB)!!
        val worker = AttachmentTransferWorker(channel, handle, queuedOutbox = { outbox },
            tickIntervalMillis = 60_000, now = { 1L })
        try {
            assertTrue(worker.start())
            val capability = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 9, 1, 1))
            assertTrue(channel.receiveCapability(handle, capability))
            assertTrue(worker.retryOutbox())
            val offer = AttachmentSignalCodec.decode(checkNotNull(wires.poll(5, TimeUnit.SECONDS))) as AttachmentSignalCodec.Frame.Offer
            assertEquals(item.offer.id, offer.id)
        } finally { worker.close(); channel.close() }
    }

    @Test fun oldPeerAndChangedKeyCannotReceiveTheWaitingQueue() {
        val store = EncryptedAttachmentOutbox(temp.newFolder(), { senderKey })
        val item = store.enqueue(pinB, "file.bin", "application/octet-stream", false, byteArrayOf(1, 2).inputStream())
        val wires = LinkedBlockingQueue<String>()
        val channel = VerifiedAttachmentChannel { wires.offer(it) }
        val first = channel.openVerified(pinB)!!
        val worker = AttachmentTransferWorker(channel, first, queuedOutbox = { store }, now = { 10L })
        try {
            assertTrue(worker.start())
            assertTrue(worker.wakeOutbox())
            assertNull(wires.poll(300, TimeUnit.MILLISECONDS))
            assertEquals(listOf(item.offer.id), store.list(pinB).map { it.offer.id })
        } finally { worker.close(); channel.close() }
        val changed = VerifiedAttachmentChannel { wires.offer(it) }
        val changedPin = "bbbbbbbbbbbbbbbb " + "c".repeat(64)
        val handle = changed.openVerified(changedPin)!!
        val newWorker = AttachmentTransferWorker(changed, handle, queuedOutbox = { store }, now = { 10L })
        try {
            assertTrue(newWorker.start())
            val capability = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 9, 1, 1))
            assertTrue(changed.receiveCapability(handle, capability))
            assertTrue(newWorker.wakeOutbox())
            assertNull(wires.poll(300, TimeUnit.MILLISECONDS))
            assertEquals(1, store.list(pinB).size)
        } finally { newWorker.close(); changed.close() }
    }

    @Test fun legacyAcceptCannotDeleteAQueuedSnapshotEvenIfCapabilityWasAdvertised() = runBlocking {
        val store = EncryptedAttachmentOutbox(temp.newFolder(), { senderKey })
        val item = store.enqueue(pinB, "file.bin", "application/octet-stream", false, byteArrayOf(1, 2).inputStream())
        val wires = LinkedBlockingQueue<String>()
        val channel = VerifiedAttachmentChannel { wires.offer(it) }
        val handle = channel.openVerified(pinB)!!
        val capability = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 9, 1, 1))
        assertTrue(channel.receiveCapability(handle, capability))
        val worker = AttachmentTransferWorker(channel, handle, queuedOutbox = { store }, now = { 10L })
        try {
            assertTrue(worker.start()); assertTrue(worker.wakeOutbox())
            val offer = AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!) as AttachmentSignalCodec.Frame.Offer
            assertTrue(offer.durable)
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(offer.id, AttachmentSignalCodec.ControlKind.ACCEPT))))
            assertEquals(AttachmentSignalCodec.Frame.Control(offer.id, AttachmentSignalCodec.ControlKind.CANCEL),
                AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!))
            withTimeout(5_000) { worker.state.first { it.phase == AttachmentTransferEngine.Phase.FAILED } }
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(offer.id, AttachmentSignalCodec.ControlKind.RECEIVED))))
            assertEquals(listOf(item.offer.id), store.list(pinB).map { it.offer.id })
        } finally { worker.close(); channel.close() }
    }

    @Test fun durableQueuedItemsAdvanceOnlyAfterMatchingReceipts() = runBlocking {
        val queue = LinkedBlockingQueue<Pair<Int, String>>()
        val a = VerifiedAttachmentChannel { queue.offer(0 to it) }
        val b = VerifiedAttachmentChannel { queue.offer(1 to it) }
        val aHandle = a.openVerified(pinB)!!
        val bHandle = b.openVerified(pinA)!!
        val outbox = EncryptedAttachmentOutbox(temp.newFolder(), { senderKey })
        val receiverRoot = temp.newFolder()
        val first = outbox.enqueue(pinB, "one.bin", "application/octet-stream", false, byteArrayOf(1, 2, 3).inputStream())
        val second = outbox.enqueue(pinB, "voice.m4a", "audio/mp4", true, byteArrayOf(4, 5, 6).inputStream())
        val remaining = mutableSetOf(first.offer.id, second.offer.id)
        val owner = DurableAttachmentReceiver { offer -> EncryptedAttachmentCheckpoint(receiverRoot, { receiverKey }, bHandle, offer) }
        val completed = java.util.concurrent.CountDownLatch(2)
        val sender = AttachmentTransferWorker(a, aHandle, queuedOutbox = { outbox }, now = { 10L })
        val receiver = AttachmentTransferWorker(b, bHandle, beforeReceipt = owner::commitBeforeReceipt,
            onCompleted = { snapshot ->
                checkNotNull(owner.completed(snapshot))
                check(owner.release(snapshot))
                completed.countDown()
                null
            }, now = { 10L })
        try {
            assertTrue(sender.start()); assertTrue(receiver.start())
            assertTrue(a.announceResume(aHandle))
            assertTrue(b.receiveCapability(bHandle, queue.poll(5, TimeUnit.SECONDS)!!.second))
            assertTrue(b.announceResume(bHandle))
            assertTrue(a.receiveCapability(aHandle, queue.poll(5, TimeUnit.SECONDS)!!.second))
            assertTrue(sender.wakeOutbox())
            repeat(2) {
                val message = queue.poll(5, TimeUnit.SECONDS) ?: error("waiting offer missing")
                assertEquals(0, message.first)
                val offer = AttachmentSignalCodec.decode(message.second) as AttachmentSignalCodec.Frame.Offer
                assertTrue(offer.id in remaining)
                assertTrue(b.receive(message.second))
                withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.OFFER_RECEIVED } }
                assertTrue(receiver.resume(b.peerSupportsResume(bHandle), owner::openTarget))
                var rounds = 0
                while (true) {
                    val frame = queue.poll(5, TimeUnit.SECONDS) ?: error("queued transfer stalled")
                    val decoded = AttachmentSignalCodec.decode(frame.second)
                    if (frame.first == 0) assertTrue(b.receive(frame.second))
                    else {
                        if (decoded is AttachmentSignalCodec.Frame.Control && decoded.kind == AttachmentSignalCodec.ControlKind.RECEIVED) {
                            // Receipt is the boundary: the item still exists until the sender sees it.
                            assertTrue(outbox.list(pinB).any { it.offer.id == offer.id })
                            assertTrue(receiver.reset())
                            assertTrue(a.receive(frame.second))
                            break
                        }
                        assertTrue(a.receive(frame.second))
                    }
                    assertTrue(++rounds < 20)
                }
                withTimeout(5_000) { sender.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE && it.transferId == offer.id } }
                remaining.remove(offer.id)
                assertEquals(remaining, outbox.list(pinB).map { it.offer.id }.toSet())
            }
            assertTrue(completed.await(5, TimeUnit.SECONDS))
            assertEquals(2, EncryptedAttachmentCheckpoint.completed(receiverRoot, { receiverKey }, pinA).size)
            assertTrue(outbox.list(pinB).isEmpty())
        } finally { sender.close(); receiver.close(); a.close(); b.close() }
    }

    @Test fun failedOfferRetainsSnapshotAndCanBeExplicitlyRetried() = runBlocking {
        val store = EncryptedAttachmentOutbox(temp.newFolder(), { senderKey })
        val item = store.enqueue(pinB, "file.bin", "application/octet-stream", false, byteArrayOf(7).inputStream())
        val ready = java.util.concurrent.atomic.AtomicBoolean(false)
        val wires = LinkedBlockingQueue<String>()
        val channel = VerifiedAttachmentChannel { ready.get() && wires.offer(it) }
        val handle = channel.openVerified(pinB)!!
        val capability = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 9, 1, 1))
        assertTrue(channel.receiveCapability(handle, capability))
        val worker = AttachmentTransferWorker(channel, handle, queuedOutbox = { store }, now = { 10L })
        try {
            assertTrue(worker.start()); assertTrue(worker.wakeOutbox())
            withTimeout(5_000) { worker.state.first { it.phase == AttachmentTransferEngine.Phase.FAILED } }
            assertEquals(listOf(item.offer.id), store.list(pinB).map { it.offer.id })
            ready.set(true)
            assertTrue(worker.retryOutbox())
            val retried = AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!) as AttachmentSignalCodec.Frame.Offer
            assertEquals(item.offer.id, retried.id)
            assertEquals(1, store.list(pinB).size)
        } finally { worker.close(); channel.close() }
    }
    @Test fun lostReceiptRetainsOutboxAndReissuesAfterReconnection() = runBlocking {
        val outbox = EncryptedAttachmentOutbox(temp.newFolder(), { senderKey })
        val root = temp.newFolder()
        val payload = ByteArray(20_000) { it.toByte() }
        val item = outbox.enqueue(pinB, "file.bin", "application/octet-stream", false, payload.inputStream())
        for (lost in listOf(true, false)) {
            val wires = LinkedBlockingQueue<Pair<Int, String>>()
            val receiptAttempted = java.util.concurrent.CountDownLatch(1)
            val a = VerifiedAttachmentChannel { wires.offer(0 to it) }
            val b = VerifiedAttachmentChannel { encoded ->
                val frame = AttachmentSignalCodec.decode(encoded)
                if (frame is AttachmentSignalCodec.Frame.Control && frame.kind == AttachmentSignalCodec.ControlKind.RECEIVED) {
                    receiptAttempted.countDown()
                    if (lost) false else wires.offer(1 to encoded)
                } else wires.offer(1 to encoded)
            }
            val aHandle = a.openVerified(pinB)!!
            val bHandle = b.openVerified(pinA)!!
            val owner = DurableAttachmentReceiver { offer -> EncryptedAttachmentCheckpoint(root, { receiverKey }, bHandle, offer) }
            val sender = AttachmentTransferWorker(a, aHandle, queuedOutbox = { outbox }, now = { 10L })
            val receiver = AttachmentTransferWorker(b, bHandle, beforeReceipt = owner::commitBeforeReceipt,
                onCompleted = { snapshot -> checkNotNull(owner.completed(snapshot)); null }, now = { 10L })
            try {
                assertTrue(sender.start()); assertTrue(receiver.start())
                assertTrue(a.announceResume(aHandle))
                assertTrue(b.receiveCapability(bHandle, wires.poll(5, TimeUnit.SECONDS)!!.second))
                assertTrue(b.announceResume(bHandle))
                assertTrue(a.receiveCapability(aHandle, wires.poll(5, TimeUnit.SECONDS)!!.second))
                assertTrue(sender.wakeOutbox())
                val offer = wires.poll(5, TimeUnit.SECONDS) ?: error("offer missing")
                assertEquals(item.offer.id, (AttachmentSignalCodec.decode(offer.second) as AttachmentSignalCodec.Frame.Offer).id)
                assertTrue(b.receive(offer.second))
                withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.OFFER_RECEIVED } }
                assertTrue(receiver.resume(b.peerSupportsResume(bHandle), owner::openTarget))
                var chunks = 0
                var count = 0
                while (true) {
                    val wire = wires.poll(5, TimeUnit.SECONDS) ?: error("retry transfer stalled")
                    val frame = AttachmentSignalCodec.decode(wire.second)
                    if (frame is AttachmentSignalCodec.Frame.Chunk) chunks++
                    if (wire.first == 0) assertTrue(b.receive(wire.second)) else assertTrue(a.receive(wire.second))
                    if (frame is AttachmentSignalCodec.Frame.Control && frame.kind == AttachmentSignalCodec.ControlKind.FINISH && lost) {
                        assertTrue(receiptAttempted.await(5, TimeUnit.SECONDS))
                        break
                    }
                    if (frame is AttachmentSignalCodec.Frame.Control && frame.kind == AttachmentSignalCodec.ControlKind.RECEIVED) break
                    assertTrue(++count < 20)
                }
                withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE } }
                if (lost) {
                    assertTrue(chunks > 0)
                    assertEquals(1, outbox.list(pinB).size)
                } else {
                    assertEquals(0, chunks) // completed receiver prefix is reused in its entirety
                    withTimeout(5_000) { sender.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE } }
                    assertTrue(outbox.list(pinB).isEmpty())
                }
                val completed = EncryptedAttachmentCheckpoint.completed(root, { receiverKey }, pinA).single()
                assertArrayEquals(payload, EncryptedAttachmentCheckpoint.openCompleted(root, { receiverKey }, pinA, completed).use { it.readBytes() })
            } finally { sender.close(); receiver.close(); a.close(); b.close() }
        }
    }
    @Test fun retiringAQueuedItemCannotResetANewerOrdinaryTransfer() = runBlocking {
        val outbox = EncryptedAttachmentOutbox(temp.newFolder(), { senderKey })
        val bytes = byteArrayOf(1, 2, 3)
        val queued = outbox.enqueue(pinB, "queued.bin", "application/octet-stream", false, bytes.inputStream())
        val wires = LinkedBlockingQueue<String>()
        val channel = VerifiedAttachmentChannel { wires.offer(it) }
        val handle = channel.openVerified(pinB)!!
        val capability = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 9, 1, 1))
        assertTrue(channel.receiveCapability(handle, capability))
        val delivered = java.util.concurrent.atomic.AtomicInteger(0)
        val worker = AttachmentTransferWorker(channel, handle, queuedOutbox = { outbox },
            onDelivered = { delivered.incrementAndGet() }, tickIntervalMillis = 60_000L, now = { 10L })
        suspend fun finishOffer(id: String, durable: Boolean) {
            val answer = if (durable) AttachmentSignalCodec.Frame.Resume(id, 0)
                else AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.ACCEPT)
            assertTrue(channel.receive(AttachmentSignalCodec.encode(answer)))
            val chunk = AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!) as AttachmentSignalCodec.Frame.Chunk
            assertEquals(id, chunk.id)
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Progress(id, bytes.size.toLong()))))
            assertEquals(AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.FINISH),
                AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!))
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.RECEIVED))))
            withTimeout(5_000) { worker.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE && it.transferId == id } }
        }
        try {
            assertTrue(worker.start()); assertTrue(worker.wakeOutbox())
            assertEquals(queued.offer.id, (AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!) as AttachmentSignalCodec.Frame.Offer).id)
            finishOffer(queued.offer.id, durable = true)
            assertTrue(outbox.list(pinB).isEmpty())
            assertTrue(worker.reset())
            val id = "f".repeat(32)
            val ordinary = queued.offer.copy(id = id, durable = false)
            assertTrue(worker.offer(ordinary) { bytes.inputStream() })
            assertEquals(id, (AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!) as AttachmentSignalCodec.Frame.Offer).id)
            assertTrue(worker.wakeOutbox())
            finishOffer(id, durable = false)
            assertTrue(worker.wakeOutbox())
            // Barrier: posting another normal offer while COMPLETE cannot send; it also waits for
            // the prior wake on the worker. The ordinary completion must remain available to UI.
            assertTrue(worker.offer(ordinary) { bytes.inputStream() })
            assertNull(wires.poll(300, TimeUnit.MILLISECONDS))
            assertEquals(AttachmentTransferEngine.Phase.COMPLETE, worker.state.value.phase)
            assertEquals(id, worker.state.value.transferId)
            assertEquals(1, delivered.get())
        } finally { worker.close(); channel.close() }
    }
    @Test fun retryingFailedQueuedItemCannotResetNewerCompletedTransfer() = runBlocking {
        val outbox = EncryptedAttachmentOutbox(temp.newFolder(), { senderKey })
        val bytes = byteArrayOf(8)
        val queued = outbox.enqueue(pinB, "queued.bin", "application/octet-stream", false, bytes.inputStream())
        val ready = java.util.concurrent.atomic.AtomicBoolean(false)
        val wires = LinkedBlockingQueue<String>()
        val channel = VerifiedAttachmentChannel { ready.get() && wires.offer(it) }
        val handle = channel.openVerified(pinB)!!
        val capability = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 9, 1, 1))
        assertTrue(channel.receiveCapability(handle, capability))
        val worker = AttachmentTransferWorker(channel, handle, queuedOutbox = { outbox },
            tickIntervalMillis = 60_000L, now = { 10L })
        try {
            assertTrue(worker.start()); assertTrue(worker.wakeOutbox())
            withTimeout(5_000) { worker.state.first { it.phase == AttachmentTransferEngine.Phase.FAILED } }
            assertTrue(worker.reset())
            ready.set(true)
            val id = "e".repeat(32)
            val ordinary = queued.offer.copy(id = id, durable = false)
            assertTrue(worker.offer(ordinary) { bytes.inputStream() })
            assertEquals(id, (AttachmentSignalCodec.decode(wires.poll(5, TimeUnit.SECONDS)!!) as AttachmentSignalCodec.Frame.Offer).id)
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.ACCEPT))))
            assertNotNull(wires.poll(5, TimeUnit.SECONDS))
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Progress(id, 1))))
            assertNotNull(wires.poll(5, TimeUnit.SECONDS))
            assertTrue(channel.receive(AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.RECEIVED))))
            withTimeout(5_000) { worker.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE && it.transferId == id } }
            assertTrue(worker.retryOutbox())
            assertTrue(worker.offer(ordinary) { bytes.inputStream() }) // worker queue barrier
            assertNull(wires.poll(300, TimeUnit.MILLISECONDS))
            assertEquals(id, worker.state.value.transferId)
            assertEquals(AttachmentTransferEngine.Phase.COMPLETE, worker.state.value.phase)
            assertEquals(listOf(queued.offer.id), outbox.list(pinB).map { it.offer.id })
        } finally { worker.close(); channel.close() }
    }
    @Test fun workerQueueResumesFromDurablePrefixAfterChannelLoss() = runBlocking {
        val outbox = EncryptedAttachmentOutbox(temp.newFolder(), { senderKey })
        val root = temp.newFolder()
        val payload = ByteArray(50_000) { (it * 7).toByte() }
        val item = outbox.enqueue(pinB, "file.bin", "application/octet-stream", false, payload.inputStream())
        for (interrupted in listOf(true, false)) {
            val wires = LinkedBlockingQueue<Pair<Int, String>>()
            val a = VerifiedAttachmentChannel { wires.offer(0 to it) }
            val b = VerifiedAttachmentChannel { wires.offer(1 to it) }
            val aHandle = a.openVerified(pinB)!!
            val bHandle = b.openVerified(pinA)!!
            val owner = DurableAttachmentReceiver { offer -> EncryptedAttachmentCheckpoint(root, { receiverKey }, bHandle, offer) }
            val sender = AttachmentTransferWorker(a, aHandle, queuedOutbox = { outbox }, now = { 10L })
            val receiver = AttachmentTransferWorker(b, bHandle, beforeReceipt = owner::commitBeforeReceipt,
                onCompleted = { snapshot -> checkNotNull(owner.completed(snapshot)); null }, now = { 10L })
            try {
                assertTrue(sender.start()); assertTrue(receiver.start())
                assertTrue(a.announceResume(aHandle))
                assertTrue(b.receiveCapability(bHandle, wires.poll(5, TimeUnit.SECONDS)!!.second))
                assertTrue(b.announceResume(bHandle))
                assertTrue(a.receiveCapability(aHandle, wires.poll(5, TimeUnit.SECONDS)!!.second))
                assertTrue(sender.wakeOutbox())
                val sentOffer = wires.poll(5, TimeUnit.SECONDS) ?: error("offer missing")
                assertTrue(b.receive(sentOffer.second))
                withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.OFFER_RECEIVED } }
                assertTrue(receiver.resume(b.peerSupportsResume(bHandle), owner::openTarget))
                var firstChunkOffset: Long? = null
                var firstDelivered = false
                var count = 0
                while (true) {
                    val wire = wires.poll(5, TimeUnit.SECONDS) ?: error("transfer stalled")
                    val frame = AttachmentSignalCodec.decode(wire.second)
                    if (frame is AttachmentSignalCodec.Frame.Chunk) {
                        if (firstChunkOffset == null) firstChunkOffset = frame.offset
                        if (interrupted && firstDelivered) continue // frames in flight are lost
                        firstDelivered = true
                    }
                    if (wire.first == 0) assertTrue(b.receive(wire.second)) else assertTrue(a.receive(wire.second))
                    if (interrupted && frame is AttachmentSignalCodec.Frame.Progress) {
                        assertEquals(16 * 1024L, frame.nextOffset)
                        break
                    }
                    if (frame is AttachmentSignalCodec.Frame.Control && frame.kind == AttachmentSignalCodec.ControlKind.RECEIVED) break
                    assertTrue(++count < 30)
                }
                assertEquals(if (interrupted) 0L else 16 * 1024L, firstChunkOffset)
                if (interrupted) {
                    // Channel closure, not explicit cancel: the worker must retain the prefix.
                    b.close(); a.close()
                    withTimeout(5_000) { receiver.state.first { it.phase == AttachmentTransferEngine.Phase.PAUSED } }
                    assertEquals(1, outbox.list(pinB).size)
                    assertEquals(16 * 1024L, EncryptedAttachmentCheckpoint(root, { receiverKey }, bHandle, item.offer).offset())
                } else {
                    withTimeout(5_000) { sender.state.first { it.phase == AttachmentTransferEngine.Phase.COMPLETE } }
                    assertTrue(outbox.list(pinB).isEmpty())
                    val saved = EncryptedAttachmentCheckpoint.completed(root, { receiverKey }, pinA).single()
                    assertArrayEquals(payload, EncryptedAttachmentCheckpoint.openCompleted(root, { receiverKey }, pinA, saved).use { it.readBytes() })
                }
            } finally { sender.close(); receiver.close(); a.close(); b.close() }
        }
    }
}
