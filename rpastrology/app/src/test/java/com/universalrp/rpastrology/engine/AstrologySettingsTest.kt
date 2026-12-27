package com.universalrp.rpastrology.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Defaults must stay byte-identical to the historical app behaviour. */
class AstrologySettingsTest {

    @Test
    fun defaultsAreHistorical() {
        val d = AstrologySettings.DEFAULT
        assertEquals(AyanamsaMode.KP_NEW, d.ayanamsa)
        assertEquals(HouseSystem.PLACIDUS, d.houseSystem)
        assertFalse(d.trueNode)
        assertEquals(365.256364, d.yearDays, 0.0)
        assertEquals(SignificatorView.KP_AD, d.significatorView)
        assertEquals(10.7905, d.defaultLat, 0.0)
        assertEquals(78.7047, d.defaultLon, 0.0)
    }

    @Test
    fun mapRoundTrip() {
        val s = AstrologySettings(
            ayanamsa = AyanamsaMode.LAHIRI,
            houseSystem = HouseSystem.WHOLE_SIGN,
            trueNode = true,
            yearDays = 360.0,
            significatorView = SignificatorView.DEVARAJ,
            defaultLat = 13.0827,
            defaultLon = 80.2707
        )
        assertEquals(s, AstrologySettings.fromMap(s.toMap()))
    }

    @Test
    fun invalidValuesFallBackToDefaults() {
        val s = AstrologySettings.fromMap(
            mapOf(
                "ayanamsa" to "NOPE",
                "houseSystem" to "???",
                "yearDays" to "300.0",
                "lat" to "abc"
            )
        )
        assertEquals(AstrologySettings.DEFAULT, s)
    }

    @Test
    fun ayanamsaModesFitSwissEphemeris() {
        // J2000 values verified against swe_get_ayanamsa_ut (pyswisseph).
        assertEquals(23.76657693, Ayanamsa.kpNewDeg(2451545.0), 1e-8)
        assertEquals(23.76024004, Ayanamsa.kpOldDeg(2451545.0), 1e-6)
        assertEquals(23.85709235, Ayanamsa.lahiriDeg(2451545.0), 1e-6)
        assertEquals(22.41079104, Ayanamsa.ramanDeg(2451545.0), 1e-6)
        assertEquals(23.84127323, Ayanamsa.trueChitraDeg(2451545.0), 1e-6)
        // JD 2461000 spot values (tolerance 1e-4 deg ≈ 0.36 arc-second).
        assertEquals(24.121864, Ayanamsa.kpOldDeg(2461000.0), 1e-4)
        assertEquals(24.218717, Ayanamsa.lahiriDeg(2461000.0), 1e-4)
        assertEquals(22.772415, Ayanamsa.ramanDeg(2461000.0), 1e-4)
    }
}
