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

    /** Owner 0.7.7 dossier bug fixes, verified on the Ramesh fixture
     *  (Libra Lagna; Sun Cancer, Moon Sagittarius, Jupiter Virgo). */
    @Test
    fun dossierDataBugsFixedEnglish() {
        val text = AiPromptExporter.build(ramesh, AstrologySettings.DEFAULT, tamil = false, now = fixedNow)
        // 1. Birth time carries seconds.
        assertTrue(text.contains("13-Aug-1981 12:26:30 PM"))
        // 2. Panchangam names, not raw indices.
        assertTrue(text.contains("Trayodashi (Shukla Paksha #13)"))
        assertTrue(text.contains("- Yoga: Preeti"))
        assertTrue(text.contains("- Karana: Taitila")) // owner 0.8.12: slot-1 Bava order, Ramesh index 25
        // 3. Star NAME + 1-based Pada (never index numbers / Pada 5).
        val sunLine = text.lines().first { it.startsWith("- Sun:") }
        assertTrue(sunLine, sunLine.contains("Ashlesha Pada 4"))
        assertTrue(!text.contains("Pada 5"))
        assertTrue(!text.contains("Pada 0"))
        // 4. Rasi house counted from Lagna (Libra): Sun/Cancer=10,
        //    Moon/Sagittarius=3, Jupiter/Virgo=12 (PDF p.4 values).
        assertTrue(sunLine, sunLine.contains("Rasi house 10"))
        val moonLine = text.lines().first { it.startsWith("- Moon:") }
        assertTrue(moonLine, moonLine.contains("Rasi house 3"))
        val jupiterLine = text.lines().first { it.startsWith("- Jupiter:") }
        assertTrue(jupiterLine, jupiterLine.contains("Rasi house 12"))
    }

    @Test
    fun dossierDataBugsFixedTamil() {
        val text = AiPromptExporter.build(ramesh, AstrologySettings.DEFAULT, tamil = true, now = fixedNow)
        assertTrue(text.contains("13-Aug-1981 12:26:30 PM"))
        assertTrue(text.contains("Trayodashi / திரயோதசி (Shukla Paksha #13)"))
        assertTrue(text.contains("Preeti / ப்ரீதி"))
        assertTrue(text.contains("Taitila / தைதிலம்")) // owner 0.8.12 karana order
        val sunLine = text.lines().first { it.contains("Pada 4") }
        assertTrue(sunLine, sunLine.contains("Ashlesha"))
        assertTrue(sunLine, sunLine.contains("ஆயில்யம்"))
    }

    @Test
    fun significatorsSectionHasOnlyNineGrahas() {
        val withOuter = ramesh.copy(
            planets = ramesh.planets + listOf(
                position(Graha.URANUS, 212.57666643, 0.00777589),
                position(Graha.NEPTUNE, 238.69336553, -0.01086099),
                position(Graha.PLUTO, 178.53018161, 0.02307356)
            )
        )
        val text = AiPromptExporter.build(withOuter, AstrologySettings.DEFAULT, tamil = false, now = fixedNow)
        val sigStart = text.indexOf("Significators (KP A-D)")
        val sigEnd = text.indexOf("- Rahu represents", sigStart)
        assertTrue(sigStart >= 0 && sigEnd > sigStart)
        val sigSection = text.substring(sigStart, sigEnd)
        assertTrue(!sigSection.contains("Uranus"))
        assertTrue(!sigSection.contains("Neptune"))
        assertTrue(!sigSection.contains("Pluto"))
    }

    @Test
    fun shadbalaTotalsUseRealSunTimesWhenAvailable() {
        val zone = ZoneId.of("Asia/Kolkata")
        val text = AiPromptExporter.build(ramesh, AstrologySettings.DEFAULT, tamil = false, now = fixedNow)
        // The native ephemeris may be absent on the test host; when
        // the shared sunrise helper works, the dossier total must
        // equal the PDF computation (same inputs, same engine).
        val times = runCatching {
            PanchangamEngine.sunTimesForDay(
                ramesh.input.localDateTime.toLocalDate(), zone,
                ramesh.input.latitudeDeg, ramesh.input.longitudeDeg
            )
        }.getOrNull()
        if (times != null && times.sunrise != null) {
            val birth = ramesh.input.localDateTime.atZone(zone).toInstant()
            val wd = times.sunrise.atZone(zone).dayOfWeek
            val sun = ShadbalaEngine.compute(
                ramesh, birth, times.prevSunset, times.sunrise, times.sunset, times.nextSunrise, wd
            ).first { it.graha == Graha.SUN }
            assertTrue(text.contains("- Sun: ${"%.1f".format(sun.total)}"))
        }
    }
}
