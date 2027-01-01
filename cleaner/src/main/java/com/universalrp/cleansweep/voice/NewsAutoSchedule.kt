package com.universalrp.cleansweep.voice

import com.universalrp.cleansweep.data.TamilDayPreamble
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.work.*
import com.universalrp.cleansweep.data.Lang
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import java.util.concurrent.TimeUnit

/** Wake alarm is the primary clock; persisted WorkManager work is recovery, not the interval clock. */
object NewsAutoSchedule {
    private const val PREFS = "liveguard_news_schedule"
    private const val NEXT = "next_check"
    private const val LAST = "last_check"
    private const val RESULT = "last_result"
    private const val WORK = "liveguard_news_due_check"
    private const val ACTION = "com.universalrp.cleansweep.NEWS_DUE"
    private val lock = Mutex()
    /** Wall-clock seam: production reads the real clock; tests pin a fixed instant
     *  so scheduling assertions do not depend on the hour the suite runs at. */
    @Volatile
    internal var clockMs: () -> Long = System::currentTimeMillis
    data class Status(val lastCheck: Long = 0, val nextCheck: Long = 0, val result: String = "not_checked", val precise: Boolean = false,
        val lastCompleted: Long = 0, val lastAudible: Long = 0, val completedStories: Int = 0)
    private val mutableStatus = MutableStateFlow(Status())
    val status = mutableStatus.asStateFlow()
    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun precise(c: Context): Boolean = Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    private fun intent(c: Context) = PendingIntent.getBroadcast(c, 280,
        Intent(c, NewsWakeReceiver::class.java).setAction(ACTION), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun sync(c: Context, intervalChanged: Boolean = false) {
        val app = c.applicationContext
        val alarms = app.getSystemService(AlarmManager::class.java)
        if (!Announcer.enabled(app) || !NewsHeadlinesVoiceWatcher.isEnabled(app)) {
            alarms.cancel(intent(app)); WorkManager.getInstance(app).cancelUniqueWork(WORK)
            prefs(app).edit().remove(NEXT).apply(); publish(app); return
        }
        val p = prefs(app)
        if (!lock.isLocked && p.getString(RESULT, "") in setOf("checking", "fetching", "selecting", "preparing", "playing"))
            p.edit().putString(RESULT, "retry").apply() // A dead process cannot still be preparing/playing.
        val now = clockMs()
        val saved = prefs(app).getLong(NEXT, 0)
        // Reopening the Activity must never postpone a persisted deadline. A shortened interval wins.
        val next = NewsTimingPolicy.syncDeadline(saved, NewsHeadlinesVoiceWatcher.activityAnchor(app, now), NewsHeadlinesVoiceWatcher.intervalMinutes(app), now, intervalChanged)
        arm(app, next)
    }
    fun recovery(c: Context) = arm(c, clockMs() + NewsTimingPolicy.RETRY_MS)

    private fun publish(c: Context) {
        val p = prefs(c)
        mutableStatus.value = Status(p.getLong(LAST, 0), p.getLong(NEXT, 0), p.getString(RESULT, "not_checked")!!, precise(c),
            NewsHeadlinesVoiceWatcher.lastSuccessful(c), NewsHeadlinesVoiceWatcher.lastAudible(c),
            NewsHeadlinesVoiceWatcher.completedStoriesToday(c, com.universalrp.cleansweep.data.NewsPreferences.tamil(c)))
    }
    fun playbackProgress(c: Context) = publish(c)

    private fun arm(c: Context, requested: Long) {
        val place = TamilDayPreamble.placeFor(c)
        val date = place.localDateOf(requested)
        val morning = if (requested >= place.dayStartUtcMillis(date) + 22 * 3600000L) date.plusDays(1) else date
        // v3.23 — the chosen earliest morning hour (0 = after sunrise) is honoured, never undershot.
        val at = maxOf(requested, TamilDayPreamble.firstNewsAt(place, morning, Briefings.morningEarliestHour(c)))
        prefs(c).edit().putLong(NEXT, at).apply()
        val alarms = c.getSystemService(AlarmManager::class.java)
        try {
            if (precise(c)) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(c))
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(c))
        } catch (_: SecurityException) { // Grant can be revoked between checking and scheduling.
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(c))
        }
        publish(c)
    }
    fun requestDueCheck(c: Context, delayMs: Long = 0) {
        if (!Announcer.enabled(c) || !NewsHeadlinesVoiceWatcher.isEnabled(c)) return
        if (NewsHeadlinesVoiceWatcher.dueAt(c) > clockMs()) return
        val request = OneTimeWorkRequestBuilder<NewsDueWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES).build()
        // No CONNECTED constraint: cached/blocked/failed attempts must leave a visible result and retry.
        WorkManager.getInstance(c).enqueueUniqueWork(WORK, ExistingWorkPolicy.KEEP, request)
    }
    suspend fun run(c: Context, origin: String = "worker") = withContext(Dispatchers.IO) {
        if (!lock.tryLock()) return@withContext
        val p = prefs(c)
        var wake: PowerManager.WakeLock? = null
        try {
            if (!Announcer.enabled(c) || !NewsHeadlinesVoiceWatcher.isEnabled(c)) return@withContext
            // Crash/process-death recovery is armed BEFORE network/AI/audio work.
            arm(c, clockMs() + NewsTimingPolicy.RETRY_MS)
            p.edit().putLong(LAST, clockMs()).putString("last_origin", origin).putString(RESULT, "checking").apply(); publish(c)
            wake = c.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LiveGuard:news-check")
            wake.acquire(NewsTimingPolicy.MAX_RUN_MS + 5_000L)
            val completed = withTimeoutOrNull(NewsTimingPolicy.MAX_RUN_MS) {
                NewsHeadlinesVoiceWatcher.maybeAutoAnnounceInBackground(c)
            }
            if (completed == null) result(c, "retry")
        } catch (cancelled: CancellationException) {
            result(c, "retry"); throw cancelled
        } catch (_: Exception) {
            result(c, "retry")
        } finally {
          try {
            if (wake?.isHeld == true) wake.release()
            if (p.getString(RESULT, "") == "checking") p.edit().putString(RESULT, "retry").apply()
            if (Announcer.enabled(c) && NewsHeadlinesVoiceWatcher.isEnabled(c)) {
                val now = clockMs()
                var next = NewsTimingPolicy.nextCheck(NewsHeadlinesVoiceWatcher.activityAnchor(c, now), NewsHeadlinesVoiceWatcher.intervalMinutes(c), now)
                val local = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault())
                if (local.hour >= 22 || local.hour < 6) next = maxOf(next,
                    local.toLocalDate().plusDays(if (local.hour >= 22) 1 else 0).atTime(6, 0).atZone(local.zone).toInstant().toEpochMilli())
                arm(c, next)
            } else sync(c)
            publish(c)
          } finally { lock.unlock() }
        }
    }
    fun result(c: Context, value: String) { prefs(c).edit().putString(RESULT, value).apply(); publish(c) }
    fun notification(c: Context, owner: String = com.universalrp.cleansweep.notify.RoutineStatus.ALARM): Notification =
        com.universalrp.cleansweep.notify.RoutineStatus.acquire(c, owner)

}

class NewsWakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "com.universalrp.cleansweep.NEWS_DUE") {
            NewsAutoSchedule.sync(context); return
        }
        if (!Announcer.enabled(context) || !NewsHeadlinesVoiceWatcher.isEnabled(context)) { NewsAutoSchedule.sync(context); return }
        // An exact alarm is a permitted Android12+ FGS-start exemption. Inexact fallback uses WM.
        if (NewsAutoSchedule.precise(context)) {
            try { context.startForegroundService(Intent(context, NewsAnnouncementService::class.java)); return }
            catch (_: IllegalStateException) { /* OS/OEM restriction: durable work remains the fallback. */ }
            catch (_: SecurityException) { }
        }
        NewsAutoSchedule.requestDueCheck(context)
        NewsAutoSchedule.recovery(context)
    }
}

class NewsAnnouncementService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var runJob: Job? = null
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = NewsAutoSchedule.notification(this)
        if (Build.VERSION.SDK_INT >= 34) startForeground(com.universalrp.cleansweep.notify.RoutineStatus.ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(com.universalrp.cleansweep.notify.RoutineStatus.ID, n)
        if (runJob?.isActive != true) runJob = scope.launch { try { NewsAutoSchedule.run(applicationContext, origin = "alarm") } finally { stopSelf() } }
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        scope.cancel()
        stopForeground(STOP_FOREGROUND_DETACH)
        com.universalrp.cleansweep.notify.RoutineStatus.release(this, com.universalrp.cleansweep.notify.RoutineStatus.ALARM)
        super.onDestroy()
    }
}

class NewsDueWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun getForegroundInfo(): ForegroundInfo = if (Build.VERSION.SDK_INT >= 34)
        ForegroundInfo(com.universalrp.cleansweep.notify.RoutineStatus.ID, NewsAutoSchedule.notification(applicationContext, "news-worker:$id"), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else ForegroundInfo(com.universalrp.cleansweep.notify.RoutineStatus.ID, NewsAutoSchedule.notification(applicationContext, "news-worker:$id"))
    override suspend fun doWork(): Result {
        val c = applicationContext
        try {
            if (NewsHeadlinesVoiceWatcher.automaticBlockReason(c) == null && NewsHeadlinesVoiceWatcher.dueAt(c) <= NewsAutoSchedule.clockMs())
                setForeground(getForegroundInfo())
            NewsAutoSchedule.run(c)
            return Result.success()
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: IllegalStateException) {
            NewsAutoSchedule.result(c, "restricted"); NewsAutoSchedule.recovery(c)
            return Result.retry()
        } catch (_: SecurityException) {
            NewsAutoSchedule.result(c, "restricted"); NewsAutoSchedule.recovery(c)
            return Result.retry()
        } finally { com.universalrp.cleansweep.notify.RoutineStatus.release(applicationContext, "news-worker:$id") }
    }
}
