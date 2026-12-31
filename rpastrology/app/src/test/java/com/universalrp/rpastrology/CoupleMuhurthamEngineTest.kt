package com.universalrp.rpastrology

import com.universalrp.rpastrology.kp.CoupleMuhurthamEngine
import com.universalrp.rpastrology.kp.CoupleMuhurthamEngine.Grade
import com.universalrp.rpastrology.kp.CoupleMuhurthamEngine.Partner
import com.universalrp.rpastrology.kp.CoupleMuhurthamEngine.Reject
import com.universalrp.rpastrology.kp.CoupleMuhurthamEngine.Score
import com.universalrp.rpastrology.kp.MuhurthamEngine
import com.universalrp.rpastrology.kp.Tarabala
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Owner 0.8.22: couple Muhurtham rejection, scoring and ordering. Pure, no ephemeris. */
class CoupleMuhurthamEngineTest {

    private fun window(score: Int, startEpoch: Long) = CoupleMuhurthamEngine.CoupleWindow(
        date = LocalDate.of(2027, 1, 1),
        start = Instant.ofEpochSecond(startEpoch),
        end = Instant.ofEpochSecond(startEpoch + 1800),
        score = score,
        breakdown = Score(0, 0, 0, 0),
        muhurthamLagnaSign = 1,
        transitMoonStar = 0,
        tithiIndex = 0,
        gowri = MuhurthamEngine.GowriSlot.entries.first(),
        groomTara = Tarabala.SAMPAT,
        brideTara = Tarabala.SAMPAT,
        tamilMonthIndex = 0,
        kpReasonEn = "",
        kpReasonTa = ""
    )

    @Test
    fun chandrashtamamHardRejectsEitherPartner() {
        val groom = Partner(moonStar = 0, moonSign = 0)
        val bride = Partner(moonStar = 0, moonSign = 5)
        // Transit Moon 7 signs from the groom's Moon = Chandrashtamam.
        assertEquals(Reject.CHANDRASHTAMAM_GROOM, CoupleMuhurthamEngine.hardReject(groom, bride, 0, 7))
        // Transit Moon 7 signs from the bride's Moon (sign 5 + 7 = sign 0).
        assertEquals(Reject.CHANDRASHTAMAM_BRIDE, CoupleMuhurthamEngine.hardReject(groom, bride, 0, 0))
    }

    @Test
    fun badTarabalamHardRejectsEitherPartner() {
        val groom = Partner(moonStar = 0, moonSign = 0)
        val bride = Partner(moonStar = 10, moonSign = 0)
        // Star 2 from groom's star 0 = count 3 = Vipat (bad).
        assertEquals(Reject.BAD_TARA_GROOM, CoupleMuhurthamEngine.hardReject(groom, bride, 2, 1))
        // Star 12 from bride's star 10 = count 3 = Vipat (bad) for the bride.
        assertEquals(Reject.BAD_TARA_BRIDE, CoupleMuhurthamEngine.hardReject(groom, bride, 12, 1))
    }

    @Test
    fun goodTarabalamPassesHardReject() {
        val groom = Partner(moonStar = 0, moonSign = 0)
        val bride = Partner(moonStar = 0, moonSign = 0)
        // Star 1 from star 0 = Sampat (count 2), both partners, no Chandrashtamam.
        assertNull(CoupleMuhurthamEngine.hardReject(groom, bride, 1, 1))
    }

    @Test
    fun riktaAndAmavasyaTithisAreExcluded() {
        listOf(3, 8, 13, 18, 23, 28).forEach { assertTrue("tithi idx $it", CoupleMuhurthamEngine.isRiktaOrAmavasya(it)) }
        assertTrue(CoupleMuhurthamEngine.isRiktaOrAmavasya(29))
        listOf(0, 1, 2, 4, 14, 15).forEach { assertFalse("tithi idx $it", CoupleMuhurthamEngine.isRiktaOrAmavasya(it)) }
    }

    @Test
    fun tuesdayAndSaturdayAreExcluded() {
        assertTrue(CoupleMuhurthamEngine.isExcludedWeekday(DayOfWeek.TUESDAY))
        assertTrue(CoupleMuhurthamEngine.isExcludedWeekday(DayOfWeek.SATURDAY))
        assertFalse(CoupleMuhurthamEngine.isExcludedWeekday(DayOfWeek.MONDAY))
    }

    @Test
    fun inauspiciousTamilMonthsAreAadiPurattasiMargazhiPanguni() {
        val names = CoupleMuhurthamEngine.INAUSPICIOUS_TAMIL_MONTHS
            .map { CoupleMuhurthamEngine.TAMIL_MONTHS[it].first }.toSet()
        assertEquals(setOf("Aadi", "Purattasi", "Margazhi", "Panguni"), names)
    }

    @Test
    fun scoreStaysWithinZeroToHundredAndMaxesOut() {
        val best = CoupleMuhurthamEngine.scoreSlot(
            Tarabala.SAMPAT, Tarabala.ATIMITRA, 1, false, true, 3, 0
        )
        assertEquals(100, best.total)
        val worst = CoupleMuhurthamEngine.scoreSlot(
            Tarabala.JANMA, Tarabala.JANMA, 0, true, false, 0, 3
        )
        assertTrue(worst.total in 0..100)
        assertTrue(worst.total < best.total)
    }

    @Test
    fun gradeThresholds() {
        assertEquals(Grade.GOOD, CoupleMuhurthamEngine.grade(7.0, rajjuMet = true, vedhaMet = true))
        assertEquals(Grade.MODERATE, CoupleMuhurthamEngine.grade(7.0, rajjuMet = true, vedhaMet = false))
        assertEquals(Grade.MODERATE, CoupleMuhurthamEngine.grade(5.0, rajjuMet = true, vedhaMet = false))
        assertNull(CoupleMuhurthamEngine.grade(9.0, rajjuMet = false, vedhaMet = true))
        assertNull(CoupleMuhurthamEngine.grade(4.5, rajjuMet = true, vedhaMet = true))
    }

    @Test
    fun rankIsDescendingWithEarliestFirstOnTies() {
        val ranked = CoupleMuhurthamEngine.rank(
            listOf(window(60, 300), window(90, 500), window(90, 100), window(75, 200))
        )
        assertEquals(listOf(90, 90, 75, 60), ranked.map { it.score })
        assertEquals(listOf(100L, 500L), ranked.take(2).map { it.start.epochSecond })
    }

    @Test
    fun rankReturnsAtMostTen() {
        val many = (0 until 25).map { window(it, it.toLong() * 100) }
        val ranked = CoupleMuhurthamEngine.rank(many)
        assertEquals(10, ranked.size)
        assertEquals(24, ranked.first().score)
        for (i in 1 until ranked.size) assertTrue(ranked[i - 1].score >= ranked[i].score)
    }
}
