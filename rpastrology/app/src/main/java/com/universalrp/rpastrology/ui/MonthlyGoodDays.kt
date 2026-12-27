package com.universalrp.rpastrology.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.universalrp.rpastrology.R
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartProfile
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.ProfileStore
import com.universalrp.rpastrology.kp.CalendarMood
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.MonthlyGoodDaysEngine
import com.universalrp.rpastrology.kp.MuhurthamEngine
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.PanchangamEngine
import com.universalrp.rpastrology.kp.Place
import com.universalrp.rpastrology.kp.Tarabala
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class MonthDay(
    val date: LocalDate,
    val ctx: MuhurthamEngine.DayContext,
    val mood: CalendarMood,
    val tara: Tarabala?,
    val chandrashtamam: Boolean
)

/** Bilingual mood label: Red Avoid / Amber Neutral / Green Favorable. */
fun CalendarMood.label(tamil: Boolean): String = when (this) {
    CalendarMood.RED -> if (tamil) "தவிர்க்கவும்" else "Avoid"
    CalendarMood.AMBER -> if (tamil) "நடுநிலை" else "Neutral"
    CalendarMood.GREEN -> if (tamil) "சாதகம்" else "Favorable"
}

/**
 * Monthly Good-Day Calendar (owner 0.8.0): strict Red/Amber/Green
 * via MonthlyGoodDaysEngine (Chandrashtamam, bad Tara, bad/Rikta
 * Tithi = Red; Janma/Marana = Amber; good Tara = Green), with a
 * compact saved-chart selector defaulting to the current chart,
 * else the latest saved chart, else General Panchangam. Tap a day
 * for its Tithi, Nakshatra, Tara and best Hora/Gowri.
 */
@Composable
fun MonthlyGoodDaysSection(
    tamil: Boolean,
    settings: AstrologySettings,
    place: Place,
    native: ChartResult?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val zone = runCatching { ZoneId.of(place.zoneId) }.getOrDefault(ZoneId.of("Asia/Kolkata"))
    var month by remember { mutableStateOf(YearMonth.now(zone)) }
    var days by remember { mutableStateOf<List<MonthDay>>(emptyList()) }
    var selected by remember { mutableStateOf<MonthDay?>(null) }

    // Saved-chart selector: "current" = [native], "p:<id>" = saved
    // profile, "general" = General Panchangam (no natal Moon).
    // Default: current chart, else latest saved, else General.
    var savedProfiles by remember { mutableStateOf<List<ChartProfile>>(emptyList()) }
    var chartChoice by remember { mutableStateOf<String?>(null) }
    var effectiveNative by remember { mutableStateOf<ChartResult?>(native) }
    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching { ProfileStore(context.applicationContext).load() }.getOrDefault(emptyList())
        }
        // Deduplicate chips (owner 0.8.1): if the currently open
        // chart is also a saved profile (same name + birth
        // date-time), show it only once (the "current" chip).
        val currentKey = native?.let { n ->
            "${n.input.name.trim()}|${n.input.localDateTime}"
        }
        savedProfiles = loaded
            .distinctBy { "${it.name.trim()}|${it.dateIso}T${it.timeHms}" }
            .filter { prof ->
                currentKey == null ||
                    "${prof.name.trim()}|${prof.dateIso}T${prof.timeHms}" != currentKey
            }
    }
    LaunchedEffect(chartChoice, savedProfiles, native) {
        val choice = chartChoice ?: when {
            native != null -> "current"
            savedProfiles.isNotEmpty() -> "p:${savedProfiles.last().id}"
            else -> "general"
        }
        effectiveNative = when {
            choice == "current" -> native
            choice == "general" -> null
            choice.startsWith("p:") -> {
                val prof = savedProfiles.firstOrNull { "p:${it.id}" == choice }
                if (prof == null) null else withContext(Dispatchers.Default) {
                    runCatching {
                        ChartEngine.calculate(
                            context,
                            BirthInput(
                                name = prof.name,
                                localDateTime = LocalDateTime.parse("${prof.dateIso}T${prof.timeHms}"),
                                zoneId = runCatching { ZoneId.of(prof.zoneId) }.getOrDefault(zone),
                                latitudeDeg = prof.lat,
                                longitudeDeg = prof.lon
                            ),
                            settings
                        )
                    }.getOrNull()
                }
            }
            else -> native
        }
    }
    val activeChoice = chartChoice ?: when {
        native != null -> "current"
        savedProfiles.isNotEmpty() -> "p:${savedProfiles.last().id}"
        else -> "general"
    }

    LaunchedEffect(month, place, effectiveNative) {
        val nat = effectiveNative
        val computed = withContext(Dispatchers.Default) {
            val out = ArrayList<MonthDay>()
            val nativeStar = nat?.moon?.starIndex
            val nativeSign = nat?.moon?.signIndex
            for (d in 1..month.lengthOfMonth()) {
                val date = month.atDay(d)
                val ctx = MuhurthamEngine.sunTimes(context, date, place, zone, settings) ?: continue
                val tara = if (nativeStar != null) Tarabala.of(nativeStar, ctx.moonStar) else null
                val chand = if (nativeSign != null) MuhurthamEngine.isChandrashtamam(nativeSign, ctx.moonSign) else false
                val mood = MonthlyGoodDaysEngine.classify(
                    natalMoonSign = nativeSign,
                    natalMoonStar = nativeStar,
                    transitMoonSign = ctx.moonSign,
                    transitMoonStar = ctx.moonStar,
                    tithiIndex = ctx.tithiIndex,
                    yogaIndex = ctx.yogaIndex,
                    fallbackGood = ctx.gowri.good
                )
                out += MonthDay(date, ctx, mood, tara, chand)
            }
            out
        }
        days = computed
        selected = null
    }

    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { month = month.minusMonths(1); selected = null }) { Text("←") }
                Text(
                    month.format(DateTimeFormatter.ofPattern("MMMM yyyy", if (tamil) Locale("ta") else Locale.ENGLISH)),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = { month = month.plusMonths(1); selected = null }) { Text("→") }
            }
            // Compact saved-chart selector (owner 0.8.0)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (native != null) {
                    FilterChip(
                        selected = activeChoice == "current",
                        onClick = { chartChoice = "current" },
                        label = {
                            Text(
                                (native.input.name.ifBlank {
                                    if (tamil) "தற்போதைய ஜாதகம்" else "Current chart"
                                }),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    )
                }
                savedProfiles.forEach { prof ->
                    FilterChip(
                        selected = activeChoice == "p:${prof.id}",
                        onClick = { chartChoice = "p:${prof.id}" },
                        label = {
                            Text(
                                prof.name.ifBlank { prof.dateIso },
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    )
                }
                FilterChip(
                    selected = activeChoice == "general",
                    onClick = { chartChoice = "general" },
                    label = {
                        Text(
                            if (tamil) "பொது பஞ்சாங்கம்" else "General Panchangam",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                )
            }
            Text(
                stringResource(R.string.monthly_good_days_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // Legend with this month's counts
            val moodCounts = days.groupingBy { it.mood }.eachCount()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(CalendarMood.GREEN, CalendarMood.AMBER, CalendarMood.RED).forEach { m ->
                    Text(
                        "${m.label(tamil)}: ${moodCounts[m] ?: 0}",
                        style = MaterialTheme.typography.labelSmall,
                        color = when (m) {
                            CalendarMood.GREEN -> Color(0xFF2E7D32)
                            CalendarMood.AMBER -> Color(0xFFEF6C00)
                            CalendarMood.RED -> Color(0xFFC62828)
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            // Week header Su..Sa / ஞா தி செ பு வி வெ ச
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                (if (tamil) listOf("ஞா", "தி", "செ", "பு", "வி", "வெ", "ச")
                else listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa")).forEach { d ->
                    Text(d, style = MaterialTheme.typography.labelSmall, modifier = Modifier.size(36.dp))
                }
            }
            val firstDow = (month.atDay(1).dayOfWeek.value % 7) // Sunday=0
            val cells = ArrayList<MonthDay?>()
            repeat(firstDow) { cells += null }
            cells += days
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    week.forEach { day ->
                        if (day == null) {
                            Box(Modifier.size(36.dp))
                        } else {
                            val bg = when (day.mood) {
                                CalendarMood.GREEN -> Color(0xFF2E7D32)
                                CalendarMood.AMBER -> Color(0xFFEF6C00)
                                CalendarMood.RED -> Color(0xFFC62828)
                            }
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .background(bg)
                                    .clickable { selected = day },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    day.date.dayOfMonth.toString(),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
            selected?.let { day ->
                val ctx = day.ctx
                val horaNow = PanchangamEngine.horaLordAt(
                    ctx.sunrise, ctx.sunset,
                    ctx.nextSunrise ?: ctx.sunset.plusSeconds(12L * 3600L),
                    ctx.sunrise, ctx.weekdayAtSunrise
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        day.date.format(DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH)),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        day.mood.label(tamil),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = when (day.mood) {
                            CalendarMood.GREEN -> Color(0xFF2E7D32)
                            CalendarMood.AMBER -> Color(0xFFEF6C00)
                            CalendarMood.RED -> Color(0xFFC62828)
                        }
                    )
                    Text(
                        if (tamil) {
                            "திதி ${PanchangamEngine.tithiFullLabel(ctx.tithiIndex, true)} · " +
                                "${Names.star(ctx.moonStar, true)} · யோகம் ${PanchangamEngine.yogaName(ctx.yogaIndex, true)}"
                        } else {
                            "Tithi ${PanchangamEngine.tithiFullLabel(ctx.tithiIndex, false)} · " +
                                "${Names.star(ctx.moonStar, false)} · Yoga ${PanchangamEngine.yogaName(ctx.yogaIndex, false)}"
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    day.tara?.let { tara ->
                        Text(
                            "${if (tamil) "தாரம்" else "Tara"}: ${if (tamil) tara.ta else tara.en}" +
                                if (day.chandrashtamam) if (tamil) " · சந்திராஷ்டமம்" else " · Chandrashtamam" else "",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Text(
                        "${if (tamil) "கௌரி" else "Gowri"}: ${ctx.gowri.name(tamil)} · " +
                            "${if (tamil) "முதல் ஹோரை" else "First Hora"}: ${horaNow.name(tamil)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}
