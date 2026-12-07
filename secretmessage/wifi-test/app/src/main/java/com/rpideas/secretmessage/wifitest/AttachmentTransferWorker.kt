package com.rpideas.secretmessage.wifitest

import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Serializes a transfer engine and its verified MLS channel on one worker.
 * The caller owns private snapshots, storage limits, UI consent,
 * and final save/delete actions. The receiver target factory runs only after explicit accept().
 */
internal class AttachmentTransferWorker(
    private val channel: VerifiedAttachmentChannel,
    private val handle: VerifiedAttachmentChannel.Handle,
    private val afterClose: () -> Unit = {},
    private val onCompleted: (AttachmentTransferEngine.Snapshot) -> String? = { null },
    private val onDelivered: (AttachmentTransferEngine.Snapshot) -> Unit = {},
    private val beforeReceipt: ((AttachmentTransferEngine.Snapshot) -> Boolean)? = null,
    /** Optional standing consent for durable offers, evaluated and opened on this worker. */
    private val autoDurableTarget: ((AttachmentSignalCodec.Frame.Offer) -> ResumeTarget)? = null,
    /** Return true only after authenticating a committed expiry tombstone for this exact offer. */
    private val autoDurableReceipt: ((AttachmentSignalCodec.Frame.Offer) -> Boolean)? = null,
    /** Releases the previous receiver owner before reopening a paused checkpoint in this session. */
    private val releasePaused: ((AttachmentTransferEngine.Snapshot) -> Boolean)? = null,
    /** A receiver owner can release terminal state after commit failures and cancellation. */
    private val onTerminal: ((AttachmentTransferEngine.Snapshot) -> Unit)? = null,
    /** Durable completions already have a persistent inbox row and need no panel acknowledgement. */
    private val retireDurableIncoming: Boolean = false,
    /** Opt-in only: open Keystore/storage on this worker, never on the UI thread. */
    private val queuedOutbox: (() -> EncryptedAttachmentOutbox)? = null,
    private val enabled: () -> Boolean = { true },
    private val tickIntervalMillis: Long = 1_000L,
    /** False requires an explicit local Accept for each new durable offer. */
    private val autoAcceptDurable: Boolean = true,
    private val onQueueDelivered: () -> Unit = {},
    /** When installed, announcements and requests persist separately from the transfer engine. */
    private val manualOffers: (() -> EncryptedAttachmentOffers)? = null,
    private val automaticDownload: () -> Boolean = { false },
    private val alreadyComplete: (AttachmentSignalCodec.Frame.Offer) -> Boolean = { false },
    private val onOffersChanged: () -> Unit = {},
    private val now: () -> Long,
) : VerifiedAttachmentChannel.Listener, AutoCloseable {
    data class ReceiveTarget(val output: OutputStream, val discard: () -> Unit)
    data class ResumeTarget(val output: OutputStream, val prefix: InputStream, val checkpoint: Long,
                            val discard: () -> Unit)
    init { require((autoDurableTarget == null && autoDurableReceipt == null) || beforeReceipt != null) { "Durable receive requires a commit hook" } }
    private val worker = Executors.newSingleThreadScheduledExecutor()
    private val engine = AttachmentTransferEngine(handle)
    private val closed = AtomicBoolean(false)
    private val incomingQueued = AtomicInteger(0)
    private val overflow = AtomicBoolean(false)
    private val mutableState = MutableStateFlow(engine.state)
    val state: StateFlow<AttachmentTransferEngine.Snapshot> = mutableState.asStateFlow()
    private val mutableIssue = MutableStateFlow<String?>(null)
    val issue: StateFlow<String?> = mutableIssue.asStateFlow()

    /**
     * Say why a file was refused before any transfer started. Used by the early size check, so the
     * chat can show the real number instead of asking the person to guess it.
     */
    fun reportIssue(text: String) { mutableIssue.value = text }
    private val preparingFlag = AtomicBoolean(false)
    private val mutablePreparing = MutableStateFlow(false)
    val preparing: StateFlow<Boolean> = mutablePreparing.asStateFlow()
    @Volatile var cleanupFailed = false
        private set
    private var timer: ScheduledFuture<*>? = null
    private var completionHandled = false
    private val peerPin = "${handle.peerId} ${handle.peerKey}"
    private var queueStore: EncryptedAttachmentOutbox? = null
    private var queuedId: String? = null
    private var queueDelivered = false
    private var queueStopped = false
    private var nextQueueCheck = 0L
    private var timeoutRetryAt: Long? = null
    private var offerStore: EncryptedAttachmentOffers? = null
    private val requestedByPeer = mutableSetOf<String>()
    private val seenOffers = mutableSetOf<String>()
    private val completedOffers = mutableSetOf<String>()
    private var nextManualCheck = 0L
    private fun offers() = offerStore ?: checkNotNull(manualOffers).invoke().also { offerStore = it }
    private fun completed(offer: AttachmentSignalCodec.Frame.Offer): Boolean =
        offer.id in completedOffers || alreadyComplete(offer).also { if (it) completedOffers.add(offer.id) }

    /** Only attach once and only to the current verified session. */
    fun start(): Boolean {
        if (closed.get() || timer != null || tickIntervalMillis <= 0 || !channel.attach(handle, this)) return false
        return try {
            timer = worker.scheduleAtFixedRate({
                val time = now()
                execute {
                    val expired = engine.tick(time)
                    val transfer = if (expired.isNotEmpty()) expired else nextQueuedOffer(time)
                    transfer + manualPoll(time)
                }
            }, tickIntervalMillis, tickIntervalMillis, TimeUnit.MILLISECONDS)
            true
        } catch (_: RejectedExecutionException) { channel.detach(handle, this); false }
    }
    fun offer(offer: AttachmentSignalCodec.Frame.Offer, openSnapshot: () -> InputStream): Boolean =
        post { if (enabled()) engine.offer(offer, openSnapshot, now()) else emptyList() }

    /** Wake the opt-in durable outbox after enqueue or capability negotiation. */
    fun wakeOutbox(): Boolean {
        if (queuedOutbox == null) return false
        return post { nextQueueCheck = 0L; nextManualCheck = 0L; nextQueuedOffer(now()) + manualPoll(now()) }
    }

    /** Explicitly retry a queued transfer that failed, was declined or could not be cleaned up. */
    fun retryOutbox(): Boolean {
        if (queuedOutbox == null) return false
        return post {
            if (queuedId == null && !queueStopped) {
                nextQueueCheck = 0L
                return@post nextQueuedOffer(now())
            }
            if (queuedId != null && !queueDelivered && engine.state.phase in setOf(
                    AttachmentTransferEngine.Phase.IDLE, AttachmentTransferEngine.Phase.COMPLETE,
                    AttachmentTransferEngine.Phase.FAILED, AttachmentTransferEngine.Phase.CANCELLED,
                    AttachmentTransferEngine.Phase.DECLINED) &&
                (engine.state.phase == AttachmentTransferEngine.Phase.IDLE || engine.state.transferId == queuedId)) {
                if (engine.state.phase != AttachmentTransferEngine.Phase.IDLE && !engine.reset()) return@post emptyList()
                queuedId = null; queueStopped = false; nextQueueCheck = 0L; timeoutRetryAt = null
                nextQueuedOffer(now())
            } else emptyList()
        }
    }

    /** Runs only on this worker; no legacy peer may cause durable queue deletion. */
    private fun nextQueuedOffer(time: Long): List<AttachmentSignalCodec.Frame> {
        if (queuedOutbox == null || closed.get() || queueStopped || time < 0) return emptyList()
        if (queuedId != null) {
            if (queueDelivered) {
                // A UI may already have retired the completed queued transfer and started a
                // different one. Never reset that newer transfer on behalf of the old item.
                if (engine.state.transferId == queuedId) {
                    if (engine.state.phase != AttachmentTransferEngine.Phase.COMPLETE || !engine.reset()) return emptyList()
                }
                queuedId = null; queueDelivered = false
            } else {
                if (engine.state.transferId == queuedId && engine.state.phase == AttachmentTransferEngine.Phase.FAILED &&
                    (engine.outgoingTimedOut || engine.outgoingBusy)) {
                    // A quiet or busy but nominally open channel can recover without a new session. Give
                    // the receiver time to pause its checkpoint before offering the same ID again.
                    val retryAt = timeoutRetryAt ?: (if (time > Long.MAX_VALUE - TIMEOUT_RETRY_MS) Long.MAX_VALUE
                        else time + TIMEOUT_RETRY_MS).also { timeoutRetryAt = it }
                    if (time < retryAt || !enabled() || !channel.peerSupportsResume(handle)) return emptyList()
                    if (!engine.reset()) return emptyList()
                    queuedId = null; timeoutRetryAt = null; nextQueueCheck = 0L
                } else if (engine.state.transferId != queuedId || engine.state.phase in setOf(AttachmentTransferEngine.Phase.FAILED,
                        AttachmentTransferEngine.Phase.CANCELLED, AttachmentTransferEngine.Phase.DECLINED,
                        AttachmentTransferEngine.Phase.IDLE)) {
                    // A failed or declined offer remains encrypted. Do not repeatedly bother the
                    // recipient in the same session; the owner can explicitly retry later.
                    queueStopped = true
                    mutableIssue.value = "A waiting file was not delivered; it is still saved on this phone."
                    return emptyList()
                } else return emptyList()
            }
        }
        if (!enabled() || engine.state.phase != AttachmentTransferEngine.Phase.IDLE ||
            !channel.peerSupportsResume(handle) || time < nextQueueCheck) return emptyList()
        nextQueueCheck = if (time > Long.MAX_VALUE - QUEUE_CHECK_MS) Long.MAX_VALUE else time + QUEUE_CHECK_MS
        return try {
            val store = queueStore ?: checkNotNull(queuedOutbox).invoke().also { queueStore = it }
            // Never downgrade new manual-download clients to an old peer that auto-accepts.
            if (manualOffers != null && !channel.peerSupportsManual(handle)) return emptyList()
            val candidates = store.list(peerPin)
            val item = if (manualOffers == null) candidates.firstOrNull()
                else candidates.firstOrNull { it.offer.id in requestedByPeer }
            item ?: return emptyList()
            // A distinct offer kind prevents a capability-order race from accepting this queue
            // item into a volatile legacy target and deleting it on a non-durable receipt.
            val frames = engine.offer(item.offer.copy(durable = true), { store.open(peerPin, item.offer.id) }, time)
            if (frames.isNotEmpty()) queuedId = item.offer.id
            frames
        } catch (_: Exception) {
            mutableIssue.value = "Could not read the waiting file queue. It remains saved on this phone."
            emptyList()
        }
    }

    /** Periodic, bounded announcements and retryable requests; never claim that bytes were sent. */
    private fun manualPoll(time: Long): List<AttachmentSignalCodec.Frame> {
        if (manualOffers == null || !enabled() || !channel.peerSupportsManual(handle) || time < nextManualCheck) return emptyList()
        nextManualCheck = if (time > Long.MAX_VALUE - QUEUE_CHECK_MS) Long.MAX_VALUE else time + QUEUE_CHECK_MS
        return try {
            val outgoing = (queueStore ?: checkNotNull(queuedOutbox).invoke().also { queueStore = it })
                .list(peerPin).map { it.offer.copy(manifest = true) }
            val incoming = offers().list(peerPin)
            val auto = automaticDownload()
            outgoing + incoming.filter { it.requested || auto }.map {
                AttachmentSignalCodec.Frame.Control(it.offer.id, AttachmentSignalCodec.ControlKind.REQUEST)
            }
        } catch (_: Exception) {
            mutableIssue.value = "Could not read saved file offers. They were not removed."
            emptyList()
        }
    }
    /** Wake persisted requests, including after the auto-download setting changes. */
    fun wakeManual(): Boolean = post { nextManualCheck = 0L; manualPoll(now()) }

    /** Remove an unsent snapshot on the same serial worker that owns any active transfer. */
    fun cancelQueued(id: String, finished: (Boolean) -> Unit): Boolean {
        var removed = false
        return post(onFinished = { runCatching { finished(removed) } }) {
        var frames: List<AttachmentSignalCodec.Frame> = emptyList()
        removed = try {
            val store = queueStore ?: checkNotNull(queuedOutbox).invoke().also { queueStore = it }
            if (store.list(peerPin).none { it.offer.id == id }) false else {
                if (queuedId == id && engine.state.transferId == id) {
                    frames = engine.cancel()
                    if (!engine.reset()) throw IllegalStateException("Transfer did not stop")
                    queuedId = null; queueDelivered = false; queueStopped = false; timeoutRetryAt = null
                }
                store.deletePending(peerPin, id)
            }
        } catch (_: Exception) { false }
        if (removed) {
            requestedByPeer.remove(id); nextQueueCheck = 0L; nextManualCheck = 0L
            if (channel.peerSupportsManual(handle)) frames = frames +
                AttachmentSignalCodec.Frame.Control(id, AttachmentSignalCodec.ControlKind.WITHDRAW)
            runCatching { onQueueDelivered() }
        }
        frames
        }
    }

    /** Copy and validate on the worker so file-provider I/O never blocks the chat UI. */
    fun prepareAndOffer(prepare: () -> AttachmentStorage.Prepared, discard: (AttachmentStorage.Prepared) -> Unit,
                        finished: (Boolean) -> Unit = {}): Boolean {
        if (!enabled() || !preparingFlag.compareAndSet(false, true)) return false
        mutablePreparing.value = true
        val queued = post(onFinished = { sent ->
            preparingFlag.set(false); mutablePreparing.value = false
            runCatching { finished(sent) }
        }) {
            if (!enabled() || engine.state.phase != AttachmentTransferEngine.Phase.IDLE) return@post emptyList()
            mutableIssue.value = null
            val prepared = try { prepare() } catch (_: Exception) {
                mutableIssue.value = "Could not prepare the file. Check its size and storage, then retry."
                return@post emptyList()
            }
            val result = if (closed.get() || !enabled()) emptyList() else engine.offer(prepared.offer, { prepared.file.inputStream() }, now())
            if (result.isEmpty() && runCatching { discard(prepared) }.isFailure) cleanupFailed = true
            result
        }
        if (!queued) { preparingFlag.set(false); mutablePreparing.value = false }
        return queued
    }
    fun accept(openTarget: () -> ReceiveTarget): Boolean = post {
        if (!enabled() || engine.state.phase != AttachmentTransferEngine.Phase.OFFER_RECEIVED ||
            engine.pendingOffer()?.durable == true) return@post emptyList()
        val target = openTarget()
        val result = engine.accept(target.output, target.discard, now())
        if (result.isEmpty()) {
            runCatching { target.output.close() }
            if (runCatching { target.discard() }.isFailure) cleanupFailed = true
        }
        result
    }
    /**
     * Accept an offer from the current verified handle at a durable checkpoint. Only call after
     * the peer has advertised resume support and a durable commit hook is installed; legacy peers
     * must use [accept] instead.
     */
    fun resume(peerSupportsResume: Boolean, openTarget: (AttachmentSignalCodec.Frame.Offer) -> ResumeTarget): Boolean {
        if (!peerSupportsResume || beforeReceipt == null || !enabled()) return false
        return post {
            if (!enabled()) return@post emptyList()
            val offer = engine.pendingOffer() ?: return@post emptyList()
            val target = openTarget(offer)
            val result = engine.resume(target.output, target.prefix, target.checkpoint, target.discard, now())
            if (result.isEmpty()) {
                runCatching { target.output.close() }
                if (runCatching { target.discard() }.isFailure) cleanupFailed = true
            }
            result
        }
    }

    /** The UI accepts only the currently displayed durable offer, bound to its exact ID. */
    fun acceptDurable(expectedId: String): Boolean {
        if (autoDurableTarget == null || beforeReceipt == null || !enabled()) return false
        return post {
            val offer = engine.pendingOffer()
            if (!enabled() || offer == null || !offer.durable || offer.id != expectedId ||
                engine.state.phase != AttachmentTransferEngine.Phase.OFFER_RECEIVED) return@post emptyList()
            acceptPendingDurable(offer)
        }
    }

    /** Runs on the worker only, after consent (or a configured standing permission). */
    private fun acceptPendingDurable(offer: AttachmentSignalCodec.Frame.Offer): List<AttachmentSignalCodec.Frame> = try {
        if (autoDurableReceipt?.invoke(offer) == true) engine.replayExpiredReceipt()
        else {
            val target = checkNotNull(autoDurableTarget).invoke(offer)
            val result = engine.resume(target.output, target.prefix, target.checkpoint, target.discard, now())
            if (result.isEmpty()) {
                runCatching { target.output.close() }
                if (runCatching { target.discard() }.isFailure) cleanupFailed = true
            }
            result
        }
    } catch (_: Exception) {
        mutableIssue.value = "Could not save the received file. It will need to be retried."
        engine.decline()
    }

    /** Saves an already completed receiver file to a destination chosen by the local user. */
    fun saveCompleted(save: () -> Unit): Boolean = post {
        if (engine.state.phase != AttachmentTransferEngine.Phase.COMPLETE) return@post emptyList()
        mutableIssue.value = try { save(); "File saved." } catch (_: Exception) { "Could not save the file." }
        emptyList()
    }
    /** Fires once per completed inbound transfer, for the away notification. */
    @Volatile
    var onCompletedWhileAway: ((voice: Boolean, name: String) -> Unit)? = null
    private var announced: String? = null
    /** A generic alert may be shown for an unanswered offer; null cancels it. */
    @Volatile var onPendingDurableOffer: ((Boolean) -> Unit)? = null
    private var announcedOffer: String? = null

    /** Fence earlier transfer jobs after the caller has disabled file transfers. */
    fun quiesceForClear(cleanup: () -> Boolean = { true }, finished: (Boolean) -> Unit): Boolean {
        var stopped = false
        return post(onFinished = { runCatching { finished(stopped && !closed.get()) } }) {
            if (enabled()) emptyList() else {
                val frames = engine.cancel()
                // The cancel callback closes any appender and checks cleanup before deletion.
                stopped = engine.reset() && !engine.cleanupFailed && !cleanupFailed && runCatching { cleanup() }.getOrDefault(false)
                if (stopped) {
                    queuedId = null; queueDelivered = false; queueStopped = false
                    requestedByPeer.clear(); seenOffers.clear(); completedOffers.clear()
                }
                frames
            }
        }
    }

    fun decline(): Boolean = post { engine.decline() }
    fun cancel(): Boolean = post { engine.cancel() }
    fun reset(): Boolean = post { engine.reset(); emptyList() }
    /** Delete one owned temporary without resetting or disturbing a newer active transfer. */
    fun cleanupTemporary(cleanup: () -> Unit): Boolean = post {
        if (runCatching { cleanup() }.isFailure) {
            cleanupFailed = true
            mutableIssue.value = "Could not remove a temporary file."
        }
        emptyList()
    }
    fun resetAndCleanup(clear: () -> Boolean): Boolean = post {
        if (engine.reset()) {
            if (!clear()) {
                cleanupFailed = true
                mutableIssue.value = "Could not remove a temporary file."
            } else mutableIssue.value = null
        }
        emptyList()
    }

    /** A metadata error must not tear down an unrelated in-progress transfer. */
    private fun handleManual(frame: AttachmentSignalCodec.Frame): List<AttachmentSignalCodec.Frame>? {
        if (manualOffers == null) return null
        return try {
            when {
                frame is AttachmentSignalCodec.Frame.Offer && frame.manifest -> {
                    if (!enabled() || !channel.peerSupportsManual(handle) ||
                        (engine.state.transferId == frame.id && engine.state.phase == AttachmentTransferEngine.Phase.RECEIVING)) emptyList()
                    else {
                        val offer = frame.copy(manifest = false)
                        if (completed(offer)) listOf(AttachmentSignalCodec.Frame.Control(offer.id, AttachmentSignalCodec.ControlKind.REQUEST))
                        else {
                            val existed = offers().contains(peerPin, offer.id)
                            val entry = offers().remember(peerPin, offer)
                            if (seenOffers.add(offer.id) || !existed) runCatching { onOffersChanged() }
                            if (entry.requested || automaticDownload()) listOf(AttachmentSignalCodec.Frame.Control(offer.id, AttachmentSignalCodec.ControlKind.REQUEST)) else emptyList()
                        }
                    }
                }
                frame is AttachmentSignalCodec.Frame.Control && frame.kind == AttachmentSignalCodec.ControlKind.REQUEST -> {
                    if (enabled() && channel.peerSupportsManual(handle)) {
                        val store = queueStore ?: checkNotNull(queuedOutbox).invoke().also { queueStore = it }
                        if (store.list(peerPin).any { it.offer.id == frame.id }) {
                            requestedByPeer.add(frame.id); nextQueueCheck = 0L
                            nextQueuedOffer(now())
                        } else listOf(AttachmentSignalCodec.Frame.Control(frame.id, AttachmentSignalCodec.ControlKind.WITHDRAW))
                    } else emptyList()
                }
                frame is AttachmentSignalCodec.Frame.Control && frame.kind == AttachmentSignalCodec.ControlKind.WITHDRAW -> {
                    if (channel.peerSupportsManual(handle) && offers().remove(peerPin, frame.id)) {
                        seenOffers.remove(frame.id); runCatching { onOffersChanged() }
                    }
                    emptyList()
                }
                frame is AttachmentSignalCodec.Frame.Offer && frame.durable && enabled() &&
                    frame.id != engine.state.transferId -> {
                    if (completed(frame)) null else {
                        val entry = offers().remember(peerPin, frame)
                        if (seenOffers.add(frame.id)) runCatching { onOffersChanged() }
                        if (!entry.requested && !automaticDownload())
                            listOf(AttachmentSignalCodec.Frame.Control(frame.id, AttachmentSignalCodec.ControlKind.BUSY))
                        else null
                    }
                }
                else -> null
            }
        } catch (_: Exception) {
            mutableIssue.value = "Could not read saved file offers. They were not removed."
            if (frame is AttachmentSignalCodec.Frame.Offer && !frame.manifest)
                listOf(AttachmentSignalCodec.Frame.Control(frame.id, AttachmentSignalCodec.ControlKind.BUSY)) else emptyList()
        }
    }

    override fun onFrame(handle: VerifiedAttachmentChannel.Handle, frame: AttachmentSignalCodec.Frame) {
        if (handle != this.handle || closed.get()) return
        if (incomingQueued.incrementAndGet() > MAX_PENDING_FRAMES) {
            incomingQueued.decrementAndGet()
            // Bound memory even if a malicious peer ignores the flow-control window.
            if (overflow.compareAndSet(false, true)) post { engine.cancel() }
            return
        }
        if (!post {
                try {
                    val manual = handleManual(frame)
                    if (manual != null) manual
                    else if (!enabled() && frame is AttachmentSignalCodec.Frame.Offer)
                        listOf(AttachmentSignalCodec.Frame.Control(frame.id, AttachmentSignalCodec.ControlKind.DECLINE))
                    else if (!enabled()) engine.cancel()
                    else if (frame is AttachmentSignalCodec.Frame.Offer && frame.durable && autoDurableTarget == null && beforeReceipt == null)
                        // No standing or explicit durable receiver is installed. Do not start a receive or
                        // hold the transfer engine occupied by an offer the UI cannot accept.
                        listOf(AttachmentSignalCodec.Frame.Control(frame.id, AttachmentSignalCodec.ControlKind.DECLINE))
                    else {
                        // Expire a silent receive before checking a retransmitted offer. Otherwise
                        // a timer queued just behind this frame could incorrectly decline it.
                        if (frame is AttachmentSignalCodec.Frame.Offer && frame.durable &&
                            engine.state.phase == AttachmentTransferEngine.Phase.RECEIVING &&
                            engine.state.transferId == frame.id) engine.tick(now())
                        if (frame is AttachmentSignalCodec.Frame.Offer && frame.durable && autoDurableTarget != null &&
                            engine.state.phase == AttachmentTransferEngine.Phase.PAUSED &&
                            engine.state.transferId == frame.id && !engine.pauseCloseFailed &&
                            releasePaused?.invoke(engine.state) == true) {
                            engine.reopenPaused()
                        }
                        // A matching receipt may have just committed and removed the queued item.
                        // Retire that completed sender before handling the next inbound offer; the
                        // periodic pump may not have run yet, and otherwise it spuriously says BUSY.
                        if (frame is AttachmentSignalCodec.Frame.Offer && frame.durable && queueDelivered &&
                            queuedId != null && engine.state.phase == AttachmentTransferEngine.Phase.COMPLETE &&
                            engine.state.transferId == queuedId && engine.reset()) {
                            queuedId = null; queueDelivered = false; timeoutRetryAt = null
                        }
                        // Both phones can wake their queues at once. A stable ID ordering lets the
                        // lower offer win; BUSY can arrive before the winning offer, so yield either
                        // from OFFER_SENT or the corresponding busy terminal state. No local file is
                        // deleted and no CANCEL is sent to the other phone.
                        if (frame is AttachmentSignalCodec.Frame.Offer && frame.durable &&
                            queuedId != null && frame.id < checkNotNull(queuedId) &&
                            engine.state.transferId == queuedId) {
                            val yielded = if (engine.state.phase == AttachmentTransferEngine.Phase.OFFER_SENT)
                                engine.yieldQueuedOffer()
                            else if (engine.state.phase == AttachmentTransferEngine.Phase.FAILED && engine.outgoingBusy)
                                engine.reset()
                            else false
                            if (yielded) {
                                queuedId = null; queueDelivered = false; timeoutRetryAt = null
                                val time = now()
                                nextQueueCheck = if (time > Long.MAX_VALUE - TIMEOUT_RETRY_MS) Long.MAX_VALUE else time + TIMEOUT_RETRY_MS
                            }
                        }
                        val response = engine.receive(handle, frame, now())
                        if (manualOffers != null && frame is AttachmentSignalCodec.Frame.Control &&
                            frame.kind == AttachmentSignalCodec.ControlKind.BUSY && frame.id == queuedId) {
                            requestedByPeer.remove(frame.id)
                        }
                        if (frame is AttachmentSignalCodec.Frame.Offer && frame.durable && response.isEmpty() &&
                            engine.state.phase == AttachmentTransferEngine.Phase.OFFER_RECEIVED &&
                            engine.state.transferId == frame.id && autoDurableTarget != null && autoAcceptDurable) {
                            acceptPendingDurable(checkNotNull(engine.pendingOffer()))
                        } else response
                    }
                }
                finally { incomingQueued.decrementAndGet() }
            }) incomingQueued.decrementAndGet()
    }
    override fun onClosed(handle: VerifiedAttachmentChannel.Handle) {
        if (handle == this.handle) close(preserveCheckpoint = true)
    }

    override fun close() = close(preserveCheckpoint = false)

    private fun close(preserveCheckpoint: Boolean) {
        if (!closed.compareAndSet(false, true)) return
        channel.detach(handle, this)
        preparingFlag.set(false); mutablePreparing.value = false
        timer?.cancel(false)
        try {
            worker.execute {
                if (preserveCheckpoint) pauseCheckpoint()
                engine.close()
                if (announcedOffer != null) {
                    announcedOffer = null
                    onPendingDurableOffer?.let { callback -> runCatching { callback(false) } }
                }
                if (runCatching { afterClose() }.isFailure) cleanupFailed = true
                refresh(); worker.shutdown()
            }
        } catch (_: RejectedExecutionException) {
            if (runCatching { afterClose() }.isFailure) cleanupFailed = true
            worker.shutdown()
        }
    }
    private fun post(onFinished: ((Boolean) -> Unit)? = null, action: () -> List<AttachmentSignalCodec.Frame>): Boolean {
        if (closed.get()) return false
        return try {
            worker.execute {
                val sent = if (!closed.get()) execute(action) else false
                // Accepted jobs must always finish, even if close raced the worker queue. In
                // particular, a voice draft must not be discarded before its offer is sent.
                onFinished?.let { runCatching { it(sent) } }
            }
            true
        } catch (_: RejectedExecutionException) { false }
    }
    /** True only when at least one frame was sent and every frame was accepted by the channel. */
    private fun execute(action: () -> List<AttachmentSignalCodec.Frame>): Boolean {
        if (closed.get()) return false
        var sent = false
        try {
            val frames = action()
            sent = frames.isNotEmpty()
            for (frame in frames) {
                // RECEIVED lets the sender retire its queued copy. Persist the verified
                // receiver result first; an I/O failure withholds the receipt for a later retry.
                if (frame is AttachmentSignalCodec.Frame.Control &&
                    frame.kind == AttachmentSignalCodec.ControlKind.RECEIVED && beforeReceipt != null &&
                    !runCatching { beforeReceipt?.invoke(engine.state) == true }.getOrDefault(false)) {
                    sent = false
                    engine.localCommitFailed()
                    mutableIssue.value = "Could not save the received file. It will need to be retried."
                    break
                }
                if (closed.get() || !channel.send(handle, frame)) {
                    sent = false
                    // For a checkpoint-backed receive, a lost progress/receipt channel is not a
                    // cancellation. Preserve the durable prefix; the next session authenticates it.
                    pauseCheckpoint()
                    if (engine.state.phase != AttachmentTransferEngine.Phase.PAUSED) engine.transportFailed()
                    break
                }
            }
        } catch (_: Exception) { sent = false; engine.transportFailed() }
        // Only after FINISH verified the digest and closed the private file. Complete the local
        // save before publishing COMPLETE, so Done cannot race a queued export.
        if (engine.state.phase == AttachmentTransferEngine.Phase.COMPLETE) {
            if (!completionHandled) {
                completionHandled = true
                val state = engine.state
                if (state.outgoing) {
                    // The engine reaches sender COMPLETE only on the matching verified receipt.
                    // A durable outbox owner commits delivery for that peer-bound item here; failures
                    // stay visible, and the saved copy remains available for an idempotent retry.
                    if (queuedId != null && state.transferId == queuedId) {
                        // Only a matching verified, resume-capable peer's receipt permits removal.
                        // Failed delivery recording leaves the item and stops this session's queue pump.
                        val removed = channel.peerSupportsResume(handle) &&
                            runCatching { queueStore?.markDelivered(peerPin, state.transferId) == true }.getOrDefault(false)
                        if (removed) {
                            queueDelivered = true; nextQueueCheck = 0L; mutableIssue.value = null
                            runCatching { onQueueDelivered() }
                        }
                        else {
                            queueStopped = true
                            mutableIssue.value = "Could not record delivery. The waiting file was kept."
                        }
                    } else if (runCatching { onDelivered(state) }.isFailure) {
                        mutableIssue.value = "Could not record delivery. The waiting file was kept."
                    }
                } else {
                    mutableIssue.value = try { onCompleted(state) } catch (_: Exception) { "Could not save to Downloads. Use Save file to retry." }
                    // An inbound voice note or file that finished while the chat was closed announces
                    // itself. Keyed on the transfer identity so a repaint cannot alert twice.
                    val key = "${state.name}:${state.size}:${state.voice}"
                    if (key != announced) {
                        announced = key
                        onCompletedWhileAway?.let { runCatching { it(state.voice, state.name) } }
                    }
                }
            }
        } else {
            completionHandled = false
            announced = null
        }
        val terminal = engine.state
        if (terminal.phase in setOf(AttachmentTransferEngine.Phase.COMPLETE, AttachmentTransferEngine.Phase.FAILED,
                AttachmentTransferEngine.Phase.CANCELLED, AttachmentTransferEngine.Phase.DECLINED)) {
            if (manualOffers != null && !terminal.outgoing && terminal.phase == AttachmentTransferEngine.Phase.COMPLETE && terminal.durable) {
                if (runCatching { offers().remove(peerPin, terminal.transferId) }.getOrDefault(false)) {
                    completedOffers.add(terminal.transferId); seenOffers.remove(terminal.transferId)
                    runCatching { onOffersChanged() }
                }
            }
            onTerminal?.let { runCatching { it(terminal) } }
        }
        if (retireDurableIncoming && terminal.phase in setOf(AttachmentTransferEngine.Phase.COMPLETE,
                AttachmentTransferEngine.Phase.FAILED, AttachmentTransferEngine.Phase.CANCELLED) &&
            !terminal.outgoing && engine.isDurableIncoming()) {
            engine.reset()
        }
        refresh()
        return sent
    }
    private fun pauseCheckpoint() {
        val closed = engine.pauseForDisconnect()
        if (!closed && engine.state.phase == AttachmentTransferEngine.Phase.PAUSED) {
            mutableIssue.value = "Could not close the partial file. It will need to be checked before retrying."
        }
    }
    private fun refresh() {
        val pending = engine.state.takeIf { it.phase == AttachmentTransferEngine.Phase.OFFER_RECEIVED && it.durable }?.transferId
        if (announcedOffer != pending) {
            announcedOffer = pending
            onPendingDurableOffer?.let { callback -> runCatching { callback(pending != null) } }
        }
        mutableState.value = engine.state
        if (engine.pauseCloseFailed) {
            mutableIssue.value = "Could not close the partial file. It will need to be checked before retrying."
        }
        if (engine.cleanupFailed) {
            cleanupFailed = true
            mutableIssue.value = "Could not remove a temporary file."
        }
    }
    private companion object {
        /**
         * Frames that may be queued before the transfer is treated as abused.
         *
         * This has to be comfortably larger than the sender's burst (64 frames) or a legitimate
         * burst would look like a hostile one and cancel itself. Memory stays bounded: 256 half-
         * processed frames of at most 16 KiB is a few megabytes at worst, and the sender may only
         * hold 1 MiB unacknowledged in the first place.
         */
        const val MAX_PENDING_FRAMES = 256
        const val QUEUE_CHECK_MS = 10_000L
        const val TIMEOUT_RETRY_MS = 10_000L
    }
}
