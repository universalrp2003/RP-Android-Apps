package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.ChartResult
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * Hellenistic + Cosmobiological timing — Gate 4's second independent
 * cross-check (owner 0.8.15).
 *
 * **Annual profection** (Hellenistic): from birth, one house is
 * "profected" per completed year — `profectedHouse = (completedYears mod
 * 12) + 1` — and its sign lord becomes that year's **Time Lord**. A year
 * is activated when the profected house is one of the question's
 * favorable bhavas, or when the Time Lord promises one of them in the
 * natal chart.
 *
 * **90° midpoints** (Ebertin / Cosmobiology): every natal planet pair
 * forms a midpoint `(mod90(A) + mod90(B)) / 2` on the 90° dial. A
 * transiting planet — or the active Dasha lord's natal point — within
 * [MIDPOINT_ORB_DEG] of such a midpoint marks an activated configuration.
 * `mod90(lon) = normalize360(lon) mod 90`.
 *
 * Both techniques are structurally independent of KP, which is exactly
 * why they are useful as a cross-check rather than as a verdict.
 */
object WesternTimingEngine {

    /** Midpoint orb, degrees on the 90° dial (owner spec: 1.5°). */
    const val MIDPOINT_ORB_DEG: Double = 1.5

    data class Profection(val completedYears: Int, val house: Int, val timeLord: Graha)

    data class MidpointHit(
        val a: Graha,
        val b: Graha,
        val midpointDeg: Double,
        /** "transit-Saturn" / "dasha-Mercury" style label. */
        val activator: String,
        val activatorGraha: Graha,
        val orbDeg: Double
    )

    /** Whole years completed from [birth] to [target]. */
    fun completedYears(birth: LocalDate, target: LocalDate): Int =
        ChronoUnit.YEARS.between(birth, target).toInt().coerceAtLeast(0)

    /**
     * Profected house (1..12) and Time Lord for [target]: the house cycles
     * one step per completed year from the natal 1st.
     */
    fun annualProfection(natal: ChartResult, target: LocalDate): Profection {
        val years = completedYears(natal.input.localDateTime.toLocalDate(), target)
        val house = years % 12 + 1
        val cuspSign = Nakshatra.signIndexOf(natal.cuspsSidereal[house - 1])
        return Profection(years, house, Names.SIGN_LORDS[cuspSign])
    }

    /** `normalize360(lon) mod 90` — the 90° dial position. */
    fun mod90(lon: Double): Double = AstroMath.normalize360(lon) % 90.0

    /** Shortest distance between two points on a circle of 90°. */
    fun circular90Distance(a: Double, b: Double): Double {
        val d = abs(AstroMath.normalize360(a) % 90.0 - AstroMath.normalize360(b) % 90.0)
        return minOf(d, 90.0 - d)
    }

    /** Midpoints `(mod90(A) + mod90(B)) / 2` for every natal planet pair. */
    fun natalMidpoints(natal: ChartResult): List<Triple<Graha, Graha, Double>> {
        val grahas = KpAspectEngine.GRAHAS
        val out = ArrayList<Triple<Graha, Graha, Double>>()
        for (i in grahas.indices) {
            for (j in i + 1 until grahas.size) {
                val a = natal.planets.firstOrNull { it.graha == grahas[i] } ?: continue
                val b = natal.planets.firstOrNull { it.graha == grahas[j] } ?: continue
                out += Triple(grahas[i], grahas[j], (mod90(a.siderealLon) + mod90(b.siderealLon)) / 2.0)
            }
        }
        return out
    }

    /**
     * Midpoint hits: transiting planets (and the active Dasha lord's natal
     * point) inside [MIDPOINT_ORB_DEG] of a natal pair midpoint. Sorted
     * tightest orb first.
     */
    fun midpointHits(
        natal: ChartResult,
        transit: ChartResult,
        activeDashaLord: Graha? = null
    ): List<MidpointHit> {
        val midpoints = natalMidpoints(natal)
        val activators = ArrayList<Pair<String, Pair<Graha, Double>>>()
        for (graha in KpAspectEngine.GRAHAS) {
            val pos = transit.planets.firstOrNull { it.graha == graha } ?: continue
            activators += "transit-${graha.en}" to (graha to pos.siderealLon)
        }
        if (activeDashaLord != null) {
            natal.planets.firstOrNull { it.graha == activeDashaLord }?.let { pos ->
                activators += "dasha-${activeDashaLord.en}" to (activeDashaLord to pos.siderealLon)
            }
        }
        val hits = ArrayList<MidpointHit>()
        for ((label, pair) in activators) {
            val (graha, lon) = pair
            val act = mod90(lon)
            for ((a, b, mid) in midpoints) {
                val orb = circular90Distance(act, mid)
                if (orb <= MIDPOINT_ORB_DEG) {
                    hits += MidpointHit(a, b, mid, label, graha, orb)
                }
            }
        }
        return hits.sortedBy { it.orbDeg }
    }

    /**
     * Gate-4 evaluation for [targetDate]: the profected house or the Time
     * Lord must activate a favorable bhava. Midpoint hits are reported in
     * the detail line (they colour the year, they do not decide it).
     */
    fun evaluate(
        natal: ChartResult,
        transit: ChartResult,
        targetDate: LocalDate,
        favHouses: Set<Int>,
        activeDashaLord: Graha? = null
    ): Pair<Boolean, String> {
        val profection = annualProfection(natal, targetDate)
        val houseFav = profection.house in favHouses
        val lordHouses = FourStepEngine.profileOf(natal, profection.timeLord).primaryHouses
        val lordFav = lordHouses.any { it in favHouses }
        val hits = midpointHits(natal, transit, activeDashaLord)
        val pass = houseFav || lordFav
        val detail = buildString {
            append("Annual profection year ${profection.completedYears} → house ${profection.house} ")
            append(if (houseFav) "(favorable) " else "(not favorable) ")
            append("with Time Lord ${profection.timeLord.en} promising ")
            append(lordHouses.sorted().joinToString(", ").ifEmpty { "no house" })
            append(if (lordFav) " (favorable)" else " (not favorable)")
            append(" · 90° midpoint hits ${hits.size}")
            hits.firstOrNull()?.let { hit ->
                append(" (tightest ${hit.a.en}/${hit.b.en} at ")
                append("%.2f°".format(hit.midpointDeg))
                append(", ${hit.activator} orb %.2f°)".format(hit.orbDeg))
            }
        }
        return pass to detail
    }
}
