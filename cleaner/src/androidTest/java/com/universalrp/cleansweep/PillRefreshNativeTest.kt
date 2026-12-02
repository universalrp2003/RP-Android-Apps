package com.universalrp.cleansweep

import android.content.Context
import android.widget.LinearLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.universalrp.cleansweep.notify.NetworkLedMeterView
import com.universalrp.cleansweep.notify.PillResourceReader
import com.universalrp.cleansweep.notify.StatusPill
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Verifies real overlay updates and lifecycle using synthetic values, not a real phone sensor. */
@RunWith(AndroidJUnit4::class)
class PillRefreshNativeTest : ExactCandidateNativeTest() {
    @Test fun resourceChangesAreRetainedAndHealthUsesSameSnapshot() {
        val i = InstrumentationRegistry.getInstrumentation(); val c: Context = i.targetContext
        assertTrue(StatusPill.canDraw(c))
        val field = StatusPill::class.java.getDeclaredField("rootContainer").apply { isAccessible = true }
        fun meter(): NetworkLedMeterView = (field.get(StatusPill) as LinearLayout).getChildAt(1) as NetworkLedMeterView
        fun waitUi() = i.waitForIdleSync()
        try {
            StatusPill.setHealthScreenVisible(false)
            StatusPill.update(c,"12 MB",networkAvailable=true);waitUi()
            assertTrue(StatusPill.shouldSampleResources())
            StatusPill.updateResources(PillResourceReader.Reading(89,70));waitUi()
            i.runOnMainSync { assertEquals(89,meter().cpuPercent); assertEquals(70,meter().ramPercent) }
            StatusPill.updateResources(PillResourceReader.Reading(30,61));waitUi()
            i.runOnMainSync { assertEquals(30,meter().cpuPercent); assertEquals(61,meter().ramPercent) }
            // A later full network refresh must not overwrite a resource-only update.
            StatusPill.update(c,"13 MB",networkAvailable=false);waitUi()
            i.runOnMainSync { assertEquals(30,meter().cpuPercent); assertEquals(61,meter().ramPercent) }
            StatusPill.setHealthScreenVisible(true);waitUi()
            assertFalse(StatusPill.shouldSampleResources())
            StatusPill.updateHealthResources(691,2304,7200,2800);waitUi()
            i.runOnMainSync { assertEquals(29,meter().cpuPercent); assertEquals(61,meter().ramPercent) }
            StatusPill.updateResources(PillResourceReader.Reading(95,95));waitUi()
            StatusPill.update(c,"14 MB",networkAvailable=true);waitUi()
            i.runOnMainSync { assertEquals(29,meter().cpuPercent); assertEquals(61,meter().ramPercent) }
            StatusPill.updateHealthResources(2054,2304,7200,2700);waitUi()
            i.runOnMainSync { assertEquals(89,meter().cpuPercent); assertEquals(62,meter().ramPercent) }
            // Charging hides both rows even if a health or background update arrives late.
            StatusPill.update(c,"5 W",showNetworkMeter=false);waitUi()
            StatusPill.updateHealthResources(691,2304,7200,2800);waitUi()
            i.runOnMainSync { assertEquals(android.view.View.GONE,meter().visibility) }
            assertFalse(StatusPill.shouldSampleResources())
            StatusPill.setHealthScreenVisible(false);waitUi()
            StatusPill.updateResources(PillResourceReader.Reading(100,100));waitUi()
            i.runOnMainSync { assertEquals(android.view.View.GONE,meter().visibility) }
            StatusPill.remove();waitUi()
            StatusPill.updateResources(PillResourceReader.Reading(30,60));waitUi()
            i.runOnMainSync { assertNull("Late resource refresh cannot resurrect overlay",field.get(StatusPill)) }
        } finally {
            StatusPill.setHealthScreenVisible(false); StatusPill.remove();waitUi()
        }
    }
}
