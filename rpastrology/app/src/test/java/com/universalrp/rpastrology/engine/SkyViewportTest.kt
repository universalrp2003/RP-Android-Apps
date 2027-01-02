package com.universalrp.rpastrology.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Owner 0.8.17: the sky dome is no longer centred at 48 % of the raw screen
 * height (which pushed high-altitude planets — Mars, the Moon near the
 * zenith — behind the top header). It is centred in the band the measured
 * header and bottom bars leave free.
 *
 * These tests pin the geometry, not the drawing: for every realistic screen
 * height and every header/dock height the dome centre is the middle of the
 * unobstructed band, and a planet at any altitude (including the zenith) and
 * any azimuth projects inside that band at the default zoom.
 */
class SkyViewportTest {

    @Test
    fun centreIsTheMiddleOfTheUnobstructedBand() {
        val vp = SkyProjectionEngine.skyViewport(1000f, 120f, 220f)
        assertEquals(120f, vp.topPx, 0.001f)
        assertEquals(780f, vp.bottomPx, 0.001f)
        // The band is what is left between the header and the dock.
        assertEquals(660f, vp.heightPx, 0.001f)
        assertEquals(450f, vp.centerYPx, 0.001f)
        // The old 48 %-of-screen constant sat 30 px lower on the same screen.
        assertFalse(Math.abs(vp.centerYPx - 1000f * 0.48f) < 1f)
    }

    @Test
    fun noInsetsMeansTheWholeCanvas() {
        val vp = SkyProjectionEngine.skyViewport(1920f, 0f, 0f)
        assertEquals(0f, vp.topPx, 0.001f)
        assertEquals(1920f, vp.bottomPx, 0.001f)
        assertEquals(960f, vp.centerYPx, 0.001f)
    }

    @Test
    fun absurdInsetsNeverProduceANegativeWindow() {
        // Header + dock taller than the screen (split-screen, huge font
        // scale): collapse to a single mid-screen line, never a negative band.
        val vp = SkyProjectionEngine.skyViewport(800f, 600f, 600f)
        assertEquals(vp.topPx, vp.bottomPx, 0.001f)
        assertEquals(400f, vp.centerYPx, 0.001f)
        assertTrue(vp.heightPx >= 1f)
        // Insets are clamped into the canvas.
        val clamped = SkyProjectionEngine.skyViewport(800f, -40f, 4000f)
        assertEquals(0f, clamped.topPx, 0.001f)
        assertEquals(0f, clamped.bottomPx, 0.001f)
        // Degenerate inputs stay finite.
        val nan = SkyProjectionEngine.skyViewport(Float.NaN, Float.NaN, Float.NaN)
        assertTrue(nan.centerYPx.isFinite())
        assertTrue(nan.heightPx.isFinite())
        assertTrue(nan.heightPx >= 1f)
    }

    @Test
    fun zoomIsClamped() {
        val vp = SkyProjectionEngine.skyViewport(1000f, 100f, 200f)
        // The full-screen telescope zooms 1x-10x for real (owner gesture
        // fix): the dome scale keeps growing past the classic 2.6x cap
        // and only saturates at the 12x headroom ceiling.
        assertTrue(SkyProjectionEngine.domeScalePx(1080f, vp, 10f) > 0f)
        assertTrue(
            SkyProjectionEngine.domeScalePx(1080f, vp, 10f) >
                SkyProjectionEngine.domeScalePx(1080f, vp, 2.6f)
        )
        assertEquals(
            SkyProjectionEngine.domeScalePx(1080f, vp, 12f),
            SkyProjectionEngine.domeScalePx(1080f, vp, 99f),
            0.001f
        )
        assertEquals(
            SkyProjectionEngine.domeScalePx(1080f, vp, 1f),
            SkyProjectionEngine.domeScalePx(1080f, vp, Float.NaN),
            0.001f
        )
    }

    /**
     * Mirrors the canvas projector for the level camera basis: dome axes are
     * x = East, y = Zenith, z = North; screen-up is the zenith component and
     * the perspective divide is the same `3.4 / (3.4 - forward)`.
     */
    private fun projectedY(
        altitudeDeg: Double,
        azimuthDeg: Double,
        viewport: SkyProjectionEngine.SkyViewport,
        scale: Float
    ): Float {
        val alt = Math.toRadians(altitudeDeg)
        val az = Math.toRadians(azimuthDeg)
        val y = sin(alt)
        val z = cos(alt) * cos(az)
        val persp = 3.4 / max(3.4 - z, 0.45)
        return viewport.centerYPx - (y * persp * scale).toFloat()
    }

    @Test
    fun everyAltitudeStaysInsideTheBand() {
        // Pixel sizes of a typical tall phone plus a compact and a huge
        // header/dock pair, at the densities this app ships on.
        val screens = listOf(
            1600f to (140f to 300f),
            1920f to (150f to 320f),
            2400f to (200f to 430f),
            2560f to (260f to 470f),
            3200f to (300f to 520f)
        )
        for ((height, insets) in screens) {
            val (topInset, bottomInset) = insets
            val vp = SkyProjectionEngine.skyViewport(height, topInset, bottomInset)
            val width = height * 0.46f
            for (zoom in listOf(1f, 0.9f, 0.6f)) {
                val scale = SkyProjectionEngine.domeScalePx(width, vp, zoom)
                var altitude = 0.0
                while (altitude <= 90.0) {
                    var azimuth = 0.0
                    while (azimuth < 360.0) {
                        val y = projectedY(altitude, azimuth, vp, scale)
                        assertTrue(
                            "alt=$altitude az=$azimuth zoom=$zoom y=$y outside " +
                                "band ${vp.topPx}..${vp.bottomPx}",
                            vp.contains(y)
                        )
                        // A planet must never land behind the header or dock.
                        assertTrue(y >= vp.topPx - 0.001f)
                        assertTrue(y <= vp.bottomPx + 0.001f)
                        azimuth += 10.0
                    }
                    altitude += 5.0
                }
            }
        }
    }

    @Test
    fun zenithAndHorizonRimAreClearOfTheBars() {
        val vp = SkyProjectionEngine.skyViewport(2400f, 260f, 470f)
        val scale = SkyProjectionEngine.domeScalePx(1080f, vp, 1f)
        // Straight up: exactly one radius above the centre, well below the
        // header. Straight down (nadir): one radius below.
        assertTrue(vp.centerYPx - scale > vp.topPx)
        assertTrue(vp.centerYPx + scale < vp.bottomPx)
        // The horizon rim sits at the centre line, inside the band.
        assertTrue(vp.contains(vp.centerYPx))
    }
}
