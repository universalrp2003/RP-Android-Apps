package com.universalrp.cleansweep.data

/**
 * v3.23 — per-feed failure backoff for the news source pool.
 *
 * Live HTTP checks showed nine configured feeds answering HTTP 404 or 403. Every bulletin cycle
 * re-requested all of them, which burned part of the shared 18-second fetch budget, mobile data and
 * battery on sources that cannot answer. The dead feeds are gone from
 * [TamilInfoStripRepo]; this policy stops the *next* dead or rate-limited source from being asked
 * again for six hours.
 *
 * Deliberately tiny and pure: no Android types, so the exact cooldown arithmetic is regression
 * testable on the JVM. The SharedPreferences plumbing lives in [TamilInfoStripRepo].
 */
object FeedBackoffPolicy {

    /** Six hours, in milliseconds — one cooldown survives many ordinary bulletin cycles. */
    const val COOLDOWN_MS = 6L * 60L * 60L * 1000L

    /** Two consecutive failures of any kind are enough; a third attempt would be wasted too. */
    const val CONSECUTIVE_FAILURE_LIMIT = 2

    /** The state kept per feed URL: [failures] since the last success, and when a pause ends. */
    data class State(val failures: Int = 0, val cooldownUntilMs: Long = 0L) {
        /** True while the fetcher must skip this feed. */
        fun coolingDown(nowMs: Long): Boolean = cooldownUntilMs > nowMs

        /** How long is left, in milliseconds; zero when the feed is usable again. */
        fun remainingMs(nowMs: Long): Long = (cooldownUntilMs - nowMs).coerceAtLeast(0L)
    }

    /**
     * Only these answers mean "do not ask again soon". 403 is a block or a rate limit and 404 is a
     * removed path — neither fixes itself inside one cycle. 5xx is the publisher being down.
     * Timeouts and DNS failures are NOT here: they arrive as [HTTP_STATUS_UNKNOWN] and cool down
     * only through the consecutive-failure count, because a transient stall must not rest a feed
     * that answered correctly a minute later.
     */
    private val IMMEDIATE_STATUS = setOf(403, 404)
    const val HTTP_STATUS_UNKNOWN = 0

    /** True when [code] alone justifies the full cooldown. */
    fun coolsDownImmediately(code: Int): Boolean =
        code in IMMEDIATE_STATUS || code in 500..599

    /** A successful fetch clears both the counter and any pause. */
    fun afterSuccess(previous: State = State()): State =
        if (previous.failures == 0 && previous.cooldownUntilMs == 0L) previous else State()

    /**
     * One failed attempt. A 403/404/5xx answer pauses the feed immediately; otherwise the failure
     * is counted and the [CONSECUTIVE_FAILURE_LIMIT]-th one starts the pause. Counting (rather than
     * pausing on the first error) is what keeps a flaky-but-alive feed in rotation.
     */
    fun afterFailure(previous: State, code: Int, nowMs: Long): State {
        val failures = previous.failures + 1
        return if (coolsDownImmediately(code) || failures >= CONSECUTIVE_FAILURE_LIMIT) {
            State(failures = 0, cooldownUntilMs = nowMs + COOLDOWN_MS)
        } else {
            State(failures = failures, cooldownUntilMs = previous.cooldownUntilMs)
        }
    }

    /**
     * Parses the stored "failures|cooldownUntilMs" record. Anything unreadable — a missing value,
     * a truncated write, an older format — means "no backoff", because losing a feed permanently
     * is worse than asking one dead source once more.
     */
    fun decode(raw: String?): State {
        if (raw.isNullOrBlank()) return State()
        val pieces = raw.split('|')
        val failures = pieces.getOrNull(0)?.trim()?.toIntOrNull() ?: return State()
        val until = pieces.getOrNull(1)?.trim()?.toLongOrNull() ?: return State()
        if (failures < 0 || until < 0L) return State()
        return State(failures, until)
    }

    fun encode(state: State): String = "${state.failures}|${state.cooldownUntilMs}"

    /**
     * Decides which feeds to fetch this cycle.
     *
     * The last guard is the important one: if *every* feed is resting, the pool must not go silent.
     * Total outage of a source set is usually our own network, not nine simultaneous publisher
     * failures, so the fetcher tries all of them again instead of returning nothing.
     */
    fun select(feeds: List<String>, states: Map<String, State>, nowMs: Long): List<String> {
        if (feeds.isEmpty()) return feeds
        val ready = feeds.filter { states[it]?.coolingDown(nowMs) != true }
        return ready.ifEmpty { feeds }
    }
}
