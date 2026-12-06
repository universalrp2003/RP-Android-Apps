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
 * Three choices, deliberately: 6 hours, 1 day and 7 days. There used to be five short presets
 * (60 s … 5 min) as well, left over from the deleted slider, and the settings screen showed ten
 * buttons where three would do — the owner asked for the numbers to stop competing with each other.
 * A shorter life than six hours is still possible through the custom field, which is what a
 * one-time code needs.
 *
 * The cap is seven days. Beyond that "temporary" stops describing the message, and the honest way
 * to keep a copy is to save it to Downloads, not to pretend it is ephemeral. That is the owner's
 * rule for this version: a saved file is the only thing that survives.
 */
object MessageLifetime {
    /**
     * One fixed step: 6 hours. The owner asked for exactly this list. The short 1–5 minute presets
     * that used to sit before it are gone: they were the slider's leftovers, and they made the
     * screen look like there were two competing timers again.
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
     * The lifetime this phone will actually use: one of the three presets.
     *
     * The "Your own, in minutes" box was removed on the owner's instruction, and with it went any
     * way to *set* a value that is not one of the three. A number that is already stored — a phone
     * that had typed 10080 minutes, which is where the owner saw "up to 10080" — must not survive
     * as an invisible fourth option. It is snapped to the nearest preset here, once, so the screen
     * and the timer cannot disagree about what was chosen.
     */
    fun effectiveLifetime(seconds: Long): Long {
        val choices = presets().map { it.seconds }
        if (seconds in choices) return seconds
        return choices.minByOrNull { kotlin.math.abs(it - seconds) } ?: DEFAULT_LIFETIME_SECONDS
    }

    /**
     * How long a message lives, in whole seconds, for the countdown the chat shows.
     *
     * There used to be a second, shorter "recipient view timer" competing with this, and the shorter
     * one won: choosing 7 days still removed a message five minutes after it was opened. The owner
     * asked for that timer to go, so the lifetime is now simply the answer.
     *
     * A whole number of seconds is all the message field carries; seven days is 604,800 of them,
     * comfortably inside an Int.
     */
    fun onScreenSeconds(lifetimeSeconds: Long): Int =
        clampLifetime(lifetimeSeconds).coerceAtMost(Int.MAX_VALUE / 1_000L).toInt()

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
