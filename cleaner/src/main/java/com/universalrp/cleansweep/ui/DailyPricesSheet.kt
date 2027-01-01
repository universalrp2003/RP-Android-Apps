package com.universalrp.cleansweep.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.universalrp.cleansweep.data.DisplayTime
import com.universalrp.cleansweep.data.DailyPricesPolicy
import com.universalrp.cleansweep.data.DailyPricesRepo
import com.universalrp.cleansweep.data.Lang
import com.universalrp.cleansweep.data.NewsPreferences
import com.universalrp.cleansweep.data.tr
import com.universalrp.cleansweep.ui.theme.AccentCyan
import com.universalrp.cleansweep.ui.theme.GoodGreen
import com.universalrp.cleansweep.ui.theme.OutlineC
import com.universalrp.cleansweep.ui.theme.SurfaceHigh
import com.universalrp.cleansweep.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * v3.23 — today's essential prices, and the switches that decide which of them may be spoken.
 *
 * The numbers are the cached copy of the repository's twice-daily `daily-prices.json`, with the
 * publisher's own name and the date it published. Nothing here is estimated: a price that this build
 * does not have is shown as unavailable rather than as yesterday's figure wearing today's label,
 * which is the same rule the news and weather paths follow.
 */
// The chip row uses foundation.layout's FlowRow, which is the API carrying this marker (the same one
// HomeScreen names at its own FlowRow); material3 has no ExperimentalLayoutApi.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DailyPricesSheet(onDismiss: () -> Unit) {
    val c = LocalContext.current
    val tamil = Lang.isTamil
    val newsTa = NewsPreferences.tamil(c)
    val speakTa = if (newsTa) com.universalrp.cleansweep.data.AppLang.TA else com.universalrp.cleansweep.data.AppLang.EN
    var revision by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val snapshot = remember(revision, busy) { DailyPricesRepo.cached(c) }
    val today = DailyPricesPolicy.istDate(System.currentTimeMillis())

    // v3.24: opening the sheet now loads the rates instead of waiting for a tap. The cache starts
    // empty on a fresh install and goes stale after two hours, so an owner who opened the price
    // screen for the first time saw eleven "Unavailable" rows and a button they had to know about.
    // force = false keeps the producer's own rhythm: `refresh` no-ops inside its one-hour window, so
    // reopening the sheet a second later costs no request. A failed fetch leaves the previous cache
    // alone, which is the rule this feature follows everywhere else.
    LaunchedEffect(Unit) {
        if (snapshot.items.isEmpty() || snapshot.stale) {
            busy = true
            withContext(Dispatchers.IO) {
                runCatching { DailyPricesRepo.refresh(c, force = false) }
            }
            busy = false
            revision++
        }
    }
    val shown = listOf(
        "petrol", "diesel", "gold_22k", "gold_24k", "silver",
        "rice", "dal", "tomato", "onion", "small_onion", "potato",
    )
    Dialog(onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth(), color = SurfaceHigh) {
            Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Daily price alerts"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onDismiss) { Text(tr("Close")) }
                }
                Text(
                    if (tamil) "எந்த மாற்றமும் தேவைக்கும் மேல் இல்லாவிட்டால் ஒன்றும் பேசாது. விலைகள் பொது ஆதாரங்களிலிருந்து; உங்கள் சாதனம், கணக்கு அல்லது இடம் அனுப்பப்படாது."
                    else "Nothing is spoken unless a change is big enough to matter. Prices come from public sources; no device, account or location is ever sent.",
                    style = MaterialTheme.typography.labelSmall, color = TextSecondary,
                )
                Text(
                    tr(if (snapshot.fetchedAtMs > 0) "Cached file" else "No price file cached yet"),
                    style = MaterialTheme.typography.labelSmall, color = TextSecondary,
                )
                if (snapshot.fetchedAtMs > 0) Text(
                    DisplayTime.clock(snapshot.fetchedAtMs) + " · " + snapshot.items.size.toString() + " " +
                        tr(if (tamil) "வரிசைகள்" else "items"),
                    style = MaterialTheme.typography.labelSmall, color = TextSecondary,
                )
                SwitchRow(
                    label = tr("Daily Price Alerts"),
                    hint = tr("Announces only significant changes: fuel, gold and silver, rice and vegetables."),
                    checked = DailyPricesRepo.alertsEnabled(c),
                    onChange = { DailyPricesRepo.setAlertsEnabled(c, it); revision++ },
                )
                if (DailyPricesRepo.alertsEnabled(c)) {
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DailyPricesPolicy.Category.entries.forEach { category ->
                            FilterChip(
                                selected = DailyPricesRepo.categoryStored(c, category),
                                onClick = {
                                    DailyPricesRepo.setCategoryEnabled(c, category, !DailyPricesRepo.categoryStored(c, category))
                                    revision++
                                },
                                label = { Text(tr(categoryLabel(category))) },
                            )
                        }
                    }
                }
                HorizontalDivider(color = OutlineC)
                shown.forEach { key ->
                    val item = snapshot.items.firstOrNull { it.key == key }
                    PriceRow(key = key, item = item, today = today, tamil = tamil)
                }
                HorizontalDivider(color = OutlineC)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        enabled = !busy,
                        onClick = {
                            busy = true
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    runCatching { DailyPricesRepo.refresh(c, force = true) }.getOrNull()
                                }
                                busy = false
                                message = when {
                                    result == null || result.items.isEmpty() ->
                                        if (tamil) "விலைக் கோப்பைப் பெற முடியவில்லை. பழைய சேமிப்பு தக்கவைக்கப்பட்டது."
                                        else "Could not fetch the price file. The previous cache is kept."
                                    else -> if (tamil) "புதுப்பிக்கப்பட்டது" else "Updated"
                                }
                                revision++
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentCyan, contentColor = Color(0xFF03202B)),
                    ) { Text(if (busy) tr("Refreshing…") else tr("Refresh now"), maxLines = 1, softWrap = false) }
                    OutlinedButton(
                        onClick = {
                            // All categories, not the evening window: the preview is a question about
                            // the feature, not a question about what time it is.
                            message = DailyPricesRepo.previewSpeech(c,
                                speakTa == com.universalrp.cleansweep.data.AppLang.TA,
                                allCategories = true).ifBlank {
                                if (tamil) "இன்று பேசுவதற்குப் போதுமான விலை மாற்றம் இல்லை."
                                else "No price change big enough to speak today."
                            }
                        },
                    ) { Text(tr("Preview speech"), maxLines = 1, softWrap = false) }
                }
                if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** ₹11,630 / ₹102.34 — the policy's own formatter, so the sheet and the spoken line cannot drift. */
private fun rupee(value: Double): String = DailyPricesPolicy.rupee(value)

private fun categoryLabel(category: DailyPricesPolicy.Category): String = when (category) {
    DailyPricesPolicy.Category.FUEL -> tr("Fuel")
    DailyPricesPolicy.Category.BULLION -> tr("Gold & Silver")
    DailyPricesPolicy.Category.GROCERY -> tr("Rice & Vegetables")
}

@Composable
private fun PriceRow(key: String, item: DailyPricesPolicy.Item?, today: String, tamil: Boolean) {
    val name = if (tamil) DailyPricesPolicy.labelTa(key) else DailyPricesPolicy.labelEn(key)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1.4f), style = MaterialTheme.typography.bodyMedium)
        val price = item?.price
        Text(
            if (price == null) tr("Unavailable") else DailyPricesPolicy.priceText(price, item.unit),
            Modifier.weight(1.4f), style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            if (item == null || item.delta == null) "—" else DailyPricesPolicy.arrow(item) + " " + DailyPricesPolicy.deltaLabel(item, tamil),
            Modifier.weight(1.3f), style = MaterialTheme.typography.bodySmall,
            color = when {
                item?.falling == true -> GoodGreen
                item?.rising == true -> com.universalrp.cleansweep.ui.theme.WarnAmber
                else -> TextSecondary
            },
        )
        Text(
            // The publisher's own date, and a clear stale marker: an old number must never read as fresh.
            (item?.date ?: "—") + (if (item?.date != null && item.date != today) (if (tamil) " · பழையது" else " · stale") else ""),
            Modifier.weight(1.2f), style = MaterialTheme.typography.labelSmall, color = TextSecondary,
        )
    }
    if (key == "gold_22k" && item?.price != null) {
        // Gold is bought by the 8 g pavun, so the sheet prints the same number both ways.
        Text(
            (if (tamil) "பவுனுக்கு (8 கிராம்) ₹" else "Per 8 g pavun ₹") + rupee(item.price * 8.0) +
                (item.delta?.let { d -> (if (tamil) ", மாற்றம் ₹" else ", change ₹") + rupee(kotlin.math.abs(d) * 8.0) } ?: ""),
            style = MaterialTheme.typography.labelSmall, color = TextSecondary,
        )
    }
    if (item?.source?.isNotBlank() == true) {
        Text(item.source + if (item.date != today) (if (tamil) " · தேவைப்பட்டால் மட்டுமே பேசப்படும்" else " · spoken only when significant") else "",
            style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

@Composable
private fun SwitchRow(label: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(hint, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
        Switch(checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF03202B), checkedTrackColor = AccentCyan))
    }
}
