package com.universalrp.rpastrology.ui

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.universalrp.rpastrology.MainActivity
import com.universalrp.rpastrology.R
import com.universalrp.rpastrology.engine.AppPrefs
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartProfile
import com.universalrp.rpastrology.engine.ProfileStore
import com.universalrp.rpastrology.kp.TodayForecast
import com.universalrp.rpastrology.kp.TodayForecastEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Daily offline forecast notification (owner 0.8.8): an inexact daily
 * AlarmManager alarm fires a receiver that recomputes the Default
 * Person's Today Forecast fully on-device (Swiss Ephemeris) and posts
 * a local notification. No WorkManager, no network, no exact-alarm
 * permission — the boot receiver only re-arms the same alarm after a
 * reboot. Tapping the notification opens the app to the Default
 * Person's Today's Full KP Brain Prediction.
 */
object DailyForecastScheduler {

    const val ACTION_FIRE = "com.universalrp.rpastrology.DAILY_FORECAST_FIRE"
    private const val REQUEST_CODE = 7101
    const val NOTIFICATION_ID = 7102
    const val CHANNEL_ID = "daily_forecast"

    private fun fireIntent(context: Context): PendingIntent {
        val intent = Intent(context, DailyForecastReceiver::class.java).setAction(ACTION_FIRE)
        return PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Next occurrence of [hour]:[minute] strictly after now (device zone). */
    fun nextTriggerMillis(hour: Int, minute: Int): Long {
        val now = ZonedDateTime.now()
        var candidate = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
        if (!candidate.isAfter(now)) candidate = candidate.plusDays(1)
        return candidate.toInstant().toEpochMilli()
    }

    fun schedule(context: Context, hour: Int, minute: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            nextTriggerMillis(hour, minute),
            AlarmManager.INTERVAL_DAY,
            fireIntent(context)
        )
    }

    fun cancel(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(fireIntent(context))
    }

    /** Re-arms the alarm when the user enabled it (boot / app start). */
    fun rescheduleIfEnabled(context: Context) {
        if (!AppPrefs.dailyNotificationEnabled(context)) return
        val (h, m) = AppPrefs.dailyNotificationTime(context)
        schedule(context, h, m)
    }

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val tamil = AppPrefs.tamil(context)
            val channel = NotificationChannel(
                CHANNEL_ID,
                if (tamil) "தினசரி பலன் அறிவிப்பு" else "Daily Forecast Reminder",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            channel.description = if (tamil) {
                "முதன்மை ஜாதகத்தின் இன்றைய KP பலன் — முழுமையும் ஆஃப்லைனில்."
            } else {
                "Default Person's today KP forecast — fully offline."
            }
            nm.createNotificationChannel(channel)
        }
    }
}

/** Boot receiver: re-arms the daily alarm after a reboot. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            DailyForecastScheduler.rescheduleIfEnabled(context.applicationContext)
        }
    }
}

/** Broadcast receiver: recomputes and posts the daily forecast. */
class DailyForecastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (!AppPrefs.dailyNotificationEnabled(context)) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val app = context.applicationContext
                val computed = TodayForecastNow.computeForDefault(app)
                if (computed != null) {
                    val (profile, forecast) = computed
                    DailyForecastNotifier.show(app, profile, forecast)
                }
                // Re-arm at the preferred clock time (inexact alarms drift).
                val (h, m) = AppPrefs.dailyNotificationTime(app)
                DailyForecastScheduler.schedule(app, h, m)
            } catch (e: Exception) {
                // Offline best-effort: never crash from a receiver.
            } finally {
                pending.finish()
            }
        }
    }
}

/** Computes a profile's Today Forecast with the on-device ephemeris. */
object TodayForecastNow {

    /** Default Person (★) profile if marked, else the first saved chart. */
    fun defaultProfile(context: Context): ChartProfile? {
        val profiles = runCatching { ProfileStore(context.applicationContext).load() }
            .getOrDefault(emptyList())
        if (profiles.isEmpty()) return null
        val defaultId = AppPrefs.defaultChartId(context)
        return profiles.firstOrNull { it.id == defaultId } ?: profiles.first()
    }

    fun chartForProfile(
        context: Context,
        profile: ChartProfile,
        settings: AstrologySettings
    ): com.universalrp.rpastrology.engine.ChartResult {
        val zone = runCatching { ZoneId.of(profile.zoneId) }
            .getOrDefault(ZoneId.of("Asia/Kolkata"))
        val date = runCatching { LocalDate.parse(profile.dateIso) }
            .getOrDefault(LocalDate.of(1981, 8, 13))
        val time = runCatching { LocalTime.parse(profile.timeHms) }
            .getOrDefault(LocalTime.of(12, 0))
        val input = BirthInput(
            name = profile.name,
            localDateTime = LocalDateTime.of(date, time),
            zoneId = zone,
            latitudeDeg = profile.lat,
            longitudeDeg = profile.lon
        )
        return ChartEngine.calculate(context.applicationContext, input, settings)
    }

    fun computeForProfile(
        context: Context,
        profile: ChartProfile,
        settings: AstrologySettings
    ): TodayForecast {
        val zone = runCatching { ZoneId.of(profile.zoneId) }
            .getOrDefault(ZoneId.of("Asia/Kolkata"))
        val date = runCatching { LocalDate.parse(profile.dateIso) }
            .getOrDefault(LocalDate.of(1981, 8, 13))
        val time = runCatching { LocalTime.parse(profile.timeHms) }
            .getOrDefault(LocalTime.of(12, 0))
        val input = BirthInput(
            name = profile.name,
            localDateTime = LocalDateTime.of(date, time),
            zoneId = zone,
            latitudeDeg = profile.lat,
            longitudeDeg = profile.lon
        )
        val chart = ChartEngine.calculate(context.applicationContext, input, settings)
        return TodayForecastEngine.compute(chart, settings, LocalDate.now(zone)) { graha, instant ->
            transitLonAt(context.applicationContext, graha, instant, settings)
        }
    }

    fun computeForDefault(context: Context): Pair<ChartProfile, TodayForecast>? {
        val profile = defaultProfile(context) ?: return null
        val forecast = computeForProfile(
            context, profile, AstrologySettings.load(context.applicationContext)
        )
        return profile to forecast
    }
}

/** Builds and posts the daily forecast notification. */
object DailyForecastNotifier {

    fun show(context: Context, profile: ChartProfile, forecast: TodayForecast) {
        DailyForecastScheduler.ensureChannel(context)
        val tamil = AppPrefs.tamil(context)
        val zone = runCatching { ZoneId.of(profile.zoneId) }
            .getOrDefault(ZoneId.of("Asia/Kolkata"))
        val name = profile.name.ifBlank {
            if (tamil) "முதன்மை ஜாதகம்" else "Default Person"
        }
        val title = if (tamil) {
            "$name – இன்றைய பலன்: ${forecast.verdictTa}"
        } else {
            "$name – Today's Forecast: ${forecast.verdictEn}"
        }
        val taraName = forecast.tara?.name(tamil) ?: ""
        val best = forecast.bestWindows.firstOrNull()?.let { w ->
            "${if (tamil) w.labelTa else w.labelEn} ${forecast.windowRangeText(w, zone, tamil)}"
        } ?: if (tamil) "சிறந்தவை: ${forecast.gowriSlotTa}" else "Best: ${forecast.gowriSlotEn}"
        val rahu = forecast.avoidWindows.firstOrNull { it.labelEn.contains("Rahu") }?.let { w ->
            forecast.windowRangeText(w, zone, tamil)
        } ?: "—"
        val tip = forecast.summary(tamil).getOrElse(1) { forecast.summary(tamil).firstOrNull() ?: "" }
        val body = if (tamil) {
            "$taraName · சிறந்த நேரம்: $best · தவிர்க்க: ராகு காலம் $rahu · $tip"
        } else {
            "$taraName · Best: $best · Avoid: Rahu Kalam $rahu · $tip"
        }
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_OPEN_TODAY_FORECAST, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val tap = PendingIntent.getActivity(
            context, DailyForecastScheduler.NOTIFICATION_ID, tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, DailyForecastScheduler.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.notify(DailyForecastScheduler.NOTIFICATION_ID, notification) }
    }
}
