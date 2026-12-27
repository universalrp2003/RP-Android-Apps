package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.PlanetPosition
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * AI dossier completeness (owner 0.7.0): every section must be
 * present in both languages with zero missing fields for the
 * host-verified Ramesh fixture (same data as PredictionEngineTest).
 */
class AiPromptExporterTest {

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

    private val rameshCusps = listOf(
        208.92875279, 237.79889397, 267.00086411, 297.74191070, 329.74255893, 0.72331317,
        28.92875279, 57.79889397, 87.00086411, 117.74191070, 149.74255893, 180.72331317
    )

    private val ramesh: ChartResult = run {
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
        val ketuLon = (rahu.siderealLon + 180.0) % 360.0
        planets.add(position(Graha.KETU, ketuLon, rahu.speedLonDegPerDay))
        val (balanceLord, balanceDays) =
            Vimshottari.balanceAtBirth(planets.first { it.graha == Graha.MOON }.siderealLon)
        ChartResult(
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
            ascendantSidereal = rameshCusps[0],
            cuspsSidereal = rameshCusps,
            dashaBalanceLord = balanceLord,
            dashaBalanceDays = balanceDays
        )
    }

    private val fixedNow: Instant = Instant.parse("2026-12-26T06:30:00Z")

    @Test
    fun englishDossierIsComplete() {
        val text = AiPromptExporter.build(
            ramesh, AstrologySettings.DEFAULT, tamil = false,
            customQuestion = "When will marriage happen?",
            now = fixedNow
        )
        for (needle in listOf(
            "# RP Astrology", "Ramesh", "KP_NEW", "Panchangam at birth",
            "Sun:", "Moon:", "Mars:", "Mercury:", "Jupiter:", "Venus:",
            "Saturn:", "Rahu:", "Ketu:", "House 12:", "Significators",
            "Vimshottari Dasha", "Ashtakavarga", "Shadbala",
            "When will marriage happen?"
        )) {
            assertTrue("missing: $needle", text.contains(needle))
        }
    }

    @Test
    fun tamilDossierIsComplete() {
        val preset = AiPromptExporter.PRESET_QUESTIONS.first().second
        val text = AiPromptExporter.build(
            ramesh, AstrologySettings.DEFAULT, tamil = true,
            presetQuestion = preset,
            now = fixedNow
        )
        assertTrue(text.contains("Ramesh"))
        assertTrue(text.contains(preset.second))
        assertTrue(text.contains("House 12 / வீடு 12:"))
        assertTrue(text.contains("பிறப்பு விவரங்கள்"))
    }
}
