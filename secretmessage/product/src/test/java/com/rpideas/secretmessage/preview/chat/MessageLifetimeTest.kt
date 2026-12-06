package com.rpideas.secretmessage.preview.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The lifetime choices the owner asked for, and the rules that stop them surprising anyone. */
class MessageLifetimeTest {
    @Test
    fun `exactly three lifetime choices are offered`() {
        // The owner's list: 6 hours, 1 day, 7 days. The five short 1–5 minute presets used to sit
        // in front of these and are gone — they were left over from the deleted slider and made
        // the settings screen look like there were two competing timers.
        assertEquals(listOf(6 * 3_600L, 86_400L, 7 * 86_400L), MessageLifetime.presets().map { it.seconds })
        assertFalse("an hour was never in the agreed set", 3_600L in MessageLifetime.presets().map { it.seconds })
        assertTrue("a shorter life is still possible through the custom field",
            MessageLifetime.custom(120L).seconds == 120L)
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
    fun `nothing between a minute and six hours is offered as a preset`() {
        // A deliberate gap, not an oversight: shorter lives are the person's own choice through the
        // custom field, and the presets are the three planned-conversation lengths.
        val presets = MessageLifetime.presets().map { it.seconds }
        assertTrue(presets.none { it > 60L && it < 6 * 3_600L })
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
        // Six hours is one of the three presets, so typing it must not be labelled as "yours".
        assertFalse(MessageLifetime.custom(6 * 3_600L).isCustom)
        // Five minutes used to be a preset. It is not any more, so it is now a custom value, and
        // the screen should say so rather than pretending it is one of the offered choices.
        assertTrue(MessageLifetime.custom(300L).isCustom)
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
