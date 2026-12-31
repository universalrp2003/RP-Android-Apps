package com.universalrp.rpastrology.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.kp.FamousCharts
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * "பிரபல ஜாதகங்கள் / Famous Charts" list (owner 0.8.22). Read-only: each card
 * offers Load (fills the birth form to look at) and nothing that edits,
 * saves or deletes. Verification runs the offline engines on demand.
 */
@Composable
fun FamousChartsPanel(
    tamil: Boolean,
    onLoad: (FamousCharts.FamousChart) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var verified by remember { mutableStateOf<Map<String, List<FamousCharts.MilestoneCheck>>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val dateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

    fun runVerify() {
        busy = true
        error = null
        scope.launch {
            try {
                val settings = AstrologySettings.load(context.applicationContext)
                verified = withContext(Dispatchers.IO) {
                    FamousCharts.ALL.associate { c ->
                        c.id to FamousCharts.verify(context.applicationContext, c, settings)
                    }
                }
            } catch (e: UnsatisfiedLinkError) {
                error = if (tamil) "நேட்டிவ் நூலகம் ஏற்றப்படவில்லை" else "Native engine failed to load"
            } catch (e: Exception) {
                error = if (tamil) "சரிபார்ப்பு தோல்வியடைந்தது" else "Verification failed"
            } finally {
                busy = false
            }
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                if (tamil) "வரலாற்று சரிபார்ப்பு" else "Verify Real Milestones",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                if (tamil) "ஒவ்வொரு வரலாற்று நாளிலும் இயங்கிய விம்சோத்தரி தசை–புக்தி–அந்தரம் மற்றும் KP பாவங்களைக் காட்டுகிறது. இவை கணக்கீட்டு வெளிப்பாடுகள், உறுதியான கணிப்புகள் அல்ல."
                else "Shows the Vimshottari Dasha–Bhukti–Antara and KP signified houses on each milestone date. These are calculated readings, not certain predictions.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = { runVerify() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(if (tamil) "வரலாற்று சரிபார்ப்பு" else "Verify Real Milestones")
            }
            if (busy) CircularProgressIndicator()
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }

    FamousCharts.ALL.forEach { c ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (tamil) c.nameTa else c.nameEn,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (tamil) "[${c.sourceTa}]" else "[${c.sourceEn}]",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        if (tamil) "படிக்க மட்டும்" else "Read-Only",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    "${c.birth.toLocalDate().format(dateFmt)} · ${c.birth.toLocalTime()} · " +
                        (if (tamil) c.placeTa else c.placeEn),
                    style = MaterialTheme.typography.bodySmall
                )
                c.milestones.forEach { m ->
                    Text(
                        "${m.date.format(dateFmt)} — ${if (tamil) m.ta else m.en}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                verified?.get(c.id)?.let { checks ->
                    checks.forEach { chk ->
                        val lords = listOf(chk.mahadasha, chk.bhukti, chk.antara)
                            .joinToString(" · ") { g -> g?.name(tamil) ?: "–" }
                        val houses = if (chk.houses.isEmpty()) {
                            if (tamil) "பாவங்கள்: இல்லை" else "Houses: none"
                        } else {
                            (if (tamil) "பாவங்கள்: " else "Houses: ") + chk.houses.joinToString(", ")
                        }
                        Text(
                            "✓ ${chk.milestone.date.format(dateFmt)}: $lords · $houses",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FilledTonalButton(onClick = { onLoad(c) }) {
                    Text(if (tamil) "பார்க்க ஏற்று" else "Load to view")
                }
            }
        }
    }
}

/**
 * Header shown on a famous chart opened read-only (0.8.22): the Read-Only
 * Reference badge, its source badge, and the Verify Real Milestones card for
 * this one chart. No edit, save or delete control is rendered by the caller.
 */
@Composable
fun FamousReadOnlyBanner(tamil: Boolean, chart: FamousCharts.FamousChart) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember(chart.id) { mutableStateOf(false) }
    var checks by remember(chart.id) { mutableStateOf<List<FamousCharts.MilestoneCheck>?>(null) }
    var error by remember(chart.id) { mutableStateOf<String?>(null) }
    val dateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                if (tamil) "படிக்க மட்டும் · பிரபல ஜாதகம்" else "Read-Only Reference",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                if (tamil) "[${chart.sourceTa}] ${chart.nameTa}" else "[${chart.sourceEn}] ${chart.nameEn}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                if (tamil) "வரலாற்று சரிபார்ப்பு" else "Verify Real Milestones",
                style = MaterialTheme.typography.titleSmall
            )
            Button(
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            val settings = AstrologySettings.load(context.applicationContext)
                            checks = withContext(Dispatchers.IO) {
                                FamousCharts.verify(context.applicationContext, chart, settings)
                            }
                        } catch (e: UnsatisfiedLinkError) {
                            error = if (tamil) "நேட்டிவ் நூலகம் ஏற்றப்படவில்லை" else "Native engine failed to load"
                        } catch (e: Exception) {
                            error = if (tamil) "சரிபார்ப்பு தோல்வியடைந்தது" else "Verification failed"
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (tamil) "வரலாற்று சரிபார்ப்பு" else "Verify Real Milestones")
            }
            if (busy) CircularProgressIndicator()
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            checks?.forEach { chk ->
                val lords = listOf(chk.mahadasha, chk.bhukti, chk.antara)
                    .joinToString(" · ") { g -> g?.name(tamil) ?: "–" }
                val houses = if (chk.houses.isEmpty()) {
                    if (tamil) "பாவங்கள்: இல்லை" else "Houses: none"
                } else {
                    (if (tamil) "பாவங்கள்: " else "Houses: ") + chk.houses.joinToString(", ")
                }
                Text(
                    "${chk.milestone.date.format(dateFmt)} — ${if (tamil) chk.milestone.ta else chk.milestone.en}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "✓ $lords · $houses",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
