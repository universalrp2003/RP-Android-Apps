package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.PlanetPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * KP 4-Step Theory (owner 0.8.15, Gate 1): primary vs. secondary
 * significators, empty owned houses, the "untenanted / own star"
 * licence, and the 3.33° conjunction agency.
 *
 * The fixture is the host-verified Ramesh Prathap chart already used by
 * KpBrainEngineTest / Phase2EngineTest, so the step lords here are the
 * ones the rest of the app prints.
 */
class FourStepEngineTest {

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

    private val fixtureCusps = listOf(
        208.92875279, 237.79889397, 267.00086411, 297.74191070, 329.74255893, 0.72331317,
        28.92875279, 57.79889397, 87.00086411, 117.74191070, 149.74255893, 180.72331317
    )

    private fun fixtureChart(): ChartResult {
        val bodies = listOf(
            Triple(Graha.SUN, 116.93049141, 0.95992032),
            Triple(Graha.MOON, 268.00334273, 12.63839015),
            Triple(Graha.MARS, 83.73329084, 0.65353884),
            Triple(Graha.MERCURY, 120.16030491, 1.99064244),
            Triple(Graha.JUPITER, 164.66555992, 0.17594355),
            Triple(Graha.VENUS, 150.18942157, 1.19617934),
            Triple(Graha.SATURN, 163.17406784, 0.09726939),
            Triple(Graha.RAHU, 97.12655220, -0.05293902)
        )
        val planets = bodies.map { (g, l, s) -> position(g, l, s) }.toMutableList()
        val rahu = planets.first { it.graha == Graha.RAHU }
        planets.add(position(Graha.KETU, (rahu.siderealLon + 180.0) % 360.0, rahu.speedLonDegPerDay))
        val (balanceLord, balanceDays) =
            Vimshottari.balanceAtBirth(planets.first { it.graha == Graha.MOON }.siderealLon)
        return ChartResult(
            input = BirthInput(
                name = "Ramesh",
                localDateTime = LocalDateTime.of(1981, 8, 13, 12, 26, 30),
                zoneId = ZoneId.of("Asia/Kolkata"),
                latitudeDeg = 10.716667,
                longitudeDeg = 77.883333
            ),
            jdUt = 0.0,
            ayanamsaDeg = 23.76657693,
            planets = planets,
            ascendantSidereal = fixtureCusps[0],
            cuspsSidereal = fixtureCusps,
            dashaBalanceLord = balanceLord,
            dashaBalanceDays = balanceDays
        )
    }

    /** Same chart with individual grahas moved (the speed is kept). */
    private fun withPlanets(chart: ChartResult, vararg moves: Pair<Graha, Double>): ChartResult {
        val byGraha = moves.toMap()
        return chart.copy(
            planets = chart.planets.map { pos ->
                val lon = byGraha[pos.graha] ?: return@map pos
                position(pos.graha, lon, pos.speedLonDegPerDay)
            }
        )
    }

    private fun occupants(chart: ChartResult): Map<Int, List<Graha>> {
        val map = LinkedHashMap<Int, MutableList<Graha>>()
        for (graha in KpAspectEngine.GRAHAS) {
            val pos = chart.planets.firstOrNull { it.graha == graha } ?: continue
            val house = KpSignificatorEngine.cuspHouseOf(chart, pos.siderealLon)
            map.getOrPut(house) { mutableListOf() }.add(graha)
        }
        return map
    }

    @Test
    fun everyGrahaHasFourOrderedSteps() {
        val chart = fixtureChart()
        val profiles = FourStepEngine.profiles(chart)
        assertEquals(KpAspectEngine.GRAHAS.size, profiles.size)
        for (profile in profiles) {
            assertEquals("${profile.planet} step count", 4, profile.stepBreakdown.size)
            assertEquals(
                "step lords of ${profile.planet}",
                FourStepEngine.stepLords(chart, profile.planet),
                profile.stepBreakdown.map { it.first }
            )
            // Step 2 is the star lord, step 3 the sub lord, step 4 the
            // star lord of the sub lord — never a different graha.
            val pos = chart.planet(profile.planet)
            assertEquals(pos.starLord, profile.stepBreakdown[1].first)
            assertEquals(pos.subLord, profile.stepBreakdown[2].first)
            assertEquals(chart.planet(pos.subLord).starLord, profile.stepBreakdown[3].first)
            // Primary and secondary never overlap.
            assertTrue(
                "${profile.planet} overlap",
                profile.primaryHouses.intersect(profile.secondaryHouses).isEmpty()
            )
        }
    }

    @Test
    fun ownedEmptyHousesAreAlwaysPrimary() {
        val chart = fixtureChart()
        val occupants = occupants(chart)
        for (profile in FourStepEngine.profiles(chart)) {
            for (house in FourStepEngine.ownedHouses(chart, profile.planet)) {
                if (occupants[house].isNullOrEmpty()) {
                    assertTrue(
                        "empty owned house $house of ${profile.planet}",
                        house in profile.primaryHouses
                    )
                }
            }
        }
        // Ramesh: houses 1 and 12 are empty and owned by Venus.
        val venus = FourStepEngine.profileOf(chart, Graha.VENUS)
        assertTrue(1 in venus.primaryHouses)
        assertTrue(12 in venus.primaryHouses)
        // House 8 is owned by Venus but occupied by Mars -> secondary.
        assertFalse(8 in venus.primaryHouses)
    }

    @Test
    fun starLordStepsAreAutomaticallyPrimaryForTheirOccupiedHouse() {
        val chart = fixtureChart()
        for (profile in FourStepEngine.profiles(chart)) {
            for (stepIndex in listOf(1, 3)) { // steps 2 and 4
                val lord = profile.stepBreakdown[stepIndex].first
                val lordPos = chart.planet(lord)
                val lordHouse = KpSignificatorEngine.cuspHouseOf(chart, lordPos.siderealLon)
                assertTrue(
                    "${profile.planet} step ${stepIndex + 1} lord $lord must be primary in its own bhava $lordHouse",
                    lordHouse in profile.primaryHouses
                )
            }
        }
    }

    @Test
    fun tenantedPlanetYieldsItsOccupiedHouseToSecondary() {
        val base = fixtureChart()
        // The Moon is in the Sun's star and Jupiter + Saturn occupy the
        // Moon's star, so the Moon is tenanted: its occupied bhava (3) is
        // secondary, never primary.
        assertTrue(chartSaysMoonIsTenanted(base))
        val before = FourStepEngine.profileOf(base, Graha.MOON)
        assertFalse(3 in before.primaryHouses)
        assertTrue(3 in before.secondaryHouses)

        // Move both tenants out of the Moon's star: the Moon becomes
        // untenanted and its occupied bhava becomes primary.
        val moved = withPlanets(base, Graha.JUPITER to 10.0, Graha.SATURN to 20.0)
        assertFalse(chartSaysMoonIsTenanted(moved))
        val after = FourStepEngine.profileOf(moved, Graha.MOON)
        assertTrue(3 in after.primaryHouses)
    }

    private fun chartSaysMoonIsTenanted(chart: ChartResult): Boolean =
        chart.planets.any { it.graha != Graha.MOON && it.starLord == Graha.MOON }

    @Test
    fun planetInItsOwnStarIsPrimaryEvenWhenTenanted() {
        // Moon at 285° is in star 21 (Uttara Ashadha), whose lord is the
        // Moon itself; Jupiter at 286° keeps the Moon tenanted, so only
        // the "own star" licence can make bhava 3 primary.
        val chart = withPlanets(fixtureChart(), Graha.MOON to 285.0, Graha.JUPITER to 286.0)
        assertEquals(Graha.MOON, chart.planet(Graha.MOON).starLord)
        assertTrue(chartSaysMoonIsTenanted(chart))
        val profile = FourStepEngine.profileOf(chart, Graha.MOON)
        assertEquals(3, KpSignificatorEngine.cuspHouseOf(chart, 285.0))
        assertTrue("own star must make bhava 3 primary", 3 in profile.primaryHouses)
    }

    @Test
    fun conjunctionWithin333DegreesAddsAgencyHouses() {
        val base = fixtureChart()
        // Venus 150.19° is ~13° from Saturn: no agency.
        val far = FourStepEngine.profileOf(base, Graha.VENUS)
        assertFalse(4 in far.secondaryHouses)
        assertFalse(5 in far.secondaryHouses)

        // Venus at 164.5° sits 1.49° from Jupiter (164.67°) and 1.33° from
        // Saturn (163.17°) — both within 3.33° — so Saturn's owned houses
        // 4 and 5 join Venus's secondary signification.
        val near = withPlanets(base, Graha.VENUS to 164.5)
        val profile = FourStepEngine.profileOf(near, Graha.VENUS)
        assertTrue(4 in profile.secondaryHouses)
        assertTrue(5 in profile.secondaryHouses)

        // 167.5° is 2.84° from Jupiter (in orb) but 4.33° from Saturn (out):
        // only Jupiter's owned house 3 is added.
        val edge = withPlanets(base, Graha.VENUS to 167.5)
        val edgeProfile = FourStepEngine.profileOf(edge, Graha.VENUS)
        assertTrue(3 in edgeProfile.allHouses)
        assertFalse(4 in edgeProfile.secondaryHouses)
        assertFalse(5 in edgeProfile.secondaryHouses)
    }

    @Test
    fun angularDistanceWrapsAcrossZero() {
        assertEquals(20.0, AstroMath.angularDistance(350.0, 10.0), 1e-9)
        assertEquals(3.33, AstroMath.angularDistance(10.0, 13.33), 1e-9)
        assertEquals(0.0, AstroMath.angularDistance(45.0, 45.0), 1e-9)
    }

    @Test
    fun cuspPromiseWeightsPrimaryHousesHigher() {
        val chart = fixtureChart()
        // 1st cusp (today_forecast): the chain promises the favorable set.
        assertTrue(
            FourStepEngine.evaluateCuspPromise(chart, 1, setOf(1, 3, 6, 10, 11), setOf(8, 12))
        )
        // 7th cusp (marriage): the chain does not promise 2/7/11 over 1/6/10.
        assertFalse(
            FourStepEngine.evaluateCuspPromise(chart, 7, setOf(2, 7, 11), setOf(1, 6, 10))
        )
        // Out of range cusps are refused, never guessed.
        assertFalse(FourStepEngine.evaluateCuspPromise(chart, 0, setOf(1), emptySet()))
        assertFalse(FourStepEngine.evaluateCuspPromise(chart, 13, setOf(1), emptySet()))
    }

    @Test
    fun primarySignificatorsAreExposedPerHouse() {
        val chart = fixtureChart()
        assertTrue(Graha.VENUS in FourStepEngine.primarySignificatorsOf(chart, 1))
        assertTrue(Graha.VENUS in FourStepEngine.primarySignificatorsOf(chart, 12))
        assertTrue(FourStepEngine.significationHouses(chart, Graha.VENUS).contains(8))
        // Bilingual summary never leaves a blank slot.
        val summary = FourStepEngine.summary(FourStepEngine.profileOf(chart, Graha.MOON), false)
        assertTrue(summary.contains("Moon"))
        assertTrue(FourStepEngine.summary(FourStepEngine.profileOf(chart, Graha.MOON), true).contains("சந்திரன்"))
    }
}
