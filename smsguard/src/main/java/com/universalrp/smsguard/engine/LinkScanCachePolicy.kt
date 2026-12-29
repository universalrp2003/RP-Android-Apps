package com.universalrp.smsguard.engine

/** Old or unsuccessful checks must not leave a green verdict in the inbox. */
object LinkScanCachePolicy {
    const val REVISION = 2
    const val MAX_SAFE_AGE_MS = 24 * 60 * 60_000L

    fun reusable(verdict: LinkVerdict, revision: Int, checkedAtMs: Long, nowMs: Long): Boolean =
        verdict == LinkVerdict.UNSAFE ||
            (verdict == LinkVerdict.SAFE && revision == REVISION && checkedAtMs > 0 &&
                checkedAtMs <= nowMs && nowMs - checkedAtMs < MAX_SAFE_AGE_MS)

    /**
     * A failed ONLINE check (server refusal, timeout, DNS) keeps its real reason for a
     * short window so refresh shows "Server blocked (HTTP 405)" instead of regressing to
     * a generic "No internet right now" while connectivity is actually up.
     */
    const val PENDING_REASON_TTL_MS = 15 * 60_000L

    private val RETAINED_REASON_MARKERS = listOf(
        "server blocked",
        "timed out or could not be reached",
        "could not be resolved",
        "dns did not resolve",
        "internet dropped during check",
        "check unavailable",
        "check incomplete",
    )

    fun isRetainedFailureReason(reasonEn: String): Boolean {
        val lower = reasonEn.lowercase()
        return RETAINED_REASON_MARKERS.any { lower.contains(it) }
    }

    fun shouldRetainPending(result: LinkScanResult): Boolean =
        result.verdict == LinkVerdict.PENDING_OFFLINE && isRetainedFailureReason(result.reasonEn)

    fun pendingReasonFresh(checkedAtMs: Long, nowMs: Long): Boolean =
        checkedAtMs > 0 && checkedAtMs <= nowMs && nowMs - checkedAtMs < PENDING_REASON_TTL_MS

    fun invalidateSafe(previous: LinkVerdict?, fresh: LinkVerdict): Boolean =
        previous == LinkVerdict.SAFE && fresh in setOf(LinkVerdict.PENDING_OFFLINE, LinkVerdict.PENDING_INTERNET_OFF)
}
