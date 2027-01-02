package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.RpContext

import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartResult
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Couple Muhurtham finder (owner 0.8.22).
 *
 * Given the groom's and bride's Moon stars and signs, it scans the next
 * 3, 6 or 12 months for wedding windows and returns the ten best, one per
 * day. Everything is computed offline with the existing engines
 * ([MuhurthamEngine.sunTimes], [ChartEngine], [Tarabala],
 * [KpSignificatorEngine]); no network and no new dependencies.
 *
 * Rules, in order:
 *  1. Hard reject per slot: transit Moon in Chandrashtamam, or a bad
 *     Tarabalam (Vipat / Pratyak / Naidhana), for EITHER partner.
 *  2. Hard reject per day: Rikta tithis (4, 9, 14 of either paksha),
 *     Amavasya, Tuesday and Saturday. Optionally the four inauspicious
 *     Tamil months (Aadi, Purattasi, Margazhi, Panguni).
 *  3. Morning slots 06:00-12:00 in 30-minute steps; Rahu Kalam, Yamagandam
 *     and Kuligai overlapping a slot skip it.
 *  4. Score 0..100: Tarabalam of both partners (40), Muhurtham Lagna (25,
 *     malefic in the 8th from it costs 10), Gowri good slot (15), and the
 *     7th-cusp Sub-Lord signifying 2, 7, 11 rather than 1, 6, 10 (20).
 *
 * Scores are a planning aid from traditional rules, not a guarantee.
 */
object CoupleMuhurthamEngine {

    /** Good or Moderate Porutham grade that unlocks the finder. */
    enum class Grade { GOOD, MODERATE }

    /**
     * Good: score at least 7 with Rajju and Vedha both clear.
     * Moderate: score at least 5 with Rajju clear. Anything else is no grade.
     */
    fun grade(score: Double, rajjuMet: Boolean, vedhaMet: Boolean): Grade? = when {
        score >= 7.0 && rajjuMet && vedhaMet -> Grade.GOOD
        score >= 5.0 && rajjuMet -> Grade.MODERATE
        else -> null
    }

    fun grade(report: PoruthamEngine.Report): Grade? = grade(report.totalScore, report.rajjuMet, report.vedhaMet)

    /** One partner's Moon, as star (0..26) and sign (0..11, Aries = 0). */
    data class Partner(val moonStar: Int, val moonSign: Int)

    /** Tamil solar months by sidereal Sun sign index (0 = Chithirai). */
    val TAMIL_MONTHS: List<Pair<String, String>> = listOf(
        "Chithirai" to "சித்திரை",
        "Vaikasi" to "வைகாசி",
        "Aani" to "ஆனி",
        "Aadi" to "ஆடி",
        "Aavani" to "ஆவணி",
        "Purattasi" to "புரட்டாசி",
        "Aippasi" to "ஐப்பசி",
        "Karthigai" to "கார்த்திகை",
        "Margazhi" to "மார்கழி",
        "Thai" to "தை",
        "Maasi" to "மாசி",
        "Panguni" to "பங்குனி"
    )

    /** Aadi (3), Purattasi (5), Margazhi (8), Panguni (11). */
    val INAUSPICIOUS_TAMIL_MONTHS: Set<Int> = setOf(3, 5, 8, 11)

    /** Taurus, Gemini, Cancer, Virgo, Libra, Sagittarius, Pisces. */
    private val FAVOURABLE_LAGNA: Set<Int> = setOf(1, 2, 3, 5, 6, 8, 11)

    private val MALEFIC_PLANETS: Set<Graha> = setOf(
        Graha.SUN, Graha.MARS, Graha.SATURN, Graha.RAHU, Graha.KETU
    )

    private val TARA_POINTS: Map<Tarabala, Int> = mapOf(
        Tarabala.SAMPAT to 20,
        Tarabala.ATIMITRA to 20,
        Tarabala.KSHEMA to 14,
        Tarabala.SADHANA to 14,
        Tarabala.MITRA to 14,
        Tarabala.JANMA to 8
    )

    private val MARRIAGE_FAV: Set<Int> = setOf(2, 7, 11)
    private val MARRIAGE_DEN: Set<Int> = setOf(1, 6, 10)

    enum class Reject {
        CHANDRASHTAMAM_GROOM,
        CHANDRASHTAMAM_BRIDE,
        BAD_TARA_GROOM,
        BAD_TARA_BRIDE
    }

    /** Slot-level hard rejects (Chandrashtamam and bad Tarabalam, both partners). */
    fun hardReject(
        groom: Partner,
        bride: Partner,
        transitMoonStar: Int,
        transitMoonSign: Int
    ): Reject? {
        if (MuhurthamEngine.isChandrashtamam(groom.moonSign, transitMoonSign)) {
            return Reject.CHANDRASHTAMAM_GROOM
        }
        if (MuhurthamEngine.isChandrashtamam(bride.moonSign, transitMoonSign)) {
            return Reject.CHANDRASHTAMAM_BRIDE
        }
        if (Tarabala.of(groom.moonStar, transitMoonStar) in MuhurthamEngine.BAD_TARAS) {
            return Reject.BAD_TARA_GROOM
        }
        if (Tarabala.of(bride.moonStar, transitMoonStar) in MuhurthamEngine.BAD_TARAS) {
            return Reject.BAD_TARA_BRIDE
        }
        return null
    }

    /** Rikta (4th, 9th, 14th of either paksha) or Amavasya. [tithiIndex] is 0..29. */
    fun isRiktaOrAmavasya(tithiIndex: Int): Boolean {
        val idx = ((tithiIndex % 30) + 30) % 30
        return idx == 29 || (idx % 15) in setOf(3, 8, 13)
    }

    /** Tuesday and Saturday are excluded for weddings. */
    fun isExcludedWeekday(day: DayOfWeek): Boolean =
        day == DayOfWeek.TUESDAY || day == DayOfWeek.SATURDAY

    /** Points for one window, one component each. */
    data class Score(val tara: Int, val lagna: Int, val gowri: Int, val kp: Int) {
        val total: Int get() = (tara + lagna + gowri + kp).coerceIn(0, 100)
    }

    /**
     * Pure scoring from already-computed components. Tarabalam 0..40,
     * Lagna 0..25, Gowri 0..15, KP 0..20 (base 10, +5 per marriage house,
     * -5 per denial house).
     */
    fun scoreSlot(
        groomTara: Tarabala,
        brideTara: Tarabala,
        muhurthamLagnaSign: Int,
        maleficInEighth: Boolean,
        gowriGood: Boolean,
        kpFavHits: Int,
        kpDenHits: Int
    ): Score {
        val tara = (TARA_POINTS[groomTara] ?: 0) + (TARA_POINTS[brideTara] ?: 0)
        var lagna = if (muhurthamLagnaSign in FAVOURABLE_LAGNA) 25 else 12
        if (maleficInEighth) lagna -= 10
        lagna = lagna.coerceIn(0, 25)
        val gowri = if (gowriGood) 15 else 0
        val kp = (10 + 5 * kpFavHits - 5 * kpDenHits).coerceIn(0, 20)
        return Score(tara, lagna, gowri, kp)
    }

    data class CoupleWindow(
        val date: LocalDate,
        val start: Instant,
        val end: Instant,
        val score: Int,
        val breakdown: Score,
        val muhurthamLagnaSign: Int,
        val transitMoonStar: Int,
        val tithiIndex: Int,
        val gowri: MuhurthamEngine.GowriSlot,
        val groomTara: Tarabala,
        val brideTara: Tarabala,
        val tamilMonthIndex: Int,
        val kpReasonEn: String,
        val kpReasonTa: String
    )

    /**
     * Ranks candidates by score (highest first), earliest start on ties,
     * and keeps the top [limit]. Pure, so it is unit-tested directly.
     */
    fun rank(candidates: List<CoupleWindow>, limit: Int = 10): List<CoupleWindow> =
        candidates.sortedWith(
            compareByDescending<CoupleWindow> { it.score }.thenBy { it.start }
        ).take(limit)

    /**
     * Scans [months] months from [from] (1..12) at [place] and returns the
     * ranked top windows. Synchronous native work: call on Dispatchers.Default.
     * Windows that have already started by [now] are skipped.
     */
    fun find(
        context: RpContext,
        settings: AstrologySettings,
        groom: Partner,
        bride: Partner,
        place: Place,
        from: LocalDate,
        months: Int,
        tamilMonthsOnly: Boolean,
        now: Instant = Instant.now()
    ): List<CoupleWindow> {
        val zone = runCatching { ZoneId.of(place.zoneId) }.getOrDefault(ZoneId.of("Asia/Kolkata"))
        val end = from.plusMonths(months.toLong().coerceIn(1L, 12L))
        val bestPerDay = ArrayList<CoupleWindow>()
        var date = from
        while (date.isBefore(end)) {
            bestWindowOfDay(context, settings, groom, bride, place, zone, date, tamilMonthsOnly, now)
                ?.let { bestPerDay += it }
            date = date.plusDays(1)
        }
        return rank(bestPerDay)
    }

    private fun bestWindowOfDay(
        context: RpContext,
        settings: AstrologySettings,
        groom: Partner,
        bride: Partner,
        place: Place,
        zone: ZoneId,
        date: LocalDate,
        tamilMonthsOnly: Boolean,
        now: Instant
    ): CoupleWindow? {
        val day = MuhurthamEngine.sunTimes(context, date, place, zone, settings) ?: return null
        if (isExcludedWeekday(day.weekdayAtSunrise)) return null
        if (isRiktaOrAmavasya(day.tithiIndex)) return null
        val blocked = PanchangamEngine.KalamKind.entries.map {
            PanchangamEngine.kalamWindow(it, day.weekdayAtSunrise, day.sunrise, day.sunset)
        }
        var best: CoupleWindow? = null
        for (k in 0 until 12) {
            val start = LocalDateTime.of(date, LocalTime.of(6, 0).plusMinutes(30L * k))
                .atZone(zone).toInstant()
            val end = start.plusSeconds(30L * 60L)
            if (!end.isAfter(now)) continue
            if (blocked.any { (ks, ke) -> start.isBefore(ke) && end.isAfter(ks) }) continue
            val chart = runCatching {
                ChartEngine.calculate(
                    context,
                    BirthInput(
                        name = "",
                        localDateTime = LocalDateTime.ofInstant(start, zone),
                        zoneId = zone,
                        latitudeDeg = place.lat,
                        longitudeDeg = place.lon
                    ),
                    settings
                )
            }.getOrNull() ?: continue
            val candidate = slotCandidate(chart, groom, bride, date, start, end, day, tamilMonthsOnly)
                ?: continue
            if (best == null || candidate.score > best.score) best = candidate
        }
        return best
    }

    private fun slotCandidate(
        chart: ChartResult,
        groom: Partner,
        bride: Partner,
        date: LocalDate,
        start: Instant,
        end: Instant,
        day: MuhurthamEngine.DayContext,
        tamilMonthsOnly: Boolean
    ): CoupleWindow? {
        val sunSign = chart.planet(Graha.SUN).signIndex
        if (tamilMonthsOnly && sunSign in INAUSPICIOUS_TAMIL_MONTHS) return null
        val transitStar = chart.moon.starIndex
        val transitSign = chart.moon.signIndex
        if (hardReject(groom, bride, transitStar, transitSign) != null) return null

        val lagna = Nakshatra.signIndexOf(chart.ascendantSidereal)
        val eighth = (lagna + 7) % 12
        val malefic = MALEFIC_PLANETS.any { chart.planet(it).signIndex == eighth }

        val csl = SubLordTable.subLordOf(chart.cuspsSidereal[6]).lord
        val signified = KpSignificatorEngine.houseSignificators(chart)
            .filter { hs -> csl in (hs.levelA + hs.levelB + hs.levelC + hs.levelD) }
            .map { it.house }
            .toSet()
        val fav = signified.intersect(MARRIAGE_FAV)
        val den = signified.intersect(MARRIAGE_DEN)

        val breakdown = scoreSlot(
            groomTara = Tarabala.of(groom.moonStar, transitStar),
            brideTara = Tarabala.of(bride.moonStar, transitStar),
            muhurthamLagnaSign = lagna,
            maleficInEighth = malefic,
            gowriGood = day.gowri.good,
            kpFavHits = fav.size,
            kpDenHits = den.size
        )

        val reasonEn = buildString {
            append("7th Cusp Sub-Lord ${csl.name(false)} signifies ")
            append(if (fav.isEmpty()) "no marriage house (2, 7, 11)" else fav.sorted().joinToString(", "))
            if (den.isNotEmpty()) append("; caution: ${den.sorted().joinToString(", ")}")
        }
        val reasonTa = buildString {
            append("7ஆம் பாவ உபநாதன் ${csl.name(true)} குறிப்பது ")
            append(if (fav.isEmpty()) "திருமணப் பாவம் (2, 7, 11) இல்லை" else fav.sorted().joinToString(", "))
            if (den.isNotEmpty()) append("; கவனம்: ${den.sorted().joinToString(", ")}")
        }

        return CoupleWindow(
            date = date,
            start = start,
            end = end,
            score = breakdown.total,
            breakdown = breakdown,
            muhurthamLagnaSign = lagna,
            transitMoonStar = transitStar,
            tithiIndex = day.tithiIndex,
            gowri = day.gowri,
            groomTara = Tarabala.of(groom.moonStar, transitStar),
            brideTara = Tarabala.of(bride.moonStar, transitStar),
            tamilMonthIndex = sunSign,
            kpReasonEn = reasonEn,
            kpReasonTa = reasonTa
        )
    }
}
