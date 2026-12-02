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
        CleanSweepWidget.refresh(applicationContext).join()
        return Result.success()
    }
    companion object {
        fun schedule(context: Context, expiresAt: Long, now: Long) {
            val work = OneTimeWorkRequestBuilder<RainWidgetExpiryWorker>()
                .setInitialDelay((expiresAt - now + 1000L).coerceAtLeast(1000L), TimeUnit.MILLISECONDS).build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork("liveguard_rain_widget_expiry", ExistingWorkPolicy.REPLACE, work)
        }
    }
}
