package com.universalrp.rpastrology.kp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/**
 * Owner 0.8.17: the Live Sky Date/Time/Place sheet replaces the crash-prone
 * platform date/time dialogs with editable `dd/MM/yyyy` and `hh:mm:ss` fields
 * plus an AM/PM toggle. These tests pin the two rules that make that safe:
 *
 *  - 12-hour round-trip is exact, including the two hours naive maths gets
 *    wrong (12:00:00 AM = midnight, 12:00:00 PM = noon);
 *  - nothing that is not a real calendar date and clock time ever parses,
 *    so a half-typed entry disables Apply instead of reaching the ephemeris.
 */
class SlashClockTest {

    @Test
    fun digitsFilterAndCap() {
        assertEquals("075231", SlashClock.digitsOf("07:52:31"))
        assertEquals("075231", SlashClock.digitsOf("07523199"))
        assertEquals("", SlashClock.digitsOf("ab:cd"))
    }

    @Test
    fun displayInsertsColonsProgressively() {
        assertEquals("0", SlashClock.displayOf("0"))
        assertEquals("07", SlashClock.displayOf("07"))
        assertEquals("07:5", SlashClock.displayOf("075"))
        assertEquals("07:52", SlashClock.displayOf("0752"))
        assertEquals("07:52:3", SlashClock.displayOf("07523"))
        assertEquals("07:52:31", SlashClock.displayOf("075231"))
    }

    @Test
    fun twelveHourEdgeCases() {
        // Midnight is 12 AM, noon is 12 PM — never hour 0.
        assertEquals(12, SlashClock.hour12(0))
        assertEquals(12, SlashClock.hour12(12))
        assertEquals(1, SlashClock.hour12(13))
        assertEquals(11, SlashClock.hour12(23))
        assertEquals(0, SlashClock.hour24(12, false))
        assertEquals(12, SlashClock.hour24(12, true))
        assertEquals(1, SlashClock.hour24(1, false))
        assertEquals(13, SlashClock.hour24(1, true))
        assertNull(SlashClock.hour24(0, false))
        assertNull(SlashClock.hour24(13, true))
    }

    @Test
    fun clockTextIsAlwaysTwelveHour() {
        assertEquals("12:00:00", SlashClock.clockText(LocalTime.of(0, 0, 0)))
        assertEquals("12:00:00", SlashClock.clockText(LocalTime.of(12, 0, 0)))
        assertEquals("07:52:31", SlashClock.clockText(LocalTime.of(19, 52, 31)))
        assertEquals("01:05:09", SlashClock.clockText(LocalTime.of(1, 5, 9)))
        assertEquals("12:00:00 AM", SlashClock.label(LocalTime.of(0, 0, 0)))
        assertEquals("12:00:00 PM", SlashClock.label(LocalTime.of(12, 0, 0)))
        assertEquals("11:59:59 PM", SlashClock.label(LocalTime.of(23, 59, 59)))
    }

    @Test
    fun parseMidnightAndNoon() {
        assertEquals(LocalTime.of(0, 0, 0), SlashClock.parse("12:00:00", false))
        assertEquals(LocalTime.of(12, 0, 0), SlashClock.parse("12:00:00", true))
        assertEquals(LocalTime.of(0, 30, 0), SlashClock.parse("12:30", false))
        assertEquals(LocalTime.of(23, 59, 59), SlashClock.parse("11:59:59", true))
    }

    @Test
    fun everyMinuteOfTheDayRoundTrips() {
        for (hour in 0..23) {
            for (minute in 0..59) {
                val time = LocalTime.of(hour, minute, 0)
                val pm = SlashClock.isPm(time)
                val text = SlashClock.clockText(time)
                assertEquals(
                    "round-trip failed for $hour:$minute ($text, pm=$pm)",
                    time, SlashClock.parse(text, pm)
                )
            }
        }
    }

    @Test
    fun invalidClockTextNeverParses() {
        // 24-hour values typed into a 12-hour field, bad minutes/seconds,
        // partial text and junk must all come back null.
        listOf("00:10:00", "13:00:00", "99:99:99", "12:60:00", "12:00:60", "", "--", "12", "12:0").forEach {
            assertNull("expected null for '$it'", SlashClock.parse(it, true))
        }
        assertTrue(SlashClock.parse("12:00:00", true) != null)
    }

    @Test
    fun dateTimeCombinesBothFieldsAndLeapYears() {
        // 2024 is a leap year: 29 February exists …
        assertEquals(
            java.time.LocalDateTime.of(2024, 2, 29, 23, 59, 59),
            SlashClock.dateTime("29/02/2024", "11:59:59", true)
        )
        // … and 2023 is not, so the same text is rejected as invalid.
        assertNull(SlashClock.dateTime("29/02/2023", "11:59:59", true))
        // 2000 is a leap year (divisible by 400), 1900 was not.
        assertEquals(
            java.time.LocalDate.of(2000, 2, 29),
            SlashClock.dateTime("29/02/2000", "12:00:00", false)?.toLocalDate()
        )
        assertNull(SlashClock.dateTime("29/02/1900", "12:00:00", false))
        // 12 AM / 12 PM land on the right day boundary.
        assertEquals(
            java.time.LocalDateTime.of(2026, 12, 31, 0, 0, 0),
            SlashClock.dateTime("31/12/2026", "12:00:00", false)
        )
        assertEquals(
            java.time.LocalDateTime.of(2026, 12, 31, 12, 0, 0),
            SlashClock.dateTime("31/12/2026", "12:00:00", true)
        )
    }

    @Test
    fun invalidDateOrTimeRejectsTheWholeEntry() {
        assertNull(SlashClock.dateTime("32/01/2026", "10:00:00", false))
        assertNull(SlashClock.dateTime("31/13/2026", "10:00:00", false))
        assertNull(SlashClock.dateTime("", "10:00:00", false))
        assertNull(SlashClock.dateTime("31/12/2026", "", false))
        assertNull(SlashClock.dateTime("31/12/2026", "13:00:00", false))
    }

    @Test
    fun stampTextIsTheHeaderPillFormat() {
        assertEquals(
            "28/12/2026 07:52:31 PM",
            SlashClock.stampText(LocalDate.of(2026, 12, 28), LocalTime.of(19, 52, 31))
        )
        assertEquals(
            "01/01/2027 12:00:00 AM",
            SlashClock.stampText(LocalDate.of(2027, 1, 1), LocalTime.of(0, 0, 0))
        )
        // The stamp always parses back to the same instant text.
        val date = LocalDate.of(2026, 12, 28)
        val time = LocalTime.of(19, 52, 31)
        val stamp = SlashClock.stampText(date, time)
        assertTrue(stamp.startsWith(SlashDate.format(date)))
        assertTrue(stamp.endsWith("PM"))
        assertFalse(stamp.contains("12:52"))
    }
}
