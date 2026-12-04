package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.security.SecureRandom

/** Short-lived microphone service for an explicitly started/answered verified call only. */
class VoiceCallBackgroundService : Service() {
    private var holder: VoiceCallHolder? = null
    private var activeToken: String? = null
    private var stopRequested = false
    private val main = Handler(Looper.getMainLooper())
    private val drain = object : Runnable {
        override fun run() { holder?.let { checkActive(it) } }
    }
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val token = intent?.getStringExtra(EXTRA_TOKEN)
        if (intent?.action == ACTION_END) {
            val active = holder
            if (active != null && token != null && token == activeToken) { active.hangup(); check(active) }
            if (active == null) stopSelf(startId)
            return START_NOT_STICKY
        }
        if (intent?.action != ACTION_BEGIN || token == null) { stopSelf(startId); return START_NOT_STICKY }
        val request = takePending(token)
        if (request == null || holder != null || !request.holder.isResumed() || !request.holder.isCurrent()) {
            request?.holder?.setPending(false)
            if (holder == null) stopSelf(startId)
            return START_NOT_STICKY
        }
        val current = request.holder
        try {
            if (!notificationsAvailable(this)) throw IllegalStateException("Call notification unavailable")
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(this, token), type)
            if (!current.serviceStarted()) throw IllegalStateException("Call no longer foreground")
            activeToken = token
            holder = current
            instance = this
            val started = current.execute(request.action)
            current.setPending(false)
            if (!started) {
                current.setNotice("The call could not start. Try again.")
                stopRequested = true
                checkActive(current)
            }
        } catch (_: RuntimeException) {
            current.setPending(false)
            current.setNotice("Background calling is unavailable. The call will end when you leave the chat.")
            if (holder === current && current.isForegroundService()) {
                current.hangup()
                stopRequested = true
                checkActive(current) // Hold foreground status until any native audio is released.
            } else {
                // A still-visible person may use foreground-only calling after promotion fails.
                if (current.isResumed() && current.isCurrent()) current.execute(request.action)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        if (instance === this) instance = null
        main.removeCallbacks(drain)
        val active = holder; holder = null; activeToken = null
        active?.serviceStopped()
        super.onDestroy()
    }
    private fun checkActive(active: VoiceCallHolder) {
        if (holder !== active) return
        val state = active.state.value
        if (!notificationsAvailable(this) || !active.microphoneAllowed()) {
            active.setNotice(if (!active.microphoneAllowed()) "Microphone permission is required for voice calls." else "Call notification unavailable. The voice call ended.")
            active.hangup()
            stopRequested = true
        }
        val ending = stopRequested || !active.isCurrent() || state.handshake.phase in setOf(VoiceHandshake.Phase.IDLE, VoiceHandshake.Phase.ENDED) || state.error != null
        main.removeCallbacks(drain)
        if (ending && !active.pending.value) {
            if (!active.hasAudioLease()) stopSelf()
            else main.postDelayed(drain, 250L) // Native release may not emit another state.
        }
    }

    internal companion object {
        private const val ACTION_BEGIN = "com.rpideas.secretmessage.voice.BEGIN"
        private const val ACTION_END = "com.rpideas.secretmessage.voice.END"
        private const val EXTRA_TOKEN = "token"
        private const val CHANNEL_ID = "voice_active"
        private const val NOTIFICATION_ID = 44
        private data class Request(val token: String, val holder: VoiceCallHolder, val action: VoiceCallAction)
        @Volatile private var instance: VoiceCallBackgroundService? = null
        private var pending: Request? = null

        /** Must be called from a resumed screen after the person explicitly taps call or answer. */
        fun request(context: Context, owner: VoiceCallHolder, action: VoiceCallAction): Boolean {
            if (!owner.isResumed() || !owner.isCurrent() || owner.pending.value) return false
            if (!notificationsAvailable(context)) {
                owner.setNotice("Background calling needs notifications. The call will end when you leave the chat.")
                return owner.execute(action)
            }
            val token = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it.toInt() and 255) }
            synchronized(this) {
                if (pending != null || instance != null) return false
                pending = Request(token, owner, action)
                owner.setPending(true)
            }
            return try {
                ContextCompat.startForegroundService(context.applicationContext,
                    Intent(context, VoiceCallBackgroundService::class.java).setAction(ACTION_BEGIN).putExtra(EXTRA_TOKEN, token))
                true
            } catch (_: RuntimeException) {
                cancelPending(owner)
                owner.setNotice("Background calling is unavailable. The call will end when you leave the chat.")
                owner.execute(action)
            }
        }
        private fun takePending(token: String): Request? = synchronized(this) {
            pending?.takeIf { it.token == token }?.also { pending = null }
        }
        fun cancelPending(owner: VoiceCallHolder) = synchronized(this) {
            if (pending?.holder === owner) { pending = null; owner.setPending(false) }
        }
        fun check(owner: VoiceCallHolder) { instance?.checkActive(owner) }
        fun stop(owner: VoiceCallHolder) { instance?.let { if (it.holder === owner) { it.stopRequested = true; it.checkActive(owner) } } }

        private fun notificationsAvailable(context: Context): Boolean = runCatching {
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return@runCatching false
            val manager = context.getSystemService(NotificationManager::class.java) ?: return@runCatching false
            val channel = NotificationChannel(CHANNEL_ID, tr("Active voice call"), NotificationManager.IMPORTANCE_LOW)
            channel.description = tr("Shown while a voice call is active. It contains no contact names or messages.")
            channel.setShowBadge(false)
            manager.createNotificationChannel(channel)
            NotificationManagerCompat.from(context).areNotificationsEnabled() &&
                manager.getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
        }.getOrDefault(false)
        private fun notification(context: Context, token: String): Notification {
            val open = PendingIntent.getActivity(context, 44, Intent(context, WifiTestActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val end = PendingIntent.getService(context, token.hashCode(), Intent(context, VoiceCallBackgroundService::class.java)
                .setAction(ACTION_END).setData(Uri.fromParts("secretvoice", token, null)).putExtra(EXTRA_TOKEN, token),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val discreet = NotificationAppearance.discreet(context)
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(NotificationAppearance.icon(context))
                .setContentTitle(NotificationAppearance.title(context))
                .setContentText(tr(if (discreet) "Background connection active" else "Voice call active"))
                .setContentIntent(open)
                .addAction(0, tr("End voice"), end)
                .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .build()
        }
    }
}
