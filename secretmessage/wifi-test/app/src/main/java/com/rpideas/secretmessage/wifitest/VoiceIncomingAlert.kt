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
import android.net.Uri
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
internal class AndroidIncomingVoiceAlert(context: Context, private val video: Boolean = false) : VoiceIncomingAlert.Alert {
    private val app = context.applicationContext
    private val channelId get() = if (video) VIDEO_CHANNEL_ID else CHANNEL_ID
    private val notificationId get() = if (video) VIDEO_NOTIFICATION_ID else NOTIFICATION_ID
    private var ringtone: Ringtone? = null
    private var scheduler: ScheduledExecutorService? = null
    private var closed = false

    @Synchronized override fun start() {
        if (closed || scheduler != null) return
        live.add(this)
        // Frozen means the phone stays quiet: no ringtone, no notification, no vibration.
        if (AppSwitches.blocked(AppSwitches.frozen(app), AppSwitches.Action.RECEIVE_CALL_ALERT)) return
        // Notification permission, a blocked channel, silent/vibrate and DND are user choices.
        val manager = app.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(manager)
        if (!notificationsAllowed() || !manager.areNotificationsEnabled() ||
            manager.getNotificationChannel(channelId)?.importance == NotificationManager.IMPORTANCE_NONE) return
        showNotification()
        val uri = Uri.parse("android.resource://${app.packageName}/raw/secret_message_ring")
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
                    notificationManager.getNotificationChannel(channelId)?.importance != NotificationManager.IMPORTANCE_NONE &&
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
        NotificationManagerCompat.from(app).cancel(notificationId)
    }
    @Synchronized override fun close() {
        if (closed) return
        closed = true
        stop()
        live.remove(this)
    }

    private fun notificationsAllowed() = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun ensureChannel(manager: NotificationManager) {
        val discreet = NotificationAppearance.discreet(app)
        val channel = NotificationChannel(channelId, if (discreet) "Notifications" else tr(if (video) "Video call alerts" else "Voice call alerts"), NotificationManager.IMPORTANCE_HIGH)
        channel.description = if (discreet) "Incoming notifications." else tr(if (video) "Incoming video calls while a chat is open." else "Incoming voice calls while a chat is open.")
        // A separate ringtone loop is stopped immediately on state changes. Do not play two sounds.
        channel.setSound(null, null)
        channel.enableVibration(false)
        manager.createNotificationChannel(channel)
    }
    private fun showNotification() {
        val discreet = NotificationAppearance.discreet(app)
        val open = PendingIntent.getActivity(app, notificationId, Intent(app, WifiTestActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val note = NotificationCompat.Builder(app, channelId)
            .setSmallIcon(NotificationAppearance.icon(app))
            .setContentTitle(NotificationAppearance.title(app))
            .setContentText(if (discreet) tr("Tap to open") else tr(if (video) "Incoming video call" else "Incoming voice call"))
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setOngoing(true)
            .setTimeoutAfter(46_000L)
            .build()
        runCatching { NotificationManagerCompat.from(app).notify(notificationId, note) }
    }
    internal companion object {
        const val CHANNEL_ID = "voice_incoming"
        const val NOTIFICATION_ID = 43
        const val VIDEO_CHANNEL_ID = "video_incoming"
        const val VIDEO_NOTIFICATION_ID = 44

        /**
         * Every alert that is currently able to make a sound.
         *
         * Freeze needs a way to silence what is already ringing: switching it on while a call rings
         * would otherwise leave the ringtone playing with nothing on screen to answer, which is the
         * opposite of what the switch promises.
         */
        private val live = java.util.Collections.newSetFromMap(
            java.util.concurrent.ConcurrentHashMap<AndroidIncomingVoiceAlert, Boolean>(),
        )

        /** Stops every alert that is sounding now, without closing the objects that own them. */
        fun silenceAll() {
            live.toList().forEach { alert -> runCatching { alert.stop() } }
        }
    }
}
