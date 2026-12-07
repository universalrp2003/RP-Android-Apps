package com.rpideas.secretmessage.wifitest

import android.content.SharedPreferences
import com.rpideas.secretmessage.preview.BuildConfig
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneDefaultSettingsTest {
    private fun preferences(values: Map<String, Boolean>): SharedPreferences =
        Proxy.newProxyInstance(SharedPreferences::class.java.classLoader, arrayOf(SharedPreferences::class.java)) { _, method, args ->
            when (method.name) {
                "getBoolean" -> values[args!![0] as String] ?: args[1] as Boolean
                else -> throw AssertionError("Unexpected SharedPreferences method: ${method.name}")
            }
        } as SharedPreferences

    @Test fun defaultsAreLimitedToPhoneToPhone() {
        assertTrue(AppSwitches.defaultRestart("Phone to Phone"))
        assertFalse(AppSwitches.defaultRestart("Secret Message"))
        assertTrue(ScreenshotSettings.defaultAllowed("Phone to Phone"))
        assertFalse(ScreenshotSettings.defaultAllowed("Secret Message"))
        val fresh = preferences(emptyMap())
        assertEquals(BuildConfig.APP_BRAND == "Phone to Phone", AppSwitches.stopOnRestart(fresh))
        assertEquals(BuildConfig.APP_BRAND == "Phone to Phone", ScreenshotSettings.allowed(fresh))
    }

    @Test fun explicitChoicesOverrideDefaults() {
        val off = preferences(mapOf("stop_on_restart_on" to false, "allow_screenshots" to false))
        val on = preferences(mapOf("stop_on_restart_on" to true, "allow_screenshots" to true))
        assertFalse(AppSwitches.stopOnRestart(off)); assertFalse(ScreenshotSettings.allowed(off))
        assertTrue(AppSwitches.stopOnRestart(on)); assertTrue(ScreenshotSettings.allowed(on))
        assertFalse(RestartPolicy.shouldResumeAfterBoot(frozen = true, enabled = true))
        assertTrue(ScreenshotPolicy.secure(allowed = true, foreground = false, locked = false, syntheticEmulator = false))
        assertTrue(ScreenshotPolicy.secure(allowed = true, foreground = true, locked = true, syntheticEmulator = false))
    }
}
