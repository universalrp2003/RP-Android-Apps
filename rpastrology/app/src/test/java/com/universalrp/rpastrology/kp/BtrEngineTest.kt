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
        // Supporting only: CSL promise +3 (owner 0.8.0 scoring).
        assertEquals(
            3,
            BtrEngine.eventScore("marriage", setOf(2), setOf(3), setOf(4), Graha.SATURN, chain)
        )
        // Negation (6 = 12th from 7) wipes it out.
        assertEquals(
            0,
            BtrEngine.eventScore("marriage", setOf(6), setOf(3), setOf(4), Graha.SATURN, chain)
        )
        // Child: CSL primary +3, DBAS supporting +5 = 8 (0.8.0 scoring).
        assertEquals(
            8,
            BtrEngine.eventScore("child", setOf(5), setOf(4), setOf(11), Graha.SATURN, chain)
        )
        // Property: SSL confirmation +2, DBAS alignment +5 = 7.
        assertEquals(
            7,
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
        assertTrue(eval.matches.all { it.event.kindKey == "child" && it.score in 0.0..10.0 })

        val candidates = BtrEngine.scanModeB(
            AstrologySettings.DEFAULT, recorded, zone,
            Place("Oddanchatram", "ஒட்டன்சத்திரம்", 10.5535, 77.8213, "Asia/Kolkata"),
            events
        ) { instant -> fixtureChart(LocalDateTime.ofInstant(instant, zone)) }
        for (c in candidates) {
            assertTrue(c.totalScore in 0.0..(c.perEvent.size * 10.0))
            assertTrue(!c.windowEnd.isBefore(c.windowStart))
            // Both same-type events evaluated individually on every card.
            assertEquals(
                listOf("2009-07-03", "2015-12-15"),
                c.perEvent.map { it.event.date.toString() }
            )
        }
        // 361 samples at 5 s steps group into far fewer windows.
        assertTrue("windows=${candidates.size}", candidates.size in 1..250)
        // Ranking (owner 0.8.16): passed events desc, total score desc,
        // then closest. (All events here are positive, so passed events
        // == positive matches and total score == positive score, which is
        // why this 0.8.12 assertion still holds verbatim.)
        fun posMatches(c: BtrEngine.EventCandidate) =
            c.perEvent.count { !it.event.negative && it.matches }
        fun posScore(c: BtrEngine.EventCandidate) =
            c.perEvent.filter { !it.event.negative }.sumOf { it.score }
        for (i in 0 until candidates.size - 1) {
            val a = candidates[i]
            val b = candidates[i + 1]
            assertTrue(
                posMatches(a) > posMatches(b) ||
                    (posMatches(a) == posMatches(b) && posScore(a) > posScore(b)) ||
                    (posMatches(a) == posMatches(b) && posScore(a) == posScore(b) &&
                        a.totalScore >= b.totalScore)
            )
        }
    }

    // --- Owner 0.8.0/0.8.12: 16 kinds, negative anchors (2.0, capped), predictor, solver ---

    @Test
    fun sixteenEventKindsWithSpecHouses() {
        assertEquals(16, BtrEngine.EVENT_KINDS.size)
        assertEquals(setOf(4, 11, 12), BtrEngine.housesFor("house"))
        assertEquals(setOf(4, 11), BtrEngine.housesFor("vehicle"))
        assertEquals(setOf(4, 9, 11), BtrEngine.housesFor("degree"))
        assertEquals(setOf(3, 9, 12), BtrEngine.housesFor("foreign"))
        assertEquals(setOf(6, 8, 12), BtrEngine.housesFor("accident"))
        assertEquals(setOf(6, 8, 12), BtrEngine.housesFor("legal"))
        assertEquals(setOf(2, 6, 11), BtrEngine.housesFor("gain"))
        assertEquals(setOf(2, 7, 8, 12), BtrEngine.housesFor("loss"))
        assertEquals(8, BtrEngine.decidingHouseFor("accident"))
        assertEquals(11, BtrEngine.decidingHouseFor("gain"))
        assertEquals(setOf(2, 7, 10, 11), BtrEngine.housesFor("business"))
        // Owner 0.8.12 additions.
        assertEquals(3, BtrEngine.decidingHouseFor("place_change"))
        assertEquals(4, BtrEngine.decidingHouseFor("family_home"))
        assertEquals(
            Triple(setOf(3, 12), setOf(4, 9), setOf(2, 11)),
            BtrEngine.promiseSetsFor("place_change")
        )
        assertEquals(
            Triple(setOf(4, 12), setOf(9, 11), setOf(3, 5, 8)),
            BtrEngine.promiseSetsFor("family_home")
        )
        assertTrue(BtrEngine.EVENT_KINDS.any {
            it.first == "place_change" &&
                it.second.first == "Residence / Place Change" && it.second.second == "இடமாற்றம்"
        })
        assertTrue(BtrEngine.EVENT_KINDS.any {
            it.first == "family_home" &&
                it.second.first == "Family Home / Father's Property" &&
                it.second.second == "குடும்ப வீடு / தந்தை சொத்து"
        })
    }

    @Test
    fun negativeAnchorsScoreTwoWhenEventAbsent() {
        val events = listOf(
            BtrEngine.LifeEvent(
                "child", LocalDate.of(2009, 7, 3), "Child Birth", "குழந்தை பிறப்பு",
                BtrEngine.housesFor("child"), negative = true
            ),
            BtrEngine.LifeEvent(
                "marriage", LocalDate.of(2008, 9, 14), "Marriage", "திருமணம்",
                BtrEngine.housesFor("marriage"), negative = false
            )
        )
        val rows = BtrEngine.lifeEventsFromRows(
            listOf(
                Triple("child", "2009-07-03", true),
                Triple("marriage", "2008-09-14", false),
                Triple("gain", "", true)
            )
        )
        assertEquals(2, rows.size)
        assertTrue(rows[0].negative)
        assertTrue(!rows[1].negative)
        assertEquals(2 + 10, BtrEngine.maxScoreFor(rows))

        val eval = BtrEngine.evaluateEventCandidate(
            fixtureChart(LocalDateTime.of(1981, 8, 13, 12, 26, 30)),
            events, AstrologySettings.DEFAULT
        )
        val neg = eval.matches.first()
        assertTrue(neg.score in 0.0..2.0)
        // Negative: satisfied (+2) exactly when the event does not trigger.
        assertEquals(neg.score == 2.0, neg.matches)
        val pos = eval.matches[1]
        assertTrue(pos.score in 0.0..10.0)
    }

    @Test
    fun predictorFindsPastEventsFromAge15() {
        val chart = fixtureChart(LocalDateTime.of(1981, 8, 13, 12, 26, 30))
        val until = LocalDate.of(2026, 12, 27)
        val preds = BtrEngine.predictPastEvents(chart, AstrologySettings.DEFAULT, until)
        assertTrue("preds=$preds", preds.size in 1..8)
        val birthDate = LocalDate.of(1981, 8, 13)
        for (pr in preds) {
            assertTrue(pr.score > 0)
            assertTrue(!pr.peakDate.isBefore(LocalDate.of(1996, 8, 13)))
            assertTrue(!pr.peakDate.isAfter(until))
            assertTrue(pr.titleEn.isNotBlank() && pr.chainLords.isNotEmpty())
            assertTrue(!pr.end.isBefore(pr.start))
            // Window lies inside its own Dasha-Bhukti-Antara period
            // and contains the peak date (never a multi-year merge).
            assertTrue(!pr.start.isBefore(pr.antaraStart))
            assertTrue(!pr.end.isAfter(pr.antaraEnd))
            assertTrue(!pr.peakDate.isBefore(pr.start) && !pr.peakDate.isAfter(pr.end))
            // Realistic age windows are enforced per event type.
            val age = java.time.Period.between(birthDate, pr.peakDate).years
            assertTrue("age $age for ${pr.kindKey}", age in BtrEngine.ageRangeFor(pr.kindKey))
            if (pr.kindKey == "child") assertTrue("child age $age", age in 21..40)
            if (pr.kindKey == "degree") assertTrue("degree age $age", age in 18..28)
            if (pr.kindKey == "marriage") assertTrue("marriage age $age", age in 20..38)
        }
        // At most 2 predictions per event type.
        val byKind = preds.groupingBy { it.kindKey }.eachCount()
        assertTrue(byKind.values.all { it <= 2 })
        // Chronological oldest -> newest.
        val sorted = preds.map { it.peakDate }.sorted()
        assertEquals(sorted, preds.map { it.peakDate })
        // De-overlapped peaks: no two within 45 days.
        for (i in 0 until sorted.size - 1) {
            assertTrue(sorted[i + 1].toEpochDay() - sorted[i].toEpochDay() >= 45)
        }
    }


    // --- Owner 0.8.9 strict scoring: primary-house gate, level tiers,
    // DBAS penalties, transit confirmation, mismatch reasons. ---

    @Test
    fun cslPromiseGateRequiresPrimaryHouse() {
        val (primary, supporting, denying) = BtrEngine.promiseSetsFor("marriage")
        fun pts(
            slAB: Set<Int>, slCD: Set<Int>,
            cslAll: Set<Int> = emptySet(), subAll: Set<Int> = emptySet()
        ) = BtrEngine.cslPromisePoints(primary, supporting, denying, slAB, slCD, cslAll, subAll)
        // Supporting only (11 at A/B), no denial: 1.5 — never full 2.5.
        assertEquals(1.5, pts(setOf(11), emptySet()), 0.001)
        // Primary at A/B with no denial: full 2.5.
        assertEquals(2.5, pts(setOf(7), emptySet()), 0.001)
        // Primary with strong denial present: 1.75 (owner 0.8.13).
        assertEquals(1.75, pts(setOf(7, 1), emptySet()), 0.001)
        // Denying only (zero primary/supporting anywhere): -1.0 penalty.
        assertEquals(-1.0, pts(setOf(6), emptySet()), 0.001)
        // Denial WITH supporting present is not -1.0: supporting tier 1.25.
        assertEquals(1.25, pts(setOf(1, 11), emptySet()), 0.001)
        // Primary only at Level C/D (Star Lord): 1.25 tier.
        assertEquals(1.25, pts(emptySet(), setOf(7)), 0.001)
        // No significations at all: floor tier 0.5.
        assertEquals(0.5, pts(emptySet(), emptySet()), 0.001)
        // Owner 0.8.13: the CSL planet itself promises the primary
        // house. With supporting on the Star Lord -> 2.0; without -> 1.5.
        assertEquals(2.0, pts(setOf(11), emptySet(), cslAll = setOf(7)), 0.001)
        assertEquals(1.5, pts(emptySet(), emptySet(), cslAll = setOf(7)), 0.001)
        // The CSL's Sub Lord promising the primary house counts too.
        assertEquals(2.0, pts(setOf(11), emptySet(), subAll = setOf(7)), 0.001)
    }

    @Test
    fun sslPrecisionNeedsPrimaryAtAB() {
        val (primary, supporting, denying) = BtrEngine.promiseSetsFor("marriage")
        assertEquals(2.0, BtrEngine.sslPrecisionPoints(primary, supporting, denying, setOf(7), emptySet()), 0.001)
        assertEquals(0.5, BtrEngine.sslPrecisionPoints(primary, supporting, denying, setOf(11), emptySet()), 0.001)
        assertEquals(0.5, BtrEngine.sslPrecisionPoints(primary, supporting, denying, emptySet(), setOf(7)), 0.001)
        assertEquals(0.0, BtrEngine.sslPrecisionPoints(primary, supporting, denying, setOf(1), emptySet()), 0.001)
    }

    @Test
    fun dbasPointsPrimaryGateAndPenalties() {
        val (primary, supporting, denying) = BtrEngine.promiseSetsFor("marriage")
        val none: List<Set<Int>> = List(4) { emptySet() }
        // All lords primary at A/B: full 3.5.
        assertEquals(3.5, BtrEngine.dbasPoints(primary, supporting, denying,
            listOf(setOf(7), setOf(7), setOf(7), setOf(7)), none), 0.001)
        // Supporting (11) only at A/B: 0.65x credit (owner 0.8.13).
        assertEquals(2.275, BtrEngine.dbasPoints(primary, supporting, denying,
            listOf(setOf(11), setOf(11), setOf(11), setOf(11)), none), 0.001)
        // Primary only at Level C/D: 0.4x credit.
        assertEquals(1.4, BtrEngine.dbasPoints(primary, supporting, denying,
            none, listOf(setOf(7), setOf(7), setOf(7), setOf(7))), 0.001)
        // Supporting only at Level C/D: 0.25x credit.
        assertEquals(0.875, BtrEngine.dbasPoints(primary, supporting, denying,
            none, listOf(setOf(11), setOf(11), setOf(11), setOf(11))), 0.001)
        // Bhukti denying (1) alone: -0.5 penalty (owner 0.8.13).
        // D .5 + B (0 - .5) + A 1.0 + S 1.0 = 2.0.
        assertEquals(2.0, BtrEngine.dbasPoints(primary, supporting, denying,
            listOf(setOf(7), setOf(1), setOf(7), setOf(7)), none), 0.001)
        // Denying WITH a supporting A/B signification: no penalty.
        // D .5 + B .65 + A 1.0 + S 1.0 = 3.15.
        assertEquals(3.15, BtrEngine.dbasPoints(primary, supporting, denying,
            listOf(setOf(7), setOf(1, 11), setOf(7), setOf(7)), none), 0.001)
    }

    @Test
    fun strictScoreSupportingOnlyMarriageFailsWithMismatch() {
        val chain = listOf(Graha.RAHU, Graha.JUPITER, Graha.MARS, Graha.VENUS)
        val sigAB = chain.associateWith { setOf(11) } // 11 only: old bug scored this up to 10
        val bd = BtrEngine.strictEventScore(
            kindKey = "marriage",
            cslStarLordSigAB = setOf(11), cslStarLordSigCD = emptySet(),
            sslSigAB = setOf(11), sslSigCD = emptySet(),
            chainLords = chain,
            lordSigAB = sigAB, lordSigCD = emptyMap(),
            transitSunLon = null, transitMoonLon = null,
            csl = Graha.JUPITER, cslStarLord = Graha.MARS, cslSubLord = Graha.SATURN, ssl = Graha.VENUS
        )
        assertTrue(bd.mismatch)
        // Owner 0.8.13: supporting-only CSL now earns the 1.5 tier and
        // supporting A/B DBAS earns 0.65x (2.275); still a mismatch.
        assertEquals(1.5, bd.cslPoints, 0.001)
        assertEquals(0.5, bd.sslPoints, 0.001)
        assertEquals(2.275, bd.dbasPoints, 0.001)
        assertTrue("total=${bd.total}", bd.total < 6.5)
        assertTrue(bd.reasonEn.contains("Bhukti/Antara"))
        assertTrue(bd.reasonTa.isNotBlank())
    }

    @Test
    fun strictScorePrimaryEverywhereWithTransitHit() {
        // Bhukti = VENUS; transit Sun at 20° sits in Bharani (star lord Venus).
        val chain = listOf(Graha.SATURN, Graha.VENUS, Graha.MARS, Graha.MERCURY)
        val sigAB = chain.associateWith { setOf(7) }
        val bd = BtrEngine.strictEventScore(
            kindKey = "marriage",
            cslStarLordSigAB = setOf(7), cslStarLordSigCD = emptySet(),
            sslSigAB = setOf(7), sslSigCD = emptySet(),
            chainLords = chain,
            lordSigAB = sigAB, lordSigCD = emptyMap(),
            transitSunLon = 20.0,
            transitMoonLon = null,
            csl = Graha.JUPITER, cslStarLord = Graha.MARS, cslSubLord = Graha.SATURN, ssl = Graha.VENUS
        )
        assertEquals(2.5, bd.cslPoints, 0.001)
        assertEquals(2.0, bd.sslPoints, 0.001)
        assertEquals(3.5, bd.dbasPoints, 0.001)
        assertEquals(1.0, bd.transitPoints, 0.001)
        assertEquals(9.0, bd.total, 0.001)
        assertTrue(!bd.mismatch)
    }

    @Test
    fun evaluateStrictComponentsAreConsistentAcrossSwappedDates() {
        val chart = fixtureChart(LocalDateTime.of(1981, 8, 13, 12, 26, 30))
        val events = listOf(
            BtrEngine.LifeEvent(
                "marriage", LocalDate.of(2008, 9, 14), "Marriage", "திருமணம்",
                BtrEngine.housesFor("marriage")
            ),
            BtrEngine.LifeEvent(
                "marriage", LocalDate.of(2015, 3, 3), "Marriage", "திருமணம்",
                BtrEngine.housesFor("marriage")
            )
        )
        val eval = BtrEngine.evaluateEventCandidate(chart, events, AstrologySettings.DEFAULT)
        assertEquals(2, eval.matches.size)
        for (m in eval.matches) {
            assertTrue(m.score in 0.0..10.0)
            val expect = (m.cslPoints + m.sslPoints + m.dbasPoints + m.transitPoints)
                .coerceIn(0.0, 10.0)
            assertEquals(expect, m.score, 0.001)
            assertEquals(m.score >= 6.5 && !m.mismatch, m.matches)
            if (!m.matches) assertTrue(m.reasonEn.isNotBlank() && m.reasonTa.isNotBlank())
        }
        // A swapped/fake date cannot reach a clean 10 via supporting houses:
        // at least one date must be a mismatch or score below full marks.
        assertTrue(eval.matches.any { it.mismatch || it.score < 10.0 })
    }

    @Test
    fun twoStageScanReturnsTopWindows() {
        val zone = ZoneId.of("Asia/Kolkata")
        val recorded = Instant.parse("1981-08-13T06:56:30Z")
        val events = listOf(
            BtrEngine.LifeEvent(
                "child", LocalDate.of(2009, 7, 3), "Child Birth", "குழந்தை பிறப்பு",
                BtrEngine.housesFor("child")
            )
        )
        val candidates = BtrEngine.scanEventsTwoStage(
            AstrologySettings.DEFAULT, recorded, zone,
            Place("Oddanchatram", "ஒட்டன்சத்திரம்", 10.5535, 77.8213, "Asia/Kolkata"),
            events, { instant -> fixtureChart(LocalDateTime.ofInstant(instant, zone)) }, 2
        )
        assertTrue("candidates=$candidates", candidates.isNotEmpty())
        assertTrue(candidates.size <= 5)
        for (c in candidates) {
            assertTrue(c.totalScore in 0.0..10.0)
            assertTrue(!c.windowEnd.isBefore(c.windowStart))
            assertEquals(1, c.perEvent.size)
        }
    }

    @Test
    fun strictMismatchRelaxedToAnyLevelPrimaryPlusSupporting() {
        val chain = listOf(Graha.SATURN, Graha.VENUS, Graha.MARS, Graha.MERCURY)
        // Primary (7) only at Level C/D (Dasha+Bhukti), supporting (2)
        // at C/D in Antara: the old A/B-only gate failed this; the
        // relaxed any-level gate (owner 0.8.12) must pass it.
        val bd = BtrEngine.strictEventScore(
            kindKey = "marriage",
            cslStarLordSigAB = setOf(7), cslStarLordSigCD = emptySet(),
            sslSigAB = setOf(7), sslSigCD = emptySet(),
            chainLords = chain,
            lordSigAB = emptyMap(),
            lordSigCD = mapOf(
                Graha.SATURN to setOf(7),
                Graha.VENUS to setOf(7),
                Graha.MARS to setOf(2),
                Graha.MERCURY to emptySet()
            ),
            transitSunLon = null, transitMoonLon = null,
            csl = Graha.JUPITER, cslStarLord = Graha.MARS, cslSubLord = Graha.SATURN, ssl = Graha.VENUS
        )
        assertTrue(!bd.mismatch)
    }

    @Test
    fun strictMismatchWhenBhuktiAntaraMissPrimaryAndSupporting() {
        val chain = listOf(Graha.SATURN, Graha.VENUS, Graha.MARS, Graha.MERCURY)
        // Dasha signifies primary (7) at A/B, but Bhukti/Antara signify
        // neither primary nor supporting (2/11) at any level -> mismatch.
        val bd = BtrEngine.strictEventScore(
            kindKey = "marriage",
            cslStarLordSigAB = setOf(7), cslStarLordSigCD = emptySet(),
            sslSigAB = setOf(7), sslSigCD = emptySet(),
            chainLords = chain,
            lordSigAB = mapOf(Graha.SATURN to setOf(7)),
            lordSigCD = mapOf(
                Graha.VENUS to setOf(4),
                Graha.MARS to setOf(5)
            ),
            transitSunLon = null, transitMoonLon = null,
            csl = Graha.JUPITER, cslStarLord = Graha.MARS, cslSubLord = Graha.SATURN, ssl = Graha.VENUS
        )
        assertTrue(bd.mismatch)
    }

    @Test
    fun cslPromiseUsesCslPlanetsStarLordNotCuspStarLord() {
        // Owner 0.8.12/0.8.13 regression: marriage deciding cusp 7
        // (28.9288°) has cusp Star Lord SUN and CSL MARS; Mars' own
        // natal Star Lord is JUPITER. The strict CSL promise must
        // evaluate JUPITER's significations (plus the CSL planet's
        // own under the 0.8.13 ladder): Jupiter AB {3, 11} gives
        // supporting, and Mars itself signifies 7 -> 2.0.
        val chart = fixtureChart(LocalDateTime.of(1981, 8, 13, 12, 26, 30))
        val cuspLevels = RulingPlanets.levelsOf(chart.cuspsSidereal[6])
        assertEquals(Graha.MARS, cuspLevels.subLord)
        assertEquals(Graha.SUN, cuspLevels.starLord)
        assertEquals(Graha.JUPITER, chart.planet(Graha.MARS).starLord)

        // Mirror evaluateEventCandidate's owner-0.8.13 sig rules:
        // empty-house C/D promotion + Rahu/Ketu node-agent rule.
        val sigAB = HashMap<Graha, MutableSet<Int>>()
        val sigCD = HashMap<Graha, MutableSet<Int>>()
        for (hs in KpSignificatorEngine.houseSignificators(chart)) {
            if (hs.levelA.isNotEmpty() || hs.levelB.isNotEmpty()) {
                for (g in hs.levelA + hs.levelB) sigAB.getOrPut(g) { mutableSetOf() }.add(hs.house)
                for (g in hs.levelC + hs.levelD) sigCD.getOrPut(g) { mutableSetOf() }.add(hs.house)
            } else {
                for (g in hs.levelC + hs.levelD) sigAB.getOrPut(g) { mutableSetOf() }.add(hs.house)
            }
        }
        val nodeAgents = listOf(Graha.RAHU, Graha.KETU)
            .associateWith { chart.planet(it).starLord }
        val nodeAB = nodeAgents.mapValues { (_, a) -> sigAB[a].orEmpty().toSet() }
        val nodeCD = nodeAgents.mapValues { (_, a) -> sigCD[a].orEmpty().toSet() }
        for ((node, houses) in nodeAB) sigAB.getOrPut(node) { mutableSetOf() }.addAll(houses)
        for ((node, houses) in nodeCD) sigCD.getOrPut(node) { mutableSetOf() }.addAll(houses)

        val (primary, supporting, denying) = BtrEngine.promiseSetsFor("marriage")
        val expected = BtrEngine.cslPromisePoints(
            primary, supporting, denying,
            sigAB[Graha.JUPITER].orEmpty(), sigCD[Graha.JUPITER].orEmpty(),
            cslSigAll = sigAB[Graha.MARS].orEmpty() + sigCD[Graha.MARS].orEmpty(),
            cslSubLordSigAll = sigAB[chart.planet(Graha.MARS).subLord].orEmpty() +
                sigCD[chart.planet(Graha.MARS).subLord].orEmpty()
        )
        assertEquals(2.0, expected, 0.001)

        val eval = BtrEngine.evaluateEventCandidate(
            chart,
            listOf(
                BtrEngine.LifeEvent(
                    "marriage", LocalDate.of(2008, 9, 14), "Marriage", "திருமணம்",
                    BtrEngine.housesFor("marriage")
                )
            ),
            AstrologySettings.DEFAULT
        )
        assertEquals(Graha.MARS, eval.matches[0].csl)
        assertEquals(expected, eval.matches[0].cslPoints, 0.001)
    }

    @Test
    fun scanModeBNegativesCappedAndPositiveMatchesRankFirst() {
        val zone = ZoneId.of("Asia/Kolkata")
        val recorded = Instant.parse("1981-08-13T06:56:30Z")
        val events = listOf(
            BtrEngine.LifeEvent(
                "child", LocalDate.of(2009, 7, 3), "Child Birth", "குழந்தை பிறப்பு",
                BtrEngine.housesFor("child")
            ),
            BtrEngine.LifeEvent(
                "child", LocalDate.of(2015, 12, 15), "Child Birth", "குழந்தை பிறப்பு",
                BtrEngine.housesFor("child"), negative = true
            ),
            BtrEngine.LifeEvent(
                "marriage", LocalDate.of(2008, 9, 14), "Marriage", "திருமணம்",
                BtrEngine.housesFor("marriage"), negative = true
            )
        )
        val candidates = BtrEngine.scanModeB(
            AstrologySettings.DEFAULT, recorded, zone,
            Place("Oddanchatram", "ஒட்டன்சத்திரம்", 10.5535, 77.8213, "Asia/Kolkata"),
            events
        ) { instant -> fixtureChart(LocalDateTime.ofInstant(instant, zone)) }
        assertTrue(candidates.isNotEmpty())

        fun posMatches(c: BtrEngine.EventCandidate) =
            c.perEvent.count { !it.event.negative && it.matches }
        fun posScore(c: BtrEngine.EventCandidate) =
            c.perEvent.filter { !it.event.negative }.sumOf { it.score }

        for (c in candidates) {
            // Each negative scores 0.0 or 2.0; combined negatives are
            // capped at 25% of the single positive maximum (2.5).
            for (m in c.perEvent.filter { it.event.negative }) {
                assertTrue(m.score == 0.0 || m.score == 2.0)
            }
            val negScore = c.perEvent.filter { it.event.negative }.sumOf { it.score }
            assertTrue(c.totalScore <= posScore(c) + minOf(negScore, 2.5) + 1e-9)
            assertTrue(c.totalScore >= posScore(c) - 1e-9)
        }
        // Ranking (owner 0.8.16): events passed desc (a held negative
        // anchor is a pass), then capped total desc, then closeness to the
        // entered birth time — the raw score can never promote a window
        // that satisfies fewer events.
        for (i in 0 until candidates.size - 1) {
            val a = candidates[i]
            val b = candidates[i + 1]
            assertTrue(candidates.toString(), a.passedCount >= b.passedCount)
            if (a.passedCount == b.passedCount) {
                assertTrue(candidates.toString(), a.totalScore >= b.totalScore - 1e-9)
            }
            // The capped-total invariant itself is unchanged.
            assertTrue(posMatches(a) >= 0 && posScore(a) >= 0.0)
        }
    }

    @Test
    fun rameshRealEventsPassNearRecordedTimeFakeMarriageFails() {
        // Owner 0.8.13 regression (spec 2d): Ramesh Prathap, born
        // 13-Aug-1981 12:26:30 (empty 5th & 7th houses). With the
        // empty-house promotion, Rahu/Ketu node-agent rule, CSL
        // ladder and DBAS weights, the real life events pass at the
        // recorded birth time (>= 3 of 4) while a swapped fake
        // marriage date (03/07/2018) fails. Transit longitudes use
        // the fixture bodies extrapolated at their fixture speeds
        // (test stub mirroring device-supplied transit positions).
        val zone = ZoneId.of("Asia/Kolkata")
        val chart = fixtureChart(LocalDateTime.of(1981, 8, 13, 12, 26, 30))
        val fixtureBirth = LocalDateTime.of(1981, 8, 13, 12, 26, 30)
            .atZone(zone).toInstant()
        fun transitLonAt(g: Graha, instant: Instant): Double? {
            val (base, speed) = when (g) {
                Graha.SUN -> 116.93049141 to 0.95992032
                Graha.MOON -> 268.00334273 to 12.63839015
                else -> return null
            }
            val days = java.time.Duration.between(fixtureBirth, instant)
                .toMillis() / 86400000.0
            return (((base + speed * days) % 360.0) + 360.0) % 360.0
        }
        fun ev(kind: String, date: LocalDate, en: String, ta: String) =
            BtrEngine.LifeEvent(kind, date, en, ta, BtrEngine.housesFor(kind))
        val events = listOf(
            ev("marriage", LocalDate.of(2008, 9, 14), "Marriage", "திருமணம்"),
            ev("child", LocalDate.of(2009, 7, 3), "Child Birth", "குழந்தை பிறப்பு"),
            ev("child", LocalDate.of(2015, 12, 28), "Child Birth", "குழந்தை பிறப்பு"),
            ev("business", LocalDate.of(2002, 12, 15), "Business", "வணிகம்"),
            ev("marriage", LocalDate.of(2018, 7, 3), "Marriage", "திருமணம்")
        )
        val eval = BtrEngine.evaluateEventCandidate(
            chart, events, AstrologySettings.DEFAULT, ::transitLonAt
        )
        val real = eval.matches.take(4)
        val realPasses = real.count { it.matches }
        assertTrue(
            "real passes=$realPasses: " + real.joinToString { m ->
                "${m.event.kindKey}@${m.event.date} score=${m.score} match=${m.matches} mismatch=${m.mismatch}"
            },
            realPasses >= 3
        )
        val fake = eval.matches[4]
        assertTrue(
            "fake marriage must fail: score=${fake.score} mismatch=${fake.mismatch}",
            !fake.matches
        )
    }

    @Test
    fun mergeDuplicateWindowsMergesSameSignatureOverlaps() {
        // Owner 0.8.14: same-signature windows that overlap or sit
        // within 15 s merge into the widest span (with midpoint);
        // different signatures and >15 s gaps stay separate.
        fun ev(score: Double, csl: Graha = Graha.MARS) = BtrEngine.EventMatch(
            event = BtrEngine.LifeEvent(
                "marriage", LocalDate.of(2008, 9, 14), "Marriage", "திருமணம்",
                BtrEngine.housesFor("marriage")
            ),
            matches = score >= 6.5,
            dbasLords = listOf(Graha.SATURN, Graha.VENUS, Graha.MARS, Graha.MERCURY),
            cslSignifies = setOf(7),
            csl = csl,
            ssl = Graha.VENUS,
            score = score,
            noteEn = "",
            noteTa = ""
        )
        fun cand(
            startOffset: Long, endOffset: Long, score: Double,
            csl: Graha = Graha.MARS
        ): BtrEngine.EventCandidate {
            val base = Instant.ofEpochSecond(1_700_000_000L)
            val start = base.plusSeconds(startOffset)
            val end = base.plusSeconds(endOffset)
            val mid = Instant.ofEpochSecond((start.epochSecond + end.epochSecond) / 2)
            return BtrEngine.EventCandidate(
                birthInstant = mid,
                lagnaLevels = RulingPlanets.levelsOf(0.0),
                matches = 1,
                perEvent = listOf(ev(score, csl)),
                totalScore = score,
                windowStart = start,
                windowEnd = end,
                midpoint = mid
            )
        }
        val base = Instant.ofEpochSecond(1_700_000_000L)

        // Overlapping same signature -> one widest span + midpoint.
        val merged1 = BtrEngine.mergeDuplicateWindows(
            listOf(cand(100, 200, 7.0), cand(150, 260, 7.0))
        )
        assertEquals(1, merged1.size)
        assertEquals(base.plusSeconds(100), merged1[0].windowStart)
        assertEquals(base.plusSeconds(260), merged1[0].windowEnd)
        assertEquals(base.plusSeconds(180), merged1[0].midpoint)

        // Gaps of exactly 15 s still merge (transitively widened).
        val merged2 = BtrEngine.mergeDuplicateWindows(
            listOf(cand(0, 100, 7.0), cand(115, 200, 7.0), cand(215, 300, 7.0))
        )
        assertEquals(1, merged2.size)
        assertEquals(base.plusSeconds(300), merged2[0].windowEnd)

        // Gap > 15 s stays separate.
        val merged3 = BtrEngine.mergeDuplicateWindows(
            listOf(cand(100, 200, 7.0), cand(216, 300, 7.0))
        )
        assertEquals(2, merged3.size)

        // Different signature (score differs) never merges, even overlapping.
        val merged4 = BtrEngine.mergeDuplicateWindows(
            listOf(cand(100, 200, 7.0), cand(150, 260, 8.0))
        )
        assertEquals(2, merged4.size)

        // Different signature (CSL differs) never merges.
        val merged5 = BtrEngine.mergeDuplicateWindows(
            listOf(cand(100, 200, 7.0), cand(150, 260, 7.0, Graha.SUN))
        )
        assertEquals(2, merged5.size)
    }
}
