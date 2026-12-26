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
}
