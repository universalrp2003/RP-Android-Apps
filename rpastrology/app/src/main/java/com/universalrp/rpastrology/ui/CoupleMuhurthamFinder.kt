package com.universalrp.rpastrology.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.kp.CoupleMuhurthamEngine
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.Place
import com.universalrp.rpastrology.kp.PlaceAtlas
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * "Find Best Wedding Dates" panel, shown under a Good or Moderate Porutham
 * result. Offline only; uses the same engines as the rest of the app.
 */
@Composable
fun CoupleMuhurthamFinder(
    tamil: Boolean,
    groom: CoupleMuhurthamEngine.Partner,
    bride: CoupleMuhurthamEngine.Partner,
    defaultPlace: Place
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var open by remember { mutableStateOf(false) }
    var horizonMonths by remember { mutableStateOf(6) }
    var tamilOnly by remember { mutableStateOf(true) }
    var place by remember { mutableStateOf(defaultPlace) }
    var cityQuery by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<CoupleMuhurthamEngine.CoupleWindow>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun runSearch() {
        busy = true
        error = null
        scope.launch {
            try {
                val settings = AstrologySettings.load(context.applicationContext)
                val found = withContext(Dispatchers.IO) {
                    CoupleMuhurthamEngine.find(
                        context = context.applicationContext,
                        settings = settings,
                        groom = groom,
                        bride = bride,
                        place = place,
                        from = LocalDate.now(ZoneId.of(place.zoneId)),
                        months = horizonMonths,
                        tamilMonthsOnly = tamilOnly
                    )
                }
                results = found
            } catch (e: UnsatisfiedLinkError) {
                error = if (tamil) "நேட்டிவ் நூலகம் ஏற்றப்படவில்லை" else "Native engine failed to load"
            } catch (e: Exception) {
                error = if (tamil) "கணக்கீடு தோல்வியடைந்தது" else "Calculation failed"
            } finally {
                busy = false
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = { open = !open },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (tamil) "திருமண முகூர்த்தம் தேடு" else "Find Best Wedding Dates")
        }
        if (!open) return@Column

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (tamil) "கால அளவு" else "Horizon",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(3, 6, 12).forEach { m ->
                        FilterChip(
                            selected = horizonMonths == m,
                            onClick = { horizonMonths = m },
                            label = {
                                Text(
                                    if (tamil) "$m மாதங்கள்" else "$m months"
                                )
                            }
                        )
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (tamil) "தமிழ் மாதங்கள் மட்டும் (ஆடி, புரட்டாசி, மார்கழி, பங்குனி தவிர்)"
                        else "Tamil months only (skip Aadi, Purattasi, Margazhi, Panguni)",
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = tamilOnly, onCheckedChange = { tamilOnly = it })
                }

                Text(
                    if (tamil) "நகரம்: ${place.name(true)}" else "City: ${place.name(false)}",
                    style = MaterialTheme.typography.bodySmall
                )
                TextField(
                    value = cityQuery,
                    onValueChange = { cityQuery = it },
                    label = { Text(if (tamil) "நகரம் தேடு" else "Search city") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                PlaceAtlas.search(cityQuery, limit = 4).forEach { p ->
                    TextButton(onClick = {
                        place = p
                        cityQuery = ""
                    }) {
                        Text(p.name(tamil))
                    }
                }

                Button(
                    onClick = { runSearch() },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (tamil) "முகூர்த்தங்களைத் தேடு" else "Search windows"
                    )
                }
                if (busy) CircularProgressIndicator()
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }

        results?.let { list ->
            if (list.isEmpty()) {
                Text(
                    if (tamil) "இந்தக் காலத்தில் பொருத்தமான முகூர்த்தம் இல்லை."
                    else "No suitable windows in this period.",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                list.forEachIndexed { i, w -> WindowCard(i + 1, w, place, tamil) }
            }
            Text(
                if (tamil) "இவை பாரம்பரிய விதிகள் அடிப்படையிலான திட்டமிடல் குறிப்புகள். உத்தரவாதம் அல்ல."
                else "These are planning aids from traditional rules, not a guarantee.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WindowCard(
    rank: Int,
    w: CoupleMuhurthamEngine.CoupleWindow,
    place: Place,
    tamil: Boolean
) {
    val zone = runCatching { ZoneId.of(place.zoneId) }.getOrDefault(ZoneId.of("Asia/Kolkata"))
    val dateFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)
    val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    val day = w.start.atZone(zone).toLocalDate()
    val from = w.start.atZone(zone).format(timeFmt)
    val to = w.end.atZone(zone).format(timeFmt)
    val monthName = CoupleMuhurthamEngine.TAMIL_MONTHS[w.tamilMonthIndex].let { if (tamil) it.second else it.first }
    val b = w.breakdown

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "#$rank · ${w.score}/100",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                "${day.format(dateFmt)} · $from–$to",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                if (tamil) "மாதம்: $monthName · ${w.gowri.name(true)} நேரம்"
                else "Month: $monthName · ${w.gowri.name(false)} slot",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                if (tamil) "மணமகன் தாரம்: ${w.groomTara.name(true)} · மணமகள் தாரம்: ${w.brideTara.name(true)}"
                else "Groom tara: ${w.groomTara.name(false)} · Bride tara: ${w.brideTara.name(false)}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                if (tamil) "லக்னம்: ${Names.sign(w.muhurthamLagnaSign, true)}"
                else "Lagna: ${Names.sign(w.muhurthamLagnaSign, false)}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                if (tamil) "தாரா ${b.tara}/40 · லக்னம் ${b.lagna}/25 · கௌரி ${b.gowri}/15 · KP ${b.kp}/20"
                else "Tara ${b.tara}/40 · Lagna ${b.lagna}/25 · Gowri ${b.gowri}/15 · KP ${b.kp}/20",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                if (tamil) w.kpReasonTa else w.kpReasonEn,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
