package com.universalrp.rpastrology.kp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Owner 0.8.0: strict Red/Amber/Green calendar classification.
 * Verification vector: Ramesh prathap — Sagittarius Moon (sign 8),
 * Uttara Ashadha (star 19) — on 27-Dec-2026 the Moon is in Cancer
 * (sign 3) / Ashlesha (star 8): Chandrashtamam, so the day is RED.
 */
class MonthlyGoodDaysEngineTest {

    private fun classify(
        natalSign: Int? = 8,
        natalStar: Int? = 19,
        transitSign: Int = 0,
        transitStar: Int = 0,
        tithi: Int = 10,
        yoga: Int? = 0,
        fallbackGood: Boolean = false
    ): CalendarMood = MonthlyGoodDaysEngine.classify(
        natalMoonSign = natalSign,
        natalMoonStar = natalStar,
        transitMoonSign = transitSign,
        transitMoonStar = transitStar,
        tithiIndex = tithi,
        yogaIndex = yoga,
        fallbackGood = fallbackGood
    )

    @Test
    fun dec27RameshIsRedChandrashtamam() {
        // Natal Sagittarius (8) / Uttara Ashadha (19); transit
        // Cancer (3) = 8th sign from Sagittarius, Ashlesha (8).
        assertEquals(
            CalendarMood.RED,
            classify(transitSign = 3, transitStar = 8)
        )
    }

    @Test
    fun badTaraIsRed() {
        // Natal star 0: transit 2 = Vipat(3), 4 = Pratyak(5), 6 = Naidhana(7).
        assertEquals(CalendarMood.RED, classify(natalStar = 0, natalSign = 0, transitStar = 2))
        assertEquals(CalendarMood.RED, classify(natalStar = 0, natalSign = 0, transitStar = 4))
        assertEquals(CalendarMood.RED, classify(natalStar = 0, natalSign = 0, transitStar = 6))
    }

    @Test
    fun badTithisAreRedEvenWithGoodTara() {
        // Transit star 1 from natal 0 = Sampat (good tara).
        // Amavasya (29), Ashtami (7), Navami (8), Chaturdashi (13, 28),
        // Rikta 4th (3) / 9th (8) / 14th (13) of a paksha.
        for (tithi in listOf(29, 7, 8, 13, 28, 3, 18)) {
            assertEquals(
                "tithi $tithi",
                CalendarMood.RED,
                classify(natalStar = 0, natalSign = 0, transitStar = 1, tithi = tithi)
            )
        }
    }

    @Test
    fun goodTaraGoodTithiIsGreen() {
        // Sampat(2), Kshema(4), Sadhana(6), Mitra(8), Atimitra(9).
        for (ts in listOf(1, 3, 5, 7, 8)) {
            assertEquals(
                "star $ts",
                CalendarMood.GREEN,
                classify(natalStar = 0, natalSign = 0, transitStar = ts, tithi = 10)
            )
        }
    }

    @Test
    fun janmaAndMaranaYogaAreAmber() {
        assertEquals(
            CalendarMood.AMBER,
            classify(natalStar = 0, natalSign = 0, transitStar = 0)
        )
        // Good tara (Sampat) but Dusta/Marana yoga index 5 (Atiganda).
        assertEquals(
            CalendarMood.AMBER,
            classify(natalStar = 0, natalSign = 0, transitStar = 1, yoga = 5)
        )
    }

    @Test
    fun generalPanchangamMode() {
        // No natal chart: bad tithi still Red; else fallback decides.
        assertEquals(
            CalendarMood.RED,
            classify(natalSign = null, natalStar = null, tithi = 29, transitSign = 5, transitStar = 9)
        )
        assertEquals(
            CalendarMood.GREEN,
            classify(natalSign = null, natalStar = null, tithi = 10, fallbackGood = true)
        )
        assertEquals(
            CalendarMood.AMBER,
            classify(natalSign = null, natalStar = null, tithi = 10, fallbackGood = false)
        )
    }

    @Test
    fun tithiAndYogaNamesAreLocalizedNotIndices() {
        // Owner 0.8.1: idx 17 = Krishna Tritiya; idx 0 yoga = Vishkumbha.
        assertEquals("Krishna Tritiya", PanchangamEngine.tithiFullLabel(17, false))
        assertTrue(PanchangamEngine.tithiFullLabel(17, true).contains("திருதியை"))
        assertEquals("Purnima", PanchangamEngine.tithiFullLabel(14, false))
        assertEquals("அமாவாசை", PanchangamEngine.tithiFullLabel(29, true))
        assertEquals("Shukla Pratipada", PanchangamEngine.tithiFullLabel(0, false))
        assertEquals("Vishkumbha", PanchangamEngine.yogaName(0, false))
        assertEquals("விஷ்கும்பம்", PanchangamEngine.yogaName(0, true))
    }
}
