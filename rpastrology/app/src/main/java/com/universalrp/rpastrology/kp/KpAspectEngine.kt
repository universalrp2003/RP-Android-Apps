package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.ChartResult
import kotlin.math.abs
import kotlin.math.round

/**
 * KP aspects between longitudes, following the owner's reference matrices:
 * five major aspects (conjunction, opposition, trine, square, sextile)
 * and five minor aspects (semi-square, nonile, quintile, sesqui-quadrate,
 * quincunx). Each hit carries its orb (degrees from exact) and a linear
 * strength weight = maxWeight * (1 - orb / maxOrb), rounded to 2 decimals.
 *
 * Verified against the spec's reference cells from the Ramesh Prathap
 * chart: Conj 1.49° -> 9.01, Conj 3.22° -> 7.85, Oppn 4.27° -> 7.15,
 * Oppn 0.00° -> 10.00, Trin 2.19° -> 1.91, Sext 1.74° -> 2.13,
 * Ssqu 0.49° -> 0.51 (the published Squr 1.99° -> 2.01 and
 * Qcun 0.06° -> 0.94 cells read 2.00 / 0.93 from exact longitudes; the
 * printed cells used rounded display positions).
 *
 * Planet-to-planet aspects traditionally use the nine grahas only
 * (Uranus/Neptune/Pluto are not KP aspectors); cusp aspects likewise.
 */
object KpAspectEngine {

    data class AspectDef(
        val key: String,
        val shortEn: String,
        val shortTa: String,
        val angleDeg: Double,
        val maxOrbDeg: Double,
        val maxWeight: Double
    ) {
        fun short(tamil: Boolean): String = if (tamil) shortTa else shortEn
    }

    val CONJUNCTION = AspectDef("conj", "Conj", "சேர்க்கை", 0.0, 15.0, 10.0)
    val OPPOSITION = AspectDef("oppn", "Oppn", "எதிர்", 180.0, 15.0, 10.0)
    val TRINE = AspectDef("trin", "Trin", "திரிகோணம்", 120.0, 6.0, 3.0)
    val SQUARE = AspectDef("squr", "Squr", "சதுரம்", 90.0, 6.0, 3.0)
    val SEXTILE = AspectDef("sext", "Sext", "அறுபது", 60.0, 6.0, 3.0)
    val SEMI_SQUARE = AspectDef("ssqu", "Ssqu", "அரைசதுரம்", 45.0, 1.0, 1.0)
    val NONILE = AspectDef("nonile", "Nonile", "நவாம்சம்", 40.0, 1.0, 1.0)
    val QUINTILE = AspectDef("quint", "Quint", "ஐந்தாம்சம்", 72.0, 1.0, 1.0)
    val SESQUI_QUADRATE = AspectDef("sesqui", "Sesqui", "முக்கால் சதுரம்", 135.0, 1.0, 1.0)
    val QUINCUNX = AspectDef("qcun", "Qcun", "நூற்றைம்பது", 150.0, 1.0, 1.0)

    val ASPECTS: List<AspectDef> = listOf(
        CONJUNCTION, OPPOSITION, TRINE, SQUARE, SEXTILE,
        SEMI_SQUARE, NONILE, QUINTILE, SESQUI_QUADRATE, QUINCUNX
    )

    /** The nine grahas of KP aspect doctrine, in chart order. */
    val GRAHAS: List<Graha> = listOf(
        Graha.SUN, Graha.MOON, Graha.MARS, Graha.MERCURY, Graha.JUPITER,
        Graha.VENUS, Graha.SATURN, Graha.RAHU, Graha.KETU
    )

    data class AspectHit(val def: AspectDef, val orbDeg: Double, val weight: Double)

    data class PairAspect(val a: Graha, val b: Graha, val hit: AspectHit)

    data class CuspAspect(val planet: Graha, val house: Int, val hit: AspectHit)

    /** The strongest aspect between two longitudes, or null within no orb. */
    fun between(lonA: Double, lonB: Double): AspectHit? {
        val diff = abs(AstroMath.angularDiffDeg(lonA, lonB)) // 0..180
        var best: AspectHit? = null
        for (def in ASPECTS) {
            val orb = abs(diff - def.angleDeg)
            if (orb <= def.maxOrbDeg) {
                val weight = roundedWeight(def, orb)
                val cur = best
                if (cur == null || weight > cur.weight || (weight == cur.weight && orb < cur.orbDeg)) {
                    best = AspectHit(def, orb, weight)
                }
            }
        }
        return best
    }

    fun weight(def: AspectDef, orbDeg: Double): Double = roundedWeight(def, orbDeg)

    private fun roundedWeight(def: AspectDef, orbDeg: Double): Double =
        round(def.maxWeight * (1.0 - orbDeg / def.maxOrbDeg) * 100.0) / 100.0

    /** All planet-planet aspects among the nine grahas, strongest first. */
    fun planetPairs(result: ChartResult): List<PairAspect> {
        val out = ArrayList<PairAspect>()
        for (i in GRAHAS.indices) {
            for (j in i + 1 until GRAHAS.size) {
                val a = GRAHAS[i]
                val b = GRAHAS[j]
                val hit = between(result.planet(a).siderealLon, result.planet(b).siderealLon)
                if (hit != null) out.add(PairAspect(a, b, hit))
            }
        }
        return out.sortedByDescending { it.hit.weight }
    }

    /** All planet-to-cusp aspects, strongest first. */
    fun planetCusps(result: ChartResult): List<CuspAspect> {
        val out = ArrayList<CuspAspect>()
        for (p in GRAHAS) {
            val lon = result.planet(p).siderealLon
            for (h in 1..12) {
                val hit = between(lon, result.cuspsSidereal[h - 1])
                if (hit != null) out.add(CuspAspect(p, h, hit))
            }
        }
        return out.sortedByDescending { it.hit.weight }
    }
}
