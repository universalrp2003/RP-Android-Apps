package com.rpideas.secretmessage.wifitest

import java.io.InputStream
import java.io.OutputStream

/**
 * One-transfer-at-a-time protocol with a bounded sliding window. The owner serializes all calls on
 * a worker, binds it to the current verified MLS handle, sends returned frames through that channel,
 * calls transportFailed() when a send fails, and calls tick() regularly. Chunks are not limited to
 * one per tick: send() returns everything the window allows, so throughput follows the link rather
 * than the clock. It never opens a file before the receiver explicitly accepts. This core is not a
 * UI and does not create or publish files.
 */
internal class AttachmentTransferEngine(private val peer: VerifiedAttachmentChannel.Handle) : AutoCloseable {
    enum class Phase { IDLE, OFFER_SENT, OFFER_RECEIVED, SENDING, RECEIVING, PAUSED, COMPLETE, DECLINED, CANCELLED, FAILED }
    data class Snapshot(val phase: Phase = Phase.IDLE, val name: String = "", val size: Long = 0,
                        val transferred: Long = 0, val voice: Boolean = false,
                        val transferId: String = "", val outgoing: Boolean = false, val durable: Boolean = false)
    var state = Snapshot()
        private set
    private var outbound: AttachmentOutbound? = null
    private var inbound: AttachmentInbound? = null
    private var offer: AttachmentSignalCodec.Frame.Offer? = null
    private var deadline = 0L
    private var durableIncoming = false
    var cleanupFailed = false
        private set
    var pauseCloseFailed = false
        private set
    /** This failure is a timeout, not a decline, explicit cancellation or invalid snapshot. */
    var outgoingTimedOut = false
        private set
    /** The other verified receiver is occupied; unlike decline, retry the saved item later. */
    var outgoingBusy = false
        private set

    /** A fresh random ID and private immutable snapshot are supplied by the owner. */
    fun offer(source: AttachmentSignalCodec.Frame.Offer, openSnapshot: () -> InputStream, now: Long): List<AttachmentSignalCodec.Frame> {
        if (source.manifest || state.phase != Phase.IDLE || now < 0 || runCatching { AttachmentSignalCodec.encode(source) }.isFailure) return emptyList()
        val safe = source.copy(sha256 = source.sha256.copyOf())
        offer = safe
        outbound = AttachmentOutbound(peer, safe, openSnapshot, now)
        state = Snapshot(Phase.OFFER_SENT, safe.name, safe.size, voice = safe.voice, transferId = safe.id, outgoing = true, durable = safe.durable)
        return listOf(safe.copy(sha256 = safe.sha256.copyOf()))
    }

    /** The local recipient chooses to receive; the caller creates a private temporary file first. */
    fun accept(output: OutputStream, discard: () -> Unit, now: Long): List<AttachmentSignalCodec.Frame> {
        if (state.phase != Phase.OFFER_RECEIVED || offer?.durable == true || now < 0 || deadline <= now) {
            // A durable offer must never fall back to a volatile legacy target.
            // The supplied target was never taken; caller remains responsible for closing it.
            return emptyList()
        }
        if (inbound?.accept(output, discard) != true) return emptyList()
        deadline = after(now, PROGRESS_WAIT_MS)
        state = state.copy(phase = Phase.RECEIVING)
        return control(AttachmentSignalCodec.ControlKind.ACCEPT)
    }
    /** Use only when the verified peer advertised resume support and the checkpoint is durable. */
    fun resume(output: OutputStream, prefix: InputStream, checkpoint: Long, discard: () -> Unit, now: Long): List<AttachmentSignalCodec.Frame> {
        if (state.phase != Phase.OFFER_RECEIVED || now < 0 || deadline <= now || checkpoint !in 0..state.size) {
            runCatching { prefix.close() }
            return emptyList()
        }
        if (inbound?.resume(output, prefix, checkpoint, discard) != true) {
            markCleanup()
            state = state.copy(phase = Phase.FAILED)
            return control(AttachmentSignalCodec.ControlKind.CANCEL)
        }
        deadline = after(now, PROGRESS_WAIT_MS)
        durableIncoming = true
        state = state.copy(phase = Phase.RECEIVING, transferred = checkpoint)
        return offer?.id?.let { listOf(AttachmentSignalCodec.Frame.Resume(it, checkpoint)) } ?: emptyList()
    }
    fun decline(): List<AttachmentSignalCodec.Frame> {
        if (state.phase != Phase.OFFER_RECEIVED || inbound?.decline() != true) return emptyList()
        state = state.copy(phase = Phase.DECLINED)
        return control(AttachmentSignalCodec.ControlKind.DECLINE)
    }

    /** Ignore stale session frames. Recognized frame validity is checked by the codec on receive. */
    fun receive(from: VerifiedAttachmentChannel.Handle, frame: AttachmentSignalCodec.Frame, now: Long): List<AttachmentSignalCodec.Frame> {
        if (from != peer || now < 0 || runCatching { AttachmentSignalCodec.encode(frame) }.isFailure) return emptyList()
        if (frame is AttachmentSignalCodec.Frame.Offer) {
            if (frame.manifest) return emptyList()
            if (state.phase != Phase.IDLE) return listOf(AttachmentSignalCodec.Frame.Control(frame.id,
                if (frame.durable) AttachmentSignalCodec.ControlKind.BUSY else AttachmentSignalCodec.ControlKind.DECLINE))
            val safe = frame.copy(sha256 = frame.sha256.copyOf())
            offer = safe; inbound = AttachmentInbound(peer, safe); deadline = after(now, OFFER_WAIT_MS)
            state = Snapshot(Phase.OFFER_RECEIVED, safe.name, safe.size, voice = safe.voice, transferId = safe.id, durable = safe.durable)
            return emptyList()
        }
        if (offer?.id != frame.id) return emptyList()
        if (tick(now).isNotEmpty()) return control(AttachmentSignalCodec.ControlKind.CANCEL)
        return when (frame) {
            is AttachmentSignalCodec.Frame.Control -> when (frame.kind) {
                AttachmentSignalCodec.ControlKind.REQUEST, AttachmentSignalCodec.ControlKind.WITHDRAW -> emptyList()
                AttachmentSignalCodec.ControlKind.ACCEPT -> {
                    if (state.phase != Phase.OFFER_SENT) emptyList()
                    else if (offer?.durable == true) failWithCancel()
                    else if (outbound?.accept(peer, frame.id, now) == true) { state = state.copy(phase = Phase.SENDING); pump(now) }
                    else failWithCancel()
                }
                AttachmentSignalCodec.ControlKind.DECLINE -> {
                    if (state.phase == Phase.OFFER_SENT && outbound?.declined(peer, frame.id) == true) state = state.copy(phase = Phase.DECLINED)
                    emptyList()
                }
                AttachmentSignalCodec.ControlKind.CANCEL -> { if (active() || state.phase == Phase.PAUSED) cancelLocal(); emptyList() }
                AttachmentSignalCodec.ControlKind.FINISH -> {
                    if (state.phase != Phase.RECEIVING) emptyList()
                    else if (inbound?.complete(peer, frame.id) == true) {
                        state = state.copy(phase = Phase.COMPLETE); control(AttachmentSignalCodec.ControlKind.RECEIVED)
                    } else failWithCancel()
                }
                AttachmentSignalCodec.ControlKind.RECEIVED -> {
                    if (state.phase == Phase.SENDING && outbound?.received(peer, frame.id, now) == true) state = state.copy(phase = Phase.COMPLETE)
                    emptyList()
                }
                AttachmentSignalCodec.ControlKind.BUSY -> {
                    if (state.phase == Phase.OFFER_SENT && offer?.durable == true) {
                        outbound?.cancel()
                        outgoingBusy = true
                        state = state.copy(phase = Phase.FAILED)
                    }
                    emptyList()
                }
                AttachmentSignalCodec.ControlKind.ALREADY_RECEIVED -> {
                    if (state.phase == Phase.OFFER_SENT && offer?.durable == true &&
                        outbound?.alreadyReceived(peer, frame.id, now) == true) state = state.copy(phase = Phase.COMPLETE)
                    emptyList()
                }
            }
            is AttachmentSignalCodec.Frame.Chunk -> {
                if (state.phase != Phase.RECEIVING) emptyList()
                else if (inbound?.chunk(peer, frame) == true) {
                    val next = frame.offset + frame.data.size
                    deadline = after(now, PROGRESS_WAIT_MS)
                    state = state.copy(transferred = next)
                    listOf(AttachmentSignalCodec.Frame.Progress(frame.id, next))
                } else failWithCancel()
            }
            is AttachmentSignalCodec.Frame.Resume -> {
                if (state.phase != Phase.OFFER_SENT || frame.nextOffset > state.size) emptyList()
                else if (outbound?.acceptAt(peer, frame.id, now, frame.nextOffset) == true) {
                    state = state.copy(phase = Phase.SENDING, transferred = frame.nextOffset)
                    pump(now)
                } else failWithCancel()
            }
            is AttachmentSignalCodec.Frame.Progress -> {
                if (state.phase != Phase.SENDING || outbound?.acknowledge(peer, frame, now) != true) emptyList()
                else { state = state.copy(transferred = frame.nextOffset); pump(now) }
            }
            is AttachmentSignalCodec.Frame.Offer -> emptyList()
        }
    }

    /** Drive timeouts from a monotonic clock. The returned cancel is best-effort. */
    fun tick(now: Long): List<AttachmentSignalCodec.Frame> {
        if (now < 0) return if (active()) failWithCancel() else emptyList()
        val expired = when (state.phase) {
            Phase.OFFER_SENT, Phase.SENDING -> outbound?.expire(now) == true
            Phase.OFFER_RECEIVED, Phase.RECEIVING -> now >= deadline
            else -> false
        }
        if (!expired) return emptyList()
        // A quiet connection can remain nominally open after the other phone leaves. For a
        // checkpoint-backed receive, treat this timeout as interruption, not user cancellation.
        if (durableIncoming && state.phase == Phase.RECEIVING) {
            pauseForDisconnect()
            return emptyList()
        }
        if (state.outgoing && offer?.durable == true && state.phase in setOf(Phase.OFFER_SENT, Phase.SENDING)) {
            // A timeout is not a person's cancellation. A CANCEL here would cause a still-live
            // receiver to erase the very checkpoint needed when this connection recovers.
            // The queued sender snapshot remains owned by the outbox for a later retry.
            outgoingTimedOut = true
            state = state.copy(phase = Phase.FAILED)
            return emptyList()
        }
        return failWithCancel()
    }
    fun cancel(): List<AttachmentSignalCodec.Frame> {
        // If a paused session is still connected (for example a progress timeout), tell the peer
        // about explicit cancellation. If it is disconnected this frame is only best effort.
        if (state.phase == Phase.PAUSED) {
            val message = control(AttachmentSignalCodec.ControlKind.CANCEL)
            cancelLocal()
            return message
        }
        if (!active()) return emptyList()
        val message = control(AttachmentSignalCodec.ControlKind.CANCEL)
        cancelLocal()
        return message
    }
    /** Replay an authenticated expiry tombstone without republishing deleted attachment bytes. */
    fun replayExpiredReceipt(): List<AttachmentSignalCodec.Frame> {
        val current = offer ?: return emptyList()
        if (state.phase != Phase.OFFER_RECEIVED || !current.durable) return emptyList()
        inbound?.decline()
        inbound = null; outbound = null; offer = null; deadline = 0; durableIncoming = false
        state = Snapshot()
        return listOf(AttachmentSignalCodec.Frame.Control(current.id, AttachmentSignalCodec.ControlKind.ALREADY_RECEIVED))
    }

    /**
     * Preserve only checkpoint-backed receives when a connection is lost. A plain cache target is
     * never treated as resumable. The next verified session must reconstruct a fresh engine and
     * authenticate the checkpoint; closing this engine after a pause does not discard it.
     * A false return includes a failed output close; the checkpoint is still kept for recovery.
     */
    fun pauseForDisconnect(): Boolean {
        if (!durableIncoming || state.phase != Phase.RECEIVING) return false
        val closed = inbound?.pause() == true
        pauseCloseFailed = !closed
        state = state.copy(phase = Phase.PAUSED)
        return closed
    }
    /** Yield a crossing durable offer without sending CANCEL or deleting the queued snapshot. */
    fun yieldQueuedOffer(): Boolean {
        if (state.phase != Phase.OFFER_SENT || !state.outgoing || offer?.durable != true) return false
        outbound?.cancel()
        outbound = null; inbound = null; offer = null; deadline = 0; outgoingTimedOut = false; outgoingBusy = false
        state = Snapshot()
        return true
    }

    /** Reopen a paused durable receive for the same offer without invoking its discard callback. */
    fun reopenPaused(): Boolean {
        if (state.phase != Phase.PAUSED || !durableIncoming || pauseCloseFailed) return false
        inbound = null; outbound = null; offer = null; deadline = 0; durableIncoming = false
        state = Snapshot()
        return true
    }
    /** True only while this engine owns a checkpoint-backed incoming transfer. */
    fun isDurableIncoming(): Boolean = durableIncoming

    /** Defensive copy for a receiver preparing a peer-bound checkpoint. */
    fun pendingOffer(): AttachmentSignalCodec.Frame.Offer? =
        offer?.takeIf { state.phase == Phase.OFFER_RECEIVED }?.let { it.copy(sha256 = it.sha256.copyOf()) }

    /** Do not claim completion when the receiver could not durably commit its receipt. */
    fun localCommitFailed() {
        if (state.phase == Phase.COMPLETE && !state.outgoing) state = state.copy(phase = Phase.FAILED)
    }

    /** A frame could not be queued into MLS: never report success or retain a partial file. */
    fun transportFailed() { if (active()) { outbound?.fail(); inbound?.cancel(); markCleanup(); state = state.copy(phase = Phase.FAILED) } }
    /** Call only after a terminal result has been shown; allows the next transfer in this chat. */
    fun reset(): Boolean {
        if (active() || state.phase == Phase.PAUSED) return false
        outbound = null; inbound = null; offer = null; deadline = 0; durableIncoming = false; pauseCloseFailed = false; outgoingTimedOut = false; outgoingBusy = false
        state = Snapshot(); return true
    }
    override fun close() { if (active()) cancelLocal() }

    private fun pump(now: Long): List<AttachmentSignalCodec.Frame> {
        val sender = outbound ?: return failWithCancel()
        // Keep filling the window instead of leaving one chunk per tick. A tick is a second; a chunk
        // is 16 KiB; that alone capped the transfer at 16 KB/s no matter how fast the link was.
        val batch = ArrayList<AttachmentSignalCodec.Frame>(MAX_BURST)
        while (batch.size < MAX_BURST) {
            val next = sender.nextChunk(now) ?: break
            batch.add(next)
        }
        if (batch.isNotEmpty()) return batch
        val finish = sender.finishFrame(now)
        if (finish != null) return listOf(finish)
        return if (sender.phase == AttachmentOutbound.Phase.FAILED) failWithCancel() else emptyList()
    }
    private fun failWithCancel(): List<AttachmentSignalCodec.Frame> {
        val message = control(AttachmentSignalCodec.ControlKind.CANCEL)
        outbound?.fail(); inbound?.cancel(); markCleanup(); state = state.copy(phase = Phase.FAILED)
        return message
    }
    private fun cancelLocal() { outbound?.cancel(); inbound?.cancel(); markCleanup(); state = state.copy(phase = Phase.CANCELLED) }
    private fun markCleanup() { if (inbound?.cleanupFailed == true) cleanupFailed = true }
    private fun active() = state.phase in setOf(Phase.OFFER_SENT, Phase.OFFER_RECEIVED, Phase.SENDING, Phase.RECEIVING)
    private fun control(kind: AttachmentSignalCodec.ControlKind): List<AttachmentSignalCodec.Frame> =
        offer?.id?.let { listOf(AttachmentSignalCodec.Frame.Control(it, kind)) } ?: emptyList()
    private fun after(now: Long, duration: Long) = if (now > Long.MAX_VALUE - duration) Long.MAX_VALUE else now + duration
    private companion object {
        /**
         * How long an offer waits for the other phone to answer.
         *
         * This was 90 seconds, and that was the whole bug behind "if other user not opened the chat
         * the attachment not transferring ... waiting to send attachment gone". The other phone only
         * answers an offer when its chat screen is open, so a perfectly good offer to a phone whose
         * owner was elsewhere expired in ninety seconds and the file was thrown away mid-transfer.
         *
         * The offer now waits ten minutes — the same order as the relay room's own lifetime — and it
         * is *our* choice of last resort: the file stays on the sending phone and the panel says the
         * offer expired, so the person can send it again rather than watching it vanish.
         */
        const val OFFER_WAIT_MS = 600_000L
        const val PROGRESS_WAIT_MS = 30_000L

        /** Frames handed over in one go; bounded so a single call cannot monopolise the thread. */
        const val MAX_BURST = 64
    }
}
