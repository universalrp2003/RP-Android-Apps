package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.PlanetPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 5-Gate Multi-System Convergence (owner 0.8.15): boundary sensitivity,
 * BNN trines, annual profection cycling, 90° midpoint hits, the Clamping
 * of the gate score and the wiring into [KpBrainEngine].
 *
 * Everything here is JVM-only: no native ephemeris is touched, so the
 * ephemeris-backed gates must degrade to "not confirmed" with a reason
 * (which is itself asserted).
 */
class MultiSystemConvergenceTest {

    private fun position(graha: Graha, lon: Double, speed: Double = 0.0): PlanetPosition {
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

    /** Chart with a chosen Lagna (and matching 1st cusp). */
    private fun withLagna(chart: ChartResult, lagna: Double): ChartResult = chart.copy(
        ascendantSidereal = lagna,
        cuspsSidereal = chart.cuspsSidereal.mapIndexed { i, v -> if (i == 0) lagna else v }
    )

    private val today: LocalDate = LocalDate.of(2026, 12, 30)

    private fun question(id: String): BrainQuestion = KpBrainEngine.QUESTIONS.first { it.id == id }

    // ---- Gate 5: boundary sensitivity ----------------------------------

    @Test
    fun boundaryReportMeasuresTheLagnaAndMoon() {
        val chart = fixtureChart()
        val report = BoundarySensitivityEngine.analyse(chart)
        // Lagna 208.93°: Sub-Lord Sun, Sub-Sub-Lord Rahu.
        assertEquals(Graha.SUN, report.lagnaSubLord.lord)
        assertEquals(Graha.RAHU, report.lagnaSubSubLord.lord)
        assertEquals(0.150975, report.lagnaSubLord.marginDeg, 1e-5)
        assertEquals(0.023197, report.lagnaSubSubLord.marginDeg, 1e-5)
        // The Sub-Sub margin (0.023° < 0.03°) flags the chart even though
        // the Sub-Lord margin (0.151° > 0.10°) is comfortable.
        assertFalse(report.lagnaSubLord.isWithin(BoundarySensitivityEngine.SUB_LORD_MARGIN_DEG))
        assertTrue(report.lagnaSubSubLord.isWithin(BoundarySensitivityEngine.SUB_SUB_LORD_MARGIN_DEG))
        assertTrue(report.isBoundarySensitive)
        // Moon in star 20, deep inside the star: no Nakshatra warning.
        assertEquals(20, chart.moon.starIndex)
        assertFalse(report.moonNearEdge)
        assertEquals(1.33667, report.moonStar.marginDeg, 1e-4)
        // Cusps 2, 6 and 8 sit inside 0.10° of a Sub-Lord boundary.
        assertEquals(setOf(2, 6, 8), report.sensitiveCusps)
        assertEquals(12, report.cuspSubLords.size)
        assertTrue(report.penaltyPoints in 1..BoundarySensitivityEngine.MAX_PENALTY)
        assertTrue(report.warningsEn.isNotEmpty())
        assertEquals(report.warningsEn.size, report.warningsTa.size)
        assertTrue(report.warningsTa.any { it.contains("லக்ன") })
    }

    @Test
    fun secondsToFlipFollowsTheQuarterDegreePerMinuteRate() {
        assertEquals(12.0, BoundarySensitivityEngine.secondsToFlip(0.05), 1e-9)
        assertEquals(240.0, BoundarySensitivityEngine.secondsToFlip(1.0), 1e-9)
        assertEquals(0.0, BoundarySensitivityEngine.secondsToFlip(0.0), 1e-9)
        assertEquals(3.0, BoundarySensitivityEngine.arcMinutes(0.05), 1e-9)
        // 0.25°/minute ⇒ 15 arc-seconds per second.
        assertEquals(15.0, BoundarySensitivityEngine.ARCSEC_PER_SECOND, 1e-12)
        assertEquals(0.25, BoundarySensitivityEngine.DEG_PER_MINUTE, 1e-12)
    }

    @Test
    fun aLagnaOnASubLordEdgeIsFlaggedWithPenalty() {
        val edge = SubLordTable.subLordOf(fixtureCusps[0]).startDeg
        val chart = withLagna(fixtureChart(), edge)
        val report = BoundarySensitivityEngine.analyse(chart)
        assertEquals(0.0, report.lagnaSubLord.marginDeg, 1e-9)
        assertEquals(0.0, report.lagnaSubLord.secondsToFlip, 1e-9)
        assertTrue(report.sensitiveCusps.contains(1))
        assertTrue(report.penaltyPoints >= BoundarySensitivityEngine.LAGNA_SUB_LORD_PENALTY)
        assertTrue(report.warningsEn.any { it.contains("Lagna Sub-Lord") })
    }

    // ---- Gate 4a: Bhrigu Nandi Nadi ------------------------------------

    @Test
    fun bnnHouseRelationsAreClassified() {
        assertEquals(1, BnnEngine.houseFrom(0, 0))
        assertEquals(5, BnnEngine.houseFrom(0, 4))
        assertEquals(9, BnnEngine.houseFrom(9, 5))
        assertEquals(12, BnnEngine.houseFrom(0, 11))
        assertEquals(BnnEngine.Relation.TRINE, BnnEngine.relationOf(1))
        assertEquals(BnnEngine.Relation.TRINE, BnnEngine.relationOf(5))
        assertEquals(BnnEngine.Relation.TRINE, BnnEngine.relationOf(9))
        assertEquals(BnnEngine.Relation.SUPPORT, BnnEngine.relationOf(2))
        assertEquals(BnnEngine.Relation.SUPPORT, BnnEngine.relationOf(12))
        assertEquals(BnnEngine.Relation.ACTIVATION, BnnEngine.relationOf(3))
        assertEquals(BnnEngine.Relation.ACTIVATION, BnnEngine.relationOf(11))
        assertEquals(BnnEngine.Relation.OPPOSITION, BnnEngine.relationOf(7))
        assertEquals(BnnEngine.Relation.OTHER, BnnEngine.relationOf(4))
        assertEquals(BnnEngine.Relation.OTHER, BnnEngine.relationOf(6))
    }

    @Test
    fun bnnKarakasCoverTheNineGrahas() {
        assertEquals(9, BnnEngine.KARAKAS.size)
        assertEquals(Graha.JUPITER, BnnEngine.KARAKAS.getValue(Graha.JUPITER).graha)
        assertTrue(BnnEngine.KARAKAS.getValue(Graha.SATURN).en.contains("career"))
        assertTrue(BnnEngine.KARAKAS.getValue(Graha.VENUS).ta.contains("திருமணம்"))
        assertEquals(Graha.VENUS, BnnEngine.karakaFor("marriage_promise", 0))
        assertEquals(Graha.SATURN, BnnEngine.karakaFor("career_promotion", 1))
        assertEquals(Graha.MARS, BnnEngine.karakaFor("property_purchase", 2))
        assertEquals(Graha.MERCURY, BnnEngine.karakaFor("education_progress", 4))
        assertEquals(Graha.RAHU, BnnEngine.karakaFor("foreign_settlement", 3))
        assertEquals(Graha.SUN, BnnEngine.karakaFor("health_vulnerability", 5))
        // Unknown ids fall back to the category, never to null.
        assertEquals(Graha.VENUS, BnnEngine.karakaFor("zzz_unknown", 0))
        // 0.8.19: category 6 is Legal, Disputes & Competition -> Saturn (litigation/delay).
        assertEquals(Graha.SATURN, BnnEngine.karakaFor("zzz_unknown", 6))
    }

    @Test
    fun trinesConfirmAndOppositionOnlyDenies() {
        val chart = fixtureChart()
        val (confirmed, detail) = BnnEngine.confirmTopic(chart, chart, "marriage_promise", 0)
        assertTrue(detail, confirmed)
        assertTrue(detail.startsWith("BNN karaka Venus"))
        assertTrue(BnnEngine.score(chart, Graha.VENUS) >= 2)
        assertTrue(BnnEngine.activeSlowTransitTrines(chart, chart, Graha.VENUS).isNotEmpty())

        // Everything in the 7th from Venus: opposition only, no promise.
        val venus = chart.planet(Graha.VENUS).siderealLon
        val oppositeSign = (chart.planet(Graha.VENUS).signIndex + 6) % 12
        val moved = chart.copy(
            planets = chart.planets.map { pos ->
                if (pos.graha == Graha.VENUS) pos
                else position(pos.graha, oppositeSign * 30.0 + 5.0 + pos.graha.ordinal * 0.1)
            }
        )
        assertEquals(0.0, AstroMath.angularDistance(venus, moved.planet(Graha.VENUS).siderealLon), 1e-9)
        val (denied, deniedDetail) = BnnEngine.confirmTopic(moved, moved, "marriage_promise", 0)
        assertFalse(deniedDetail, denied)
        assertTrue(deniedDetail.contains("opposition"))
    }

    // ---- Gate 4b: annual profection & 90° midpoints --------------------

    @Test
    fun annualProfectionCyclesOneHousePerCompletedYear() {
        val chart = fixtureChart()
        val birth = LocalDate.of(1981, 8, 13)
        for (years in 0..25) {
            val date = birth.plusYears(years.toLong())
            val profection = WesternTimingEngine.annualProfection(chart, date)
            assertEquals(years, profection.completedYears)
            assertEquals(years % 12 + 1, profection.house)
            val cuspSign = Nakshatra.signIndexOf(chart.cuspsSidereal[profection.house - 1])
            assertEquals(Names.SIGN_LORDS[cuspSign], profection.timeLord)
        }
        // A date before the birthday has not completed that year yet.
        assertEquals(
            10,
            WesternTimingEngine.annualProfection(chart, LocalDate.of(1992, 8, 12)).completedYears
        )
        assertEquals(
            12,
            WesternTimingEngine.annualProfection(chart, LocalDate.of(1993, 8, 13)).completedYears
        )
    }

    @Test
    fun mod90AndMidpointHits() {
        assertEquals(0.0, WesternTimingEngine.mod90(0.0), 1e-12)
        assertEquals(5.0, WesternTimingEngine.mod90(95.0), 1e-12)
        assertEquals(0.0, WesternTimingEngine.mod90(270.0), 1e-12)
        assertEquals(1.0, WesternTimingEngine.mod90(361.0), 1e-12)
        assertEquals(1.5, WesternTimingEngine.circular90Distance(1.5, 0.0), 1e-12)
        assertEquals(1.5, WesternTimingEngine.circular90Distance(88.5, 0.0), 1e-12)
        assertEquals(45.0, WesternTimingEngine.circular90Distance(45.0, 0.0), 1e-12)
        assertEquals(36, WesternTimingEngine.natalMidpoints(fixtureChart()).size)

        val chart = fixtureChart()
        val pair = WesternTimingEngine.natalMidpoints(chart).first()
        val (a, b, mid) = pair
        assertEquals(
            (WesternTimingEngine.mod90(chart.planet(a).siderealLon) +
                WesternTimingEngine.mod90(chart.planet(b).siderealLon)) / 2.0,
            mid,
            1e-12
        )

        // Put transiting Saturn exactly on that midpoint: a 0° hit.
        val exact = transit(chart, Graha.SATURN, mid + 90.0)
        val exactHits = WesternTimingEngine.midpointHits(chart, exact)
        assertTrue(exactHits.any { it.a == a && it.b == b && it.orbDeg <= 0.001 })
        assertTrue(exactHits.first().orbDeg <= exactHits.last().orbDeg)

        // 2° away: outside the 1.5° orb for that pair.
        val off = transit(chart, Graha.SATURN, mid + 90.0 + 2.0)
        val offHits = WesternTimingEngine.midpointHits(chart, off)
        assertFalse(offHits.any { it.a == a && it.b == b && it.activatorGraha == Graha.SATURN })
    }

    @Test
    fun westernEvaluateUsesProfectionAndTimeLord() {
        val chart = fixtureChart()
        val transitChart = transit(chart, Graha.SATURN, 100.0)
        val profection = WesternTimingEngine.annualProfection(chart, today)
        val (favPass, favDetail) = WesternTimingEngine.evaluate(
            chart, transitChart, today, setOf(profection.house)
        )
        assertTrue(favDetail, favPass)
        assertTrue(favDetail.contains("Annual profection year"))
        // The same date with a favorable set the profection chain does not
        // touch must not pass.
        val avoided = (1..12).toSet() -
            FourStepEngine.profileOf(chart, profection.timeLord).primaryHouses -
            profection.house
        val (denPass, _) = WesternTimingEngine.evaluate(chart, transitChart, today, avoided)
        assertFalse(denPass)
    }

    // ---- 5-Gate Convergence --------------------------------------------

    @Test
    fun fiveGatesAreScoredAndClamped() {
        val chart = fixtureChart()
        val report = ConvergenceEngine.evaluate(
            chart, question("marriage_promise"), AstrologySettings.DEFAULT, today
        )
        assertEquals(5, ConvergenceEngine.GATE_COUNT)
        assertEquals(5, report.gates.size)
        assertEquals(listOf(1, 2, 3, 4, 5), report.gates.map { it.index })
        assertTrue(report.passedCount in 0..5)
        assertEquals(report.gates.count { it.passed }, report.passedCount)
        // Without the ephemeris the transit gates say so instead of guessing.
        assertFalse(report.gate(3)!!.passed)
        assertTrue(report.gate(3)!!.detailEn.contains("unavailable"))
        assertFalse(report.gate(4)!!.passed)
        assertTrue(report.gate(4)!!.detailEn.contains("ephemeris"))
        assertTrue(report.gate(4)!!.detailTa.isNotBlank())
        // Boundary gate: the fixture's Sub-Sub margin makes it fail.
        assertFalse(report.gate(5)!!.passed)
        // Badges are bilingual and never claim certainty.
        assertTrue(report.badge(false).endsWith("/5 Systems Agree"))
        assertTrue(report.badge(true).contains("/5"))
        assertTrue(report.badge(true).contains("ஒத்துப்போகின்றன"))
        assertTrue(report.summaryEn.contains("①"))
        assertTrue(report.summaryEn.contains("⑤"))
        assertTrue(report.summaryTa.contains("⑤"))
        assertTrue(ConvergenceEngine.CERTAINTY_NOTE_EN.contains("not a guarantee"))
        assertTrue(ConvergenceEngine.CERTAINTY_NOTE_TA.contains("உறுதி அல்ல"))
    }

    @Test
    fun aComfortableChartPassesTheBoundaryGate() {
        // Lagna 100°: Sub-Lord margin 0.333° and Sub-Sub margin 0.111°.
        val chart = withLagna(fixtureChart(), 100.0)
        val report = ConvergenceEngine.evaluate(
            chart, question("marriage_promise"), AstrologySettings.DEFAULT, today
        )
        val gate = report.gate(5)!!
        assertTrue(gate.detailEn, gate.passed)
        assertFalse(report.boundary.isBoundarySensitive)
    }

    @Test
    fun gateScoreCanNeverExceedFive() {
        val chart = fixtureChart()
        val boundary = BoundarySensitivityEngine.analyse(chart)
        val gate = ConvergenceEngine.GateResult(1, "a", "b", true, "", "")
        val inflated = ConvergenceEngine.Report(gates = listOf(gate, gate, gate, gate, gate, gate), boundary = boundary)
        assertEquals(5, inflated.passedCount)
        assertTrue(inflated.badge(false).startsWith("5/5"))
        val none = ConvergenceEngine.Report(gates = emptyList(), boundary = boundary)
        assertEquals(0, none.passedCount)
        assertTrue(none.badge(false).startsWith("0/5"))
    }

    @Test
    fun transitSnapshotBuildsAnEphemerisFreeChart() {
        val chart = fixtureChart()
        // Ketu is not supplied: the engine must derive it from Rahu.
        val provider: (Graha, Instant) -> Double? = { graha, _ ->
            if (graha == Graha.KETU) null else 30.0 * (graha.ordinal % 12) + 7.0
        }
        val snapshot = ConvergenceEngine.transitSnapshot(
            chart, Instant.parse("2026-12-30T06:30:00Z"), provider
        )
        assertNotNull(snapshot)
        assertEquals(chart.input, snapshot!!.input)
        assertEquals(chart.cuspsSidereal, snapshot.cuspsSidereal)
        assertTrue(snapshot.planets.count { it.graha in Names.GRAHAS_9 } >= 8)
        assertEquals(
            AstroMath.normalize360(snapshot.planet(Graha.RAHU).siderealLon + 180.0),
            snapshot.planet(Graha.KETU).siderealLon,
            1e-9
        )
        // Fewer than five grahas: refuse rather than invent.
        val thin: (Graha, Instant) -> Double? = { graha, _ ->
            if (graha == Graha.SUN) 10.0 else null
        }
        assertNull(ConvergenceEngine.transitSnapshot(chart, Instant.EPOCH, thin))
    }

    @Test
    fun brainAnswerCarriesTheFiveGateBadge() {
        val chart = fixtureChart()
        val answer = KpBrainEngine.answer(
            chart, question("marriage_promise"), AstrologySettings.DEFAULT, today
        )
        assertTrue(answer.convergenceGatesPassed in 0..5)
        assertTrue(answer.convergenceSummaryEn.contains("KP 4-Step"))
        assertTrue(answer.convergenceSummaryTa.isNotBlank())
        assertTrue(answer.confidence in 35..95)
        // The fixture is boundary-sensitive: the warnings must reach the card.
        assertTrue(answer.boundaryWarningsEn.isNotEmpty())
        assertEquals(answer.boundaryWarningsEn.size, answer.boundaryWarningsTa.size)
        // Defaults keep older callers binary-compatible.
        val bare = answer.copy(
            convergenceGatesPassed = 0,
            convergenceSummaryEn = "",
            convergenceSummaryTa = "",
            boundaryWarningsEn = emptyList(),
            boundaryWarningsTa = emptyList()
        )
        assertEquals(0, bare.convergenceGatesPassed)
        assertTrue(bare.boundaryWarningsEn.isEmpty())
    }

    @Test
    fun todayForecastAlsoGetsConvergenceGates() {
        val chart = fixtureChart()
        val answer = KpBrainEngine.answer(
            chart, question("today_forecast"), AstrologySettings.DEFAULT, today
        )
        assertTrue(answer.convergenceSummaryEn.contains("Boundary"))
        assertTrue(answer.convergenceGatesPassed in 0..5)
    }

    // ---- helpers -------------------------------------------------------

    /** Chart whose transiting [graha] sits at [lon] (others stay natal). */
    private fun transit(chart: ChartResult, graha: Graha, lon: Double): ChartResult =
        chart.copy(
            planets = chart.planets.map {
                if (it.graha == graha) position(graha, lon) else it
            }
        )
}
