package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.ComponentName
import android.content.Intent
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
        assertFalse(BuildConfig.VIDEO_CALL_AVAILABLE)
        assertEquals("Phone to Phone", app.packageManager.getApplicationLabel(app.applicationInfo).toString())
        val requested = app.packageManager.getPackageInfo(
            app.packageName,
            PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
        ).requestedPermissions.orEmpty()
        assertFalse(Manifest.permission.CAMERA in requested)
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

    private fun assertResolves(manager: PackageManager, packageName: String, uri: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(packageName)
        assertNotNull("No activity for $uri", manager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY))
    }
}
