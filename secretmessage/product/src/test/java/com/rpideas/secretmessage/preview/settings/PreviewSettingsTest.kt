package com.rpideas.secretmessage.preview.settings

import com.rpideas.secretmessage.preview.audio.BuiltInNotificationSound
import com.rpideas.secretmessage.preview.chat.MessageLifetime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PreviewSettingsTest {
    @Test
    fun defaultsUseTheDefaultLifetimeFirstToneAndNoLock() {
        val defaults = PreviewSettings()
        assertEquals(MessageLifetime.DEFAULT_LIFETIME_SECONDS, defaults.lifetimeSeconds)
        assertEquals(BuiltInNotificationSound.STEALTH_TAP, defaults.tone)
        assertFalse(defaults.appLockEnabled)
    }

    @Test
    fun sanitizedSettingsClampTheLifetimeAndFallBackToTheDefaultTone() {
        // There is no view-seconds slider to clamp any more; the lifetime is the only timer.
        assertEquals(MessageLifetime.MIN_LIFETIME_SECONDS,
            PreviewSettings(lifetimeSeconds = 0L).sanitized().lifetimeSeconds)
        assertEquals(MessageLifetime.MAX_LIFETIME_SECONDS,
            PreviewSettings(lifetimeSeconds = 999_999_999L).sanitized().lifetimeSeconds)
        assertEquals(4, PreviewSettings(toneId = 42).sanitized().toneId)
        assertEquals(4, PreviewSettings(toneId = 4).sanitized().toneId)
    }
}
