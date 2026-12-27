package com.universalrp.rpastrology.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.Ayanamsa
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.SwissEphBridge
import com.universalrp.rpastrology.kp.BrainAnswer
import com.universalrp.rpastrology.kp.BrainPromise
import com.universalrp.rpastrology.kp.BrainQuestion
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.KpBrainEngine
import com.universalrp.rpastrology.kp.ShadbalaEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Swiss-Ephemeris sidereal longitude for the Brain's transit layer. */
private fun transitLonAt(context: Context, graha: Graha, instant: Instant, settings: AstrologySettings): Double? =
    runCatching {
        SwissEphBridge.ensureEphemerisFiles(context)
        val jd = AstroMath.juldayUt(LocalDateTime.ofInstant(instant, ZoneOffset.UTC), ZoneOffset.UTC)
        val pid = when (graha) {
            Graha.SUN -> SwissEphBridge.SE_SUN
            Graha.MOON -> SwissEphBridge.SE_MOON
            Graha.MARS -> SwissEphBridge.SE_MARS
            Graha.MERCURY -> SwissEphBridge.SE_MERCURY
            Graha.JUPITER -> SwissEphBridge.SE_JUPITER
            Graha.VENUS -> SwissEphBridge.SE_VENUS
            Graha.SATURN -> SwissEphBridge.SE_SATURN
            Graha.RAHU -> if (settings.trueNode) SwissEphBridge.SE_TRUE_NODE else SwissEphBridge.SE_MEAN_NODE
            Graha.KETU -> return@runCatching AstroMath.normalize360(
                transitLonAt(context, Graha.RAHU, instant, settings)!! + 180.0
            )
            else -> SwissEphBridge.SE_SUN
        }
        val tropical = SwissEphBridge.calcUt(jd, pid, SwissEphBridge.FLAGS_TRUEPOS_SPEED)[0]
        AstroMath.normalize360(tropical - Ayanamsa.degFor(settings.ayanamsa, jd))
    }.getOrNull()

private fun shareBrainAnswer(context: Context, tamil: Boolean, ans: BrainAnswer) {
    val fmt = DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH)
    val text = buildString {
        append(if (tamil) ans.question.titleTa else ans.question.titleEn)
        append("\n")
        append(if (tamil) ans.promise.ta else ans.promise.en)
        append(" · ")
        append(ans.confidence)
        append("%\n\n")
        append(if (tamil) ans.explanationTa else ans.explanationEn)
        append("\n\n")
        (if (tamil) ans.proofTa else ans.proofEn).forEach { append(it); append("\n") }
        if (ans.windows.isNotEmpty()) {
            append("\n")
            ans.windows.forEach { w ->
                append("${w.start.format(fmt)} – ${w.end.format(fmt)} · ")
                append(listOf(w.dasha, w.bhukti, w.antara, w.sookshma).joinToString("-") { it.name(tamil) })
                append("\n")
            }
        }
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, if (tamil) "KP அறிஞர்" else "KP Brain")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val started = safeStartActivity(context, Intent.createChooser(send, if (tamil) "பகிர்" else "Share Answer"))
    if (!started) {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("KP Brain", text))
        }
    }
}

/**
 * KP அறிஞர் / KP Brain (owner 0.8.0): offline deterministic KP
 * expert Q&A — 35 structured questions in 7 categories, tap or
 * type bilingual keywords, 5-layer reasoning answer card.
 */
@Composable
fun KpBrainScreen(
    result: ChartResult,
    tamil: Boolean,
    settings: AstrologySettings,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val zone = result.input.zoneId
    val today = remember(zone) { LocalDate.now(zone) }

    var category by remember { mutableStateOf(-1) }
    var query by remember { mutableStateOf("") }
    var queryError by remember { mutableStateOf<String?>(null) }
    var answer by remember { mutableStateOf<BrainAnswer?>(null) }
    var computing by remember { mutableStateOf(false) }

    val times = rememberSunTimes(result)
    val shadbalaTotals: Map<Graha, Double>? = remember(result, times) {
        if (times == null) {
            null
        } else {
            val weekdayAtSunrise = times.sunrise?.atZone(zone)?.dayOfWeek
                ?: result.input.localDateTime.dayOfWeek
            runCatching {
                ShadbalaEngine.compute(
                    result,
                    result.input.localDateTime.atZone(zone).toInstant(),
                    times.prevSunset, times.sunrise, times.sunset, times.nextSunrise,
                    weekdayAtSunrise
                ).associate { it.graha to it.total }
            }.getOrNull()
        }
    }

    fun ask(question: BrainQuestion) {
        computing = true
        answer = null
        scope.launch {
            val ans = withContext(Dispatchers.Default) {
                runCatching {
                    KpBrainEngine.answer(
                        chart = result,
                        question = question,
                        settings = settings,
                        today = today,
                        siderealLonAt = { g, inst -> transitLonAt(context, g, inst, settings) },
                        shadbalaTotals = shadbalaTotals
                    )
                }.getOrNull()
            }
            answer = ans
            computing = false
        }
    }

    Column(
        modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            if (tamil) "🧠 KP அறிஞர்" else "🧠 KP Brain",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            if (tamil) "முழுமையும் ஆஃப்லைனில் — தேர்வு செய்யவும் அல்லது கேள்வி தட்டச்சு செய்யவும். ஒவ்வொரு பதிலும் ஜாதகத்திலிருந்தே கணக்கிடப்பட்ட 5-நிலை KP நியாயத்துடன் வரும்."
            else "Fully offline — tap a question or type yours in Tamil/English. Every answer is computed from this chart with the 5-layer KP reasoning.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Category chips: All + 7 = 8
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = category == -1,
                onClick = { category = -1 },
                label = { Text(if (tamil) "அனைத்தும்" else "All", style = MaterialTheme.typography.labelSmall) }
            )
            KpBrainEngine.CATEGORIES.forEachIndexed { idx, pair ->
                FilterChip(
                    selected = category == idx,
                    onClick = { category = idx },
                    label = { Text(if (tamil) pair.second else pair.first, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        // Free-text question
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it; queryError = null },
                label = {
                    Text(if (tamil) "கேள்வி கேட்கவும்… (தமிழ் / English)" else "Ask a question… (Tamil / English)")
                },
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium
            )
            Button(
                onClick = {
                    val matched = KpBrainEngine.matchQuestion(query)
                    if (matched == null) {
                        queryError = if (tamil)
                            "அந்தக் கேள்வியைப் புரிந்துகொள்ள முடியவில்லை — கீழே ஒரு தலைப்பைத் தேர்வு செய்யவும்."
                        else "Could not match that question — pick a topic below."
                    } else {
                        queryError = null
                        category = matched.category
                        ask(matched)
                    }
                },
                enabled = !computing
            ) { Text(if (tamil) "கேள்" else "Ask") }
        }
        queryError?.let { msg ->
            Text(msg, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
        }

        // Structured questions
        val visible = KpBrainEngine.QUESTIONS.filter { category == -1 || it.category == category }
        visible.forEach { question ->
            OutlinedButton(
                onClick = { ask(question) },
                enabled = !computing,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (tamil) question.titleTa else question.titleEn,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2
                )
            }
        }

        if (computing) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator()
                Text(
                    if (tamil) "KP கணக்கீடு நடக்கிறது…" else "Running KP reasoning…",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        answer?.let { ans ->
            val badgeColor = when (ans.promise) {
                BrainPromise.STRONG -> Color(0xFF2E7D32)
                BrainPromise.MODERATE -> Color(0xFF1565C0)
                BrainPromise.MIXED -> Color(0xFFEF6C00)
                BrainPromise.WEAK -> Color(0xFFC62828)
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (tamil) ans.question.titleTa else ans.question.titleEn,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            Modifier
                                .background(badgeColor, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                if (tamil) ans.promise.ta else ans.promise.en,
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            "${ans.confidence}%",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    // Exact KP Proof
                    Text(
                        if (tamil) "துல்லிய KP நிரூபணம்" else "Exact KP Proof",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    (if (tamil) ans.proofTa else ans.proofEn).forEach { line ->
                        Text(line, style = MaterialTheme.typography.bodySmall)
                    }
                    // Explanation
                    Text(
                        if (tamil) ans.explanationTa else ans.explanationEn,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    // Windows
                    Text(
                        if (tamil) "சிறந்த காலங்கள்" else "Best Timing Windows",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (ans.windows.isEmpty()) {
                        Text(
                            if (tamil) "சாதகமான காலம் கிடைக்கவில்லை."
                            else "No favorable window found in the scanned period.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        val fmt = DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH)
                        ans.windows.forEach { w ->
                            Text(
                                "${w.start.format(fmt)} – ${w.end.format(fmt)} · " +
                                    listOf(w.dasha, w.bhukti, w.antara, w.sookshma)
                                        .joinToString("-") { it.name(tamil) } +
                                    " · ${w.score}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    // Strength + transit
                    Text(
                        if (tamil) "வலிமைச் சரிபார்ப்பு" else "Strength Check",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (tamil) ans.strengthTa else ans.strengthEn,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        if (tamil) "கோச்சார உறுதிப்படுத்தல்" else "Transit Confirmation",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (tamil) ans.transitTa else ans.transitEn,
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(
                        onClick = { shareBrainAnswer(context, tamil, ans) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (tamil) "பகிர்" else "Share Answer", fontSize = 13.sp) }
                }
            }
        }
    }
}
