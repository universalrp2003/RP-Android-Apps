package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.app.NotificationManager
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Checks notification lifecycle; the no-audio emulator cannot prove an audible ringtone. */
@RunWith(AndroidJUnit4::class)
class VoiceIncomingNotificationTest {
    @Test fun bundledAlertResourcesCanBeOpened() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        for (name in listOf("stealth_double_tap", "secret_message_ring")) {
            val uri = android.net.Uri.parse("android.resource://${app.packageName}/raw/$name")
            app.contentResolver.openInputStream(uri)!!.use { input ->
                assertEquals("RIFF", String(ByteArray(4).also { assertEquals(4, input.read(it)) }, Charsets.US_ASCII))
            }
            assertNotNull(android.media.RingtoneManager.getRingtone(app, uri))
        }
    }
    @Test fun incomingAlertPostsAndRemovesGenericNotification() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(PackageManager.PERMISSION_GRANTED, ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS))
        val manager = app.getSystemService(NotificationManager::class.java)
        val alert = VoiceIncomingAlert(AndroidIncomingVoiceAlert(app))
        try {
            alert.update(VoiceCallCoordinator.State(handshake = VoiceHandshake.State(VoiceHandshake.Phase.RINGING_IN)))
            val posted = manager.activeNotifications.firstOrNull { it.id == AndroidIncomingVoiceAlert.NOTIFICATION_ID }
            assertNotNull("Incoming notification was not posted", posted)
            assertEquals(AndroidIncomingVoiceAlert.CHANNEL_ID, posted!!.notification.channelId)
            alert.update(VoiceCallCoordinator.State(handshake = VoiceHandshake.State(VoiceHandshake.Phase.ACCEPTED)))
            // NotificationManager may apply cancellation asynchronously, even after cancel returns.
            val deadline = android.os.SystemClock.elapsedRealtime() + 5_000L
            while (manager.activeNotifications.any { it.id == AndroidIncomingVoiceAlert.NOTIFICATION_ID } &&
                android.os.SystemClock.elapsedRealtime() < deadline) Thread.sleep(50)
            assertNull(manager.activeNotifications.firstOrNull { it.id == AndroidIncomingVoiceAlert.NOTIFICATION_ID })
        } finally { alert.close() }
    }
}
