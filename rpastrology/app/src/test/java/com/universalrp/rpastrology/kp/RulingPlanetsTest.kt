package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.PlanetPosition
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class RulingPlanetsTest {

    private fun position(graha: Graha, lon: Double): PlanetPosition {
        val star = Nakshatra.starIndexOf(lon)
        return PlanetPosition(
            graha = graha,
            siderealLon = lon,
            speedLonDegPerDay = 1.0,
            retrograde = false,
            signIndex = Nakshatra.signIndexOf(lon),
            starIndex = star,
            pada = Nakshatra.padaOf(lon),
            starLord = Nakshatra.lordOfStar(star),
            subLord = SubLordTable.subLordOf(lon).lord,
            subSubLord = SubLordTable.subSubLordOf(lon).lord,
            subSubSubLord = SubLordTable.subSubSubLordOf(lon).lord
        )
    }

    private fun result(asc: Double, sunLon: Double, moonLon: Double): ChartResult =
        ChartResult(
            input = BirthInput(
                name = "Test",
                localDateTime = LocalDateTime.of(1981, 8, 13, 12, 26, 30),
                zoneId = ZoneId.of("Asia/Kolkata"),
                latitudeDeg = 10.716667,
                longitudeDeg = 77.883333
            ),
            jdUt = 0.0,
            ayanamsaDeg = 0.0,
            planets = listOf(position(Graha.SUN, sunLon), position(Graha.MOON, moonLon)),
            ascendantSidereal = asc,
            cuspsSidereal = List(12) { asc },
            dashaBalanceLord = Graha.SUN,
            dashaBalanceDays = 0.0
        )

    @Test
    fun lagnaLevelsOfReferenceChart() {
        // Spec test vector 2: Ascendant Libra 28°57'38" -> Sign=Venus, Star=Jupiter's
        // Swati (star lord Rahu), Sub=Sun.
        val asc = 180.0 + 28.0 + 57.0 / 60.0 + 38.0 / 3600.0
        val levels = RulingPlanets.levelsOf(asc)
        assertEquals(Graha.VENUS, levels.signLord)
        assertEquals(Graha.RAHU, levels.starLord)
        assertEquals(Graha.SUN, levels.subLord)
    }

    @Test
    fun moonLevelsOfReferenceChart() {
        // Spec test vector 2: Moon Sagittarius 28°00'18" (Uttara Ashadha-1)
        // -> Sign=Jupiter, Star=Sun.
        val moonLon = 240.0 + 28.0 + 18.0 / 3600.0
        val levels = RulingPlanets.levelsOf(moonLon)
        assertEquals(Graha.JUPITER, levels.signLord)
        assertEquals(Graha.SUN, levels.starLord)
    }

    @Test
    fun fortunaFormula() {
        // Fortuna = Asc + Moon - Sun, normalised.
        val asc = 180.0 + 28.0 + 57.0 / 60.0 + 38.0 / 3600.0 // 208.960556
        val moonLon = 240.0 + 28.0 + 18.0 / 3600.0 // 268.005
        val sunLon = 116.48
        val fortuna = RulingPlanets.fortunaLon(result(asc, sunLon, moonLon))
        assertEquals(0.485556, fortuna, 0.001)
    }

    @Test
    fun dayLordMapping() {
        // 13-Aug-1981 12:26 IST was a Thursday -> Jupiter.
        val thursday = RulingPlanets.dayLordAt(
            Instant.parse("1981-08-13T06:56:30Z"),
            ZoneId.of("Asia/Kolkata")
        )
        assertEquals(Graha.JUPITER, thursday)
        // 27-Dec-2026 is a Sunday -> Sun.
        val sunday = RulingPlanets.dayLordAt(
            Instant.parse("2026-12-27T00:00:00Z"),
            ZoneId.of("UTC")
        )
        assertEquals(Graha.SUN, sunday)
    }
}
