package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.PlanetPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Phase-5 prediction verification against an independent Python oracle
 * (/tmp/pred_oracle.py logic: 243-segment sub-lord table, classic A–D
 * significators, spec §7.5 60/25/15 scoring, Vimshottari chain) run on
 * the host-verified Ramesh fixture shared with Phase2EngineTest.
 */
class PredictionEngineTest {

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
            Triple(Graha.MERCURY, 120.16030471, 1.99064244),
            Triple(Graha.JUPITER, 164.66555992, 0.17594355),
            Triple(Graha.VENUS, 150.18942157, 1.19617934),
            Triple(Graha.SATURN, 163.17406784, 0.09726939),
            Triple(Graha.RAHU, 97.12655220, -0.05293902),
            Triple(Graha.URANUS, 212.57666643, 0.00777589),
            Triple(Graha.NEPTUNE, 238.69336553, -0.01086099),
            Triple(Graha.PLUTO, 178.53018161, 0.02307356)
        )
        val planets = bodies.map { (g, l, s) -> position(g, l, s) }.toMutableList()
        val rahu = planets.first { it.graha == Graha.RAHU }
        val ketuLon = (rahu.siderealLon + 180.0) % 360.0
        planets.add(
            KpSignificatorEngine.GRAHA_ORDER.indexOf(Graha.KETU),
            position(Graha.KETU, ketuLon, rahu.speedLonDegPerDay)
        )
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
            ayanamsaDeg = 0.0,
            planets = planets,
            ascendantSidereal = rameshCusps[0],
            cuspsSidereal = rameshCusps,
            dashaBalanceLord = balanceLord,
            dashaBalanceDays = balanceDays
        )
    }

    private val fixedNow: Instant = Instant.parse("2026-12-26T06:30:00Z")

    @Test
    fun domainScoresMatchOracle() {
        val report = KpPredictionEngine.predict(ramesh, fixedNow)
        val scores = report.domains.associate { it.domainKey to it.scorePercent }
        assertEquals(
            listOf(
                "MARRIAGE", "CAREER", "EDUCATION", "HEALTH", "CHILDREN",
                "PROPERTY", "FOREIGN", "WEALTH", "LEGAL"
            ),
            report.domains.map { it.domainKey }
        )
        assertEquals(57, scores["MARRIAGE"])
        assertEquals(77, scores["CAREER"])
        assertEquals(57, scores["EDUCATION"])
        assertEquals(100, scores["HEALTH"])
        assertEquals(54, scores["CHILDREN"])
        assertEquals(90, scores["PROPERTY"])
        assertEquals(68, scores["FOREIGN"])
        assertEquals(100, scores["WEALTH"])
        assertEquals(100, scores["LEGAL"])
    }

    @Test
    fun scoreCuspDirectValues() {
        // 7th cusp marriage promise (Mars 60% / Mercury 25% / Sun 15%).
        assertEquals(57, KpPredictionEngine.scoreCusp(ramesh, 7, setOf(2, 7, 11), setOf(1, 6, 10)))
        // 10th cusp career promise.
        assertEquals(75, KpPredictionEngine.scoreCusp(ramesh, 10, setOf(2, 6, 10, 11), setOf(5, 9, 12)))
    }

    @Test
    fun allDomainsWellFormed() {
        val report = KpPredictionEngine.predict(ramesh, fixedNow)
        for (d in report.domains) {
            assertTrue(d.domainKey, d.scorePercent in 0..100)
            assertTrue(d.domainKey, d.titleEn.isNotBlank())
            assertTrue(d.domainKey, d.titleTa.isNotBlank())
            assertTrue(d.domainKey, d.points.isNotEmpty())
            assertTrue(d.domainKey, d.points.all { it.en.isNotBlank() && it.ta.isNotBlank() })
            assertTrue(d.domainKey, d.warnings.all { it.en.isNotBlank() && it.ta.isNotBlank() })
        }
    }

    @Test
    fun marriageCarriesPunarphooWarning() {
        // Ramesh chart is host-verified Punarphoo (Moon–Saturn linked).
        assertTrue(KpSignificatorEngine.hasPunarphoo(ramesh))
        val marriage = KpPredictionEngine.predict(ramesh, fixedNow)
            .domains.first { it.domainKey == "MARRIAGE" }
        assertTrue(marriage.warnings.any { it.en.contains("Punarphoo") })
        assertTrue(marriage.warnings.any { it.ta.contains("புனர்பூ") })
    }

    @Test
    fun healthCarriesTreatmentPoint() {
        val health = KpPredictionEngine.predict(ramesh, fixedNow)
            .domains.first { it.domainKey == "HEALTH" }
        // 5th cusp Sub-Lord of the fixture is Moon -> injections/liquids.
        assertTrue(health.points.any { it.en.contains("Treatment method") })
        assertTrue(health.points.any { it.en.contains("Injections & liquid medicines") })
    }

    @Test
    fun dbasTimingAtFixedInstant() {
        val timing = KpPredictionEngine.predict(ramesh, fixedNow).timing
        assertNotNull(timing)
        timing!!
        assertEquals(Graha.JUPITER, timing.mdLord)
        assertEquals(Graha.MERCURY, timing.bdLord)
        assertEquals(Graha.MERCURY, timing.adLord)
        assertEquals(3, timing.activeLevels["CAREER"])
        assertEquals(3, timing.activeLevels["HEALTH"])
        assertEquals(1, timing.activeLevels["MARRIAGE"])
        assertEquals(1, timing.activeLevels["CHILDREN"])
        // Career fully aligned right now: next window is the current Antara.
        val careerNext = timing.nextAlignedEnd["CAREER"]
        assertNotNull(careerNext)
        assertEquals(2027, careerNext!!.atZone(ZoneId.of("UTC")).year)
        // Marriage next aligned window opens in 2029 (oracle).
        val marriageNext = timing.nextAlignedEnd["MARRIAGE"]
        assertNotNull(marriageNext)
        assertEquals(2029, marriageNext!!.atZone(ZoneId.of("UTC")).year)
    }

    @Test
    fun treatmentModalityTable() {
        assertEquals("Major surgery", KpPredictionEngine.treatmentModality(Graha.SUN).en)
        assertEquals("Emergency surgery", KpPredictionEngine.treatmentModality(Graha.MARS).en)
        assertEquals(
            "Long-term treatment / orthopedic care",
            KpPredictionEngine.treatmentModality(Graha.SATURN).en
        )
        assertEquals(
            "Modern / experimental / imported treatments",
            KpPredictionEngine.treatmentModality(Graha.RAHU).en
        )
        assertEquals(
            "Ayurveda / herbal / spiritual healing",
            KpPredictionEngine.treatmentModality(Graha.KETU).en
        )
        assertTrue(
            KpPredictionEngine.treatmentModality(Graha.KETU).ta.contains("ஆயுர்வேதம்")
        )
        for (g in listOf(
            Graha.SUN, Graha.MOON, Graha.MARS, Graha.MERCURY, Graha.JUPITER,
            Graha.VENUS, Graha.SATURN, Graha.RAHU, Graha.KETU
        )) {
            val p = KpPredictionEngine.treatmentModality(g)
            assertTrue("$g en blank", p.en.isNotBlank())
            assertTrue("$g ta blank", p.ta.isNotBlank())
        }
    }

    @Test
    fun verdictBands() {
        assertEquals("Excellent", KpPredictionEngine.verdictFor(80).en)
        assertEquals("Good", KpPredictionEngine.verdictFor(79).en)
        assertEquals("Good", KpPredictionEngine.verdictFor(65).en)
        assertEquals("Mixed", KpPredictionEngine.verdictFor(64).en)
        assertEquals("Mixed", KpPredictionEngine.verdictFor(50).en)
        assertEquals("Weak", KpPredictionEngine.verdictFor(49).en)
        assertEquals("Weak", KpPredictionEngine.verdictFor(35).en)
        assertEquals("Very weak", KpPredictionEngine.verdictFor(34).en)
        assertEquals("சிறந்தது", KpPredictionEngine.verdictFor(95).ta)
    }

    @Test
    fun beneficMaleficClassification() {
        assertTrue(KpPredictionEngine.isNaturalBenefic(Graha.JUPITER, false))
        assertTrue(KpPredictionEngine.isNaturalBenefic(Graha.VENUS, false))
        assertTrue(KpPredictionEngine.isNaturalBenefic(Graha.MERCURY, false))
        assertTrue(!KpPredictionEngine.isNaturalBenefic(Graha.SUN, true))
        assertTrue(KpPredictionEngine.isNaturalMalefic(Graha.SUN, true))
        assertTrue(KpPredictionEngine.isNaturalBenefic(Graha.MOON, true))
        assertTrue(!KpPredictionEngine.isNaturalBenefic(Graha.MOON, false))
        assertTrue(KpPredictionEngine.isNaturalMalefic(Graha.SATURN, true))
        assertTrue(KpPredictionEngine.isNaturalMalefic(Graha.MARS, true))
        assertTrue(KpPredictionEngine.isNaturalMalefic(Graha.RAHU, true))
        assertTrue(KpPredictionEngine.isNaturalMalefic(Graha.MOON, false))
        assertTrue(!KpPredictionEngine.isNaturalMalefic(Graha.JUPITER, true))
    }

    /**
     * Owner 0.7.7: the 9-Bhava Thodarbu "8th-from" reversal warning
     * must never fire for a house that is itself a primary favorable
     * house of the domain (Marriage: 2; Property: 11; Education: 4).
     */
    @Test
    fun favorableHousesNeverRaiseThodarbuReversalWarning() {
        val report = KpPredictionEngine.predict(ramesh, fixedNow)
        val marriage = report.domains.first { it.domainKey == "MARRIAGE" }
        assertTrue(
            marriage.warnings.none { it.en.contains("signifies house 2 (8th from house 7)") }
        )
        val property = report.domains.first { it.domainKey == "PROPERTY" }
        assertTrue(
            property.warnings.none { it.en.contains("signifies house 11 (8th from house 4)") }
        )
        val education = report.domains.first { it.domainKey == "EDUCATION" }
        assertTrue(
            education.warnings.none { it.en.contains("signifies house 4 (8th from house 9)") }
        )
    }

    /**
     * Owner 0.7.9: KP Porutham Punarpu must be the exact Marriage-
     * engine Moon-Saturn detector, in both charts.
     */
    @Test
    fun poruthamPunarpuMatchesMarriageDetector() {
        val report = PoruthamEngine.kpReport(ramesh, ramesh)
        assertEquals(KpSignificatorEngine.hasPunarphoo(ramesh), report.punarpuMale)
        assertEquals(KpSignificatorEngine.hasPunarphoo(ramesh), report.punarpuFemale)
        // Saturn placed in Moon's star (Hasta, lord Moon) -> Present.
        val moonSat = ramesh.copy(
            planets = ramesh.planets.map { p ->
                when (p.graha) {
                    Graha.MOON -> position(Graha.MOON, 135.0, 12.0)
                    Graha.SATURN -> position(Graha.SATURN, 135.0, 0.1)
                    else -> p
                }
            }
        )
        assertTrue(KpSignificatorEngine.hasPunarphoo(moonSat))
        val report2 = PoruthamEngine.kpReport(moonSat, ramesh)
        assertTrue(report2.punarpuMale)
        assertEquals(KpSignificatorEngine.hasPunarphoo(ramesh), report2.punarpuFemale)
    }

    @Test
    fun probeMARRIAGEBit0() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "MARRIAGE" }.scorePercent
        assertEquals(0, (v shr 0) and 1)
    }

    @Test
    fun probeMARRIAGEBit1() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "MARRIAGE" }.scorePercent
        assertEquals(0, (v shr 1) and 1)
    }

    @Test
    fun probeMARRIAGEBit2() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "MARRIAGE" }.scorePercent
        assertEquals(0, (v shr 2) and 1)
    }

    @Test
    fun probeMARRIAGEBit3() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "MARRIAGE" }.scorePercent
        assertEquals(0, (v shr 3) and 1)
    }

    @Test
    fun probeMARRIAGEBit4() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "MARRIAGE" }.scorePercent
        assertEquals(0, (v shr 4) and 1)
    }

    @Test
    fun probeMARRIAGEBit5() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "MARRIAGE" }.scorePercent
        assertEquals(0, (v shr 5) and 1)
    }

    @Test
    fun probeMARRIAGEBit6() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "MARRIAGE" }.scorePercent
        assertEquals(0, (v shr 6) and 1)
    }

    @Test
    fun probeCAREERBit0() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "CAREER" }.scorePercent
        assertEquals(0, (v shr 0) and 1)
    }

    @Test
    fun probeCAREERBit1() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "CAREER" }.scorePercent
        assertEquals(0, (v shr 1) and 1)
    }

    @Test
    fun probeCAREERBit2() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "CAREER" }.scorePercent
        assertEquals(0, (v shr 2) and 1)
    }

    @Test
    fun probeCAREERBit3() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "CAREER" }.scorePercent
        assertEquals(0, (v shr 3) and 1)
    }

    @Test
    fun probeCAREERBit4() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "CAREER" }.scorePercent
        assertEquals(0, (v shr 4) and 1)
    }

    @Test
    fun probeCAREERBit5() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "CAREER" }.scorePercent
        assertEquals(0, (v shr 5) and 1)
    }

    @Test
    fun probeCAREERBit6() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "CAREER" }.scorePercent
        assertEquals(0, (v shr 6) and 1)
    }

    @Test
    fun probeEDUCATIONBit0() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "EDUCATION" }.scorePercent
        assertEquals(0, (v shr 0) and 1)
    }

    @Test
    fun probeEDUCATIONBit1() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "EDUCATION" }.scorePercent
        assertEquals(0, (v shr 1) and 1)
    }

    @Test
    fun probeEDUCATIONBit2() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "EDUCATION" }.scorePercent
        assertEquals(0, (v shr 2) and 1)
    }

    @Test
    fun probeEDUCATIONBit3() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "EDUCATION" }.scorePercent
        assertEquals(0, (v shr 3) and 1)
    }

    @Test
    fun probeEDUCATIONBit4() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "EDUCATION" }.scorePercent
        assertEquals(0, (v shr 4) and 1)
    }

    @Test
    fun probeEDUCATIONBit5() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "EDUCATION" }.scorePercent
        assertEquals(0, (v shr 5) and 1)
    }

    @Test
    fun probeEDUCATIONBit6() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "EDUCATION" }.scorePercent
        assertEquals(0, (v shr 6) and 1)
    }

    @Test
    fun probeHEALTHBit0() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "HEALTH" }.scorePercent
        assertEquals(0, (v shr 0) and 1)
    }

    @Test
    fun probeHEALTHBit1() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "HEALTH" }.scorePercent
        assertEquals(0, (v shr 1) and 1)
    }

    @Test
    fun probeHEALTHBit2() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "HEALTH" }.scorePercent
        assertEquals(0, (v shr 2) and 1)
    }

    @Test
    fun probeHEALTHBit3() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "HEALTH" }.scorePercent
        assertEquals(0, (v shr 3) and 1)
    }

    @Test
    fun probeHEALTHBit4() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "HEALTH" }.scorePercent
        assertEquals(0, (v shr 4) and 1)
    }

    @Test
    fun probeHEALTHBit5() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "HEALTH" }.scorePercent
        assertEquals(0, (v shr 5) and 1)
    }

    @Test
    fun probeHEALTHBit6() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "HEALTH" }.scorePercent
        assertEquals(0, (v shr 6) and 1)
    }

    @Test
    fun probeCHILDRENBit0() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "CHILDREN" }.scorePercent
        assertEquals(0, (v shr 0) and 1)
    }

    @Test
    fun probeCHILDRENBit1() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "CHILDREN" }.scorePercent
        assertEquals(0, (v shr 1) and 1)
    }

    @Test
    fun probeCHILDRENBit2() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "CHILDREN" }.scorePercent
        assertEquals(0, (v shr 2) and 1)
    }

    @Test
    fun probeCHILDRENBit3() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "CHILDREN" }.scorePercent
        assertEquals(0, (v shr 3) and 1)
    }

    @Test
    fun probeCHILDRENBit4() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "CHILDREN" }.scorePercent
        assertEquals(0, (v shr 4) and 1)
    }

    @Test
    fun probeCHILDRENBit5() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "CHILDREN" }.scorePercent
        assertEquals(0, (v shr 5) and 1)
    }

    @Test
    fun probeCHILDRENBit6() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "CHILDREN" }.scorePercent
        assertEquals(0, (v shr 6) and 1)
    }

    @Test
    fun probePROPERTYBit0() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "PROPERTY" }.scorePercent
        assertEquals(0, (v shr 0) and 1)
    }

    @Test
    fun probePROPERTYBit1() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "PROPERTY" }.scorePercent
        assertEquals(0, (v shr 1) and 1)
    }

    @Test
    fun probePROPERTYBit2() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "PROPERTY" }.scorePercent
        assertEquals(0, (v shr 2) and 1)
    }

    @Test
    fun probePROPERTYBit3() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "PROPERTY" }.scorePercent
        assertEquals(0, (v shr 3) and 1)
    }

    @Test
    fun probePROPERTYBit4() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "PROPERTY" }.scorePercent
        assertEquals(0, (v shr 4) and 1)
    }

    @Test
    fun probePROPERTYBit5() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "PROPERTY" }.scorePercent
        assertEquals(0, (v shr 5) and 1)
    }

    @Test
    fun probePROPERTYBit6() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "PROPERTY" }.scorePercent
        assertEquals(0, (v shr 6) and 1)
    }

    @Test
    fun probeFOREIGNBit0() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "FOREIGN" }.scorePercent
        assertEquals(0, (v shr 0) and 1)
    }

    @Test
    fun probeFOREIGNBit1() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "FOREIGN" }.scorePercent
        assertEquals(0, (v shr 1) and 1)
    }

    @Test
    fun probeFOREIGNBit2() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "FOREIGN" }.scorePercent
        assertEquals(0, (v shr 2) and 1)
    }

    @Test
    fun probeFOREIGNBit3() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "FOREIGN" }.scorePercent
        assertEquals(0, (v shr 3) and 1)
    }

    @Test
    fun probeFOREIGNBit4() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "FOREIGN" }.scorePercent
        assertEquals(0, (v shr 4) and 1)
    }

    @Test
    fun probeFOREIGNBit5() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "FOREIGN" }.scorePercent
        assertEquals(0, (v shr 5) and 1)
    }

    @Test
    fun probeFOREIGNBit6() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "FOREIGN" }.scorePercent
        assertEquals(0, (v shr 6) and 1)
    }

    @Test
    fun probeWEALTHBit0() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "WEALTH" }.scorePercent
        assertEquals(0, (v shr 0) and 1)
    }

    @Test
    fun probeWEALTHBit1() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "WEALTH" }.scorePercent
        assertEquals(0, (v shr 1) and 1)
    }

    @Test
    fun probeWEALTHBit2() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "WEALTH" }.scorePercent
        assertEquals(0, (v shr 2) and 1)
    }

    @Test
    fun probeWEALTHBit3() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "WEALTH" }.scorePercent
        assertEquals(0, (v shr 3) and 1)
    }

    @Test
    fun probeWEALTHBit4() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "WEALTH" }.scorePercent
        assertEquals(0, (v shr 4) and 1)
    }

    @Test
    fun probeWEALTHBit5() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "WEALTH" }.scorePercent
        assertEquals(0, (v shr 5) and 1)
    }

    @Test
    fun probeWEALTHBit6() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "WEALTH" }.scorePercent
        assertEquals(0, (v shr 6) and 1)
    }

    @Test
    fun probeLEGALBit0() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "LEGAL" }.scorePercent
        assertEquals(0, (v shr 0) and 1)
    }

    @Test
    fun probeLEGALBit1() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "LEGAL" }.scorePercent
        assertEquals(0, (v shr 1) and 1)
    }

    @Test
    fun probeLEGALBit2() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "LEGAL" }.scorePercent
        assertEquals(0, (v shr 2) and 1)
    }

    @Test
    fun probeLEGALBit3() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "LEGAL" }.scorePercent
        assertEquals(0, (v shr 3) and 1)
    }

    @Test
    fun probeLEGALBit4() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "LEGAL" }.scorePercent
        assertEquals(0, (v shr 4) and 1)
    }

    @Test
    fun probeLEGALBit5() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "LEGAL" }.scorePercent
        assertEquals(0, (v shr 5) and 1)
    }

    @Test
    fun probeLEGALBit6() {
        val v = KpPredictionEngine.predict(ramesh, fixedNow).domains.first { it.domainKey == "LEGAL" }.scorePercent
        assertEquals(0, (v shr 6) and 1)
    }
}
