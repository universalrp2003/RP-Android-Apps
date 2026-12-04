package com.rpideas.secretmessage.wifitest

import java.io.InputStream
import java.security.MessageDigest

/**
 * Stop-and-wait sender for one peer/session. Not wired into UI or transport yet. Call only on a
 * worker: opening/reading may block. The owner sends frames inside verified MLS, calls fail() if
 * any send fails, periodically calls expire() with monotonic time, and notifies the peer when
 * cancelling. The input must be a private stable snapshot; the digest is checked again on read.
 */
internal class AttachmentOutbound(
    private val handle: VerifiedAttachmentChannel.Handle,
    offer: AttachmentSignalCodec.Frame.Offer,
    private val openSnapshot: () -> InputStream,
    now: Long,
) : AutoCloseable {
    enum class Phase { WAITING_ACCEPT, READY, WAITING_ACK, WAITING_RECEIPT, COMPLETE, DECLINED, CANCELLED, FAILED }
    private val transferId = offer.id
    private val size = offer.size
    private val hash = offer.sha256.copyOf()
    private val digest = MessageDigest.getInstance("SHA-256")
    private var source: InputStream? = null
    private var offset = 0L
    private var deadline = deadline(now, OFFER_WAIT_MS)
    @Volatile var phase = Phase.WAITING_ACCEPT
        private set

    init {
        require(now >= 0)
        require(runCatching { AttachmentSignalCodec.encode(offer) }.isSuccess)
    }
    /** Only the matching verified peer can accept. No file is opened until this point. */
    @Synchronized fun accept(peer: VerifiedAttachmentChannel.Handle, id: String, now: Long): Boolean {
        if (!matches(peer, id) || phase != Phase.WAITING_ACCEPT || expired(now)) return false
        return try {
            source = openSnapshot()
            phase = Phase.READY; deadline = deadline(now, PROGRESS_WAIT_MS); true
        } catch (_: Exception) { fail(); false }
    }
    /** Exactly one outstanding chunk; caller must send it or call fail(). */
    @Synchronized fun nextChunk(now: Long): AttachmentSignalCodec.Frame.Chunk? {
        if (phase != Phase.READY || expired(now) || offset >= size) return null
        return try {
            val length = minOf(AttachmentReceiveGuard.MAX_CHUNK.toLong(), size - offset).toInt()
            val bytes = ByteArray(length)
            var n = 0
            while (n < length) {
                val read = source!!.read(bytes, n, length - n)
                if (read <= 0) { fail(); return null }
                n += read
            }
            val chunk = AttachmentSignalCodec.Frame.Chunk(transferId, offset, bytes)
            digest.update(bytes); offset += length
            phase = Phase.WAITING_ACK; deadline = deadline(now, PROGRESS_WAIT_MS)
            chunk
        } catch (_: Exception) { fail(); null }
    }
    /** Stale, duplicate, wrong-peer and impossible acknowledgements never advance the transfer. */
    @Synchronized fun acknowledge(peer: VerifiedAttachmentChannel.Handle, progress: AttachmentSignalCodec.Frame.Progress, now: Long): Boolean {
        if (!matches(peer, progress.id) || phase != Phase.WAITING_ACK || expired(now) || progress.nextOffset != offset) return false
        phase = Phase.READY; deadline = deadline(now, PROGRESS_WAIT_MS)
        return true
    }
    /** After the final acknowledgement, verify the snapshot again before sending FINISH. */
    @Synchronized fun finishFrame(now: Long): AttachmentSignalCodec.Frame.Control? {
        if (phase != Phase.READY || expired(now) || offset != size) return null
        return try {
            if (source!!.read() != -1 || !MessageDigest.isEqual(hash, digest.digest())) { fail(); return null }
            source!!.close(); source = null
            phase = Phase.WAITING_RECEIPT; deadline = deadline(now, PROGRESS_WAIT_MS)
            AttachmentSignalCodec.Frame.Control(transferId, AttachmentSignalCodec.ControlKind.FINISH)
        } catch (_: Exception) { fail(); null }
    }
    /** Receipt means the peer reports complete verification, not that the user opened the file. */
    @Synchronized fun received(peer: VerifiedAttachmentChannel.Handle, id: String, now: Long): Boolean {
        if (!matches(peer, id) || phase != Phase.WAITING_RECEIPT || expired(now)) return false
        phase = Phase.COMPLETE; return true
    }
    @Synchronized fun declined(peer: VerifiedAttachmentChannel.Handle, id: String): Boolean {
        if (!matches(peer, id) || phase != Phase.WAITING_ACCEPT) return false
        phase = Phase.DECLINED; return true
    }
    @Synchronized fun expire(now: Long): Boolean = expired(now)
    @Synchronized fun fail() { if (!terminal()) { closeSource(); phase = Phase.FAILED } }
    @Synchronized fun cancel() { if (!terminal()) { closeSource(); phase = Phase.CANCELLED } }
    override fun close() = cancel()

    private fun matches(peer: VerifiedAttachmentChannel.Handle, id: String) = peer == handle && id == transferId
    private fun terminal() = phase in setOf(Phase.COMPLETE, Phase.DECLINED, Phase.CANCELLED, Phase.FAILED)
    private fun expired(now: Long): Boolean {
        if (now < 0) { fail(); return true }
        if (!terminal() && now >= deadline) { fail(); return true }
        return false
    }
    private fun closeSource() { runCatching { source?.close() }; source = null }
    private fun deadline(now: Long, wait: Long) = if (now > Long.MAX_VALUE - wait) Long.MAX_VALUE else now + wait
    private companion object { const val OFFER_WAIT_MS = 90_000L; const val PROGRESS_WAIT_MS = 30_000L }
}
