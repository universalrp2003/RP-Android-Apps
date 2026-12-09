package com.universalrp.cleansweep.data

import android.content.Context
import java.time.LocalDate
import java.time.ZoneId

/**
 * The Tamil calendar line that opens the **first news bulletin of each day**.
 *
 * Requested by the owner on 9 December 2026, in his own words:
 * "இன்று 10 டிசம்பர், கார்த்திகை 24 வியாழன் தேய்பிறை ... according to that day, then start news; if
 * அம்மாவாசை or பௌர்ணமி, need to say".
 *
 * Nothing in this line is tabulated any more. Asked on 11 December 2026 to make the calendar answer belong
 * to the user's own place - "actually you can use the same data from that websites. it must be for that
 * place" - the dated tables this object used to carry (published 2026/2027 month starts, two hand-entered
 * lunar days) were replaced by [Panchangam], which works out the Sun's and the Moon's positions from
 * orbital mechanics. That removes the two failure modes the tables had: they expired, and they said
 * nothing at all once they had expired. Every value the owner quoted as a check is reproduced:
 *
 *  - 10 December 2026 = கார்த்திகை 24, Thursday;
 *  - அமாவாசை on 9 December 2026 and பௌர்ணமி on 24 December 2026 (which is also
 *  *மார்கழி 9, as the printed almanac has it);
 *  - Karthigai Deepam's full moon on Tuesday 24 November 2026.
 *
 * Because the answer is computed for [placeFor], a user in Kanyakumari gets Kanyakumari's sunrise-based
 * day boundary instead of Chennai's, and a saved place anywhere in the world gets a calendar that follows
 * the sky over that place. The day the paksha changes and the day named amavasai are now derived from the
 * same two syzygy instants, so the sentence can no longer call a day both அமாவாசை and waxing -
 * which the previous mean-synodic model could and did do, a day off on the December 2026 new moon.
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

    /**
     * The place whose sky this line is read from.
     *
     * The saved home place, because that is the place the user cares about and the place the widget and the
     * cyclone distance are already anchored to; Chennai when nothing has been saved yet, because Chennai is
     * the reference place of the printed Tamil almanacs [Panchangam] reproduces. The clock offset comes
     * from the device zone rather than a looked-up one, since every supported user and the saved place are
     * in the same zone; a traveller's calendar line moves with the phone, which is what the owner hears.
     */
    fun placeFor(context: Context): PanchangaPlace {
        val saved = runCatching { WeatherAlertStore.savedPlace(context) }.getOrNull()
            ?.takeIf { it.latitude.isFinite() && it.longitude.isFinite() }
        val offsetMinutes = runCatching {
            val zone = ZoneId.systemDefault()
            zone.rules.getOffset(java.time.LocalDateTime.now(zone)).totalSeconds / 60
        }.getOrElse { 330 }
        return if (saved != null) {
            PanchangaPlace(saved.latitude, saved.longitude, offsetMinutes)
        } else {
            // Chennai's sky, the phone's clock: nothing is saved yet, so fall back to the reference place.
            PanchangaPlace.CHENNAI.copy(utcOffsetMinutes = offsetMinutes)
        }
    }

    /** A named lunar day, and the instant it was named for. */
    data class LunarDay(val tamil: String, val english: String, val detail: String)

    /**
     * "10 December 2026 = Karthigai 24" at [place]. Returns (month name, day number), or null when the
     * Sun's sign cannot be established for that place and date.
     */
    fun solarDate(place: PanchangaPlace, date: LocalDate): Pair<String, Int>? =
        Panchangam.tamilMonth(place, date)?.let { it.tamilName to it.dayNumber }

    /** Tamil weekday for the same DayOfWeek numbering java.time uses (Monday = 1). */
    fun weekday(date: LocalDate): String = WEEKDAYS_TA[date.dayOfWeek.value - 1]

    /** Moon age in days at [place]'s midnight: 0 new, about 14.77 full, from the computed syzygy. */
    fun moonAgeDays(place: PanchangaPlace, date: LocalDate): Double = Panchangam.moonAgeDays(place, date)

    /**
     * True during the waxing half (வளர்பிறை), false during the waning half (தேய்பிறை).
     *
     * The fortnight reading the owner confirmed on 10 December 2026, now derived from the real new-moon
     * and full-moon instants instead of a mean synodic count - see [Panchangam.isWaxing].
     */
    fun isWaxing(place: PanchangaPlace, date: LocalDate): Boolean = Panchangam.isWaxing(place, date)

    /**
     * Amavasai or pournami when the Moon actually changes phase on this date at this place; null means
     * "say nothing". [LunarDay.detail] records the instant, so a day that looks wrong can be re-checked
     * against the sky instead of argued about.
     */
    fun lunarDay(place: PanchangaPlace, date: LocalDate): LunarDay? =
        Panchangam.lunarEvent(place, date)?.let { LunarDay(it.tamil, it.english, it.detail) }

    fun lunarDayName(place: PanchangaPlace, date: LocalDate, tamil: Boolean = true): String? =
        lunarDay(place, date)?.let { if (tamil) it.tamil else it.english }

    fun speak(place: PanchangaPlace, date: LocalDate, tamil: Boolean): Pair<String, String> {
        val solar = solarDate(place, date)
        val pakshaTa = if (isWaxing(place, date)) "வளர்பிறை" else "தேய்பிறை"
        val pakshaEn = if (isWaxing(place, date)) "waxing phase" else "waning phase"
        val lunar = lunarDay(place, date)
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

    /** Convenience for callers that only have a date: reads the saved place off [context]. */
    fun solarDate(context: Context, date: LocalDate): Pair<String, Int>? = solarDate(placeFor(context), date)

    /** Convenience for callers that only have a date: reads the saved place off [context]. */
    fun lunarDayName(context: Context, date: LocalDate, tamil: Boolean = true): String? =
        lunarDayName(placeFor(context), date, tamil)

    /** Convenience for callers that only have a date: reads the saved place off [context]. */
    fun isWaxing(context: Context, date: LocalDate): Boolean = isWaxing(placeFor(context), date)

    /** Convenience for callers that only have a date: reads the saved place off [context]. */
    fun speak(context: Context, date: LocalDate, tamil: Boolean): Pair<String, String> =
        speak(placeFor(context), date, tamil)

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
        if (alreadyOpenedToday(context, date)) null else speak(placeFor(context), date, tamil)

    /** Records that today's line went out. Call only after the speech has been heard. */
    fun markOpened(context: Context, date: LocalDate) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_OPENED_ON, date.toString()).apply()
    }

    /** For tests and the widget: has today's line already been spoken? */
    fun alreadyOpenedToday(context: Context, date: LocalDate): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_OPENED_ON, null) == date.toString()
}
