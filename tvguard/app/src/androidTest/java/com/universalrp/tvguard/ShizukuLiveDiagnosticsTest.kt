package com.universalrp.tvguard

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.universalrp.tvguard.diagnostics.ShizukuDiagnostics
import com.universalrp.tvguard.diagnostics.ShizukuDiagnosticsPreferences
import com.universalrp.tvguard.ui.MainActivity
import com.universalrp.tvguard.overlay.buildPill
import com.universalrp.tvguard.overlay.OVERLAY_PROCESSES
import com.universalrp.tvguard.web.HubRemote
import com.universalrp.tvguard.web.HubShell
import java.util.regex.Pattern
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import rikka.shizuku.Shizuku

/** Runs only on the separate disposable emulator with a real Shizuku server. */
@RunWith(AndroidJUnit4::class)
class ShizukuLiveDiagnosticsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun realShizukuGrantAndProcessSnapshot() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("shizukuIntegration") == "true")
        val preferences = ShizukuDiagnosticsPreferences(compose.activity)
        val previous = preferences.enabled
        try {
            preferences.enabled = false
            compose.waitUntil(timeoutMillis = 30_000) {
                try { Shizuku.pingBinder() } catch (_: Exception) { false }
            }
            compose.onNodeWithTag("tab-tools").performClick()
            compose.onNodeWithTag("tools-shizuku").performClick()
            compose.onNodeWithTag("shizuku-toggle").performClick()
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            val allow = device.wait(Until.findObject(By.res("android:id/button1")), 15_000)
            assertNotNull("Shizuku permission dialog must appear", allow)
            allow.click()
            compose.waitUntil(timeoutMillis = 20_000) { ShizukuDiagnostics.ready() }
            val snapshot = ShizukuDiagnostics.read(compose.activity)
            assertNotNull("ps must produce a parseable snapshot", snapshot.processes)
            assertTrue("the app process must be visible", snapshot.processes!!.any { it.name == "com.universalrp.tvguard" })
            assertNotNull("a package count must be measured", snapshot.matchedPackages)
            assertTrue(snapshot.matchedPackages!! > 0)
            assertNotNull(snapshot.availableRam)
            assertNotNull(snapshot.storageFree)
            compose.runOnIdle {
                assertNotNull("connected diagnostics must add the process pill cell", buildPill(compose.activity).first.findViewWithTag<View>(OVERLAY_PROCESSES))
            }
            compose.onNodeWithTag("shizuku-toggle").performClick()
            assertFalse(preferences.enabled)
            compose.runOnIdle {
                assertNull("switching diagnostics off must remove the process pill cell", buildPill(compose.activity).first.findViewWithTag<View>(OVERLAY_PROCESSES))
            }

            // From 1.5.10 the browser remote sends its commands through this same service. These
            // are the remote's real commands; restart and power off are not run, they would end the test.
            assertTrue("remote commands must run as the shell user", HubShell.viaShizuku("test \"\$(id -u)\" = 2000"))
            assertFalse("a command that failed must not be reported as done", HubShell.viaShizuku("exit 3"))
            assertTrue("root or Shizuku must be found before a restart is promised", HubShell.available())
            assertTrue("a key must be accepted", HubShell.run(HubRemote.keyCommand(164, longPress = false)!!))
            assertTrue("a pointer click must be accepted", HubShell.run(HubRemote.tapCommand(HubRemote.Point(3, 3))))
            assertTrue("opening an app through the shell must be accepted", HubShell.run(HubRemote.SETTINGS_COMMAND))
            assertTrue(
                "Android settings must come to the front",
                device.wait(Until.hasObject(By.pkg(Pattern.compile(".*settings.*"))), 20_000)
            )
        } finally { preferences.enabled = previous }
    }
}
