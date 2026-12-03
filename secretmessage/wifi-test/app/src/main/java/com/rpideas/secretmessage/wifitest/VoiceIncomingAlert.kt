package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/** Alert only for an incoming invitation on the current verified, foreground chat. */
internal class VoiceIncomingAlert(private val alert: Alert) : AutoCloseable {
    interface Alert : AutoCloseable { fun start(); fun stop() }
    private var ringing = false
    private var closed = false

    @Synchronized fun update(state: VoiceCallCoordinator.State) {
        if (closed) return
        val desired = state.handshake.phase == VoiceHandshake.Phase.RINGING_IN &&
            !state.connecting && !state.connected && state.error == null
        if (desired == ringing) return
        ringing = desired
        runCatching { if (desired) alert.start() else alert.stop() }
    }
    @Synchronized override fun close() {
        if (closed) return
        closed = true
        ringing = false
        runCatching { alert.close() }
    }
}

/** Notification and the phone's own ringtone; never include peer identity or message content. */
internal class AndroidIncomingVoiceAlert(context: Context) : VoiceIncomingAlert.Alert {
    private val app = context.applicationContext
    private var ringtone: Ringtone? = null
    private var scheduler: ScheduledExecutorService? = null
    private var closed = false

    @Synchronized override fun start() {
        if (closed || scheduler != null) return
        // Notification permission, a blocked channel, silent/vibrate and DND are user choices.
        val manager = app.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(manager)
        if (!notificationsAllowed() || !manager.areNotificationsEnabled() ||
            manager.getNotificationChannel(CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE) return
        showNotification()
        val uri = runCatching { RingtoneManager.getActualDefaultRingtoneUri(app, RingtoneManager.TYPE_RINGTONE) }.getOrNull() ?: return
        val ring = runCatching { RingtoneManager.getRingtone(app, uri) }.getOrNull() ?: return
        runCatching {
            ring.audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        }
        ringtone = ring
        val executor = Executors.newSingleThreadScheduledExecutor()
        scheduler = executor
        executor.scheduleAtFixedRate({
            synchronized(this) {
                if (closed || scheduler !== executor) return@synchronized
                val audio = app.getSystemService(AudioManager::class.java)
                val notificationManager = app.getSystemService(NotificationManager::class.java)
                val allowed = notificationsAllowed() && notificationManager?.areNotificationsEnabled() == true &&
                    notificationManager.getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE &&
                    notificationManager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL &&
                    audio?.ringerMode == AudioManager.RINGER_MODE_NORMAL && audio.getStreamVolume(AudioManager.STREAM_RING) > 0
                runCatching {
                    if (allowed && !ring.isPlaying) ring.play()
                    if (!allowed && ring.isPlaying) ring.stop()
                }
            }
        }, 0, 1, TimeUnit.SECONDS)
    }

    @Synchronized override fun stop() {
        scheduler?.shutdownNow(); scheduler = null
        ringtone?.let { runCatching { it.stop() } }; ringtone = null
        NotificationManagerCompat.from(app).cancel(NOTIFICATION_ID)
    }
    @Synchronized override fun close() {
        if (closed) return
        closed = true
        stop()
    }

    private fun notificationsAllowed() = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun ensureChannel(manager: NotificationManager) {
        val discreet = NotificationAppearance.discreet(app)
        val channel = NotificationChannel(CHANNEL_ID, if (discreet) "Notifications" else tr("Voice call alerts"), NotificationManager.IMPORTANCE_HIGH)
        channel.description = if (discreet) "Incoming notifications." else tr("Incoming voice calls while a chat is open.")
        // A separate ringtone loop is stopped immediately on state changes. Do not play two sounds.
        channel.setSound(null, null)
        channel.enableVibration(false)
        manager.createNotificationChannel(channel)
    }
    private fun showNotification() {
        val discreet = NotificationAppearance.discreet(app)
        val open = PendingIntent.getActivity(app, 43, Intent(app, WifiTestActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val note = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(NotificationAppearance.icon(app))
            .setContentTitle(NotificationAppearance.title(app))
            .setContentText(if (discreet) tr("Tap to open") else tr("Incoming voice call"))
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setOngoing(true)
            .setTimeoutAfter(46_000L)
            .build()
        runCatching { NotificationManagerCompat.from(app).notify(NOTIFICATION_ID, note) }
    }
    internal companion object {
        const val CHANNEL_ID = "voice_incoming"
        const val NOTIFICATION_ID = 43
    }
}
