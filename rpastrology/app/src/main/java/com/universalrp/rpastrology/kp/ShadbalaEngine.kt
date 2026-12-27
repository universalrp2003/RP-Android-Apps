package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.PlanetPosition
import java.time.DayOfWeek
import java.time.Instant
import kotlin.math.abs

/**
 * Shadbala (sixfold strength, virupas) and Bhava Bala in the Parashari
 * scheme, computed from sidereal longitudes, Placidus cusps, speeds and
 * the birth day/night segment.
 *
 * Components (maxima): Sthana — Uchcha 60, Saptavarga 45 (simplified
 * varga weighting), Kendradi 15, Drekkana 15, Oja-Yugma 15; Dig 60
 * from the graha's strong direction point (lagna/MC/IC/7th cusp);
 * Kala — Nathonnata 30 (elapsed portion of the day or night segment)
 * plus Hora 15; Cheshta 60 (retrograde full; direct scaled by speed).
 * BPHS also defines Nishta and Drik balas: schools fold these into
 * the totals differently, so they are not included here and the
 * subtotal is shown against its own maximum ([MAX_TOTAL]).
 *
 * Bhava Bala here = house lord's shadbala + shadbala of grahas placed
 * in the bhava (KP bhava placement), the common display form.
 */
object ShadbalaEngine {

    const val MAX_TOTAL: Double = 315.0

    data class GrahaBala(
        val graha: Graha,
        val uchcha: Double,
        val saptavarga: Double,
        val kendradi: Double,
        val drekkana: Double,
        val ojaYugma: Double,
        val dig: Double,
        val kala: Double,
        val cheshta: Double
    ) {
        val sthana: Double get() = uchcha + saptavarga + kendradi + drekkana + ojaYugma
        val total: Double get() = sthana + dig + kala + cheshta
    }

    // Deep-exaltation longitude inside the sign, per BPHS.
    private val EXALT_IN_SIGN: Map<Graha, Double> = mapOf(
        Graha.SUN to 10.0, Graha.MOON to 3.0, Graha.MARS to 28.0,
        Graha.MERCURY to 15.0, Graha.JUPITER to 5.0, Graha.VENUS to 27.0,
        Graha.SATURN to 20.0
    )

    /** Uchcha bala 0..60: angular distance from the debilitation point. */
    fun uchchaBala(graha: Graha, siderealLon: Double): Double {
        val exaltSign = EXALT_SIGN.getValue(graha)
        val exaltLon = exaltSign * 30.0 + EXALT_IN_SIGN.getValue(graha)
        val debilLon = exaltLon + 180.0
        val dist = abs(AstroMath.angularDiffDeg(siderealLon, debilLon))
        return (dist / 180.0 * 60.0).coerceIn(0.0, 60.0)
    }

    private val EXALT_SIGN: Map<Graha, Int> = mapOf(
        Graha.SUN to 0, Graha.MOON to 1, Graha.MARS to 9,
        Graha.MERCURY to 5, Graha.JUPITER to 3, Graha.VENUS to 11,
        Graha.SATURN to 6
    )

    private val SAPTAVARGA_DIVISIONS = listOf(1, 2, 3, 9, 12, 30, 60)

    /** Saptavarga bala 0..45 (simplified varga weighting scheme). */
    fun saptavargaBala(graha: Graha, siderealLon: Double): Double {
        var virupas = 0.0
        for (division in SAPTAVARGA_DIVISIONS) {
            val sign = Vargas.signOf(siderealLon, division)
            val lord = Names.SIGN_LORDS[sign]
            virupas += when {
                sign == EXALT_SIGN.getValue(graha) -> 3.0
                lord == graha -> 2.0
                lord in Names.FRIENDS.getValue(graha) -> 1.0
                else -> 0.0
            }
        }
        return virupas * 45.0 / 21.0
    }

    /** Kendradi bala 0..15 from whole-sign house from the Lagna. */
    fun kendradiBala(grahaSign: Int, lagnaSign: Int): Double {
        val house = (((grahaSign - lagnaSign) % 12) + 12) % 12 + 1
        val points = when (house) {
            1, 4, 7, 10 -> 3
            2, 5, 8, 11 -> 2
            else -> 1
        }
        return points * 5.0
    }

    /** Drekkana bala: own drekkana 15, friend-lord drekkana 7.5, else 0. */
    fun drekkanaBala(graha: Graha, siderealLon: Double): Double {
        val sign = Nakshatra.signIndexOf(siderealLon)
        val drekkana = (AstroMath.normalize360(siderealLon) % 30.0 / 10.0).toInt().coerceIn(0, 2)
        val lord = Names.SIGN_LORDS[(sign + drekkana * 4) % 12]
        return when {
            lord == graha -> 15.0
            lord in Names.FRIENDS.getValue(graha) -> 7.5
            else -> 0.0
        }
    }

    /** Oja-Yugma bala 0..15: odd-sign male grahas, even-sign female grahas, Mercury both. */
    fun ojaYugmaBala(graha: Graha, signIndex: Int): Double {
        val oddSign = signIndex % 2 == 0 // Aries (0) is an odd sign
        val fits = when (graha) {
            Graha.SUN, Graha.MARS, Graha.JUPITER -> oddSign
            Graha.MOON, Graha.VENUS, Graha.SATURN -> !oddSign
            else -> true // Mercury (and others): counted in both
        }
        return if (fits) 15.0 else 0.0
    }

    /** Dig bala 0..60 from the graha's strongest direction point. */
    fun digBala(graha: Graha, siderealLon: Double, result: ChartResult): Double {
        val strongLon = when (graha) {
            Graha.JUPITER, Graha.MERCURY -> result.ascendantSidereal
            Graha.SUN, Graha.MARS -> result.cuspsSidereal[9] // 10th cusp (MC)
            Graha.MOON, Graha.VENUS -> result.cuspsSidereal[3] // 4th cusp (IC)
            Graha.SATURN -> result.cuspsSidereal[6] // 7th cusp
            else -> result.ascendantSidereal
        }
        val dist = abs(AstroMath.angularDiffDeg(siderealLon, strongLon))
        return ((180.0 - dist) / 180.0 * 60.0).coerceIn(0.0, 60.0)
    }

    private val MAX_DIRECT_SPEED: Map<Graha, Double> = mapOf(
        Graha.SUN to 1.05, Graha.MOON to 15.5, Graha.MARS to 0.85,
        Graha.MERCURY to 2.3, Graha.JUPITER to 0.25, Graha.VENUS to 1.7,
        Graha.SATURN to 0.13
    )

    /** Cheshta bala 0..60: full when retrograde; otherwise speed-scaled. */
    fun cheshtaBala(pos: PlanetPosition): Double {
        if (pos.retrograde && pos.graha != Graha.SUN && pos.graha != Graha.MOON) return 60.0
        val maxSpeed = MAX_DIRECT_SPEED[pos.graha] ?: return 0.0
        return (pos.speedLonDegPerDay.coerceAtLeast(0.0) / maxSpeed * 60.0).coerceIn(0.0, 60.0)
    }

    /**
     * Kala bala 0..45: Nathonnata 30 (elapsed portion of the current
     * day/night segment at birth) + Hora 15 when the graha ruled the
     * birth hora. Times may be null (unknown segment): nathonnata then
     * contributes 0 and only the hora part can count.
     */
    fun kalaBala(
        graha: Graha,
        birth: Instant,
        prevSunset: Instant?, sunrise: Instant?, sunset: Instant?, nextSunrise: Instant?,
        weekdayAtSunrise: DayOfWeek?
    ): Double {
        var bala = 0.0
        val segment = when {
            sunrise != null && sunset != null && !birth.isBefore(sunrise) && birth.isBefore(sunset) ->
                (birth.toEpochMilli() - sunrise.toEpochMilli()).toDouble() /
                    (sunset.toEpochMilli() - sunrise.toEpochMilli()).coerceAtLeast(1L)
            sunset != null && nextSunrise != null && !birth.isBefore(sunset) && birth.isBefore(nextSunrise) ->
                (birth.toEpochMilli() - sunset.toEpochMilli()).toDouble() /
                    (nextSunrise.toEpochMilli() - sunset.toEpochMilli()).coerceAtLeast(1L)
            prevSunset != null && sunrise != null && !birth.isBefore(prevSunset) && birth.isBefore(sunrise) ->
                (birth.toEpochMilli() - prevSunset.toEpochMilli()).toDouble() /
                    (sunrise.toEpochMilli() - prevSunset.toEpochMilli()).coerceAtLeast(1L)
            else -> null
        }
        if (segment != null) bala += segment.coerceIn(0.0, 1.0) * 30.0
        if (sunrise != null && sunset != null && nextSunrise != null && weekdayAtSunrise != null &&
            !birth.isBefore(sunrise)
        ) {
            val horaLord = PanchangamEngine.horaLordAt(sunrise, sunset, nextSunrise, birth, weekdayAtSunrise)
            if (horaLord == graha) bala += 15.0
        }
        return bala.coerceIn(0.0, 45.0)
    }

    /** Full bala table for the seven grahas of [result]. */
    fun compute(
        result: ChartResult,
        birth: Instant,
        prevSunset: Instant?, sunrise: Instant?, sunset: Instant?, nextSunrise: Instant?,
        weekdayAtSunrise: DayOfWeek?
    ): List<GrahaBala> {
        val lagnaSign = Nakshatra.signIndexOf(result.ascendantSidereal)
        return AshtakavargaEngine.OWNERS.map { graha ->
            val pos = result.planet(graha)
            GrahaBala(
                graha = graha,
                uchcha = uchchaBala(graha, pos.siderealLon),
                saptavarga = saptavargaBala(graha, pos.siderealLon),
                kendradi = kendradiBala(pos.signIndex, lagnaSign),
                drekkana = drekkanaBala(graha, pos.siderealLon),
                ojaYugma = ojaYugmaBala(graha, pos.signIndex),
                dig = digBala(graha, pos.siderealLon, result),
                kala = kalaBala(graha, birth, prevSunset, sunrise, sunset, nextSunrise, weekdayAtSunrise),
                cheshta = cheshtaBala(pos)
            )
        }
    }

    /**
     * Bhava Bala per house 1..12: house lord's total bala plus the
     * totals of grahas placed in that bhava (KP placement).
     */
    fun bhavaBala(result: ChartResult, balas: List<GrahaBala>): List<Double> {
        val byGraha = balas.associateBy { it.graha }
        val houses = KpSignificatorEngine.planetHouses(result)
        return (1..12).map { house ->
            val cuspLon = result.cuspsSidereal[house - 1]
            val lord = Names.SIGN_LORDS[Nakshatra.signIndexOf(cuspLon)]
            var total = byGraha[lord]?.total ?: 0.0
            for ((graha, placedHouse) in houses) {
                if (placedHouse == house) total += byGraha[graha]?.total ?: 0.0
            }
            total
        }
    }
}
