package com.universalrp.rpastrology.engine

import com.universalrp.rpastrology.engine.SkyProjectionEngine.BodyInput
import com.universalrp.rpastrology.engine.SkyProjectionEngine.SkyState
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.Names
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.sin

/**
 * Live-sky math verification (Trichy 10.7905°N, 78.7047°E):
 * solar altitude sign at local noon/midnight, exactly 9 grahas emitted,
 * ascendant on the eastern horizon, and the Moon phase angle.
 */
class SkyProjectionEngineTest {

    private val trichyZone: ZoneId = ZoneId.of("Asia/Kolkata")
    private val lat = 10.7905
    private val lon = 78.7047

    private fun jdOf(dateTime: LocalDateTime): Double =
        AstroMath.juldayUt(dateTime, trichyZone)

    /** Low-precision apparent Sun longitude (Meeus), ±~0.5° — enough for altitude-sign checks. */
    private fun sunTropicalLon(jdUt: Double): Double {
        val n = jdUt - 2451545.0
        val l = AstroMath.normalize360(280.460 + 0.9856474 * n)
        val g = Math.toRadians(AstroMath.normalize360(357.528 + 0.9856003 * n))
        return AstroMath.normalize360(
            l + 1.914666471 * sin(g) + 0.019994643 * sin(2 * g) + 0.00000032 * sin(3 * g)
        )
    }

    private fun sunAltitudeAt(local: LocalDateTime): Double {
        val jd = jdOf(local)
        return SkyProjectionEngine.eclipticToHorizontal(
            sunTropicalLon(jd), 0.0, jd, lat, lon
        ).first
    }

    @Test
    fun trichySolarAltitudePositiveAtNoonNegativeAtMidnight() {
        val noonAlt = sunAltitudeAt(LocalDateTime.of(2026, 12, 26, 12, 15))
        val midnightAlt = sunAltitudeAt(LocalDateTime.of(2026, 12, 27, 0, 15))
        assertTrue("noon alt=$noonAlt", noonAlt > 40.0)
        assertTrue("midnight alt=$midnightAlt", midnightAlt < -40.0)
    }

    private fun syntheticBodies(): List<BodyInput> =
        Graha.entries.mapIndexed { i, graha ->
            BodyInput(graha, (i * 37.0) % 360.0, 0.0, 1.0)
        }

    @Test
    fun exactlyNineGrahasEmittedOuterPlanetsDropped() {
        val snap = SkyProjectionEngine.buildSnapshot(
            jdUt = jdOf(LocalDateTime.of(2026, 12, 26, 12, 15)),
            ayanamsaDeg = 23.9,
            latitudeDeg = lat,
            longitudeDeg = lon,
            bodies = syntheticBodies() // all 12 grahas supplied
        )
        assertEquals(9, snap.planets.size)
        assertEquals(Names.GRAHAS_9, snap.planets.map { it.graha })
        assertFalse(snap.planets.any {
            it.graha == Graha.URANUS || it.graha == Graha.NEPTUNE || it.graha == Graha.PLUTO
        })
    }

    @Test
    fun ascendantSitsOnEasternHorizon() {
        val samples = listOf(
            LocalDateTime.of(2026, 12, 26, 12, 15),
            LocalDateTime.of(2026, 12, 27, 0, 15),
            LocalDateTime.of(2026, 3, 20, 6, 0),
            LocalDateTime.of(2026, 6, 21, 18, 30),
            LocalDateTime.of(2026, 9, 23, 3, 45)
        )
        for (local in samples) {
            val jd = jdOf(local)
            val ascTrop = SkyProjectionEngine.ascendantTropicalDeg(jd, lat, lon)
            val (alt, az) = SkyProjectionEngine.eclipticToHorizontal(
                ascTrop, 0.0, jd, lat, lon
            )
            assertTrue("$local alt=$alt", abs(alt) < 1.0)
            assertTrue("$local az=$az", az in 66.0..114.0) // 90° ± 24°
        }
    }

    @Test
    fun ascendantAzimuthStaysWithin24DegreesAllYear() {
        // Sampled every 6 hours across 2026 at Trichy: the ecliptic meets
        // the horizon within 90° ± 24° (verified extremum ≈ 23.9°).
        val startJd = jdOf(LocalDateTime.of(2026, 1, 1, 0, 0))
        var maxDev = 0.0
        repeat(365 * 4) { i ->
            val jd = startJd + i * 0.25
            val ascTrop = SkyProjectionEngine.ascendantTropicalDeg(jd, lat, lon)
            val (alt, az) = SkyProjectionEngine.eclipticToHorizontal(
                ascTrop, 0.0, jd, lat, lon
            )
            assertTrue("alt=$alt at step $i", abs(alt) < 1.0)
            maxDev = maxOf(maxDev, abs(az - 90.0))
        }
        assertTrue("maxDev=$maxDev", maxDev <= 24.5)
    }

    @Test
    fun moonPhaseAngleMatchesLongitudeDifference() {
        assertEquals(150.0, SkyProjectionEngine.moonPhaseDeg(100.0, 250.0), 1e-9)
        assertEquals(20.0, SkyProjectionEngine.moonPhaseDeg(250.0, 270.0), 1e-9)
        assertEquals(0.0, SkyProjectionEngine.moonPhaseDeg(10.0, 370.0 - 360.0), 1e-9)

        val bodies = syntheticBodies().map {
            when (it.graha) {
                Graha.SUN -> it.copy(siderealLonDeg = 250.0)
                Graha.MOON -> it.copy(siderealLonDeg = 40.0)
                else -> it
            }
        }
        val snap = SkyProjectionEngine.buildSnapshot(
            jdUt = jdOf(LocalDateTime.of(2026, 12, 26, 12, 15)),
            ayanamsaDeg = 23.9,
            latitudeDeg = lat,
            longitudeDeg = lon,
            bodies = bodies
        )
        assertEquals(150.0, snap.moonPhaseDeg, 1e-9)
        // Illumination: new ≈ 0, full ≈ 1.
        assertEquals(0.0, SkyProjectionEngine.moonIllumination(0.0), 1e-9)
        assertEquals(1.0, SkyProjectionEngine.moonIllumination(180.0), 1e-9)
    }

    @Test
    fun gmstAtJ2000AndDomeAxes() {
        assertEquals(280.46061837, SkyProjectionEngine.gmstDeg(2451545.0), 1e-8)
        val east = SkyProjectionEngine.domeUnit(0.0, 90.0)
        assertEquals(1.0, east.x, 1e-9); assertEquals(0.0, east.y, 1e-9); assertEquals(0.0, east.z, 1e-9)
        val zenith = SkyProjectionEngine.domeUnit(90.0, 0.0)
        assertEquals(0.0, zenith.x, 1e-9); assertEquals(1.0, zenith.y, 1e-9); assertEquals(0.0, zenith.z, 1e-9)
        val north = SkyProjectionEngine.domeUnit(0.0, 0.0)
        assertEquals(0.0, north.x, 1e-9); assertEquals(0.0, north.y, 1e-9); assertEquals(1.0, north.z, 1e-9)
    }

    @Test
    fun skyStateBandsAndCombustFlags() {
        assertEquals(SkyState.DAY, SkyProjectionEngine.skyState(6.01))
        assertEquals(SkyState.CIVIL_TWILIGHT, SkyProjectionEngine.skyState(6.0))
        assertEquals(SkyState.CIVIL_TWILIGHT, SkyProjectionEngine.skyState(-6.0))
        assertEquals(SkyState.NAUTICAL_TWILIGHT, SkyProjectionEngine.skyState(-6.01))
        assertEquals(SkyState.NAUTICAL_TWILIGHT, SkyProjectionEngine.skyState(-18.0))
        assertEquals(SkyState.NIGHT, SkyProjectionEngine.skyState(-18.01))

        assertTrue(SkyProjectionEngine.isCombust(Graha.MERCURY, 105.0, 100.0))
        assertFalse(SkyProjectionEngine.isCombust(Graha.MERCURY, 200.0, 100.0))
        assertFalse(SkyProjectionEngine.isCombust(Graha.MOON, 100.0, 100.0))
        assertFalse(SkyProjectionEngine.isCombust(Graha.SUN, 100.0, 100.0))
    }

    @Test
    fun shadowAzimuthLengthAndAlphaFollowSpec() {
        // Opposite the Sun; hidden at/below the horizon.
        assertEquals(180.0, SkyProjectionEngine.shadowAzimuthDeg(0.0), 1e-9)
        assertEquals(270.0, SkyProjectionEngine.shadowAzimuthDeg(90.0), 1e-9)
        assertEquals(90.0, SkyProjectionEngine.shadowAzimuthDeg(270.0), 1e-9)
        assertTrue(SkyProjectionEngine.shadowAlpha(0.0) == 0f)
        assertTrue(SkyProjectionEngine.shadowAlpha(-5.0) == 0f)
        assertTrue(SkyProjectionEngine.shadowAlpha(0.5) == 0f)
        // Length factor 1/tan(alt) clamped to [0.35, 3.2].
        assertEquals(1.0, SkyProjectionEngine.shadowLengthScale(45.0), 1e-9)
        assertEquals(3.2, SkyProjectionEngine.shadowLengthScale(6.0), 1e-9)
        assertEquals(0.35, SkyProjectionEngine.shadowLengthScale(82.0), 1e-9)
        assertEquals(3.2, SkyProjectionEngine.shadowLengthScale(1.0), 1e-9)
        // Alpha grows with altitude (faint dawn -> crisp midday).
        assertTrue(SkyProjectionEngine.shadowAlpha(45.0) > SkyProjectionEngine.shadowAlpha(3.0))
        assertTrue(SkyProjectionEngine.shadowAlpha(3.0) > 0f)
    }

    // ---- Camera basis handedness (owner 0.7.7): azimuth clockwise
    // N->E->S->W in every pose; South centred => East screen-left.

    private fun dot3(a: SkyProjectionEngine.Vec3, b: SkyProjectionEngine.Vec3): Double =
        a.x * b.x + a.y * b.y + a.z * b.z

    @Test
    fun yawPitchBasisNorthUpEastRight() {
        val (right, up, fwd) = SkyProjectionEngine.yawPitchBasis(0.0, 0.0)
        assertEquals(1.0, right.x, 1e-9) // East (+X)
        assertEquals(0.0, right.y, 1e-9)
        assertEquals(0.0, right.z, 1e-9)
        assertEquals(1.0, up.y, 1e-9) // Zenith
        assertEquals(1.0, fwd.z, 1e-9) // North
        val east = SkyProjectionEngine.domeUnit(0.0, 90.0)
        assertTrue(dot3(east, right) > 0.9) // East on the right
    }

    @Test
    fun yawPitchBasisFacingSouthEastLeft() {
        val (right, _, fwd) = SkyProjectionEngine.yawPitchBasis(-Math.PI, 0.0)
        assertTrue(fwd.z < -0.999) // forward = South
        val east = SkyProjectionEngine.domeUnit(0.0, 90.0)
        val west = SkyProjectionEngine.domeUnit(0.0, 270.0)
        assertTrue(dot3(east, right) < -0.9) // East on the LEFT
        assertTrue(dot3(west, right) > 0.9) // West on the right
    }

    @Test
    fun deviceBasisUprightFacingNorth() {
        // Upright phone facing North: up = device +Y, north = device -Z.
        val (right, up, fwd) = SkyProjectionEngine.basisFromDeviceVectors(
            SkyProjectionEngine.Vec3(0.0, 1.0, 0.0),
            SkyProjectionEngine.Vec3(0.0, 0.0, -1.0)
        )
        assertEquals(1.0, right.x, 1e-9) // East
        assertEquals(0.0, right.z, 1e-9)
        assertEquals(1.0, up.y, 1e-9) // Zenith
        assertEquals(1.0, fwd.z, 1e-9) // North
        assertEquals(0.0, fwd.x, 1e-9)
    }

    @Test
    fun deviceBasisUprightFacingSouthEastLeft() {
        // Upright phone facing South: north = device +Z.
        val (right, up, fwd) = SkyProjectionEngine.basisFromDeviceVectors(
            SkyProjectionEngine.Vec3(0.0, 1.0, 0.0),
            SkyProjectionEngine.Vec3(0.0, 0.0, 1.0)
        )
        assertEquals(-1.0, right.x, 1e-9) // right hand points West
        assertEquals(1.0, up.y, 1e-9)
        assertEquals(-1.0, fwd.z, 1e-9) // forward = South
        val east = SkyProjectionEngine.domeUnit(0.0, 90.0)
        assertTrue(dot3(east, right) < -0.9) // East screen-left
    }

    @Test
    fun deviceBasisFlatTopEdgeNorthIsMapLike() {
        // Phone flat, screen up, top edge North: up = device +Z,
        // north = device +Y. Screen-up = North, screen-right = East,
        // forward = Down at the ground disc (map handedness).
        val (right, up, fwd) = SkyProjectionEngine.basisFromDeviceVectors(
            SkyProjectionEngine.Vec3(0.0, 0.0, 1.0),
            SkyProjectionEngine.Vec3(0.0, 1.0, 0.0)
        )
        assertEquals(1.0, right.x, 1e-9) // East on the right
        assertEquals(1.0, up.z, 1e-9) // North at the top
        assertEquals(-1.0, fwd.y, 1e-9) // looking down at the disc
        val east = SkyProjectionEngine.domeUnit(0.0, 90.0)
        val north = SkyProjectionEngine.domeUnit(0.0, 0.0)
        assertTrue(dot3(east, right) > 0.9)
        assertTrue(dot3(north, up) > 0.9)
    }

    @Test
    fun deviceBasisFlatTopEdgeSouthEastLeft() {
        // Phone flat, top edge South (user turned around).
        val (right, up, fwd) = SkyProjectionEngine.basisFromDeviceVectors(
            SkyProjectionEngine.Vec3(0.0, 0.0, 1.0),
            SkyProjectionEngine.Vec3(0.0, -1.0, 0.0)
        )
        assertEquals(-1.0, right.x, 1e-9) // West on the right
        assertEquals(-1.0, up.z, 1e-9) // South at the top
        assertEquals(-1.0, fwd.y, 1e-9)
        val east = SkyProjectionEngine.domeUnit(0.0, 90.0)
        assertTrue(dot3(east, right) < -0.9) // East on the LEFT
    }

    // ---- Compass azimuth filter (owner 0.8.5): adaptive circular
    // low-pass — 1.2 deg hold deadband, alpha scaled with turn
    // speed, full 360 deg rotation never clamped or frozen.
    // Assertions calibrated by simulating the exact formula:
    // still phone holds exactly; 40-step convergence rests inside
    // the 1.2 deg deadband (error ~1.1); 3 deg/sample full-circle
    // turn tracks with max lag ~5.6 deg, monotonic unwrapped.

    @Test
    fun shortestDeltaWrapsCorrectly() {
        assertEquals(20.0, SkyProjectionEngine.shortestDeltaDeg(10.0, 350.0), 1e-9)
        assertEquals(-20.0, SkyProjectionEngine.shortestDeltaDeg(350.0, 10.0), 1e-9)
        assertEquals(10.0, SkyProjectionEngine.shortestDeltaDeg(5.0, 355.0), 1e-9)
        assertEquals(0.0, SkyProjectionEngine.shortestDeltaDeg(42.0, 42.0), 1e-9)
        assertEquals(180.0, abs(SkyProjectionEngine.shortestDeltaDeg(180.0, 0.0)), 1e-9)
    }

    @Test
    fun compassFilterDeadbandHoldsStillPhone() {
        val f = SkyProjectionEngine.CompassAzimuthFilter()
        repeat(5) { f.update(100f) }
        // Micro-jitter within +-1 deg: deadband 1.2 -> exact hold.
        var out = 100f
        repeat(10) { out = f.update(100f + (it % 3) - 1f) }
        assertEquals(100f, out, 1e-6f)
    }

    @Test
    fun compassFilterSlowThenFastAlpha() {
        val f = SkyProjectionEngine.CompassAzimuthFilter()
        repeat(5) { f.update(100f) }
        // Small turn (diff 5 -> alpha ~(5-1.2)/15 = 0.253): moves
        // immediately, no buffering delay.
        var out = f.update(105f)
        assertTrue("first step moves: $out", out > 100.5f)
        // Sustained small turn converges close to 105 and rests
        // inside the 1.2 deg deadband.
        repeat(10) { out = f.update(105f) }
        assertTrue("slow approach: $out", out > 102f && out < 105f)
        // Sustained large turn: fast alpha converges into the
        // 1.2 deg deadband (simulated resting error ~1.14).
        repeat(40) { out = f.update(200f) }
        assertTrue("fast convergence: $out", out > 190f && abs(SkyProjectionEngine.shortestDeltaDeg(200.0, out.toDouble())) < 1.2)
    }

    @Test
    fun compassFilterWrapsAroundNorth() {
        val f = SkyProjectionEngine.CompassAzimuthFilter()
        repeat(5) { f.update(359f) }
        var out = 359f
        repeat(40) { out = f.update(1f) }
        // Approaches 1.0 across north (short way, never the long
        // way round) and rests inside the 1.2 deg deadband.
        assertTrue(
            "wrapped to ~1: $out",
            out > 358f && SkyProjectionEngine.shortestDeltaDeg(1.0, out.toDouble()) in 0.0..1.2
        )
    }

    @Test
    fun compassFilterRecoversFromSingleSpike() {
        val f = SkyProjectionEngine.CompassAzimuthFilter()
        repeat(5) { f.update(100f) }
        var peak = 100f
        peak = maxOf(peak, f.update(200f))
        repeat(30) { peak = maxOf(peak, f.update(100f)) }
        val settled = f.update(100f)
        // Spike response bounded (alpha 0.35 on a 100 deg jump
        // moves ~35 deg) and the return path settles back inside
        // the 1.2 deg deadband.
        assertTrue("spike bounded: peak=$peak", SkyProjectionEngine.shortestDeltaDeg(peak.toDouble(), 100.0) < 40.0)
        assertTrue("recovered: $settled", abs(SkyProjectionEngine.shortestDeltaDeg(100.0, settled.toDouble())) < 1.2)
    }

    @Test
    fun compassFilterFull360RotationTracksSmoothly() {
        // Continuous 0 -> 90 -> 180 -> 270 -> 360 turn, 3 deg per
        // sample (one full revolution). Owner requirement: never
        // clamped, frozen, or locked; tracks all the way around
        // and back to north with small bounded lag, monotonically.
        val f = SkyProjectionEngine.CompassAzimuthFilter()
        val outs = ArrayList<Float>()
        var raw = 0
        while (raw < 360) {
            outs.add(f.update(raw.toFloat()))
            raw += 3
        }
        outs.add(f.update(0f))
        var maxErr = 0.0
        var prevUnwrapped = outs[0].toDouble()
        var unwrapped = prevUnwrapped
        for (i in outs.indices) {
            val r = if (i < outs.size - 1) (i * 3) % 360 else 0
            maxErr = maxOf(maxErr, abs(SkyProjectionEngine.shortestDeltaDeg(r.toDouble(), outs[i].toDouble())))
        }
        for (i in 1 until outs.size) {
            val d = SkyProjectionEngine.shortestDeltaDeg(outs[i].toDouble(), outs[i - 1].toDouble())
            assertTrue("monotonic turn step $i: $d", d >= -1e-9)
            unwrapped += d
        }
        // Simulated: max lag ~5.6 deg, total travel ~354 deg.
        assertTrue("bounded lag: maxErr=$maxErr", maxErr < 7.0)
        assertTrue("nearly full circle: travel=${unwrapped - prevUnwrapped}", unwrapped - prevUnwrapped > 340.0)
    }

    @Test
    fun flatSourceHysteresis() {
        assertFalse(SkyProjectionEngine.isFlatForAzimuth(60.0, false))
        assertTrue(SkyProjectionEngine.isFlatForAzimuth(40.0, false))
        assertFalse(SkyProjectionEngine.isFlatForAzimuth(50.0, false))
        assertTrue(SkyProjectionEngine.isFlatForAzimuth(50.0, true))
        assertFalse(SkyProjectionEngine.isFlatForAzimuth(56.0, true))
        assertTrue(SkyProjectionEngine.isFlatForAzimuth(44.0, true))
    }
}
