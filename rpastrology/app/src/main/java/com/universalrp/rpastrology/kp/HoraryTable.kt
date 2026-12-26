package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstroMath
import kotlin.math.floor

/**
 * The KP horary table: the 243 sub-lord segments of the zodiac, cut again
 * at every sign boundary that falls strictly inside a segment, giving the
 * classic 249 numbered entries 1..249. A horary number belongs to exactly
 * one entry; the entry's sub-lord is the ruling sub-lord for that number
 * (the basis of the Phase-4 horary screen).
 *
 * Exact arithmetic gives six splits, at 30, 90, 150, 210, 270 and 330
 * degrees: the boundaries at 60, 180 and 300 land exactly on sub-lord
 * edges and the boundaries at 120 and 240 on nakshatra edges, so they do
 * not split. A small epsilon guard keeps double rounding from inventing
 * or losing a split at those exact-boundary cases.
 */
object HoraryTable {

    data class Entry(
        val number: Int,
        val startDeg: Double,
        val endDeg: Double,
        val signIndex: Int,
        val starLord: Graha,
        val subLord: Graha
    )

    /** All 249 entries, in zodiacal order from 0 degrees. */
    val entries: List<Entry> = build()

    private const val EPS = 1e-7

    private fun build(): List<Entry> {
        val out = ArrayList<Entry>(249)
        var number = 1
        for (star in 0 until 27) {
            val start = Nakshatra.starStartDeg(star)
            val starLord = Nakshatra.lordOfStar(star)
            for (seg in SubLordTable.splitSegment(start, Nakshatra.STAR_LEN_DEG, starLord)) {
                var pieceStart = seg.startDeg
                while (true) {
                    val nextBoundary = (floor(pieceStart / 30.0).toInt() + 1) * 30.0
                    val pieceEnd = if (nextBoundary > pieceStart + EPS && nextBoundary < seg.endDeg - EPS) {
                        nextBoundary
                    } else {
                        seg.endDeg
                    }
                    val mid = (pieceStart + pieceEnd) / 2.0
                    out.add(
                        Entry(
                            number = number++,
                            startDeg = pieceStart,
                            endDeg = pieceEnd,
                            signIndex = floor(mid / 30.0).toInt().coerceIn(0, 11),
                            starLord = starLord,
                            subLord = seg.lord
                        )
                    )
                    pieceStart = pieceEnd
                    if (pieceStart >= seg.endDeg - EPS) break
                }
            }
        }
        return out
    }

    /** The horary entry containing [siderealLon] (0..360). */
    fun entryFor(siderealLon: Double): Entry {
        val lon = AstroMath.normalize360(siderealLon)
        for (e in entries) {
            if (lon >= e.startDeg && lon < e.endDeg) return e
        }
        return entries.last()
    }
}
