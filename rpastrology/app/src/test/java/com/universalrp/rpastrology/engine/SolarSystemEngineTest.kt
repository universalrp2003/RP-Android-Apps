package com.universalrp.rpastrology.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/**
 * JVM unit tests for the pure heliocentric maths behind the full-screen
 * planetarium (owner 0.8.24): tropical→sidereal state conversion, Kepler
 * elements from state vectors, the compact/true display scales, AU and
 * crore-km conversions, and the geocentric retrograde sign. Live
 * ephemeris values are covered on-device by SwissEphEngineTest.
 */
class SolarSystemEngineTest {

    private fun close(expected: Double, actual: Double, tol: Double, what: String) {
        assertEquals("$what: expected $expected, was $actual", expected, actual, tol)
    }

    private fun xx(lon: Double, dist: Double, speedLon: Double = 0.0): DoubleArray =
        doubleArrayOf(lon, 0.0, dist, speedLon, 0.0, 0.0)

    @Test
    fun tropicalStateRotatesIntoTheSiderealFrame() {
        val wild = SolarSystemEngine.stateFromXx(SolarBody.MARS, xx(90.0, 2.0), 0.0)
        close(0.0, wild.posAu.x, 1e-9, "tropical x at lon 90")
        close(2.0, wild.posAu.y, 1e-9, "tropical y at lon 90")
        close(90.0, wild.siderealLonDeg, 1e-9, "tropical sidereal lon")
        close(2.0, wild.distanceAu, 1e-12, "distance")

        // 30° KP ayanamsa: sidereal longitude 60°, vector rotated by −30°.
        val sid = SolarSystemEngine.stateFromXx(SolarBody.MARS, xx(90.0, 2.0), 30.0)
        close(60.0, sid.siderealLonDeg, 1e-9, "sidereal lon after ayanamsa")
        close(1.0, sid.posAu.x, 1e-6, "sidereal x = 2·cos60")
        close(1.7320508, sid.posAu.y, 1e-6, "sidereal y = 2·sin60")
    }

    @Test
    fun velocityVectorFollowsFromLongitudeSpeed() {
        // Circular 1 AU orbit: v = sqrt(mu) AU/day toward +y at lon 0.
        val speedDeg = Math.toDegrees(sqrt(SolarSystemEngine.MU_SUN_AU_DAY))
        val st = SolarSystemEngine.stateFromXx(
            SolarBody.EARTH, xx(0.0, 1.0, speedDeg), 0.0
        )
        close(0.0, st.velAuDay.x, 1e-9, "vx")
        close(sqrt(SolarSystemEngine.MU_SUN_AU_DAY), st.velAuDay.y, 1e-9, "vy")
        close(0.0, st.velAuDay.z, 1e-12, "vz")
    }

    @Test
    fun circularOrbitElements() {
        val speedDeg = Math.toDegrees(sqrt(SolarSystemEngine.MU_SUN_AU_DAY))
        val st = SolarSystemEngine.stateFromXx(
            SolarBody.EARTH, xx(0.0, 1.0, speedDeg), 0.0
        )
        val orbit = SolarSystemEngine.orbitFromState(
            st.posAu, st.velAuDay, SolarSystemEngine.MU_SUN_AU_DAY
        )
        close(1.0, orbit.semiMajorAxisAu, 0.005, "circular a")
        assertTrue("circular e < 0.01, was ${orbit.eccentricity}", orbit.eccentricity < 0.01)
        assertEquals(72, orbit.points.size)
        for (pt in orbit.points) {
            val r = sqrt(pt.x * pt.x + pt.y * pt.y)
            assertTrue("radius $r near 1", r in 0.98..1.02)
        }
    }

    @Test
    fun ellipticalOrbitElements() {
        // Perihelion of an a=1.5, e=0.3 ellipse: r = 1.05, vis-viva speed.
        val mu = SolarSystemEngine.MU_SUN_AU_DAY
        val velMag = sqrt(mu * (2.0 / 1.05 - 1.0 / 1.5))
        val orbit = SolarSystemEngine.orbitFromState(
            SkyProjectionEngine.Vec3(1.05, 0.0, 0.0), SkyProjectionEngine.Vec3(0.0, velMag, 0.0), mu
        )
        close(1.5, orbit.semiMajorAxisAu, 0.02, "elliptical a")
        close(0.3, orbit.eccentricity, 0.02, "elliptical e")
        val radii = orbit.points.map { sqrt(it.x * it.x + it.y * it.y) }
        close(1.05, radii.min(), 0.01, "perihelion")
        close(1.95, radii.max(), 0.01, "aphelion")
    }

    @Test
    fun buildFrameEarthAndMoonGeometry() {
        val helio = mapOf(
            SolarBody.EARTH to xx(0.0, 1.0),
            SolarBody.MARS to xx(0.0, 1.52)
        )
        // Moon geocentric: 0.00257 AU from Earth at lon 90.
        val moonGeo = xx(90.0, 0.00257, speedLon = 13.06)
        val frame = SolarSystemEngine.buildFrame(2460000.5, 0.0, helio, moonGeo)
        close(1.0, frame.state(SolarBody.EARTH).distanceAu, 1e-12, "Earth AU")
        close(1.52, frame.state(SolarBody.MARS).distanceAu, 1e-12, "Mars AU")
        close(0.52, frame.earthDistanceAu(SolarBody.MARS), 1e-9, "Earth-Mars AU")
        close(0.00257, frame.earthDistanceAu(SolarBody.MOON), 5e-5, "Earth-Moon AU")
        // Moon heliocentric distance stays ≈ Earth's (1.0000033 AU).
        close(1.0000033, frame.state(SolarBody.MOON).distanceAu, 1e-4, "Moon helio AU")
        assertTrue(frame.orbits.containsKey(SolarBody.EARTH))
        assertTrue(frame.orbits.containsKey(SolarBody.MARS))
        assertFalse(frame.orbits.containsKey(SolarBody.MOON))
        assertEquals(48, frame.moonOrbit.size)
    }

    @Test
    fun displayScaleModes() {
        val maxR = 1000f
        // True scale: strictly proportional to AU.
        close(98.04, SolarSystemEngine.scaledRadiusPx(1.0, SolarSystemEngine.ScaleMode.TRUE, maxR).toDouble(), 0.3, "true Earth")
        close(939.2, SolarSystemEngine.scaledRadiusPx(9.58, SolarSystemEngine.ScaleMode.TRUE, maxR).toDouble(), 1.0, "true Saturn")
        // Compact scale: Mercury pulled far outward vs true, Saturn ≈ edge.
        val compactMercury = SolarSystemEngine.scaledRadiusPx(0.387, SolarSystemEngine.ScaleMode.COMPACT, maxR)
        val trueMercury = SolarSystemEngine.scaledRadiusPx(0.387, SolarSystemEngine.ScaleMode.TRUE, maxR)
        assertTrue("compact Mercury $compactMercury in 245..265", compactMercury in 245f..265f)
        assertTrue("compact >> true for Mercury", compactMercury > trueMercury * 3f)
        val compactSaturn = SolarSystemEngine.scaledRadiusPx(9.58, SolarSystemEngine.ScaleMode.COMPACT, maxR)
        assertTrue("compact Saturn $compactSaturn in 965..985", compactSaturn in 965f..985f)
        // Monotone across the planets and never beyond the frame.
        val chain = listOf(0.387, 0.723, 1.0, 1.52, 5.2, 9.58).map {
            SolarSystemEngine.scaledRadiusPx(it, SolarSystemEngine.ScaleMode.COMPACT, maxR)
        }
        assertTrue(chain.zipWithNext().all { (a, b) -> a < b })
        assertTrue(chain.last() <= maxR)
        // Saturn's aphelion still fits a true-scale frame.
        assertTrue(
            SolarSystemEngine.scaledRadiusPx(10.07, SolarSystemEngine.ScaleMode.TRUE, maxR) < maxR
        )
    }

    @Test
    fun retrogradeSignAndCroreKm() {
        assertTrue(SolarSystemEngine.isRetrograde(-0.35))
        assertTrue(SolarSystemEngine.isRetrograde(-0.0001))
        assertFalse(SolarSystemEngine.isRetrograde(0.42))
        assertFalse(SolarSystemEngine.isRetrograde(0.0))
        close(14.95978707, SolarSystemEngine.croreKm(1.0), 1e-6, "crore km per AU")
        close(7.779, SolarSystemEngine.croreKm(0.52), 0.001, "0.52 AU in crore km")
    }

    @Test
    fun labelVisibilityGates() {
        val compact = SolarSystemEngine.ScaleMode.COMPACT
        val trueMode = SolarSystemEngine.ScaleMode.TRUE
        // Compact: the Moon label waits for zoom 1.6 (or selection).
        assertFalse(SolarSystemEngine.labelVisible(SolarBody.MOON, null, compact, 1.0f))
        assertFalse(SolarSystemEngine.labelVisible(SolarBody.MOON, null, compact, 1.59f))
        assertTrue(SolarSystemEngine.labelVisible(SolarBody.MOON, null, compact, 1.6f))
        assertTrue(SolarSystemEngine.labelVisible(SolarBody.MOON, SolarBody.MOON, compact, 0.8f))
        assertTrue(SolarSystemEngine.labelVisible(SolarBody.MERCURY, null, compact, 1.0f))
        // True scale: inner planets hidden below zoom 1.8 unless selected;
        // Jupiter and Saturn always labelled; the Moon follows 1.8 here.
        assertFalse(SolarSystemEngine.labelVisible(SolarBody.MERCURY, null, trueMode, 1.0f))
        assertFalse(SolarSystemEngine.labelVisible(SolarBody.MARS, null, trueMode, 1.79f))
        assertTrue(SolarSystemEngine.labelVisible(SolarBody.MARS, null, trueMode, 1.8f))
        assertTrue(SolarSystemEngine.labelVisible(SolarBody.EARTH, SolarBody.EARTH, trueMode, 1.0f))
        assertTrue(SolarSystemEngine.labelVisible(SolarBody.JUPITER, null, trueMode, 1.0f))
        assertTrue(SolarSystemEngine.labelVisible(SolarBody.SATURN, null, trueMode, 1.0f))
        assertFalse(SolarSystemEngine.labelVisible(SolarBody.MOON, null, trueMode, 1.7f))
        assertTrue(SolarSystemEngine.labelVisible(SolarBody.MOON, null, trueMode, 1.8f))
    }

    @Test
    fun compactNudgeAlternation() {
        // Venus 20° from Mercury flips inward; Mars 10° past Venus flips
        // back outward (alternation); far-away Earth is untouched.
        val crowd = mapOf(
            SolarBody.MERCURY to 10.0, SolarBody.VENUS to 30.0,
            SolarBody.MARS to 40.0, SolarBody.EARTH to 220.0
        )
        assertEquals(setOf(SolarBody.VENUS), SolarSystemEngine.compactNudgedLabels(crowd))
        // A chain of three close planets: outward / inward / outward.
        val chain = mapOf(
            SolarBody.MERCURY to 0.0, SolarBody.VENUS to 20.0, SolarBody.EARTH to 40.0
        )
        assertEquals(setOf(SolarBody.VENUS), SolarSystemEngine.compactNudgedLabels(chain))
        // Wrap-around across 0°: sorted order is Venus(10), Mercury(350);
        // the later one (Mercury) flips inward.
        val wrap = mapOf(SolarBody.MERCURY to 350.0, SolarBody.VENUS to 10.0)
        assertEquals(setOf(SolarBody.MERCURY), SolarSystemEngine.compactNudgedLabels(wrap))
        // Evenly spread planets: nobody nudged.
        val spread = mapOf(
            SolarBody.MERCURY to 0.0, SolarBody.VENUS to 90.0,
            SolarBody.EARTH to 180.0, SolarBody.MARS to 270.0
        )
        assertTrue(SolarSystemEngine.compactNudgedLabels(spread).isEmpty())
        // Exactly 25° apart is NOT closer than 25°: no nudge.
        val edge = mapOf(SolarBody.MERCURY to 0.0, SolarBody.VENUS to 25.0)
        assertTrue(SolarSystemEngine.compactNudgedLabels(edge).isEmpty())
    }

    @Test
    fun tiltedProjectionBasics() {
        val p = SkyProjectionEngine.Vec3(1.0, 0.0, 0.0)
        // Top-down, no yaw: identity (x right, y up, z toward viewer).
        val flat = SolarSystemEngine.projectTilted(p, 0.0, 0.0)
        close(1.0, flat.first, 1e-9, "flat u")
        close(0.0, flat.second, 1e-9, "flat v")
        close(0.0, flat.third, 1e-9, "flat w")
        // Edge-on (90°): the ecliptic y axis becomes pure depth.
        val edge = SolarSystemEngine.projectTilted(SkyProjectionEngine.Vec3(0.0, 1.0, 0.0), 0.0, 90.0)
        close(0.0, edge.first, 1e-9, "edge u")
        close(0.0, edge.second, 1e-9, "edge v foreshortened away")
        close(1.0, edge.third, 1e-9, "edge depth")
        // Yaw 90° rotates +x onto +y (matches lon + 90 on screen).
        val yawed = SolarSystemEngine.projectTilted(p, 90.0, 0.0)
        close(0.0, yawed.first, 1e-9, "yaw u")
        close(1.0, yawed.second, 1e-9, "yaw v")
        // Inclination: a point raised +z leans toward the viewer at tilt 68
        // (depth = cos68 ~ 0.37, screen-up = -sin68 ~ -0.93).
        val raised = SolarSystemEngine.projectTilted(SkyProjectionEngine.Vec3(0.0, 0.0, 1.0), 0.0, 68.0)
        assertTrue("raised point nearer", raised.third > 0.3)
        assertTrue("raised point foreshortened up", raised.second < -0.9)
    }

    @Test
    fun pinchZoomBounds() {
        // Unfocused: 0.7..16.
        close(0.7, SolarSystemEngine.pinchZoom(0.8f, 0.5f, false).toDouble(), 1e-6, "min zoom")
        close(16.0, SolarSystemEngine.pinchZoom(10f, 3f, false).toDouble(), 1e-6, "max unfocused")
        close(3.0, SolarSystemEngine.pinchZoom(2f, 1.5f, false).toDouble(), 1e-6, "in-range")
        // Following a focused body unlocks deep zoom for Earth/Moon.
        close(6000.0, SolarSystemEngine.pinchZoom(5000f, 2f, true).toDouble(), 1e-3, "max following")
        close(300.0, SolarSystemEngine.pinchZoom(100f, 3f, true).toDouble(), 1e-3, "following in-range")
    }

    @Test
    fun focusZoomScales() {
        val basePxPerAU1 = 37.0
        val baseR = 520.0
        val sep = 0.00257
        val moon = SolarSystemEngine.focusZoomFor(SolarBody.MOON, SolarSystemEngine.ScaleMode.TRUE, basePxPerAU1, baseR, sep)
        val earth = SolarSystemEngine.focusZoomFor(SolarBody.EARTH, SolarSystemEngine.ScaleMode.TRUE, basePxPerAU1, baseR, sep)
        val mars = SolarSystemEngine.focusZoomFor(SolarBody.MARS, SolarSystemEngine.ScaleMode.TRUE, basePxPerAU1, baseR, sep)
        val saturn = SolarSystemEngine.focusZoomFor(SolarBody.SATURN, SolarSystemEngine.ScaleMode.TRUE, basePxPerAU1, baseR, sep)
        assertTrue("Moon focus deep: $moon", moon in 1500f..2600f)
        assertTrue("Earth focus deep: $earth", earth in 1200f..2200f)
        assertTrue("Moon deeper than Earth", moon > earth)
        close(5.0, mars.toDouble(), 1e-4, "Mars focus")
        close(2.6, saturn.toDouble(), 1e-4, "Saturn focus")
        assertTrue("planets much shallower than Earth/Moon neighbourhoods", earth > mars * 100f)
        // Compact compression near 1 AU (≈3.85×) needs less zoom for Earth.
        val earthCompact = SolarSystemEngine.focusZoomFor(SolarBody.EARTH, SolarSystemEngine.ScaleMode.COMPACT, basePxPerAU1, baseR, sep)
        assertTrue("compact Earth zoom $earthCompact < true $earth", earthCompact < earth)
        assertTrue("compact within 3..5x shallower", earthCompact in earth / 5f..earth / 3f)
    }

    @Test
    fun discGrowthAndDetail() {
        // Disc radius: gentle power growth, clamped to [0.85x, 5.5x].
        close(100.0, SolarSystemEngine.discRadiusPx(100f, 1f).toDouble(), 1e-3, "disc at 1x")
        assertTrue(SolarSystemEngine.discRadiusPx(100f, 16f) > 240f)
        close(550.0, SolarSystemEngine.discRadiusPx(100f, 5000f).toDouble(), 1e-3, "disc clamped")
        assertTrue(SolarSystemEngine.discRadiusPx(100f, 0.7f) < 100f)
        // Detail: 0 at 1x, full by 6x.
        close(0.0, SolarSystemEngine.detailForZoom(1f).toDouble(), 1e-6, "detail 1x")
        close(1.0, SolarSystemEngine.detailForZoom(6f).toDouble(), 1e-6, "detail 6x")
        close(1.0, SolarSystemEngine.detailForZoom(16f).toDouble(), 1e-6, "detail 16x")
        assertTrue(SolarSystemEngine.detailForZoom(2f) in 0.3f..0.5f)
        // Compression factor sanity.
        close(1.0, SolarSystemEngine.radialCompressK(9.0, SolarSystemEngine.ScaleMode.TRUE), 1e-9, "true k")
        close(1.0, SolarSystemEngine.radialCompressK(SolarSystemEngine.AU_MAX, SolarSystemEngine.ScaleMode.COMPACT), 1e-9, "compact edge k")
        close(3.85, SolarSystemEngine.radialCompressK(1.0, SolarSystemEngine.ScaleMode.COMPACT), 0.05, "compact 1AU k")
    }

    @Test
    fun anchoredPanKeepsCentroidPointFixed() {
        // Ratio 1 without drag: pan untouched.
        val id = SolarSystemEngine.anchoredPan(10f, 20f, 100f, -50f, 0f, 0f, 1f)
        close(10.0, id.first.toDouble(), 1e-6, "identity x")
        close(20.0, id.second.toDouble(), 1e-6, "identity y")
        // Ratio 1 with drag: pan follows the midpoint delta exactly.
        val drag = SolarSystemEngine.anchoredPan(10f, 20f, 100f, -50f, 5f, -3f, 1f)
        close(15.0, drag.first.toDouble(), 1e-6, "drag x")
        close(17.0, drag.second.toDouble(), 1e-6, "drag y")
        // Zoom 2x about centroid rel (100,-50) with pan (10,20):
        // nx = 100 - (100-10)*2 = -80 ; ny = -50 - (-50-20)*2 = 90.
        val zoomed = SolarSystemEngine.anchoredPan(10f, 20f, 100f, -50f, 0f, 0f, 2f)
        close(-80.0, zoomed.first.toDouble(), 1e-6, "zoom2 x")
        close(90.0, zoomed.second.toDouble(), 1e-6, "zoom2 y")
        // Zoom 0.5x: nx = 100 - 90*0.5 = 55 ; ny = -50 + 70*0.5 = -15.
        val shrunk = SolarSystemEngine.anchoredPan(10f, 20f, 100f, -50f, 0f, 0f, 0.5f)
        close(55.0, shrunk.first.toDouble(), 1e-6, "zoomHalf x")
        close(-15.0, shrunk.second.toDouble(), 1e-6, "zoomHalf y")
        // Invariant: a world point under the centroid before the pinch
        // (screen offset q with q + oldPan = centroidRel) sits under
        // centroidRel + delta after: q*ratio + newPan == centroidRel + delta.
        val oldPan = Pair(33f, -71f)
        val rel = Pair(140f, 88f)
        val delta = Pair(-12f, 9f)
        val ratio = 1.7f
        val newPan = SolarSystemEngine.anchoredPan(
            oldPan.first, oldPan.second, rel.first, rel.second,
            delta.first, delta.second, ratio
        )
        val qx = rel.first - oldPan.first
        val qy = rel.second - oldPan.second
        close(
            (rel.first + delta.first).toDouble(),
            (qx * ratio + newPan.first).toDouble(), 1e-4, "invariant x"
        )
        close(
            (rel.second + delta.second).toDouble(),
            (qy * ratio + newPan.second).toDouble(), 1e-4, "invariant y"
        )
    }

    @Test
    fun touchModeTransitionSafety() {
        assertEquals(SolarSystemEngine.TouchMode.ROTATE, SolarSystemEngine.touchMode(1, false))
        assertEquals(SolarSystemEngine.TouchMode.PINCH_PAN, SolarSystemEngine.touchMode(2, false))
        assertEquals(SolarSystemEngine.TouchMode.PINCH_PAN, SolarSystemEngine.touchMode(3, true))
        // The 2-to-1 lift: leftover single finger must stay inert.
        assertEquals(SolarSystemEngine.TouchMode.SUPPRESSED, SolarSystemEngine.touchMode(1, true))
        assertEquals(SolarSystemEngine.TouchMode.SUPPRESSED, SolarSystemEngine.touchMode(0, false))
        assertEquals(SolarSystemEngine.TouchMode.SUPPRESSED, SolarSystemEngine.touchMode(0, true))
    }

    @Test
    fun anchoredSkyRotationScalesWithZoom() {
        // No zoom change -> no rotation, wherever the fingers are.
        val none = SkyProjectionEngine.anchoredSkyRotation(0.3f, -0.2f, 1f)
        close(0.0, none.first.toDouble(), 1e-6, "ratio1 yaw")
        close(0.0, none.second.toDouble(), 1e-6, "ratio1 pitch")
        // Zoom 2x at rel (0.5, 0.25): frac = 1 - 1/2 = 0.5
        // yaw = 0.5*0.5*2.4 = 0.6 ; pitch = 0.25*0.5*1.6 = 0.2.
        val zoomIn = SkyProjectionEngine.anchoredSkyRotation(0.5f, 0.25f, 2f)
        close(0.6, zoomIn.first.toDouble(), 1e-6, "zoom2 yaw")
        close(0.2, zoomIn.second.toDouble(), 1e-6, "zoom2 pitch")
        // Zoom out 0.5x reverses: frac = 1 - 2 = -1 -> yaw = -1.2.
        val zoomOut = SkyProjectionEngine.anchoredSkyRotation(0.5f, 0.0f, 0.5f)
        close(-1.2, zoomOut.first.toDouble(), 1e-6, "zoomOut yaw")
        // Zooming about the exact centre never rotates the camera.
        val centre = SkyProjectionEngine.anchoredSkyRotation(0f, 0f, 3f)
        close(0.0, centre.first.toDouble(), 1e-6, "centre yaw")
        close(0.0, centre.second.toDouble(), 1e-6, "centre pitch")
    }
}
