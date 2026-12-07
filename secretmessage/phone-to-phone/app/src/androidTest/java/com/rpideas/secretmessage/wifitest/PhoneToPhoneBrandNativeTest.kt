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
        // ActivityInfo exposes no showWhenLocked or turnScreenOn field — the earlier version of this
        // test asserted both and therefore never compiled. Those two attributes are checked against
        // the manifest source by tools/tests/test_secret_tv_alerting.py instead, which is the right
        // place for a static declaration. What is checked here is what the platform actually
        // reports for the installed package: singleTop, so a second ring reuses the open activity.
        assertEquals("singleTop is required so a ring reuses the open activity",
            ActivityInfo.LAUNCH_SINGLE_TOP, activity.launchMode)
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

    @Test fun androidShareSheetResolvesSinglePhotosAndFiles() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        for (mime in listOf("image/jpeg", "video/mp4", "audio/mpeg", "application/pdf", "text/plain")) {
            val intent = Intent(Intent.ACTION_SEND).setType(mime).setPackage(app.packageName)
            val result = app.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            assertNotNull("No share target for $mime", result)
            assertEquals("com.rpideas.secretmessage.wifitest.WifiTestActivity", result!!.activityInfo.name)
            assertEquals("Phone to Phone", result.loadLabel(app.packageManager).toString())
        }
    }

    @Test fun sharedInputsAreParsedWithoutSendingAndMultipleFilesAreNotSilentlyDropped() {
        val uri = Uri.parse("content://example/images/42")
        val file = SharedInbox.read(Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri))
        assertEquals(listOf(uri), (file as SharedInbox.Received.Files).uris)
        val text = SharedInbox.read(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Hello"))
        assertEquals("Hello", (text as SharedInbox.Received.Text).value)
        val bad = SharedInbox.read(Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, Uri.parse("file:///private/file")))
        assertTrue(bad is SharedInbox.Received.Unusable)
        val multiple = SharedInbox.read(Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/jpeg").putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(uri, uri)))
        assertTrue(multiple is SharedInbox.Received.Unusable)
    }

    private fun assertResolves(manager: PackageManager, packageName: String, uri: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(packageName)
        assertNotNull("No activity for $uri", manager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY))
    }
}
