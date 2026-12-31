package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.ChartResult
import java.util.Locale

/**
 * Gate 5 of the 5-Gate Convergence architecture (owner 0.8.15):
 * data quality and boundary penalty.
 *
 * Every KP verdict hangs on a lord — the Lagna Sub-Lord, a cuspal
 * Sub-Lord, the Moon's Nakshatra. If any of those sits a few arc-seconds
 * from the edge of its own segment, a birth time that is off by a minute
 * (or, for the sub-sub level, by seconds) silently produces a different
 * verdict. This engine measures that risk instead of hiding it:
 *
 *  * the exact distance (degrees and arc-minutes) from the Ascendant
 *    Sub-Lord and Sub-Sub-Lord to their segment boundaries,
 *  * the same distance for all twelve cuspal Sub-Lords,
 *  * the distance from the Moon to its Nakshatra boundary (which decides
 *    the Vimshottari balance, and therefore every Dasha date),
 *  * an estimated [BoundaryReport] "seconds to flip" using the standard
 *    Lagna rate of ≈0.25°/minute of birth time (≈15 arc-seconds/second),
 *  * a bilingual warning list plus an integer penalty used by
 *    [ConvergenceEngine] to discount confidence.
 *
 * Thresholds (owner spec): Sub-Lord margin < 0.10°, Sub-Sub-Lord margin
 * < 0.03°, Moon Nakshatra margin < 0.15° ⇒ boundary sensitive.
 *
 * Nothing here ever claims certainty: the warnings say "may change",
 * never "is wrong".
 */
object BoundarySensitivityEngine {

    /** Cuspal / Lagna Sub-Lord margin that counts as too close to call. */
    const val SUB_LORD_MARGIN_DEG: Double = 0.10

    /** Sub-Sub-Lord margin that counts as too close to call. */
    const val SUB_SUB_LORD_MARGIN_DEG: Double = 0.03

    /** Moon Nakshatra margin that makes the Dasha balance time-dependent. */
    const val MOON_STAR_MARGIN_DEG: Double = 0.15

    /** Ascendant/cusps move ≈0.25° per minute of birth time. */
    const val DEG_PER_MINUTE: Double = 0.25

    /** ≈15 arc-seconds per second of birth time. */
    const val ARCSEC_PER_SECOND: Double = 15.0

    const val PENALTY_PER_SENSITIVE_CUSP: Int = 2
    const val LAGNA_SUB_LORD_PENALTY: Int = 3
    const val LAGNA_SUB_SUB_LORD_PENALTY: Int = 2
    const val MOON_EDGE_PENALTY: Int = 2
    const val MAX_PENALTY: Int = 12

    /**
     * One measured point: the lord that a longitude currently falls in,
     * its segment, and the distance to the nearer edge of that segment.
     */
    data class PointBoundary(
        val label: String,
        val siderealLon: Double,
        val lord: Graha,
        val segmentStartDeg: Double,
        val segmentEndDeg: Double,
        val marginDeg: Double,
        val marginArcMinutes: Double,
        val secondsToFlip: Double
    ) {
        /** True when the margin is inside the caller's threshold. */
        fun isWithin(thresholdDeg: Double): Boolean = marginDeg < thresholdDeg
    }

    data class BoundaryReport(
        val sensitiveCusps: Set<Int>,
        val moonNearEdge: Boolean,
        val penaltyPoints: Int,
        val warningsEn: List<String>,
        val warningsTa: List<String>,
        val lagnaSubLord: PointBoundary,
        val lagnaSubSubLord: PointBoundary,
        val moonStar: PointBoundary,
        val cuspSubLords: Map<Int, PointBoundary>
    ) {
        /** Lagna Sub-Lord / Sub-Sub-Lord / Moon Nakshatra too close to call. */
        val isBoundarySensitive: Boolean
            get() = lagnaSubLord.isWithin(SUB_LORD_MARGIN_DEG) ||
                lagnaSubSubLord.isWithin(SUB_SUB_LORD_MARGIN_DEG) ||
                moonNearEdge

        /** Anything at all was flagged (used by the UI badge). */
        val hasWarnings: Boolean get() = warningsEn.isNotEmpty()

        /** "0.043° (2.6′)" for bilingual display. */
        fun formatMargin(point: PointBoundary, thresholdDeg: Double): String =
            displayMarginText(point.marginDeg, thresholdDeg)

        /** Owner 0.8.21: a shown margin is clamped to [0, threshold]. */
        fun clampMargin(marginDeg: Double, thresholdDeg: Double): Double =
            marginDeg.coerceIn(0.0, thresholdDeg)

        private fun displayMarginText(marginDeg: Double, thresholdDeg: Double): String {
            val m = clampMargin(marginDeg, thresholdDeg)
            return "%.3f° (%.1f′)".format(Locale.ENGLISH, m, m * 60.0)
        }
    }

    /** Arc-minutes inside [marginDeg]. */
    fun arcMinutes(marginDeg: Double): Double = marginDeg * 60.0

    /**
     * Estimated seconds of birth-time error that would move the point
     * across its boundary: 0.25°/min ⇒ 1° = 240 s.
     */
    fun secondsToFlip(marginDeg: Double): Double =
        marginDeg * 3600.0 / ARCSEC_PER_SECOND

    /**
     * Full boundary audit of [result]. Every number is derived from the
     * same Sub-Lord table the app prints, so a warning can never
     * contradict the tables shown next to it.
     */
    fun analyse(result: ChartResult): BoundaryReport {
        val lagnaSub = pointBoundary("Lagna Sub-Lord", result.ascendantSidereal) { lon ->
            SubLordTable.subLordOf(lon)
        }
        val lagnaSubSub = pointBoundary("Lagna Sub-Sub-Lord", result.ascendantSidereal) { lon ->
            SubLordTable.subSubLordOf(lon)
        }
        val moonStar = nakshatraBoundary(result)

        val cusps = LinkedHashMap<Int, PointBoundary>()
        for (house in 1..12) {
            cusps[house] = pointBoundary("Cusp $house Sub-Lord", result.cuspsSidereal[house - 1]) { lon ->
                SubLordTable.subLordOf(lon)
            }
        }

        val sensitiveCusps = cusps.filterValues { it.isWithin(SUB_LORD_MARGIN_DEG) }.keys
        val moonNearEdge = moonStar.isWithin(MOON_STAR_MARGIN_DEG)

        var penalty = sensitiveCusps.size * PENALTY_PER_SENSITIVE_CUSP
        if (lagnaSub.isWithin(SUB_LORD_MARGIN_DEG)) penalty += LAGNA_SUB_LORD_PENALTY
        if (lagnaSubSub.isWithin(SUB_SUB_LORD_MARGIN_DEG)) penalty += LAGNA_SUB_SUB_LORD_PENALTY
        if (moonNearEdge) penalty += MOON_EDGE_PENALTY
        penalty = penalty.coerceIn(0, MAX_PENALTY)

        val warningsEn = ArrayList<String>()
        val warningsTa = ArrayList<String>()
        if (lagnaSub.isWithin(SUB_LORD_MARGIN_DEG)) {
            warningsEn += "Lagna Sub-Lord ${lagnaSub.lord.en} is only " +
                "${formatMargin(lagnaSub, SUB_LORD_MARGIN_DEG)} from its boundary — about " +
                "${secondsToFlip(clampMargin(lagnaSub.marginDeg, SUB_LORD_MARGIN_DEG)).toInt()} s of birth-time error can change it."
            warningsTa += "லக்ன உபநாதன் ${lagnaSub.lord.ta} தன் எல்லையிலிருந்து " +
                "${formatMargin(lagnaSub, SUB_LORD_MARGIN_DEG)} மட்டுமே உள்ளது — சுமார் " +
                "${secondsToFlip(clampMargin(lagnaSub.marginDeg, SUB_LORD_MARGIN_DEG)).toInt()} வினாடி பிறப்பு நேர வித்தியாசம் அதை மாற்றும்."
        }
        if (lagnaSubSub.isWithin(SUB_SUB_LORD_MARGIN_DEG)) {
            warningsEn += "Lagna Sub-Sub-Lord ${lagnaSubSub.lord.en} is only " +
                "${formatMargin(lagnaSubSub, SUB_SUB_LORD_MARGIN_DEG)} from its sub-sub boundary — the finest " +
                "level used by the 4-step reading is birth-time sensitive."
            warningsTa += "லக்ன உப-உபநாதன் ${lagnaSubSub.lord.ta} தன் உப-உப எல்லையிலிருந்து " +
                "${formatMargin(lagnaSubSub, SUB_SUB_LORD_MARGIN_DEG)} மட்டுமே உள்ளது — 4-படி பலனில் பயன்படும் " +
                "மிக நுட்பமான நிலை பிறப்பு நேரத்திற்கு உணர்திறன் உள்ளது."
        }
        if (moonNearEdge) {
            val starName = Names.star(result.moon.starIndex, false)
            val starNameTa = Names.star(result.moon.starIndex, true)
            warningsEn += "The Moon is ${formatMargin(moonStar, MOON_STAR_MARGIN_DEG)} from the " +
                "$starName Nakshatra boundary — the Vimshottari balance and every Dasha date " +
                "depend on this exact edge."
            warningsTa += "சந்திரன் $starNameTa நட்சத்திர எல்லையிலிருந்து ${formatMargin(moonStar, MOON_STAR_MARGIN_DEG)} " +
                "தூரத்தில் உள்ளது — விம்சோத்தரி இருப்பும் அனைத்துத் தசா தேதிகளும் இந்த எல்லையைச் சார்ந்தவை."
        }
        if (sensitiveCusps.isNotEmpty()) {
            val list = sensitiveCusps.sorted().joinToString(", ")
            warningsEn += "Cusp Sub-Lord${if (sensitiveCusps.size == 1) "" else "s"} " +
                "$list ${if (sensitiveCusps.size == 1) "sits" else "sit"} within " +
                "${SUB_LORD_MARGIN_DEG}° of a segment boundary — read that bhava's verdict gently."
            warningsTa += "பாவ முனை உபநாதன்${if (sensitiveCusps.size == 1) "" else "கள்"} " +
                "$list ${SUB_LORD_MARGIN_DEG}° எல்லைக்குள் உள்ளன — அந்தப் பாவ முடிவை மென்மையாகக் கையாளவும்."
        }

        return BoundaryReport(
            sensitiveCusps = sensitiveCusps,
            moonNearEdge = moonNearEdge,
            penaltyPoints = penalty,
            warningsEn = warningsEn,
            warningsTa = warningsTa,
            lagnaSubLord = lagnaSub,
            lagnaSubSubLord = lagnaSubSub,
            moonStar = moonStar,
            cuspSubLords = cusps
        )
    }


    /** Distance from [lon] to both edges of the segment returned by [segmentOf]. */
    private fun pointBoundary(
        label: String,
        lon: Double,
        segmentOf: (Double) -> SubLordTable.Segment
    ): PointBoundary {
        val seg = segmentOf(lon)
        val l = AstroMath.normalize360(lon)
        val margin = minOf(l - seg.startDeg, seg.endDeg - l).coerceAtLeast(0.0)
        return PointBoundary(
            label = label,
            siderealLon = l,
            lord = seg.lord,
            segmentStartDeg = seg.startDeg,
            segmentEndDeg = seg.endDeg,
            marginDeg = margin,
            marginArcMinutes = arcMinutes(margin),
            secondsToFlip = secondsToFlip(margin)
        )
    }

    /** The Moon's distance to the nearer edge of its own 13°20' Nakshatra. */
    private fun nakshatraBoundary(result: ChartResult): PointBoundary {
        val moonLon = AstroMath.normalize360(result.moon.siderealLon)
        val star = Nakshatra.starIndexOf(moonLon)
        val start = Nakshatra.starStartDeg(star)
        val end = start + Nakshatra.STAR_LEN_DEG
        val margin = minOf(moonLon - start, end - moonLon).coerceAtLeast(0.0)
        return PointBoundary(
            label = "Moon Nakshatra boundary",
            siderealLon = moonLon,
            lord = Nakshatra.lordOfStar(star),
            segmentStartDeg = start,
            segmentEndDeg = end,
            marginDeg = margin,
            marginArcMinutes = arcMinutes(margin),
            secondsToFlip = secondsToFlip(margin)
        )
    }
}
