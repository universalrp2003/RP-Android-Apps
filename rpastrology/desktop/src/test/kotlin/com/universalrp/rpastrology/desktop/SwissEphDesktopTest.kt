package com.universalrp.rpastrology.desktop

import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.SwissEphBridge
import com.universalrp.rpastrology.kp.PoruthamEngine
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The JVM counterparts of the Android native reference assertions. */
class SwissEphDesktopTest {
    private val runtime = DesktopRuntime()

    private fun calculate(
        dateTime: LocalDateTime,
        lat: Double,
        lon: Double
    ): ChartResult = ChartEngine.calculate(
        runtime.context,
        BirthInput("", dateTime, ZoneId.of("Asia/Kolkata"), lat, lon)
    )

    @Test
    fun rameshPrathapVectorMatchesAndroidReference() {
        val result = calculate(
            LocalDateTime.of(1981, 8, 13, 12, 26, 30), 10.716667, 77.883333
        )
        assertEquals(23.509897, result.ayanamsaDeg, 0.001)
        assertEquals(208.928611, result.ascendantSidereal, 0.002)
        assertEquals(268.005000, result.moon.siderealLon, 0.02)
        assertEquals(237.798889, result.cuspsSidereal[1], 0.002)
        assertEquals(267.000833, result.cuspsSidereal[2], 0.002)
        assertEquals(297.741906, result.cuspsSidereal[3], 0.002)
    }

    @Test
    fun sasikalaVectorMatchesAndroidReference() {
        val result = calculate(
            LocalDateTime.of(1985, 9, 28, 21, 30, 0), 10.366667, 77.966667
        )
        assertEquals(23.567461, result.ayanamsaDeg, 0.001)
        assertEquals(37.801667, result.ascendantSidereal, 0.002)
        assertEquals(338.110000, result.moon.siderealLon, 0.02)
    }

    @Test
    fun poruthamReferenceMatchesTheAndroidKotlinEngine() {
        // Same pure-Kotlin input as PoruthamExplanationTest on Android. The
        // expected values are the ten-row report, not a desktop reimplementation.
        val report = PoruthamEngine.match(0, 0, 0, 0)
        assertEquals(10, report.rows.size)
        assertEquals(6.0, report.totalScore, 0.0)
        assertFalse(report.rajjuMet)
        assertTrue(report.vedhaMet)
        assertEquals(
            listOf(
                PoruthamEngine.Status.MATCH,
                PoruthamEngine.Status.MATCH,
                PoruthamEngine.Status.MISMATCH,
                PoruthamEngine.Status.MISMATCH,
                PoruthamEngine.Status.MATCH,
                PoruthamEngine.Status.MATCH,
                PoruthamEngine.Status.MATCH,
                PoruthamEngine.Status.MISMATCH,
                PoruthamEngine.Status.MISMATCH,
                PoruthamEngine.Status.MATCH
            ),
            report.rows.map { it.status }
        )
    }

    @Test
    fun bundledEphemerisIsExtractedAndPlaceAtlasIsReadable() {
        val directory = SwissEphBridge.ensureEphemerisFiles(runtime.context)
        assertTrue(File(directory, "semo_18.se1").isFile)
        assertTrue(File(directory, "sepl_18.se1").isFile)
        runtime.context.assets.open("places_extended.tsv").bufferedReader().use { reader ->
            assertTrue(reader.readLine().isNotBlank())
        }
    }
}
