package com.rpideas.secretmessage.preview.chat

/**
 * What to do about pending deletions when a phone reconnects.
 *
 * Kept separate from the ViewModel and from Android so the ordering rules can be tested, because
 * the ordering is where this kind of feature goes wrong. The rule the owner asked for is simple —
 * both phones end up agreeing — but getting there has three steps that must not be reordered:
 *
 *  1. **Local deletion happens first and immediately**, before any network attempt. The person who
 *     chose delete must never see the message come back because delivery failed.
 *  2. **Every connection retries the queue**, not just the first one. A deletion made while the
 *     other phone was off is still queued when it comes back, an hour or a day later.
 *  3. **Confirmation is what clears the queue.** A sent payload is not a delivered one; an entry
 *     stays until the other phone says it deleted the message too.
 */
object DeletionSync {
    /**
     * Which entries to send to [peerDeviceId] right now.
     *
     * Stale entries are dropped rather than sent: a tombstone older than the retention window
     * refers to a message the other phone has already expired on its own timer, and sending it
     * would delete something unrelated that happened to reuse the ID.
     */
    fun toSend(
        entries: List<PendingDeletion>,
        peerDeviceId: String,
        nowMillis: Long,
    ): List<PendingDeletion> =
        DeletionJournal.pendingFor(entries, peerDeviceId)
            .filterNot { DeletionJournal.isStale(it, nowMillis) }

    /**
     * The queue after an attempt that did not confirm. The entry stays, so the next connection
     * tries again; this is the whole point of the journal.
     */
    fun afterFailedAttempt(
        entries: List<PendingDeletion>,
        peerDeviceId: String,
        messageId: String,
    ): List<PendingDeletion> =
        DeletionJournal.attempted(entries, peerDeviceId, messageId)

    /** The queue after the other phone confirmed it deleted the message too. */
    fun afterConfirmed(
        entries: List<PendingDeletion>,
        peerDeviceId: String,
        messageId: String,
        peerPin: String,
    ): List<PendingDeletion> = entries.filterNot {
        it.peerDeviceId == peerDeviceId && it.messageId == messageId && it.peerPin == peerPin
    }

    /**
     * True when something is waiting for this phone. The chat shows "deleted here, waiting to
     * reach the other phone" rather than pretending the deletion is finished everywhere.
     */
    fun hasPending(entries: List<PendingDeletion>, peerDeviceId: String, nowMillis: Long): Boolean =
        toSend(entries, peerDeviceId, nowMillis).isNotEmpty()

    /**
     * A deletion that was also applied here because the other phone asked for it. Returned as
     * asset keys to erase, so a voice note or file does not outlive the message it arrived with.
     */
    fun assetKeysFor(entries: List<PendingDeletion>, peerDeviceId: String, messageId: String): List<String> =
        entries.firstOrNull { it.peerDeviceId == peerDeviceId && it.messageId == messageId }
            ?.assetKeys
            .orEmpty()
}
