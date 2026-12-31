package com.universalrp.rpastrology.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Owner 0.8.22: Tamil vowel signs and pulli survive PDF file names. */
class HoroscopePdfNameTest {

    @Test
    fun tamilNameKeepsMarksAndSpaceBecomesUnderscore() {
        assertEquals("வான்_காட்சி", safeFileComponent("வான் காட்சி"))
    }

    @Test
    fun unsafeCharactersBecomeUnderscoresAndBlankFallsBack() {
        assertEquals("RP_ALL_a_b", safeFileComponent("RP/ALL a/b"))
        assertEquals("horoscope", safeFileComponent("   "))
    }
}
