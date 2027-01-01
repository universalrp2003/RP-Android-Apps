package com.universalrp.cleansweep.data

import android.content.Context
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.floor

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

    /**
     * A sunrise or sunset time as the rest of this app's Tamil says a clock time: "மாலை 6:19".
     *
     * Deliberately not 24-hour. The localization gate forbids an owned 24-hour UI clock
     * (`verify_cleaner_localization.py` scans the ui/widget/notify trees for `HH:mm`), and a Tamil listener is
     * told "மாலை 5:00 மணிக்கு" elsewhere in the catalog, so the spoken form is a part of the day plus a
     * 12-hour time. Morning is never labelled - it is the unmarked case.
     */
    fun spokenClock(place: PanchangaPlace, utcMillis: Long, tamil: Boolean): String {
        val shifted = utcMillis + place.utcOffsetMinutes * 60_000L
        val minuteOfDay = floor(shifted.toDouble() / 60_000.0).toLong().let { ((it % 1440) + 1440) % 1440 }
        val hour24 = (minuteOfDay / 60).toInt()
        val minute = (minuteOfDay % 60).toInt()
        // 12-hour, the way the catalog says a clock time. Getting this wrong is not cosmetic: TTS reads
        // "17:42" as seventeen forty-two, and an owned 24-hour clock fails verify_cleaner_localization.py.
        val hour = when (val h = hour24 % 12) { 0 -> 12; else -> h }
        val clock = "$hour:%02d".format(minute)
        val partOfDay = when (hour24) {
            in 5..11 -> if (tamil) "காலை" else "in the morning"
            in 12..15 -> if (tamil) "பிற்பகல்" else "in the afternoon"
            in 16..18 -> if (tamil) "மாலை" else "in the evening"
            else -> if (tamil) "இரவு" else "at night"
        }
        // "6:20 in the morning", not "6:20 o'clock in the morning": TTS already reads the digits as a time,
        // and the extra word only makes it clunky to listen to.
        return if (tamil) "$partOfDay $clock" else "$clock $partOfDay"
    }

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
            // Owner, 10 December 2026: "also include sunrise sunset details". Both are computed for the same
            // place as the date above, so the three cannot come from different skies.
            val rise = Panchangam.sunriseUtcMillis(place, date)
            val set = Panchangam.sunsetUtcMillis(place, date)
            if (rise != null && set != null) {
                append(". சூரிய உதயம் ")
                append(spokenClock(place, rise, true))
                append(", சூரிய அஸ்தமனம் ")
                append(spokenClock(place, set, true))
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
            val riseEn = Panchangam.sunriseUtcMillis(place, date)
            val setEn = Panchangam.sunsetUtcMillis(place, date)
            if (riseEn != null && setEn != null) {
                append(" Sunrise at ${spokenClock(place, riseEn, false)}, sunset at ${spokenClock(place, setEn, false)}.")
            }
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

    /**
     * The Tamil day that the instant [atUtcMillis] belongs to, at [place].
     *
     * The calendar this line speaks is sunrise-to-sunrise: a day opens at its sunrise, which is why
     * [Panchangam.monthStart] takes "the last sunrise at or before the ingress" rather than the ingress's
     * civil date. So an announcement made at 04:30 on Thursday belongs to WEDNESDAY's Tamil day until
     * Thursday's sun is up. The owner caught this on 9 December 2026: "If today news announcement started
     * before sunrise, or before 6 am, it would say Thursday as Wednesday" - the watcher was passing
     * `LocalDate.now()`, so a pre-dawn bulletin named the weekday that had not started yet.
     *
     * Before today's sunrise the answer is yesterday's date, and every part of the sentence follows from
     * that one date together: the weekday, the Tamil month and day number, the paksha and any அமாவாசை or
     * பௌர்ணமி all describe the same Tamil day. A place where the Sun does not rise today (polar night)
     * keeps the civil date, because there is no sunrise to turn the day.
     */
    fun tamilDayFor(place: PanchangaPlace, atUtcMillis: Long): LocalDate {
        val civil = place.localDateOf(atUtcMillis)
        val sunrise = Panchangam.sunriseUtcMillis(place, civil) ?: return civil
        return if (atUtcMillis < sunrise) civil.minusDays(1) else civil
    }

    /** [tamilDayFor] for the saved home place. */
    fun tamilDayFor(context: Context, atUtcMillis: Long): LocalDate = tamilDayFor(placeFor(context), atUtcMillis)

    /**
     * True when the Sun is up at [place] at [atUtcMillis], i.e. the Tamil day has actually turned.
     *
     * This is the gate the owner asked for on 10 December 2026: "dont announce date and other details if
     * news announced before sunrise, just announce date etc details after sunrise news announcement so all
     * will be accurate". Before sunrise the Tamil day is yesterday's, and speaking yesterday's date over
     * this morning's headlines is exactly the confusing thing he reported; saying nothing until the first
     * bulletin after sunrise is both accurate and simpler. Where the Sun neither rises nor sets (polar day)
     * there is no boundary to wait for, so the day counts as started.
     */
    fun firstNewsAt(place: PanchangaPlace, date: LocalDate): Long {
        val six = place.dayStartUtcMillis(date) + 6 * 3600000L
        return maxOf(six, Panchangam.sunriseUtcMillis(place, date) ?: six)
    }

    /**
     * v3.23 — the same morning boundary with the owner's chosen earliest hour.
     *
     * `0` (or anything outside 1..23) means the default "After sunrise". Otherwise the answer is the
     * LATER of sunrise and that hour: choosing 7 AM must never pull the first bulletin before the sun
     * is up, because the Tamil day line spoken then would be yesterday's — the exact bug the
     * 10 December 2026 rule exists to prevent.
     */
    fun firstNewsAt(place: PanchangaPlace, date: LocalDate, earliestHour24: Int): Long {
        val sunrise = firstNewsAt(place, date)
        if (earliestHour24 !in 1..23) return sunrise
        return maxOf(sunrise, place.dayStartUtcMillis(date) + earliestHour24 * 3600000L)
    }

    // Use words for the Tamil solar day at the speech boundary, retaining numeric preview dates.
    private val dayWords = ("ஒன்று இரண்டு மூன்று நான்கு ஐந்து ஆறு ஏழு எட்டு ஒன்பது பத்து " +
        "பதினொன்று பன்னிரண்டு பதின்மூன்று பதினான்கு பதினைந்து பதினாறு பதினேழு பதினெட்டு பத்தொன்பது இருபது " +
        "இருபத்தொன்று இருபத்திரண்டு இருபத்துமூன்று இருபத்துநான்கு இருபத்தைந்து இருபத்தாறு இருபத்தேழு இருபத்தெட்டு இருபத்தொன்பது முப்பது முப்பத்தொன்று முப்பத்திரண்டு").split(' ')

    fun forTamilSpeech(place: PanchangaPlace, date: LocalDate, text: String): String {
        val (month, day) = solarDate(place,date) ?: return text
        val word = dayWords.getOrNull(day-1) ?: return text
        return text.replace("$month $day,", "$month $word,")
    }

    fun dayHasTurned(place: PanchangaPlace, atUtcMillis: Long): Boolean {
        val civil = place.localDateOf(atUtcMillis)
        val rise = Panchangam.sunriseUtcMillis(place, civil) ?: return true
        val set = Panchangam.sunsetUtcMillis(place, civil) ?: return atUtcMillis >= rise
        return atUtcMillis >= rise && atUtcMillis < set
    }

    /**
     * The day's line for the CURRENT instant, or null when it must stay silent.
     *
     * Null in two cases, and they are different on purpose:
     *  - **before sunrise** - the Tamil day has not turned, so no date is spoken at all. The day is not
     *    spent: the first bulletin after sunrise still gets the whole line.
     *  - **the day's line has already gone out** - one line per Tamil day, keyed on the day
     *    [tamilDayFor] returns, not on the civil date.
     */
    fun pendingOpeningNow(context: Context, nowUtcMillis: Long, tamil: Boolean): Pair<String, String>? {
        val place = placeFor(context)
        if (!dayHasTurned(place, nowUtcMillis)) return null
        val day = tamilDayFor(place, nowUtcMillis)
        return if (alreadyOpenedToday(context, day)) null else speak(place, day, tamil)
    }

    /** The Tamil day whose line [pendingOpeningNow] would speak right now. Null-safe for scheduling. */
    fun currentTamilDay(context: Context, nowUtcMillis: Long): LocalDate = tamilDayFor(context, nowUtcMillis)

    private const val PREFS = "tamil_day_preamble_v1"
    private const val KEY_OPENED_ON = "opened_on"

    /**
     * The day's line, but only if today has not had one yet. Reads state, never writes it.
     *
     * The owner asked for it once a day ("every day at first news announcement time"), not before every
     * headline read, because a spoken date repeated through the day is noise. Keyed on the phone's own
     * Tamil day, which begins at that place's sunrise - so the key here is the date [tamilDayFor] returns,
     * not the phone's civil date. Before sunrise this is still yesterday, and the sentence says yesterday's
     * weekday because that is the day the listener is still in.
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
