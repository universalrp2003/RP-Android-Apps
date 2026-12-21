package com.universalrp.tvguard

import com.universalrp.tvguard.care.CareData
import com.universalrp.tvguard.care.CareSnapshot
import com.universalrp.tvguard.overlay.OverlayAppearance
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CareDataTest {
    @Test fun unitsAndUnknownAreHonest() {
        assertEquals("1.00 GB / 0.93 GiB", CareData.size(1_000_000_000))
        assertEquals("Unavailable", CareData.size(null))
        assertEquals("Unavailable", CareData.size(-1))
    }
    @Test fun reportIsAllowlistedAndDoesNotLeakModel() {
        val s = CareSnapshot("PRIVATE MODEL", "14", 34, 1, 2, 3, 4, null, null,
            "unavailable", null, false, null, false)
        val report = CareData.report(s, "1.5.12")
        assertFalse(report.contains("PRIVATE MODEL"))
        assertTrue(report.contains("Unavailable"))
        assertTrue(report.contains("not physical-capacity verification"))
        assertTrue(report.contains("Android: 14, API 34"))
    }
    @Test fun processPillChoiceIsIndependentOfDiagnostics() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = com.universalrp.tvguard.diagnostics.ShizukuDiagnosticsPreferences(context)
        prefs.enabled = true; prefs.overlayProcesses = false
        val again = com.universalrp.tvguard.diagnostics.ShizukuDiagnosticsPreferences(context)
        assertTrue(again.enabled); assertFalse(again.overlayProcesses)
        again.enabled = false
        assertFalse(again.overlayProcesses)
        again.overlayProcesses = true
    }

    @Test fun appearanceDefaultsAndPersistence() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("overlay_appearance", 0).edit().clear().commit()
        val p = OverlayAppearance(context)
        assertFalse(p.labels); assertEquals(1, p.size); assertEquals(0, p.colour)
        p.labels = true; p.size = 2; p.colour = 1
        val again = OverlayAppearance(context)
        assertTrue(again.labels); assertEquals(2, again.size); assertEquals(1, again.colour)
    }
}
