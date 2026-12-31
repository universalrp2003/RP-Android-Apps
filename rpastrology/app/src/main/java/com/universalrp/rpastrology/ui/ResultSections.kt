package com.universalrp.rpastrology.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalrp.rpastrology.R
import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.kp.Nakshatra
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.SubLordTable
import com.universalrp.rpastrology.kp.Vimshottari
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun dateFormatter(tamil: Boolean): DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd-MMM-yyyy", if (tamil) Locale("ta") else Locale.ENGLISH)

internal fun formatInstant(instant: Instant, zone: ZoneId, tamil: Boolean): String =
    dateFormatter(tamil).format(instant.atZone(zone).toLocalDate())

@Composable
fun LagnaLine(result: ChartResult, tamil: Boolean) {
    val asc = result.ascendantSidereal
    val star = Nakshatra.starIndexOf(asc)
    val pada = Nakshatra.padaOf(asc)
    val starLord = Nakshatra.lordOfStar(star)
    val subLord = SubLordTable.subLordOf(asc).lord
    val subSubLord = SubLordTable.subSubLordOf(asc).lord
    Text(
        text = "${stringResource(R.string.lagna)}: ${Names.sign(Nakshatra.signIndexOf(asc), tamil)} " +
            "${AstroMath.formatInSign(asc)} · ${Names.star(star, tamil)}-${pada} · " +
            "${starLord.name(tamil)} / ${subLord.name(tamil)} / ${subSubLord.name(tamil)}",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium
    )
}

@Composable
fun PlanetRows(result: ChartResult, tamil: Boolean) {
    // Fixed-width columns in a sideways-scrolling container: cell text never
    // wraps mid-word (long Tamil planet/star names stay on one line).
    val tableWidth = 118.dp + 98.dp + 182.dp + 124.dp + 124.dp
    Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        Row(
            Modifier
                .width(tableWidth)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            Text(stringResource(R.string.planet), Modifier.width(118.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, maxLines = 1, softWrap = false)
            Text(stringResource(R.string.degree), Modifier.width(98.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, maxLines = 1, softWrap = false)
            Text(stringResource(R.string.star), Modifier.width(182.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, maxLines = 1, softWrap = false)
            Text(stringResource(R.string.sub_lord), Modifier.width(124.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, maxLines = 1, softWrap = false)
            Text(stringResource(R.string.sub_sub_lord), Modifier.width(124.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
        HorizontalDivider(Modifier.width(tableWidth))
        result.planets.filter { it.graha in Names.GRAHAS_9 }.forEach { p ->
            val retro = if (p.retrograde) " (R)" else ""
            Row(Modifier.width(tableWidth).padding(vertical = 6.dp)) {
                Text(
                    p.graha.name(tamil) + retro,
                    Modifier.width(118.dp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    AstroMath.formatInSign(p.siderealLon),
                    Modifier.width(98.dp),
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    "${Names.star(p.starIndex, tamil)}-${p.pada} · ${p.starLord.short(tamil)}",
                    Modifier.width(182.dp),
                    fontSize = 13.sp,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    p.subLord.name(tamil),
                    Modifier.width(124.dp),
                    fontSize = 13.sp,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    p.subSubLord.name(tamil),
                    Modifier.width(124.dp),
                    fontSize = 13.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
            HorizontalDivider(Modifier.width(tableWidth), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
        }
    }
}

private fun dashaPeriodKey(p: Vimshottari.Period): String =
    "${p.lord.name(false)}:${p.start.toEpochMilli()}"

@Composable
private fun DashaPeriodRow(
    period: Vimshottari.Period,
    zone: ZoneId,
    tamil: Boolean,
    now: Instant,
    depth: Int,
    openKeys: Set<String>,
    yearDays: Double = Vimshottari.DEFAULT_YEAR_DAYS,
    onToggle: (String) -> Unit
) {
    val key = dashaPeriodKey(period)
    val expanded = key in openKeys
    val running = !now.isBefore(period.start) && now.isBefore(period.end)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = (depth * 14).dp, top = 2.dp)
                .clip(RoundedCornerShape(4.dp))
                .clickable { onToggle(key) }
                .padding(horizontal = 4.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (expanded) "▾" else "▸",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                "${period.lord.name(tamil)} " +
                    if (depth == 0) "${formatInstant(period.start, zone, tamil)} → ${formatInstant(period.end, zone, tamil)}" else "",
                Modifier.weight(1f).padding(start = 6.dp),
                fontSize = if (depth == 0) 14.sp else 13.sp,
                fontWeight = if (running || depth == 0) FontWeight.Bold else FontWeight.Normal,
                // The "running now" period is a highlight, not decoration
                // (owner 0.8.18): #FF5722 only reached 3.2 : 1 on the light
                // card, so both themes use the warm-amber token.
                color = if (running) warnAmber() else MaterialTheme.colorScheme.onSurface
            )
            if (depth > 0) {
                Text(formatInstant(period.end, zone, tamil), fontSize = 13.sp)
            }
        }
        if (expanded && depth < 4) {
            Vimshottari.subPeriodsOf(period, yearDays).forEach { child ->
                DashaPeriodRow(child, zone, tamil, now, depth + 1, openKeys, yearDays, onToggle)
            }
        }
    }
}

@Composable
fun DashaSection(
    result: ChartResult,
    tamil: Boolean,
    settings: AstrologySettings = AstrologySettings.DEFAULT,
    onPeriodTap: ((java.time.LocalDate) -> Unit)? = null
) {
    val input = result.input
    val birthInstant: Instant = input.localDateTime.atZone(input.zoneId).toInstant()
    val (by, bm, bd) = Vimshottari.splitDays(result.dashaBalanceDays)
    val balanceEnd = birthInstant.plusSeconds(Math.round(result.dashaBalanceDays * 86400.0))
    Text(
        text = "${stringResource(R.string.dasha_balance)}: ${result.dashaBalanceLord.name(tamil)} — " +
            "${by}y ${bm}m ${bd}d (${formatInstant(balanceEnd, input.zoneId, tamil)})",
        fontWeight = FontWeight.Medium,
        style = MaterialTheme.typography.bodyMedium
    )

    val mds = Vimshottari.mahadashas(birthInstant, result.moon.siderealLon, count = 9, yearDays = settings.yearDays)
    val zone = input.zoneId
    val nowInstant = Instant.now()
    // Expanded by default along the currently running path; every row
    // can be tapped to expand/collapse its sub-periods (owner request).
    var openKeys by remember(result) {
        val keys = mutableSetOf<String>()
        var level: List<Vimshottari.Period> = mds
        var d = 0
        while (d < 4) {
            val running = level.firstOrNull { p ->
                !nowInstant.isBefore(p.start) && nowInstant.isBefore(p.end)
            } ?: break
            keys += dashaPeriodKey(running)
            level = Vimshottari.subPeriodsOf(running, settings.yearDays)
            d++
        }
        mutableStateOf<Set<String>>(keys)
    }
    Text(
        stringResource(R.string.dasha_expand_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        mds.forEach { md ->
            DashaPeriodRow(md, zone, tamil, nowInstant, depth = 0, openKeys, settings.yearDays) { key ->
                openKeys = if (key in openKeys) openKeys - key else openKeys + key
            }
        }
    }

    val chain = Vimshottari.runningChain(birthInstant, result.moon.siderealLon, Instant.now(), levels = 5, yearDays = settings.yearDays)
    if (chain.isNotEmpty()) {
        val chainText = chain.joinToString(" – ") { it.lord.name(tamil) }
        val last = chain.last()
        Text(
            text = "${stringResource(R.string.current_periods)}: $chainText · " +
                formatInstant(last.end, input.zoneId, tamil),
            modifier = Modifier.padding(top = 12.dp),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

internal fun formatLocalInput(local: LocalDateTime, tamil: Boolean): String {
    val df = dateFormatter(tamil)
    val tf = DateTimeFormatter.ofPattern("hh:mm:ss a", if (tamil) Locale("ta") else Locale.ENGLISH)
    return "${df.format(local.toLocalDate())} ${tf.format(local.toLocalTime())}"
}
