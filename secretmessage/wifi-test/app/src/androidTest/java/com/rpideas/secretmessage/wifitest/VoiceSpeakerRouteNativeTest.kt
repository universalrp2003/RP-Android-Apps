package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Verifies the requested Android route and cleanup, not physical audio output. */
@RunWith(AndroidJUnit4::class)
class VoiceSpeakerRouteNativeTest {
    @Test fun explicitSpeakerRequestAndRelease() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(PackageManager.PERMISSION_GRANTED, ContextCompat.checkSelfPermission(app, Manifest.permission.MODIFY_AUDIO_SETTINGS))
        val manager = app.getSystemService(AudioManager::class.java)
        if (Build.VERSION.SDK_INT >= 31) {
            assumeTrue(manager.availableCommunicationDevices.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER })
        }
        val mode = manager.mode
        val route = VoiceSpeakerRoute(AndroidVoiceSpeakerRoute(app))
        try {
            assertTrue("Android did not accept the speaker request", route.setSpeaker(true))
            assertTrue(route.requested)
            if (Build.VERSION.SDK_INT >= 31) {
                assertEquals(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, manager.communicationDevice?.type)
            } else {
                @Suppress("DEPRECATION")
                assertTrue(manager.isSpeakerphoneOn)
            }
        } finally { route.close() }
        assertFalse(route.requested)
        assertEquals(mode, manager.mode)
    }
}
