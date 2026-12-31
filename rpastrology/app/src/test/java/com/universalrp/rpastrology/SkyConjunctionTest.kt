package com.universalrp.rpastrology

import com.universalrp.rpastrology.engine.SkyProjectionEngine
import com.universalrp.rpastrology.engine.SkyProjectionEngine.SkyPlanet
import com.universalrp.rpastrology.engine.SkyProjectionEngine.Vec3
import com.universalrp.rpastrology.kp.Graha
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Conjunctions and eclipse proximity (owner 0.8.20; sky sound removed in 0.8.22). */
class SkyConjunctionTest {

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
}
