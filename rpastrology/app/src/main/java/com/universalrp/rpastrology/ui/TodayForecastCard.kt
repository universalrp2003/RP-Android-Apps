package com.universalrp.rpastrology.ui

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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
 * windows and active Dasha–Bhukti–Antara. With no default marked it
 * nudges once (single-chart case) or links to Settings. Tap opens
 * the full KP Brain prediction for the Default Person.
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
    val defaultProfile = profiles.firstOrNull { it.id == defaultId }

    if (defaultProfile == null) {
        // No ★ Default Person yet.
        var dismissed by remember { mutableStateOf(false) }
        if (profiles.size == 1 && !AppPrefs.defaultPromptSeen(context) && !dismissed) {
            val only = profiles.single()
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (tamil) "★ இன்றைய பலன்" else "★ Today's Forecast",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        if (tamil) {
                            "இந்த ஒரு ஜாதகத்தை உங்கள் முதன்மை (Default) ஜாதகமாக அமைத்தால், " +
                                "தினசரி KP பலன் இங்கும் அறிவிப்பிலும் வரும்."
                        } else {
                            "Set this chart as your Default Person to get a daily KP forecast here and by notification."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            AppPrefs.setDefaultPromptSeen(context)
                            onSetDefault(only)
                        }) {
                            Text(if (tamil) "★ முதன்மையாக்கு" else "★ Set as Default")
                        }
                        TextButton(onClick = {
                            AppPrefs.setDefaultPromptSeen(context)
                            dismissed = true
                        }) {
                            Text(if (tamil) "பிறகு பார்க்கலாம்" else "Later")
                        }
                    }
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    if (tamil) "★ முதன்மை ஜாதகத்தைத் தேர்ந்தெடுக்கவும் — தினசரி பலனுக்கு"
                    else "★ Choose a Default Person for the daily forecast",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = onOpenSettings) {
                    Text(if (tamil) "தேர்ந்தெடு" else "Choose")
                }
            }
        }
        return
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
