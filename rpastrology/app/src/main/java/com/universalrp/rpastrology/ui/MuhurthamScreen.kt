package com.universalrp.rpastrology.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.universalrp.rpastrology.R
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.ProfileStore
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.MuhurthamEngine
import com.universalrp.rpastrology.kp.Nakshatra
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.PanchangamEngine
import com.universalrp.rpastrology.kp.Place
import com.universalrp.rpastrology.kp.PlaceAtlas
import com.universalrp.rpastrology.kp.Tarabala
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MUH_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
private val MUH_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH)

/**
 * KP Muhurtham & best-time finder (owner 0.7.0): today's classical
 * windows (Gowri, Abhijit, Brahma, Hora, kalams, personal Tarabalam)
 * plus the KP Lagna-Sub-Lord scanner over 30/60/90 days.
 */
@Composable
fun MuhurthamScreen(
    tamil: Boolean,
    settings: AstrologySettings,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val zone = runCatching { ZoneId.of(settings.defaultZoneId) }.getOrDefault(ZoneId.of("Asia/Kolkata"))
    var place by remember { mutableStateOf(settings.defaultPlace()) }
    var query by remember { mutableStateOf("") }
    var placeResults by remember { mutableStateOf<List<Place>>(emptyList()) }
    var event by remember { mutableStateOf(MuhurthamEngine.EventType.MARRIAGE) }
    var rangeDays by remember { mutableStateOf(30) }
    var profiles by remember { mutableStateOf<List<com.universalrp.rpastrology.engine.ChartProfile>>(emptyList()) }
    var selectedProfileId by remember { mutableStateOf<Long?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var windows by remember { mutableStateOf<List<MuhurthamEngine.Window>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }
    var todayCtx by remember { mutableStateOf<MuhurthamEngine.DayContext?>(null) }
    var nativeResult by remember { mutableStateOf<ChartResult?>(null) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            PlaceAtlas.loadExtended(context.applicationContext)
            profiles = ProfileStore(context.applicationContext).load()
        }
        val day = withContext(Dispatchers.Default) {
            MuhurthamEngine.sunTimes(context, LocalDate.now(zone), place, zone, settings)
        }
        todayCtx = day
    }
    LaunchedEffect(query) {
        placeResults = if (query.isBlank()) emptyList() else withContext(Dispatchers.Default) {
            PlaceAtlas.search(query, limit = 8)
        }
    }
    LaunchedEffect(selectedProfileId, profiles) {
        val profile = profiles.firstOrNull { it.id == selectedProfileId }
        nativeResult = if (profile == null) null else withContext(Dispatchers.IO) {
            runCatching {
                val birthLocal = java.time.LocalDateTime.of(
                    java.time.LocalDate.parse(profile.dateIso),
                    java.time.LocalTime.parse(profile.timeHms)
                )
                ChartEngine.calculate(
                    context,
                    com.universalrp.rpastrology.engine.BirthInput(
                        name = profile.name,
                        localDateTime = birthLocal,
                        zoneId = runCatching { ZoneId.of(profile.zoneId) }.getOrDefault(zone),
                        latitudeDeg = profile.lat,
                        longitudeDeg = profile.lon
                    ),
                    settings
                )
            }.getOrNull()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onBack) { Text("← " + stringResource(R.string.back)) }
        Text(stringResource(R.string.nav_muhurtham), style = MaterialTheme.typography.titleLarge)

        // ---- Today's windows ----
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.muhurtham_today_title),
                    style = MaterialTheme.typography.titleMedium
                )
                val day = todayCtx
                if (day == null) {
                    Text(stringResource(R.string.muhurtham_scanning))
                } else {
                    val abhijit = MuhurthamEngine.abhijitWindow(day)
                    val brahma = MuhurthamEngine.brahmaWindow(day)
                    MetaLine(
                        if (tamil) "கௌரி பஞ்சாங்கம்" else "Gowri Panchangam",
                        day.gowri.name(tamil) + if (day.gowri.good) " ✓" else " ✗"
                    )
                    MetaLine(
                        if (tamil) "அபிஜித் முகூர்த்தம்" else "Abhijit Muhurtham",
                        "${abhijit.first.atZone(zone).format(MUH_TIME_FMT)} – ${abhijit.second.atZone(zone).format(MUH_TIME_FMT)}"
                    )
                    MetaLine(
                        if (tamil) "பிரம்ம முகூர்த்தம்" else "Brahma Muhurtham",
                        "${brahma.first.atZone(zone).format(MUH_TIME_FMT)} – ${brahma.second.atZone(zone).format(MUH_TIME_FMT)}"
                    )
                    PanchangamEngine.KalamKind.entries.forEach { kind ->
                        val (ks, ke) = PanchangamEngine.kalamWindow(kind, day.weekdayAtSunrise, day.sunrise, day.sunset)
                        MetaLine(
                            when (kind) {
                                PanchangamEngine.KalamKind.RAHU_KALAM -> if (tamil) "ராகு காலம்" else "Rahu Kalam"
                                PanchangamEngine.KalamKind.YAMAGANDAM -> if (tamil) "எமகண்டம்" else "Yamagandam"
                                PanchangamEngine.KalamKind.GULIKAI -> if (tamil) "குளிகை" else "Gulikai"
                            },
                            "${ks.atZone(zone).format(MUH_TIME_FMT)} – ${ke.atZone(zone).format(MUH_TIME_FMT)}"
                        )
                    }
                    MetaLine(
                        if (tamil) "ஹோரை இப்போது" else "Current Hora",
                        PanchangamEngine.horaLordAt(
                            day.sunrise, day.sunset,
                            day.nextSunrise ?: day.sunset.plusSeconds(12L * 3600L),
                            java.time.Instant.now(), day.weekdayAtSunrise
                        ).name(tamil)
                    )
                    val native = nativeResult
                    if (native != null) {
                        val tara = Tarabala.of(native.moon.starIndex, day.moonStar)
                        MetaLine(
                            if (tamil) "தாராபலம்" else "Tarabalam",
                            tara.let { if (tamil) it.ta else it.en } +
                                if (MuhurthamEngine.isChandrashtamam(native.moon.signIndex, day.moonSign))
                                    if (tamil) " · சந்திராஷ்டமம்" else " · Chandrashtamam" else ""
                        )
                    }
                }
            }
        }

        // ---- Scanner form ----
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.muhurtham_event),
                    style = MaterialTheme.typography.titleSmall
                )
                MuhurthamEngine.EventType.entries.chunked(2).forEach { rowEvents ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowEvents.forEach { ev ->
                            FilterChip(
                                selected = event == ev,
                                onClick = { event = ev },
                                label = { Text(ev.title(tamil), style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Text(
                    stringResource(R.string.muhurtham_range),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(30 to R.string.muhurtham_days30, 60 to R.string.muhurtham_days60, 90 to R.string.muhurtham_days90)
                        .forEach { (days, labelRes) ->
                            FilterChip(
                                selected = rangeDays == days,
                                onClick = { rangeDays = days },
                                label = { Text(stringResource(labelRes)) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                }

                Text(
                    place.name(tamil) + " — " + "%.4f".format(place.lat) + "°, " + "%.4f".format(place.lon) + "°",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.set_location_search_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                placeResults.forEach { p ->
                    Row(
                        Modifier.fillMaxWidth().clickable { place = p; query = "" }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) { Text(p.name(tamil)) }
                }

                if (profiles.isEmpty()) {
                    Text(stringResource(R.string.muhurtham_no_chart), style = MaterialTheme.typography.bodySmall)
                } else {
                    Text(
                        if (tamil) "ஜாதகம் (விருப்பம்)" else "Horoscope (optional)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(
                        Modifier.fillMaxWidth().clickable { selectedProfileId = null }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selectedProfileId == null, onClick = { selectedProfileId = null })
                        Text(if (tamil) "பொது (ஜாதகம் இல்லை)" else "Generic (no chart)", Modifier.padding(start = 8.dp))
                    }
                    profiles.forEach { profile ->
                        Row(
                            Modifier.fillMaxWidth().clickable { selectedProfileId = profile.id }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selectedProfileId == profile.id, onClick = { selectedProfileId = profile.id })
                            Text(profile.name.ifBlank { profile.id.toString() }, Modifier.padding(start = 8.dp))
                        }
                    }
                }

                Button(
                    onClick = {
                        scanning = true
                        searched = false
                        val native = nativeResult
                        val ev = event
                        val days = rangeDays
                        val pl = place
                        scope.launch {
                            val found = withContext(Dispatchers.Default) {
                                runCatching {
                                    MuhurthamEngine.scan(
                                        context, settings, native, pl,
                                        LocalDate.now(zone), days, ev
                                    )
                                }.getOrDefault(emptyList())
                            }
                            windows = found
                            scanning = false
                            searched = true
                        }
                    },
                    enabled = !scanning,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (scanning) {
                        CircularProgressIndicator(Modifier.padding(end = 8.dp))
                        Text(stringResource(R.string.muhurtham_scanning))
                    } else {
                        Text(stringResource(R.string.muhurtham_generate))
                    }
                }
            }
        }

        if (searched && !scanning) {
            Text(stringResource(R.string.muhurtham_top10), style = MaterialTheme.typography.titleMedium)
            if (windows.isEmpty()) {
                Text(stringResource(R.string.muhurtham_none))
            }
            windows.forEach { w ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            "${w.start.atZone(zone).format(MUH_DATE_FMT)} ${w.start.atZone(zone).format(MUH_TIME_FMT)} – ${w.end.atZone(zone).format(MUH_TIME_FMT)}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "${stringResource(R.string.muhurtham_score)}: ${w.score}% · " +
                                "${Names.sign(w.lagnaSign, tamil)} · ${Graha_name(w.csl, tamil)}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            if (tamil) w.reasoningTa else w.reasoningEn,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Tithi ${w.tithiIndex} · ${Names.star(w.moonStar, tamil)} · Yoga ${w.yogaIndex}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}

private fun Graha_name(g: Graha, tamil: Boolean): String = g.name(tamil)

@Composable
private fun MetaLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
    }
}
