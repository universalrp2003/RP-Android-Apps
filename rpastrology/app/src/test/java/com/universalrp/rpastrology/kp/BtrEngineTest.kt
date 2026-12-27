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
 * BTR scoring + scan logic. The full known-vector (18-MAR-2002
 * Pollachi 18:58; RP Moon 20-DEC-2024 10:23 Lalgudi = Sun/Ket/Moo/
 * Mer/Moo → top match 18:56:30) was verified against pyswisseph;
 * here the identical levels are injected synthetically so the
 * coarse-to-fine scan is exercised without the native library.
 */
class BtrEngineTest {

    private fun levels(
        signLord: Graha, starLord: Graha, subLord: Graha,
        subSubLord: Graha, subSubSubLord: Graha
    ) = FiveLevels(signLord, starLord, subLord, subSubLord, subSubSubLord)

    private val rpMoon = levels(Graha.SUN, Graha.KETU, Graha.MOON, Graha.MERCURY, Graha.MOON)
    private val rpLagna = levels(Graha.SATURN, Graha.MARS, Graha.KETU, Graha.MARS, Graha.MERCURY)
    // Venus at every level: disjoint from both RP level sets (0 matches).
    private val other = levels(Graha.VENUS, Graha.VENUS, Graha.VENUS, Graha.VENUS, Graha.VENUS)

    @Test
    fun levelMatchWeights() {
        assertEquals(15, BtrEngine.levelMatchPoints(rpMoon, rpMoon))
        assertEquals(0, BtrEngine.levelMatchPoints(other, rpMoon))
        // Only SSS matches: +1
        val almost = levels(Graha.MARS, Graha.MARS, Graha.MARS, Graha.MARS, Graha.MOON)
        assertEquals(1, BtrEngine.levelMatchPoints(almost, rpMoon))
        // Only Rasi matches: +5
        val rasiOnly = levels(Graha.SUN, Graha.MARS, Graha.MARS, Graha.MARS, Graha.MARS)
        assertEquals(5, BtrEngine.levelMatchPoints(rasiOnly, rpMoon))
    }

    @Test
    fun modeAScoreWeightsMoonTriple() {
        val rp = BtrEngine.RpSnapshot(rpLagna, rpMoon, Graha.JUPITER)
        assertEquals(45, BtrEngine.modeAScore(rpMoon, other, rp))
        assertEquals(15, BtrEngine.modeAScore(other, rpLagna, rp))
        assertEquals(60, BtrEngine.modeAScore(rpMoon, rpLagna, rp))
    }

    @Test
    fun scanFindsKnownVectorInstant() {
        val zone = ZoneId.of("Asia/Kolkata")
        val recorded = Instant.parse("2002-03-18T13:28:00Z") // 18:58 IST
        val target = Instant.parse("2002-03-18T13:26:30Z")   // 18:56:30 IST
        val rp = BtrEngine.RpSnapshot(rpLagna, rpMoon, Graha.JUPITER)
        val candidates = BtrEngine.scanModeA(
            AstrologySettings.DEFAULT, recorded, zone,
            Place("Pollachi", "பொள்ளாச்சி", 10.6667, 77.0067, "Asia/Kolkata"),
            rp, 5
        ) { instant ->
            // Pair is (lagnaLevels, moonLevels) — RP Moon matches only at target.
            if (instant == target) other to rpMoon else other to other
        }
        assertTrue(candidates.isNotEmpty())
        assertEquals(target, candidates.first().birthInstant)
        assertEquals(45, candidates.first().score)
    }

    @Test
    fun eventHouseMappings() {
        assertEquals(setOf(2, 7, 11), BtrEngine.housesFor("marriage"))
        assertEquals(7, BtrEngine.decidingHouseFor("marriage"))
        assertEquals(10, BtrEngine.decidingHouseFor("job"))
        assertEquals(5, BtrEngine.decidingHouseFor("child"))
        assertEquals(setOf(6, 8, 12), BtrEngine.housesFor("surgery"))
    }

    @Test
    fun scanModeAGroupsIdenticalSecondsIntoWindows() {
        val zone = ZoneId.of("Asia/Kolkata")
        val recorded = Instant.parse("2002-03-18T13:28:00Z") // 18:58 IST
        val windowStart = Instant.parse("2002-03-18T13:26:30Z") // 18:56:30 IST
        val rp = BtrEngine.RpSnapshot(rpLagna, rpMoon, Graha.JUPITER)
        val candidates = BtrEngine.scanModeA(
            AstrologySettings.DEFAULT, recorded, zone,
            Place("Pollachi", "பொள்ளாச்சி", 10.6667, 77.0067, "Asia/Kolkata"),
            rp, 5
        ) { instant ->
            // (lagnaLevels, moonLevels): full RP match for a 25 s stretch.
            val inWindow = !instant.isBefore(windowStart) &&
                !instant.isAfter(windowStart.plusSeconds(24))
            if (inWindow) rpLagna to rpMoon else other to other
        }
        assertTrue(candidates.isNotEmpty())
        val top = candidates.first()
        assertEquals(60, top.score)
        // Grouped: one window spans the stretch instead of 1 s cards.
        val span = top.windowEnd.epochSecond - top.windowStart.epochSecond
        assertTrue("span=$span", span >= 15)
        assertEquals(top.midpoint, top.birthInstant)
        assertTrue(!top.midpoint.isBefore(windowStart))
        assertTrue(!top.midpoint.isAfter(windowStart.plusSeconds(24)))
    }

    @Test
    fun scanModeARanksClosestWindowFirstOnScoreTie() {
        val zone = ZoneId.of("Asia/Kolkata")
        val recorded = Instant.parse("2002-03-18T13:28:00Z")
        val rp = BtrEngine.RpSnapshot(rpLagna, rpMoon, Graha.JUPITER)
        val farStart = recorded.minusSeconds(240)
        val nearStart = recorded.plusSeconds(60)
        val candidates = BtrEngine.scanModeA(
            AstrologySettings.DEFAULT, recorded, zone,
            Place("Pollachi", "பொள்ளாச்சி", 10.6667, 77.0067, "Asia/Kolkata"),
            rp, 5
        ) { instant ->
            val inFar = !instant.isBefore(farStart) && instant.isBefore(farStart.plusSeconds(60))
            val inNear = !instant.isBefore(nearStart) && instant.isBefore(nearStart.plusSeconds(60))
            if (inFar || inNear) other to rpMoon else other to other
        }
        assertTrue(candidates.size >= 2)
        assertEquals(45, candidates[0].score)
        assertEquals(45, candidates[1].score)
        // Nearer midpoint (just after the recorded time) wins the tie.
        assertTrue(candidates[0].midpoint.isAfter(recorded))
        assertTrue(candidates[1].midpoint.isBefore(recorded))
    }

    @Test
    fun lifeEventsFromRowsKeepsSameTypeDistinctDatesSkipsBlank() {
        val events = BtrEngine.lifeEventsFromRows(
            listOf(
                "child" to "2009-07-03",
                "child" to "2015-12-15",
                "marriage" to "",
                "job" to "not-a-date",
                "marriage" to "2008-09-14"
            )
        )
        assertEquals(3, events.size)
        val childDates = events.filter { it.kindKey == "child" }.map { it.date.toString() }
        assertEquals(listOf("2009-07-03", "2015-12-15"), childDates)
        assertTrue(events.none { it.kindKey == "job" })
    }

    @Test
    fun defaultRpMomentIsNowNotBirth() {
        val now = LocalDateTime.of(2026, 12, 27, 11, 39, 42)
        val birth = LocalDateTime.of(1981, 8, 13, 12, 26, 30)
        val rp = BtrEngine.defaultRpLocalDateTime(now)
        assertEquals(LocalDateTime.of(2026, 12, 27, 11, 39), rp)
        assertTrue(rp.isAfter(birth))
    }

    // --- Mode B scan fixture (Ramesh chart, as in AiPromptExporterTest) ---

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

    private fun fixtureChart(local: LocalDateTime): ChartResult {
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
                localDateTime = local,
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

    @Test
    fun eventScoreDifferentiatesPromiseNegationAndDbas() {
        val chain = listOf(Graha.RAHU, Graha.JUPITER, Graha.MARS, Graha.VENUS)
        // Marriage full promise: CSL 7+2, SSL supporting + in chain,
        // DBAS 7 -> 11 clamped to 10.
        assertEquals(
            10,
            BtrEngine.eventScore("marriage", setOf(7, 2), setOf(11), setOf(7), Graha.VENUS, chain)
        )
        // Supporting only.
        assertEquals(
            2,
            BtrEngine.eventScore("marriage", setOf(2), setOf(3), setOf(4), Graha.SATURN, chain)
        )
        // Negation (6 = 12th from 7) wipes it out.
        assertEquals(
            0,
            BtrEngine.eventScore("marriage", setOf(6), setOf(3), setOf(4), Graha.SATURN, chain)
        )
        // Child: CSL primary 5 (+3), DBAS supporting 11 (+2), SSL negating 4 (-3) = 2.
        assertEquals(
            2,
            BtrEngine.eventScore("child", setOf(5), setOf(4), setOf(11), Graha.SATURN, chain)
        )
        // Property: SSL +3, chain bonus +1, DBAS +2, CSL negating 3 -3 = 3.
        assertEquals(
            3,
            BtrEngine.eventScore("house", setOf(3), setOf(11), setOf(4), Graha.MARS, chain)
        )
    }

    @Test
    fun scanModeBGroupsSamplesAndRanksByScoreThenCloseness() {
        val zone = ZoneId.of("Asia/Kolkata")
        val recorded = Instant.parse("1981-08-13T06:56:30Z") // 12:26:30 IST
        val events = listOf(
            BtrEngine.LifeEvent(
                "child", LocalDate.of(2009, 7, 3), "Child Birth", "குழந்தை பிறப்பு",
                BtrEngine.housesFor("child")
            ),
            BtrEngine.LifeEvent(
                "child", LocalDate.of(2015, 12, 15), "Child Birth", "குழந்தை பிறப்பு",
                BtrEngine.housesFor("child")
            )
        )
        // Direct evaluation always scores both same-type events.
        val eval = BtrEngine.evaluateEventCandidate(
            fixtureChart(LocalDateTime.ofInstant(recorded, zone)),
            events, AstrologySettings.DEFAULT
        )
        assertEquals(2, eval.matches.size)
        assertTrue(eval.matches.all { it.event.kindKey == "child" && it.score in 0..10 })

        val candidates = BtrEngine.scanModeB(
            AstrologySettings.DEFAULT, recorded, zone,
            Place("Oddanchatram", "ஒட்டன்சத்திரம்", 10.5535, 77.8213, "Asia/Kolkata"),
            events
        ) { instant -> fixtureChart(LocalDateTime.ofInstant(instant, zone)) }
        for (c in candidates) {
            assertTrue(c.totalScore in 0..(c.perEvent.size * 10))
            assertTrue(!c.windowEnd.isBefore(c.windowStart))
            // Both same-type events evaluated individually on every card.
            assertEquals(
                listOf("2009-07-03", "2015-12-15"),
                c.perEvent.map { it.event.date.toString() }
            )
        }
        // 361 samples at 5 s steps group into far fewer windows.
        assertTrue("windows=${candidates.size}", candidates.size in 1..250)
        // Ranking: totalScore desc, then matches desc, then closest.
        for (i in 0 until candidates.size - 1) {
            val a = candidates[i]
            val b = candidates[i + 1]
            assertTrue(
                a.totalScore > b.totalScore ||
                    (a.totalScore == b.totalScore && a.matches >= b.matches)
            )
        }
    }
}
