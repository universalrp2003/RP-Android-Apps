package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.ChartResult
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One favorable / avoid clock window today. */
data class TodayWindow(
    val start: Instant,
    val end: Instant,
    val labelEn: String,
    val labelTa: String
)

/**
 * Offline daily forecast for one natal chart (owner 0.8.8): the
 * MonthlyGoodDays day verdict (Tara Balam + Chandrashtamam + tithi),
 * the active Dasha–Bhukti–Antara, favorable Hora windows, Rahu/
 * Yamagandam avoid windows and a plain-language bilingual summary.
 * Everything is computed from the natal chart plus injected transit
 * longitudes (Swiss Ephemeris on device; synthetic in tests) — no
 * network, no stored horoscopes.
 */
data class TodayForecast(
    val date: LocalDate,
    val mood: CalendarMood,
    val chandrashtamam: Boolean,
    val tara: Tarabala?,
    val transitMoonSign: Int,
    val transitMoonStar: Int,
    val chain: List<Graha>,
    val antaraHouses: List<Int>,
    val bestWindows: List<TodayWindow>,
    val avoidWindows: List<TodayWindow>,
    val gowriSlotEn: String,
    val gowriSlotTa: String,
    val gowriGood: Boolean,
    val summaryEn: List<String>,
    val summaryTa: List<String>,
    val transitEn: String,
    val transitTa: String
) {
    val verdictEn: String get() = when (mood) {
        CalendarMood.GREEN -> "Good Day"
        CalendarMood.AMBER -> "Mixed Day"
        CalendarMood.RED -> "Caution Day"
    }

    val verdictTa: String get() = when (mood) {
        CalendarMood.GREEN -> "நல்ல நாள்"
        CalendarMood.AMBER -> "நடுநிலை நாள்"
        CalendarMood.RED -> "கவனமான நாள்"
    }

    /** 0 green, 1 amber, 2 red — matches the KP Brain hero levels. */
    val clearLevel: Int get() = when (mood) {
        CalendarMood.GREEN -> 0
        CalendarMood.AMBER -> 1
        CalendarMood.RED -> 2
    }

    val confidence: Int get() = when (mood) {
        CalendarMood.GREEN -> 85
        CalendarMood.AMBER -> 70
        CalendarMood.RED -> 78
    }

    fun verdict(tamil: Boolean): String = if (tamil) verdictTa else verdictEn

    fun summary(tamil: Boolean): List<String> = if (tamil) summaryTa else summaryEn

    fun windowRangeText(w: TodayWindow, zone: ZoneId, tamil: Boolean): String {
        val fmt = DateTimeFormatter.ofPattern("hh:mm a", if (tamil) Locale("ta") else Locale.ENGLISH)
        return "${fmt.format(w.start.atZone(zone))} – ${fmt.format(w.end.atZone(zone))}"
    }

    fun bestWindowText(zone: ZoneId, tamil: Boolean): String =
        bestWindows.firstOrNull()?.let { w ->
            "${if (tamil) w.labelTa else w.labelEn}: ${windowRangeText(w, zone, tamil)}"
        } ?: if (tamil) "சிறந்த நேரம்: $gowriSlotTa" else "Best window: $gowriSlotEn"

    fun avoidWindowText(zone: ZoneId, tamil: Boolean): String =
        avoidWindows.joinToString("; ") { w ->
            "${if (tamil) w.labelTa else w.labelEn} ${windowRangeText(w, zone, tamil)}"
        }
}

object TodayForecastEngine {

    /** House → everyday life areas (summary mapping). */
    private val AREA_EN = mapOf(
        1 to "self-care and routine", 2 to "money and family matters",
        3 to "travel, efforts and short trips", 4 to "home and family peace",
        5 to "children, education and family joy", 6 to "work, duties and clearing debts",
        7 to "partnership and family harmony", 8 to "avoiding risks and joint money",
        9 to "fortune, learning and guru matters", 10 to "career and public work",
        11 to "gains, income and friends", 12 to "rest, expenses control and charity"
    )
    private val AREA_TA = mapOf(
        1 to "சுய பராமரிப்பு & தினசரி வேலைகள்", 2 to "பணம் & குடும்ப விஷயங்கள்",
        3 to "பயணம், முயற்சிகள் & குறுகிய பயணங்கள்", 4 to "வீடு & குடும்ப அமைதி",
        5 to "பிள்ளைகள், கல்வி & குடும்ப மகிழ்ச்சி", 6 to "வேலை, கடமைகள் & கடன் தீர்ப்பு",
        7 to "துணை & குடும்ப இணக்கம்", 8 to "அபாயங்கள் & கூட்டுப் பணம் தவிர்ப்பு",
        9 to "அதிர்ஷ்டம், கல்வி & குரு விஷயங்கள்", 10 to "தொழில் & பொது வேலைகள்",
        11 to "லாபம், வருமானம் & நண்பர்கள்", 12 to "ஓய்வு, செலவுக் கட்டுப்பாடு & தானம்"
    )

    fun compute(
        chart: ChartResult,
        settings: AstrologySettings,
        today: LocalDate,
        siderealLonAt: (Graha, Instant) -> Double? = { _, _ -> null }
    ): TodayForecast {
        val zone = chart.input.zoneId
        val noon = today.atTime(12, 0).atZone(zone).toInstant()
        val birth = chart.input.localDateTime.atZone(zone).toInstant()

        val transitMoonLon = siderealLonAt(Graha.MOON, noon) ?: chart.moon.siderealLon
        val transitSunLon = siderealLonAt(Graha.SUN, noon)
            ?: chart.planet(Graha.SUN).siderealLon
        val transitMoonSign = Nakshatra.signIndexOf(transitMoonLon)
        val transitMoonStar = Nakshatra.starIndexOf(transitMoonLon)

        val tithi = PanchangamEngine.tithi(transitSunLon, transitMoonLon)
        val yoga = PanchangamEngine.yogaIndex(transitSunLon, transitMoonLon)
        val mood = MonthlyGoodDaysEngine.classify(
            natalMoonSign = chart.moon.signIndex,
            natalMoonStar = chart.moon.starIndex,
            transitMoonSign = transitMoonSign,
            transitMoonStar = transitMoonStar,
            tithiIndex = tithi.index,
            yogaIndex = yoga
        )
        val chandrashtamam = MuhurthamEngine.isChandrashtamam(chart.moon.signIndex, transitMoonSign)
        val tara = Tarabala.of(chart.moon.starIndex, transitMoonStar)

        val chain = Vimshottari.runningChain(
            birth, chart.moon.siderealLon, noon, levels = 3, yearDays = settings.yearDays
        ).map { it.lord }
        val antaraLord = chain.lastOrNull() ?: chart.dashaBalanceLord
        val antaraPos = chart.planet(antaraLord)
        val antaraHouses = listOf(
            KpSignificatorEngine.cuspHouseOf(chart, antaraPos.siderealLon),
            KpSignificatorEngine.cuspHouseOf(chart, chart.planet(antaraPos.starLord).siderealLon)
        ).distinct().sorted()

        // ---- Clock windows (sunrise based; empty when ephemeris for
        // sunrise is unavailable, e.g. JVM tests — degrade honestly).
        var bestWindows = emptyList<TodayWindow>()
        var avoidWindows = emptyList<TodayWindow>()
        var gowriSlot = MuhurthamEngine.GowriSlot.AMIRTHAM
        val times = runCatching {
            PanchangamEngine.sunTimesForDay(today, zone, chart.input.latitudeDeg, chart.input.longitudeDeg)
        }.getOrNull()
        val sunrise = times?.sunrise
        val sunset = times?.sunset
        val nextSunrise = times?.nextSunrise
        if (sunrise != null && sunset != null && nextSunrise != null) {
            val weekdayAtSunrise = sunrise.atZone(zone).dayOfWeek
            gowriSlot = MuhurthamEngine.gowriSlot(weekdayAtSunrise, tithi.index)
            val rahu = PanchangamEngine.kalamWindow(
                PanchangamEngine.KalamKind.RAHU_KALAM, weekdayAtSunrise, sunrise, sunset
            )
            val yama = PanchangamEngine.kalamWindow(
                PanchangamEngine.KalamKind.YAMAGANDAM, weekdayAtSunrise, sunrise, sunset
            )
            avoidWindows = listOf(
                TodayWindow(rahu.first, rahu.second, "Rahu Kalam", "ராகு காலம்"),
                TodayWindow(yama.first, yama.second, "Yamagandam", "எமகண்டம்")
            )
            val lagnaSubLord = RulingPlanets.levelsOf(chart.ascendantSidereal).subLord
            val transitMoonStarLord = Nakshatra.lordOfStar(transitMoonStar)
            val favorable = chain.toSet() + setOf(
                transitMoonStarLord, lagnaSubLord, PanchangamEngine.weekdayLord(weekdayAtSunrise)
            )
            bestWindows = horaWindows(sunrise, sunset, nextSunrise, weekdayAtSunrise)
                .filter { it.third in favorable }
                .take(2)
                .map { (s, e, lord) ->
                    TodayWindow(s, e, "Hora · ${lord.name(false)}", "ஹோரை · ${lord.name(true)}")
                }
        } else {
            gowriSlot = MuhurthamEngine.gowriSlot(today.dayOfWeek, tithi.index)
        }

        // ---- Transit snapshot (Moon always; Saturn/Jupiter by sign) --
        fun transitLine(tamil: Boolean): String {
            val lagnaSign = Nakshatra.signIndexOf(chart.ascendantSidereal)
            val parts = ArrayList<String>()
            parts += if (tamil) {
                "சந்திரன்: ${Names.sign(transitMoonSign, true)} (${fromLagna(lagnaSign, transitMoonSign)}ஆம் இடம் லக்னத்தில் இருந்து)"
            } else {
                "Moon in ${Names.sign(transitMoonSign, false)} (${ordinal(fromLagna(lagnaSign, transitMoonSign))} from Lagna)"
            }
            for (g in listOf(Graha.JUPITER, Graha.SATURN)) {
                val lon = siderealLonAt(g, noon) ?: continue
                val sign = Nakshatra.signIndexOf(lon)
                parts += if (tamil) {
                    "${g.name(true)}: ${Names.sign(sign, true)} (${fromLagna(lagnaSign, sign)}ஆம் இடம் லக்னத்தில் இருந்து)"
                } else {
                    "${g.name(false)} in ${Names.sign(sign, false)} (${ordinal(fromLagna(lagnaSign, sign))} from Lagna)"
                }
            }
            return parts.joinToString("; ")
        }

        // ---- Plain-language summary --------------------------------
        fun areas(tamil: Boolean): String {
            val map = if (tamil) AREA_TA else AREA_EN
            val picked = antaraHouses.take(2).mapNotNull { map[it] }
            return picked.joinToString(", ").ifBlank { if (tamil) "தினசரி வேலைகள்" else "daily work" }
        }

        fun summary(tamil: Boolean): List<String> {
            val verdict = if (tamil) {
                when (mood) {
                    CalendarMood.GREEN -> "நல்ல நாள்"
                    CalendarMood.AMBER -> "நடுநிலை நாள்"
                    CalendarMood.RED -> "கவனமான நாள்"
                }
            } else {
                when (mood) {
                    CalendarMood.GREEN -> "Good day"
                    CalendarMood.AMBER -> "Mixed day"
                    CalendarMood.RED -> "Caution day"
                }
            }
            val line1 = if (tamil) {
                "இன்று $verdict — ${antaraLord.name(true)} காலம் ${areas(true)}க்கு சாதகம்."
            } else {
                "$verdict — the ${antaraLord.name(false)} period favours ${areas(false)}."
            }
            val line2 = when (mood) {
                CalendarMood.RED -> if (tamil) {
                    buildString {
                        append("புதிய முயற்சிகள், பயணத் தொடக்கம், கடன் கொடுத்தலைத் தவிர்க்கவும்")
                        if (chandrashtamam) append(" — சந்திராஷ்டமம் உள்ளது; மனம் அமைதியின்றி இருக்கலாம்")
                        append(". ஏற்கனவே தொடங்கிய வேலைகளை மட்டும் முடிக்கவும்.")
                    }
                } else {
                    buildString {
                        append("Avoid new ventures, starting travel and lending money")
                        if (chandrashtamam) append(" — Chandrashtamam is active; the mind may feel unsettled")
                        append(". Finish only tasks already begun.")
                    }
                }
                CalendarMood.AMBER -> if (tamil) {
                    "கலவையான நாள் — வழக்கமான வேலைகள் சுமூகமாக நடக்கும்; பெரிய முடிவுகளைச் சிறந்த நேரத்தில் மட்டும் எடுக்கவும்."
                } else {
                    "A mixed day — routine work flows smoothly; take big decisions only during the best window."
                }
                CalendarMood.GREEN -> if (tamil) {
                    "முக்கிய வேலைகளைத் தொடங்கவும், பேச்சுவார்த்தைகள் & பயணங்களுக்கு ஏற்ற நாள் — சிறந்த நேரத்தைப் பயன்படுத்தவும்."
                } else {
                    "A good day to begin important work, negotiate and travel — use the best window below."
                }
            }
            val line3 = if (tamil) {
                "${tara?.name(true) ?: ""} தாராபலம்"
            } else {
                "${tara?.name(false) ?: ""} Tara Balam"
            }
            return listOf(line1, line2, line3)
        }

        return TodayForecast(
            date = today,
            mood = mood,
            chandrashtamam = chandrashtamam,
            tara = tara,
            transitMoonSign = transitMoonSign,
            transitMoonStar = transitMoonStar,
            chain = chain,
            antaraHouses = antaraHouses,
            bestWindows = bestWindows,
            avoidWindows = avoidWindows,
            gowriSlotEn = gowriSlot.en,
            gowriSlotTa = gowriSlot.ta,
            gowriGood = gowriSlot.good,
            summaryEn = summary(false),
            summaryTa = summary(true),
            transitEn = transitLine(false),
            transitTa = transitLine(true)
        )
    }

    private fun fromLagna(lagnaSign: Int, sign: Int): Int = ((sign - lagnaSign + 12) % 12) + 1

    private fun ordinal(n: Int): String = when (n) {
        1 -> "1st"; 2 -> "2nd"; 3 -> "3rd"; else -> "${n}th"
    }

    /** 12 day + 12 night hora segments as (start, end, lord). */
    private fun horaWindows(
        sunrise: Instant,
        sunset: Instant,
        nextSunrise: Instant,
        weekdayAtSunrise: java.time.DayOfWeek
    ): List<Triple<Instant, Instant, Graha>> {
        val out = ArrayList<Triple<Instant, Instant, Graha>>(24)
        fun segments(from: Instant, to: Instant) {
            val span = (to.toEpochMilli() - from.toEpochMilli()).coerceAtLeast(1L)
            val seg = span / 12.0
            for (i in 0 until 12) {
                val s = Instant.ofEpochMilli(from.toEpochMilli() + Math.round(i * seg))
                val e = Instant.ofEpochMilli(from.toEpochMilli() + Math.round((i + 1) * seg))
                val mid = Instant.ofEpochMilli((s.toEpochMilli() + e.toEpochMilli()) / 2)
                val lord = PanchangamEngine.horaLordAt(sunrise, sunset, nextSunrise, mid, weekdayAtSunrise)
                out += Triple(s, e, lord)
            }
        }
        segments(sunrise, sunset)
        segments(sunset, nextSunrise)
        return out
    }
}
