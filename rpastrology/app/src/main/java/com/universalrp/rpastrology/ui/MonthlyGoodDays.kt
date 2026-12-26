package com.universalrp.rpastrology.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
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
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.MuhurthamEngine
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.PanchangamEngine
import com.universalrp.rpastrology.kp.Place
import com.universalrp.rpastrology.kp.Tarabala
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class DayMood { GOOD, NEUTRAL, BAD }

private data class MonthDay(
    val date: LocalDate,
    val ctx: MuhurthamEngine.DayContext,
    val mood: DayMood,
    val tara: Tarabala?,
    val chandrashtamam: Boolean
)

/**
 * Monthly Good-Day Calendar (owner 0.7.0 upgrade B): green =
 * favourable Tarabalam + Moon support, amber = Janma (neutral),
 * red = Vipat/Pratyak/Naidhana/Chandrashtamam. Tap a day for its
 * Tithi, Nakshatra, Tara and best Hora/Gowri.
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

    LaunchedEffect(month, place, native) {
        val computed = withContext(Dispatchers.Default) {
            val out = ArrayList<MonthDay>()
            val nativeStar = native?.moon?.starIndex
            val nativeSign = native?.moon?.signIndex
            for (d in 1..month.lengthOfMonth()) {
                val date = month.atDay(d)
                val ctx = MuhurthamEngine.sunTimes(context, date, place, zone, settings) ?: continue
                val tara = if (nativeStar != null) Tarabala.of(nativeStar, ctx.moonStar) else null
                val chand = if (nativeSign != null) MuhurthamEngine.isChandrashtamam(nativeSign, ctx.moonSign) else false
                val mood = when {
                    chand || (tara != null && tara in MuhurthamEngine.BAD_TARAS) -> DayMood.BAD
                    tara == null -> if (ctx.gowri.good) DayMood.GOOD else DayMood.NEUTRAL
                    tara == Tarabala.JANMA -> DayMood.NEUTRAL
                    tara in MuhurthamEngine.GOOD_TARAS -> DayMood.GOOD
                    else -> DayMood.BAD
                }
                out += MonthDay(date, ctx, mood, tara, chand)
            }
            out
        }
        days = computed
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
            Text(
                stringResource(R.string.monthly_good_days_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // Week header Su..Sa
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa").forEach { d ->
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
                                DayMood.GOOD -> Color(0xFF2E7D32)
                                DayMood.NEUTRAL -> Color(0xFFEF6C00)
                                DayMood.BAD -> Color(0xFFC62828)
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
                        "Tithi ${ctx.tithiIndex} · ${Names.star(ctx.moonStar, tamil)} · Yoga ${ctx.yogaIndex}",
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
