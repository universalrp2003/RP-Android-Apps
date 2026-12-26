package com.universalrp.rpastrology.engine

import android.content.Context
import com.universalrp.rpastrology.kp.Graha

/**
 * Feeds [SkyProjectionEngine] with live Swiss Ephemeris positions: the 7
 * classical grahas by planet id, Rahu from the mean node, Ketu exactly
 * opposite (longitude + 180°, latitude negated). Only the 9 Navagrahas
 * are ever requested — no outer planets, no Earth.
 */
object SkyLiveProvider {

    /** Tropical positions at [jdUt] for the observer at (lat, lonEast). */
    fun snapshot(
        context: Context,
        jdUt: Double,
        latitudeDeg: Double,
        longitudeDeg: Double,
        ayanamsaMode: AyanamsaMode = AyanamsaMode.KP_NEW
    ): SkyProjectionEngine.SkySnapshot {
        SwissEphBridge.ensureEphemerisFiles(context)
        val ayanamsa = Ayanamsa.degFor(ayanamsaMode, jdUt)
        val flags = SwissEphBridge.FLAGS_TRUEPOS_SPEED

        fun siderealOf(tropicalLon: Double): Double =
            AstroMath.normalize360(tropicalLon - ayanamsa)

        fun body(graha: Graha, planetId: Int): SkyProjectionEngine.BodyInput {
            val xx = SwissEphBridge.calcUt(jdUt, planetId, flags)
            // xx = [lon, lat, dist, speedLon, speedLat, speedDist], tropical.
            return SkyProjectionEngine.BodyInput(
                graha = graha,
                siderealLonDeg = siderealOf(xx[0]),
                eclipticLatDeg = xx[1],
                speedDegPerDay = xx[3]
            )
        }

        val nodeXX = SwissEphBridge.calcUt(jdUt, SwissEphBridge.SE_MEAN_NODE, flags)
        val rahuSidereal = siderealOf(nodeXX[0])

        val bodies = listOf(
            body(Graha.SUN, SwissEphBridge.SE_SUN),
            body(Graha.MOON, SwissEphBridge.SE_MOON),
            body(Graha.MARS, SwissEphBridge.SE_MARS),
            body(Graha.MERCURY, SwissEphBridge.SE_MERCURY),
            body(Graha.JUPITER, SwissEphBridge.SE_JUPITER),
            body(Graha.VENUS, SwissEphBridge.SE_VENUS),
            body(Graha.SATURN, SwissEphBridge.SE_SATURN),
            SkyProjectionEngine.BodyInput(
                graha = Graha.RAHU,
                siderealLonDeg = rahuSidereal,
                eclipticLatDeg = nodeXX[1],
                speedDegPerDay = nodeXX[3]
            ),
            SkyProjectionEngine.BodyInput(
                graha = Graha.KETU,
                siderealLonDeg = AstroMath.normalize360(rahuSidereal + 180.0),
                eclipticLatDeg = -nodeXX[1],
                speedDegPerDay = nodeXX[3]
            )
        )

        return SkyProjectionEngine.buildSnapshot(
            jdUt = jdUt,
            ayanamsaDeg = ayanamsa,
            latitudeDeg = latitudeDeg,
            longitudeDeg = longitudeDeg,
            bodies = bodies
        )
    }
}
