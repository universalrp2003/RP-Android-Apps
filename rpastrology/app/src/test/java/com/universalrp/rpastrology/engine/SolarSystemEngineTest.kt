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
        assertEquals(72, orbit.pointsAu.size)
        for ((x, y) in orbit.pointsAu) {
            val r = sqrt(x * x + y * y)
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
        val radii = orbit.pointsAu.map { (x, y) -> sqrt(x * x + y * y) }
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
        assertEquals(48, frame.moonOrbitAu.size)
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
}
