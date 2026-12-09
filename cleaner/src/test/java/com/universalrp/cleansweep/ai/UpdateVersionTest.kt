package com.universalrp.cleansweep.ai

import com.universalrp.updates.AppUpdates
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVersionTest {
    @Test fun numericVersionsCompareByComponents() {
        assertTrue(AppUpdates.newer("2.13", "2.9"))
        assertTrue(AppUpdates.newer("1.0.1", "1.0.0"))
        assertTrue(AppUpdates.newer("1.0.0.1", "1.0.0"))
        assertFalse(AppUpdates.newer("2.9", "2.13"))
        assertFalse(AppUpdates.newer("2.13", "2.13"))
        assertFalse(AppUpdates.newer("1.0.0", "1.0.0.0"))
    }

    @Test fun largeNumericComponentsDoNotOverflow() {
        assertTrue(AppUpdates.newer("2147483648.0", "2147483647.9"))
        assertTrue(AppUpdates.newer("999999999999999999999.1", "999999999999999999998.9"))
        assertFalse(AppUpdates.newer("0000000000000000000009.0", "9.0"))
    }

    @Test fun malformedOrUnreasonablyLongVersionsFailClosed() {
        assertFalse(AppUpdates.newer("broken", "2.13"))
        assertFalse(AppUpdates.newer("2.13-preview", "2.12"))
        assertFalse(AppUpdates.newer("2", "1.9"))
        assertFalse(AppUpdates.newer("9".repeat(65), "1.0"))
    }
}
