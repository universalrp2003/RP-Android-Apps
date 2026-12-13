package com.universalrp.smsguard.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.universalrp.smsguard.R
import com.universalrp.smsguard.data.GuardSettingsStore
import java.util.concurrent.atomic.AtomicInteger

/**
 * Keeps the phone and this app running for exactly as long as a message is being read aloud.
 *
 * Until 1.1.26 an announcement was handed to a background thread and the SMS broadcast was
 * then finished. From that moment nothing told Android the app was still busy: the wake lock
 * taken for the incoming-SMS check had been released, the process was "cached", and with the
 * screen off the processor could go back to sleep (or the system could freeze the app) while
 * the voice was still being prepared. The message was then spoken whenever the phone next let
 * the app run - minutes later - or not at all.
 *
 * Two things now cover the whole announcement, and nothing beyond it:
 *  - a partial wake lock, so the processor stays on while the voice is prepared and played;
 *  - [SmsAnnouncementService], a short foreground service that shows "Reading message aloud"
 *    with a Stop button, so the app is not frozen or stopped half-way.
 *
 * Both end the moment the last queued announcement ends, and the wake lock times out on its
 * own if anything goes wrong.
 */
object AnnouncementKeepAlive {
    private const val WAKE_TAG = "SmsGuard:Announcement"

    /** Upper bound for one utterance: the longest allowed readout is 90 s of speech. */
    private const val WAKE_TIMEOUT_MS = 4L * 60L * 1000L

    private val activeJobs = AtomicInteger(0)
    private var wakeLock: PowerManager.WakeLock? = null

    /** True once Android has accepted the service as a foreground service for this readout. */
    @Volatile
    var foregroundConfirmed: Boolean = false
        internal set

    fun isIdle(): Boolean = activeJobs.get() <= 0

    /** @return true when the service could be asked to start. */
    @Synchronized
    fun begin(context: Context): Boolean {
        val appCtx = context.applicationContext
        if (activeJobs.getAndIncrement() <= 0) foregroundConfirmed = false
        acquire(appCtx)
        // startService, not startForegroundService: the latter obliges the app to become a
        // foreground service within seconds and crashes it otherwise. Android permits an
        // ordinary start here because delivering an SMS puts the default SMS app on its
        // short-lived allow-list; where it does not, this throws and only the wake lock is used.
        return runCatching {
            appCtx.startService(Intent(appCtx, SmsAnnouncementService::class.java))
        }.getOrNull() != null
    }

    /** Re-arms the wake-lock timeout before each line of a long one-by-one readout. */
    @Synchronized
    fun extend(context: Context) {
        if (!isIdle()) acquire(context.applicationContext)
    }

    @Synchronized
    fun end(context: Context) {
        val appCtx = context.applicationContext
        if (activeJobs.decrementAndGet() > 0) return
        activeJobs.set(0)
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        runCatching { appCtx.stopService(Intent(appCtx, SmsAnnouncementService::class.java)) }
    }

    private fun acquire(appCtx: Context) {
        runCatching {
            val lock = wakeLock ?: appCtx.getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_TAG)
                ?.apply { setReferenceCounted(false) }
                ?.also { wakeLock = it }
            lock?.acquire(WAKE_TIMEOUT_MS)
        }
    }
}

class SmsAnnouncementService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Becoming a foreground service can be refused (for example when the announcement was
        // triggered by an ordinary alarm rather than an incoming SMS). The service then simply
        // stays an ordinary started service; speech continues under the wake lock.
        val foreground = runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                } else {
                    0
                },
            )
        }.isSuccess
        if (foreground) AnnouncementKeepAlive.foregroundConfirmed = true
        Log.i(LOG_TAG, "keepalive foreground=$foreground")
        // The announcement may already be over by the time Android delivers this start.
        if (AnnouncementKeepAlive.isIdle()) stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    private fun buildNotification(): android.app.Notification {
        ensureChannel(this)
        val tamil = runCatching { GuardSettingsStore.ensureLoaded(applicationContext).tamil }.getOrDefault(false)
        val stopIntent = Intent(this, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_STOP_VOICE
        }
        val stopPi = PendingIntent.getBroadcast(
            this,
            STOP_REQUEST_CODE,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // Deliberately says nothing about the message: this text is visible on the lock screen.
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_shield)
            .setContentTitle(if (tamil) "செய்தி வாசிக்கப்படுகிறது" else "Reading message aloud")
            .setContentText(
                if (tamil) "நிறுத்த கீழே உள்ள பொத்தானைத் தொடவும்." else "Tap Stop to silence the voice.",
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, if (tamil) "⏹ நிறுத்து" else "⏹ Stop", stopPi)
            .build()
    }

    companion object {
        private const val LOG_TAG = "SmsGuardVoice"
        private const val CHANNEL_ID = "smsguard_voice_reading"
        private const val NOTIFICATION_ID = 77120
        private const val STOP_REQUEST_CODE = 77121

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Reading messages aloud",
                    // Low: this notice must never ring or vibrate over the voice it accompanies.
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Shown only while SMS Guard is speaking, with a Stop button"
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                },
            )
        }
    }
}
