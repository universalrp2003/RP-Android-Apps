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
        assertEquals(Graha.SUN, slots[1].lord)
        assertEquals(Graha.MOON, slots[2].lord)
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
        assertEquals(PoruthamEngine.Status.MATCH, row(report, "dina").status)

        // Rohini – Swati is a classical vedha pair.
        val vedha = PoruthamEngine.match(
            groomStar = 3, groomSign = 1, brideStar = 14, brideSign = 6
        )
        assertEquals(PoruthamEngine.Status.MISMATCH, row(vedha, "vedha").status)
        assertTrue(!vedha.vedhaMet)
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
        assertEquals(Graha.KETU, PanchangamEngine.tithiLord(0))
        assertEquals(Graha.MOON, PanchangamEngine.tithiLord(3))
        assertEquals(Graha.KETU, PanchangamEngine.tithiLord(7))
        assertEquals(Graha.KETU, PanchangamEngine.yogaLord(0))
        assertEquals(Graha.VENUS, PanchangamEngine.yogaLord(1))
        assertEquals(Graha.MERCURY, PanchangamEngine.yogaLord(8))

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
        // Vanija (karana index 5): devatha Nandi, lord Sun (reference almanac).
        assertEquals("Nandi", PanchangamEngine.karanaDevataName(5, false))
        assertEquals(Graha.SUN, PanchangamEngine.karanaLord(5))
        // Balava (index 1): Brahma / Moon. Vishti (index 6): Yama / Saturn.
        assertEquals("Brahma", PanchangamEngine.karanaDevataName(1, false))
        assertEquals(Graha.MOON, PanchangamEngine.karanaLord(1))
        assertEquals("Yama", PanchangamEngine.karanaDevataName(6, false))
        assertEquals(Graha.SATURN, PanchangamEngine.karanaLord(6))
        // Kimstughna (index 0): Kubera.
        assertEquals("Kubera", PanchangamEngine.karanaDevataName(0, false))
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
