package com.universalrp.rpastrology.ui

import android.Manifest
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.universalrp.rpastrology.engine.AppPrefs
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.ChartProfile
import com.universalrp.rpastrology.kp.CalendarMood
import com.universalrp.rpastrology.kp.TodayForecast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Home "Today's Forecast" card (owner 0.8.8): the Default Person's
 * (★) offline KP Brain day verdict, plain summary, best/avoid
 * windows and active Dasha–Bhukti–Antara. Until the user picks
 * their own Default Person, the first available profile is
 * auto-selected so the prediction shows from the first launch
 * (owner 0.8.14), and the notification permission is asked once,
 * automatically. Tap opens the full KP Brain prediction.
 */
@Composable
fun TodayForecastCard(
    tamil: Boolean,
    profiles: List<ChartProfile>,
    settings: AstrologySettings,
    defaultTick: Int,
    onOpenTodayForecast: () -> Unit,
    onOpenSettings: () -> Unit,
    onSetDefault: (ChartProfile) -> Unit
) {
    val context = LocalContext.current
    if (profiles.isEmpty()) return

    val defaultId = remember(defaultTick, profiles) {
        AppPrefs.defaultChartId(context)
    }
    val storedDefault = profiles.firstOrNull { it.id == defaultId }
    // Owner 0.8.14: auto-select the first available profile until the
    // user picks their own Default (★) — the daily prediction shows
    // from the first launch instead of a "choose first" prompt.
    val defaultProfile = storedDefault ?: profiles.first()
    LaunchedEffect(defaultTick, profiles) {
        if (profiles.firstOrNull { it.id == AppPrefs.defaultChartId(context) } == null) {
            profiles.firstOrNull()?.let(onSetDefault)
        }
    }

    // Owner 0.8.14: ask the notification permission automatically the
    // first time the daily forecast is shown (once per install);
    // granting it quietly enables the daily forecast notification.
    // Manual registry registration, mirroring SettingsScreen: the
    // composition-local launcher crashes in this build (see there).
    val hostActivity = remember(context) {
        generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<ComponentActivity>()
            .firstOrNull()
    }
    val autoPermLauncher = remember(hostActivity) {
        hostActivity?.activityResultRegistry?.register(
            "today-forecast-notification-permission",
            ActivityResultContracts.RequestPermission(),
            ActivityResultCallback<Boolean> { granted ->
                if (granted && !AppPrefs.dailyNotificationEnabled(context)) {
                    AppPrefs.setDailyNotificationEnabled(context, true)
                    DailyForecastScheduler.ensureChannel(context)
                    val (h, m) = AppPrefs.dailyNotificationTime(context)
                    DailyForecastScheduler.schedule(context, h, m)
                }
            }
        )
    }
    DisposableEffect(autoPermLauncher) {
        onDispose { autoPermLauncher?.unregister() }
    }
    LaunchedEffect(autoPermLauncher) {
        val launcher = autoPermLauncher
        if (launcher != null &&
            Build.VERSION.SDK_INT >= 33 &&
            !AppPrefs.notificationAutoAskSeen(context) &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            AppPrefs.setNotificationAutoAskSeen(context)
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    var forecast by remember(defaultProfile.id, defaultTick) {
        mutableStateOf<TodayForecast?>(null)
    }
    LaunchedEffect(defaultProfile.id, defaultTick) {
        forecast = withContext(Dispatchers.Default) {
            runCatching {
                TodayForecastNow.computeForProfile(
                    context.applicationContext, defaultProfile, settings
                )
            }.getOrNull()
        }
    }

    val f = forecast
    if (f == null) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CircularProgressIndicator()
            Text(
                if (tamil) "இன்றைய பலன் கணக்கிடப்படுகிறது…" else "Computing today's forecast…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val verdictColor = when (f.mood) {
        CalendarMood.GREEN -> Color(0xFF2E7D32)
        CalendarMood.AMBER -> Color(0xFFEF6C00)
        CalendarMood.RED -> Color(0xFFC62828)
    }
    val zone = defaultProfile.zoneId.let {
        runCatching { java.time.ZoneId.of(it) }.getOrDefault(java.time.ZoneId.of("Asia/Kolkata"))
    }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = verdictColor.copy(alpha = 0.13f))
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    if (tamil) "☀ இன்றைய பலன்" else "☀ Today's Forecast",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(verdictColor)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        f.verdict(tamil),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Text(
                "★ ${defaultProfile.name.ifBlank { defaultProfile.placeLabel }}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            f.summary(tamil).forEach { line ->
                Text(line, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                "★ " + (if (tamil) "சிறந்த நேரம்: " else "Best time: ") + f.bestWindowText(zone, tamil),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
            if (f.avoidWindows.isNotEmpty()) {
                Text(
                    "⚠ " + (if (tamil) "தவிர்க்கவும்: " else "Avoid: ") + f.avoidWindowText(zone, tamil) +
                        if (f.chandrashtamam) {
                            if (tamil) " · சந்திராஷ்டமம்" else " · Chandrashtamam"
                        } else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Text(
                (if (tamil) "தசா–புக்தி–அந்தரம்: " else "Dasa–Bhukti–Antara: ") +
                    f.chain.joinToString("–") { it.name(tamil) },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = onOpenTodayForecast, modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (tamil) "இன்றைய முழு பலன் பார்" else "View Today's Full Prediction"
                )
            }
        }
    }
}
