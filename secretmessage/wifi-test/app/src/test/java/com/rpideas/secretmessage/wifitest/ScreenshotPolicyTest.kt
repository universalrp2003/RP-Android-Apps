package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class ScreenshotPolicyTest {
    @Test fun defaultIsProtectedAndCaptureRequiresExplicitOptIn() {
        assertTrue(ScreenshotPolicy.secure(allowed = false, foreground = true, locked = false, syntheticEmulator = false))
        assertFalse(ScreenshotPolicy.secure(allowed = true, foreground = true, locked = false, syntheticEmulator = false))
    }
    @Test fun lockAndBackgroundStayProtectedEvenAfterOptInOrTestException() {
        for (test in listOf(false, true)) for (allowed in listOf(false, true)) {
            assertTrue(ScreenshotPolicy.secure(allowed, foreground = false, locked = false, syntheticEmulator = test))
            assertTrue(ScreenshotPolicy.secure(allowed, foreground = true, locked = true, syntheticEmulator = test))
        }
        assertFalse(ScreenshotPolicy.secure(allowed = false, foreground = true, locked = false, syntheticEmulator = true))
    }
}
