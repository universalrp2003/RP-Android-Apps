package com.universalrp.rpastrology.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.sp
import android.widget.Toast
import com.universalrp.rpastrology.R
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.kp.BtrEngine
import com.universalrp.rpastrology.kp.FiveLevels
import com.universalrp.rpastrology.kp.Nakshatra
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.Place
import com.universalrp.rpastrology.kp.PlaceAtlas
import com.universalrp.rpastrology.kp.RulingPlanets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private data class EventRowState(
    val key: String,
    val kindKey: String,
    val dateText: String
)

/**
 * Birth Time Rectification (owner 0.7.0): Mode A RP auto-rectifier
 * with live fine-tune stepper; Mode B life-event verification.
 * Applying writes the rectified time into the horoscope (recalc).
 */
@Composable
fun BtrScreen(
    result: ChartResult,
    tamil: Boolean,
    settings: AstrologySettings,
    onRecalculate: (ChartResult) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val zone = result.input.zoneId
    val recordedInstant: Instant = result.input.localDateTime.atZone(zone).toInstant()

    var mode by remember { mutableStateOf(0) } // 0=A, 1=B
    // RP moment defaults to NOW (owner 0.7.5) — never the birth
    // moment itself, which would trivially match its own chart.
    var rpDateText by remember {
        mutableStateOf(BtrEngine.defaultRpLocalDateTime(LocalDateTime.now(zone)).toLocalDate().toString())
    }
    var rpTimeText by remember {
        mutableStateOf(BtrEngine.defaultRpLocalDateTime(LocalDateTime.now(zone)).format(DateTimeFormatter.ofPattern("HH:mm")))
    }
    var rpPlace by remember { mutableStateOf(settings.defaultPlace()) }
    var rpQuery by remember { mutableStateOf("") }
    var rpResults by remember { mutableStateOf<List<Place>>(emptyList()) }
    var windowMinutes by remember { mutableStateOf(5) }
    var busy by remember { mutableStateOf(false) }
    var candidates by remember { mutableStateOf<List<BtrEngine.Candidate>>(emptyList()) }
    var searchedA by remember { mutableStateOf(false) }
    var rpInfo by remember { mutableStateOf("") }
    var inspectInstant by remember { mutableStateOf(recordedInstant) }
    var inspectLagnaLon by remember { mutableStateOf(Double.NaN) }
    var inspectLagnaLv by remember { mutableStateOf<FiveLevels?>(null) }
    var inspectMoonLv by remember { mutableStateOf<FiveLevels?>(null) }
    var confirmApply by remember { mutableStateOf<Instant?>(null) }

    // Mode B state
    var eventRows by remember {
        mutableStateOf(
            listOf(
                EventRowState("e1", "marriage", ""),
                EventRowState("e2", "job", "")
            )
        )
    }
    var eventCandidates by remember { mutableStateOf<List<BtrEngine.EventCandidate>>(emptyList()) }
    var searchedB by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { PlaceAtlas.loadExtended(context.applicationContext) }
    }
    LaunchedEffect(rpQuery) {
        rpResults = if (rpQuery.isBlank()) emptyList() else withContext(Dispatchers.Default) {
            PlaceAtlas.search(rpQuery, limit = 8)
        }
    }

    fun levelsAt(instant: Instant, atZone: ZoneId, atPlace: Place): Pair<FiveLevels, FiveLevels>? {
        val chart = runCatching {
            ChartEngine.calculate(
                context,
                BirthInput("", LocalDateTime.ofInstant(instant, atZone), atZone, atPlace.lat, atPlace.lon),
                settings
            )
        }.getOrNull() ?: return null
        return RulingPlanets.lagnaLevels(chart) to RulingPlanets.moonLevels(chart)
    }

    fun refreshInspect(instant: Instant) {
        scope.launch {
            val chart = withContext(Dispatchers.Default) {
                runCatching {
                    ChartEngine.calculate(
                        context,
                        BirthInput(result.input.name, LocalDateTime.ofInstant(instant, zone), zone, result.input.latitudeDeg, result.input.longitudeDeg),
                        settings
                    )
                }.getOrNull()
            }
            if (chart != null) {
                inspectLagnaLon = chart.ascendantSidereal
                inspectLagnaLv = RulingPlanets.lagnaLevels(chart)
                inspectMoonLv = RulingPlanets.moonLevels(chart)
            }
        }
    }

    fun applyInstant(instant: Instant) {
        scope.launch {
            val newResult = withContext(Dispatchers.Default) {
                runCatching {
                    ChartEngine.calculate(
                        context,
                        BirthInput(
                            name = result.input.name,
                            localDateTime = LocalDateTime.ofInstant(instant, zone),
                            zoneId = zone,
                            latitudeDeg = result.input.latitudeDeg,
                            longitudeDeg = result.input.longitudeDeg,
                            trueNode = result.input.trueNode
                        ),
                        settings
                    )
                }.getOrNull()
            }
            if (newResult != null) {
                onRecalculate(newResult)
                Toast.makeText(
                    context,
                    context.getString(R.string.btr_applied_toast),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = mode == 0,
                onClick = { mode = 0 },
                label = { Text(stringResource(R.string.btr_mode_a), style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = mode == 1,
                onClick = { mode = 1 },
                label = { Text(stringResource(R.string.btr_mode_b), style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.weight(1f)
            )
        }
        Text(stringResource(R.string.btr_subtitle), style = MaterialTheme.typography.bodySmall)

        if (mode == 0) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = rpDateText, onValueChange = { rpDateText = it },
                            label = { Text("yyyy-MM-dd") }, modifier = Modifier.weight(1.15f), singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium
                        )
                        OutlinedTextField(
                            value = rpTimeText, onValueChange = { rpTimeText = it },
                            label = { Text("HH:mm") }, modifier = Modifier.weight(0.85f), singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium
                        )
                        OutlinedButton(onClick = {
                            val now = LocalDateTime.now(zone)
                            rpDateText = now.toLocalDate().toString()
                            rpTimeText = now.format(DateTimeFormatter.ofPattern("HH:mm"))
                        }) { Text(stringResource(R.string.btr_use_now)) }
                    }
                    Text(
                        rpPlace.name(tamil) + " — " + "%.4f".format(rpPlace.lat) + "°, " + "%.4f".format(rpPlace.lon) + "°",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = rpQuery, onValueChange = { rpQuery = it },
                        label = { Text(stringResource(R.string.set_location_search_hint)) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true
                    )
                    rpResults.forEach { p ->
                        Row(
                            Modifier.fillMaxWidth().clickable { rpPlace = p; rpQuery = "" }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) { Text(p.name(tamil)) }
                    }
                    if (rpInfo.isNotEmpty()) {
                        Text(rpInfo, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(stringResource(R.string.btr_window), style = MaterialTheme.typography.titleSmall)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2 to R.string.btr_min2, 5 to R.string.btr_min5, 15 to R.string.btr_min15, 30 to R.string.btr_min30)
                            .forEach { (mins, labelRes) ->
                                FilterChip(
                                    selected = windowMinutes == mins,
                                    onClick = { windowMinutes = mins },
                                    label = {
                                        Text(
                                            stringResource(labelRes),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                    }
                    Button(
                        onClick = {
                            val rpLocal = runCatching {
                                LocalDateTime.of(LocalDate.parse(rpDateText), LocalTime.parse(rpTimeText))
                            }.getOrNull()
                            if (rpLocal == null) return@Button
                            busy = true
                            searchedA = false
                            val rpZone = runCatching { ZoneId.of(rpPlace.zoneId) }.getOrDefault(zone)
                            val placeForRp = rpPlace
                            scope.launch {
                                val snapshot = withContext(Dispatchers.Default) {
                                    BtrEngine.snapshotAt(
                                        context, settings, rpLocal, rpZone, placeForRp
                                    ) { instant -> levelsAt(instant, rpZone, placeForRp) }
                                }
                                if (snapshot == null) {
                                    busy = false
                                    return@launch
                                }
                                rpInfo = "RP Moon: ${snapshot.moonLevels.signLord.name(tamil)}/${snapshot.moonLevels.starLord.name(tamil)}/${snapshot.moonLevels.subLord.name(tamil)}/${snapshot.moonLevels.subSubLord.name(tamil)}/${snapshot.moonLevels.subSubSubLord.name(tamil)} · " +
                                    "${if (tamil) "லக்னம்" else "Lagna"}: ${snapshot.lagnaLevels.signLord.name(tamil)}/${snapshot.lagnaLevels.starLord.name(tamil)}/${snapshot.lagnaLevels.subLord.name(tamil)}/${snapshot.lagnaLevels.subSubLord.name(tamil)}/${snapshot.lagnaLevels.subSubSubLord.name(tamil)}"
                                val found = withContext(Dispatchers.Default) {
                                    BtrEngine.scanModeA(
                                        settings, recordedInstant, zone,
                                        snapshotPlace(result), snapshot, windowMinutes
                                    ) { instant -> levelsAt(instant, zone, snapshotPlace(result)) }
                                }
                                candidates = found
                                busy = false
                                searchedA = true
                                found.firstOrNull()?.let {
                                    inspectInstant = it.birthInstant
                                    refreshInspect(it.birthInstant)
                                }
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (busy) {
                            CircularProgressIndicator(Modifier.padding(end = 8.dp))
                            Text(stringResource(R.string.muhurtham_scanning))
                        } else {
                            Text(stringResource(R.string.btr_scan))
                        }
                    }
                }
            }

            if (searchedA) {
                if (candidates.isEmpty()) {
                    Text(stringResource(R.string.btr_no_result))
                }
                candidates.forEach { cand ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    windowTitle(cand.windowStart, cand.windowEnd, zone, tamil),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "${cand.score}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (cand.windowStart != cand.windowEnd) {
                                Text(
                                    "${if (tamil) "நடுப்புள்ளி" else "Midpoint"}: ${formatDateTime(cand.midpoint, zone, tamil)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                "${if (tamil) "லக்னம்" else "Lagna"}: ${cand.lagnaLevels.chainText(tamil)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                if (tamil) cand.detailTa else cand.detailEn,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        inspectInstant = cand.midpoint
                                        refreshInspect(cand.midpoint)
                                    },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                                ) { Text(stringResource(R.string.btr_fine_tune), fontSize = 12.sp, maxLines = 2) }
                                Button(
                                    onClick = { confirmApply = cand.midpoint },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                                ) { Text(stringResource(R.string.btr_apply), fontSize = 12.sp, maxLines = 2) }
                            }
                        }
                    }
                }
            }

            // Fine-tune stepper
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.btr_fine_tune), style = MaterialTheme.typography.titleMedium)
                    Text(
                        formatDateTime(inspectInstant, zone, tamil),
                        style = MaterialTheme.typography.titleLarge
                    )
                    if (!inspectLagnaLon.isNaN()) {
                        Text(
                            "${stringResource(R.string.lagna)}: ${Names.sign(Nakshatra.signIndexOf(inspectLagnaLon), tamil)} " +
                                com.universalrp.rpastrology.engine.AstroMath.formatInSign(inspectLagnaLon),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    inspectLagnaLv?.let { lv ->
                        Text(
                            "${if (tamil) "லக்னம்" else "Lagna"} ${lv.signLord.name(tamil)}/${lv.starLord.name(tamil)}/${lv.subLord.name(tamil)}/${lv.subSubLord.name(tamil)}/${lv.subSubSubLord.name(tamil)}",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    inspectMoonLv?.let { lv ->
                        Text(
                            "${com.universalrp.rpastrology.kp.Graha.MOON.name(tamil)} ${lv.signLord.name(tamil)}/${lv.starLord.name(tamil)}/${lv.subLord.name(tamil)}/${lv.subSubLord.name(tamil)}/${lv.subSubSubLord.name(tamil)}",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf(-60L to "-1m", -10L to "-10s", -1L to "-1s", 1L to "+1s", 10L to "+10s", 60L to "+1m")
                            .forEach { (delta, label) ->
                                OutlinedButton(
                                    onClick = {
                                        inspectInstant = inspectInstant.plusSeconds(delta)
                                        refreshInspect(inspectInstant)
                                    },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                ) { Text(label, fontSize = 11.sp, maxLines = 1) }
                            }
                    }
                    Button(
                        onClick = { confirmApply = inspectInstant },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.btr_apply)) }
                }
            }
        } else {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    eventRows.forEach { row ->
                        val titles = BtrEngine.EVENT_KINDS.firstOrNull { it.first == row.kindKey }?.second
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            BtrEngine.EVENT_KINDS.chunked(2).forEach { chunk ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    chunk.forEach { (kindKey, pair) ->
                                        FilterChip(
                                            selected = row.kindKey == kindKey,
                                            onClick = {
                                                eventRows = eventRows.map {
                                                    if (it.key == row.key) it.copy(kindKey = kindKey) else it
                                                }
                                            },
                                            label = {
                                                Text(
                                                    if (tamil) pair.second else pair.first,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 2
                                                )
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (chunk.size == 1) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = row.dateText,
                                    onValueChange = { v ->
                                        eventRows = eventRows.map { if (it.key == row.key) it.copy(dateText = v) else it }
                                    },
                                    label = { Text(stringResource(R.string.btr_event_date) + " (yyyy-MM-dd)") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                if (eventRows.size > 2) {
                                    TextButton(onClick = {
                                        eventRows = eventRows.filter { it.key != row.key }
                                    }) { Text(stringResource(R.string.btr_remove_event)) }
                                }
                            }
                            titles?.let { Text(if (tamil) it.second else it.first, style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                    if (eventRows.size < 4) {
                        OutlinedButton(onClick = {
                            eventRows = eventRows + EventRowState("e${eventRows.size + 1}-${System.nanoTime()}", "marriage", "")
                        }) { Text(stringResource(R.string.btr_add_event)) }
                    }
                    Button(
                        onClick = {
                            val events = BtrEngine.lifeEventsFromRows(
                                eventRows.map { it.kindKey to it.dateText }
                            )
                            if (events.isEmpty()) return@Button
                            busy = true
                            searchedB = false
                            scope.launch {
                                val found = withContext(Dispatchers.Default) {
                                    BtrEngine.scanModeB(
                                        settings, recordedInstant, zone,
                                        snapshotPlace(result), events
                                    ) { instant ->
                                        runCatching {
                                            ChartEngine.calculate(
                                                context,
                                                BirthInput(result.input.name, LocalDateTime.ofInstant(instant, zone), zone, result.input.latitudeDeg, result.input.longitudeDeg),
                                                settings
                                            )
                                        }.getOrNull()
                                    }
                                }
                                eventCandidates = found
                                busy = false
                                searchedB = true
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (busy) {
                            CircularProgressIndicator(Modifier.padding(end = 8.dp))
                            Text(stringResource(R.string.muhurtham_scanning))
                        } else {
                            Text(stringResource(R.string.btr_scan_events))
                        }
                    }
                }
            }

            if (searchedB) {
                if (eventCandidates.isEmpty()) {
                    Text(stringResource(R.string.btr_no_result))
                }
                eventCandidates.forEach { cand ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(Modifier.fillMaxWidth()) {
                                Text(
                                    windowTitle(cand.windowStart, cand.windowEnd, zone, tamil),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "${cand.totalScore}/${cand.perEvent.size * 10}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (cand.windowStart != cand.windowEnd) {
                                Text(
                                    "${if (tamil) "நடுப்புள்ளி" else "Midpoint"}: ${formatDateTime(cand.midpoint, zone, tamil)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            cand.perEvent.forEach { m ->
                                Text(
                                    "${if (tamil) m.event.titleTa else m.event.titleEn} (${m.event.date}): " +
                                        (if (tamil) m.noteTa else m.noteEn),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Button(onClick = { confirmApply = cand.midpoint }) {
                                Text(stringResource(R.string.btr_apply))
                            }
                        }
                    }
                }
            }
        }
    }

    val dlgApplyText = stringResource(R.string.btr_apply)
    val dlgConfirmText = stringResource(R.string.btr_apply_confirm)
    val dlgCancelText = stringResource(R.string.cancel)

    confirmApply?.let { instant ->
        AlertDialog(
            onDismissRequest = { confirmApply = null },
            title = { Text(dlgApplyText) },
            text = { Text(dlgConfirmText) },
            confirmButton = {
                TextButton(onClick = {
                    confirmApply = null
                    applyInstant(instant)
                }) { Text(dlgApplyText) }
            },
            dismissButton = {
                TextButton(onClick = { confirmApply = null }) { Text(dlgCancelText) }
            }
        )
    }
}

private fun windowTitle(start: Instant, end: Instant, zone: ZoneId, tamil: Boolean): String =
    if (start == end) formatDateTime(start, zone, tamil)
    else "${formatDateTime(start, zone, tamil)} – ${formatTimeOnly(end, zone, tamil)}"

private fun FiveLevels.chainText(tamil: Boolean): String =
    listOf(signLord, starLord, subLord, subSubLord, subSubSubLord)
        .joinToString("/") { it.name(tamil) }

private fun snapshotPlace(result: ChartResult): Place =
    Place(
        nameEn = result.input.name.ifBlank { "Birth place" },
        nameTa = result.input.name.ifBlank { "பிறப்பிடம்" },
        lat = result.input.latitudeDeg,
        lon = result.input.longitudeDeg,
        zoneId = result.input.zoneId.id
    )
