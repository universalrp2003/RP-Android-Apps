package com.rpideas.secretmessage.wifitest

import android.view.WindowManager
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises real window flags and preference persistence; no claim about every OEM's captures. */
@RunWith(AndroidJUnit4::class)
class ScreenshotPrivacyNativeTest {
    @Test fun explicitOptInAndBackgroundProtection() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext
        val original = ScreenshotSettings.allowed(app)
        assertTrue(ScreenshotSettings.setAllowed(app, false))
        try {
            ActivityScenario.launch(WifiTestActivity::class.java).use { scenario ->
                fun secure() {
                    scenario.onActivity { assertTrue(it.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0) }
                }
                fun unsecure() {
                    scenario.onActivity { assertEquals(0, it.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) }
                }
                instrumentation.waitForIdleSync(); secure()
                scenario.onActivity { assertTrue(it.setScreenshotSetting(true)) }
                instrumentation.waitForIdleSync(); unsecure()
                assertTrue(ScreenshotSettings.allowed(app))
                scenario.moveToState(Lifecycle.State.STARTED)
                instrumentation.waitForIdleSync(); secure()
                scenario.moveToState(Lifecycle.State.RESUMED)
                instrumentation.waitForIdleSync(); unsecure()
                scenario.onActivity { assertTrue(it.setScreenshotSetting(false)) }
                instrumentation.waitForIdleSync(); secure()
                assertFalse(ScreenshotSettings.allowed(app))
            }
        } finally { ScreenshotSettings.setAllowed(app, original) }
    }
}
