package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstroMath
import kotlin.math.floor

/** Nakshatra (star) arithmetic on sidereal longitudes. */
object Nakshatra {

    /** 360° / 27 = 13°20'00". */
    const val STAR_LEN_DEG: Double = 360.0 / 27.0

    fun starIndexOf(siderealLon: Double): Int {
        val lon = AstroMath.normalize360(siderealLon)
        return floor(lon / STAR_LEN_DEG).toInt().coerceIn(0, 26)
    }

    fun starStartDeg(starIndex: Int): Double = starIndex * STAR_LEN_DEG

    /** 1..4 */
    fun padaOf(siderealLon: Double): Int {
        val lon = AstroMath.normalize360(siderealLon)
        val within = lon - starIndexOf(lon) * STAR_LEN_DEG
        return floor(within / (STAR_LEN_DEG / 4.0)).toInt().coerceIn(0, 3) + 1
    }

    /** Star lords cycle Ketu, Venus, Sun, ... through the 27 stars. */
    fun lordOfStar(starIndex: Int): Graha =
        VIMSHOTTARI_ORDER[starIndex % 9]

    fun signIndexOf(siderealLon: Double): Int =
        floor(AstroMath.normalize360(siderealLon) / 30.0).toInt().coerceIn(0, 11)

    fun signLordOf(siderealLon: Double): Graha =
        Names.SIGN_LORDS[signIndexOf(siderealLon)]
}
