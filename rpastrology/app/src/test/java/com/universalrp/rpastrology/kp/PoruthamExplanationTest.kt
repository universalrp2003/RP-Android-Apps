package com.universalrp.rpastrology.kp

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
 * 0.8.23: bilingual plain-language Porutham explanations + Overall
 * verdict. Covers strong, mixed (Lagna 6/8 + Star 4/10 + mutual
 * Punarpu + 8/10) and Rajju/Vedha-fail cases, and pins the
 * unambiguous Rajju/Vedha header labels in both languages.
 */
class PoruthamExplanationTest {

    // ---------- helpers ----------

    private fun fakeReport(
        score: Double,
        rajjuMet: Boolean,
        vedhaMet: Boolean,
        missed: List<String> = emptyList()
    ): PoruthamEngine.Report {
        val keys = listOf(
            "dina", "gana", "mahendra", "stree", "yoni", "rasi",
            "rasiAthipathi", "vashya", "rajju", "vedha"
        )
        val rows = keys.map { key ->
            val status = when {
                key == "rajju" -> if (rajjuMet) PoruthamEngine.Status.MATCH else PoruthamEngine.Status.MISMATCH
                key == "vedha" -> if (vedhaMet) PoruthamEngine.Status.MATCH else PoruthamEngine.Status.MISMATCH
                key in missed -> PoruthamEngine.Status.MISMATCH
                else -> PoruthamEngine.Status.MATCH
            }
            PoruthamEngine.PoruthamRow(
                key = key,
                nameEn = key, nameTa = key,
                status = status,
                detailEn = "detail", detailTa = "விவரம்",
                score = when (status) {
                    PoruthamEngine.Status.MATCH -> 1.0
                    PoruthamEngine.Status.PARTIAL -> 0.5
                    PoruthamEngine.Status.MISMATCH -> 0.0
                },
                explanationEn = "Plain English explanation for $key",
                explanationTa = "தமிழ் விளக்கம் $key"
            )
        }
        return PoruthamEngine.Report(rows, score, rajjuMet, vedhaMet)
    }

    private fun fakeStellar(
        lagnaM2F: Int, lagnaF2M: Int, starM2F: Int, starF2M: Int,
        rel579Male: List<Graha> = listOf(Graha.VENUS),
        rel6812Male: List<Graha> = listOf(Graha.SATURN),
        rel579Female: List<Graha> = listOf(Graha.JUPITER),
        rel6812Female: List<Graha> = emptyList()
    ): PoruthamEngine.StellarReport = PoruthamEngine.StellarReport(
        maleLagnaSign = 0, femaleLagnaSign = 5,
        maleMoonSign = 0, femaleMoonSign = 3,
        lagnaCountMaleToFemale = lagnaM2F, lagnaCountFemaleToMale = lagnaF2M,
        starCountMaleToFemale = starM2F, starCountFemaleToMale = starF2M,
        blessings = listOf(
            PoruthamEngine.BlessingRow(
                "7th Bhava", "7-ஆம் பாவம்", "2, 7", "7, 11",
                "7th bhava — marriage stability", "7-ஆம் பாவம் — திருமண உறுதி"
            )
        ),
        rel579Male = rel579Male, rel579Female = rel579Female,
        rel6812Male = rel6812Male, rel6812Female = rel6812Female
    )

    private fun fakeKp(
        punMale: Boolean, punFemale: Boolean, syncYears: List<String> = emptyList()
    ): PoruthamEngine.KpReport {
        val (noteEn, noteTa) = PoruthamEngine.punarpuExplanation(
            punMale, punFemale, syncYears.isNotEmpty()
        )
        return PoruthamEngine.KpReport(
            maleCsl7 = Graha.VENUS, femaleCsl7 = Graha.MARS,
            maleCsl5 = Graha.JUPITER, femaleCsl5 = Graha.MOON,
            maleCsl11 = Graha.MERCURY, femaleCsl11 = Graha.VENUS,
            punarpuMale = punMale, punarpuFemale = punFemale,
            syncWindowsEn = syncYears, syncWindowsTa = syncYears,
            verdictEn = "verdict en", verdictTa = "verdict ta",
            maleCsl7Houses = listOf(2, 7), femaleCsl7Houses = listOf(6, 8),
            maleCsl5Houses = listOf(5, 9), femaleCsl5Houses = listOf(12),
            maleCsl11Houses = listOf(11), femaleCsl11Houses = listOf(5, 12),
            punarpuNoteEn = noteEn, punarpuNoteTa = noteTa
        )
    }

    private fun assertAllBilingual(summary: PoruthamEngine.OverallSummary) {
        assertTrue(summary.verdictEn.isNotBlank())
        assertTrue(summary.verdictTa.isNotBlank())
        assertTrue(summary.strengthsEn.isNotEmpty())
        assertTrue(summary.strengthsTa.isNotEmpty())
        assertTrue(summary.strengthsEn.all { it.isNotBlank() })
        assertTrue(summary.strengthsTa.all { it.isNotBlank() })
        assertTrue(summary.watchoutsEn.isNotEmpty())
        assertTrue(summary.watchoutsTa.isNotEmpty())
        assertTrue(summary.watchoutsEn.all { it.isNotBlank() })
        assertTrue(summary.watchoutsTa.all { it.isNotBlank() })
        assertTrue(summary.interpretationEn.length > 80)
        assertTrue(summary.interpretationTa.length > 80)
    }

    // ---------- unambiguous gate labels ----------

    @Test
    fun rajjuVedhaLabelsAreUnambiguousInBothLanguages() {
        assertEquals("ரஜ்ஜு பொருத்தம் உண்டு", PoruthamEngine.rajjuLabel(true, true))
        assertEquals("ரஜ்ஜு தோஷம்", PoruthamEngine.rajjuLabel(false, true))
        assertEquals("வேத தோஷம் இல்லை", PoruthamEngine.vedhaLabel(true, true))
        assertEquals("வேத தோஷம் உள்ளது", PoruthamEngine.vedhaLabel(false, true))
        assertEquals("Rajju OK", PoruthamEngine.rajjuLabel(true, false))
        assertEquals("Same Rajju", PoruthamEngine.rajjuLabel(false, false))
        assertEquals("No Vedha", PoruthamEngine.vedhaLabel(true, false))
        assertEquals("Vedha Present", PoruthamEngine.vedhaLabel(false, false))
        // The ambiguous string must never appear again.
        for (met in listOf(true, false)) {
            assertFalse(PoruthamEngine.vedhaLabel(met, true).contains("வேதம் உண்டு"))
            assertFalse(PoruthamEngine.rajjuLabel(met, true).contains("வேதம்"))
        }
        // vedhaMet == true means NO vedha: same-star match prints இல்லை.
        val sameStar = PoruthamEngine.match(0, 0, 0, 0)
        assertTrue(sameStar.vedhaMet)
        assertEquals("வேத தோஷம் இல்லை", PoruthamEngine.vedhaLabel(sameStar.vedhaMet, true))
        assertFalse(sameStar.rajjuMet)
        assertEquals("ரஜ்ஜு தோஷம்", PoruthamEngine.rajjuLabel(sameStar.rajjuMet, true))
    }

    @Test
    fun everyTenPoruthamRowHasBilingualExplanation() {
        val reports = listOf(
            PoruthamEngine.match(0, 0, 0, 0),
            PoruthamEngine.match(3, 1, 14, 6), // vedha pair
            PoruthamEngine.match(5, 2, 20, 8)
        )
        for (report in reports) {
            assertEquals(10, report.rows.size)
            for (row in report.rows) {
                assertTrue("${row.key} en blank", row.explanationEn.isNotBlank())
                assertTrue("${row.key} ta blank", row.explanationTa.isNotBlank())
            }
            assertTrue(PoruthamEngine.tenPoruthamPracticalNote(report, false).isNotBlank())
            assertTrue(PoruthamEngine.tenPoruthamPracticalNote(report, true).isNotBlank())
            assertTrue(PoruthamEngine.gatesLine(report, false).contains("Rajju"))
            assertTrue(PoruthamEngine.gatesLine(report, true).contains("ரஜ்ஜு"))
        }
    }

    // ---------- house distance + element meanings ----------

    @Test
    fun houseDistanceMeaningsCoverTrineKendraUpachayaAndFriction() {
        assertTrue(PoruthamEngine.houseDistanceMeaning(5, false).contains("trine"))
        assertTrue(PoruthamEngine.houseDistanceMeaning(5, true).contains("திரிகோணம்"))
        assertTrue(PoruthamEngine.houseDistanceMeaning(9, false).contains("trine"))
        assertTrue(PoruthamEngine.houseDistanceMeaning(4, false).contains("kendra"))
        assertTrue(PoruthamEngine.houseDistanceMeaning(10, true).contains("கேந்திரம்"))
        assertTrue(PoruthamEngine.houseDistanceMeaning(3, false).contains("upachaya"))
        assertTrue(PoruthamEngine.houseDistanceMeaning(11, true).contains("உபசயம்"))
        assertTrue(PoruthamEngine.houseDistanceMeaning(6, false).contains("shadashtaka"))
        assertTrue(PoruthamEngine.houseDistanceMeaning(8, true).contains("ஷடாஷ்டகம்"))
        assertTrue(PoruthamEngine.houseDistanceMeaning(2, false).contains("adjustment"))
        assertTrue(PoruthamEngine.houseDistanceMeaning(12, true).contains("சரிசெய்தல்"))
        for (c in 1..12) {
            assertTrue(PoruthamEngine.houseDistanceMeaning(c, false).isNotBlank())
            assertTrue(PoruthamEngine.houseDistanceMeaning(c, true).isNotBlank())
        }
    }

    @Test
    fun elementPairMeaningsAreBilingual() {
        val fireWaterEn = PoruthamEngine.elementPairMeaning(
            PanchangamEngine.Tatwa.FIRE, PanchangamEngine.Tatwa.WATER, false
        )
        val fireWaterTa = PoruthamEngine.elementPairMeaning(
            PanchangamEngine.Tatwa.FIRE, PanchangamEngine.Tatwa.WATER, true
        )
        assertTrue(fireWaterEn.contains("Fire"))
        assertTrue(fireWaterTa.contains("நெருப்பு"))
        assertTrue(
            PoruthamEngine.elementPairMeaning(
                PanchangamEngine.Tatwa.FIRE, PanchangamEngine.Tatwa.FIRE, false
            ).contains("Both Fire")
        )
        assertTrue(
            PoruthamEngine.elementPairMeaning(
                PanchangamEngine.Tatwa.WATER, PanchangamEngine.Tatwa.WATER, true
            ).contains("நீர்")
        )
    }

    // ---------- per-box explanations ----------

    @Test
    fun stellarExplanationMixedCaseExplainsStarHarmonyDespiteLagnaClash() {
        // Lagna 6/8 (both adverse), Star 4/10 (both supportive).
        val exp = PoruthamEngine.stellarExplanation(fakeStellar(6, 8, 4, 10))
        assertTrue(exp.lagnaMaleToFemaleEn.contains("shadashtaka"))
        assertTrue(exp.lagnaFemaleToMaleTa.contains("ஷடாஷ்டகம்"))
        assertTrue(exp.starMaleToFemaleEn.contains("kendra"))
        assertTrue(exp.starFemaleToMaleTa.contains("கேந்திரம்"))
        assertTrue(exp.lagnaElementEn.isNotBlank() && exp.lagnaElementTa.isNotBlank())
        assertTrue(exp.moonElementEn.isNotBlank() && exp.moonElementTa.isNotBlank())
        assertTrue(exp.summaryEn.contains("Moon-star harmony"))
        assertTrue(exp.summaryTa.contains("சந்திர-நட்சத்திர"))
    }

    @Test
    fun blessingsTakeawayAndRelationshipExplanationAreBilingual() {
        val st = fakeStellar(
            5, 9, 4, 10,
            rel579Male = listOf(Graha.VENUS, Graha.JUPITER),
            rel6812Male = listOf(Graha.JUPITER, Graha.SATURN),
            rel579Female = listOf(Graha.MOON),
            rel6812Female = listOf(Graha.MARS, Graha.RAHU)
        )
        val takeawayEn = PoruthamEngine.blessingsTakeaway(st, false)
        val takeawayTa = PoruthamEngine.blessingsTakeaway(st, true)
        assertTrue(takeawayEn.contains("Groom"))
        assertTrue(takeawayTa.contains("மணமகன்"))
        assertTrue(takeawayEn.contains("Bride"))
        assertTrue(takeawayTa.contains("மணமகள்"))

        val rel = PoruthamEngine.relationshipExplanation(st)
        assertEquals(listOf(Graha.JUPITER), rel.mixedMale)
        assertTrue(rel.mixedFemale.isEmpty())
        assertTrue(rel.headerEn.contains("5-7-11"))
        assertTrue(rel.headerEn.contains("6-8-12"))
        assertTrue(rel.headerTa.contains("அன்பு"))
        assertTrue(rel.headerTa.contains("கருத்து வேறுபாடு"))
        assertTrue(rel.takeawayEn.contains("Mixed"))
        assertTrue(rel.takeawayTa.contains("கலவை"))
    }

    @Test
    fun cslRolesAssessmentsAndPunarpuNotesAreBilingual() {
        assertTrue(PoruthamEngine.cslRole(7, false).contains("marriage stability"))
        assertTrue(PoruthamEngine.cslRole(7, true).contains("திருமண உறுதி"))
        assertTrue(PoruthamEngine.cslRole(5, false).contains("love"))
        assertTrue(PoruthamEngine.cslRole(5, true).contains("காதல்"))
        assertTrue(PoruthamEngine.cslRole(11, false).contains("fulfilment"))
        assertTrue(PoruthamEngine.cslRole(11, true).contains("நிறைவேற்றம்"))

        assertTrue(PoruthamEngine.cslAssessment(listOf(2, 11), false).contains("supports marriage"))
        assertTrue(PoruthamEngine.cslAssessment(listOf(2, 11), true).contains("ஆதரிக்கும்"))
        assertTrue(PoruthamEngine.cslAssessment(listOf(6, 8), false).contains("challenges"))
        assertTrue(PoruthamEngine.cslAssessment(listOf(6, 8), true).contains("சவால்"))
        assertTrue(PoruthamEngine.cslAssessment(listOf(5, 12), false).contains("mixed"))
        assertTrue(PoruthamEngine.cslAssessment(listOf(5, 12), true).contains("கலவை"))

        val (mutualEn, mutualTa) = PoruthamEngine.punarpuExplanation(true, true, true)
        assertTrue(
            mutualTa.contains("புனர்பூ தோஷம் என்பது ஜாதகத்தில் சந்திரன்–சனி தொடர்பால் ஏற்படும்")
        )
        assertFalse(mutualTa.contains("சந்திரனும் சனியும் இணைந்துள்ளன"))
        assertTrue(mutualEn.contains("BOTH"))
        assertTrue(mutualEn.contains("balances"))
        assertTrue(mutualTa.contains("பரஸ்பர"))
        val (oneSidedEn, oneSidedTa) = PoruthamEngine.punarpuExplanation(true, false, false)
        assertTrue(oneSidedEn.contains("ONE chart only"))
        assertTrue(oneSidedTa.contains("ஒரு ஜாதகத்தில் மட்டும்"))
        val (absentEn, absentTa) = PoruthamEngine.punarpuExplanation(false, false, false)
        assertTrue(absentEn.contains("absent"))
        assertTrue(absentTa.contains("இல்லை"))
        assertFalse(absentTa.contains("சந்திரனும் சனியும் இணைந்துள்ளன"))
        assertTrue(
            oneSidedTa.contains("புனர்பூ தோஷம் என்பது ஜாதகத்தில் சந்திரன்–சனி தொடர்பால் ஏற்படும்")
        )
    }

    // ---------- overall verdict synthesis ----------

    @Test
    fun overallMixedCaseIsModerateWithBilingualSynthesis() {
        // 8/10, Rajju+Vedha pass, Lagna 6/8, Star 4/10, mutual Punarpu.
        val ten = fakeReport(8.0, rajjuMet = true, vedhaMet = true, missed = listOf("dina"))
        val summary = PoruthamEngine.overallSummary(
            ten, fakeStellar(6, 8, 4, 10), fakeKp(true, true, listOf("2027"))
        )
        assertEquals(PoruthamEngine.OverallVerdictKind.MODERATE, summary.verdict)
        assertEquals("Moderate Match — Review Cautions", summary.verdictEn)
        assertEquals("நடுத்தர பொருத்தம் — கவனிக்க வேண்டியவை உண்டு", summary.verdictTa)
        assertEquals(summary.verdictTa, summary.verdict(true))
        assertEquals(summary.verdictEn, summary.verdict(false))
        assertFalse(summary.verdict(true).contains(" / "))
        assertFalse(summary.verdict(false).contains(" / "))
        // Practical-note phrasing (owner 0.8.23 fix).
        assertTrue(
            summary.interpretationTa.contains("இந்த இணை நன்றாகப் பொருந்தி வரக்கூடியது")
        )
        assertFalse(summary.interpretationTa.contains("இணை வேலை செய்யக்கூடியது"))
        assertEquals(2, summary.stellarFavourableCount)
        assertAllBilingual(summary)
        assertTrue(summary.watchoutsEn.any { it.contains("shadashtaka") })
        assertTrue(summary.watchoutsTa.any { it.contains("ஷடாஷ்டகம்") })
        assertTrue(summary.watchoutsEn.any { it.contains("adjustment, not rejection") })
        assertTrue(summary.strengthsEn.any { it.contains("Mutual Punarpu") })
        assertTrue(summary.strengthsTa.any { it.contains("பரஸ்பர புனர்பூ") })
        assertTrue(summary.interpretationEn.contains("8/10"))
        assertTrue(summary.interpretationEn.contains("Rajju OK"))
        assertTrue(summary.interpretationEn.contains("No Vedha"))
        assertTrue(summary.interpretationTa.contains("வேத தோஷம் இல்லை"))
        // Non-critical miss + critical gates pass -> practical note.
        assertTrue(
            PoruthamEngine.tenPoruthamPracticalNote(ten, false)
                .contains("adjustment points, not a rejection")
        )
        assertTrue(
            PoruthamEngine.tenPoruthamPracticalNote(ten, true).contains("நிராகரிப்புக்குக் காரணம் அல்ல")
        )
    }

    @Test
    fun overallStrongCaseIsStrongWithBilingualSynthesis() {
        val ten = fakeReport(9.0, rajjuMet = true, vedhaMet = true)
        val summary = PoruthamEngine.overallSummary(
            ten, fakeStellar(5, 9, 4, 10), fakeKp(false, false, listOf("2027", "2028"))
        )
        assertEquals(PoruthamEngine.OverallVerdictKind.STRONG, summary.verdict)
        assertEquals("Strong Match", summary.verdictEn)
        assertEquals("சிறந்த பொருத்தம்", summary.verdictTa)
        assertEquals(4, summary.stellarFavourableCount)
        assertAllBilingual(summary)
        assertTrue(summary.strengthsEn.any { it.contains("2027") })
        assertTrue(summary.interpretationEn.contains("both directions"))
    }

    @Test
    fun overallRajjuAndVedhaFailuresAreCaution() {
        val stellar = fakeStellar(5, 9, 4, 10)
        val kp = fakeKp(false, false, listOf("2027"))

        // Real engine report: same star -> Rajju fails even at good score.
        val rajjuFail = PoruthamEngine.match(0, 0, 0, 0)
        assertFalse(rajjuFail.rajjuMet)
        val rajjuSummary = PoruthamEngine.overallSummary(rajjuFail, stellar, kp)
        assertEquals(PoruthamEngine.OverallVerdictKind.CAUTION, rajjuSummary.verdict)
        assertEquals("பொருத்தம் குறைவு", rajjuSummary.verdictTa)
        assertAllBilingual(rajjuSummary)
        assertTrue(rajjuSummary.watchoutsEn.any { it.contains("Same Rajju") })
        assertTrue(rajjuSummary.watchoutsTa.any { it.contains("ரஜ்ஜு தோஷம்") })

        // Real engine report: vedha pair -> Vedha fails.
        val vedhaFail = PoruthamEngine.match(3, 1, 14, 6)
        assertFalse(vedhaFail.vedhaMet)
        val vedhaSummary = PoruthamEngine.overallSummary(vedhaFail, stellar, kp)
        assertEquals(PoruthamEngine.OverallVerdictKind.CAUTION, vedhaSummary.verdict)
        assertAllBilingual(vedhaSummary)
        assertTrue(vedhaSummary.watchoutsEn.any { it.contains("Vedha present") })
        assertTrue(vedhaSummary.watchoutsTa.any { it.contains("வேத தோஷம் உள்ளது") })
        assertTrue(
            PoruthamEngine.tenPoruthamPracticalNote(vedhaFail, false).contains("critical gates")
        )
        assertTrue(
            PoruthamEngine.tenPoruthamPracticalNote(vedhaFail, true).contains("முக்கிய வாயில்")
        )
    }

    @Test
    fun overallPdfPathWithoutStellarStillBilingual() {
        val summary = PoruthamEngine.overallSummary(
            fakeReport(9.0, rajjuMet = true, vedhaMet = true), null, null
        )
        assertEquals(PoruthamEngine.OverallVerdictKind.STRONG, summary.verdict)
        assertAllBilingual(summary)
        assertTrue(summary.interpretationEn.contains("10 poruthams alone"))
        assertTrue(summary.interpretationTa.contains("10-பொருத்தங்களை மட்டுமே"))
    }

    // ---------- integration over synthetic charts ----------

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

    private fun chart(name: String, ascLon: Double, moonLon: Double): ChartResult {
        fun at(offset: Double) = (ascLon + offset) % 360.0
        val rahuLon = at(120.0)
        val planets = listOf(
            position(Graha.SUN, at(10.0)),
            position(Graha.MOON, moonLon),
            position(Graha.MARS, at(140.0)),
            position(Graha.MERCURY, at(40.0)),
            position(Graha.JUPITER, at(200.0)),
            position(Graha.VENUS, at(80.0)),
            position(Graha.SATURN, at(260.0)),
            position(Graha.RAHU, rahuLon),
            position(Graha.KETU, (rahuLon + 180.0) % 360.0),
            position(Graha.URANUS, at(300.0)),
            position(Graha.NEPTUNE, at(320.0)),
            position(Graha.PLUTO, at(340.0))
        )
        val (balanceLord, balanceDays) = Vimshottari.balanceAtBirth(moonLon)
        val cusps = (0 until 12).map { (ascLon + it * 30.0) % 360.0 }
        return ChartResult(
            input = BirthInput(
                name = name,
                localDateTime = LocalDateTime.of(1990, 1, 1, 12, 0),
                zoneId = ZoneId.of("Asia/Kolkata"),
                latitudeDeg = 10.0, longitudeDeg = 77.0
            ),
            jdUt = 0.0, ayanamsaDeg = 0.0,
            planets = planets,
            ascendantSidereal = ascLon,
            cuspsSidereal = cusps,
            dashaBalanceLord = balanceLord,
            dashaBalanceDays = balanceDays
        )
    }

    @Test
    fun boxExplanationsFromRealReportsAreNonEmptyInBothLanguages() {
        // Mixed geometry: Lagna 6/8, Moon-star counts 4/10.
        val male = chart("Male", ascLon = 10.0, moonLon = 10.0)
        val female = chart("Female", ascLon = 160.0, moonLon = 100.0)
        val stellar = PoruthamEngine.stellar(male, female)
        assertEquals(6, stellar.lagnaCountMaleToFemale)
        assertEquals(8, stellar.lagnaCountFemaleToMale)
        assertEquals(4, stellar.starCountMaleToFemale)
        assertEquals(10, stellar.starCountFemaleToMale)

        // Box 2 meaning labels for every blessing row.
        assertEquals(8, stellar.blessings.size)
        for (row in stellar.blessings) {
            assertTrue("${row.nameEn} meaning en blank", row.meaningEn.isNotBlank())
            assertTrue("${row.nameEn} meaning ta blank", row.meaningTa.isNotBlank())
        }
        assertTrue(stellar.blessings[0].meaningTa.contains("திருமண உறுதி"))
        assertTrue(stellar.blessings[0].meaningEn.contains("marriage stability"))
        assertTrue(stellar.blessings[1].meaningTa.contains("காதல்"))
        assertTrue(stellar.blessings[2].meaningTa.contains("சுய பலம்"))
        assertTrue(stellar.blessings[3].meaningTa.contains("புத்திர பாக்கியம்"))
        assertTrue(stellar.blessings[4].meaningTa.contains("பாக்கியம்"))
        assertTrue(stellar.blessings[5].meaningTa.contains("ஆசை நிறைவேற்றம்"))
        assertTrue(stellar.blessings[6].meaningTa.contains("தற்போதைய தசை"))
        assertTrue(stellar.blessings[7].meaningTa.contains("தற்போதைய புக்தி"))
        assertTrue(PoruthamEngine.blessingsTakeaway(stellar, false).contains("Groom"))
        assertTrue(PoruthamEngine.blessingsTakeaway(stellar, true).contains("மணமகள்"))

        // Box 1 + Box 3 explanations.
        val exp = PoruthamEngine.stellarExplanation(stellar)
        assertTrue(exp.summaryEn.contains("Moon-star harmony"))
        assertTrue(exp.summaryTa.contains("சந்திர-நட்சத்திர"))
        val rel = PoruthamEngine.relationshipExplanation(stellar)
        assertTrue(rel.headerEn.isNotBlank() && rel.headerTa.isNotBlank())
        assertTrue(rel.takeawayEn.isNotBlank() && rel.takeawayTa.isNotBlank())

        // Box 4: KP report carries CSL houses + expanded Punarpu note.
        val kp = PoruthamEngine.kpReport(male, female)
        assertTrue(kp.punarpuNoteEn.isNotBlank())
        assertTrue(kp.punarpuNoteTa.isNotBlank())
        assertTrue(kp.punarpuNoteEn.contains("Moon"))
        assertTrue(kp.punarpuNoteTa.contains("சந்திரன்"))
        for (h in listOf(7, 5, 11)) {
            assertTrue(PoruthamEngine.cslRole(h, false).isNotBlank())
            assertTrue(PoruthamEngine.cslRole(h, true).isNotBlank())
        }
        assertTrue(PoruthamEngine.cslAssessment(kp.maleCsl7Houses, false).isNotBlank())
        assertTrue(PoruthamEngine.cslAssessment(kp.femaleCsl11Houses, true).isNotBlank())

        // Overall synthesis over the real reports.
        val ten = PoruthamEngine.match(
            male.moon.starIndex, male.moon.signIndex,
            female.moon.starIndex, female.moon.signIndex
        )
        val summary = PoruthamEngine.overallSummary(ten, stellar, kp)
        assertAllBilingual(summary)
        assertEquals(summary.verdictTa, summary.verdict(true))
        assertEquals(summary.verdictEn, summary.verdict(false))
        assertFalse(summary.verdict(true).contains(" / "))
        assertFalse(summary.verdict(false).contains(" / "))
    }
}
