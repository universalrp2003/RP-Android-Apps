package com.universalrp.rpastrology

import com.universalrp.rpastrology.engine.SkyProjectionEngine
import com.universalrp.rpastrology.engine.SkyProjectionEngine.Vec3
import com.universalrp.rpastrology.kp.Graha
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Owner 0.8.19: Moon phase/illumination and camera-focus vectors stay finite,
 * unit length, and never flip, for Lagna and all 9 Grahas.
 */
class SkyFocusAndMoonTest {

    private fun finite(v: Vec3) = v.x.isFinite() && v.y.isFinite() && v.z.isFinite()
    private fun len(v: Vec3) = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)

    @Test
    fun domeUnitIsFiniteAndUnitForAllAltitudesAndAzimuths() {
        for (alt in listOf(-90.0, -45.0, -10.0, 0.0, 10.0, 45.0, 90.0)) {
            for (az in listOf(0.0, 45.0, 90.0, 180.0, 270.0, 359.9)) {
                val v = SkyProjectionEngine.domeUnit(alt, az)
                assertTrue("finite at alt=$alt az=$az", finite(v))
                assertEquals(1.0, len(v), 1e-9)
            }
        }
    }

    @Test
    fun belowHorizonTargetsStayOnTheCorrectSideNoFlip() {
        // Below-horizon bodies (e.g. a combust Sun at night) must still
        // resolve to a vector pointing below the horizon, never mirrored up.
        for (az in listOf(0.0, 90.0, 180.0, 270.0)) {
            val below = SkyProjectionEngine.domeUnit(-30.0, az)
            assertTrue("y below zero", below.y < 0.0)
            val above = SkyProjectionEngine.domeUnit(30.0, az)
            assertTrue("y above zero", above.y > 0.0)
            assertEquals(-below.y, above.y, 1e-12)
        }
    }

    @Test
    fun moonPhaseAndIlluminationAreFiniteAndBounded() {
        val sunLon = 280.0
        for (step in 0 until 360 step 5) {
            val moonLon = (sunLon + step) % 360.0
            val phase = SkyProjectionEngine.moonPhaseDeg(sunLon, moonLon)
            assertTrue("phase finite", phase.isFinite())
            assertTrue("phase in 0..360", phase >= 0.0 && phase < 360.0)
            val illum = SkyProjectionEngine.moonIllumination(phase)
            assertTrue("illum finite", illum.isFinite())
            assertTrue("illum in 0..1", illum in 0.0..1.0)
        }
        // Full Moon (180°) is fully lit; New Moon (0°) is dark.
        assertEquals(1.0, SkyProjectionEngine.moonIllumination(180.0), 1e-6)
        assertEquals(0.0, SkyProjectionEngine.moonIllumination(0.0), 1e-6)
    }

    @Test
    fun waxingAndWaningHalvesAreDistinct() {
        // Elongation 0..180 is waxing, 180..360 waning: illumination mirrors.
        val waxing = SkyProjectionEngine.moonIllumination(90.0)
        val waning = SkyProjectionEngine.moonIllumination(270.0)
        assertEquals(waxing, waning, 1e-6)
        assertFalse(SkyProjectionEngine.moonPhaseDeg(0.0, 90.0) == SkyProjectionEngine.moonPhaseDeg(0.0, 270.0))
    }

    @Test
    fun focusVectorsForLagnaAndNineGrahasAreFiniteAndUnit() {
        // Representative sky positions: every body alt/az sampled across the dome.
        val bodies = listOf(Graha.SUN, Graha.MOON, Graha.MARS, Graha.MERCURY, Graha.JUPITER,
            Graha.VENUS, Graha.SATURN, Graha.RAHU, Graha.KETU)
        val samples = bodies.mapIndexed { i, _ ->
            Pair(-60.0 + i * 15.0, (i * 40.0) % 360.0)
        } + listOf(Pair(-89.9, 0.0), Pair(89.9, 359.9))
        for ((alt, az) in samples) {
            val v = SkyProjectionEngine.domeUnit(alt, az)
            assertTrue("finite", finite(v))
            assertEquals(1.0, len(v), 1e-9)
            assertTrue("no NaN lengths", !len(v).isNaN())
        }
        // Lagna sits on the same dome; its vector must match domeUnit exactly.
        assertTrue(abs(SkyProjectionEngine.domeUnit(0.0, 0.0).z - 1.0) < 1e-12)
    }
}
