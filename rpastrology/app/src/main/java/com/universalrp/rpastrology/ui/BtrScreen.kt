package com.universalrp.rpastrology.ui

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import com.universalrp.rpastrology.R
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.BtrSavedEvent
import com.universalrp.rpastrology.engine.ChartKey
import com.universalrp.rpastrology.engine.ChartProfile
import com.universalrp.rpastrology.engine.ProfileStore
import com.universalrp.rpastrology.kp.PlaceAtlas
import com.universalrp.rpastrology.kp.BtrEngine
import com.universalrp.rpastrology.kp.FiveLevels
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.Nakshatra
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.Place
import com.universalrp.rpastrology.kp.RulingPlanets
import com.universalrp.rpastrology.kp.SlashDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class EventRowState(
    val key: String,
    val kindKey: String,
    val dateText: String,
    val negative: Boolean = false
)

/**
 * BTR inputs and latest results for ONE chart (owner 0.8.19). Owned by
 * `ChartResultScreen` and keyed by [ChartKey] in `MainActivity`, so tab
 * switches (KP Brain, Palan, Varga, Shadbala) and returning to the chart
 * never wipe the entered life events, the ±min window or the candidates.
 * Rows survive leaving the chart too: they are saved on the matching profile.
 */
internal class BtrSession {
    val eventRows = mutableStateOf(listOf(EventRowState("e1", "marriage", "")))
    val candidates = mutableStateOf<List<BtrEngine.EventCandidate>>(emptyList())
    val searched = mutableStateOf(false)
    val windowMinutes = mutableStateOf(5)
    val predictions = mutableStateOf<List<BtrEngine.PredictedEvent>?>(null)
    val consumedPred = mutableStateOf<Set<String>>(emptySet())

    /** True once saved profile events were loaded (or there are none). */
    var seeded by mutableStateOf(false)

    /** Loads the saved rows once; later calls are no-ops. */
    fun seed(saved: List<BtrSavedEvent>) {
        if (seeded) return
        if (saved.isNotEmpty()) {
            eventRows.value = saved.mapIndexed { i, e ->
                EventRowState("s$i", e.kindKey, e.dateText, e.negative)
            }
        }
        seeded = true
    }

    /** Rows worth saving: a blank placeholder row is not an entered event. */
    fun savableEvents(): List<BtrSavedEvent> = eventRows.value
        .filter { it.dateText.isNotBlank() }
        .map { BtrSavedEvent(it.kindKey, it.dateText, it.negative) }
}

private fun predKey(p: BtrEngine.PredictedEvent): String = "${p.kindKey}:${p.peakDate}"

/**
 * Birth Time Rectification (owner 0.8.0 redesign): Mode A removed.
 * Opens into the past-event auto-predictor (Yes / Exact Date / No
 * anchors) + unlimited life-event rows, then the two-stage solver
 * (window ±2/5/15/30m, 15s coarse / 2s fine) with grouped Top-5
 * windows, confidence %, and the manual fine-tune stepper below.
 */
@Composable
internal fun BtrScreen(
    result: ChartResult,
    tamil: Boolean,
    settings: AstrologySettings,
    onRecalculate: (ChartResult) -> Unit,
    session: BtrSession,
    /** Saves the entered events on the matching profile (owner 0.8.19). */
    onEventsChanged: (List<BtrSavedEvent>) -> Unit = {},
    /** Famous charts are read-only: no apply, no save-rectified (0.8.22). */
    readOnly: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val zone = result.input.zoneId
    val recordedInstant: Instant = result.input.localDateTime.atZone(zone).toInstant()

    var busy by remember { mutableStateOf(false) }
    var inspectInstant by remember { mutableStateOf(recordedInstant) }
    var inspectLagnaLon by remember { mutableStateOf(Double.NaN) }
    var inspectLagnaLv by remember { mutableStateOf<FiveLevels?>(null) }
    var inspectMoonLv by remember { mutableStateOf<FiveLevels?>(null) }
    var confirmApply by remember { mutableStateOf<Instant?>(null) }

    // Hoisted (owner 0.8.19): these survive tab switches and navigation.
    var eventRows by session.eventRows
    var eventCandidates by session.candidates
    var searched by session.searched
    var windowMinutes by session.windowMinutes

    // Past-event auto-predictor state (also hoisted with the session)
    var predictions by session.predictions
    var consumedPred by session.consumedPred

    // Persist every real change of the rows on the chart's profile.
    LaunchedEffect(eventRows, session.seeded) {
        if (session.seeded) onEventsChanged(session.savableEvents())
    }

    LaunchedEffect(result) {
        predictions = withContext(Dispatchers.Default) {
            runCatching {
                BtrEngine.predictPastEvents(result, settings, LocalDate.now(zone))
            }.getOrDefault(emptyList())
        }
    }

    fun addAnchor(kindKey: String, date: LocalDate, negative: Boolean) {
        eventRows = eventRows + EventRowState(
            "e${System.nanoTime()}", kindKey, SlashDate.format(date), negative
        )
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

    /**
     * Writes the rectified moment to this chart's saved profile (0.8.22) and
     * recalculates. The profile is found by its current key before the
     * change; [ProfileStore.update] then carries the BTR events to the new key.
     */
    fun saveRectified(instant: Instant) {
        scope.launch {
            val local = LocalDateTime.ofInstant(instant, zone)
            val oldKey = ChartKey.of(
                result.input.name,
                result.input.localDateTime.toLocalDate().toString(),
                result.input.latitudeDeg,
                result.input.longitudeDeg
            )
            val timeHms = "%02d:%02d:%02d".format(local.hour, local.minute, local.second)
            withContext(Dispatchers.IO) {
                val store = ProfileStore(context.applicationContext)
                val all = store.load()
                val saved = all.firstOrNull { it.chartKey == oldKey }
                if (saved != null) {
                    store.update(
                        saved.id,
                        saved.copy(dateIso = local.toLocalDate().toString(), timeHms = timeHms)
                    )
                } else {
                    val lat = result.input.latitudeDeg
                    val lon = result.input.longitudeDeg
                    store.saveAll(
                        all + ChartProfile(
                            id = System.currentTimeMillis(),
                            name = result.input.name,
                            dateIso = local.toLocalDate().toString(),
                            timeHms = timeHms,
                            lat = lat,
                            lon = lon,
                            placeLabel = PlaceAtlas.nearest(lat, lon)?.nameEn
                                ?: "%.4f, %.4f".format(Locale.ENGLISH, lat, lon),
                            zoneId = zone.id
                        )
                    )
                }
            }
            applyInstant(instant)
            Toast.makeText(
                context,
                if (tamil) "சரிசெய்த நேரம் சேமிக்கப்பட்டது" else "Rectified time saved",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // Compose Material3 picker (owner 0.8.3): the old
    // android.app.DatePickerDialog crashed with
    // WindowManager.BadTokenException on Xiaomi/MIUI. Dialog button
    // labels use the app-language flag directly (stringResource
    // inside a Dialog does not reliably inherit the per-app locale).
    var pickerRequest by remember { mutableStateOf<LocalDate?>(null) }
    var pickerCallback by remember { mutableStateOf<((LocalDate) -> Unit)?>(null) }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun MaterialDatePickerDialog(initial: LocalDate, onPicked: (LocalDate) -> Unit) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = SlashDate.pickerSafe(initial).atStartOfDay(zone).toInstant().toEpochMilli(),
            yearRange = SlashDate.PICKER_YEARS
        )
        DatePickerDialog(
            onDismissRequest = { pickerRequest = null; pickerCallback = null },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        onPicked(Instant.ofEpochMilli(ms).atZone(zone).toLocalDate())
                    }
                    pickerRequest = null; pickerCallback = null
                }) { Text(if (tamil) "சரி" else "OK") }
            },
            dismissButton = {
                TextButton(onClick = { pickerRequest = null; pickerCallback = null }) {
                    Text(if (tamil) "ரத்து" else "Cancel")
                }
            }
        ) { DatePicker(state = state) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.btr_subtitle), style = MaterialTheme.typography.bodySmall)

        // ---------- Auto-Predict Past Events ----------
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (tamil) "கடந்த கால நிகழ்வு கணிப்பு" else "Auto-Predict Past Events",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                val preds = predictions
                if (preds == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            if (tamil) "கடந்த தசா காலங்களை ஆய்வு செய்யப்படுகிறது…" else "Scanning past dasha periods…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else if (preds.isEmpty()) {
                    Text(
                        if (tamil) "கணிப்புகள் கிடைக்கவில்லை — கீழே உங்கள் நிகழ்வுகளைச் சேர்க்கவும்."
                        else "No predictions found — add your events below.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                preds?.filter { predKey(it) !in consumedPred }?.forEach { pred ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            if (tamil) pred.titleTa else pred.titleEn,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "${pred.start.format(DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH))} – " +
                                pred.end.format(DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH)),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "${if (tamil) "வயது" else "Age"} " +
                                "${java.time.Period.between(result.input.localDateTime.toLocalDate(), pred.peakDate).years} · " +
                                pred.peakDate.format(
                                    DateTimeFormatter.ofPattern(
                                        "MMM yyyy",
                                        if (tamil) Locale("ta") else Locale.ENGLISH
                                    )
                                ),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "D-B-A-S: " + pred.chainLords.joinToString("-") { it.name(tamil) } +
                                " · ${if (tamil) "மதிப்பெண்" else "Score"} ${pred.score}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    addAnchor(pred.kindKey, pred.peakDate, negative = false)
                                    consumedPred = consumedPred + predKey(pred)
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                            ) { Text(if (tamil) "ஆம் (சரி)" else "Yes", fontSize = 12.sp, maxLines = 1) }
                            OutlinedButton(
                                onClick = {
                                    pickerCallback = { picked ->
                                        addAnchor(pred.kindKey, picked, negative = false)
                                        consumedPred = consumedPred + predKey(pred)
                                    }
                                    pickerRequest = pred.peakDate
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                            ) { Text(if (tamil) "தேதி மாற்று" else "Exact Date", fontSize = 12.sp, maxLines = 1) }
                            OutlinedButton(
                                onClick = {
                                    addAnchor(pred.kindKey, pred.peakDate, negative = true)
                                    consumedPred = consumedPred + predKey(pred)
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    if (tamil) "இல்லை" else "No",
                                    fontSize = 12.sp, maxLines = 1,
                                    // Legible on the dark theme's navy card
                                    // (owner 0.8.18 contrast pass).
                                    color = warnCoral()
                                )
                            }
                        }
                    }
                }
            }
        }

        // ---------- Event verification ----------
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.btr_mode_b),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                eventRows.forEach { row ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            BtrEngine.EVENT_KINDS.forEach { (kindKey, pair) ->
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
                                            maxLines = 1
                                        )
                                    }
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // dd/MM/yyyy with auto-slashes (owner 0.8.3);
                            // typing pre-selects in the 📅 picker.
                            AutoSlashDateField(
                                value = row.dateText,
                                onValueChange = { v ->
                                    eventRows = eventRows.map { if (it.key == row.key) it.copy(dateText = v) else it }
                                },
                                label = stringResource(R.string.btr_event_date) + " (dd/MM/yyyy)",
                                tamil = tamil,
                                modifier = Modifier.weight(1f)
                            )
                            if (eventRows.size > 1) {
                                TextButton(
                                    onClick = { eventRows = eventRows.filter { it.key != row.key } },
                                    contentPadding = PaddingValues(horizontal = 4.dp)
                                ) {
                                    Text(
                                        "✕",
                                        color = warnCoral(),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        if (row.negative) {
                            Text(
                                if (tamil) "⛔ எதிர்மறை நிபந்தனை (இந்த நிகழ்வு நடக்கவில்லை)"
                                else "⛔ Negative constraint (event did not happen)",
                                style = MaterialTheme.typography.labelSmall,
                                color = warnAmber()
                            )
                        }
                    }
                }
                OutlinedButton(onClick = {
                    eventRows = eventRows + EventRowState("e${System.nanoTime()}", "marriage", "")
                }) { Text(if (tamil) "+ நிகழ்வு சேர்" else "+ Add Event") }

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
                        val events = BtrEngine.lifeEventsFromRows(
                            eventRows.map { Triple(it.kindKey, it.dateText, it.negative) }
                        )
                        if (events.isEmpty()) return@Button
                        busy = true
                        searched = false
                        scope.launch {
                            val found = withContext(Dispatchers.Default) {
                                BtrEngine.scanEventsTwoStage(
                                    settings, recordedInstant, zone,
                                    snapshotPlace(result), events,
                                    { instant ->
                                        runCatching {
                                            ChartEngine.calculate(
                                                context,
                                                BirthInput(result.input.name, LocalDateTime.ofInstant(instant, zone), zone, result.input.latitudeDeg, result.input.longitudeDeg),
                                                settings
                                            )
                                        }.getOrNull()
                                    },
                                    windowMinutes,
                                    siderealLonAt = { graha, instant ->
                                        transitLonAt(context, graha, instant, settings)
                                    }
                                )
                            }
                            eventCandidates = found
                            busy = false
                            searched = true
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

        if (searched) {
            if (eventCandidates.isEmpty()) {
                Text(stringResource(R.string.btr_no_result))
            }
            eventCandidates.forEachIndexed { idx, cand ->
                val maxScore = BtrEngine.maxScoreFor(cand.perEvent.map { it.event }).toDouble()
                val confidence = if (maxScore > 0.0) {
                    kotlin.math.round(cand.totalScore * 100.0 / maxScore).toInt()
                } else 0
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                windowTitle(cand.windowStart, cand.windowEnd, zone, tamil),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f)
                            )
                            // Passed events lead (owner 0.8.16): the list is
                            // ranked by how many events a window satisfies,
                            // so that count is printed before the score.
                            Text(
                                "${cand.passedCount}/${cand.eventCount} ✓ · $confidence%",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            "${if (tamil) "மதிப்பெண்" else "Score"} " +
                                "${BtrEngine.ptsText(cand.totalScore)}/${BtrEngine.ptsText(maxScore)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (cand.windowStart != cand.windowEnd) {
                            Text(
                                "${if (tamil) "நடுப்புள்ளி" else "Midpoint"}: ${formatDateTime(cand.midpoint, zone, tamil)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        cand.perEvent.forEach { m ->
                            val eventMax = if (m.event.negative) 2.0 else 10.0
                            val reason = if (tamil) m.reasonTa else m.reasonEn
                            Text(
                                buildString {
                                    append(if (m.matches) "✓ " else "✗ ")
                                    append(if (tamil) m.event.titleTa else m.event.titleEn)
                                    append(" (${m.event.date})")
                                    if (m.event.negative) {
                                        append(if (tamil) " [இல்லை - எதிர்மறை]" else " [No - negative]")
                                    }
                                    append(": ${BtrEngine.ptsText(m.score)}/${BtrEngine.ptsText(eventMax)} · ")
                                    append(if (tamil) m.noteTa else m.noteEn)
                                    if (!m.matches && reason.isNotBlank()) append(" · $reason")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                // A failed "✗" row is the one line the owner
                                // must read first (0.8.18): light coral,
                                // 8.7 : 1 on the dark card.
                                color = if (m.matches) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    warnCoral()
                                }
                            )
                        }
                        if (!readOnly) Button(onClick = { confirmApply = cand.midpoint }) {
                            Text(stringResource(R.string.btr_apply))
                        }
                        // Top candidate can be written straight to the saved profile (0.8.22).
                        if (idx == 0 && !readOnly) {
                            OutlinedButton(onClick = { saveRectified(cand.midpoint) }) {
                                Text(if (tamil) "சரிசெய்த நேரத்தை சேமி" else "Save Rectified Time")
                            }
                        }
                    }
                }
            }
        }

        // ---------- Manual fine-tune (kept below, owner 0.8.0) ----------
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
                        "${Graha.MOON.name(tamil)} ${lv.signLord.name(tamil)}/${lv.starLord.name(tamil)}/${lv.subLord.name(tamil)}/${lv.subSubLord.name(tamil)}/${lv.subSubSubLord.name(tamil)}",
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
                if (!readOnly) Button(
                    onClick = { confirmApply = inspectInstant },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.btr_apply)) }
            }
        }
    }

    val dlgApplyText = stringResource(R.string.btr_apply)
    val dlgConfirmText = stringResource(R.string.btr_apply_confirm)
    val dlgCancelText = stringResource(R.string.cancel)

    // Material3 date picker for the event rows (owner 0.8.3).
    pickerRequest?.let { initial ->
        MaterialDatePickerDialog(initial) { picked ->
            pickerCallback?.invoke(picked)
        }
    }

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

private fun windowTitle(start: Instant, end: Instant, zone: ZoneId, tamil: Boolean): String {
    // Single compact line for an instant window; the merged span
    // (with the end date too when it crosses midnight) otherwise.
    // The card adds the midpoint line only for widened windows.
    if (start == end) return formatDateTime(start, zone, tamil)
    val sameDay = start.atZone(zone).toLocalDate() == end.atZone(zone).toLocalDate()
    return if (sameDay) {
        "${formatDateTime(start, zone, tamil)} – ${formatTimeOnly(end, zone, tamil)}"
    } else {
        "${formatDateTime(start, zone, tamil)} – ${formatDateTime(end, zone, tamil)}"
    }
}

private fun snapshotPlace(result: ChartResult): Place =
    Place(
        nameEn = result.input.name.ifBlank { "Birth place" },
        nameTa = result.input.name.ifBlank { "பிறப்பிடம்" },
        lat = result.input.latitudeDeg,
        lon = result.input.longitudeDeg,
        zoneId = result.input.zoneId.id
    )
