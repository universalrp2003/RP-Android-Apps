package com.rpideas.secretmessage.wifitest

import java.io.InputStream
import java.io.IOException

/**
 * Receiver-side checkpoint ownership for one verified attachment worker. Construct with a factory
 * bound to that worker's authenticated peer. [openTarget] is called only after local consent and
 * resume-capability negotiation; it never uses a peer-supplied name as a path. All methods run on
 * the worker. Nothing here publishes media, decides consent, or sends network messages.
 *
 * Hook [commitBeforeReceipt] into the worker's beforeReceipt callback and [completed] into its
 * inbound completion callback. The completion marker and contents are authenticated on every
 * reopening, allowing a lost receipt to be reissued without retransmitting the bytes. A marker
 * alone is not proof that a chat item or notification was published: the caller must maintain a
 * durable, idempotent publication record before suppressing a repeated arrival.
 */
internal class DurableAttachmentReceiver(
    private val checkpointFor: (AttachmentSignalCodec.Frame.Offer) -> EncryptedAttachmentCheckpoint,
) {
    data class Result(val transferId: String, val hadCompletionMarker: Boolean, val open: () -> InputStream)

    private data class Active(
        val id: String,
        val checkpoint: EncryptedAttachmentCheckpoint,
        val hadCompletionMarker: Boolean,
        var committed: Boolean = false,
    )
    private var active: Active? = null

    /** A deleted/expired completed item retains an authenticated receipt but no media bytes. */
    fun alreadyReceived(offer: AttachmentSignalCodec.Frame.Offer, nowMillis: Long = System.currentTimeMillis()): Boolean {
        check(active == null) { "Another checkpoint is active" }
        val checkpoint = checkpointFor(offer)
        checkpoint.expireIfDue(nowMillis)
        return checkpoint.isTombstoned()
    }

    /** Must be called by the worker only after the recipient has allowed this offer. */
    fun openTarget(offer: AttachmentSignalCodec.Frame.Offer): AttachmentTransferWorker.ResumeTarget {
        check(active == null) { "Another checkpoint is active" }
        val checkpoint = checkpointFor(offer)
        val hadCompletionMarker = checkpoint.isComplete()
        val offset = checkpoint.offset()
        val prefix = checkpoint.openPrefix()
        val output = try { checkpoint.openAppender() } catch (failure: Exception) {
            runCatching { prefix.close() }
            throw failure
        }
        val owner = Active(offer.id, checkpoint, hadCompletionMarker)
        active = owner
        return AttachmentTransferWorker.ResumeTarget(output, prefix, offset) {
            // A bad retry or peer cancellation cannot erase a file that was already completed.
            if (!hadCompletionMarker && !checkpoint.delete()) throw IOException("Could not delete checkpoint")
            if (active === owner) active = null
        }
    }

    /** Never let a receipt leave until the exact completed checkpoint has been durably marked. */
    fun commitBeforeReceipt(snapshot: AttachmentTransferEngine.Snapshot): Boolean {
        val current = active ?: return false
        if (snapshot.outgoing || snapshot.phase != AttachmentTransferEngine.Phase.COMPLETE ||
            snapshot.transferId != current.id) return false
        if (!current.checkpoint.markComplete()) return false
        current.committed = true
        return true
    }

    /** A verified complete encrypted source; the owner controls display, export and eventual removal. */
    fun completed(snapshot: AttachmentTransferEngine.Snapshot): Result? {
        val current = active ?: return null
        if (!current.committed || snapshot.outgoing || snapshot.phase != AttachmentTransferEngine.Phase.COMPLETE ||
            snapshot.transferId != current.id) return null
        return Result(current.id, current.hadCompletionMarker) { current.checkpoint.openPrefix() }
    }
    /** Detach terminal worker state without deleting a retained partial or completed file. */
    fun release(snapshot: AttachmentTransferEngine.Snapshot): Boolean {
        val current = active ?: return false
        if (snapshot.transferId != current.id || snapshot.outgoing || snapshot.phase !in setOf(
                AttachmentTransferEngine.Phase.COMPLETE, AttachmentTransferEngine.Phase.FAILED,
                AttachmentTransferEngine.Phase.PAUSED, AttachmentTransferEngine.Phase.CANCELLED,
            )) return false
        active = null
        return true
    }
}
