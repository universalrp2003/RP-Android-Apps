package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.PlanetPosition
import com.universalrp.rpastrology.ui.keyDateRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * KP Brain (owner 0.8.0): catalog, bilingual intent matching, the
 * 5-layer answer on the Ramesh fixture chart, Punarphoo parity with
 * the Marriage detector, transit/Chandrashtamam logic with an
 * injected synthetic transit provider (no native ephemeris here).
 */
class KpBrainEngineTest {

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

    private fun question(id: String) = KpBrainEngine.QUESTIONS.first { it.id == id }

    private val today: LocalDate = LocalDate.of(2026, 12, 27)

    @Test
    fun catalogHas35PlusQuestionsAcrossAllCategories() {
        assertTrue("count=${KpBrainEngine.QUESTIONS.size}", KpBrainEngine.QUESTIONS.size in 35..40)
        assertEquals(7, KpBrainEngine.CATEGORIES.size)
        for (cat in 0..6) {
            assertTrue("category $cat", KpBrainEngine.QUESTIONS.any { it.category == cat })
        }
        assertEquals(setOf(2, 7, 11), question("marriage_promise").favHouses)
        assertEquals(7, question("marriage_promise").primaryCusp)
        assertEquals(setOf(2, 5, 11), question("child_promise").favHouses)
        assertEquals(setOf(6, 8, 12), question("health_vulnerability").denHouses)
        // Owner 0.8.1: risk questions are flagged and never "Strong Yoga".
        for (riskId in listOf("health_vulnerability", "surgery_windows", "accident_risk", "speculation")) {
            assertTrue(riskId, question(riskId).isRiskQuestion)
        }
        assertTrue(!question("marriage_promise").isRiskQuestion)
        assertTrue(!question("recovery").isRiskQuestion)
        // Every question carries both language titles and keywords.
        for (q in KpBrainEngine.QUESTIONS) {
            assertTrue(q.titleEn.isNotBlank() && q.titleTa.isNotBlank())
            assertTrue(q.keywords.isNotEmpty())
        }
    }

    @Test
    fun intentMatchingEnglishAndTamil() {
        assertEquals("marriage_promise", KpBrainEngine.matchQuestion("When will my marriage happen?")?.id)
        assertEquals("foreign_trip", KpBrainEngine.matchQuestion("வெளிநாட்டுப் பயணம் எப்போது வரும்?")?.id)
        assertEquals("debt_clearance", KpBrainEngine.matchQuestion("கடன் தீர்வு ஆகுமா?")?.id)
        assertEquals("govt_job", KpBrainEngine.matchQuestion("அரசு வேலை வாய்ப்பு?")?.id)
        assertNull(KpBrainEngine.matchQuestion(""))
        assertNull(KpBrainEngine.matchQuestion("zzzqqq"))
    }

    @Test
    fun genericAnswerIsCompleteAndGrounded() {
        val chart = fixtureChart()
        val ans = KpBrainEngine.answer(
            chart, question("marriage_promise"), AstrologySettings.DEFAULT, today
        )
        assertTrue(ans.confidence in 35..95)
        assertEquals(4, ans.proofEn.size)
        assertEquals(4, ans.proofTa.size)
        assertTrue(ans.proofEn[0].contains("7th cusp chain"))
        assertTrue(ans.proofTa[1].contains("ஆம் பாவ உபநாதன்"))
        assertTrue(ans.explanationEn.contains("favorable weight"))
        // Clear-answer hero fields: plain language, no jargon/weights.
        assertTrue(ans.clearVerdictEn.isNotBlank() && ans.clearVerdictTa.isNotBlank())
        assertTrue(ans.clearLevel in 0..2)
        assertTrue(!ans.plainEn.contains("weight"))
        assertTrue(!ans.plainEn.contains("CSL"))
        assertTrue(!ans.plainTa.contains("Shadbala"))
        assertTrue(!ans.plainTa.contains("weight"))
        assertTrue(ans.explanationTa.isNotBlank())
        assertTrue(ans.strengthEn.contains("SAV"))
        // No transit provider injected: graceful unavailable note.
        assertTrue(ans.transitEn.contains("unavailable"))
        // Windows: at most 5, chronological, well-formed.
        assertTrue(ans.windows.size <= 5)
        assertEquals(ans.windows.sortedBy { it.start }, ans.windows)
        for (w in ans.windows) {
            assertTrue(!w.end.isBefore(w.start))
            assertTrue(!w.start.isBefore(today))
        }
        assertEquals(4, ans.currentChain.size)
    }

    @Test
    fun punarphooQuestionMatchesMarriageDetectorBothWays() {
        val chart = fixtureChart()
        val ans = KpBrainEngine.answer(
            chart, question("marriage_delay"), AstrologySettings.DEFAULT, today
        )
        val present = KpSignificatorEngine.hasPunarphoo(chart)
        assertTrue(ans.explanationEn.contains(if (present) "PRESENT" else "No Punarphoo"))

        // Saturn in Hasta (Moon star, lon 165) -> Punarphoo Present,
        // the exact Marriage-detector result.
        val moonSat = chart.copy(
            planets = chart.planets.map { p ->
                if (p.graha == Graha.SATURN) fixturePosition(Graha.SATURN, 165.0, 0.1) else p
            }
        )
        assertTrue(KpSignificatorEngine.hasPunarphoo(moonSat))
        val ans2 = KpBrainEngine.answer(
            moonSat, question("marriage_delay"), AstrologySettings.DEFAULT, today
        )
        assertTrue(ans2.explanationEn.contains("PRESENT"))
        // Promise downgraded exactly one grade by the dosham.
        val generic = KpBrainEngine.answer(
            moonSat, question("marriage_promise"), AstrologySettings.DEFAULT, today
        )
        val expected = when (generic.promise) {
            BrainPromise.STRONG -> BrainPromise.MODERATE
            else -> BrainPromise.WEAK
        }
        assertEquals(expected, ans2.promise)
        assertTrue(ans2.explanationTa.contains("புனர்பூ தோஷம்"))
    }

    @Test
    fun transitImpactWithFakeProviderDetectsChandrashtamam() {
        val chart = fixtureChart()
        val natalMoonSign = chart.moon.signIndex // Sagittarius (8)
        val chandraLon = ((natalMoonSign + 7) % 12) * 30.0 + 10.0 // 8th sign
        val provider: (Graha, Instant) -> Double? = { g, _ ->
            when (g) {
                Graha.MOON -> chandraLon
                Graha.JUPITER -> 140.0
                Graha.SATURN -> 320.0
                Graha.RAHU -> 20.0
                Graha.SUN -> 260.0
                else -> null
            }
        }
        val ans = KpBrainEngine.answer(
            chart, question("transit_impact"), AstrologySettings.DEFAULT, today,
            siderealLonAt = provider
        )
        assertEquals(BrainPromise.WEAK, ans.promise)
        assertTrue(ans.explanationEn.contains("Chandrashtamam is running NOW"))
        assertTrue(ans.transitEn.contains("Jupiter"))
        // BAV bindus are reported for supplied transits.
        assertTrue(ans.transitEn.contains("BAV"))
    }

    @Test
    fun currentDbasAndFieldsSpecialsAnswer() {
        val chart = fixtureChart()
        val cur = KpBrainEngine.answer(
            chart, question("current_dbas"), AstrologySettings.DEFAULT, today
        )
        assertEquals(4, cur.currentChain.size)
        assertTrue(cur.explanationEn.contains("Running now: Dasha"))
        assertTrue(cur.explanationTa.contains("தற்போது ஓடுவது"))

        val fields = KpBrainEngine.answer(
            chart, question("career_fields"), AstrologySettings.DEFAULT, today
        )
        assertTrue(fields.explanationEn.contains("Career fields indicated"))
        assertTrue(fields.explanationTa.contains("துறைகள்"))

        val love = KpBrainEngine.answer(
            chart, question("love_arranged"), AstrologySettings.DEFAULT, today
        )
        assertTrue(
            love.explanationEn.contains("house weight") && love.explanationEn.contains("7th CSL chain")
        )
    }

    @Test
    fun riskQuestionsUseCautionFramingNeverStrongYoga() {
        val chart = fixtureChart()
        for (riskId in listOf("accident_risk", "surgery_windows", "health_vulnerability", "speculation")) {
            val ans = KpBrainEngine.answer(
                chart, question(riskId), AstrologySettings.DEFAULT, today
            )
            assertTrue(riskId, ans.clearVerdictEn !in listOf("Yes — Strong Promise", ""))
            assertTrue(
                riskId,
                ans.clearVerdictEn in listOf("Low Risk (Safe)", "Moderate Caution", "High Caution")
            )
            assertTrue(!ans.clearVerdictTa.contains("வலுவான யோகம்"))
            assertTrue(ans.plainEn.contains("caution periods"))
        }
        // Accident (favorable = good houses). Owner 0.8.4: the
        // risk level derives from the calibrated safety %
        // (>=75 Green, 45-74 Amber, <45 Red), not the promise alone.
        val acc = KpBrainEngine.answer(
            chart, question("accident_risk"), AstrologySettings.DEFAULT, today
        )
        assertEquals(KpBrainNarrator.riskLevelForPct(acc.confidence), acc.clearLevel)
    }

    @Test
    fun tamilStrengthLabelsAreLocalized() {
        val chart = fixtureChart()
        val totals = Names.GRAHAS_9.associateWith { 120.0 }
        val ans = KpBrainEngine.answer(
            chart, question("marriage_promise"), AstrologySettings.DEFAULT, today,
            shadbalaTotals = totals
        )
        assertTrue(ans.strengthEn.contains("Shadbala"))
        assertTrue(ans.strengthTa.contains("ஷட்பலம்"))
        assertTrue(!ans.strengthTa.contains("Shadbala"))
        assertTrue(!ans.strengthTa.contains("untenanted"))
        assertTrue(!ans.strengthTa.contains("retrograde"))
    }

    @Test
    fun choiceQuestionsShowDirectVerdicts() {
        val chart = fixtureChart()
        val jobAns = KpBrainEngine.answer(
            chart, question("job_vs_business"), AstrologySettings.DEFAULT, today
        )
        assertTrue(
            jobAns.clearVerdictEn in setOf(
                "Job Favored", "Business Favored", "Both Job & Business Balanced"
            )
        )
        assertTrue(
            jobAns.clearVerdictTa in setOf(
                "வேலை சிறந்தது", "தொழில் சிறந்தது", "வேலை & தொழில் இரண்டும் சமம்"
            )
        )
        assertTrue(!jobAns.clearVerdictEn.contains("Strong"))
        assertTrue(jobAns.plainEn.isNotBlank() && jobAns.plainTa.isNotBlank())
        assertEquals(jobAns.clearVerdictEn == "Job Favored", jobAns.clearVerdictTa == "வேலை சிறந்தது")

        val loveAns = KpBrainEngine.answer(
            chart, question("love_arranged"), AstrologySettings.DEFAULT, today
        )
        assertTrue(
            loveAns.clearVerdictEn in setOf(
                "Love Marriage Favored", "Arranged Marriage Favored", "Love-cum-Arranged"
            )
        )
        assertTrue(
            loveAns.clearVerdictTa in setOf(
                "காதல் திருமண யோகம்", "ஏற்பாட்டுத் திருமண யோகம்", "காதல்-ஏற்பாடு கலப்பு"
            )
        )
        assertTrue(!loveAns.clearVerdictEn.contains("Strong"))
    }

    @Test
    fun keyDateRangeSameMonthIsClean() {
        assertEquals(
            "13–28 Dec 2027",
            keyDateRange(LocalDate.of(2027, 12, 13), LocalDate.of(2027, 12, 28), false)
        )
        assertEquals(
            "Dec 2027 – Jan 2028",
            keyDateRange(LocalDate.of(2027, 12, 13), LocalDate.of(2028, 1, 5), false)
        )
        val ta = keyDateRange(LocalDate.of(2027, 12, 13), LocalDate.of(2027, 12, 28), true)
        assertTrue(ta.startsWith("13–28 "))
        assertTrue(ta.endsWith("2027"))
    }

    @Test
    fun scannerWindowsStayInRange() {
        val chart = fixtureChart()
        val windows = KpBrainEngine.scanWindows(
            chart, AstrologySettings.DEFAULT,
            fav = setOf(2, 7, 11), den = setOf(1, 6, 10),
            from = today, to = today.plusYears(10), limit = 5
        )
        assertTrue(windows.size <= 5)
        for (w in windows) {
            assertTrue(w.score > 0)
            assertTrue(!w.start.isBefore(today))
            assertTrue(!w.end.isAfter(today.plusYears(10)))
            // Antara granularity: never a merged multi-year span.
            val days = w.end.toEpochDay() - w.start.toEpochDay()
            assertTrue("window days=$days", days in 0..1200)
        }
    }

    @Test
    fun riskSafetyThresholdsCalibrated() {
        assertEquals(0, KpBrainNarrator.riskLevelForPct(75))
        assertEquals(0, KpBrainNarrator.riskLevelForPct(95))
        assertEquals(1, KpBrainNarrator.riskLevelForPct(74))
        assertEquals(1, KpBrainNarrator.riskLevelForPct(45))
        assertEquals(2, KpBrainNarrator.riskLevelForPct(44))
        // Every risk answer's level matches its displayed safety %.
        val chart = fixtureChart()
        for (riskId in listOf("accident_risk", "surgery_windows", "health_vulnerability", "speculation")) {
            val ans = KpBrainEngine.answer(
                chart, question(riskId), AstrologySettings.DEFAULT, today
            )
            assertEquals(riskId, KpBrainNarrator.riskLevelForPct(ans.confidence), ans.clearLevel)
        }
    }

    @Test
    fun punarpuRameshShowsAmberBannerAndHastaReason() {
        val chart = fixtureChart() // Ramesh: Saturn in Hasta (Moon's star)
        val reasons = KpBrainNarrator.punarphooReasons(chart)
        assertTrue(reasons.any { it.first.contains("Hasta") })
        val ans = KpBrainEngine.answer(
            chart, question("marriage_delay"), AstrologySettings.DEFAULT, today
        )
        assertEquals("Punarpu Dosham Present (Delay / Extra Steps)", ans.clearVerdictEn)
        assertEquals("புனர்பூ தோஷம் உள்ளது (தாமதம் / கூடுதல் முயற்சி)", ans.clearVerdictTa)
        assertEquals(1, ans.clearLevel)
        assertTrue(ans.plainEn.contains("NOT deny marriage"))
    }

    @Test
    fun secondMarriageStrictRuleDefaultsToStability() {
        val chart = fixtureChart()
        val ans = KpBrainEngine.answer(
            chart, question("second_marriage"), AstrologySettings.DEFAULT, today
        )
        assertTrue(
            ans.clearVerdictEn in setOf(
                "No — First Marriage Stability Indicated",
                "Second Marriage Indicated"
            )
        )
        if (ans.clearVerdictEn.startsWith("No")) {
            assertEquals(0, ans.clearLevel)
            assertEquals("இல்லை — முதல் திருமணமே நிலைக்கும்", ans.clearVerdictTa)
        } else {
            assertEquals(1, ans.clearLevel)
        }
        // Pure rule: weak separation (only house 6 at level A) can
        // never indicate second marriage.
        val hsWeak = KpSignificatorEngine.HouseSignificators(
            7, listOf(Graha.MARS), emptyList(), listOf(Graha.JUPITER), emptyList(), Graha.MARS
        )
        val allDummy = (1..12).map { h ->
            if (h == 7) hsWeak else KpSignificatorEngine.HouseSignificators(
                h, emptyList(), emptyList(), emptyList(), emptyList(), Graha.SUN
            )
        }
        val res = KpBrainNarrator.secondMarriageCheck(
            hsWeak, listOf(Graha.MARS, Graha.JUPITER, Graha.SUN), 0, allDummy
        )
        assertTrue(!res.indicated)
    }

    @Test
    fun transitDec27RameshIsChandrashtamamNaidhana() {
        val chart = fixtureChart()
        val provider: (Graha, Instant) -> Double? = { g, _ ->
            when (g) {
                Graha.MOON -> 110.0 // Cancer / Ashlesha
                Graha.SATURN -> 320.0
                Graha.JUPITER -> 140.0
                Graha.RAHU -> 20.0
                Graha.SUN -> 260.0
                else -> null
            }
        }
        val ans = KpBrainEngine.answer(
            chart, question("transit_impact"), AstrologySettings.DEFAULT, today,
            siderealLonAt = provider
        )
        assertEquals(2, ans.clearLevel)
        assertTrue(ans.clearVerdictTa.contains("சந்திராஷ்டமம்"))
        assertTrue(ans.clearVerdictTa.contains("நைதனம்"))
        assertTrue(ans.windows.isEmpty())
    }

    @Test
    fun careerFieldsAndGovtSpecialistsAnswer() {
        val best = KpBrainNarrator.bestCareerFields(listOf(Graha.MERCURY, Graha.JUPITER))
        assertTrue(best.fieldsEn.contains("IT & Software"))
        assertTrue(best.fieldsEn.contains("Finance & Banking"))
        assertTrue(best.styleEn.contains("Consulting"))

        val chart = fixtureChart()
        val fields = KpBrainEngine.answer(
            chart, question("career_fields"), AstrologySettings.DEFAULT, today
        )
        assertTrue(fields.plainEn.contains("strongest career fields"))
        assertTrue(fields.plainEn.contains("Best work style"))

        val govt = KpBrainEngine.answer(
            chart, question("govt_job"), AstrologySettings.DEFAULT, today
        )
        assertTrue(
            govt.clearVerdictEn in setOf(
                "Govt Indication Weak", "Moderate Govt Indication", "Strong Govt Indication"
            )
        )
    }

    @Test
    fun currentPeriodShowsChainAndActivatedAreas() {
        val chart = fixtureChart()
        val cur = KpBrainEngine.answer(
            chart, question("current_dbas"), AstrologySettings.DEFAULT, today
        )
        assertTrue(cur.clearVerdictEn.startsWith("Running:"))
        assertTrue(cur.narratorEn.any { it.contains("Prioritize this month") })
        assertTrue(cur.narratorEn.any { it.contains("Avoid this month") })
        assertTrue(cur.plainEn.contains("Activated strongly now"))
    }

    @Test
    fun nearAndPeakWindowsSplit() {
        val chart = fixtureChart()
        val ans = KpBrainEngine.answer(
            chart, question("marriage_promise"), AstrologySettings.DEFAULT, today
        )
        val near = ans.windows.filter { it.kind == "near" }
        val peak = ans.windows.filter { it.kind == "peak" }
        assertTrue("near=${near.size}", near.size <= 2)
        assertTrue("peak=${peak.size}", peak.size <= 3)
        assertTrue(ans.windows.size <= 5)
        for (w in near) {
            assertTrue(!w.start.isAfter(today.plusMonths(24)))
        }
        for (w in peak) {
            assertTrue(!w.start.isAfter(today.plusYears(10)))
        }
        assertEquals(ans.windows.sortedBy { it.start }, ans.windows)
    }

    @Test
    fun next12ForecastSegments() {
        val chart = fixtureChart()
        val ans = KpBrainEngine.answer(
            chart, question("next12"), AstrologySettings.DEFAULT, today
        )
        assertTrue("forecast=${ans.forecastEn.size}", ans.forecastEn.size in 2..5)
        assertTrue(ans.forecastEn.all { it.contains(": ") })
        assertEquals(ans.forecastTa.size, ans.forecastEn.size)
        assertTrue(ans.windows.all { it.kind != "peak" })
        val segments = KpBrainNarrator.forecastSegments(chart, AstrologySettings.DEFAULT, today)
        assertTrue("segments=${segments.size}", segments.size in 2..5)
        assertEquals(today, segments.first().start)
        for (seg in segments) {
            assertTrue(!seg.end.isBefore(seg.start))
            assertTrue(seg.themeEn.isNotBlank() && seg.themeTa.isNotBlank())
        }
    }

    @Test
    fun freeTextYearIsEvaluated() {
        assertEquals(2028, KpBrainNarrator.extractYear("Will I get a job in 2028?"))
        assertEquals(2027, KpBrainNarrator.extractYear("2027ல் என்ன நடக்கும்?"))
        assertNull(KpBrainNarrator.extractYear("no year mentioned"))
        val chart = fixtureChart()
        val ans = KpBrainEngine.answer(
            chart, question("job_promise"), AstrologySettings.DEFAULT, today,
            requestedYear = 2028
        )
        assertTrue(ans.narratorEn.any { it.contains("2028") })
        assertTrue(ans.narratorTa.any { it.contains("2028") })
    }

    @Test
    fun ageAwareLifeStageFraming() {
        val chart = fixtureChart() // born 1981; test today 2026 -> age 45
        val marriage = KpBrainEngine.answer(
            chart, question("marriage_promise"), AstrologySettings.DEFAULT, today
        )
        assertTrue(marriage.plainEn.contains("life stage"))
        assertTrue(marriage.plainTa.contains("இந்த வயதில்"))
        val child = KpBrainEngine.answer(
            chart, question("child_promise"), AstrologySettings.DEFAULT, today
        )
        assertTrue(child.plainEn.contains("life stage"))
    }

    @Test
    fun narratorLinesAreDynamic() {
        val chart = fixtureChart()
        val ans = KpBrainEngine.answer(
            chart, question("job_promise"), AstrologySettings.DEFAULT, today
        )
        // Ruling planet(s) named + current-period support + guidance.
        assertTrue(ans.narratorEn.any { it.contains("house") })
        assertTrue(ans.narratorEn.size >= 3)
        assertTrue(ans.narratorTa.any { it.contains("வழிநடத்துகிறது") })
    }
}
