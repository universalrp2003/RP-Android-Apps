package com.universalrp.cleansweep.data

import android.content.Context
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The Tamil calendar line that opens the **first news bulletin of each day**.
 *
 * Requested by the owner on 9 December 2026, in his own words:
 * "இன்று 10 டிசம்பர், கார்த்திகை 24 வியாழன் தேய்பிறை ... according to that day, then start news; if
 * அம்மாவாசை or பௌர்ணமி, need to say".
 *
 * Three separate pieces of astronomy and arithmetic are involved, and they are NOT equally trustworthy,
 * which is why this object keeps them apart instead of producing one confident sentence:
 *
 *  1. **Tamil solar month and day number** - reliable. A Tamil month begins when the Sun enters the next
 *     sidereal sign, and the published 2026/2027 start dates are in [MONTH_STARTS]. The owner's own
 *     example checks out: Karthigai 1 = Tuesday 17 November 2026, so 10 December 2026 = Karthigai 24.
 *  2. **Weekday** - reliable, from java.time. 10 December 2026 is a Thursday, வியாழன்.
 *  3. **Paksha (வளர்பிறை / தேய்பிறை)** - computed from the moon's age. The waxing/waning half of the
 *     cycle is not ambiguous, but the *boundary* days are: an almanac assigns a day to a paksha by the
 *     tithi present at local sunrise, and published 2026 almanacs already disagree about which December
 *     day was the new moon (8 December vs 9 December). So the paksha here is an approximation from mean
 *     synodic length, and is never presented as panchangam authority. Measured against the 2026 almanac:
 *     the model puts the 9 December amavasai a day late (age 29.08 on 9 Dec) and the 24 December pournami
 *     almost exactly right (age 14.55) - which is why the *half-cycle* is computed while the *named days*
 *     are not.
 *  4. **அமாவாசை / பௌர்ணமி** - NOT computed. A tithi-at-sunrise call cannot be made honestly from a mean
 *     synodic period, and a wrong "today is amavasai" in a user's home is worse than silence. These come
 *     from [LUNAR_DAYS], a dated table the owner can extend; a date that is not in the table says
 *     nothing. That is a deliberate gap, not an oversight.
 *
 * [speak] returns both languages and the caller picks, so an English-mode bulletin says "Today is
 * 10 December, Tamil month Karthigai 24, Thursday. Waxing phase." rather than staying silent: the Tamil
 * month is worth hearing even when the headlines are in English, and transliterating Tamil speech into an
 * English bulletin is not what the sanitizer downstream expects.
 */
internal object TamilDayPreamble {

    /** Tamil weekday names, index 0 = Monday through 6 = Sunday, matching [DayOfWeek.value] - 1. */
    private val WEEKDAYS_TA = listOf(
        "திங்கட்கிழமை", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி", "ஞாயிறு",
    )

    /** Gregorian month names as the news reader already pronounces them (see NewsSpokenDates). */
    private val GREGORIAN_TA = listOf(
        "ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை", "ஆகஸ்ட்",
        "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்",
    )

    private const val CHITHIRAI = "சித்திரை"
    private const val VAIKASI = "வைகாசி"
    private const val AANI = "ஆனி"
    private const val AADI = "ஆடி"
    private const val AAVANI = "ஆவணி"
    private const val PURATTASI = "புரட்டாசி"
    private const val AIPPOSI = "ஐப்பசி"
    private const val KARTHIGAI = "கார்த்திகை"
    private const val MARGAZHI = "மார்கழி"
    private const val THAI = "தை"
    private const val MAASI = "மாசி"
    private const val PANGUNI = "பங்குனி"

    /**
     * Day 1 of each Tamil solar month, in the order the year runs (Chithirai first, mid-April).
     *
     * These are the published starts for 2026 and 2027. A month boundary can move by a day in other
     * years because it follows the actual sankranti moment (before or after sunset at Chennai), so an
     * out-of-range year falls back to the nearest published window rather than inventing a boundary.
     */
    private val MONTH_STARTS: List<Pair<LocalDate, String>> = listOf(
        LocalDate.of(2026, 3, 15) to PANGUNI,
        LocalDate.of(2026, 4, 14) to CHITHIRAI,
        LocalDate.of(2026, 5, 15) to VAIKASI,
        LocalDate.of(2026, 6, 15) to AANI,
        LocalDate.of(2026, 7, 17) to AADI,
        LocalDate.of(2026, 8, 17) to AAVANI,
        LocalDate.of(2026, 9, 17) to PURATTASI,
        LocalDate.of(2026, 10, 18) to AIPPOSI,
        LocalDate.of(2026, 11, 17) to KARTHIGAI,
        LocalDate.of(2026, 12, 16) to MARGAZHI,
        LocalDate.of(2027, 1, 15) to THAI,
        LocalDate.of(2027, 2, 13) to MAASI,
        LocalDate.of(2027, 3, 15) to PANGUNI,
        LocalDate.of(2027, 4, 14) to CHITHIRAI,
        LocalDate.of(2027, 5, 15) to VAIKASI,
        LocalDate.of(2027, 6, 15) to AANI,
        LocalDate.of(2027, 7, 17) to AADI,
        LocalDate.of(2027, 8, 17) to AAVANI,
        LocalDate.of(2027, 9, 17) to PURATTASI,
        LocalDate.of(2027, 10, 18) to AIPPOSI,
        LocalDate.of(2027, 11, 17) to KARTHIGAI,
        LocalDate.of(2027, 12, 16) to MARGAZHI,
    )

    /**
     * Amavasai and Pournami dates that have been read from a published almanac, with its name attached.
     *
     * Deliberately sparse. The 8 vs 9 December 2026 disagreement over the new moon is exactly why this is
     * a table and not a formula: the app will say a day is amavasai only when a source says so, and the
     * source is recorded so a wrong one can be traced and corrected.
     */
    private val LUNAR_DAYS: Map<LocalDate, LunarDay> = mapOf(
        LocalDate.of(2026, 12, 9) to LunarDay(
            tamil = "அமாவாசை",
            english = "amavasai",
            source = "Tamil almanac Dec 2026: Karthigai 23, new-moon day. A second published almanac " +
                "places this amavasai on 8 December, which is why the table is sourced per date.",
        ),
        LocalDate.of(2026, 12, 24) to LunarDay(
            tamil = "பௌர்ணமி",
            english = "pournami",
            source = "Tamil almanac Dec 2026: Margazhi 9, full moon (Thiruvathirai / Arudra Darisanam).",
        ),
    )

    /** A named lunar day, with the almanac it came from. */
    data class LunarDay(val tamil: String, val english: String, val source: String)

    private const val SYNODIC_MONTH_DAYS = 29.530588853
    /** Reference new moon: 2000-01-06 18:14 UTC. Mean synodic length from here, not a precise syzygy. */
    private val REFERENCE_NEW_MOON = java.time.LocalDateTime.of(2000, 1, 6, 18, 14)

    /**
     * Moon age in days, 0 = new, ~14.77 = full. Public so the tests can assert the boundary behaviour
     * instead of asserting a whole sentence whose lunar half is approximate by design.
     */
    fun moonAgeDays(date: LocalDate): Double {
        val days = ChronoUnit.MINUTES.between(REFERENCE_NEW_MOON, date.atStartOfDay()) / 1440.0
        val age = days % SYNODIC_MONTH_DAYS
        return if (age < 0) age + SYNODIC_MONTH_DAYS else age
    }

    /**
     * True during the waxing half of the cycle (வளர்பிறை), false during the waning half (தேய்பிறை).
     *
     * Resolved with the owner on 10 December 2026, not guessed. His sample sentence read "10 December,
     * Karthigai 24, Thursday, தேய்பிறை", while that date is the first day after the 9
     * December amavasai, i.e. வளர்பிறை under the amanta convention (a fortnight begins the
     * day after the new moon). Asked directly, he confirmed the waxing reading, so the phase word in
     * that example was illustrating the vocabulary rather than asserting that day's paksha. Leave this
     * function alone; do not "correct" it back to the sample sentence.
     */
    fun isWaxing(date: LocalDate): Boolean = moonAgeDays(date) < SYNODIC_MONTH_DAYS / 2.0

    /** "10 December 2026 = Karthigai 24". Returns (month name, day number), or null outside the table. */
    fun solarDate(date: LocalDate): Pair<String, Int>? {
        val start = MONTH_STARTS.lastOrNull { !it.first.isAfter(date) } ?: return null
        val day = ChronoUnit.DAYS.between(start.first, date).toInt() + 1
        return if (day in 1..32) start.second to day else null
    }

    /** Tamil weekday for the same DayOfWeek numbering java.time uses (Monday = 1). */
    fun weekday(date: LocalDate): String = WEEKDAYS_TA[date.dayOfWeek.value - 1]

    /**
     * Spoken lunar-day name when a published almanac says this date is one; null means "say nothing".
     * [LunarDay.source] keeps every entry traceable, so a wrong date can be corrected rather than argued.
     */
    fun lunarDay(date: LocalDate): LunarDay? = LUNAR_DAYS[date]

    fun lunarDayName(date: LocalDate, tamil: Boolean = true): String? =
        lunarDay(date)?.let { if (tamil) it.tamil else it.english }

    fun speak(date: LocalDate, tamil: Boolean): Pair<String, String> {
        val solar = solarDate(date)
        val pakshaTa = if (isWaxing(date)) "வளர்பிறை" else "தேய்பிறை"
        val pakshaEn = if (isWaxing(date)) "waxing phase" else "waning phase"
        val lunar = lunarDay(date)
        val tamilText = buildString {
            append("இன்று ")
            append(date.dayOfMonth)
            append(' ')
            append(GREGORIAN_TA[date.monthValue - 1])
            if (solar != null) {
                append(", ")
                append(solar.first)
                append(' ')
                append(solar.second)
            }
            append(", ")
            append(weekday(date))
            append(". ")
            append(pakshaTa)
            if (lunar != null) {
                append(". இன்று ")
                append(lunar.tamil)
            }
            append(".")
        }
        val englishText = buildString {
            append("Today is ")
            append(date.dayOfMonth)
            append(' ')
            append(date.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH))
            if (solar != null) append(", Tamil month ${solar.first} ${solar.second}")
            append(", ")
            append(date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH))
            append(". $pakshaEn.")
            if (lunar != null) append(" Today is ${lunar.english}.")
        }
        return englishText to tamilText
    }

    private const val PREFS = "tamil_day_preamble_v1"
    private const val KEY_OPENED_ON = "opened_on"

    /**
     * The day's line, but only if today has not had one yet. Reads state, never writes it.
     *
     * The owner asked for it once a day ("every day at first news announcement time"), not before every
     * headline read, because a spoken date repeated through the day is noise. Keyed on the phone's own
     * calendar date, so crossing midnight is enough to start a new day; time zones and clock changes are
     * the phone's business, not this function's.
     *
     * Deliberately split from [markOpened]: the caller peeks here and commits only once the audio has
     * actually played. Marking the day before speaking would lose the announcement entirely whenever TTS
     * is unavailable, the user is on another app, or the bulletin is cancelled half-way through.
     */
    fun pendingOpening(context: Context, date: LocalDate, tamil: Boolean): Pair<String, String>? =
        if (alreadyOpenedToday(context, date)) null else speak(date, tamil)

    /** Records that today's line went out. Call only after the speech has been heard. */
    fun markOpened(context: Context, date: LocalDate) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_OPENED_ON, date.toString()).apply()
    }

    /** For tests and the widget: has today's line already been spoken? */
    fun alreadyOpenedToday(context: Context, date: LocalDate): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_OPENED_ON, null) == date.toString()
}
