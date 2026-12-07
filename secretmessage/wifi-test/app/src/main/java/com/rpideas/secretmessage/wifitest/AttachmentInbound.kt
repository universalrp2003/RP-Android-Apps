package com.rpideas.secretmessage.wifitest

import java.io.OutputStream
import java.io.InputStream

/**
 * One approved inbound transfer. Experimental and not wired into the app. The owner supplies a
 * fresh private temporary output and a deletion callback AFTER the receiver accepts. A completed
 * file may be exposed only after complete() succeeds. Ownership, UI, expiry and final deletion of
 * completed files stay with the caller; filenames and MIME types are untrusted display metadata.
 */
internal class AttachmentInbound(
    private val handle: VerifiedAttachmentChannel.Handle,
    offer: AttachmentSignalCodec.Frame.Offer,
) : AutoCloseable {
    enum class Phase { OFFERED, RECEIVING, PAUSED, COMPLETE, DECLINED, CANCELLED, FAILED }
    private val transferId = offer.id
    private val size = offer.size
    private val hash = offer.sha256.copyOf()
    private var output: OutputStream? = null
    private var discard: (() -> Unit)? = null
    private var guard: AttachmentReceiveGuard? = null
    @Volatile var phase = Phase.OFFERED
        private set
    /** Caller must surface/retry cleanup if its deletion callback failed. */
    @Volatile var cleanupFailed = false
        private set

    init { require(runCatching { AttachmentSignalCodec.encode(offer) }.isSuccess) }

    /** Nothing is opened or written before this explicit local acceptance. */
    @Synchronized fun accept(target: OutputStream, deletePartial: () -> Unit): Boolean {
        if (phase != Phase.OFFERED) return false
        output = target
        discard = deletePartial
        guard = AttachmentReceiveGuard(size, hash, target)
        phase = Phase.RECEIVING
        return true
    }
    /** The owner supplies an authenticated durable prefix and an output that appends after it. */
    @Synchronized fun resume(target: OutputStream, prefix: InputStream, checkpoint: Long, deletePartial: () -> Unit): Boolean {
        if (phase != Phase.OFFERED) { runCatching { prefix.close() }; return false }
        output = target
        discard = deletePartial
        val restored = AttachmentReceiveGuard(size, hash, target)
        guard = restored
        if (!restored.restorePrefix(prefix, checkpoint)) { abort(Phase.FAILED); return false }
        phase = Phase.RECEIVING
        return true
    }
    @Synchronized fun decline(): Boolean {
        if (phase != Phase.OFFERED) return false
        phase = Phase.DECLINED
        return true
    }
    @Synchronized fun chunk(peer: VerifiedAttachmentChannel.Handle, chunk: AttachmentSignalCodec.Frame.Chunk): Boolean {
        if (peer != handle || chunk.id != transferId || phase != Phase.RECEIVING) return false
        if (guard?.append(chunk.offset, chunk.data) != true) { abort(Phase.FAILED); return false }
        return true
    }
    /** Caller invokes this only for a FINISH frame with the same verified session and transfer ID. */
    @Synchronized fun complete(peer: VerifiedAttachmentChannel.Handle, id: String): Boolean {
        if (peer != handle || id != transferId || phase != Phase.RECEIVING) return false
        if (guard?.finish() != true) { abort(Phase.FAILED); return false }
        try { output?.close() } catch (_: Exception) { abort(Phase.FAILED); return false }
        output = null; discard = null; guard = null
        phase = Phase.COMPLETE
        return true
    }
    /**
     * End this session without discarding its durable partial. The caller must have supplied a
     * checkpoint-backed output, and must reopen and authenticate it before advertising an offset.
     * Even if closing fails, never delete possibly recoverable bytes on a connection loss.
     */
    @Synchronized fun pause(): Boolean {
        if (phase != Phase.RECEIVING) return false
        guard?.cancel(); guard = null
        val closed = runCatching { output?.close() }.isSuccess
        output = null
        phase = Phase.PAUSED
        return closed
    }
    @Synchronized fun cancel() {
        if (phase == Phase.OFFERED || phase == Phase.RECEIVING || phase == Phase.PAUSED) abort(Phase.CANCELLED)
    }
    override fun close() = cancel()
    private fun abort(next: Phase) {
        guard?.cancel(); guard = null
        runCatching { output?.close() }; output = null
        cleanupFailed = runCatching { discard?.invoke() }.isFailure; discard = null
        phase = next
    }
}
