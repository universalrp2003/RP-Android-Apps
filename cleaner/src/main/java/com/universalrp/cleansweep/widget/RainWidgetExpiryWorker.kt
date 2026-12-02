package com.universalrp.cleansweep.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Clear expired graphics without polling a provider. Android may delay this refresh. */
class RainWidgetExpiryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        applicationContext.getSharedPreferences("rain_widget_refresh", Context.MODE_PRIVATE).edit().remove("expiry_at").apply()
        CleanSweepWidget.refresh(applicationContext).join()
        RainWidgetForecastWorker.request(applicationContext)
        return Result.success()
    }
    companion object {
        @Synchronized fun schedule(context: Context, expiresAt: Long, now: Long) {
            val prefs = context.applicationContext.getSharedPreferences("rain_widget_refresh", Context.MODE_PRIVATE)
            val scheduled = prefs.getLong("expiry_at", 0L)
            // Multiple widgets/ranges may have different snapshots: keep the earliest expiry.
            if (scheduled > now && scheduled <= expiresAt) return
            prefs.edit().putLong("expiry_at", expiresAt).apply()
            val work = OneTimeWorkRequestBuilder<RainWidgetExpiryWorker>()
                .setInitialDelay((expiresAt - now + 1000L).coerceAtLeast(1000L), TimeUnit.MILLISECONDS).build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork("liveguard_rain_widget_expiry", ExistingWorkPolicy.REPLACE, work)
        }
    }
}
