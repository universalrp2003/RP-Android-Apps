package com.universalrp.rpastrology.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.universalrp.rpastrology.R
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.Ayanamsa
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.SwissEphBridge
import com.universalrp.rpastrology.kp.AiPromptExporter
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.KpSignificatorEngine
import com.universalrp.rpastrology.kp.Nakshatra
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.Vimshottari
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SNAP_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH)

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun shareText(context: Context, subject: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    safeStartActivity(context, Intent.createChooser(intent, subject))
}

private fun sharePdf(context: Context, subject: String, pdf: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdf)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, subject)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    safeStartActivity(context, Intent.createChooser(intent, subject))
}

/**
 * "Ask AI" sheet (owner 0.7.0): builds the offline KP dossier with
 * AiPromptExporter, previews it, and offers Copy / Share Text /
 * Share PDF + Copy Question. Nothing leaves the device via the app.
 */
@Composable
fun AskAiSheet(
    result: ChartResult,
    tamil: Boolean,
    settings: AstrologySettings,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var presetKey by remember { mutableStateOf<String?>(null) }
    var customQuestion by remember { mutableStateOf("") }
    var dossier by remember { mutableStateOf("") }
    var busyPdf by remember { mutableStateOf(false) }

    fun rebuild() {
        val preset = AiPromptExporter.PRESET_QUESTIONS.firstOrNull { it.first == presetKey }?.second
        dossier = AiPromptExporter.build(result, settings, tamil, customQuestion, preset)
    }
    LaunchedEffect(result, settings, tamil, presetKey) {
        withContext(Dispatchers.Default) { runCatching { rebuild() } }
    }

    // Hoisted above the Dialog (owner 0.7.4): Dialog windows do not
    // inherit the activity's localized context, so stringResource
    // inside would fall back to the system language (English).
    val askTitle = stringResource(R.string.ask_ai_title)
    val askSubtitle = stringResource(R.string.ask_ai_subtitle)
    val askQuestionHint = stringResource(R.string.ask_ai_question_hint)
    val askPreview = stringResource(R.string.ask_ai_preview)
    val askCopyFull = stringResource(R.string.ask_ai_copy_full)
    val askShareText = stringResource(R.string.ask_ai_share_text)
    val askSharePdf = stringResource(R.string.ask_ai_share_pdf)
    val cancelText = stringResource(R.string.cancel)

    // Full-screen dialog (owner 0.7.3): scrolling the content must
    // never swipe the panel away like a bottom sheet did on device.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Text(
                    askTitle,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onDismiss) { Text("✕") }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            Text(askSubtitle, style = MaterialTheme.typography.bodySmall)

            AiPromptExporter.PRESET_QUESTIONS.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { (key, titles) ->
                        FilterChip(
                            selected = presetKey == key,
                            onClick = { presetKey = if (presetKey == key) null else key },
                            label = {
                                Text(
                                    if (tamil) titles.second else titles.first,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = customQuestion,
                onValueChange = { customQuestion = it },
                label = { Text(askQuestionHint) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2
            )
            OutlinedButton(onClick = { rebuild() }, modifier = Modifier.fillMaxWidth()) {
                Text(askPreview)
            }

            Card(Modifier.fillMaxWidth()) {
                Text(
                    dossier.ifEmpty { "…" },
                    Modifier.padding(12.dp).heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                    style = MaterialTheme.typography.labelSmall
                )
            }

            Button(
                onClick = {
                    copyToClipboard(context, context.getString(R.string.ask_ai_subject), dossier)
                    Toast.makeText(context, context.getString(R.string.ask_ai_copied), Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(askCopyFull) }

            OutlinedButton(
                onClick = { shareText(context, context.getString(R.string.ask_ai_subject), dossier) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(askShareText) }

            OutlinedButton(
                onClick = {
                    val question = customQuestion.trim().ifEmpty {
                        AiPromptExporter.PRESET_QUESTIONS.firstOrNull { it.first == presetKey }
                            ?.second?.let { if (tamil) it.second else it.first } ?: ""
                    }
                    if (question.isNotEmpty()) {
                        copyToClipboard(context, context.getString(R.string.ask_ai_subject), question)
                    }
                    busyPdf = true
                    scope.launch {
                        val file = withContext(Dispatchers.IO) {
                            createAllPagesPdf(context, result.input, result, tamil, -1, -1, false, settings, java.time.Instant.now())
                        }
                        busyPdf = false
                        sharePdf(context, context.getString(R.string.ask_ai_subject), file)
                    }
                },
                enabled = !busyPdf,
                modifier = Modifier.fillMaxWidth()
            ) { Text(askSharePdf) }

            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(cancelText)
            }
            }
        }
    }
}

private data class SnapshotData(
    val chainLords: List<Graha>,
    val chainTextEn: String,
    val chainTextTa: String,
    val signifiedByLord: Map<Graha, Set<Int>>,
    val slowTransitHouses: Map<Graha, Int>,
    val convergence: Set<Int>
)

/**
 * Date Snapshot / Time-Machine sheet (owner 0.7.0 upgrade A): DBAS
 * lords + signified houses on a chosen date, exact slow-planet
 * transits vs natal cusps, and their KP convergence.
 */
@Composable
fun DateSnapshotSheet(
    result: ChartResult,
    tamil: Boolean,
    settings: AstrologySettings,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var dateText by remember {
        mutableStateOf(
            com.universalrp.rpastrology.kp.SlashDate.format(LocalDate.now(result.input.zoneId))
        )
    }
    var data by remember { mutableStateOf<SnapshotData?>(null) }
    var computedFor by remember { mutableStateOf("") }

    fun compute() {
        val date = com.universalrp.rpastrology.kp.SlashDate.parse(dateText) ?: return
        val zone: ZoneId = result.input.zoneId
        val instant = date.atStartOfDay(zone).toInstant()
        val birth = result.input.localDateTime.atZone(zone).toInstant()
        runCatching {
            SwissEphBridge.ensureEphemerisFiles(context)
            val chain = Vimshottari.runningChain(
                birth, result.moon.siderealLon, instant, levels = 3, yearDays = settings.yearDays
            )
            val sigByPlanet = HashMap<Graha, MutableSet<Int>>()
            for (hs in KpSignificatorEngine.houseSignificators(result)) {
                for (g in hs.levelA + hs.levelB + hs.levelC + hs.levelD) {
                    sigByPlanet.getOrPut(g) { mutableSetOf() }.add(hs.house)
                }
            }
            val jd = instant.epochSecond / 86400.0 + 2440587.5
            val aya = Ayanamsa.degFor(settings.ayanamsa, jd)
            val slowIds = listOf(
                Graha.JUPITER to SwissEphBridge.SE_JUPITER,
                Graha.SATURN to SwissEphBridge.SE_SATURN,
                Graha.RAHU to SwissEphBridge.SE_MEAN_NODE
            )
            val slowHouses = HashMap<Graha, Int>()
            for ((graha, id) in slowIds) {
                val trop = SwissEphBridge.calcUt(jd, id, 0) ?: continue
                val sid = ((trop[0] - aya) % 360.0 + 360.0) % 360.0
                slowHouses[graha] = KpSignificatorEngine.cuspHouseOf(result, sid)
                if (graha == Graha.RAHU) {
                    slowHouses[Graha.KETU] = KpSignificatorEngine.cuspHouseOf(result, (sid + 180.0) % 360.0)
                }
            }
            val dbasHouses = chain.flatMap { sigByPlanet[it.lord].orEmpty() }.toSet()
            val convergence = dbasHouses.intersect(slowHouses.values.toSet())
            data = SnapshotData(
                chainLords = chain.map { it.lord },
                chainTextEn = chain.joinToString(" – ") { it.lord.name(false) },
                chainTextTa = chain.joinToString(" – ") { it.lord.name(true) },
                signifiedByLord = chain.associate { it.lord to sigByPlanet[it.lord].orEmpty().toSet() },
                slowTransitHouses = slowHouses,
                convergence = convergence
            )
            computedFor = date.toString()
        }
    }

    LaunchedEffect(result, settings) { compute() }

    // Hoisted above the Dialog for the same locale reason as AskAiSheet.
    val snapTitle = stringResource(R.string.snapshot_title)
    val checkDateText = stringResource(R.string.check_any_date)
    val snapConvergenceText = stringResource(R.string.snapshot_convergence)
    val snapNoConvergenceText = stringResource(R.string.snapshot_no_convergence)
    val cancelText = stringResource(R.string.cancel)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Text(
                    snapTitle,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onDismiss) { Text("✕") }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                AutoSlashDateField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = if (tamil) "தேதி (dd/MM/yyyy)" else "Date (dd/MM/yyyy)",
                    tamil = tamil,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = { compute() }) { Text(checkDateText) }
            }
            val d = data
            if (d != null && computedFor == dateText) {
                Text(
                    if (tamil) d.chainTextTa else d.chainTextEn,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                d.signifiedByLord.forEach { (lord, houses) ->
                    Text(
                        "${lord.name(tamil)}: ${houses.sorted().joinToString(", ").ifEmpty { "–" }}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Text(
                    if (tamil) "மெதுவான கிரகங்கள் பெயர்ச்சி" else "Slow-planet transits",
                    style = MaterialTheme.typography.titleSmall
                )
                d.slowTransitHouses.forEach { (graha, house) ->
                    Text(
                        "${graha.name(tamil)} → ${if (tamil) "பாவம்" else "House"} $house",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            snapConvergenceText,
                            style = MaterialTheme.typography.titleSmall
                        )
                        if (d.convergence.isEmpty()) {
                            Text(snapNoConvergenceText)
                        } else {
                            Text(
                                d.convergence.sorted().joinToString(", "),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(cancelText)
            }
            }
        }
    }
}
