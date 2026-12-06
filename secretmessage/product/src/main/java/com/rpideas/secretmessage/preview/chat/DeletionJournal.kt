package com.rpideas.secretmessage.preview.chat

/**
 * Deletions that have been chosen here but not yet confirmed by the other phone.
 *
 * The owner's rule: "if one user deletes, both users' text, voice and file are deleted
 * immediately; if one goes offline before the other chooses delete, when the other comes online
 * the two phones talk in the background and sync."
 *
 * [ChatViewModel.deleteMessage] first writes a deletion intent, then removes the local message
 * before attempting the network. On reopen, outstanding intents are applied locally before retry.
 * Only confirmation from the matching peer clears an intent. Reconnection and background delivery
 * still depend on the app process being available; this journal does not itself schedule them.
 *
 * Why a journal rather than a retry loop: a retry loop lives in memory and dies with the process.
 * A message deleted at 9pm with the other phone in aeroplane mode must still be deleted when that
 * phone lands tomorrow morning, which means the intent has to survive a reboot. It is stored
 * encrypted, like everything else.
 *
 * Deliberately bounded and prunable: an entry older than [RETENTION_MILLIS] is dropped, because the
 * message it refers to has expired by then anyway and the other phone will have dropped it on its
 * own timer. Keeping a tombstone forever would be its own small privacy problem.
 */
data class PendingDeletion(
    /** Which remembered phone still needs to hear about this. */
    val peerDeviceId: String,
    val messageId: String,
    /**
     * Stored attachment keys that belonged to this message. The receiver deletes these too, so a
     * voice note does not outlive the message it came with.
     */
    val assetKeys: List<String>,
    /** Wall-clock milliseconds, so the attempt survives a reboot and clock changes are visible. */
    val requestedAtMillis: Long,
    /** How many times delivery was attempted, for the report. Never shown as a count to a person. */
    val attempts: Int = 0,
    /** Exact peer signing key captured when the intent was created; null for old journals. */
    val peerPin: String? = null,
)

/** The rules for the pending-deletion queue, with no Android and no network. */
object DeletionJournal {
    /** A tombstone older than this is dropped: the message has expired on its own by now. */
    const val RETENTION_MILLIS: Long = 7L * 24 * 60 * 60 * 1_000

    /** A cap, so a hostile or broken peer cannot grow this without bound. */
    const val MAX_ENTRIES = 500

    /**
     * Add a deletion, or refresh an existing one for the same message.
     *
     * Re-deleting the same message is not an error: if the first attempt failed, choosing delete
     * again should try again rather than be ignored.
     */
    fun add(
        entries: List<PendingDeletion>,
        peerDeviceId: String,
        messageId: String,
        assetKeys: List<String>,
        nowMillis: Long,
        peerPin: String? = null,
    ): List<PendingDeletion> {
        if (peerDeviceId.isEmpty() || messageId.isEmpty()) return entries
        val existing = entries.any { it.peerDeviceId == peerDeviceId && it.messageId == messageId }
        // Never discard an unconfirmed deletion to make room for another one.
        if (!existing && entries.size >= MAX_ENTRIES) return entries
        val cleaned = entries.filterNot { it.peerDeviceId == peerDeviceId && it.messageId == messageId }
        val merged = cleaned + PendingDeletion(
            peerDeviceId = peerDeviceId,
            messageId = messageId,
            // Union with anything already queued for this message, so a key is never lost by a retry.
            assetKeys = (assetKeys + entries.firstOrNull {
                it.peerDeviceId == peerDeviceId && it.messageId == messageId
            }?.assetKeys.orEmpty()).distinct(),
            requestedAtMillis = nowMillis,
            peerPin = peerPin,
        )
        return merged
    }

    /** The other phone confirmed. Remove the tombstone; this is the only way an entry goes early. */
    fun confirm(entries: List<PendingDeletion>, peerDeviceId: String, messageId: String): List<PendingDeletion> =
        entries.filterNot { it.peerDeviceId == peerDeviceId && it.messageId == messageId }

    /** Everything queued for one phone, oldest first, so the order is stable and testable. */
    fun pendingFor(entries: List<PendingDeletion>, peerDeviceId: String): List<PendingDeletion> =
        entries.filter { it.peerDeviceId == peerDeviceId }.sortedBy { it.requestedAtMillis }

    /** Record a failed attempt. Bounded, because the number itself is never interesting. */
    fun attempted(entries: List<PendingDeletion>, peerDeviceId: String, messageId: String): List<PendingDeletion> =
        entries.map {
            if (it.peerDeviceId == peerDeviceId && it.messageId == messageId) {
                it.copy(attempts = (it.attempts + 1).coerceAtMost(MAX_ATTEMPTS))
            } else it
        }

    const val MAX_ATTEMPTS = 1_000

    /**
     * Drop entries that are too old to matter. Called on every load, so a phone that was off for a
     * month does not wake up and delete things the other side already expired.
     */
    fun prune(entries: List<PendingDeletion>, nowMillis: Long): List<PendingDeletion> =
        entries.filter { nowMillis - it.requestedAtMillis < RETENTION_MILLIS }

    /** True when this entry is still worth trying. */
    fun isStale(entry: PendingDeletion, nowMillis: Long): Boolean =
        nowMillis - entry.requestedAtMillis >= RETENTION_MILLIS
}
