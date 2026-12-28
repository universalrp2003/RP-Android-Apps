package com.universalrp.rpastrology.kp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

class TraditionalEngineTest {

    @Test
    fun ashtakavargaTotalsAreFixed() {
        val signs = List(7) { 0 } // every graha in Aries, lagna Aries
        val bavs = AshtakavargaEngine.allBav(signs, 0)
        val expected = mapOf(
            Graha.SUN to 48, Graha.MOON to 49, Graha.MARS to 39,
            Graha.MERCURY to 54, Graha.JUPITER to 56, Graha.VENUS to 52,
            Graha.SATURN to 39
        )
        for ((graha, total) in expected) {
            assertEquals("$graha BAV total", total, bavs.getValue(graha).sum())
        }
        val sav = AshtakavargaEngine.sav(bavs)
        assertEquals(337, sav.sum())
        assertTrue(
            sav.contentEquals(intArrayOf(24, 21, 29, 25, 26, 34, 19, 26, 26, 36, 54, 17))
        )
    }

    @Test
    fun tarabalaCountsFromBirthStar() {
        assertEquals(Tarabala.JANMA, Tarabala.of(0, 0))
        assertEquals(Tarabala.SAMPAT, Tarabala.of(0, 1))
        assertEquals(Tarabala.VIPAT, Tarabala.of(0, 2))
        assertEquals(Tarabala.KSHEMA, Tarabala.of(0, 3))
        assertEquals(Tarabala.NAIDANA, Tarabala.of(0, 6))
        assertEquals(Tarabala.MITRA, Tarabala.of(0, 7))
        assertEquals(Tarabala.ATIMITRA, Tarabala.of(0, 8))
        // Wraps around the zodiac.
        assertEquals(Tarabala.SAMPAT, Tarabala.of(26, 0))
    }

    @Test
    fun horaSlotsCycleFromWeekdayLord() {
        val sunrise = Instant.parse("2026-12-26T00:30:00Z")
        val sunset = Instant.parse("2026-12-26T12:30:00Z")
        val nextSunrise = Instant.parse("2026-12-27T00:30:00Z")
        val slots = PanchangamEngine.horas(sunrise, sunset, nextSunrise, DayOfWeek.SATURDAY)
        assertEquals(24, slots.size)
        assertEquals(Graha.SATURN, slots[0].lord) // Saturday lord opens the day
        // Chaldean cycle after Saturday: Saturn -> Jupiter -> Mars.
        assertEquals(Graha.JUPITER, slots[1].lord)
        assertEquals(Graha.MARS, slots[2].lord)
        assertEquals(sunrise, slots[0].start)
        assertEquals(sunset, slots[11].end)
        assertEquals(nextSunrise, slots[23].end)
        // Hora lord engine agrees with the slot list.
        assertEquals(
            slots[3].lord,
            PanchangamEngine.horaLordAt(sunrise, sunset, nextSunrise, slots[3].start, DayOfWeek.SATURDAY)
        )
    }

    private fun row(report: PoruthamEngine.Report, key: String) =
        report.rows.first { it.key == key }

    @Test
    fun poruthamSameStarSameSign() {
        val report = PoruthamEngine.match(
            groomStar = 0, groomSign = 0, brideStar = 0, brideSign = 0
        )
        assertEquals(PoruthamEngine.Status.MATCH, row(report, "dina").status)
        assertEquals(PoruthamEngine.Status.MISMATCH, row(report, "mahendra").status)
        assertEquals(PoruthamEngine.Status.MISMATCH, row(report, "stree").status)
        assertEquals(PoruthamEngine.Status.MATCH, row(report, "vedha").status)
        assertEquals(PoruthamEngine.Status.MISMATCH, row(report, "rajju").status)
        assertEquals(PoruthamEngine.Status.MATCH, row(report, "yoni").status)
        assertEquals(PoruthamEngine.Status.MATCH, row(report, "gana").status)
        assertEquals(PoruthamEngine.Status.MATCH, row(report, "rasi").status)
        assertEquals(PoruthamEngine.Status.MATCH, row(report, "rasiAthipathi").status)
        assertEquals(PoruthamEngine.Status.MISMATCH, row(report, "vashya").status)
        assertEquals(6.0, report.totalScore, 1e-9)
    }

    @Test
    fun poruthamMahendraAndVedhaPairs() {
        // Bride Ashwini -> groom Rohini is star count 4 (Mahendra).
        val report = PoruthamEngine.match(
            groomStar = 3, groomSign = 1, brideStar = 0, brideSign = 0
        )
        assertEquals(PoruthamEngine.Status.MATCH, row(report, "mahendra").status)
        // Dina: forward count 4 is fine, but the reverse count 25 is
        // tara 7 of the third 9-cycle — adverse (owner 0.8.13 modulo).
        assertEquals(PoruthamEngine.Status.MISMATCH, row(report, "dina").status)

        // Rohini – Swati is a classical vedha pair.
        val vedha = PoruthamEngine.match(
            groomStar = 3, groomSign = 1, brideStar = 14, brideSign = 6
        )
        assertEquals(PoruthamEngine.Status.MISMATCH, row(vedha, "vedha").status)
        assertTrue(!vedha.vedhaMet)
    }

    @Test
    fun rajjuWaveVedhaPairAndDinaCycles() {
        // Owner 0.8.13 classical Rajju ascending-descending wave.
        val expected = mapOf(
            PoruthamEngine.Rajju.FEET to setOf(0, 8, 9, 17, 18, 26),
            PoruthamEngine.Rajju.THIGH to setOf(1, 7, 10, 16, 19, 25),
            PoruthamEngine.Rajju.NAVEL to setOf(2, 6, 11, 15, 20, 24),
            PoruthamEngine.Rajju.NECK to setOf(3, 5, 12, 14, 21, 23),
            PoruthamEngine.Rajju.FACE to setOf(4, 13, 22)
        )
        for ((band, stars) in expected) {
            for (star in stars) {
                assertEquals("star $star", band, PoruthamEngine.rajjuOf(star))
            }
        }
        // Vedha: Hasta (12) pairs Shatabhisha (23), NOT Dhanishta (22).
        assertTrue(PoruthamEngine.isVedha(12, 23))
        assertTrue(PoruthamEngine.isVedha(23, 12))
        assertTrue(!PoruthamEngine.isVedha(12, 22))
        // Mrigashira / Chitra / Dhanishta form a mutual triangle.
        assertTrue(PoruthamEngine.isVedha(4, 13))
        assertTrue(PoruthamEngine.isVedha(13, 22))
        assertTrue(PoruthamEngine.isVedha(4, 22))
        assertTrue(!PoruthamEngine.isVedha(4, 4))
        // Dina 9-cycle (owner 0.8.13): counts 12 (tara 3), 14 (tara 5)
        // and 25 (tara 7) are adverse in later cycles too.
        fun dina(groomStar: Int, brideStar: Int) =
            row(PoruthamEngine.match(groomStar, 0, brideStar, 0), "dina").status
        assertEquals(PoruthamEngine.Status.MISMATCH, dina(11, 0)) // count 12
        assertEquals(PoruthamEngine.Status.MISMATCH, dina(13, 0)) // count 14
        assertEquals(PoruthamEngine.Status.MISMATCH, dina(24, 0)) // count 25
        assertEquals(PoruthamEngine.Status.MISMATCH, dina(0, 11)) // reverse count 12
        assertEquals(PoruthamEngine.Status.MATCH, dina(8, 0)) // count 9 -> tara 9
        assertEquals(PoruthamEngine.Status.MATCH, dina(0, 0)) // count 1
    }

    @Test
    fun horaPreSunriseUsesPreviousVedicWeekday() {
        // Owner 0.8.13: a 02:30 birth falls in the PREVIOUS Vedic
        // day's night segment (Friday night into Saturday sunrise),
        // not Saturday's first daytime hora (Saturn).
        val zone = java.time.ZoneId.of("Asia/Kolkata")
        fun at(day: java.time.LocalDate, h: Int, m: Int) =
            java.time.LocalDateTime.of(day, java.time.LocalTime.of(h, m))
                .atZone(zone).toInstant()
        val sat = java.time.LocalDate.of(1985, 9, 28) // Saturday
        val sunrise = at(sat, 6, 6)
        val sunset = at(sat, 18, 10)
        val nextSunrise = at(sat.plusDays(1), 6, 6)
        fun lord(atInstant: Instant) = PanchangamEngine.horaLordAt(
            sunrise, sunset, nextSunrise, atInstant, DayOfWeek.SATURDAY
        )
        // 02:30 = 8h20m into the 11h56m night: count 12 + 8 = 20 from
        // Friday (Venus, Chaldean index 1): (1 + 20) % 7 = 0 -> Sun.
        assertEquals(Graha.SUN, lord(at(sat, 2, 30)))
        // 05:00 = 10h50m into the night: count 22 -> Mercury.
        assertEquals(Graha.MERCURY, lord(at(sat, 5, 0)))
        // Previous sunset itself opens Friday's night segment: Mars.
        assertEquals(Graha.MARS, lord(at(sat.minusDays(1), 18, 10)))
        // At sunrise the Vedic Saturday begins: Saturn (day hora 1).
        assertEquals(Graha.SATURN, lord(sunrise))
    }

    @Test
    fun shadbalaComponents() {
        // Sun at deep exaltation (10° Aries) / debilitation (10° Libra).
        assertEquals(60.0, ShadbalaEngine.uchchaBala(Graha.SUN, 10.0), 1e-9)
        assertEquals(0.0, ShadbalaEngine.uchchaBala(Graha.SUN, 190.0), 1e-9)
        // Moon at deep exaltation (3° Taurus).
        assertEquals(60.0, ShadbalaEngine.uchchaBala(Graha.MOON, 33.0), 1e-9)

        assertEquals(15.0, ShadbalaEngine.kendradiBala(0, 0), 1e-9)
        assertEquals(10.0, ShadbalaEngine.kendradiBala(1, 0), 1e-9)
        assertEquals(5.0, ShadbalaEngine.kendradiBala(2, 0), 1e-9)

        assertEquals(15.0, ShadbalaEngine.ojaYugmaBala(Graha.SUN, 0), 1e-9)
        assertEquals(0.0, ShadbalaEngine.ojaYugmaBala(Graha.SUN, 1), 1e-9)
        assertEquals(15.0, ShadbalaEngine.ojaYugmaBala(Graha.MOON, 1), 1e-9)
        assertEquals(15.0, ShadbalaEngine.ojaYugmaBala(Graha.MERCURY, 3), 1e-9)
    }

    @Test
    fun panchangamLordsAndTamilYear() {
        // Owner 0.8.12 cycles: tithi Sun/Moon/Mars/Mercury/Jupiter/
        // Venus/Saturn/Rahu (idx 29 = Rahu); yoga Saturn-first.
        assertEquals(Graha.SUN, PanchangamEngine.tithiLord(0))
        assertEquals(Graha.MERCURY, PanchangamEngine.tithiLord(3))
        assertEquals(Graha.RAHU, PanchangamEngine.tithiLord(7))
        assertEquals(Graha.SATURN, PanchangamEngine.yogaLord(0))
        assertEquals(Graha.MERCURY, PanchangamEngine.yogaLord(1))
        assertEquals(Graha.JUPITER, PanchangamEngine.yogaLord(8))

        assertEquals("Parabhava", PanchangamEngine.tamilYearName(LocalDate.of(2026, 12, 26), false))
        assertEquals("Vishvavasu", PanchangamEngine.tamilYearName(LocalDate.of(2026, 2, 1), false))
        assertEquals("Chithirai", PanchangamEngine.tamilMonthName(0, false))
        assertEquals("Ilavenil", PanchangamEngine.seasonName(0, false))
        assertEquals(PanchangamEngine.Tatwa.FIRE, PanchangamEngine.monthTatwa(0))
    }

    @Test
    fun thithiSunyaRasiReferenceCase() {
        // Printed almanac, 26-Dec-2026: Sun in Dhanusu (8), Krishna
        // Trithiya (3) -> Simmam (4) and Magaram (9).
        val (a, b) = PanchangamEngine.thithiSunyaRasis(8, 3)
        assertEquals(4, a)
        assertEquals(9, b)
        // Pratipada with Sun in Mesham (0): signs 10 and 11.
        assertEquals(10 to 11, PanchangamEngine.thithiSunyaRasis(0, 1))
    }

    @Test
    fun karanaDevathaAndLord() {
        // Owner 0.8.12 order: Kimstughna, Bava, Balava, Kaulava, Taitila,
        // Gara, Vanija, Vishti, ... (karanaNameIndex slots).
        // Gara (index 5): Prithvi / Jupiter.
        assertEquals("Prithvi", PanchangamEngine.karanaDevataName(5, false))
        assertEquals(Graha.JUPITER, PanchangamEngine.karanaLord(5))
        // Bava (index 1): Indra / Sun. Vanija (index 6): Nandi / Sun.
        assertEquals("Indra", PanchangamEngine.karanaDevataName(1, false))
        assertEquals(Graha.SUN, PanchangamEngine.karanaLord(1))
        assertEquals("Nandi", PanchangamEngine.karanaDevataName(6, false))
        assertEquals(Graha.SUN, PanchangamEngine.karanaLord(6))
        // Vishti (index 7): Yama / Saturn. Kimstughna (index 0): Kubera.
        assertEquals("Yama", PanchangamEngine.karanaDevataName(7, false))
        assertEquals(Graha.SATURN, PanchangamEngine.karanaLord(7))
        assertEquals("Kubera", PanchangamEngine.karanaDevataName(0, false))
    }

    @Test
    fun panchangamSpecAnchors() {
        // Karana (owner 0.8.12): Sasikala elongation 176.20° -> index 29
        // -> Bava; Ramesh elongation 150.92° -> index 25 -> Taitila.
        assertEquals(29, PanchangamEngine.karanaIndex(0.0, 176.20))
        assertEquals("Bava", PanchangamEngine.karanaName(29, false))
        assertEquals("பவம்", PanchangamEngine.karanaName(29, true))
        assertEquals("Indra", PanchangamEngine.karanaDevataName(29, false))
        assertEquals(Graha.SUN, PanchangamEngine.karanaLord(29))
        assertEquals(25, PanchangamEngine.karanaIndex(0.0, 150.92))
        assertEquals("Taitila", PanchangamEngine.karanaName(25, false))
        assertEquals("தைதிலம்", PanchangamEngine.karanaName(25, true))

        // Tithi lords: Pournami (14) Saturn, Shukla Trayodashi (12)
        // Jupiter, Amavasya index 29 Rahu.
        assertEquals(Graha.SATURN, PanchangamEngine.tithiLord(14))
        assertEquals(Graha.JUPITER, PanchangamEngine.tithiLord(12))
        assertEquals(Graha.RAHU, PanchangamEngine.tithiLord(29))

        // Yoga lords (Saturn-first): Preeti (1) and Vriddhi (10) Mercury.
        assertEquals(Graha.MERCURY, PanchangamEngine.yogaLord(1))
        assertEquals(Graha.MERCURY, PanchangamEngine.yogaLord(10))

        // Hora (Chaldean): Sasikala Sat 21:30 (rise 06:06, set 18:10)
        // -> Jupiter; Ramesh Thu 12:26:30 (rise 06:08, set 18:38)
        // -> Saturn.
        val zone = java.time.ZoneId.of("Asia/Kolkata")
        fun at(day: java.time.LocalDate, h: Int, m: Int, sec: Int) =
            java.time.LocalDateTime.of(day, java.time.LocalTime.of(h, m, sec))
                .atZone(zone).toInstant()
        val sasDay = java.time.LocalDate.of(1985, 9, 28) // Saturday
        assertEquals(
            Graha.JUPITER,
            PanchangamEngine.horaLordAt(
                at(sasDay, 6, 6, 0), at(sasDay, 18, 10, 0), at(sasDay.plusDays(1), 6, 6, 0),
                at(sasDay, 21, 30, 0), DayOfWeek.SATURDAY
            )
        )
        val ramDay = java.time.LocalDate.of(1981, 8, 13) // Thursday
        assertEquals(
            Graha.SATURN,
            PanchangamEngine.horaLordAt(
                at(ramDay, 6, 8, 0), at(ramDay, 18, 38, 0), at(ramDay.plusDays(1), 6, 8, 0),
                at(ramDay, 12, 26, 30), DayOfWeek.THURSDAY
            )
        )
    }

    @Test
    fun tithiDevathaAndGuna() {
        val tritiya = PanchangamEngine.Tithi(index = 17, waxing = false, number = 3)
        assertEquals("Gauri", PanchangamEngine.tithiDevataName(tritiya, false))
        assertEquals("Tamasam", PanchangamEngine.gunaName(false, false))
        assertEquals("Sattvam", PanchangamEngine.gunaName(true, false))
    }

    @Test
    fun lunarMonthAnchors() {
        assertEquals(0, PanchangamEngine.lunarMonthIndexForPurnimaStar(13)) // Chitra -> Chaitra
        assertEquals(6, PanchangamEngine.lunarMonthIndexForPurnimaStar(26)) // Revati -> Ashwina
        assertEquals(8, PanchangamEngine.lunarMonthIndexForPurnimaStar(4)) // Mrigashira -> Margashirsha
        assertEquals(9, PanchangamEngine.lunarMonthIndexForPurnimaStar(7)) // Pushya -> Pausha
        assertEquals("Margashirsha", PanchangamEngine.LUNAR_MONTH_EN[8])
    }

    @Test
    fun stellarSignCounts() {
        // Reference pair: male lagna Thulam (6) -> female Rishabam (1) = 8;
        // female -> male = 6. Male Moon Dhanusu (8) -> female Meenam (11) = 4.
        assertEquals(8, PoruthamEngine.signCount(6, 1))
        assertEquals(6, PoruthamEngine.signCount(1, 6))
        assertEquals(4, PoruthamEngine.signCount(8, 11))
        assertEquals(10, PoruthamEngine.signCount(11, 8))
        assertTrue(PoruthamEngine.countFavourable(4))
        assertTrue(PoruthamEngine.countFavourable(10))
        assertTrue(!PoruthamEngine.countFavourable(8))
        assertTrue(!PoruthamEngine.countFavourable(6))
    }

    @Test
    fun weekdayTatwaReference() {
        // 26-Dec-2026 was a Saturday -> Air (Kaatru in the reference).
        assertEquals(PanchangamEngine.Tatwa.AIR, PanchangamEngine.weekdayTatwa(DayOfWeek.SATURDAY))
        assertEquals(PanchangamEngine.Tatwa.WATER, PanchangamEngine.weekdayTatwa(DayOfWeek.MONDAY))
        assertEquals(PanchangamEngine.Tatwa.EARTH, PanchangamEngine.weekdayTatwa(DayOfWeek.THURSDAY))
    }
}
