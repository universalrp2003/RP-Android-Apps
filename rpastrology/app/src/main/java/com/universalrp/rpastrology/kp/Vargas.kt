package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstroMath
import kotlin.math.floor

/**
 * Parashari divisional charts (vargas): the sign a sidereal longitude
 * occupies in each division D1..D144.
 *
 * Standard rules follow P.V.R. Narasimha Rao's textbook as summarised by
 * Jagannatha Hora: each sign is cut into n equal parts (D30 excepted) and
 * the parts are counted successively from a seed sign that depends on the
 * division (the sign itself, odd/even, element, or movable/fixed/dual
 * quality). Anchored against Jagannatha Hora's worked example — Saturn at
 * 21°55' Sagittarius falls in Leo (D3), Gemini (D4), Taurus (D7),
 * Libra (D9), Cancer (D10), Scorpio (D16), Gemini (D30), Cancer (D60).
 *
 * The seeds for D40/D45/D81/D108/D144 follow the same family patterns
 * (odd/even, quality, element, own sign) as the classical divisions;
 * treat those five as best-pattern implementations pending verification
 * against a reference implementation.
 */
object Vargas {

    /** Divisions offered in the UI, in spec order. */
    val SUPPORTED: List<Int> = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 16, 20, 24, 27, 30, 40, 45, 60, 81, 108, 144)

    fun signOf(siderealLon: Double, varga: Int): Int {
        val lon = AstroMath.normalize360(siderealLon)
        val sign = floor(lon / 30.0).toInt().coerceIn(0, 11)
        val degInSign = lon - sign * 30.0
        val odd = sign % 2 == 0 // Aries (0) is an odd sign
        return when (varga) {
            1 -> sign
            2 -> {
                // Hora: first half of an odd sign is Leo, of an even sign Cancer; second half swaps.
                val firstHalf = degInSign < 15.0
                if (firstHalf) (if (odd) 4 else 3) else (if (odd) 3 else 4)
            }
            3 -> (sign + 4 * partIndex(degInSign, 3)) % 12
            4 -> (sign + 3 * partIndex(degInSign, 4)) % 12
            5 -> {
                val table = if (odd) intArrayOf(0, 10, 8, 2, 4) else intArrayOf(1, 5, 11, 9, 7)
                table[partIndex(degInSign, 5)]
            }
            30 -> trimsamsaSign(sign, degInSign)
            else -> {
                val part = partIndex(degInSign, varga)
                mod12(seedSign(sign, varga) + part)
            }
        }
    }

    /** Degree (0..30) of the longitude inside its varga sign, for display. */
    fun degreeInVargaSign(siderealLon: Double, varga: Int): Double {
        val lon = AstroMath.normalize360(siderealLon)
        val degInSign = lon % 30.0
        if (varga == 30) return degInSign
        val partSize = 30.0 / varga
        val part = floor(degInSign / partSize).toInt().coerceIn(0, varga - 1)
        return (degInSign - part * partSize) * varga
    }

    private fun partIndex(degInSign: Double, varga: Int): Int =
        floor(degInSign / (30.0 / varga)).toInt().coerceIn(0, varga - 1)

    private fun mod12(x: Int): Int = ((x % 12) + 12) % 12

    private fun seedSign(sign: Int, varga: Int): Int {
        val odd = sign % 2 == 0
        val elementSeed = when (sign % 4) {
            0 -> 0 // fire signs start from Aries
            1 -> 9 // earth signs start from Capricorn
            2 -> 6 // air signs start from Libra
            else -> 3 // water signs start from Cancer
        }
        return when (varga) {
            6, 12, 60, 108, 144 -> sign
            7, 8 -> if (odd) sign else sign + 6
            40 -> if (odd) 0 else 6
            9, 27, 81 -> elementSeed
            10 -> if (odd) sign else sign + 8
            11 -> (12 - sign) % 12 // Rudramsa: count the same number back from Aries
            16 -> when (sign % 3) { 0 -> 0; 1 -> 4; else -> 8 }
            20 -> when (sign % 3) { 0 -> 0; 1 -> 8; else -> 4 }
            24 -> if (odd) 4 else 3
            45 -> when (sign % 3) { 0 -> 0; 1 -> 4; else -> 8 }
            else -> sign
        }
    }

    /**
     * D30 Trimsamsa: five unequal spans. Odd signs run
     * 5/5/8/7/5 degrees to Aries, Aquarius, Sagittarius, Gemini, Libra;
     * even signs mirror with 5/7/8/5/5 to Taurus, Virgo, Pisces,
     * Capricorn, Scorpio. No body ever lands in Cancer or Leo.
     */
    private fun trimsamsaSign(sign: Int, degInSign: Double): Int {
        val odd = sign % 2 == 0
        val bounds = if (odd) doubleArrayOf(5.0, 10.0, 18.0, 25.0, 30.0) else doubleArrayOf(5.0, 12.0, 20.0, 25.0, 30.0)
        val signs = if (odd) intArrayOf(0, 10, 8, 2, 6) else intArrayOf(1, 5, 11, 9, 7)
        for (i in bounds.indices) {
            if (degInSign < bounds[i]) return signs[i]
        }
        return signs.last()
    }
}
