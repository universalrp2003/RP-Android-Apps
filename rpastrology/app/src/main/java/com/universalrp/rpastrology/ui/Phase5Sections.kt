package com.universalrp.rpastrology.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.universalrp.rpastrology.R
import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.kp.CurrentPeriodReading
import com.universalrp.rpastrology.kp.DomainPrediction
import com.universalrp.rpastrology.kp.KpPredictionEngine
import com.universalrp.rpastrology.kp.LagnaPersonality
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.PredictionPoint
import com.universalrp.rpastrology.kp.UpcomingPeriod

/**
 * Phase-5 பலன் (Prediction) tab: Lagna & personality, current DBAS
 * reading, the next-5-years bhukti forecast, then one narrative card
 * per domain (summary, strengths, cautions, timing, KP proof, details).
 */
@Composable
fun PredictionSection(result: ChartResult, tamil: Boolean) {
    val report = remember(result) { KpPredictionEngine.predict(result) }
    val zone = result.input.zoneId

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        report.lagna?.let { lagna -> LagnaCard(lagna, tamil) }
        report.timing?.let { timing ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(R.string.pred_timing_now),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "${timing.mdLord.name(tamil)} – ${timing.bdLord.name(tamil)} – ${timing.adLord.name(tamil)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(
                            R.string.pred_antara_ends,
                            formatInstant(timing.adEnd, zone, tamil)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    report.current?.let { reading -> CurrentReadingBody(reading, tamil) }
                    report.domains.forEach { domain ->
                        val levels = timing.activeLevels[domain.domainKey] ?: 0
                        val title = if (tamil) domain.titleTa else domain.titleEn
                        val nextEnd = timing.nextAlignedEnd[domain.domainKey]
                        Column {
                            Text(
                                "• $title: $levels/3 ${stringResource(R.string.pred_dasha_support)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (nextEnd != null) {
                                Text(
                                    "  ${stringResource(R.string.pred_next_window)}: " +
                                        formatInstant(nextEnd, zone, tamil),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
        if (report.upcoming5y.isNotEmpty()) {
            UpcomingCard(report.upcoming5y, tamil, zoneId = zone)
        }
        report.domains.forEach { domain ->
            DomainCard(domain, tamil)
        }
    }
}

@Composable
private fun SectionLabel(text: String, color: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = color
    )
}

@Composable
private fun BulletList(points: List<PredictionPoint>, tamil: Boolean, color: Color, glyph: String) {
    points.forEach { point ->
        Text(
            "$glyph ${if (tamil) point.ta else point.en}",
            style = MaterialTheme.typography.bodySmall,
            color = color
        )
    }
}

@Composable
private fun LagnaCard(lagna: LagnaPersonality, tamil: Boolean) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.pred_lagna_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                (if (tamil) "லக்னம்" else "Lagna") + ": " +
                    Names.sign(lagna.signIndex, tamil) + " " +
                    AstroMath.formatShortInSign(lagna.degreeInSign) +
                    " · " + Names.star(lagna.starIndex, tamil) + "-" + lagna.pada +
                    " · " + (if (tamil) "உபநாதன்" else "Sub-Lord") + " " + lagna.subLord.name(tamil) +
                    " · " + (if (tamil) "நட்சத்திர அதிபதி" else "Star-Lord") + " " + lagna.starLord.name(tamil),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                if (tamil) lagna.summaryTa else lagna.summaryEn,
                style = MaterialTheme.typography.bodyMedium
            )
            if (lagna.strengths.isNotEmpty()) {
                SectionLabel(
                    stringResource(R.string.pred_strengths),
                    MaterialTheme.colorScheme.tertiary
                )
                BulletList(
                    lagna.strengths, tamil,
                    MaterialTheme.colorScheme.onSurface, "✓"
                )
            }
            if (lagna.cautions.isNotEmpty()) {
                SectionLabel(
                    stringResource(R.string.pred_cautions),
                    MaterialTheme.colorScheme.error
                )
                BulletList(
                    lagna.cautions, tamil,
                    MaterialTheme.colorScheme.error, "⚠"
                )
            }
        }
    }
}

@Composable
private fun CurrentReadingBody(reading: CurrentPeriodReading, tamil: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionLabel(
            stringResource(R.string.pred_current_title),
            MaterialTheme.colorScheme.primary
        )
        Text(
            if (tamil) reading.summaryTa else reading.summaryEn,
            style = MaterialTheme.typography.bodyMedium
        )
        BulletList(
            reading.points, tamil,
            MaterialTheme.colorScheme.onSurfaceVariant, "•"
        )
    }
}

@Composable
private fun UpcomingCard(periods: List<UpcomingPeriod>, tamil: Boolean, zoneId: java.time.ZoneId) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.pred_upcoming_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            periods.forEach { per ->
                val badge = if (per.favorable) stringResource(R.string.pred_favourable)
                else stringResource(R.string.pred_caution_window)
                val badgeColor = if (per.favorable) Color(0xFF7BE0B8)
                else MaterialTheme.colorScheme.error
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${per.mdLord.name(tamil)} – ${per.bdLord.name(tamil)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            badge,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor
                        )
                    }
                    Text(
                        "${formatInstant(per.start, zoneId, tamil)} – " +
                            formatInstant(per.end, zoneId, tamil),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        if (tamil) per.guidanceTa else per.guidanceEn,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
private fun DomainCard(domain: DomainPrediction, tamil: Boolean) {
    val title = if (tamil) domain.titleTa else domain.titleEn
    val verdict = if (tamil) domain.verdictTa else domain.verdictEn
    val barColor = when {
        domain.scorePercent >= 65 -> Color(0xFF7BE0B8)
        domain.scorePercent >= 50 -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.error
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "${domain.scorePercent}%",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            Text(
                verdict,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = barColor
            )
            LinearProgressIndicator(
                progress = { domain.scorePercent / 100f },
                color = barColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            // Narrative summary (reconciles positives and cautions).
            SectionLabel(
                stringResource(R.string.pred_summary),
                MaterialTheme.colorScheme.primary
            )
            Text(
                if (tamil) domain.summaryTa else domain.summaryEn,
                style = MaterialTheme.typography.bodyMedium
            )
            if (domain.strengths.isNotEmpty()) {
                SectionLabel(
                    stringResource(R.string.pred_strengths),
                    MaterialTheme.colorScheme.tertiary
                )
                BulletList(
                    domain.strengths, tamil,
                    MaterialTheme.colorScheme.onSurface, "✓"
                )
            }
            val cautions = domain.cautions.ifEmpty { domain.warnings }
            if (cautions.isNotEmpty()) {
                SectionLabel(
                    stringResource(R.string.pred_warnings),
                    MaterialTheme.colorScheme.error
                )
                BulletList(
                    cautions, tamil,
                    MaterialTheme.colorScheme.error, "⚠"
                )
            }
            SectionLabel(
                stringResource(R.string.pred_timing_label),
                MaterialTheme.colorScheme.secondary
            )
            Text(
                if (tamil) domain.timingTa else domain.timingEn,
                style = MaterialTheme.typography.bodySmall
            )
            // Practical takeaway (owner 0.8.19), bilingual, high-contrast onSurface.
            Text(
                if (tamil) domain.takeawayTa else domain.takeawayEn,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            SectionLabel(
                stringResource(R.string.pred_proof),
                MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                if (tamil) domain.proofTa else domain.proofEn,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SectionLabel(
                stringResource(R.string.pred_details),
                MaterialTheme.colorScheme.tertiary
            )
            BulletList(
                domain.points, tamil,
                MaterialTheme.colorScheme.onSurface, "•"
            )
        }
    }
}
