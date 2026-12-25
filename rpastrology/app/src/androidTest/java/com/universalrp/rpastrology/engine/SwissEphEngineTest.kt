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
        // Precise Pallapatti coordinates (the printout shows them rounded,
        // but its lagna/cusps were computed from the precise values).
        val r = calculate(LocalDateTime.of(1981, 8, 13, 12, 26, 30), 10.723837, 77.8917159)
        assertEquals(23.509897, r.ayanamsaDeg, 0.001)
        // Printout: Lagna 208°55'43", Moon 268°00'18", cusp 2 = 237°47'56".
        assertEquals(208.928611, r.ascendantSidereal, 0.002)
        assertEquals(268.005000, r.moon.siderealLon, 0.02)
        assertEquals(237.798889, r.cuspsSidereal[1], 0.002)
        assertEquals(267.000833, r.cuspsSidereal[2], 0.002)
        assertEquals(297.745833, r.cuspsSidereal[3], 0.002)
    }

    @Test
    fun sasikalaVector() {
        // Precise Dindigul coordinates (printout rounds them).
        val r = calculate(LocalDateTime.of(1985, 9, 28, 21, 30, 0), 10.3639128, 77.9763292)
        assertEquals(23.567461, r.ayanamsaDeg, 0.001)
        // Printout: Lagna 37°48'06", Moon 338°06'36".
        assertEquals(37.801667, r.ascendantSidereal, 0.002)
        assertEquals(338.110000, r.moon.siderealLon, 0.02)
    }
}
