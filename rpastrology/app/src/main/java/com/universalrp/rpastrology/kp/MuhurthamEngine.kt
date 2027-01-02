package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.RpContext

import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.SwissEphBridge
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.roundToLong

/**
 * KP Muhurtham & best-good-time finder (owner 0.7.0 suite).
 *
 * Day quality comes from the classical Tamil panchangam layer (Gowri
 * slots, tithi/yoga at sunrise, Rahu/Yama/Gulika kalams, Hora) and
 * personal readiness from Tarabalam + Chandrashtamam against the
 * selected native; the candidate instant is then judged by KP rules:
 * the Muhurtha Lagna Sub-Lord must signify the event's houses.
 */
object MuhurthamEngine {

    enum class EventType(
        val titleEn: String,
        val titleTa: String,
        /** KP houses the event's Sub-Lord should signify. */
        val favHouses: Set<Int>,
        /** KP houses that weaken the Muhurtha Lagna Sub-Lord. */
        val denHouses: Set<Int>,
        /** Cusp whose Sub-Lord decides the matter (for display/tests). */
        val decidingHouse: Int
    ) {
        MARRIAGE("Marriage", "திருமணம்", setOf(2, 7, 11), setOf(1, 6, 10), 7),
        HOUSEWARMING("Housewarming / Property", "கிரகப்பிரவேசம் / சொத்து", setOf(4, 11), setOf(3, 8, 12), 4),
        VEHICLE("Vehicle Purchase", "வாகனம் வாங்க", setOf(4, 11), setOf(3, 8, 12), 4),
        BUSINESS_JOB("Business / Job Start", "தொழில் / வேலை தொடக்கம்", setOf(2, 6, 10, 11), setOf(5, 9, 12), 10),
        TRAVEL("Travel", "பயணம்", setOf(3, 9, 11), setOf(2, 8, 10), 12),
        MEDICAL("Medical / Surgery", "சிகிச்சை / அறுவை சிகிச்சை", setOf(5, 11), setOf(6, 8, 12), 6),
        EDUCATION("Child Naming / Education", "பெயர் சூட்டுதல் / கல்வி", setOf(4, 5, 9, 11), setOf(6, 8, 12), 9);

        fun title(tamil: Boolean): String = if (tamil) titleTa else titleEn
    }

    /** Gowri Panchangam slots of the solar day (good five first). */
    enum class GowriSlot(val en: String, val ta: String, val good: Boolean) {
        AMIRTHAM("Amirtham", "அமிர்தம்", true),
        UTHI("Uthi", "உத்தி", true),
        LABAM("Labam", "லாபம்", true),
        SUBAM("Subam", "சுபம்", true),
        DHANAM("Dhanam", "தனம்", true),
        ROGAM("Rogam", "ரோகம்", false),
        SORAM("Soram", "சோரம்", false),
        VISHAM("Visham", "விஷம்", false);

        fun name(tamil: Boolean): String = if (tamil) ta else en
    }

    /**
     * Gowri slot for a solar day: slots rotate one per tithi from a
     * weekday-specific starting point at Shukla Pratipada (the classic
     * printed Tamil panchangam table). [tithiIndex] is 0..29 from the
     * new moon (PanchangamEngine.Tithi.index, taken at sunrise).
     */
    fun gowriSlot(weekdayAtSunrise: DayOfWeek, tithiIndex: Int): GowriSlot {
        val base = when (weekdayAtSunrise) {
            DayOfWeek.SUNDAY -> 2 // Labam
            DayOfWeek.MONDAY -> 0 // Amirtham
            DayOfWeek.TUESDAY -> 7 // Visham
            DayOfWeek.WEDNESDAY -> 5 // Rogam
            DayOfWeek.THURSDAY -> 4 // Dhanam
            DayOfWeek.FRIDAY -> 3 // Subam
            DayOfWeek.SATURDAY -> 1 // Uthi
        }
        val abs = ((tithiIndex % 30) + 30) % 30
        return GowriSlot.entries[(base + abs) % 8]
    }

    val GOOD_TARAS: Set<Tarabala> = setOf(
        Tarabala.SAMPAT, Tarabala.KSHEMA, Tarabala.SADHANA,
        Tarabala.MITRA, Tarabala.ATIMITRA
    )
    val BAD_TARAS: Set<Tarabala> = setOf(
        Tarabala.VIPAT, Tarabala.PRATYAK, Tarabala.NAIDANA
    )

    /** 8th sign from the natal Moon sign = Chandrashtamam. */
    fun isChandrashtamam(natalMoonSign: Int, transitMoonSign: Int): Boolean =
        ((transitMoonSign - natalMoonSign + 12) % 12) == 7

    // Dusta (Marana/Kari) yogas to avoid for auspicious beginnings:
    // Atiganda(5), Shoola(8), Ganda(9), Vyaghata(12), Vajra(14),
    // Vyatipata(16), Parigha(18), Vaidhriti(26).
    private val DUSTA_YOGAS = setOf(5, 8, 9, 12, 14, 16, 18, 26)

    /**
     * Classical day disqualifiers for auspicious events: Ashtami /
     * Navami / Amavasai tithis and destructive yogas (Kari Naal).
     * [tithiIndex] is 0-based from the new moon.
     */
    fun isDayDisqualified(tithiIndex: Int, yogaIndex: Int): Boolean =
        tithiIndex in setOf(7, 8, 22, 23, 29) || yogaIndex in DUSTA_YOGAS

    private val BENEFIC_HORAS: Set<Graha> = setOf(
        Graha.JUPITER, Graha.VENUS, Graha.MERCURY, Graha.MOON
    )

    /**
     * Inauspicious-tithi deduction for auspicious beginnings
     * (owner 0.7.8), by 0-based tithi index: Amavasya (29) -25;
     * Chaturdashi (13, 28) -20; Ashtami (7, 22), Navami (8, 23)
     * and the remaining Rikta tithis (3, 18) -15; else 0.
     */
    fun tithiPenalty(tithiIndex: Int): Int = when (tithiIndex) {
        29 -> 25
        13, 28 -> 20
        7, 22, 8, 23, 3, 18 -> 15
        else -> 0
    }

    /**
     * Pure candidate score (0..100) — unit-tested without ephemeris.
     * Positive components are capped at 100 first; then penalties
     * apply (owner 0.7.8): bad tara -25, Janma tara -12, KP negating
     * houses -15 each (and any negating house caps the score at 82),
     * inauspicious tithi per [tithiPenalty]. 100 therefore requires
     * a genuinely clean window: no negations, no penalties.
     */
    fun scoreCandidate(
        cslSignifiedHouses: Set<Int>,
        event: EventType,
        horaLord: Graha,
        gowriGood: Boolean,
        tara: Tarabala?,
        tithiIndex: Int
    ): Int {
        val favHits = cslSignifiedHouses.intersect(event.favHouses).size
        val denHits = cslSignifiedHouses.intersect(event.denHouses).size
        var score = 45 + favHits * 14
        if (horaLord in BENEFIC_HORAS) score += 10
        score += if (gowriGood) 15 else -20
        if (tara != null && tara in GOOD_TARAS) score += 10
        score = score.coerceAtMost(100)
        when {
            tara == null -> Unit
            tara == Tarabala.JANMA -> score -= 12
            tara in BAD_TARAS -> score -= 25
        }
        score -= denHits * 15
        score -= tithiPenalty(tithiIndex)
        if (denHits > 0) score = score.coerceAtMost(82)
        return score.coerceIn(0, 100)
    }

    data class DayContext(
        val date: LocalDate,
        val sunrise: Instant,
        val sunset: Instant,
        val nextSunrise: Instant?,
        val weekdayAtSunrise: DayOfWeek,
        val tithiIndex: Int,
        val yogaIndex: Int,
        val moonStar: Int,
        val moonSign: Int,
        val gowri: GowriSlot
    )

    data class Window(
        val start: Instant,
        val end: Instant,
        val score: Int,
        val lagnaSign: Int,
        val csl: Graha,
        val horaLord: Graha,
        val tithiIndex: Int,
        val yogaIndex: Int,
        val moonStar: Int,
        val reasoningEn: String,
        val reasoningTa: String
    )

    private fun jdToInstant(jd: Double): Instant? =
        if (jd > 0.0) Instant.ofEpochSecond(((jd - 2440587.5) * 86400.0).roundToLong()) else null

    /** Sunrise/sunset (and next sunrise) for [date] at [place]. */
    fun sunTimes(
        context: RpContext, date: LocalDate, place: Place, zone: ZoneId,
        settings: AstrologySettings = AstrologySettings.DEFAULT
    ): DayContext? {
        SwissEphBridge.ensureEphemerisFiles(context)
        val jdMidnight = AstroMath.juldayUt(date.atStartOfDay(), zone)
        val sunriseJd = SwissEphBridge.riseTrans(
            jdMidnight - 0.25, place.lon, place.lat, SwissEphBridge.SE_CALC_RISE
        )
        val sunrise = jdToInstant(sunriseJd) ?: return null
        val sunset = jdToInstant(
            SwissEphBridge.riseTrans(sunriseJd + 0.02, place.lon, place.lat, SwissEphBridge.SE_CALC_SET)
        ) ?: return null
        val nextSunrise = jdToInstant(
            SwissEphBridge.riseTrans(sunriseJd + 0.9, place.lon, place.lat, SwissEphBridge.SE_CALC_RISE)
        )
        val chart = ChartEngine.calculate(
            context,
            BirthInput("", LocalDateTime.ofInstant(sunrise, zone), zone, place.lat, place.lon),
            settings
        )
        val tithi = PanchangamEngine.tithi(chart.planet(Graha.SUN).siderealLon, chart.moon.siderealLon)
        val weekdayAtSunrise = sunrise.atZone(zone).dayOfWeek
        return DayContext(
            date = date,
            sunrise = sunrise,
            sunset = sunset,
            nextSunrise = nextSunrise,
            weekdayAtSunrise = weekdayAtSunrise,
            tithiIndex = tithi.index,
            yogaIndex = PanchangamEngine.yogaIndex(
                chart.planet(Graha.SUN).siderealLon, chart.moon.siderealLon
            ),
            moonStar = chart.moon.starIndex,
            moonSign = chart.moon.signIndex,
            gowri = gowriSlot(weekdayAtSunrise, tithi.index)
        )
    }

    /** Abhijit Muhurtham: the 8th of 15 equal muhurthas of the day. */
    fun abhijitWindow(day: DayContext): Pair<Instant, Instant> {
        val len = (day.sunset.epochSecond - day.sunrise.epochSecond)
        val start = day.sunrise.plusSeconds(len * 7 / 15)
        val end = day.sunrise.plusSeconds(len * 8 / 15)
        return start to end
    }

    /**
     * Brahma Muhurtham: sunrise − 96 min to sunrise − 48 min (exact
     * 48-minute window) — the same fixed formula as the Details PDF.
     */
    fun brahmaWindow(day: DayContext): Pair<Instant, Instant> =
        day.sunrise.minusSeconds(96L * 60L) to day.sunrise.minusSeconds(48L * 60L)

    /**
     * Scans [dayCount] days from [from] for the ten best windows for
     * [event]. Synchronous native work — call on Dispatchers.Default.
     * Day-level classical filters run first (cheap), then 10-minute
     * candidate charts are judged by KP Lagna Sub-Lord signification.
     * Consecutive slots merge into one window only when the rising
     * Lagna sign AND the Lagna Sub-Lord stay identical (owner 0.7.8).
     */
    fun scan(
        context: RpContext,
        settings: AstrologySettings,
        native: ChartResult?,
        place: Place,
        from: LocalDate,
        dayCount: Int,
        event: EventType
    ): List<Window> {
        val zone = runCatching { ZoneId.of(place.zoneId) }.getOrDefault(ZoneId.of("Asia/Kolkata"))
        val windows = ArrayList<Window>()
        for (offset in 0 until dayCount.coerceIn(1, 366)) {
            val date = from.plusDays(offset.toLong())
            val day = sunTimes(context, date, place, zone, settings) ?: continue
            if (isDayDisqualified(day.tithiIndex, day.yogaIndex)) continue
            if (!day.gowri.good) {
                // Poor Gowri slots heavily penalise but do not forbid;
                // kept only when a personal tara is strong (see below).
                if (native == null) continue
            }
            val nativeMoonStar = native?.moon?.starIndex
            val nativeMoonSign = native?.moon?.signIndex
            if (nativeMoonStar != null) {
                // Sunrise-tara day gate (cheap); slot-level tara and
                // Chandrashtamam are judged per candidate below.
                val tara = Tarabala.of(nativeMoonStar, day.moonStar)
                if (tara in BAD_TARAS) continue
            }
            val kalams = PanchangamEngine.KalamKind.entries.map {
                PanchangamEngine.kalamWindow(it, day.weekdayAtSunrise, day.sunrise, day.sunset)
            }
            var t = day.sunrise
            val stepSec = 10L * 60L
            var pending: Window? = null
            while (t.isBefore(day.sunset)) {
                val wEnd = t.plusSeconds(stepSec).let { if (it.isAfter(day.sunset)) day.sunset else it }
                val blocked = kalams.any { (ks, ke) -> t.isBefore(ke) && wEnd.isAfter(ks) }
                if (blocked) {
                    pending?.let { windows += it }
                    pending = null
                    t = t.plusSeconds(stepSec)
                    continue
                }
                val chart = ChartEngine.calculate(
                    context,
                    BirthInput("", LocalDateTime.ofInstant(t, zone), zone, place.lat, place.lon),
                    settings
                )
                // Chandrashtamam at the candidate instant: hard-exclude
                // (owner 0.7.8) — never offered as a good window.
                if (nativeMoonSign != null && isChandrashtamam(nativeMoonSign, chart.moon.signIndex)) {
                    pending?.let { windows += it }
                    pending = null
                    t = t.plusSeconds(stepSec)
                    continue
                }
                val csl = SubLordTable.subLordOf(chart.ascendantSidereal).lord
                val sigByPlanet = HashMap<Graha, MutableSet<Int>>()
                for (hs in KpSignificatorEngine.houseSignificators(chart)) {
                    for (g in hs.levelA + hs.levelB + hs.levelC + hs.levelD) {
                        sigByPlanet.getOrPut(g) { mutableSetOf() }.add(hs.house)
                    }
                }
                val sigHouses = sigByPlanet[csl].orEmpty()
                val hora = PanchangamEngine.horaLordAt(
                    day.sunrise, day.sunset,
                    day.nextSunrise ?: day.sunset.plusSeconds(12L * 3600L),
                    t, day.weekdayAtSunrise
                )
                val tara = nativeMoonStar?.let { Tarabala.of(it, chart.moon.starIndex) }
                val slotTithi = PanchangamEngine.tithi(
                    chart.planet(Graha.SUN).siderealLon, chart.moon.siderealLon
                )
                val slotYoga = PanchangamEngine.yogaIndex(
                    chart.planet(Graha.SUN).siderealLon, chart.moon.siderealLon
                )
                val score = scoreCandidate(sigHouses, event, hora, day.gowri.good, tara, slotTithi.index)
                if (score >= 55) {
                    val favHits = sigHouses.intersect(event.favHouses)
                    val denHits = sigHouses.intersect(event.denHouses)
                    val reasoningEn = buildString {
                        append("Lagna Sub-Lord ${csl.name(false)} signifies ")
                        append(if (favHits.isEmpty()) "no ${event.titleEn} houses" else favHits.sorted().joinToString(", "))
                        if (denHits.isNotEmpty()) append("; caution: ${denHits.sorted().joinToString(", ")}")
                        if (hora in BENEFIC_HORAS) append("; benefic Hora (${hora.name(false)})")
                        append("; ${day.gowri.en} slot")
                        if (tara != null) append("; ${tara.en} tara")
                    }
                    val reasoningTa = buildString {
                        append("லக்ன உபநாதன் ${csl.name(true)} ")
                        append(if (favHits.isEmpty()) "${event.titleTa} பாவங்களைக் குறிக்கவில்லை" else favHits.sorted().joinToString(", ") + "ஐக் குறிக்கிறது")
                        if (denHits.isNotEmpty()) append("; கவனம்: ${denHits.sorted().joinToString(", ")}")
                        if (hora in BENEFIC_HORAS) append("; சுப ஹோரை (${hora.name(true)})")
                        append("; ${day.gowri.ta} நேரம்")
                        if (tara != null) append("; ${tara.ta} தாரம்")
                    }
                    val w = Window(
                        start = t, end = wEnd, score = score,
                        lagnaSign = Nakshatra.signIndexOf(chart.ascendantSidereal),
                        csl = csl, horaLord = hora,
                        tithiIndex = slotTithi.index, yogaIndex = slotYoga,
                        moonStar = chart.moon.starIndex,
                        reasoningEn = reasoningEn, reasoningTa = reasoningTa
                    )
                    // Merge ONLY identical Lagna sign + Sub-Lord slots
                    // (owner 0.7.8): the window score is the minimum
                    // slot score, so no slot overstates the window.
                    val cur = pending
                    if (cur != null && t == cur.end &&
                        cur.lagnaSign == w.lagnaSign && cur.csl == w.csl
                    ) {
                        pending = cur.copy(end = wEnd, score = minOf(cur.score, score))
                    } else {
                        cur?.let { windows += it }
                        pending = w
                    }
                } else {
                    pending?.let { windows += it }
                    pending = null
                }
                t = t.plusSeconds(stepSec)
            }
            pending?.let { windows += it }
        }
        return windows.sortedWith(compareByDescending<Window> { it.score }.thenBy { it.start }).take(10)
    }
}
