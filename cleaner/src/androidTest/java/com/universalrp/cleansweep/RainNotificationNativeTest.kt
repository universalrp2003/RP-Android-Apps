package com.universalrp.cleansweep

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.universalrp.cleansweep.work.WeatherWatchWorker
import com.universalrp.weather.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Synthetic notification on the emulator: never contacts providers or speaks. */
@RunWith(AndroidJUnit4::class)
class RainNotificationNativeTest : ExactCandidateNativeTest() {
    @Test fun expandedAlertContainsChartAndAccessibleTextAndStaleUsesTextOnly() {
        val i = InstrumentationRegistry.getInstrumentation(); val c = i.targetContext
        if (android.os.Build.VERSION.SDK_INT >= 33) i.uiAutomation.grantRuntimePermission(c.packageName, Manifest.permission.POST_NOTIFICATIONS)
        val nm = c.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel("weather_rain_soon", "Synthetic rain", NotificationManager.IMPORTANCE_DEFAULT)
        channel.setSound(null, null); nm.createNotificationChannel(channel)
        val now = System.currentTimeMillis()
        val snapshot = WeatherNowcastSnapshot(now, WeatherSourceKind.TOMORROW_IO_1M, null, null, 0.0,0.0,0,
            listOf(MinuteRainSample(0,0.0),MinuteRainSample(20,1.2)), minuteHorizonMinutes=90,
            outlookTimeline=listOf(MinuteRainSample(180,4.0)))
        val body="Synthetic rain may begin in about 20 minutes"
        val decision=WeatherAlertDecision(WeatherSeverity.RAIN_SOON,true,false,20,1.2,0.0,body,body,WeatherEpisodeMemory(),60_000)
        val methods = WeatherWatchWorker.Companion.javaClass.declaredMethods
        val method = methods.firstOrNull { it.name=="postAlertNotification" && it.parameterTypes.size==6 }
            ?: error("Notification method absent: " + methods.joinToString { it.name + ":" + it.parameterTypes.size })
        method.isAccessible = true
        val id=998765
        fun awaitNotification(predicate: (Notification) -> Boolean): Notification {
            val until = android.os.SystemClock.elapsedRealtime() + 10_000
            while (android.os.SystemClock.elapsedRealtime() < until) {
                val n = nm.activeNotifications.firstOrNull { it.id == id }?.notification
                if (n != null && predicate(n)) return n
                android.os.SystemClock.sleep(100)
            }
            error("Expected synthetic notification not posted; enabled=" + nm.areNotificationsEnabled() +
                ", active IDs=" + nm.activeNotifications.joinToString { it.id.toString() })
        }
        try {
            method.invoke(WeatherWatchWorker.Companion,c,decision,false,id,snapshot,"Synthetic Town")
            val notification=awaitNotification { it.extras.containsKey(Notification.EXTRA_PICTURE) || it.extras.containsKey("android.pictureIcon") }
            assertEquals(body,notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
            assertTrue("Fresh rain notification includes the actual picture",notification.extras.containsKey(Notification.EXTRA_PICTURE) || notification.extras.containsKey("android.pictureIcon"))
            // Android can strip generated RemoteViews when a notification is posted;
            // recover the system template and inflate its expanded form instead.
            val expanded = Notification.Builder.recoverBuilder(c, notification).createBigContentView()
            assertNotNull("System can render the expanded chart template", expanded)
            i.runOnMainSync {
                val view = expanded.apply(c, android.widget.FrameLayout(c))
                val density = c.resources.displayMetrics.density
                view.measure(android.view.View.MeasureSpec.makeMeasureSpec((320*density).toInt(),android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(0,android.view.View.MeasureSpec.UNSPECIFIED))
                assertTrue("Expanded notification has visible height",view.measuredHeight>0)
            }
            assertTrue(notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
            method.invoke(WeatherWatchWorker.Companion,c,decision,false,id,snapshot.copy(fetchedAtMs=now-11*60_000L),"Synthetic Town")
            val stale=awaitNotification { !it.extras.containsKey(Notification.EXTRA_PICTURE) && !it.extras.containsKey("android.pictureIcon") }
            assertFalse("Stale forecast must not have a graph",stale.extras.containsKey(Notification.EXTRA_PICTURE))
            assertEquals(body,stale.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString())
        } finally { nm.cancel(id) }
    }
}
