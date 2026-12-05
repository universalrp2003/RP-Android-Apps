package com.rpideas.secretmessage.preview.chat

/**
 * How long a message lives before it disappears.
 *
 * Version 1.1.0 dropped the view countdown to a 60–300 second slider. That is a fine default but a
 * poor *only* choice: somebody arranging a work handover wants a day, and somebody sending a
 * one-time code wants a minute. The owner asked for "expire time on/off, and more custom day and
 * time that the user sets", and we agreed a true off switch is not honest — a message that never
 * expires on one phone but expires on the other is not a rule both people can trust. So there is
 * no "off". There is a visibly long maximum, chosen on purpose, and the setting is shared so both
 * phones use the same one.
 *
 * Two scales, deliberately:
 *  - SECONDS — the short chat countdown (60 s … 5 min), still the everyday default.
 *  - DURATIONS — whole hours, days and weeks for planned conversations.
 *
 * The cap is seven days. Beyond that "temporary" stops describing the message, and the honest way
 * to keep a copy is to save it to Downloads, not to pretend it is ephemeral. That is the owner's
 * rule for this version: a saved file is the only thing that survives.
 */
object MessageLifetime {
    /** The choices offered, in order. Nothing here is "forever". */
    val SECONDS: List<Int> = listOf(60, 120, 180, 240, 300)

    /**
     * One fixed step: 6 hours. The owner asked for exactly this list, short values first. There is
     * a gap on purpose — nothing between five minutes and six hours — because a lifetime people
     * pick in that range is really "until we finish talking", which is what the short values mean.
     */
    val HOURS: List<Int> = listOf(6)

    val DAYS: List<Int> = listOf(1, 7)

    const val MIN_LIFETIME_SECONDS: Long = 60L

    /** Seven days. Long enough for a week's plan, short enough to still mean something. */
    const val MAX_LIFETIME_SECONDS: Long = 7L * 24 * 60 * 60

    /** The longest choice available, so the settings screen can say what the cap is. */
    const val MAX_DAYS = 7

    /**
     * Six hours is the starting lifetime: long enough to leave the app and come back, short enough
     * that a forgotten conversation does not sit on the phone for a week.
     */
    const val DEFAULT_LIFETIME_SECONDS: Long = 6L * 60 * 60

    /**
     * A lifetime in seconds, plus what to call it. [isCustom] marks the values the person set
     * themselves rather than picking from a list, so the UI can show it as theirs.
     */
    data class Choice(
        val seconds: Long,
        val label: String,
        val isCustom: Boolean = false,
    )

    /** Every preset, seconds-scale first so the everyday choice is nearest the top. */
    fun presets(): List<Choice> = buildList {
        SECONDS.forEach { add(Choice(it.toLong(), describeSeconds(it))) }
        HOURS.forEach { add(Choice(it * 3_600L, describeHours(it))) }
        DAYS.forEach { add(Choice(it * 86_400L, describeDays(it))) }
    }

    /**
     * Clamp a person's own number into the range the app will honour. A custom value is never
     * silently rounded to a preset: if somebody types 7 minutes they mean 7 minutes.
     */
    fun custom(seconds: Long): Choice {
        val safe = clampLifetime(seconds)
        return Choice(safe, describeSeconds(safe.toInt()), isCustom = safe !in presets().map { it.seconds })
    }

    fun clampLifetime(seconds: Long): Long = seconds.coerceIn(MIN_LIFETIME_SECONDS, MAX_LIFETIME_SECONDS)

    /**
     * True for a lifetime inside the v1.1.0 short range, which is the range the view countdown
     * uses. Anything longer is a long lifetime: it must never be snapped down to five minutes,
     * which is what treating every value as a "view seconds" setting would do.
     */
    fun isShortLifetime(seconds: Long): Boolean = seconds <= SECONDS.last().toLong()

    /**
     * How long a message may be on screen once its countdown has started.
     *
     * This used to be the "view seconds" slider (60–300 s) for every message, whatever lifetime was
     * chosen — so choosing 7 days still removed a message after five minutes of looking at it. The
     * owner found exactly that: "it's still using 300 seconds but I clicked 7 days".
     *
     * The chosen lifetime is now what governs. Naming a lifetime and then deleting the message after
     * five minutes of viewing means the setting does nothing, which is worse than not offering it.
     *
     * The slider keeps one honest job: while a message is unopened and nobody has said how long it
     * should live, it is the short default. Once a lifetime is chosen, that is the answer.
     */
    fun onScreenSeconds(lifetimeSeconds: Long, viewSeconds: Int): Int {
        val safe = clampLifetime(lifetimeSeconds)
        if (isShortLifetime(safe)) return safe.toInt()
        // Longer than the slider can express, so the countdown runs on the lifetime. Capped at
        // Int's millisecond budget (about 24 days) after clamping to seven days above.
        return safe.coerceAtMost(Int.MAX_VALUE / 1_000L).toInt()
    }

    private fun describeSeconds(seconds: Int): String = when {
        seconds < 60 -> "$seconds seconds"
        seconds % 60 == 0 -> "${seconds / 60} ${plural(seconds / 60, "minute")}"
        else -> "${seconds / 60} min ${seconds % 60} s"
    }

    private fun describeHours(hours: Int): String = "$hours ${plural(hours, "hour")}"

    private fun describeDays(days: Int): String = "$days ${plural(days, "day")}"

    private fun plural(count: Int, unit: String): String = if (count == 1) unit else "${unit}s"

    /** "7 days", "5 minutes", "45 seconds": the form used in the chat and in the settings summary. */
    fun describe(seconds: Long): String = when {
        seconds >= 86_400L && seconds % 86_400L == 0L -> describeDays((seconds / 86_400L).toInt())
        seconds >= 3_600L && seconds % 3_600L == 0L -> describeHours((seconds / 3_600L).toInt())
        else -> describeSeconds(seconds.coerceIn(1L, MAX_LIFETIME_SECONDS).toInt())
    }
}
