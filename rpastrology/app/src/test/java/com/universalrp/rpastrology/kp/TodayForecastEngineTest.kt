package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.PlanetPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Owner 0.8.8: Daily KP Brain Today Forecast. Verification anchors
 * from the Ramesh fixture (natal Moon Sagittarius 268.003°):
 * 27-Dec-2026 transit Moon in Cancer/Ashlesha = Chandrashtamam → RED.
 * Synthetic transit provider (no native ephemeris in JVM tests).
 */
class TodayForecastEngineTest {

    private fun fixturePosition(graha: Graha, lon: Double, speed: Double): PlanetPosition {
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
        val planets = bodies.map { (g, l, sp) -> fixturePosition(g, l, sp) }.toMutableList()
        val rahu = planets.first { it.graha == Graha.RAHU }
        val ketuLon = (rahu.siderealLon + 180.0) % 360.0
        planets.add(fixturePosition(Graha.KETU, ketuLon, rahu.speedLonDegPerDay))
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

    /** Provider returning fixed Sun/Moon longitudes (others by natal). */
    private fun provider(sunLon: Double, moonLon: Double): (Graha, Instant) -> Double? =
        { graha, _ ->
            when (graha) {
                Graha.SUN -> sunLon
                Graha.MOON -> moonLon
                else -> null
            }
        }

    @Test
    fun dec272026IsRedChandrashtamam() {
        // Transit Moon Cancer (3) / Ashlesha (8) centre ≈ 202.7°;
        // Sun 250° keeps the tithi out of the bad set.
        val f = TodayForecastEngine.compute(
            fixtureChart(), AstrologySettings.DEFAULT,
            LocalDate.of(2026, 12, 27), provider(250.0, 202.7)
        )
        assertEquals(CalendarMood.RED, f.mood)
        assertTrue(f.chandrashtamam)
        assertEquals(3, f.transitMoonSign)
        assertEquals(8, f.transitMoonStar)
        assertEquals("கவனமான நாள்", f.verdict(true))
        assertEquals(2, f.clearLevel)
    }

    @Test
    fun sampatTaraGoodTithiIsGreen() {
        // Natal Moon star 20; transit star 21 = Sampat (286° centre).
        // Sun 160°: elongation 126° (tithi 10, fine), yoga 6 (fine).
        val f = TodayForecastEngine.compute(
            fixtureChart(), AstrologySettings.DEFAULT,
            LocalDate.of(2026, 12, 28), provider(160.0, 286.0)
        )
        assertEquals(CalendarMood.GREEN, f.mood)
        assertEquals(Tarabala.SAMPAT, f.tara)
        assertEquals("Good Day", f.verdict(false))
        assertEquals(0, f.clearLevel)
    }

    @Test
    fun summaryIsBilingualThreeLinesWithChain() {
        val f = TodayForecastEngine.compute(
            fixtureChart(), AstrologySettings.DEFAULT,
            LocalDate.of(2026, 12, 27), provider(250.0, 202.7)
        )
        assertEquals(3, f.summary(false).size)
        assertEquals(3, f.summary(true).size)
        assertTrue(f.summary(false).all { it.isNotBlank() })
        assertTrue(f.summary(true).all { it.isNotBlank() })
        assertEquals(3, f.chain.size)
        assertTrue(f.transitEn.contains("Moon"))
        assertTrue(f.transitTa.contains("சந்திரன்"))
    }

    @Test
    fun nullProviderDegradesGracefully() {
        // No transit provider: falls back to natal Moon (Janma Tara),
        // sunrise windows empty on JVM — must not crash.
        val f = TodayForecastEngine.compute(
            fixtureChart(), AstrologySettings.DEFAULT, LocalDate.of(2026, 12, 27)
        )
        assertEquals(3, f.summary(true).size)
        assertTrue(f.bestWindows.isEmpty())
        assertTrue(f.avoidWindows.isEmpty())
    }

    @Test
    fun kpBrainTodayAnswerMatchesEngine() {
        val chart = fixtureChart()
        val question = KpBrainEngine.QUESTIONS.first { it.id == "today_forecast" }
        val ans = KpBrainEngine.answer(
            chart = chart,
            question = question,
            settings = AstrologySettings.DEFAULT,
            today = LocalDate.of(2026, 12, 27),
            siderealLonAt = provider(250.0, 202.7)
        )
        assertEquals(BrainPromise.WEAK, ans.promise)
        assertEquals(2, ans.clearLevel)
        assertEquals("கவனமான நாள்", ans.clearVerdictTa)
        assertEquals("Caution Day", ans.clearVerdictEn)
        assertTrue(ans.plainTa.isNotBlank())
        assertTrue(ans.windows.isEmpty())
        assertTrue(ans.proofEn.any { it.contains("Chandrashtamam") })
    }

    @Test
    fun todayQuestionIsFirst() {
        assertEquals("today_forecast", KpBrainEngine.QUESTIONS.first().id)
        assertEquals("todayForecast", KpBrainEngine.QUESTIONS.first().special)
    }
}
