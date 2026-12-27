package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.ChartResult

/**
 * Ashtakavarga (BPHS): each of the seven grahas distributes benefic
 * bindus to signs counted from the seven grahas and the Lagna
 * ("eight sources"), giving its Bhinnashtakavarga (BAV). Summing the
 * seven BAVs sign-wise gives the Sarvashtakavarga (SAV). Totals per
 * graha are fixed by the tables (Sun 48, Moon 49, Mars 39, Mercury 54,
 * Jupiter 56, Venus 52, Saturn 39; SAV total 337) regardless of chart.
 *
 * Houses below are 1-based, counted from the contributor's own sign.
 * Tables per Brihat Parashara Hora Shastra ashtakavarga chapter
 * (contributor order: Sun, Moon, Mars, Mercury, Jupiter, Venus,
 * Saturn, Lagna).
 */
object AshtakavargaEngine {

    /** The seven BAV owners, in canonical order. */
    val OWNERS: List<Graha> = listOf(
        Graha.SUN, Graha.MOON, Graha.MARS, Graha.MERCURY,
        Graha.JUPITER, Graha.VENUS, Graha.SATURN
    )

    private fun h(vararg houses: Int): Set<Int> = houses.toSet()

    /** BENEFIC[owner][contributor] = benefic houses counted from contributor. */
    private val BENEFIC: Map<Graha, List<Set<Int>>> = mapOf(
        Graha.SUN to listOf(
            h(1, 2, 4, 7, 8, 9, 10, 11), // Sun
            h(3, 6, 10, 11), // Moon
            h(1, 2, 4, 7, 8, 9, 10, 11), // Mars
            h(3, 5, 6, 9, 10, 11, 12), // Mercury
            h(5, 6, 9, 11), // Jupiter
            h(6, 7, 12), // Venus
            h(1, 2, 4, 7, 8, 9, 10, 11), // Saturn
            h(3, 4, 6, 10, 11, 12) // Lagna
        ),
        Graha.MOON to listOf(
            h(3, 6, 7, 8, 10, 11), // Sun
            h(1, 3, 6, 7, 10, 11), // Moon
            h(2, 3, 5, 6, 9, 10, 11), // Mars
            h(1, 3, 4, 5, 7, 8, 10, 11), // Mercury
            h(1, 4, 7, 8, 10, 11, 12), // Jupiter
            h(3, 4, 5, 7, 9, 10, 11), // Venus
            h(3, 5, 6, 11), // Saturn
            h(3, 6, 10, 11) // Lagna
        ),
        Graha.MARS to listOf(
            h(3, 5, 6, 10, 11), // Sun
            h(3, 6, 11), // Moon
            h(1, 2, 4, 7, 8, 10, 11), // Mars
            h(3, 5, 6, 11), // Mercury
            h(6, 10, 11, 12), // Jupiter
            h(6, 8, 11, 12), // Venus
            h(1, 4, 7, 8, 9, 10, 11), // Saturn
            h(1, 3, 6, 10, 11) // Lagna
        ),
        Graha.MERCURY to listOf(
            h(5, 6, 9, 11, 12), // Sun
            h(2, 4, 6, 8, 10, 11), // Moon
            h(1, 2, 4, 7, 8, 9, 10, 11), // Mars
            h(1, 3, 5, 6, 9, 10, 11, 12), // Mercury
            h(6, 8, 11, 12), // Jupiter
            h(1, 2, 3, 4, 5, 8, 9, 11), // Venus
            h(1, 2, 4, 7, 8, 9, 10, 11), // Saturn
            h(1, 2, 4, 6, 8, 10, 11) // Lagna
        ),
        Graha.JUPITER to listOf(
            h(1, 2, 3, 4, 7, 8, 9, 10, 11), // Sun
            h(2, 5, 7, 9, 11), // Moon
            h(1, 2, 4, 7, 8, 10, 11), // Mars
            h(1, 2, 4, 5, 6, 9, 10, 11), // Mercury
            h(1, 2, 3, 4, 7, 8, 10, 11), // Jupiter
            h(2, 5, 6, 9, 10, 11), // Venus
            h(3, 5, 6, 12), // Saturn
            h(1, 2, 4, 5, 6, 7, 9, 10, 11) // Lagna
        ),
        Graha.VENUS to listOf(
            h(8, 11, 12), // Sun
            h(1, 2, 3, 4, 5, 8, 9, 11, 12), // Moon
            h(3, 5, 6, 9, 11, 12), // Mars
            h(3, 5, 6, 9, 11), // Mercury
            h(5, 8, 9, 10, 11), // Jupiter
            h(1, 2, 3, 4, 5, 8, 9, 10, 11), // Venus
            h(3, 4, 5, 8, 9, 10, 11), // Saturn
            h(1, 2, 3, 4, 5, 8, 9, 11) // Lagna
        ),
        Graha.SATURN to listOf(
            h(1, 2, 4, 7, 8, 10, 11), // Sun
            h(3, 6, 11), // Moon
            h(3, 5, 6, 10, 11, 12), // Mars
            h(6, 8, 9, 10, 11, 12), // Mercury
            h(5, 6, 11, 12), // Jupiter
            h(6, 11, 12), // Venus
            h(3, 5, 6, 11), // Saturn
            h(1, 3, 4, 6, 10, 11) // Lagna
        )
    )

    /** Fixed benefic-point totals per owner (chart-independent). */
    val TOTALS: Map<Graha, Int> = mapOf(
        Graha.SUN to 48, Graha.MOON to 49, Graha.MARS to 39,
        Graha.MERCURY to 54, Graha.JUPITER to 56, Graha.VENUS to 52,
        Graha.SATURN to 39
    )

    /**
     * BAV bindus per sign (index 0 = Aries) for [owner].
     * [signs] holds the seven grahas' sign indices in [OWNERS] order.
     */
    fun bav(owner: Graha, signs: List<Int>, lagnaSign: Int): IntArray {
        val out = IntArray(12)
        val contributorSigns = signs + lagnaSign
        val table = BENEFIC.getValue(owner)
        for (c in 0..7) {
            val base = contributorSigns[c]
            for (house in table[c]) {
                out[(base + house - 1) % 12]++
            }
        }
        return out
    }

    /** All seven BAVs keyed by owner graha. */
    fun allBav(signs: List<Int>, lagnaSign: Int): Map<Graha, IntArray> =
        OWNERS.associateWith { bav(it, signs, lagnaSign) }

    /** Sarvashtakavarga: sign-wise sum of the seven BAVs (total 337). */
    fun sav(bavs: Map<Graha, IntArray>): IntArray {
        val out = IntArray(12)
        for (arr in bavs.values) for (s in 0..11) out[s] += arr[s]
        return out
    }

    fun signsOf(result: ChartResult): List<Int> =
        OWNERS.map { result.planet(it).signIndex }

    fun lagnaSignOf(result: ChartResult): Int =
        Nakshatra.signIndexOf(result.ascendantSidereal)

    fun allBav(result: ChartResult): Map<Graha, IntArray> =
        allBav(signsOf(result), lagnaSignOf(result))

    fun sav(result: ChartResult): IntArray = sav(allBav(result))
}
