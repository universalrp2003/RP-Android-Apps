package com.universalrp.rpastrology.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Phase-0 verification data: the five reference charts (owner's KP Stellar
 * printouts) that the ayanamsa formula and Julian-day conversion are
 * fitted/proved against. Tropical positions and cusps were additionally
 * cross-checked with a host build of Swiss Ephemeris C (cusps ≤1",
 * ayanamsa ≤0.3"); see the module README.
 */
class VerificationDataTest {

    private fun arcsec(deg: Double): Double = deg * 3600.0

    @Test
    fun kpNewAyanamsaMatchesPrintedValues() {
        // (JD UT from Swiss Ephemeris swe_julday, printed ayanamsa in degrees)
        val points = listOf(
            2435970.652778 to 23 + 10 / 60.0 + 17.01 / 3600.0,   // Rathinam 1957
            2444829.789236 to 23 + 30 / 60.0 + 35.63 / 3600.0,   // Ramesh 1981
            2446337.166667 to 23 + 34 / 60.0 + 2.86 / 3600.0,    // Sasikala 1985
            2455015.340278 to 23 + 53 / 60.0 + 57.4 / 3600.0,    // Iniyaneya 2009
            2457384.437500 to 23 + 59 / 60.0 + 23.08 / 3600.0    // Sarvinyā 2015
        )
        for ((jd, printed) in points) {
            val fitted = Ayanamsa.kpNewDeg(jd)
            assertTrue(
                "JD $jd: fitted $fitted vs printed $printed (${arcsec(fitted - printed)} arcsec)",
                Math.abs(arcsec(fitted - printed)) < 1.0
            )
        }
    }

    @Test
    fun juldayMatchesSwissEphemeris() {
        assertEquals(2435970.652778, AstroMath.julday(1957, 5, 12, 3.0 + 40.0 / 60.0), 1e-6)
        assertEquals(2444829.789236, AstroMath.julday(1981, 8, 13, 6.0 + 56.5 / 60.0), 1e-6)
        assertEquals(2446337.166667, AstroMath.julday(1985, 9, 28, 16.0), 1e-6)
        assertEquals(2455015.340278, AstroMath.julday(2009, 7, 2, 20.0 + 10.0 / 60.0), 1e-6)
        assertEquals(2457384.437500, AstroMath.julday(2015, 12, 27, 22.5), 1e-6)
        assertEquals(2451545.0, AstroMath.julday(2000, 1, 1, 12.0), 1e-9)
    }

    @Test
    fun juldayUtAppliesZoneOffset() {
        val jd = AstroMath.juldayUt(
            LocalDateTime.of(1981, 8, 13, 12, 26, 30),
            ZoneId.of("Asia/Kolkata")
        )
        assertEquals(2444829.789236, jd, 1e-6)
    }
}
