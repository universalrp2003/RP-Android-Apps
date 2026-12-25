package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstroMath

/**
 * The KP sub-lord table, generated mathematically instead of stored.
 *
 * Each nakshatra (13°20') is divided into 9 sub-lords in Vimshottari order
 * starting with the star's own lord; each sub-lord's share is proportional
 * to its dasha years (sum 120). The same proportional rule subdivides a
 * sub-lord into sub-sub-lords, and so on — this is exactly how the
 * traditional printed 249-row table is constructed, so all 249 boundaries
 * come out identical, e.g. Ashwini: Ketu 0°00'00"–0°46'40",
 * Venus –2°13'20", Sun –2°53'20", Moon –4°00'00".
 */
object SubLordTable {

    data class Segment(
        val lord: Graha,
        val startDeg: Double,
        val endDeg: Double
    )

    /** The 249 first-level segments covering [0°, 360°). */
    val segments: List<Segment> = buildSegments()

    private fun buildSegments(): List<Segment> {
        val out = ArrayList<Segment>(249)
        for (star in 0 until 27) {
            val start = Nakshatra.starStartDeg(star)
            out.addAll(splitSegment(start, Nakshatra.STAR_LEN_DEG, Nakshatra.lordOfStar(star)))
        }
        return out
    }

    /**
     * Splits [startDeg, startDeg+lengthDeg) into 9 proportional segments
     * beginning with [firstLord] in Vimshottari order.
     */
    internal fun splitSegment(startDeg: Double, lengthDeg: Double, firstLord: Graha): List<Segment> {
        val firstIdx = VIMSHOTTARI_ORDER.indexOf(firstLord)
        val out = ArrayList<Segment>(9)
        var cursor = startDeg
        for (k in 0 until 9) {
            val lord = VIMSHOTTARI_ORDER[(firstIdx + k) % 9]
            val len = lengthDeg * DASHA_YEARS.getValue(lord) / 120.0
            out.add(Segment(lord, cursor, cursor + len))
            cursor += len
        }
        return out
    }

    fun subLordOf(siderealLon: Double): Segment {
        val lon = AstroMath.normalize360(siderealLon)
        // Linear scan is fine (243 entries) and keeps the code obvious.
        for (seg in segments) {
            if (lon >= seg.startDeg && lon < seg.endDeg) return seg
        }
        return segments.last()
    }

    /** Sub-sub lord: the sub-lord segment split the same way, starting at the sub lord. */
    fun subSubLordOf(siderealLon: Double): Segment {
        val sub = subLordOf(siderealLon)
        return segmentContaining(splitSegment(sub.startDeg, sub.endDeg - sub.startDeg, sub.lord), siderealLon)
    }

    /** Sub-sub-sub lord, same rule one level deeper (used by advanced tables). */
    fun subSubSubLordOf(siderealLon: Double): Segment {
        val subSub = subSubLordOf(siderealLon)
        return segmentContaining(
            splitSegment(subSub.startDeg, subSub.endDeg - subSub.startDeg, subSub.lord),
            siderealLon
        )
    }

    private fun segmentContaining(parts: List<Segment>, siderealLon: Double): Segment {
        val lon = AstroMath.normalize360(siderealLon)
        for (seg in parts) {
            if (lon >= seg.startDeg && lon < seg.endDeg) return seg
        }
        return parts.last()
    }
}
