package com.universalrp.rpastrology.kp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

/** Muhurtham filters + KP candidate scoring (owner 0.7.0). */
class MuhurthamEngineTest {

    @Test
    fun dayDisqualifiers() {
        // Ashtami (7), Navami (8), Krishna Ashtami (22), Navami (23), Amavasai (29)
        assertTrue(MuhurthamEngine.isDayDisqualified(7, 0))
        assertTrue(MuhurthamEngine.isDayDisqualified(8, 0))
        assertTrue(MuhurthamEngine.isDayDisqualified(29, 0))
        // Dusta/Kari yogas: Atiganda 5, Shoola 8, Ganda 9, Vyaghata 12, Vajra 14, Vyatipata 16, Parigha 18, Vaidhriti 26
        assertTrue(MuhurthamEngine.isDayDisqualified(0, 5))
        assertTrue(MuhurthamEngine.isDayDisqualified(0, 26))
        assertFalse(MuhurthamEngine.isDayDisqualified(0, 0))
        assertFalse(MuhurthamEngine.isDayDisqualified(10, 4))
    }

    @Test
    fun chandrashtamamIsEighthSignFromMoon() {
        assertTrue(MuhurthamEngine.isChandrashtamam(0, 7))  // Aries moon -> Scorpio transit
        assertTrue(MuhurthamEngine.isChandrashtamam(11, 6)) // Pisces moon -> Virgo transit
        assertFalse(MuhurthamEngine.isChandrashtamam(0, 0))
        assertFalse(MuhurthamEngine.isChandrashtamam(0, 6))
    }

    @Test
    fun gowriRotationBaseRows() {
        // Monday starts Amirtham at Shukla Pratipada; Sunday Labam.
        assertEquals(MuhurthamEngine.GowriSlot.AMIRTHAM, MuhurthamEngine.gowriSlot(DayOfWeek.MONDAY, 0))
        assertEquals(MuhurthamEngine.GowriSlot.UTHI, MuhurthamEngine.gowriSlot(DayOfWeek.MONDAY, 1))
        assertEquals(MuhurthamEngine.GowriSlot.LABAM, MuhurthamEngine.gowriSlot(DayOfWeek.SUNDAY, 0))
        assertEquals(MuhurthamEngine.GowriSlot.VISHAM, MuhurthamEngine.gowriSlot(DayOfWeek.TUESDAY, 0))
        // Wraps over 8 slots.
        assertEquals(
            MuhurthamEngine.gowriSlot(DayOfWeek.MONDAY, 0),
            MuhurthamEngine.gowriSlot(DayOfWeek.MONDAY, 8)
        )
    }

    @Test
    fun scoringRewardsFavHousesAndBenefics() {
        val marriage = MuhurthamEngine.EventType.MARRIAGE
        // Good tithi 4 (Shukla Panchami): no tithi penalty.
        val strong = MuhurthamEngine.scoreCandidate(
            setOf(2, 7, 11), marriage, Graha.JUPITER, true, Tarabala.SAMPAT, 4
        )
        // 45 + 3*14 + 10 (hora) + 15 (gowri) + 10 (tara) = 122 -> cap 100
        assertEquals(100, strong)
        val weak = MuhurthamEngine.scoreCandidate(
            setOf(6, 10), marriage, Graha.SUN, false, Tarabala.NAIDANA, 4
        )
        // positive 45-20=25; bad tara -25; 2 negations -30 -> floor 0
        assertEquals(0, weak)
        val mid = MuhurthamEngine.scoreCandidate(
            setOf(7), marriage, Graha.SATURN, true, Tarabala.JANMA, 4
        )
        // 45+14+15=74 positive; Janma tara -12 -> 62 (never 100)
        assertEquals(62, mid)
    }

    @Test
    fun scoringPenaltiesJanmaNegationTithi() {
        val marriage = MuhurthamEngine.EventType.MARRIAGE
        // Janma tara can never reach 100 even with full promise.
        assertEquals(
            88,
            MuhurthamEngine.scoreCandidate(
                setOf(2, 7, 11), marriage, Graha.JUPITER, true, Tarabala.JANMA, 4
            )
        )
        // One negating house (6): -15 and capped at 82 (was 96-style).
        assertEquals(
            82,
            MuhurthamEngine.scoreCandidate(
                setOf(7, 11, 6), marriage, Graha.JUPITER, true, Tarabala.SAMPAT, 4
            )
        )
        // Two negating houses: -15 each.
        assertEquals(
            64,
            MuhurthamEngine.scoreCandidate(
                setOf(7, 6, 10), marriage, Graha.JUPITER, true, Tarabala.SAMPAT, 4
            )
        )
        // Inauspicious tithis deduct from an otherwise perfect window.
        fun perfect(tithiIndex: Int) = MuhurthamEngine.scoreCandidate(
            setOf(2, 7, 11), marriage, Graha.JUPITER, true, Tarabala.SAMPAT, tithiIndex
        )
        assertEquals(75, perfect(29)) // Amavasya -25
        assertEquals(80, perfect(28)) // Krishna Chaturdashi -20
        assertEquals(80, perfect(13)) // Shukla Chaturdashi -20
        assertEquals(85, perfect(7))  // Ashtami -15
        assertEquals(85, perfect(3))  // Rikta Chaturthi -15
        assertEquals(25, MuhurthamEngine.tithiPenalty(29))
        assertEquals(20, MuhurthamEngine.tithiPenalty(13))
        assertEquals(20, MuhurthamEngine.tithiPenalty(28))
        assertEquals(15, MuhurthamEngine.tithiPenalty(7))
        assertEquals(15, MuhurthamEngine.tithiPenalty(22))
        assertEquals(15, MuhurthamEngine.tithiPenalty(8))
        assertEquals(15, MuhurthamEngine.tithiPenalty(23))
        assertEquals(15, MuhurthamEngine.tithiPenalty(3))
        assertEquals(15, MuhurthamEngine.tithiPenalty(18))
        assertEquals(0, MuhurthamEngine.tithiPenalty(4))
        assertEquals(0, MuhurthamEngine.tithiPenalty(0))
    }

    @Test
    fun brahmaMuhurthamIsSunriseMinus96To48() {
        val sunrise = Instant.parse("2026-12-27T00:34:00Z")
        val day = MuhurthamEngine.DayContext(
            date = LocalDate.of(2026, 12, 27),
            sunrise = sunrise,
            sunset = sunrise.plusSeconds(12L * 3600L),
            nextSunrise = null,
            weekdayAtSunrise = DayOfWeek.SUNDAY,
            tithiIndex = 0,
            yogaIndex = 0,
            moonStar = 0,
            moonSign = 0,
            gowri = MuhurthamEngine.GowriSlot.AMIRTHAM
        )
        val (start, end) = MuhurthamEngine.brahmaWindow(day)
        assertEquals(sunrise.minusSeconds(96L * 60L), start)
        assertEquals(sunrise.minusSeconds(48L * 60L), end)
        assertEquals(48L * 60L, end.epochSecond - start.epochSecond)
    }

    @Test
    fun kalamSegmentTablesMatchPrintedPanchangam() {
        val sunrise = Instant.parse("2026-12-27T00:30:00Z")
        val sunset = sunrise.plusSeconds(12L * 3600L)
        fun segment(kind: PanchangamEngine.KalamKind, dow: DayOfWeek): Int {
            val (start, _) = PanchangamEngine.kalamWindow(kind, dow, sunrise, sunset)
            return ((start.epochSecond - sunrise.epochSecond) / (12L * 3600L / 8L)).toInt() + 1
        }
        val rahu = mapOf(
            DayOfWeek.SUNDAY to 8, DayOfWeek.MONDAY to 2, DayOfWeek.TUESDAY to 7,
            DayOfWeek.WEDNESDAY to 5, DayOfWeek.THURSDAY to 6, DayOfWeek.FRIDAY to 4,
            DayOfWeek.SATURDAY to 3
        )
        val yama = mapOf(
            DayOfWeek.SUNDAY to 5, DayOfWeek.MONDAY to 4, DayOfWeek.TUESDAY to 3,
            DayOfWeek.WEDNESDAY to 2, DayOfWeek.THURSDAY to 1, DayOfWeek.FRIDAY to 7,
            DayOfWeek.SATURDAY to 6
        )
        val gulikai = mapOf(
            DayOfWeek.SUNDAY to 7, DayOfWeek.MONDAY to 6, DayOfWeek.TUESDAY to 5,
            DayOfWeek.WEDNESDAY to 4, DayOfWeek.THURSDAY to 3, DayOfWeek.FRIDAY to 2,
            DayOfWeek.SATURDAY to 1
        )
        for ((dow, seg) in rahu) {
            assertEquals("Rahu $dow", seg, segment(PanchangamEngine.KalamKind.RAHU_KALAM, dow))
        }
        for ((dow, seg) in yama) {
            assertEquals("Yama $dow", seg, segment(PanchangamEngine.KalamKind.YAMAGANDAM, dow))
        }
        for ((dow, seg) in gulikai) {
            assertEquals("Gulikai $dow", seg, segment(PanchangamEngine.KalamKind.GULIKAI, dow))
        }
    }

    @Test
    fun tithiShortLabelsAreLocalizedNames() {
        assertEquals("Panchami (K)", PanchangamEngine.tithiShortLabel(19, false))
        assertEquals("பஞ்சமி (தேய்)", PanchangamEngine.tithiShortLabel(19, true))
        assertEquals("Panchami (S)", PanchangamEngine.tithiShortLabel(4, false))
        assertEquals("Amavasya (K)", PanchangamEngine.tithiShortLabel(29, false))
        assertEquals("அமாவாசை (தேய்)", PanchangamEngine.tithiShortLabel(29, true))
        assertEquals("Purnima (S)", PanchangamEngine.tithiShortLabel(14, false))
    }

    @Test
    fun eventHouseDefinitions() {
        assertEquals(setOf(2, 7, 11), MuhurthamEngine.EventType.MARRIAGE.favHouses)
        assertEquals(setOf(1, 6, 10), MuhurthamEngine.EventType.MARRIAGE.denHouses)
        assertEquals(setOf(5, 11), MuhurthamEngine.EventType.MEDICAL.favHouses)
        assertEquals(setOf(6, 8, 12), MuhurthamEngine.EventType.MEDICAL.denHouses)
        assertEquals(setOf(3, 8, 12), MuhurthamEngine.EventType.HOUSEWARMING.denHouses)
        assertEquals(setOf(3, 8, 12), MuhurthamEngine.EventType.VEHICLE.denHouses)
    }

    @Test
    fun taraQualitySets() {
        assertTrue(Tarabala.SAMPAT in MuhurthamEngine.GOOD_TARAS)
        assertTrue(Tarabala.VIPAT in MuhurthamEngine.BAD_TARAS)
        assertTrue(Tarabala.PRATYAK in MuhurthamEngine.BAD_TARAS)
        assertTrue(Tarabala.NAIDANA in MuhurthamEngine.BAD_TARAS)
        assertFalse(Tarabala.JANMA in MuhurthamEngine.BAD_TARAS)
    }
}
