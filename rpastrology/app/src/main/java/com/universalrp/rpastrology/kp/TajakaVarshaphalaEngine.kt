package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.Ayanamsa
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.SwissEphBridge
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Tajaka Varshaphala (owner 0.8.15): the annual solar-return chart, the
 * Muntha, and the compressed Mudda Dasha.
 *
 * * **Solar return** — the exact instant inside the target year at which
 *   the sidereal Sun returns to its natal longitude, solved with
 *   Newton-Raphson to within [SOLAR_RETURN_TOLERANCE_DEG] (0.0001°) using
 *   the same ayanamsa the natal chart used.
 * * **Varshaphala chart** — a full [ChartResult] at that instant for the
 *   native's own coordinates.
 * * **Muntha** — the annual "ascending point" of Tajaka:
 *   `(natal Lagna sign + completed years) mod 12`, read as a house of the
 *   annual chart.
 * * **Mudda Dasha** — the 120-year Vimshottari cycle compressed into the
 *   365.25-day solar year (one Vimshottari "year" = 3.04375 days),
 *   starting from the annual Moon's Nakshatra balance.
 *
 * The ephemeris-backed parts return `null` instead of throwing when the
 * native library is not available (host unit tests, preview builds), so
 * [ConvergenceEngine] can degrade gracefully.
 */
object TajakaVarshaphalaEngine {

    /** Newton-Raphson stop threshold on the sidereal Sun (owner spec). */
    const val SOLAR_RETURN_TOLERANCE_DEG: Double = 0.0001

    /** The Tajaka solar year. */
    const val MUDA_YEAR_DAYS: Double = 365.25

    /** One compressed Vimshottari "year" of the Mudda cycle. */
    const val MUDDA_UNIT_DAYS: Double = MUDA_YEAR_DAYS / 120.0

    private const val MAX_ITERATIONS = 40
    private const val DERIVATIVE_STEP_DAYS = 0.05
    private const val MEAN_SUN_DEG_PER_DAY = 0.9856

    data class Muntha(val sign: Int, val house: Int, val completedYears: Int)

    data class MuddaDasha(val lord: Graha, val start: Instant, val end: Instant)

    data class Varshaphala(
        val targetYear: Int,
        val solarReturnJdUt: Double,
        val annualChart: ChartResult,
        val muntha: Muntha,
        val muddaDashas: List<MuddaDasha>
    )

    /** Whole years completed at the target year's solar return. */
    fun completedYears(natal: ChartResult, targetYear: Int): Int =
        (targetYear - natal.input.localDateTime.year).coerceAtLeast(0)

    /** Muntha sign: `(natal Lagna sign + completed years) mod 12`. */
    fun munthaSign(natalLagnaSign: Int, completedYears: Int): Int =
        ((natalLagnaSign + completedYears) % 12 + 12) % 12

    /** Muntha house inside the annual chart (1..12 from its Lagna sign). */
    fun munthaHouse(munthaSign: Int, annualLagnaSign: Int): Int =
        ((munthaSign - annualLagnaSign + 12) % 12) + 1

    /**
     * Newton-Raphson solve of the solar return. [ayanamsaAt] and
     * [tropicalSunAt] are injected so the iteration is JVM-testable
     * without the native ephemeris.
     */
    fun solveSolarReturnJdUt(
        targetSiderealSun: Double,
        startJdUt: Double,
        ayanamsaAt: (Double) -> Double,
        tropicalSunAt: (Double) -> Double
    ): Double {
        fun delta(jd: Double): Double = AstroMath.angularDiffDeg(
            AstroMath.normalize360(tropicalSunAt(jd) - ayanamsaAt(jd)),
            targetSiderealSun
        )
        var jd = startJdUt
        repeat(MAX_ITERATIONS) {
            val f = delta(jd)
            if (abs(f) <= SOLAR_RETURN_TOLERANCE_DEG) return jd
            val numeric = (delta(jd + DERIVATIVE_STEP_DAYS) - delta(jd - DERIVATIVE_STEP_DAYS)) /
                (2.0 * DERIVATIVE_STEP_DAYS)
            // The Sun never moves outside ~0.95°–1.02°/day; a numeric
            // derivative outside that band means a wrap or a bad step.
            val derivative = if (numeric.isNaN() || numeric < 0.5 || numeric > 1.5) {
                MEAN_SUN_DEG_PER_DAY
            } else {
                numeric
            }
            jd -= f / derivative
        }
        return jd
    }

    /** Solar-return Julian Day (UT) for [targetYear], Swiss-Ephemeris backed. */
    fun solarReturnJdUt(
        natal: ChartResult,
        targetYear: Int,
        settings: AstrologySettings = AstrologySettings.DEFAULT
    ): Double {
        val birth = natal.input.localDateTime
        val offsetSeconds = natal.input.zoneId.rules.getOffset(birth).totalSeconds.toLong()
        val utc = birth.minusSeconds(offsetSeconds)
        val hourUt = utc.hour + utc.minute / 60.0 + utc.second / 3600.0
        val startJd = AstroMath.julday(targetYear, utc.monthValue, utc.dayOfMonth, hourUt)
        return solveSolarReturnJdUt(
            targetSiderealSun = natal.planet(Graha.SUN).siderealLon,
            startJdUt = startJd,
            ayanamsaAt = { jd -> Ayanamsa.degFor(settings.ayanamsa, jd) },
            tropicalSunAt = { jd ->
                SwissEphBridge.calcUt(jd, SwissEphBridge.SE_SUN, SwissEphBridge.FLAGS_TRUEPOS_SPEED)[0]
            }
        )
    }

    /** Instant for a Julian Day (UT). */
    fun instantOfJd(jdUt: Double): Instant =
        Instant.ofEpochMilli(((jdUt - 2440587.5) * 86_400_000.0).roundToLong())

    /**
     * Full annual return for [targetYear], or `null` when the ephemeris
     * is unavailable (never an exception, never a made-up chart).
     */
    fun compute(
        natal: ChartResult,
        targetYear: Int,
        settings: AstrologySettings = AstrologySettings.DEFAULT
    ): Varshaphala? = runCatching {
        val jd = solarReturnJdUt(natal, targetYear, settings)
        val zone = natal.input.zoneId
        val annualInput = natal.input.copy(
            localDateTime = LocalDateTime.ofInstant(instantOfJd(jd), zone)
        )
        val annual = ChartEngine.calculateAtJd(annualInput, jd, settings)
        val years = completedYears(natal, targetYear)
        val sign = munthaSign(Nakshatra.signIndexOf(natal.ascendantSidereal), years)
        val house = munthaHouse(sign, Nakshatra.signIndexOf(annual.ascendantSidereal))
        Varshaphala(
            targetYear = targetYear,
            solarReturnJdUt = jd,
            annualChart = annual,
            muntha = Muntha(sign, house, years),
            muddaDashas = muddaDashas(annual)
        )
    }.getOrNull()

    /**
     * Mudda Dasha: the Vimshottari sequence compressed into one 365.25-day
     * solar year, from the annual chart's Moon Nakshatra balance. The
     * first (partial) period is clipped to the solar-return instant.
     */
    fun muddaDashas(annualChart: ChartResult): List<MuddaDasha> {
        val zone = annualChart.input.zoneId
        val yearStart = annualChart.input.localDateTime.atZone(zone).toInstant()
        val periods = Vimshottari.mahadashas(
            yearStart,
            annualChart.moon.siderealLon,
            count = 9,
            yearDays = MUDDA_UNIT_DAYS
        )
        return periods.map { period ->
            MuddaDasha(period.lord, maxOf(period.start, yearStart), period.end)
        }.filter { !it.end.isBefore(it.start) }
    }

    /** The Mudda period running on [date] inside [varshaphala], if any. */
    fun runningMudda(varshaphala: Varshaphala, date: LocalDate): MuddaDasha? {
        val zone = varshaphala.annualChart.input.zoneId
        val at = date.atTime(12, 0).atZone(zone).toInstant()
        return varshaphala.muddaDashas.firstOrNull { !at.isBefore(it.start) && at.isBefore(it.end) }
    }

    /**
     * Gate-4 cross-check: does the annual chart support [favHouses] on
     * [targetDate]? Muntha in a favorable house, or the running Mudda
     * lord promising one at primary grade, counts as support.
     */
    fun supportsHousesInYear(
        natal: ChartResult,
        targetDate: LocalDate,
        favHouses: Set<Int>,
        settings: AstrologySettings = AstrologySettings.DEFAULT
    ): Pair<Boolean, String> {
        val varshaphala = compute(natal, targetDate.year, settings)
            ?: return false to (
                "Annual (Tajaka) chart unavailable: the solar-return instant needs the " +
                    "Swiss Ephemeris, which is not loaded in this process."
                )
        val munthaSignName = Names.sign(varshaphala.muntha.sign, false)
        val munthaSupports = varshaphala.muntha.house in favHouses
        val mudda = runningMudda(varshaphala, targetDate)
        val muddaHouses = mudda?.let { FourStepEngine.profileOf(varshaphala.annualChart, it.lord).primaryHouses }
            .orEmpty()
        val muddaSupports = muddaHouses.any { it in favHouses }
        val pass = munthaSupports || muddaSupports
        val detail = buildString {
            append("Muntha in $munthaSignName = house ${varshaphala.muntha.house} of the annual chart ")
            append(if (munthaSupports) "(favorable) " else "(not in the favorable set) ")
            if (mudda == null) {
                append("· no Mudda period covers this date")
            } else {
                append("· Mudda ${mudda.lord.en} promises ")
                append(muddaHouses.sorted().joinToString(", ").ifEmpty { "no house" })
                append(if (muddaSupports) " (favorable)" else " (not favorable)")
            }
        }
        return pass to detail
    }
}
