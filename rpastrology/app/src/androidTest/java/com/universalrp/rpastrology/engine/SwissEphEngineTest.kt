package com.universalrp.rpastrology.engine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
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
}
