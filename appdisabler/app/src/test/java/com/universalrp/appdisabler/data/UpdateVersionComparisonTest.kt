package com.universalrp.appdisabler.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVersionComparisonTest {
    @Test fun comparesNumericComponentsAndMissingSegments() {
        assertTrue(isNewerUpdateVersion("0.5.2", "0.5.1"))
        assertTrue(isNewerUpdateVersion("1.10", "1.9"))
        assertFalse(isNewerUpdateVersion("1.2.0", "1.2"))
        assertFalse(isNewerUpdateVersion("1.2", "1.2.0"))
        assertFalse(isNewerUpdateVersion("0.5.1", "0.5.2"))
    }

    @Test fun normalizesLeadingZeroesAndSupportsLargeComponents() {
        assertFalse(isNewerUpdateVersion("01.002", "1.2"))
        val large = "1." + "1".repeat(60)
        val larger = "1." + "1".repeat(59) + "2"
        assertTrue(isNewerUpdateVersion(large, "1.9"))
        assertTrue(isNewerUpdateVersion(larger, large))
    }

    @Test fun malformedOrOverlongValuesFailClosed() {
        for (value in listOf("", "1", "1.a", "1..2", "1.2.3.4.5", "1." + "9".repeat(64))) {
            assertFalse("candidate=$value", isNewerUpdateVersion(value, "1.2"))
            assertFalse("installed=$value", isNewerUpdateVersion("1.3", value))
        }
    }
}
