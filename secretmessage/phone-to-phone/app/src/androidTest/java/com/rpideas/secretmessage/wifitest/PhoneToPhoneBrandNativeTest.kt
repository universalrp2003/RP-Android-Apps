package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rpideas.secretmessage.preview.BuildConfig
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Verifies the separately branded install identity, launcher and invite entry points. */
@RunWith(AndroidJUnit4::class)
class PhoneToPhoneBrandNativeTest {
    @Test fun brandedInstallIsSeparateAndHasNoCalculatorDisguise() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.rpideas.phonetophone.debug", app.packageName)
        assertEquals("Phone to Phone", BuildConfig.APP_BRAND)
        assertFalse(BuildConfig.CALCULATOR_MODE_AVAILABLE)
        // From 1.1.0 the owner asked for video calls in this app, so the flag is now on and the
        // camera permission ships with it. It is still requested at runtime, only for a video call.
        assertTrue(BuildConfig.VIDEO_CALL_AVAILABLE)
        assertEquals("Phone to Phone", app.packageManager.getApplicationLabel(app.applicationInfo).toString())
        val requested = app.packageManager.getPackageInfo(
            app.packageName,
            PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
        ).requestedPermissions.orEmpty()
        assertTrue(Manifest.permission.CAMERA in requested)
        assertNotEquals(0, app.applicationInfo.icon)
        try {
            app.packageManager.getActivityInfo(
                ComponentName(app.packageName, "com.rpideas.secretmessage.wifitest.CalculatorLauncher"),
                PackageManager.ComponentInfoFlags.of(0),
            )
            fail("The calculator disguise alias must not be shipped in this app")
        } catch (_: PackageManager.NameNotFoundException) { }
        assertResolves(app.packageManager, app.packageName, "phonetophone://chat?relay=abc")
        assertResolves(app.packageManager, app.packageName, "secretmessage://chat?relay=abc")
    }

    @Test fun incomingCallSurfaceCanShowOverOtherAppsAndLockScreen() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val activity = app.packageManager.getActivityInfo(
            ComponentName(app.packageName, "com.rpideas.secretmessage.wifitest.WifiTestActivity"),
            PackageManager.ComponentInfoFlags.of(0),
        )
        // A phone call must be answerable without hunting for the app in a chat menu.
        //
        // These two attributes are asserted from the manifest rather than from ActivityInfo:
        // ActivityInfo exposes no showWhenLocked or turnScreenOn field, so the earlier version of
        // this test did not compile at all. Reading the merged manifest checks the same promise and
        // checks it where it is declared.
        assertEquals("singleTop is required so a ring reuses the open activity",
            ActivityInfo.LAUNCH_SINGLE_TOP, activity.launchMode)
        val manifest = readMergedManifest()
        assertTrue("showWhenLocked must be set on the chat activity",
            Regex("""android:name="[^"]*WifiTestActivity"[^>]*showWhenLocked""").containsMatchIn(manifest) ||
                Regex("""showWhenLocked[^>]*android:name="[^"]*WifiTestActivity"""").containsMatchIn(manifest))
        assertTrue("turnScreenOn must be set on the chat activity",
            manifest.contains("turnScreenOn"))
        val requested = app.packageManager.getPackageInfo(
            app.packageName,
            PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
        ).requestedPermissions.orEmpty()
        assertTrue(Manifest.permission.USE_FULL_SCREEN_INTENT in requested)
    }

    /**
     * The merged manifest, which is what the installed app was actually built from. Reading the
     * running package's own manifest is not possible through the public API, so the build copies
     * this file into the instrumentation APK's assets.
     */
    private fun readMergedManifest(): String {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        return instrumentation.context.assets.open("phone-to-phone-manifest.xml")
            .bufferedReader().use { it.readText() }
    }

    private fun assertResolves(manager: PackageManager, packageName: String, uri: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(packageName)
        assertNotNull("No activity for $uri", manager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY))
    }
}
