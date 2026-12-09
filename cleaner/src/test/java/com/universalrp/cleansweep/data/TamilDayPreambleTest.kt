package com.universalrp.cleansweep.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The place the printed Tamil almanacs are written for; the app uses the saved home place instead. */
private val CHENNAI = PanchangaPlace(13.0827, 80.2707, 330)

/**
 * The Tamil calendar line, tested on the terms it now claims: every part of the sentence is computed from
 * the sky over a place, so the parts are asserted exactly, and the two parts that could disagree with each
 * other - the paksha word and the named lunar day - are asserted to agree.
 *
 * Before 11 December 2026 this object read month boundaries and lunar days out of dated tables, and these
 * tests asserted the table's contents plus its refusal to answer outside 2026-2027. That refusal is gone on
 * purpose: an expired table meant a stale calendar line forever, silently.
 */
class TamilDayPreambleTest {

    @Test
    fun karthigaiTwentyFourOnTenDecember2026() {
        // The owner's own example: "இன்று 10 டிசம்பர், கார்த்திகை 24 வியாழன்". Karthigai 1 was Tuesday
        // 17 November 2026, so 10 December is the 24th - and it is a Thursday.
        val d = LocalDate.of(2026, 12, 10)
        assertEquals("கார்த்திகை" to 24, TamilDayPreamble.solarDate(CHENNAI, d))
        assertEquals("வியாழன்", TamilDayPreamble.weekday(d))
    }

    @Test
    fun monthBoundariesAreDayOneNotOffByOne() {
        assertEquals("கார்த்திகை" to 1, TamilDayPreamble.solarDate(CHENNAI, LocalDate.of(2026, 11, 17)))
        assertEquals("கார்த்திகை" to 29, TamilDayPreamble.solarDate(CHENNAI, LocalDate.of(2026, 12, 15)))
        // The Sun enters Dhanu at 00:37 IST on 17 December, before that morning's sunrise, so the printed
        // almanac's Margazhi starts on the 16th. A plain calendar-date comparison gets the 17th instead.
        assertEquals("மார்கழி" to 1, TamilDayPreamble.solarDate(CHENNAI, LocalDate.of(2026, 12, 16)))
        assertEquals("தை" to 1, TamilDayPreamble.solarDate(CHENNAI, LocalDate.of(2027, 1, 15)))
        assertEquals("மார்கழி" to 9, TamilDayPreamble.solarDate(CHENNAI, LocalDate.of(2026, 12, 24)))
    }

    @Test
    fun pakshaAndTheNamedLunarDayAgreeBecauseTheyReadTheSameTwoInstants() {
        // The old mean-synodic model put the new moon a day late, so it could call the almanac's amavasai
        // day "waxing". Now the fortnight is bounded by the same syzygies that name the day.
        val amavasai = LocalDate.of(2026, 12, 9)
        assertFalse("the amavasai day is the last day of the waning fortnight",
            TamilDayPreamble.isWaxing(CHENNAI, amavasai))
        assertEquals("அமாவாசை", TamilDayPreamble.lunarDayName(CHENNAI, amavasai))
        assertTrue("the waxing fortnight begins the day after amavasai",
            TamilDayPreamble.isWaxing(CHENNAI, amavasai.plusDays(1)))
        assertNullish(amavasai.plusDays(1))
        val pournami = LocalDate.of(2026, 12, 24)
        assertEquals("பௌர்ணமி", TamilDayPreamble.lunarDayName(CHENNAI, pournami))
        assertTrue("pournami is the last day of the waxing fortnight",
            TamilDayPreamble.isWaxing(CHENNAI, pournami))
        assertFalse(TamilDayPreamble.isWaxing(CHENNAI, pournami.plusDays(1)))
    }

    @Test
    fun yearsBeyondTheOldTableStillGetAWholeCalendarLine() {
        // 2027 lunar days and every year after 2027 used to say nothing at all, because nothing had been
        // typed in. Thai amavasai on 8 January 2027 is what the printed almanac carries.
        assertEquals("amavasai", TamilDayPreamble.lunarDayName(CHENNAI, LocalDate.of(2027, 1, 8), tamil = false))
        assertEquals("pournami", TamilDayPreamble.lunarDayName(CHENNAI, LocalDate.of(2027, 1, 22), tamil = false))
        assertEquals("சித்திரை" to 1, TamilDayPreamble.solarDate(CHENNAI, LocalDate.of(2028, 4, 14)))
        // Tamil New Year 2019, years before the table existed, still answers.
        assertEquals("சித்திரை" to 22, TamilDayPreamble.solarDate(CHENNAI, LocalDate.of(2019, 5, 5)))
        assertEquals("ஞாயிறு", TamilDayPreamble.weekday(LocalDate.of(2019, 5, 5))) // a Sunday, as the owner confirmed
    }

    /**
     * The owner's report on 9 December 2026: "If today news announcement started before sunrise, or before
     * 6 am, it would say Thursday as Wednesday." The Tamil day opens at that place's sunrise, so a bulletin
     * at 04:30 on a Thursday belongs to Wednesday and must say Wednesday's weekday - and, because it is the
     * same date, Wednesday's Tamil day number, paksha and lunar day too.
     *
     * Chennai's sunrise is 06:20 on 10 December 2026, so 05:00 IST on the 10th is still the 9th's day.
     */
    @Test
    fun aBulletinBeforeSunriseStillSaysYesterdaysWeekday() {
        val beforeDawn = instant(2026, 12, 10, 5, 0)
        val afterSunrise = instant(2026, 12, 10, 9, 0)
        assertEquals(LocalDate.of(2026, 12, 9), TamilDayPreamble.tamilDayFor(CHENNAI, beforeDawn))
        assertEquals(LocalDate.of(2026, 12, 10), TamilDayPreamble.tamilDayFor(CHENNAI, afterSunrise))
        // The sentence follows the day it is speaking, not the clock: Thursday before sunrise, Friday after.
        val early = TamilDayPreamble.speak(CHENNAI, TamilDayPreamble.tamilDayFor(CHENNAI, beforeDawn), true).second
        val late = TamilDayPreamble.speak(CHENNAI, TamilDayPreamble.tamilDayFor(CHENNAI, afterSunrise), true).second
        assertTrue("a 05:00 bulletin must still say Wednesday: " + early, early.contains("புதன்"))
        assertFalse("a 05:00 bulletin must not say Thursday: " + early, early.contains("வியாழன்"))
        assertTrue("a 09:00 bulletin must say Thursday: " + late, late.contains("வியாழன்"))
        // Same day, so the Tamil date follows: the 9th was Karthigai 23, not 24.
        assertTrue("before sunrise the Tamil day has not moved: " + early, early.contains("கார்த்திகை 23"))
        assertTrue("after sunrise the Tamil day has: " + late, late.contains("கார்த்திகை 24"))
    }

    /** The instant the test means, in the place's own clock - IST here, so the arithmetic is explicit. */
    private fun instant(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        (java.time.LocalDateTime.of(year, month, day, hour, minute)
            .toInstant(java.time.ZoneOffset.ofHoursMinutes(5, 30)).toEpochMilli())

    @Test
    fun sentenceCarriesDateMonthWeekdayAndPakshaInTamil() {
        val tamil = TamilDayPreamble.speak(CHENNAI, LocalDate.of(2026, 12, 10), true).second
        assertTrue(tamil, tamil.contains("இன்று 10"))
        assertTrue(tamil, tamil.contains("டிசம்பர்"))
        assertTrue(tamil, tamil.contains("கார்த்திகை 24"))
        assertTrue(tamil, tamil.contains("வியாழன்"))
        assertTrue(tamil, tamil.contains("வளர்பிறை"))
        assertFalse("not an almanac-named day, so no amavasai claim", tamil.contains("அமாவாசை"))
        val amavasaiLine = TamilDayPreamble.speak(CHENNAI, LocalDate.of(2026, 12, 9), true).second
        assertTrue(amavasaiLine, amavasaiLine.contains("தேய்பிறை") && amavasaiLine.contains("அமாவாசை"))
        val english = TamilDayPreamble.speak(CHENNAI, LocalDate.of(2026, 12, 9), false).first
        assertTrue(english, english.contains("9 December") && english.contains("Wednesday"))
        assertTrue(english, english.contains("amavasai"))
    }

    @Test
    fun everyLunarDaySaysWhichInstantItWasNamedFor() {
        // The tables used to carry an almanac's name as their source. A computed day instead carries the
        // moment it came from, so a day that looks wrong can be re-checked against the sky.
        val event = TamilDayPreamble.lunarDay(CHENNAI, LocalDate.of(2026, 12, 9))
        assertNotNull("2026-12-09 should be amavasai", event)
        assertTrue("detail was: ${event!!.detail}", event.detail.contains("new moon at 06:1"))
        val fullMoon = TamilDayPreamble.lunarDay(CHENNAI, LocalDate.of(2026, 12, 24))!!
        assertTrue("detail was: ${fullMoon.detail}", fullMoon.detail.contains("full moon at 07:0"))
        assertTrue("an ordinary day has no event",
            TamilDayPreamble.lunarDay(CHENNAI, LocalDate.of(2026, 12, 12)) == null)
    }

    /** A day that is not a named lunar day must produce no name, not an empty string. */
    private fun assertNullish(date: LocalDate) {
        val name = TamilDayPreamble.lunarDayName(CHENNAI, date)
        assertTrue("$date should carry no lunar name, got $name", name == null)
    }
}
