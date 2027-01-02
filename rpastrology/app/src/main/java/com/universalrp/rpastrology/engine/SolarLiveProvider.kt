package com.universalrp.rpastrology.engine

import android.content.Context

/**
 * Feeds the full-screen planetarium with live heliocentric Swiss Ephemeris
 * positions: Mercury…Saturn and Earth via `SEFLG_HELCTR` (distances in AU),
 * the Moon via its ordinary geocentric result (see
 * [SolarSystemEngine.buildFrame]). Purely additive — no chart, sky or KP
 * path calls this, and no existing flag combination changes.
 */
object SolarLiveProvider {

    /**
     * Heliocentric frame at [jdUt] in the sidereal frame of [ayanamsaDeg]
     * (the caller passes the same ayanamsa the geocentric sky snapshot used,
     * so the zodiac ring, planet longitudes and sightlines all agree).
     */
    fun snapshot(
        context: Context,
        jdUt: Double,
        ayanamsaDeg: Double
    ): SolarSystemEngine.SolarFrame {
        SwissEphBridge.ensureEphemerisFiles(context)
        val helioFlags = SwissEphBridge.FLAGS_HELCTR_SPEED
        val helio = mutableMapOf<SolarBody, DoubleArray>()
        for (body in SolarBody.entries) {
            if (body == SolarBody.MOON) continue
            helio[body] = SwissEphBridge.calcUt(jdUt, body.planetId, helioFlags)
        }
        val moonGeo = SwissEphBridge.calcUt(
            jdUt, SwissEphBridge.SE_MOON, SwissEphBridge.FLAGS_TRUEPOS_SPEED
        )
        return SolarSystemEngine.buildFrame(jdUt, ayanamsaDeg, helio, moonGeo)
    }
}
