package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.PlanetPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Random
import kotlin.math.abs

/**
 * Multi-chart invariant suite (owner 0.8.21).
 *
 * 25 synthetic birth profiles are generated from a fixed seed. No ephemeris
 * is used, so every run is deterministic and offline. The suite checks
 * structural invariants that must hold for any chart, not expected values.
 */
class MultiChartSimulationTest {

    private fun position(graha: Graha, lon: Double, speed: Double): PlanetPosition {
        val star = Nakshatra.starIndexOf(lon)
        return PlanetPosition(
            graha = graha,
            siderealLon = lon,
            speedLonDegPerDay = speed,
            retrograde = speed < 0,
            signIndex = Nakshatra.signIndexOf(lon),
            starIndex = star,
            pada = Nakshatra.padaOf(lon),
            starLord = Nakshatra.lordOfStar(star),
            subLord = SubLordTable.subLordOf(lon).lord,
            subSubLord = SubLordTable.subSubLordOf(lon).lord,
            subSubSubLord = SubLordTable.subSubSubLordOf(lon).lord
        )
    }

    /** Builds one chart from a seeded random source; the same seed gives the same chart. */
    private fun syntheticChart(index: Int, rng: Random): ChartResult {
        val planets = ArrayList<PlanetPosition>()
        for (graha in Names.GRAHAS_9) {
            if (graha == Graha.KETU) continue
            val lon = rng.nextDouble() * 360.0
            val speed = if (graha == Graha.RAHU) -0.05 else 1.0
            planets.add(position(graha, lon, speed))
        }
        val rahuLon = planets.first { it.graha == Graha.RAHU }.siderealLon
        planets.add(position(Graha.KETU, (rahuLon + 180.0) % 360.0, -0.05))

        val ascendant = rng.nextDouble() * 360.0
        // Equal-house cusps: finite by construction, which is what the
        // invariant checks rely on.
        val cusps = (0 until 12).map { AstroMath.normalize360(ascendant + it * 30.0) }
        val moonLon = planets.first { it.graha == Graha.MOON }.siderealLon
        val (balanceLord, balanceDays) = Vimshottari.balanceAtBirth(moonLon)
        return ChartResult(
            input = BirthInput(
                name = "Profile-$index",
                localDateTime = LocalDateTime.of(1980, 1, 1, 6, 0).plusDays(index.toLong()),
                zoneId = ZoneId.of("Asia/Kolkata"),
                latitudeDeg = 8.0 + index * 0.5,
                longitudeDeg = 77.0 + index * 0.3
            ),
            jdUt = 0.0,
            ayanamsaDeg = 0.0,
            planets = planets,
            ascendantSidereal = ascendant,
            cuspsSidereal = cusps,
            dashaBalanceLord = balanceLord,
            dashaBalanceDays = balanceDays
        )
    }

    /** The fixed 25-profile set (seed 2108, the 0.8.21 release number). */
    private fun profiles(): List<ChartResult> {
        val rng = Random(2108L)
        return (0 until 25).map { syntheticChart(it, rng) }
    }

    @Test
    fun suiteBuildsExactlyTwentyFiveProfiles() {
        assertEquals(25, profiles().size)
    }

    @Test
    fun longitudesAndCuspsAreFiniteAndInRange() {
        profiles().forEach { chart ->
            chart.cuspsSidereal.forEach { cusp ->
                assertTrue(cusp.isFinite())
                assertTrue(cusp >= 0.0 && cusp < 360.0)
            }
            chart.planets.forEach { p ->
                assertTrue(p.siderealLon.isFinite())
                assertTrue(p.siderealLon >= 0.0 && p.siderealLon < 360.0)
                assertTrue(p.signIndex in 0..11)
                assertTrue(p.starIndex in 0..26)
                assertTrue(p.pada in 1..4)
            }
        }
    }

    @Test
    fun ketuIsAlwaysOppositeRahu() {
        profiles().forEach { chart ->
            val rahu = chart.planet(Graha.RAHU).siderealLon
            val ketu = chart.planet(Graha.KETU).siderealLon
            val diff = abs(AstroMath.angularDiffDeg(ketu, AstroMath.normalize360(rahu + 180.0)))
            assertTrue("Ketu not opposite Rahu: diff=$diff", diff < 1e-6)
        }
    }

    @Test
    fun nodeRepresentationIsWellFormed() {
        profiles().forEach { chart ->
            listOf(Graha.RAHU, Graha.KETU).forEach { node ->
                val other = if (node == Graha.RAHU) Graha.KETU else Graha.RAHU
                val pair = KpSignificatorEngine.nodesRepresent(chart)
                val rep = if (node == Graha.RAHU) pair.first else pair.second
                assertNotNull(rep.method)
                assertTrue("empty planets for $node", rep.planets.isNotEmpty())
                assertFalse("node represents itself", node in rep.planets)
                assertFalse("node represents other node", other in rep.planets)
                assertEquals(rep.planets.distinct(), rep.planets)
                assertTrue(rep.houses.all { it in 1..12 })

                // Owner 0.8.21: the nodal sign lord always joins the set.
                val signLord = Names.SIGN_LORDS[chart.planet(node).signIndex]
                if (signLord != node && signLord != other) {
                    assertTrue("sign lord missing for $node", signLord in rep.planets)
                }

                if (rep.method == KpSignificatorEngine.NodeMethod.CONJUNCTION) {
                    val nodeLon = chart.planet(node).siderealLon
                    val close = rep.planets.any {
                        abs(AstroMath.angularDiffDeg(chart.planet(it).siderealLon, nodeLon)) <= 8.0 ||
                            it == signLord || it == chart.planet(node).starLord
                    }
                    assertTrue("conjunction without a planet within 8°", close)
                }
            }
        }
    }

    @Test
    fun formattedSignPositionsNeverShowThirtyDegrees() {
        val boundaryValues = listOf(0.0, 29.9999999, 29.99999, 59.9999999, 359.99999999, 179.5)
        val pattern = Regex("^\\d{1,2}°\\d{2}'\\d{2}\"$")
        boundaryValues.forEach { lon ->
            val text = AstroMath.formatDegMinInSign(lon)
            assertTrue("bad format: $text", pattern.matches(text))
            assertFalse("sign boundary leaked: $text", text.startsWith("30°"))
        }
        profiles().forEach { chart ->
            chart.planets.forEach { p ->
                val text = AstroMath.formatDegMinInSign(p.siderealLon)
                assertTrue("bad format: $text", pattern.matches(text))
                assertTrue(text.substringBefore('°').toInt() < 30)
            }
        }
    }

    @Test
    fun boundaryPenaltyStaysInItsRange() {
        profiles().forEach { chart ->
            val report = BoundarySensitivityEngine.analyse(chart)
            assertTrue(report.penaltyPoints in 0..BoundarySensitivityEngine.MAX_PENALTY)
            assertTrue(report.sensitiveCusps.all { it in 1..12 })
        }
    }

    @Test
    fun dashaBalanceIsNonNegativeAndWithinMahadashaRange() {
        val maxDays = 120.0 * 365.256364
        profiles().forEach { chart ->
            assertTrue(chart.dashaBalanceDays >= 0.0)
            assertTrue(chart.dashaBalanceDays <= maxDays)
        }
    }

    @Test
    fun sameSeedGivesIdenticalProfilesAndRepresentations() {
        val first = profiles()
        val second = profiles()
        assertEquals(first.map { it.planets.map { p -> p.siderealLon } },
            second.map { it.planets.map { p -> p.siderealLon } })
        first.indices.forEach { i ->
            val a = KpSignificatorEngine.nodesRepresent(first[i])
            val b = KpSignificatorEngine.nodesRepresent(second[i])
            assertEquals(a.first.planets, b.first.planets)
            assertEquals(a.second.houses, b.second.houses)
        }
    }
}
