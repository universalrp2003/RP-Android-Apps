package com.universalrp.cleansweep.widget

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.universalrp.cleansweep.data.AppLang
import com.universalrp.cleansweep.data.Lang
import com.universalrp.cleansweep.data.NamedWeatherPlace
import com.universalrp.cleansweep.data.SimpleWeatherPolicy
import com.universalrp.cleansweep.data.SimpleWeatherStore
import com.universalrp.cleansweep.data.WeatherAlertStore
import com.universalrp.weather.LocationResolutionMode
import com.universalrp.weather.WeatherEpisodeMemory
import com.universalrp.weather.WeatherForecastClient
import com.universalrp.weather.WeatherPlaceCandidate
import com.universalrp.weather.WeatherPlaceResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

/** Presentation-only widget fetch. Never writes alert memory, speaks, posts alerts or polls reports. */
class RainWidgetForecastWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = lock.withLock {
        val ctx = applicationContext
        if (!eligible(ctx)) return@withLock Result.success()
        try {
            val home = WeatherAlertStore.savedPlace(ctx)?.takeIf(NamedWeatherPlace::usable)
            val place = home ?: run {
                val gps = WeatherPlaceResolver.resolveActiveLocationSuspend(ctx, "", "", Double.NaN, Double.NaN,
                    Lang.languageIn(ctx) == AppLang.TA, gpsOnly = true)
                if (!gps.hasCoordinates || gps.mode != LocationResolutionMode.GPS_AUTOMATIC) return@withLock Result.retry()
                WeatherPlaceCandidate(gps.name, gps.details, "", gps.latitude, gps.longitude)
            }
            if (!NamedWeatherPlace.usable(place)) return@withLock Result.retry()
            val id = if (home != null) WIDGET_HOME else WIDGET_GPS
            val now = System.currentTimeMillis()
            val old = SimpleWeatherStore.read(ctx, id)
            if (RainWidgetPolicy.matches(old, place, place.name, old?.snapshot?.fetchedAtMs ?: 0, now) &&
                now - old!!.snapshot!!.fetchedAtMs < REUSE_MILLIS) {
                CleanSweepWidget.refresh(ctx).join()
                return@withLock Result.success()
            }
            val key = WeatherAlertStore.readTomorrowKey(ctx)
            val snapshot = WeatherForecastClient.fetchNowcast(place.latitude, place.longitude, key, includeCyclone = false)
            val outlook = WeatherForecastClient.fetchExtendedOutlook(place.latitude, place.longitude, key, snapshot)
            // The location, key, watch switch and widget can all change during either network request.
            val stillSelected = if (home != null) WeatherAlertStore.savedPlace(ctx) == home
                else WeatherAlertStore.savedPlace(ctx) == null && SimpleWeatherStore.gpsStillAt(ctx, place)
            if (eligible(ctx) && stillSelected && WeatherAlertStore.readTomorrowKey(ctx) == key &&
                System.currentTimeMillis() - snapshot.fetchedAtMs in 0..SimpleWeatherPolicy.FRESH_MS) {
                SimpleWeatherStore.save(ctx, id, place, snapshot.copy(outlookTimeline = outlook), WeatherEpisodeMemory())
                CleanSweepWidget.refresh(ctx).join()
            }
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Keep old data only until its existing ten-minute validity expires; never invent dry rain.
            CleanSweepWidget.refresh(ctx).join()
            Result.retry()
        }
    }

    companion object {
        const val WIDGET_HOME = "widget_home"
        const val WIDGET_GPS = "widget_gps"
        private const val PERIODIC = "liveguard_widget_forecast_periodic"
        private const val IMMEDIATE = "liveguard_widget_forecast_now"
        private const val REUSE_MILLIS = 8 * 60_000L
        private val lock = Mutex()
        private var lastSyncAt = 0L
        private var lastSyncEligible: Boolean? = null
        private fun eligible(context: Context) = WeatherAlertStore.enabled(context) && CleanSweepWidget.hasWeatherWidget(context)
        private fun constraints() = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** Android schedules this opportunistically; doze, battery settings and connectivity may delay it. */
        @Synchronized fun sync(context: Context) {
            val app = context.applicationContext
            val active = eligible(app)
            val now = android.os.SystemClock.elapsedRealtime()
            if (lastSyncEligible == active && now - lastSyncAt in 0..60_000L) return
            lastSyncEligible = active
            lastSyncAt = now
            val wm = WorkManager.getInstance(app)
            if (!active) {
                wm.cancelUniqueWork(PERIODIC)
                wm.cancelUniqueWork(IMMEDIATE)
                return
            }
            val periodic = PeriodicWorkRequestBuilder<RainWidgetForecastWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints()).build()
            wm.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, periodic)
        }

        @Synchronized fun request(context: Context) {
            val app = context.applicationContext
            if (!eligible(app)) return
            val prefs = app.getSharedPreferences("rain_widget_refresh", Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val previous = prefs.getLong("requested_at", 0L)
            if (now - previous in 0 until 120_000L) return
            prefs.edit().putLong("requested_at", now).apply()
            val request = OneTimeWorkRequestBuilder<RainWidgetForecastWorker>().setConstraints(constraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES).build()
            WorkManager.getInstance(app).enqueueUniqueWork(IMMEDIATE, ExistingWorkPolicy.KEEP, request)
        }
    }
}
