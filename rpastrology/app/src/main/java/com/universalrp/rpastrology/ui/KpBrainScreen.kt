package com.universalrp.rpastrology.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.kp.BrainPromise
import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.Ayanamsa
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.SwissEphBridge
import com.universalrp.rpastrology.kp.BrainAnswer
import com.universalrp.rpastrology.kp.BrainQuestion
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.KpBrainEngine
import com.universalrp.rpastrology.kp.KpBrainNarrator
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
internal fun transitLonAt(context: Context, graha: Graha, instant: Instant, settings: AstrologySettings): Double? =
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

private fun monthYearFormatter(tamil: Boolean): DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM yyyy", if (tamil) Locale("ta") else Locale.ENGLISH)

/** "13–28 Dec 2027" within one month, else "Dec 2027 – Jan 2028". */
internal fun keyDateRange(start: LocalDate, end: LocalDate, tamil: Boolean): String {
    if (start.year == end.year && start.month == end.month) {
        return "${start.dayOfMonth}–${end.dayOfMonth} ${start.format(monthYearFormatter(tamil))}"
    }
    val fmt = monthYearFormatter(tamil)
    return "${start.format(fmt)} – ${end.format(fmt)}"
}

private fun fullDateFormatter(tamil: Boolean): DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd-MMM-yyyy", if (tamil) Locale("ta") else Locale.ENGLISH)

/** Shares the CLEAR answer + key dates only (owner 0.8.1). */
private fun shareBrainAnswer(context: Context, tamil: Boolean, ans: BrainAnswer) {
    val text = buildString {
        append(if (tamil) ans.question.titleTa else ans.question.titleEn)
        append("\n")
        append(if (tamil) ans.clearVerdictTa else ans.clearVerdictEn)
        append("\n\n")
        append(if (tamil) ans.plainTa else ans.plainEn)
        if (ans.windows.isNotEmpty()) {
            append("\n\n")
            append(
                when {
                    ans.question.isRiskQuestion && tamil -> "கவனமாக இருக்க வேண்டிய காலங்கள்:"
                    ans.question.isRiskQuestion -> "Caution Periods:"
                    tamil -> "சிறந்த காலங்கள்:"
                    else -> "Best Periods:"
                }
            )
            append("\n")
            ans.windows.forEach { w ->
                append("• ${keyDateRange(w.start, w.end, tamil)}\n")
            }
        }
        // 5-Gate Convergence (owner 0.8.15): agreement, never certainty.
        if (ans.convergenceSummaryEn.isNotBlank()) {
            append("\n\n")
            append(
                if (tamil) {
                    "${ans.convergenceGatesPassed}/5 கணிப்புகள் ஒத்துப்போகின்றன"
                } else {
                    "${ans.convergenceGatesPassed}/5 Systems Agree"
                }
            )
            append("\n")
            append(if (tamil) ans.convergenceSummaryTa else ans.convergenceSummaryEn)
            val note = (if (tamil) ans.confidenceNoteTa else ans.confidenceNoteEn).trim()
            if (note.isNotBlank()) {
                append("\n🔻 $note")
            }
            (if (tamil) ans.boundaryWarningsTa else ans.boundaryWarningsEn).forEach { warning ->
                append("\n⚠ $warning")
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
 * Legibility of the verdict pills (owner 0.8.18).
 *
 * The fills (#2E7D32 / #EF6C00 / #C62828) are intentionally saturated, but the
 * TEXT printed on them used to be white in every state — 3.1 : 1 on amber, and
 * the amber/red/green values were also reused directly as text on a 10-13 %
 * tint of themselves, i.e. dark-on-dark in the dark theme (2.6-2.9 : 1).
 *
 *  * on a solid fill: white on green (5.1 : 1) and red (5.6 : 1); navy on
 *    amber (4.6 : 1);
 *  * as text on a tinted card: the light coral / warm amber / mint tokens,
 *    which stay >= 7.8 : 1 on both the dark card and the light cream one.
 */

/** 0 = agree/green, 1 = caution/amber, 2 = disagreement/red. */
private fun gateLevel(gates: Int): Int = when {
    gates >= 4 -> 0
    gates == 3 -> 1
    else -> 2
}

/** Fill colour of a verdict pill or bar (unchanged saturated palette). */
private fun verdictFill(level: Int): Color = when (level) {
    0 -> Color(0xFF2E7D32)
    1 -> Color(0xFFEF6C00)
    else -> Color(0xFFC62828)
}

/** Text colour on top of [verdictFill]. */
private fun onVerdictFill(level: Int): Color =
    if (level == 1) ON_AMBER_FILL else Color.White

/** Text colour for verdict-coloured copy on a tinted card. */
@Composable
private fun verdictText(level: Int): Color = when (level) {
    0 -> warnGreen()
    1 -> warnAmber()
    else -> warnCoral()
}

/**
 * 5-Gate Convergence badge (owner 0.8.15).
 *
 * Prints how many independent systems agree ("4/5 Systems Agree" /
 * "4/5 கணிப்புகள் ஒத்துப்போகின்றன"), the one-line gate breakdown, and any
 * birth-time boundary warning from Gate 5. The wording is agreement —
 * the app never claims certainty (see [WisdomDisclaimerDialog]).
 */
@Composable
private fun FiveGateConvergenceBadge(
    gatesPassed: Int,
    summaryEn: String,
    summaryTa: String,
    warningsEn: List<String>,
    warningsTa: List<String>,
    tamil: Boolean
) {
    val gates = gatesPassed.coerceIn(0, 5)
    val summary = if (tamil) summaryTa else summaryEn
    if (summary.isBlank()) return
    val level = gateLevel(gates)
    val badgeColor = verdictFill(level)
    val warnings = if (tamil) warningsTa else warningsEn
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(badgeColor.copy(alpha = 0.10f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(badgeColor)
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                if (tamil) {
                    "$gates/5 கணிப்புகள் ஒத்துப்போகின்றன"
                } else {
                    "$gates/5 Systems Agree"
                },
                color = onVerdictFill(level),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            summary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // Warnings sit on a 10 % tint of the badge fill, so they can never
        // use the fill itself (owner 0.8.18): full agreement keeps the warm
        // amber, any disagreement uses the light coral.
        val warningColor = if (level == 0) warnAmber() else warnCoral()
        warnings.forEach { warning ->
            Text(
                "⚠ $warning",
                style = MaterialTheme.typography.bodySmall,
                color = warningColor
            )
        }
    }
}

/**
 * KP அறிஞர் / KP Brain (owner 0.8.1 UI): search + category chips on
 * top, the colored CLEAR-ANSWER hero card immediately below (auto-
 * scrolled into view), collapsible KP proof details under it, then
 * the question list. Fully offline.
 */
@Composable
fun KpBrainScreen(
    result: ChartResult,
    tamil: Boolean,
    settings: AstrologySettings,
    modifier: Modifier = Modifier,
    scrollState: ScrollState? = null,
    /** Auto-ask this question once (owner 0.8.8: Today deep link). */
    initialQuestionId: String? = null,
    onInitialConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val zone = result.input.zoneId
    val today = remember(zone) { LocalDate.now(zone) }

    var category by remember { mutableStateOf(-1) }
    // Quick keyword search over the 57 questions, English and Tamil (owner 0.8.19).
    var query by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<BrainAnswer?>(null) }
    var computing by remember { mutableStateOf(false) }
    var proofExpanded by remember { mutableStateOf(false) }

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

    // Auto-scroll the answer (near the top) into view.
    LaunchedEffect(answer) {
        if (answer != null) {
            scrollState?.let { st -> scope.launch { runCatching { st.animateScrollTo(0) } } }
        }
    }

    fun ask(question: BrainQuestion, requestedYear: Int? = null) {
        computing = true
        answer = null
        proofExpanded = false
        scope.launch {
            val ans = withContext(Dispatchers.Default) {
                runCatching {
                    KpBrainEngine.answer(
                        chart = result,
                        question = question,
                        settings = settings,
                        today = today,
                        siderealLonAt = { g, inst -> transitLonAt(context, g, inst, settings) },
                        shadbalaTotals = shadbalaTotals,
                        requestedYear = requestedYear,
                        now = java.time.Instant.now()
                    )
                }.getOrNull()
            }
            answer = ans
            computing = false
        }
    }

    // Deep link (owner 0.8.8): auto-ask e.g. Today's Full Prediction.
    LaunchedEffect(initialQuestionId) {
        if (!initialQuestionId.isNullOrBlank()) {
            KpBrainEngine.QUESTIONS.firstOrNull { it.id == initialQuestionId }?.let { ask(it) }
            onInitialConsumed()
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
            if (tamil) "முழுமையும் ஆஃப்லைனில் – கீழே உள்ள கேள்விகளில் ஒன்றைத் தேர்ந்தெடுக்கவும்."
            else "100% offline – select any question below for an instant KP answer.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Quick search bar (owner 0.8.19): filters the question list below.
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = {
                Text(
                    if (tamil) "கேள்வி தேடுக (English / தமிழ்)"
                    else "Search questions (English / தமிழ்)",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        )

        // Category chips: All + 10 = 11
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

        // ---------- CLEAR ANSWER hero (first, directly under search) ----------
        answer?.let { ans ->
            // Clear-answer levels already are 0 (clear) / 1 (mixed) / 2 (unclear).
            val level = ans.clearLevel.coerceIn(0, 2)
            // Owner 0.8.21: a denial is shown as a neutral slate badge, not
            // an alarm red, because it describes timing, not a verdict on the person.
            val verdictColor = if (ans.promise == BrainPromise.WEAK) {
                Color(0xFF546E7A)
            } else {
                verdictFill(level)
            }
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = verdictColor.copy(alpha = 0.13f))
            ) {
                Row(Modifier.height(IntrinsicSize.Max)) {
                    Box(
                        Modifier
                            .width(6.dp)
                            .fillMaxHeight()
                            .background(verdictColor)
                    )
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (tamil) "தெளிவான பதில்" else "Clear Answer",
                            style = MaterialTheme.typography.labelMedium,
                            // On a 13 % tint of itself the fill colour is
                            // 2.6 : 1 (owner 0.8.18) — use the token instead.
                            color = verdictText(level),
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (tamil) ans.question.titleTa else ans.question.titleEn,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Pill may shrink (never push the % text
                            // into vertical wrapping, owner 0.8.5).
                            Box(
                                Modifier
                                    .weight(1f, fill = false)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(verdictColor)
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    if (tamil) ans.clearVerdictTa else ans.clearVerdictEn,
                                    color = onVerdictFill(level),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                "${ans.confidence}%",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        // Why the % was discounted by the 5-Gate layer
                        // (owner 0.8.16): a capped figure is never silent.
                        val confidenceNote =
                            (if (tamil) ans.confidenceNoteTa else ans.confidenceNoteEn).trim()
                        if (confidenceNote.isNotBlank()) {
                            Text(
                                "🔻 $confidenceNote",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            if (tamil) ans.plainTa else ans.plainEn,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        // Dynamic narrator lines (owner 0.8.4): ruling
                        // planets, current-period support, specialist
                        // bullets and one practical guidance line.
                        (if (tamil) ans.narratorTa else ans.narratorEn).forEach { line ->
                            Text(
                                "• $line",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        // 5-Gate Convergence badge (owner 0.8.15): how many
                        // independent systems agree, plus any birth-time
                        // boundary warning. Never a certainty claim.
                        FiveGateConvergenceBadge(
                            gatesPassed = ans.convergenceGatesPassed,
                            summaryEn = ans.convergenceSummaryEn,
                            summaryTa = ans.convergenceSummaryTa,
                            warningsEn = ans.boundaryWarningsEn,
                            warningsTa = ans.boundaryWarningsTa,
                            tamil = tamil
                        )
                        // Segmented next-12-months forecast (0.8.4).
                        val forecastLines = if (tamil) ans.forecastTa else ans.forecastEn
                        if (forecastLines.isNotEmpty()) {
                            Text(
                                if (tamil) "அடுத்த 12 மாதக் கணிப்பு" else "Next 12 Months",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            forecastLines.forEach { line ->
                                Text(
                                    "• $line",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        // Key dates box — near-term (24m) + peak (10y)
                        // groups (owner 0.8.4). The transit question
                        // shows today's status instead of far dates.
                        if (!(ans.question.special == "transit" && ans.windows.isEmpty()) && ans.question.special != "todayForecast") {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                when {
                                    ans.question.isRiskQuestion && tamil -> "கவனமாக இருக்க வேண்டிய காலங்கள்"
                                    ans.question.isRiskQuestion -> "Caution Periods"
                                    tamil -> "சிறந்த காலங்கள்"
                                    else -> "Best Periods"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            if (ans.windows.isEmpty()) {
                                Text(
                                    when {
                                        ans.question.isRiskQuestion && tamil -> "அடுத்த 10 ஆண்டுகளில் வலுவான எச்சரிக்கைக் காலம் இல்லை."
                                        ans.question.isRiskQuestion -> "No strong caution window in the next 10 years."
                                        tamil -> "அடுத்த 10 ஆண்டுகளில் தெளிவான சாதகமான காலம் கிடைக்கவில்லை."
                                        else -> "No clear favorable window in the next 10 years."
                                    },
                                    style = MaterialTheme.typography.bodySmall
                                )
                            } else {
                                val nearWins = ans.windows.filter { it.kind == "near" }
                                val peakWins = ans.windows.filter { it.kind == "peak" }
                                val otherWins = ans.windows.filter { it.kind != "near" && it.kind != "peak" }
                                @Composable
                                fun windowRows(list: List<com.universalrp.rpastrology.kp.BrainWindow>) {
                                    list.forEach { w ->
                                        Text(
                                            "• ${keyDateRange(w.start, w.end, tamil)}",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                                if (nearWins.isEmpty() && peakWins.isEmpty()) {
                                    windowRows(otherWins)
                                } else {
                                    if (nearWins.isNotEmpty()) {
                                        Text(
                                            when {
                                                ans.question.isRiskQuestion && tamil -> "அருகிலுள்ள கவனக் காலம்"
                                                ans.question.isRiskQuestion -> "Near-Term Caution Window"
                                                tamil -> "அருகிலுள்ள சாதக காலம்"
                                                else -> "Near-Term Window"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        windowRows(nearWins)
                                    }
                                    if (peakWins.isNotEmpty()) {
                                        Text(
                                            when {
                                                ans.question.isRiskQuestion && tamil -> "உச்ச கவனக் காலங்கள்"
                                                ans.question.isRiskQuestion -> "Peak Caution Windows"
                                                tamil -> "உச்ச சாதக காலம்"
                                                else -> "Peak Windows"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        windowRows(peakWins)
                                    }
                                    if (otherWins.isNotEmpty()) windowRows(otherWins)
                                }
                            }
                        }
                        }
                    }
                }
            }

            // ---------- Collapsible technical proof ----------
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { proofExpanded = !proofExpanded }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (proofExpanded) {
                        if (tamil) "▲ விவரத்தை மூடு" else "▲ Hide KP Proof"
                    } else if (tamil) {
                        "▼ விவரம் காண்க"
                    } else {
                        "▼ Show KP Proof"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (proofExpanded) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (tamil) "ஜோதிட விவரம் (KP ஆதாரம்)" else "Astrological Proof (KP Details)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (tamil) "துல்லிய KP நிரூபணம்" else "Exact KP Proof",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        (if (tamil) ans.proofTa else ans.proofEn).forEach { line ->
                            Text(line, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            if (tamil) ans.explanationTa else ans.explanationEn,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (ans.question.special != "todayForecast") {
                        Text(
                            if (tamil) "காலச் சாளரங்கள் (தசா–புக்தி–அந்தரம்)" else "Timing Windows (Dasha–Bhukti–Antara)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        }
                        if (ans.question.special != "todayForecast" && ans.windows.isEmpty()) {
                            Text(
                                when {
                                    ans.question.isRiskQuestion && tamil -> "வலுவான எச்சரிக்கைக் காலம் இல்லை."
                                    ans.question.isRiskQuestion -> "No high-caution periods found."
                                    tamil -> "சாதகமான காலம் கிடைக்கவில்லை."
                                    else -> "No favorable window found in the scanned period."
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else if (ans.question.special != "todayForecast") {
                            val fmt = fullDateFormatter(tamil)
                            ans.windows.forEach { w ->
                                Text(
                                    "${w.start.format(fmt)} – ${w.end.format(fmt)} · " +
                                        listOf(w.dasha, w.bhukti, w.antara)
                                            .joinToString("-") { it.name(tamil) } +
                                        " · ${w.score}" +
                                        (when (w.kind) {
                                            "near" -> if (tamil) " · அருகில்" else " · Near"
                                            "peak" -> if (tamil) " · உச்சம்" else " · Peak"
                                            else -> ""
                                        }),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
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
                    }
                }
            }

            OutlinedButton(
                onClick = { shareBrainAnswer(context, tamil, ans) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (tamil) "பகிர்" else "Share Answer", fontSize = 13.sp) }
        }

        // ---------- Structured questions (below the answer) ----------
        val visible = KpBrainEngine.searchQuestions(query, category)
        if (visible.isEmpty()) {
            Text(
                if (tamil) "பொருந்தும் கேள்வி இல்லை." else "No matching question.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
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
    }
}
