package com.rpideas.secretmessage.wifitest

/** Monotonic inactivity policy; an ongoing call or transfer pauses the away timer. */
internal object ChatAwayPolicy {
    const val AWAY_LIMIT_MS = 180_000L
    data class Decision(val since: Long?, val end: Boolean)

    fun update(since: Long?, connected: Boolean, chatVisible: Boolean, busy: Boolean, now: Long): Decision {
        if (!connected || chatVisible || busy || now < 0) return Decision(null, false)
        val start = since?.takeIf { it <= now } ?: now
        return Decision(start, now - start >= AWAY_LIMIT_MS)
    }
}
