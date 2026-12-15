package com.universalrp.smartfiles

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import com.universalrp.smartfiles.core.Job
import com.universalrp.smartfiles.core.JobKind
import com.universalrp.smartfiles.core.JobState
import com.universalrp.smartfiles.core.Names

/**
 * Keeps a copy, a move, an extraction or the Wi-Fi page alive while the app is not on the screen,
 * and shows what is happening in a notification that cannot be missed.
 *
 * Android 14 asks every such service for a type. This one is "dataSync": Android's own list for
 * that type names local file processing and transfers over the network, which is exactly this
 * work. Android 15 allows that type six hours a day; when the time is used up the tasks are
 * paused, the Wi-Fi page is switched off, and a notice says so.
 */
class JobService : Service() {
    companion object {
        private const val CHANNEL = "work"
        private const val DONE_CHANNEL = "done"
        private const val ID = 1
        private const val DONE_ID = 2
        private const val WIFI_IDLE_MS = 30L * 60 * 1000
        /** Never longer than Android lets this kind of service run in a day. */
        private const val AWAKE_MS = 6L * 60 * 60 * 1000
        @Volatile private var running = false

        fun start(context: Context) {
            if (running) return
            try {
                context.startForegroundService(Intent(context, JobService::class.java))
            } catch (e: RuntimeException) {
                // Android refuses when the app is not on the screen. The task still runs.
            }
        }

        private fun t(ta: String, en: String) = if (Hub.tamil) ta else en

        fun kindName(kind: JobKind): String = when (kind) {
            JobKind.COPY -> t("நகலெடுக்கிறது", "Copying")
            JobKind.MOVE -> t("நகர்த்துகிறது", "Moving")
            JobKind.DELETE -> t("நீக்குகிறது", "Deleting")
            JobKind.TRASH -> t("தொட்டிக்கு நகர்த்துகிறது", "Moving to the bin")
            JobKind.RESTORE -> t("மீட்டெடுக்கிறது", "Restoring")
            JobKind.EMPTY_BIN -> t("தொட்டியைக் காலி செய்கிறது", "Emptying the bin")
            JobKind.EXTRACT -> t("பிரித்தெடுக்கிறது", "Extracting")
            JobKind.COMPRESS -> t("சுருக்குகிறது", "Compressing")
        }

        private fun open(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        private fun channels(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, t("நடக்கும் பணிகள்", "Tasks in progress"), NotificationManager.IMPORTANCE_LOW))
            manager.createNotificationChannel(NotificationChannel(DONE_CHANNEL, t("முடிந்த பணிகள்", "Finished tasks"), NotificationManager.IMPORTANCE_DEFAULT))
        }

        /** A task ended while the app was not on the screen: say how it went. */
        fun finished(context: Context, job: Job) {
            if (Hub.uiVisible || job.state == JobState.CANCELLED) return
            val title = when {
                job.state == JobState.FAILED -> t("பணி தோல்வியடைந்தது", "A task failed")
                job.problemCount > 0 -> t("பணி முடிந்தது, ${job.problemCount} சிக்கல்களுடன்", "Task finished with ${job.problemCount} problems")
                else -> t("பணி முடிந்தது", "Task finished")
            }
            notice(context, title, kindName(job.kind) + ": " + job.title)
        }

        private fun notice(context: Context, title: String, text: String) {
            try {
                channels(context)
                val n = Notification.Builder(context, DONE_CHANNEL)
                    .setSmallIcon(R.drawable.ic_notify)
                    .setContentTitle(title).setContentText(text)
                    .setContentIntent(open(context)).setAutoCancel(true).build()
                context.getSystemService(NotificationManager::class.java).notify(DONE_ID, n)
            } catch (e: RuntimeException) {
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var awake: PowerManager.WakeLock? = null
    private var radio: WifiManager.WifiLock? = null
    private var lastShown = 0L
    private var later = false
    private val listener: () -> Unit = { update(false) }
    private val watch = object : Runnable {
        override fun run() {
            val server = Hub.wifi
            if (server != null && System.currentTimeMillis() - server.lastActivity > WIFI_IDLE_MS) {
                // No request has come for half an hour, signed in or not: do not leave the door open.
                Hub.stopWifi()
            }
            update(true)
            handler.postDelayed(this, 30_000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        Hub.init(this)
        channels(this)
        Hub.listen(listener)
        handler.postDelayed(watch, 30_000)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(ID, build())
        } catch (e: RuntimeException) {
            stopSelf()
            return START_NOT_STICKY
        }
        update(true)
        return START_NOT_STICKY
    }

    /**
     * With the screen off a phone puts its processor and its Wi-Fi to sleep, and then a copy
     * stands still and the Wi-Fi page stops answering other devices. While there is such work
     * the processor is kept awake, and while the Wi-Fi page is on the Wi-Fi is too. Both are
     * let go the moment the work ends.
     */
    private fun keepAwake() {
        try {
            if (awake == null) {
                val lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SmartFiles:work")
                lock.setReferenceCounted(false)
                lock.acquire(AWAKE_MS)
                awake = lock
            }
            val wanted = Hub.wifi != null
            if (wanted && radio == null) {
                val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                @Suppress("DEPRECATION")
                val lock = wifi?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "SmartFiles:wifi")
                lock?.setReferenceCounted(false)
                lock?.acquire()
                radio = lock
            } else if (!wanted && radio != null) {
                releaseRadio()
            }
        } catch (e: RuntimeException) {
            // The work goes on; it may only be slower with the screen off.
        }
    }

    private fun releaseRadio() {
        try { radio?.let { if (it.isHeld) it.release() } } catch (e: RuntimeException) { }
        radio = null
    }

    private fun sleepAgain() {
        releaseRadio()
        try { awake?.let { if (it.isHeld) it.release() } } catch (e: RuntimeException) { }
        awake = null
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        for (job in Hub.engine.jobs) if (!job.finished) job.pause()
        Hub.stopWifi()
        sleepAgain()
        notice(this, t("பணிகள் இடைநிறுத்தப்பட்டன", "Tasks were paused"),
            t("ஆண்ட்ராய்டு அனுமதிக்கும் பின்னணி நேரம் முடிந்தது. தொடர செயலியைத் திறக்கவும்.", "Android's daily limit for background work was reached. Open the app to continue."))
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        sleepAgain()
        Hub.unlisten(listener)
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun update(force: Boolean) {
        if (!Hub.engine.active && Hub.wifi == null) {
            // A task that starts from now on must start the service again.
            running = false
            sleepAgain()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        keepAwake()
        val now = System.currentTimeMillis()
        if (!force && now - lastShown < 700) {
            if (!later) {
                later = true
                handler.postDelayed({ later = false; update(true) }, 700)
            }
            return
        }
        lastShown = now
        try {
            getSystemService(NotificationManager::class.java).notify(ID, build())
        } catch (e: RuntimeException) {
        }
    }

    private fun build(): Notification {
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setOngoing(true).setOnlyAlertOnce(true)
            .setContentIntent(open(this))
        val job = Hub.engine.jobs.firstOrNull { !it.finished && it.state != JobState.WAITING } ?: Hub.engine.jobs.firstOrNull { !it.finished }
        val server = Hub.wifi
        if (job != null) {
            val waiting = Hub.engine.jobs.count { !it.finished } - 1
            val title = when (job.state) {
                JobState.ASKING -> t("உங்கள் பதில் தேவை", "Your answer is needed")
                JobState.PAUSED -> t("இடைநிறுத்தப்பட்டது", "Paused") + ": " + job.title
                else -> kindName(job.kind) + ": " + job.currentName.ifEmpty { job.title }
            }
            val total = job.totalBytes
            val text = StringBuilder()
            if (total > 0) text.append(Names.size(job.doneBytes)).append(" / ").append(Names.size(total))
            else if (job.totalFiles > 0) text.append(job.doneFiles).append(" / ").append(job.totalFiles)
            if (job.speed > 0) text.append(" · ").append(Names.size(job.speed)).append("/s")
            if (waiting > 0) text.append(" · +").append(waiting)
            builder.setContentTitle(title).setContentText(text.toString())
            when {
                total > 0 -> builder.setProgress(1000, (job.doneBytes * 1000 / total).toInt().coerceIn(0, 1000), false)
                job.totalFiles > 0 -> builder.setProgress(job.totalFiles, job.doneFiles.coerceAtMost(job.totalFiles), false)
                else -> builder.setProgress(0, 0, true)
            }
        } else if (server != null) {
            builder.setContentTitle(t("வைஃபை பரிமாற்றம் இயக்கத்தில்", "Wi-Fi transfer is on"))
                .setContentText(server.url)
        } else {
            builder.setContentTitle(t("ஸ்மார்ட் கோப்பு மேலாளர்", "Smart File Manager"))
        }
        return builder.build()
    }

    private fun t(ta: String, en: String) = if (Hub.tamil) ta else en
}
