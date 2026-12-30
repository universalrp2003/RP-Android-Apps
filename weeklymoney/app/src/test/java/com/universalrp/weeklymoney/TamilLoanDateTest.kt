package com.universalrp.weeklymoney
import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.*
class TamilLoanDateTest {
    @Test fun verifiedLoanDateAndMonthBoundary() {
        assertEquals("ஐப்பசி 26", TamilLoanDate.label(LocalDate.of(2026,11,12)))
        assertEquals("ஐப்பசி 30", TamilLoanDate.label(LocalDate.of(2026,11,16)))
        assertEquals("கார்த்திகை 1", TamilLoanDate.label(LocalDate.of(2026,11,17)))
        assertEquals("கார்த்திகை 3", TamilLoanDate.label(LocalDate.of(2026,11,19)))
        assertEquals("தை 1", TamilLoanDate.label(LocalDate.of(2026,1,15)))
        assertEquals("மார்கழி 30", TamilLoanDate.label(LocalDate.of(2027,1,14)))
        assertEquals("தை 1", TamilLoanDate.label(LocalDate.of(2027,1,15)))
        assertEquals("மாசி 1", TamilLoanDate.label(LocalDate.of(2027,2,14)))
        assertEquals("சித்திரை 1", TamilLoanDate.label(LocalDate.of(2027,4,14)))
        assertEquals("ஆடி 1", TamilLoanDate.label(LocalDate.of(2027,7,17)))
        assertEquals("ஐப்பசி 26", TamilLoanDate.label(LocalDate.of(2027,11,12)))
        assertEquals("கார்த்திகை 1", TamilLoanDate.label(LocalDate.of(2027,11,17)))
        assertEquals("மார்கழி 1", TamilLoanDate.label(LocalDate.of(2027,12,17)))
        assertEquals("மார்கழி 15", TamilLoanDate.label(LocalDate.of(2027,12,31)))
        assertNull(TamilLoanDate.label(LocalDate.of(2028,11,12)))
        assertNull(TamilLoanDate.label(LocalDate.of(2025,11,12)))
    }
}
