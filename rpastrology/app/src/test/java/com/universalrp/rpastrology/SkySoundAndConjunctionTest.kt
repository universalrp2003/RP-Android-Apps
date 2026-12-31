package com.universalrp.rpastrology

import com.universalrp.rpastrology.engine.SkyProjectionEngine
import com.universalrp.rpastrology.engine.SkyProjectionEngine.SkyPlanet
import com.universalrp.rpastrology.engine.SkyProjectionEngine.SkyState
import com.universalrp.rpastrology.engine.SkyProjectionEngine.Vec3
import com.universalrp.rpastrology.engine.SkySoundSynth
import com.universalrp.rpastrology.kp.Graha
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Owner 0.8.20: conjunctions, eclipse proximity, and the procedural soundscape. */
class SkySoundAndConjunctionTest {

    private fun planet(graha: Graha, lon: Double, alt: Double = 20.0) = SkyPlanet(
        graha = graha,
        siderealLonDeg = ((lon % 360.0) + 360.0) % 360.0,
        tropicalLonDeg = lon,
        eclipticLatDeg = 0.0,
        speedDegPerDay = 1.0,
        retrograde = false,
        combust = false,
        altitudeDeg = alt,
        azimuthDeg = 0.0,
        dome = Vec3(0.0, 0.0, 1.0)
    )

    // ---------- Conjunctions ----------

    @Test
    fun conjunctionWithinFiveDegreesIsDetected() {
        val hits = SkyProjectionEngine.conjunctions(
            listOf(planet(Graha.MERCURY, 100.0), planet(Graha.SUN, 103.2))
        )
        assertEquals(1, hits.size)
        assertEquals(Graha.MERCURY, hits[0].first)
        assertEquals(Graha.SUN, hits[0].second)
        assertEquals(3.2, hits[0].third, 1e-9)
    }

    @Test
    fun conjunctionOutsideOrbIsIgnored() {
        val hits = SkyProjectionEngine.conjunctions(
            listOf(planet(Graha.MERCURY, 100.0), planet(Graha.SUN, 106.0))
        )
        assertTrue(hits.isEmpty())
    }

    @Test
    fun conjunctionHandlesWrapAroundAt359And1() {
        val hits = SkyProjectionEngine.conjunctions(
            listOf(planet(Graha.VENUS, 359.0), planet(Graha.MARS, 1.0))
        )
        assertEquals(1, hits.size)
        assertEquals(2.0, hits[0].third, 1e-9)
    }

    @Test
    fun rahuKetuAreNeverReportedAsConjunct() {
        // Rahu and Ketu sit 180° apart, but even a forced near-overlap is excluded.
        val hits = SkyProjectionEngine.conjunctions(
            listOf(planet(Graha.RAHU, 50.0), planet(Graha.KETU, 50.5))
        )
        assertTrue(hits.isEmpty())
    }

    @Test
    fun conjunctionsAreSortedTightestFirst() {
        val hits = SkyProjectionEngine.conjunctions(
            listOf(
                planet(Graha.SUN, 10.0),
                planet(Graha.MOON, 14.0),
                planet(Graha.MARS, 11.0)
            )
        )
        assertEquals(listOf(1.0, 3.0, 4.0), hits.map { it.third }.map { Math.round(it * 10) / 10.0 })
    }

    // ---------- Eclipse proximity ----------

    @Test
    fun sunNearRahuWithinTwelveDegreesIsFlagged() {
        val planets = listOf(planet(Graha.SUN, 200.0), planet(Graha.RAHU, 208.0), planet(Graha.KETU, 28.0))
        val text = SkyProjectionEngine.eclipseProximity(planets)
        assertNotNull(text)
        assertTrue(text!!.contains("Sun") && text.contains("Rahu") && text.contains("8.0°"))
    }

    @Test
    fun moonNearKetuAcrossWrapIsFlagged() {
        val planets = listOf(planet(Graha.MOON, 1.0), planet(Graha.KETU, 355.0))
        val hit = SkyProjectionEngine.eclipseHit(planets)
        assertNotNull(hit)
        assertEquals(Graha.MOON, hit!!.first)
        assertEquals(Graha.KETU, hit.second)
        assertEquals(6.0, hit.third, 1e-9)
    }

    @Test
    fun eclipseProximityIsNullOutsideTwelveDegrees() {
        val planets = listOf(planet(Graha.SUN, 200.0), planet(Graha.RAHU, 213.0))
        assertNull(SkyProjectionEngine.eclipseProximity(planets))
        assertNull(SkyProjectionEngine.eclipseHit(planets))
    }

    @Test
    fun planetsNotLuminariesDoNotTriggerEclipse() {
        // Mars on Rahu is not an eclipse per this rule: only Sun and Moon count.
        val planets = listOf(planet(Graha.MARS, 100.0), planet(Graha.RAHU, 100.0))
        assertNull(SkyProjectionEngine.eclipseProximity(planets))
    }

    // ---------- Procedural soundscape ----------

    @Test
    fun ambientPcmIsFiniteAndBoundedForEveryStateAndChunk() {
        for (state in SkyState.values()) {
            // Sample several chunks, including the chunk boundary, to catch drift.
            for (chunk in 0 until 4) {
                val base = chunk.toLong() * SkySoundSynth.CHUNK_FRAMES
                val frames = FloatArray(SkySoundSynth.CHUNK_FRAMES) { i ->
                    SkySoundSynth.ambientSample(state, base + i)
                }
                assertTrue("non-finite sample in $state", frames.all { it.isFinite() })
                assertTrue("out of range in $state", frames.all { it in -1f..1f })
                val pcm = SkySoundSynth.toPcm(frames)
                assertEquals(SkySoundSynth.CHUNK_FRAMES, pcm.size)
                assertTrue("PCM not bounded in $state", pcm.all { it >= -Short.MAX_VALUE && it <= Short.MAX_VALUE })
            }
        }
    }

    @Test
    fun ambientLayersAreAudibleButNotLoud() {
        for (state in SkyState.values()) {
            val peak = (0 until SkySoundSynth.SAMPLE_RATE).maxOf { kotlin.math.abs(SkySoundSynth.ambientSample(state, it.toLong())) }
            assertTrue("$state should not be silent", peak > 0.01f)
            assertTrue("$state should stay below full scale", peak < 0.9f)
        }
    }

    @Test
    fun chimeIsFiniteBoundedAndDecaysForEveryGrahaAndLagna() {
        val targets: List<Graha?> = listOf(null) + Graha.values().toList()
        for (target in targets) {
            val freq = SkySoundSynth.chimeFrequencyHz(target)
            assertTrue("frequency for $target", freq.isFinite() && freq > 0.0)
            val wave = SkySoundSynth.chimeWave(target)
            assertEquals((SkySoundSynth.SAMPLE_RATE * SkySoundSynth.CHIME_SECONDS).toInt(), wave.size)
            assertTrue("chime non-finite for $target", wave.all { it.isFinite() })
            assertTrue("chime out of range for $target", wave.all { it in -1f..1f })
            val head = wave.take(200).maxOf { kotlin.math.abs(it) }
            val tail = wave.takeLast(200).maxOf { kotlin.math.abs(it) }
            assertTrue("chime should decay for $target", tail < head * 0.2f)
        }
    }

    @Test
    fun quickJumpChimesAreDistinctPitches() {
        val targets: List<Graha?> = listOf(
            null, Graha.SUN, Graha.MOON, Graha.MARS, Graha.MERCURY,
            Graha.JUPITER, Graha.VENUS, Graha.SATURN, Graha.RAHU, Graha.KETU
        )
        val freqs = targets.map { SkySoundSynth.chimeFrequencyHz(it) }
        assertEquals(freqs.size, freqs.distinct().size)
    }

    @Test
    fun humStartsAtZeroPhase() {
        // Every ambient layer is a sine (or noise scaled by a sine swell) at
        // t=0, so the night hum must start at exactly zero.
        assertEquals(0f, SkySoundSynth.ambientSample(SkyState.NIGHT, 0L), 1e-6f)
    }
}
