package com.rpideas.secretmessage.preview.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The lifetime choices the owner asked for, and the rules that stop them surprising anyone. */
class MessageLifetimeTest {
    @Test
    fun `seconds hours and days are all offered`() {
        // The exact list the owner asked for. An hour used to be asserted here; it was never in the
        // agreed set (60–300 s, then 6 hours, then days), so the test was describing a screen that
        // does not exist. Six hours is the first long value.
        val presets = MessageLifetime.presets().map { it.seconds }
        for (seconds in listOf(60L, 120L, 180L, 240L, 300L)) {
            assertTrue("$seconds s must be offered", seconds in presets)
        }
        assertTrue("six hours must be offered", 6 * 3_600L in presets)
        assertTrue("a day must be offered", 86_400L in presets)
        assertTrue("a week must be offered", 7 * 86_400L in presets)
        assertFalse("an hour was never in the agreed set", 3_600L in presets)
    }

    @Test
    fun `the longest choice is seven days`() {
        assertEquals(7L * 24 * 60 * 60, MessageLifetime.MAX_LIFETIME_SECONDS)
        assertEquals(MessageLifetime.MAX_LIFETIME_SECONDS, MessageLifetime.presets().maxOf { it.seconds })
    }

    @Test
    fun `six hours and one day are offered, and the default is six hours`() {
        val presets = MessageLifetime.presets().map { it.seconds }
        assertTrue("six hours must be offered", 6 * 3_600L in presets)
        assertTrue("one day must be offered", 86_400L in presets)
        assertEquals(6 * 3_600L, MessageLifetime.DEFAULT_LIFETIME_SECONDS)
    }

    @Test
    fun `nothing between five minutes and six hours is offered`() {
        // A deliberate gap, not an oversight: the short values mean "while we talk", the long ones
        // mean "later". A 90 minute option would be neither.
        val presets = MessageLifetime.presets().map { it.seconds }
        assertTrue(presets.none { it > 300L && it < 6 * 3_600L })
    }

    @Test
    fun `there is no lifetime that never ends`() {
        assertTrue(MessageLifetime.presets().all { it.seconds <= MessageLifetime.MAX_LIFETIME_SECONDS })
        // Even a number far past the cap is clamped, never accepted as "forever".
        assertEquals(MessageLifetime.MAX_LIFETIME_SECONDS, MessageLifetime.clampLifetime(Long.MAX_VALUE))
    }

    @Test
    fun `a lifetime below the floor is raised rather than accepted`() {
        assertEquals(MessageLifetime.MIN_LIFETIME_SECONDS, MessageLifetime.clampLifetime(1L))
        assertEquals(MessageLifetime.MIN_LIFETIME_SECONDS, MessageLifetime.clampLifetime(-5L))
    }

    @Test
    fun `a custom value is not snapped to a preset`() {
        // Seven minutes is not in the list, and must stay seven minutes.
        val sevenMinutes = MessageLifetime.custom(7 * 60L)
        assertEquals(420L, sevenMinutes.seconds)
        assertTrue(sevenMinutes.isCustom)
    }

    @Test
    fun `a custom value equal to a preset is not marked custom`() {
        assertFalse(MessageLifetime.custom(300L).isCustom)
    }

    @Test
    fun `old short seconds are still recognised as short`() {
        // v1.1.0 only ever stored 60..300 seconds.
        assertTrue(MessageLifetime.isShortLifetime(60L))
        assertTrue(MessageLifetime.isShortLifetime(300L))
        assertFalse(MessageLifetime.isShortLifetime(301L))
        assertFalse(MessageLifetime.isShortLifetime(86_400L))
    }

    @Test
    fun `descriptions read the way a person would say them`() {
        assertEquals("5 minutes", MessageLifetime.describe(300L))
        assertEquals("1 minute", MessageLifetime.describe(60L))
        assertEquals("1 hour", MessageLifetime.describe(3_600L))
        assertEquals("7 days", MessageLifetime.describe(7 * 86_400L))
        assertEquals("30 days", MessageLifetime.describe(30 * 86_400L))
    }
}
