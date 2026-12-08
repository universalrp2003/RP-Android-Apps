package com.universalrp.appdisabler.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppRowStatusTest {
    private fun app(
        enabled: Boolean = true,
        suspended: Boolean = false,
        suspensionKnown: Boolean = true,
        remembered: Boolean = false,
        stopped: Boolean = false,
    ) = AppInfo(
        packageName = "example.pkg",
        label = "Example",
        isSystem = false,
        isEnabled = enabled,
        isSuspended = suspended,
        isSuspensionKnown = suspensionKnown,
        isSuspensionRemembered = remembered,
        isStopped = stopped,
    )

    @Test fun visibleProcessIsExplicitForSuspendedAndDisabledRows() {
        val live = setOf("example.pkg")
        assertEquals("● suspended · running now", appRowStatus(app(suspended = true), live))
        assertEquals("● disabled + suspended · running now", appRowStatus(app(enabled = false, suspended = true), live))
        assertEquals("● disabled · running now", appRowStatus(app(enabled = false), live))
    }

    @Test fun privateSubprocessIsShownAsRunningForItsPackage() {
        assertEquals(
            "● suspended · running now",
            appRowStatus(app(suspended = true), setOf("example.pkg:remote"))
        )
    }

    @Test fun suspensionIsNeverPresentedAsProcessTermination() {
        assertEquals("● suspended · may still run", appRowStatus(app(suspended = true), emptySet()))
        assertEquals("● suspended · may still run", appRowStatus(app(suspended = true), null))
        assertEquals("● disabled + suspended · may run", appRowStatus(app(enabled = false, suspended = true), emptySet()))
    }

    @Test fun unknownAndRecoveryHintRemainDistinct() {
        assertEquals("● suspension unknown · Enable to recover", appRowStatus(app(suspensionKnown = false, remembered = true), emptySet()))
        assertEquals("● suspension status unknown", appRowStatus(app(suspensionKnown = false), emptySet()))
        assertEquals("● suspension unknown · running now", appRowStatus(app(suspensionKnown = false), setOf("example.pkg")))
    }

    @Test fun ordinaryRunningAndStoppedRowsAreNotConfused() {
        assertEquals("● running now", appRowStatus(app(), setOf("example.pkg")))
        assertEquals("● marked stopped by Android", appRowStatus(app(stopped = true), emptySet()))
        assertNull(appRowStatus(app(), emptySet()))
        assertNull(appRowStatus(app(), null))
    }
}
