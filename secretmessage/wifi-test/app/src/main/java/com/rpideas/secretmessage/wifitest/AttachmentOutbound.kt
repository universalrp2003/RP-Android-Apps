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
    enum class Phase { WAITING_ACCEPT, READY, WAITING_ACK, SENDING, WAITING_RECEIPT, COMPLETE, DECLINED, CANCELLED, FAILED }
    private val transferId = offer.id
    private val size = offer.size
    private val hash = offer.sha256.copyOf()
    private val digest = MessageDigest.getInstance("SHA-256")
    private var source: InputStream? = null
    private var offset = 0L
    /** Highest offset the receiver has confirmed. Everything below it is safely there. */
    private var acknowledged = 0L
    private var deadline = deadline(now, OFFER_WAIT_MS)
    @Volatile var phase = Phase.WAITING_ACCEPT
        private set

    init {
        require(now >= 0)
        require(runCatching { AttachmentSignalCodec.encode(offer) }.isSuccess)
    }
    /** Only the matching verified peer can accept. No file is opened until this point. */
    @Synchronized fun accept(peer: VerifiedAttachmentChannel.Handle, id: String, now: Long): Boolean =
        acceptAt(peer, id, now, 0L)

    /** Resume only at the durable offset reported by the same verified peer for this transfer. */
    @Synchronized fun acceptAt(peer: VerifiedAttachmentChannel.Handle, id: String, now: Long, resumeAt: Long): Boolean {
        if (!matches(peer, id) || phase != Phase.WAITING_ACCEPT || expired(now) || resumeAt !in 0..size) return false
        return try {
            source = openSnapshot()
            // Rehash the prefix locally. The final digest still covers the whole immutable file,
            // while only the bytes after the receiver's checkpoint go back over the network.
            val buffer = ByteArray(AttachmentReceiveGuard.MAX_CHUNK)
            var left = resumeAt
            while (left > 0) {
                val n = source!!.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                if (n <= 0) throw IllegalStateException("Snapshot is shorter than checkpoint")
                digest.update(buffer, 0, n); left -= n
            }
            offset = resumeAt; acknowledged = resumeAt
            phase = Phase.READY; deadline = deadline(now, PROGRESS_WAIT_MS); true
        } catch (_: Exception) { fail(); false }
    }
    /**
     * Send the next chunk, or nothing when the window is full.
     *
     * This used to be strictly stop-and-wait: one 16 KiB chunk, then send nothing at all until its
     * acknowledgement came back. With the pump running on a one-second tick, the real ceiling was
     * one chunk per round trip — the owner measured 4.8 MB in 13 s, about 34 KB/s, which for a
     * 78 MB file is most of an hour. The wire was never the limit; the waiting was.
     *
     * Several chunks may now be in flight, bounded by [WINDOW_BYTES]. Ordering is preserved by the
     * sequence itself (the receiver refuses anything that is not exactly the next offset), so a
     * cumulative acknowledgement of the highest offset releases the whole window at once.
     */
    @Synchronized fun nextChunk(now: Long): AttachmentSignalCodec.Frame.Chunk? {
        if (phase != Phase.READY && phase != Phase.SENDING) return null
        if (expired(now) || offset >= size) return null
        val available = WINDOW_BYTES - (offset - acknowledged)
        if (available <= 0) return null
        return try {
            // A cumulative acknowledgement need not lie on a chunk boundary. Never let even a
            // partial acknowledgement reopen more than the exact remaining window capacity.
            val length = minOf(AttachmentReceiveGuard.MAX_CHUNK.toLong(), size - offset, available).toInt()
            val bytes = ByteArray(length)
            var n = 0
            while (n < length) {
                val read = source!!.read(bytes, n, length - n)
                if (read <= 0) { fail(); return null }
                n += read
            }
            val chunk = AttachmentSignalCodec.Frame.Chunk(transferId, offset, bytes)
            digest.update(bytes); offset += length
            // A tick is still armed as a safety net, but nothing waits for it: the next call to
            // nextChunk() goes straight back to the file while the window has room.
            phase = Phase.SENDING; deadline = deadline(now, PROGRESS_WAIT_MS)
            chunk
        } catch (_: Exception) { fail(); null }
    }
    /** Stale, duplicate, wrong-peer and impossible acknowledgements never advance the transfer. */
    @Synchronized fun acknowledge(peer: VerifiedAttachmentChannel.Handle, progress: AttachmentSignalCodec.Frame.Progress, now: Long): Boolean {
        if (!matches(peer, progress.id) || expired(now)) return false
        if (phase != Phase.SENDING && phase != Phase.WAITING_ACK) return false
        // Cumulative and monotonic: an older progress frame that arrives late must never rewind the
        // window, and it must never reopen a window that is already clear. Anything not ahead of what
        // was already acknowledged is a duplicate, not a failure.
        // Strictly ahead, or it is a duplicate/rewind and changes nothing.
        if (progress.nextOffset > offset || progress.nextOffset <= acknowledged) return false
        acknowledged = progress.nextOffset
        phase = Phase.SENDING; deadline = deadline(now, PROGRESS_WAIT_MS)
        return true
    }
    /** After the final acknowledgement, verify the snapshot again before sending FINISH. */
    @Synchronized fun finishFrame(now: Long): AttachmentSignalCodec.Frame.Control? {
        // Every byte must be acknowledged before the digest is compared and FINISH is sent.
        if ((phase != Phase.READY && phase != Phase.SENDING) || expired(now)) return null
        if (offset != size || acknowledged != size) return null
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
    /** A matching durable receiver may replay a previously committed, now-expired receipt. */
    @Synchronized fun alreadyReceived(peer: VerifiedAttachmentChannel.Handle, id: String, now: Long): Boolean {
        if (!matches(peer, id) || phase != Phase.WAITING_ACCEPT || expired(now)) return false
        phase = Phase.COMPLETE
        return true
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
    private companion object {
        /** Must match [AttachmentTransferEngine]'s offer wait: ten minutes, not ninety seconds. */
        const val OFFER_WAIT_MS = 600_000L
        const val PROGRESS_WAIT_MS = 30_000L

        /**
         * How much may be unacknowledged at once: 1 MiB, 64 chunks of 16 KiB.
         *
         * This is a memory bound, not a wire one — every unacknowledged chunk is held in a frame
         * until it is acked. 1 MiB keeps that trivial while covering a local Wi-Fi round trip many
         * times over, which is what turns 34 KB/s into the speed of the link.
         */
        const val WINDOW_BYTES = 1L * 1024 * 1024
    }
}
