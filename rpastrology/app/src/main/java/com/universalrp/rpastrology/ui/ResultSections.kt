package com.universalrp.rpastrology.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalrp.rpastrology.R
import com.universalrp.rpastrology.engine.AstroMath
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
        result.planets.forEach { p ->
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

@Composable
private fun DashaChildren(parent: Vimshottari.Period, zone: ZoneId, tamil: Boolean, now: Instant, depth: Int) {
    Vimshottari.subPeriodsOf(parent).forEach { child ->
        val running = !now.isBefore(child.start) && now.isBefore(child.end)
        Row(Modifier.fillMaxWidth().padding(start = (12 + depth * 14).dp, top = 2.dp)) {
            Text(
                child.lord.name(tamil),
                Modifier.weight(1f),
                fontSize = 13.sp,
                fontWeight = if (running) FontWeight.Bold else FontWeight.Normal,
                color = if (running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            Text(formatInstant(child.end, zone, tamil), fontSize = 13.sp)
        }
        if (running && depth < 4) {
            DashaChildren(child, zone, tamil, now, depth + 1)
        }
    }
}

@Composable
fun DashaSection(result: ChartResult, tamil: Boolean) {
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

    val mds = Vimshottari.mahadashas(birthInstant, result.moon.siderealLon, count = 9)
    mds.forEachIndexed { index, md ->
        Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            Text(
                text = "${md.lord.name(tamil)} — ${formatInstant(md.start, input.zoneId, tamil)} → " +
                    formatInstant(md.end, input.zoneId, tamil),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyMedium
            )
            val nowInstant = Instant.now()
            if (index == 0) {
                // Full bhukti end-dates for the running-at-birth mahadasha.
                Vimshottari.bhuktisOf(md).forEach { bh ->
                    val runningBh = !nowInstant.isBefore(bh.start) && nowInstant.isBefore(bh.end)
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 2.dp)) {
                        Text(
                            bh.lord.name(tamil),
                            Modifier.weight(1f),
                            fontSize = 13.sp,
                            fontWeight = if (runningBh) FontWeight.Bold else FontWeight.Normal,
                            color = if (runningBh) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        Text(formatInstant(bh.end, input.zoneId, tamil), fontSize = 13.sp)
                    }
                    if (runningBh) {
                        DashaChildren(bh, input.zoneId, tamil, nowInstant, depth = 2)
                    }
                }
            } else if (!nowInstant.isBefore(md.start) && nowInstant.isBefore(md.end)) {
                // Drill-down of the currently running mahadasha (5 levels).
                DashaChildren(md, input.zoneId, tamil, nowInstant, depth = 1)
            }
        }
    }

    val chain = Vimshottari.runningChain(birthInstant, result.moon.siderealLon, Instant.now(), levels = 5)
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
    val tf = DateTimeFormatter.ofPattern("HH:mm:ss")
    return "${df.format(local.toLocalDate())} ${tf.format(local.toLocalTime())}"
}
