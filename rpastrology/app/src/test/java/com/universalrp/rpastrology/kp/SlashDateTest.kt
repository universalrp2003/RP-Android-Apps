package com.universalrp.rpastrology.kp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Owner 0.8.3: dd/MM/yyyy auto-slash manual date input.
 * Storage stays ISO (yyyy-MM-dd); parsing accepts both formats.
 */
class SlashDateTest {

    @Test
    fun digitsFilterAndCap() {
        assertEquals("13081981", SlashDate.digitsOf("13/08/1981"))
        assertEquals("13081981", SlashDate.digitsOf("130819811234"))
        assertEquals("", SlashDate.digitsOf("abc"))
    }

    @Test
    fun displayInsertsSlashesProgressively() {
        assertEquals("1", SlashDate.displayOf("1"))
        assertEquals("13", SlashDate.displayOf("13"))
        assertEquals("13/0", SlashDate.displayOf("130"))
        assertEquals("13/08", SlashDate.displayOf("1308"))
        assertEquals("13/08/1", SlashDate.displayOf("13081"))
        assertEquals("13/08/1981", SlashDate.displayOf("13081981"))
    }

    @Test
    fun formatIsDdMmYyyy() {
        assertEquals("13/08/1981", SlashDate.format(LocalDate.of(1981, 8, 13)))
        assertEquals("05/01/2026", SlashDate.format(LocalDate.of(2026, 1, 5)))
    }

    @Test
    fun parseAcceptsSlashIsoAndBareDigits() {
        val expected = LocalDate.of(1981, 8, 13)
        assertEquals(expected, SlashDate.parse("13/08/1981"))
        assertEquals(expected, SlashDate.parse("1981-08-13"))
        assertEquals(expected, SlashDate.parse("13081981"))
        assertEquals(expected, SlashDate.parse(" 13/08/1981 "))
    }

    @Test
    fun parseDigitsRequiresEightDigits() {
        assertEquals(LocalDate.of(1981, 8, 13), SlashDate.parseDigits("13081981"))
        assertNull(SlashDate.parseDigits("1308198"))
        assertNull(SlashDate.parseDigits(""))
    }

    @Test
    fun invalidCalendarDatesRejected() {
        // 31 Feb, 29 Feb in a non-leap year, day 00, month 13, day 32.
        assertNull(SlashDate.parse("31/02/1981"))
        assertNull(SlashDate.parse("29/02/1981"))
        assertNull(SlashDate.parse("00/08/1981"))
        assertNull(SlashDate.parse("13/13/1981"))
        assertNull(SlashDate.parse("32/08/1981"))
        assertNull(SlashDate.parse("31-02-1981"))
        assertNull(SlashDate.parse(""))
        assertNull(SlashDate.parse("nonsense"))
    }

    @Test
    fun leapDayAcceptedInLeapYear() {
        assertEquals(LocalDate.of(1980, 2, 29), SlashDate.parse("29/02/1980"))
        assertEquals(LocalDate.of(1980, 2, 29), SlashDate.parse("1980-02-29"))
    }

    @Test
    fun formatParseRoundTrip() {
        val d = LocalDate.of(2026, 12, 27)
        assertEquals(d, SlashDate.parse(SlashDate.format(d)))
        assertTrue(SlashDate.format(d).length == 10)
    }

    @Test
    fun isoTextNormalizesToSlashDisplay() {
        // Regression (0.8.10): BTR prediction anchors stored ISO
        // "2002-12-15" into a dd/MM/yyyy field; its digits were
        // re-read as ddMMyyyy and shown as "20/02/1215" — a valid
        // year-1215 date that also crashed the 📅 picker.
        assertEquals("15/12/2002", SlashDate.toDisplayText("2002-12-15"))
        assertEquals("13/08/1981", SlashDate.toDisplayText("1981-08-13"))
        assertEquals("15/12/2002", SlashDate.toDisplayText("15/12/2002"))
        assertEquals("15/12/20", SlashDate.toDisplayText("15/12/20"))
        assertEquals("", SlashDate.toDisplayText(""))
        assertEquals("2002-13-45", SlashDate.toDisplayText("2002-13-45"))
    }

    @Test
    fun pickerSafeClampsToMaterialRange() {
        assertEquals(LocalDate.of(1800, 1, 1), SlashDate.pickerSafe(LocalDate.of(1215, 2, 20)))
        assertEquals(LocalDate.of(2150, 12, 31), SlashDate.pickerSafe(LocalDate.of(2200, 1, 1)))
        // Historical birth years used by Famous Charts must pass untouched.
        assertEquals(LocalDate.of(1879, 3, 14), SlashDate.pickerSafe(LocalDate.of(1879, 3, 14)))
        assertEquals(LocalDate.of(1863, 1, 12), SlashDate.pickerSafe(LocalDate.of(1863, 1, 12)))
        assertEquals(LocalDate.of(2002, 12, 15), SlashDate.pickerSafe(LocalDate.of(2002, 12, 15)))
    }
}
