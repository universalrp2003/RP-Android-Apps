package com.universalrp.rpastrology.engine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.universalrp.rpastrology.kp.Graha
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Native-engine verification on device/emulator: Swiss Ephemeris through
 * JNI must reproduce the reference charts. Cusps/ascendant tolerance is
 * 0.002° (7 arc-seconds); the Moon gets 0.02° (72") because the reference
 * package's internal ephemeris differs from Swiss Ephemeris DE431 by up
 * to ~35" (documented in the module README).
 */
@RunWith(AndroidJUnit4::class)
class SwissEphEngineTest {

    private fun calculate(
        dateTime: LocalDateTime,
        lat: Double,
        lon: Double
    ): ChartResult {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return ChartEngine.calculate(
            context,
            BirthInput("", dateTime, ZoneId.of("Asia/Kolkata"), lat, lon)
        )
    }

    @Test
    fun rameshPrathapVector() {
        // Coordinates exactly as printed on the reference chart
        // (10°43'N 77°53'E): the reference package computed its
        // lagna/cusps from these rounded values (host-verified, ≤1").
        val r = calculate(LocalDateTime.of(1981, 8, 13, 12, 26, 30), 10.716667, 77.883333)
        assertEquals(23.509897, r.ayanamsaDeg, 0.001)
        // Printout: Lagna 208°55'43", Moon 268°00'18", cusp 2 = 237°47'56".
        assertEquals(208.928611, r.ascendantSidereal, 0.002)
        assertEquals(268.005000, r.moon.siderealLon, 0.02)
        assertEquals(237.798889, r.cuspsSidereal[1], 0.002)
        assertEquals(267.000833, r.cuspsSidereal[2], 0.002)
        assertEquals(297.741906, r.cuspsSidereal[3], 0.002)
    }

    @Test
    fun sasikalaVector() {
        // Coordinates as printed on the reference chart
        // (10°22'N 77°58'E), same reasoning as above.
        val r = calculate(LocalDateTime.of(1985, 9, 28, 21, 30, 0), 10.366667, 77.966667)
        assertEquals(23.567461, r.ayanamsaDeg, 0.001)
        // Printout: Lagna 37°48'06", Moon 338°06'36".
        assertEquals(37.801667, r.ascendantSidereal, 0.002)
        assertEquals(338.110000, r.moon.siderealLon, 0.02)
    }

    @Test
    fun heliocentricDistancesStayInsideOrbitalRanges() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val jd = SwissEphBridge.julday(2024, 6, 1, 0.0)
        val frame = SolarLiveProvider.snapshot(context, jd, 0.0)
        // Owner-spec AU windows (true heliocentric distance, modern epochs).
        assertTrue("Earth AU", frame.state(SolarBody.EARTH).distanceAu in 0.98..1.02)
        assertTrue("Mercury AU", frame.state(SolarBody.MERCURY).distanceAu in 0.30..0.47)
        assertTrue("Venus AU", frame.state(SolarBody.VENUS).distanceAu in 0.71..0.73)
        assertTrue("Mars AU", frame.state(SolarBody.MARS).distanceAu in 1.38..1.67)
        assertTrue("Jupiter AU", frame.state(SolarBody.JUPITER).distanceAu in 4.95..5.46)
        assertTrue("Saturn AU", frame.state(SolarBody.SATURN).distanceAu in 9.0..10.1)
        // The Moon rides ~0.00257 AU from Earth's centre.
        assertTrue(
            "Moon-Earth AU",
            frame.earthDistanceAu(SolarBody.MOON) in 0.0024..0.0027
        )
        // Kepler elements from the same live state vectors.
        assertEquals(1.0, frame.orbit(SolarBody.EARTH).semiMajorAxisAu, 0.02)
        assertEquals(5.2, frame.orbit(SolarBody.JUPITER).semiMajorAxisAu, 0.1)
        assertEquals(9.58, frame.orbit(SolarBody.SATURN).semiMajorAxisAu, 0.12)
        assertTrue(frame.orbit(SolarBody.EARTH).eccentricity < 0.05)
    }

    @Test
    fun geocentricRetrogradeDetection() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        fun geoSpeed(graha: Graha, y: Int, m: Int, d: Int): Double {
            val jd = SwissEphBridge.julday(y, m, d, 0.0)
            val snap = SkyLiveProvider.snapshot(context, jd, 10.7905, 78.7047)
            return snap.planets.first { it.graha == graha }.speedDegPerDay
        }
        // Venus was retrograde through late Aug 2023; Mars in late Dec 2024.
        assertTrue(SolarSystemEngine.isRetrograde(geoSpeed(Graha.VENUS, 2023, 8, 27)))
        assertTrue(SolarSystemEngine.isRetrograde(geoSpeed(Graha.MARS, 2024, 12, 25)))
        // Both direct in mid-2024.
        assertFalse(SolarSystemEngine.isRetrograde(geoSpeed(Graha.VENUS, 2024, 6, 1)))
        assertFalse(SolarSystemEngine.isRetrograde(geoSpeed(Graha.MARS, 2024, 6, 1)))
    }
}
