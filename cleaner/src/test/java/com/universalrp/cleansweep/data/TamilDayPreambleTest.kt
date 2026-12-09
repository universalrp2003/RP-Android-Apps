package com.universalrp.cleansweep.data

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/**
 * The Tamil calendar line is the first place in Live Guard that states something about the sky and the
 * almanac, so its parts are tested on their own terms: what is arithmetic (Tamil month and day, weekday)
 * is tested for exactness, what is an approximation (paksha) is tested well inside its safe half, and
 * what depends on a published almanac (amavasai, pournami) is tested for refusing to guess.
 */
/** Mirrors TamilDayPreamble's private constant, solely so the boundary can be asserted honestly. */
private const val SYNODIC_MONTH = 29.530588853

class TamilDayPreambleTest {

    @Test
    fun karthigaiTwentyFourOnTenDecember2026() {
        // The owner's own example: "இன்று 10 டிசம்பர், கார்த்திகை 24 வியாழன்". Karthigai 1 was Tuesday
        // 17 November 2026, so 10 December is the 24th - and it is a Thursday.
        val d = LocalDate.of(2026, 12, 10)
        assertEquals("கார்த்திகை" to 24, TamilDayPreamble.solarDate(d))
        assertEquals("வியாழன்", TamilDayPreamble.weekday(d))
    }

    @Test
    fun monthBoundariesAreDayOneNotOffByOne() {
        assertEquals("கார்த்திகை" to 1, TamilDayPreamble.solarDate(LocalDate.of(2026, 11, 17)))
        assertEquals("கார்த்திகை" to 29, TamilDayPreamble.solarDate(LocalDate.of(2026, 12, 15)))
        assertEquals("மார்கழி" to 1, TamilDayPreamble.solarDate(LocalDate.of(2026, 12, 16)))
        assertEquals("தை" to 1, TamilDayPreamble.solarDate(LocalDate.of(2027, 1, 15)))
    }

    @Test
    fun pakshaFollowsTheMoonAgeAndNotTheMonthName() {
        // Karthigai Deepam / full moon was Tuesday 24 November 2026 and the new moon was 8-9 December
        // 2026, so 1 December is waning while 13 December is waxing. Both assertions sit well inside a
        // half-cycle, which is where a mean-synodic approximation is safe; boundary days are the table's
        // business, not this function's.
        assertFalse("1 Dec 2026 is after the 24 Nov full moon", TamilDayPreamble.isWaxing(LocalDate.of(2026, 12, 1)))
        assertTrue("13 Dec 2026 is after the 8-9 Dec new moon", TamilDayPreamble.isWaxing(LocalDate.of(2026, 12, 13)))
        // The measured size of the approximation, written down so nobody later "fixes" this into a
        // claim it cannot keep: the mean model is a day late on the new moon (age 29.08 on 9 December,
        // so it would call 10 December the new moon) and nearly exact on 24 December's full moon
        // (14.55). Boundary days therefore belong to the almanac table; these two anchors, which sit in
        // the middle of their half-cycles, belong to the arithmetic.
        val atAmavasai = TamilDayPreamble.moonAgeDays(LocalDate.of(2026, 12, 9))
        assertTrue("model within ~1.5 days of the almanac's new moon, got $atAmavasai",
            atAmavasai < 1.5 || atAmavasai > SYNODIC_MONTH - 1.5)
        assertTrue("24 Dec 2026 pournami sits mid-cycle",
            kotlin.math.abs(TamilDayPreamble.moonAgeDays(LocalDate.of(2026, 12, 24)) -
                SYNODIC_MONTH / 2) < 1.0)
        assertTrue("24 Nov 2026 Karthigai Deepam full moon, a looser bound",
            kotlin.math.abs(TamilDayPreamble.moonAgeDays(LocalDate.of(2026, 11, 24)) -
                SYNODIC_MONTH / 2) < 1.5)
    }

    @Test
    fun lunarDaysComeFromTheAlmanacTableAndAreNeverGuessed() {
        assertEquals("அமாவாசை", TamilDayPreamble.lunarDayName(LocalDate.of(2026, 12, 9)))
        assertEquals("amavasai", TamilDayPreamble.lunarDayName(LocalDate.of(2026, 12, 9), tamil = false))
        assertEquals("பௌர்ணமி", TamilDayPreamble.lunarDayName(LocalDate.of(2026, 12, 24)))
        assertTrue("every table entry has to say where it came from",
            TamilDayPreamble.lunarDay(LocalDate.of(2026, 12, 24))!!.source.contains("almanac"))
        // 2027 has no sourced entry yet, so the app says nothing rather than computing a tithi it cannot
        // defend - two published 2026 almanacs already differ on whether the new moon was 8 or 9 December.
        assertNull(TamilDayPreamble.lunarDayName(LocalDate.of(2027, 1, 7)))
        assertNull(TamilDayPreamble.lunarDayName(LocalDate.of(2026, 12, 10)))
    }

    @Test
    fun sentenceCarriesDateMonthWeekdayAndPakshaInTamil() {
        val tamil = TamilDayPreamble.speak(LocalDate.of(2026, 12, 10), true).second
        assertTrue(tamil, tamil.contains("இன்று 10"))
        assertTrue(tamil, tamil.contains("டிசம்பர்"))
        assertTrue(tamil, tamil.contains("கார்த்திகை 24"))
        assertTrue(tamil, tamil.contains("வியாழன்"))
        assertTrue(tamil, tamil.contains("வளர்பிறை"))
        assertFalse("not an almanac-named day, so no amavasai claim", tamil.contains("அமாவாசை"))
        val english = TamilDayPreamble.speak(LocalDate.of(2026, 12, 9), false).first
        assertTrue(english, english.contains("9 December") && english.contains("Wednesday"))
        assertTrue(english, english.contains("amavasai"))
    }

    @Test
    fun yearsOutsideThePublishedTableStateNoTamilMonth() {
        // An unsourced month boundary would silently mis-number every day of the year, so the sentence
        // drops the Tamil month and keeps only what java.time can prove: date and weekday.
        val d = LocalDate.of(2019, 5, 5)
        assertNull(TamilDayPreamble.solarDate(d))
        val tamil = TamilDayPreamble.speak(d, true).second
        assertTrue(tamil, tamil.contains("இன்று 5") && tamil.contains("மே"))
        assertTrue(tamil, tamil.contains("ஞாயிறு")) // 5 May 2019 was a Sunday, not the month-table check
        assertFalse(tamil, tamil.contains("வைகாசி"))
    }
}
