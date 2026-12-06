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
    fun sanitizedSettingsKeepOnlyTheThreeOfferedLifetimesAndFallBackToTheDefaultTone() {
        // The "your own, in minutes" box is gone, so the three presets are the only real values.
        // A phone that stored something else — including the old "up to 10080" minutes the owner
        // saw — is snapped to the nearest preset instead of keeping an invisible fourth option.
        assertEquals(MessageLifetime.DEFAULT_LIFETIME_SECONDS,
            PreviewSettings(lifetimeSeconds = 0L).sanitized().lifetimeSeconds)
        assertEquals(7 * 86_400L,
            PreviewSettings(lifetimeSeconds = 999_999_999L).sanitized().lifetimeSeconds)
        assertEquals(10_080L * 60L, PreviewSettings(lifetimeSeconds = 10_080L * 60L).sanitized().lifetimeSeconds)
        assertEquals(4, PreviewSettings(toneId = 42).sanitized().toneId)
        assertEquals(4, PreviewSettings(toneId = 4).sanitized().toneId)
    }
}
