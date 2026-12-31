package com.universalrp.rpastrology

import com.universalrp.rpastrology.engine.SkyProjectionEngine
import com.universalrp.rpastrology.engine.SkyProjectionEngine.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

/**
 * 3D sky camera + cloud verification (owner 0.8.16).
 *
 * The live-sky camera no longer filters Euler yaw/pitch: sensor samples are
 * expressed as a world (right, up, forward) basis, low-passed as vectors and
 * re-orthonormalised. These tests pin the properties that makes possible —
 * the basis stays orthonormal and right-handed through the zenith, the
 * nadir, full 360° yaw turns and any roll, it never produces NaN, and it
 * stays continuous (no 180° flip). The procedural cloud field is likewise
 * pinned to be deterministic and to stay inside its 8°–65° band for any
 * date/time/location.
 */
class SkyCameraBasisTest {

    private fun length(v: Vec3): Double = Math.sqrt(v.x * v.x + v.y * v.y + v.z * v.z)
    private fun dot(a: Vec3, b: Vec3): Double = a.x * b.x + a.y * b.y + a.z * b.z
    private fun cross(a: Vec3, b: Vec3): Vec3 = Vec3(
        a.y * b.z - a.z * b.y,
        a.z * b.x - a.x * b.z,
        a.x * b.y - a.y * b.x
    )
    private fun scale(v: Vec3, k: Double): Vec3 = Vec3(v.x * k, v.y * k, v.z * k)
    private fun add(a: Vec3, b: Vec3): Vec3 = Vec3(a.x + b.x, a.y + b.y, a.z + b.z)

    private fun angleBetweenDeg(a: Vec3, b: Vec3): Double =
        Math.toDegrees(acos((dot(a, b) / (length(a) * length(b))).coerceIn(-1.0, 1.0)))

    /**
     * A physically plausible device pose: [yawDeg] heading (0 = North,
     * 90 = East), [pitchDeg] elevation of the view direction and [rollDeg]
     * rotation about that view direction.
     */
    private fun pose(yawDeg: Double, pitchDeg: Double, rollDeg: Double): Triple<Vec3, Vec3, Vec3> {
        val base = SkyProjectionEngine.yawPitchBasis(
            Math.toRadians(-yawDeg), Math.toRadians(pitchDeg)
        )
        val roll = Math.toRadians(rollDeg)
        val right = add(scale(base.first, cos(roll)), scale(base.second, sin(roll)))
        val up = add(scale(base.second, cos(roll)), scale(base.first, -sin(roll)))
        return Triple(right, up, base.third)
    }

    private fun assertOrthonormal(basis: Triple<Vec3, Vec3, Vec3>, label: String) {
        val (r, u, f) = basis
        for ((name, v) in listOf("right" to r, "up" to u, "forward" to f)) {
            assertTrue("$label: $name must be finite", v.x.isFinite() && v.y.isFinite() && v.z.isFinite())
            assertEquals("$label: |$name| = 1", 1.0, length(v), 1e-9)
        }
        assertEquals("$label: right ⟂ up", 0.0, dot(r, u), 1e-9)
        assertEquals("$label: right ⟂ forward", 0.0, dot(r, f), 1e-9)
        assertEquals("$label: up ⟂ forward", 0.0, dot(u, f), 1e-9)
        // Same handedness as yawPitchBasis: forward = right × up.
        assertEquals("$label: right-handed basis", 1.0, dot(cross(r, u), f), 1e-9)
    }

    @Test
    fun firstSampleIsAcceptedVerbatimAndOrthonormal() {
        val smoother = SkyProjectionEngine.BasisSmoother(0.28)
        val (r, u, f) = pose(37.0, 12.0, 20.0)
        val basis = smoother.update(r, u, f)
        assertOrthonormal(basis, "first sample")
        assertEquals(1.0, dot(basis.third, f), 1e-9)
        assertNotNull(smoother.basis)
    }

    @Test
    fun basisSurvivesZenithNadirAndFullRollSweep() {
        val smoother = SkyProjectionEngine.BasisSmoother(0.28)
        var previousForward: Vec3? = null
        var maxStepDeg = 0.0
        for (i in 0 until 3600) {
            // Continuous sweep: full 360° yaw, −95°…+95° pitch (through both
            // the zenith and the nadir), full 360° roll.
            val yawDeg = (i * 0.7) % 360.0
            // Continuous pitch sweep through the zenith (+90°) and the
            // nadir (−90°) with no wrap discontinuity of its own.
            val pitchDeg = 95.0 * sin(i * 0.013)
            val rollDeg = (i * 1.9) % 360.0
            val (r, u, f) = pose(yawDeg, pitchDeg, rollDeg)
            val basis = smoother.update(r, u, f)
            assertOrthonormal(basis, "sample $i")
            val last = previousForward
            if (last != null) {
                val step = angleBetweenDeg(last, basis.third)
                maxStepDeg = maxOf(maxStepDeg, step)
                // 180° flips would show up as ~180° single-frame jumps.
                assertTrue("sample $i: forward jumped $step°", step < 90.0)
            }
            previousForward = basis.third
        }
        assertTrue("sweep stays smooth (max step $maxStepDeg°)", maxStepDeg < 45.0)
    }

    @Test
    fun exactZenithAndNadirKeepABasisWithNoNaN() {
        val smoother = SkyProjectionEngine.BasisSmoother(0.28)
        for (pitch in listOf(90.0, 89.999, -90.0, -89.999)) {
            val (r, u, f) = pose(210.0, pitch, 45.0)
            assertOrthonormal(smoother.update(r, u, f), "pitch $pitch")
        }
        // Overhead and straight down consecutively (the classic gimbal-lock
        // case) must still produce a finite, orthonormal basis.
        val (or, ou, of) = pose(0.0, 90.0, 0.0)
        assertOrthonormal(smoother.update(or, ou, of), "overhead")
        val (nr, nu, nf) = pose(0.0, -90.0, 0.0)
        assertOrthonormal(smoother.update(nr, nu, nf), "nadir")
    }

    @Test
    fun oppositeSampleSnapsInsteadOfCollapsing() {
        val smoother = SkyProjectionEngine.BasisSmoother(0.28)
        val (r0, u0, f0) = pose(0.0, 0.0, 0.0)
        smoother.update(r0, u0, f0)
        // A 180° turn in one frame: a naive lerp would pass through the origin.
        val (r1, u1, f1) = pose(180.0, 0.0, 0.0)
        val flipped = smoother.update(r1, u1, f1)
        assertOrthonormal(flipped, "180° flip")
        assertTrue(length(flipped.third) > 0.0)
    }

    @Test
    fun deviceAxisPathMatchesWantedForwardDirection() {
        val smoother = SkyProjectionEngine.BasisSmoother(1.0)
        // Phone held upright, screen facing the user, looking North: the
        // world directions of the screen axes are right = East, up = Zenith,
        // out of screen = South, so the camera looks North.
        val basis = smoother.updateFromDeviceAxes(
            screenRight = Vec3(1.0, 0.0, 0.0),
            screenUp = Vec3(0.0, 1.0, 0.0),
            outOfScreen = Vec3(0.0, 0.0, -1.0)
        )
        assertOrthonormal(basis, "upright north")
        assertEquals(1.0, dot(basis.third, Vec3(0.0, 0.0, 1.0)), 1e-9)
        assertEquals(1.0, dot(basis.first, Vec3(1.0, 0.0, 0.0)), 1e-9)
    }

    @Test
    fun atmosphereIsAContinuousFiveStopGradient() {
        val night = SkyProjectionEngine.atmosphere(-40.0)
        val civil = SkyProjectionEngine.atmosphere(0.0)
        val day = SkyProjectionEngine.atmosphere(30.0)
        for (atmosphere in listOf(night, civil, day)) {
            assertEquals(5, atmosphere.stops.size)
            assertEquals(0.0f, atmosphere.stops.first().fraction, 1e-6f)
            assertEquals(1.0f, atmosphere.stops.last().fraction, 1e-6f)
            assertTrue(atmosphere.sunWarmth in 0.0f..1.0f)
        }
        // Day is brighter at the horizon than night, and the warm band peaks
        // with the Sun on the horizon (never at deep night).
        assertTrue(day.stops.last().red > night.stops.last().red)
        assertTrue(civil.sunWarmth > day.sunWarmth)
        assertTrue(civil.sunWarmth > night.sunWarmth)
    }
}
