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
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.kp.DomainPrediction
import com.universalrp.rpastrology.kp.KpPredictionEngine

/**
 * Phase-5 பலன் (Prediction) tab: DBAS timing header plus one card per
 * domain with its 60/25/15 promise score, verdict, auditable detail
 * points and warnings (all bilingual, engine-generated).
 */
@Composable
fun PredictionSection(result: ChartResult, tamil: Boolean) {
    val report = remember(result) { KpPredictionEngine.predict(result) }
    val zone = result.input.zoneId

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
        report.domains.forEach { domain ->
            DomainCard(domain, tamil)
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
            Text(
                stringResource(R.string.pred_details),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.tertiary
            )
            domain.points.forEach { point ->
                Text(
                    "• ${if (tamil) point.ta else point.en}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (domain.warnings.isNotEmpty()) {
                Text(
                    stringResource(R.string.pred_warnings),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
                domain.warnings.forEach { warning ->
                    Text(
                        "⚠ ${if (tamil) warning.ta else warning.en}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
