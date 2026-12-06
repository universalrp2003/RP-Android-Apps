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
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.rpideas.secretmessage.preview.BuildConfig

/**
 * Keeps the chat's connection while a person briefly switches apps, and (from 1.1.0) keeps this
 * phone "ready for chats" from remembered phones ([Doorbell]). Since Android 15 an app loses its
 * network connections a few seconds after it leaves the screen unless it runs a foreground service.
 * The owner chose this over ending the chat (17 October 2026) and chose "always ready, without
 * Google" for chat requests. The notification says only "Secret Message" and the chat state or
 * "Ready for chats"; it never shows names or messages.
 */
class ChatConnectionService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Tr.init(this)
        intent?.getStringExtra(EXTRA_TEXT)?.let { chatText = it }
        // Freeze outranks everything: a frozen app must hold no foreground service and no socket.
        // Android may still restart this service on its own (START_STICKY); that restart lands here,
        // and this is the check that turns it straight back off.
        if (AppSwitches.frozen(this)) {
            running = false
            stopSelf()
            return START_NOT_STICKY
        }
        val ready = ReadyMode.wanted(this)
        val text = chatText ?: readyText()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(this, text), type)
            running = true
        } catch (refused: RuntimeException) {
            // Android refused the foreground service; the chat still works while the app is on screen.
            running = false
            stopSelf()
            return START_NOT_STICKY
        }
        if (chatText == null && !ready) {
            // Started for ready mode, which is no longer wanted.
            stopSelf()
            return START_NOT_STICKY
        }
        if (ready) Doorbell.start(this) else Doorbell.stop()
        // Ready mode asks Android to restart the service if it ends the app to free memory, and
        // "Start on restart" asks for the same thing while a chat is open. Without either, the
        // service is allowed to end with the app, which is what makes the app go quiet on its own.
        val restart = AppSwitches.stopOnRestart(this)
        return if (ready || restart) START_STICKY else START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        chatText = null
        Doorbell.stop()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "chat_connection"
        private const val NOTIFICATION_ID = 41
        private const val EXTRA_TEXT = "text"

        @Volatile
        private var running = false

        /** The chat state while a chat starts or is open; null otherwise. */
        @Volatile
        private var chatText: String? = null

        fun isRunning(): Boolean = running

        /** Starts the service with [text]; call while the app is on screen. */
        fun show(context: Context, text: String) {
            chatText = text
            if (running) {
                update(context, text)
                return
            }
            val intent = Intent(context, ChatConnectionService::class.java).putExtra(EXTRA_TEXT, text)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (refused: RuntimeException) {
                // For example ForegroundServiceStartNotAllowedException; the chat works on screen.
            }
        }

        /** Changes the notification's text, if the service runs and notifications are allowed. */
        fun update(context: Context, text: String) {
            chatText = text
            notifyText(context, text)
        }

        /** The chat ended: back to "Ready for chats" if ready mode is wanted, otherwise stops. */
        fun stop(context: Context) {
            chatText = null
            ensureReady(context)
        }

        /**
         * Starts or keeps ready mode if it is on and a remembered phone has a doorbell; otherwise
         * stops it (unless a chat is starting or open).
         */
        fun ensureReady(context: Context) {
            val app = context.applicationContext
            if (ReadyMode.wanted(app)) {
                // Starting again also when it already runs (for a chat), so that the service asks
                // Android to restart it in ready mode if Android ends the app.
                val started = try {
                    ContextCompat.startForegroundService(app, Intent(app, ChatConnectionService::class.java))
                    true
                } catch (refused: RuntimeException) {
                    // Android does not allow it now (for example from the background); the
                    // keep-alive alarm or the next app start tries again.
                    false
                }
                if (!started && running) {
                    Doorbell.start(app)
                    if (chatText == null) notifyText(app, readyText())
                }
            } else {
                Doorbell.stop()
                if (running && chatText == null) app.stopService(Intent(app, ChatConnectionService::class.java))
            }
        }

        /** Refresh an existing notification and channel when calculator mode changes. */
        fun refreshAppearance(context: Context) {
            updateChannel(context)
            if (running) notifyText(context, chatText ?: readyText())
        }

        private fun readyText(): String = tr("Ready for chats from remembered phones")

        private fun notifyText(context: Context, text: String) {
            if (!running) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification(context, text))
        }

        private fun updateChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val discreet = NotificationAppearance.discreet(context)
            val channel = NotificationChannel(CHANNEL_ID, if (discreet) "Background connection" else "Chat connection", NotificationManager.IMPORTANCE_LOW)
            channel.description = if (discreet) "Background connection notifications." else
                "Shown while a ${BuildConfig.APP_BRAND} chat is open or the app is ready for chats. It never shows names or messages."
            channel.setShowBadge(false)
            // Creating with the same ID updates the name/description without resetting user importance.
            manager.createNotificationChannel(channel)
        }

        private fun notification(context: Context, text: String): Notification {
            updateChannel(context)
            val discreet = NotificationAppearance.discreet(context)
            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, WifiTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(NotificationAppearance.icon(context))
                .setContentTitle(NotificationAppearance.title(context))
                .setContentText(if (discreet) tr("Background connection active") else tr(text))
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .build()
        }
    }
}
