package com.rpideas.secretmessage.preview.chat

/** The three choices are 10,080 seconds, one day, and seven days. */
object MessageLifetime {
    const val SHORTEST_LIFETIME_SECONDS: Long = 10_080L
    val DAYS: List<Int> = listOf(1, 7)

    const val MIN_LIFETIME_SECONDS: Long = 60L

    /** Seven days. Long enough for a week's plan, short enough to still mean something. */
    const val MAX_LIFETIME_SECONDS: Long = 7L * 24 * 60 * 60

    /** The longest choice available, so the settings screen can say what the cap is. */
    const val MAX_DAYS = 7

    /** Default to the shortest offered lifetime. */
    const val DEFAULT_LIFETIME_SECONDS: Long = SHORTEST_LIFETIME_SECONDS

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
        add(Choice(SHORTEST_LIFETIME_SECONDS, describe(SHORTEST_LIFETIME_SECONDS)))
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
        val bounded = seconds.coerceIn(choices.first(), choices.last())
        return choices.minByOrNull { kotlin.math.abs(it - bounded) } ?: DEFAULT_LIFETIME_SECONDS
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
        seconds == SHORTEST_LIFETIME_SECONDS -> "2 hours 48 minutes"
        seconds >= 86_400L && seconds % 86_400L == 0L -> describeDays((seconds / 86_400L).toInt())
        seconds >= 3_600L && seconds % 3_600L == 0L -> describeHours((seconds / 3_600L).toInt())
        else -> describeSeconds(seconds.coerceIn(1L, MAX_LIFETIME_SECONDS).toInt())
    }
}
