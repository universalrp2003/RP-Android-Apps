package com.universalrp.rpastrology.kp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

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
        val strong = MuhurthamEngine.scoreCandidate(
            setOf(2, 7, 11), marriage, Graha.JUPITER, true, Tarabala.SAMPAT
        )
        // 45 + 3*14 + 10 (hora) + 15 (gowri) + 10 (tara) = 122 -> 100
        assertEquals(100, strong)
        val weak = MuhurthamEngine.scoreCandidate(
            setOf(6, 10), marriage, Graha.SUN, false, Tarabala.NAIDANA
        )
        // 45 - 2*12 - 20 - 25 = -24 -> 0
        assertEquals(0, weak)
        val mid = MuhurthamEngine.scoreCandidate(
            setOf(7), marriage, Graha.SATURN, true, Tarabala.JANMA
        )
        assertEquals(45 + 14 + 15, mid)
    }

    @Test
    fun eventHouseDefinitions() {
        assertEquals(setOf(2, 7, 11), MuhurthamEngine.EventType.MARRIAGE.favHouses)
        assertEquals(setOf(1, 6, 10), MuhurthamEngine.EventType.MARRIAGE.denHouses)
        assertEquals(setOf(5, 11), MuhurthamEngine.EventType.MEDICAL.favHouses)
        assertEquals(setOf(6, 8, 12), MuhurthamEngine.EventType.MEDICAL.denHouses)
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
