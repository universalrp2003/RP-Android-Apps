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

/**
 * When a chat should be ended because the *other* phone has stopped answering.
 *
 * The owner's report: "if chat not ended and one phone presses Home, it goes silent with no call or
 * message notified until I open the chat again". One chat at a time is the rule, so a chat that is
 * silently dead blocks the next one — which is exactly what "not reachable, chat window not opening"
 * looked like. This decides when the silence is long enough to call it dead.
 *
 * The most important rule here is negative: **silence is not evidence of death.** Only a positive
 * answer that the other phone is gone may end a chat. A phone that simply has nothing to say for
 * three minutes is a phone with nothing to say, not a phone that has left.
 */
internal object PeerLivenessPolicy {
    /**
     * How long an arrival keeps counting as proof of life.
     *
     * Must exceed the presence-poll interval (45 s), otherwise a phone that answers by sending a
     * message but is slow to answer the poll could be judged gone a second after it spoke.
     */
    const val ACTIVITY_GRACE_MILLIS = 60_000L

    /** How long a *positive* "gone" answer must stand before the chat is ended. */
    const val SILENT_LIMIT_MS = AppSwitches.DEAD_AFTER_MILLIS

    /** What the last check actually told us about the other phone. */
    enum class Signal {
        /** The other phone answered: it is there. */
        ALIVE,

        /** The relay says the other phone is not ready. Positive evidence, not an assumption. */
        GONE,

        /** Nothing usable came back: no card, no relay answer, an error. Never grounds to end. */
        UNKNOWN,
    }

    data class Decision(val silentSince: Long?, val end: Boolean)

    /**
     * @param silentSince when the other phone was first positively reported gone, or null
     * @param signal what the last check said
     * @param answeredRecently true when anything at all just arrived from the other phone
     * @param enabled the person's "Start on restart" switch; without it nothing ends automatically
     * @param busy a call or a transfer is running, which is its own proof of life
     */
    fun update(
        silentSince: Long?,
        signal: Signal,
        answeredRecently: Boolean,
        enabled: Boolean,
        busy: Boolean,
        now: Long,
    ): Decision {
        // Anything short of "positively gone" clears the clock. This is what stops a quiet chat
        // from being killed while both people are simply reading.
        if (!enabled || busy || answeredRecently || signal != Signal.GONE) return Decision(null, false)
        val start = silentSince?.takeIf { it <= now } ?: now
        return Decision(start, now - start >= SILENT_LIMIT_MS)
    }
}
