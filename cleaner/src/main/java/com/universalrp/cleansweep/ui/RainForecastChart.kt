package com.universalrp.cleansweep.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.universalrp.cleansweep.data.RainChartPolicy
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun rainChartTime(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("h:mm a"))

@Composable
internal fun RainForecastChart(chart: RainChartPolicy.Chart, hours: Int = 6) {
    val peak = chart.points.maxByOrNull { it.rate } ?: return
    val maximum = RainChartPolicy.axisMax(chart)
    val summary = watchWords("Highest available sample", "கிடைத்த அதிகபட்ச மாதிரி") + ": " +
        String.format(Locale.US, "%.1f mm/h", peak.rate) + " · " + rainChartTime(peak.atMs)
    val description = watchWords("Rain forecast samples, not a continuous measurement. ", "மழை முன்னறிவிப்பு மாதிரிகள்; தொடர்ச்சியான அளவீடு அல்ல. ") + summary
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(watchWords("Rain forecast · $hours-hour window", "மழை முன்னறிவிப்பு · $hours மணி நேரம்"), style = MaterialTheme.typography.titleMedium)
        Text(summary, style = MaterialTheme.typography.bodyMedium)
        // Every sample says no rain: say that in one line instead of drawing an empty frame.
        if (RainChartPolicy.allDry(chart)) {
            Text(watchWords("No rain in these samples — no graph shown.", "இந்த மாதிரிகளில் மழை இல்லை — வரைபடம் காட்டப்படவில்லை."), style = MaterialTheme.typography.bodySmall)
        } else {
            Text(watchWords("Light <2.5 · Medium 2.5–7.5 · Heavy ≥7.5 mm/h", "குறைவு <2.5 · நடுத்தரம் 2.5–7.5 · அதிகம் ≥7.5 mm/h"), style = MaterialTheme.typography.bodySmall)
            if (RainChartPolicy.clipped(peak.rate, maximum)) Text(watchWords("Bars above 10 mm/h are capped; peak value is shown above.", "10 mm/h-க்கு மேல் பட்டிகள் வரம்பிடப்பட்டவை; அதிகபட்ச மதிப்பு மேலே உள்ளது."), style = MaterialTheme.typography.bodySmall)
            Text(watchWords("Graph scale: 0-${RainChartPolicy.axisLabel(maximum)} mm/h for this window", "வரைபட அளவு: 0-${RainChartPolicy.axisLabel(maximum)} mm/h (இந்த இடைவெளி)"))
            Text(watchWords("Rain rate (mm/h) · individual forecast samples", "மழை வீதம் (mm/h) · தனித்தனி முன்னறிவிப்பு மாதிரிகள்"), style = MaterialTheme.typography.bodySmall)
            val axis = MaterialTheme.colorScheme.outline
            val wet = MaterialTheme.colorScheme.primary
            val neutral = MaterialTheme.colorScheme.onSurfaceVariant
            Canvas(Modifier.fillMaxWidth().height(130.dp).semantics { contentDescription = description }) {
                val bottom = size.height - 4.dp.toPx(); val top = 4.dp.toPx()
                drawLine(axis, Offset(0f, bottom), Offset(size.width, bottom), strokeWidth = 1.dp.toPx())
                drawLine(axis.copy(alpha=.35f), Offset(0f, top), Offset(size.width, top), strokeWidth = 1.dp.toPx())
                // A threshold above the scaled top cannot be drawn inside the plot; skipping it is honest,
                // drawing it at the ceiling would be a lie about where medium rain starts.
                listOf(RainChartPolicy.LIGHT_MAX, RainChartPolicy.MODERATE_MAX).filter { it < maximum }.forEach { boundary ->
                    val y = bottom - (boundary / maximum * (bottom - top)).toFloat()
                    drawLine(axis.copy(alpha=.35f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                }
                val duration = (chart.endMs-chart.startMs).coerceAtLeast(1L).toDouble()
                chart.points.forEach { p ->
                    val x = (((p.atMs-chart.startMs)/duration).coerceIn(0.0, 1.0)*size.width).toFloat()
                    val y = bottom - (RainChartPolicy.heightFraction(p.rate, maximum)*(bottom-top)).toFloat()
                    if (p.rate > 0.0) drawLine(wet, Offset(x,bottom),Offset(x,y),strokeWidth=2.dp.toPx())
                    else drawCircle(neutral, radius=2.dp.toPx(),center=Offset(x,bottom))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(rainChartTime(chart.startMs), style=MaterialTheme.typography.labelSmall)
                Text(rainChartTime(chart.endMs), style=MaterialTheme.typography.labelSmall)
            }
        }
        // Kept in both branches: whether or not anything is plotted, the samples are samples.
        Text(watchWords("Samples only; hourly outlook may be sparse or hourly averages. Gaps are unknown, not dry. Times use this phone's time zone. Forecasts may change.",
            "கிடைக்கும் மாதிரிகள் மட்டும்; மணிநேர சராசரி தரவு குறைவாக இருக்கலாம். இடைவெளிகள் தெரியாது; மழை இல்லை என்பதல்ல. போனின் நேர மண்டலத்தில் நேரம். முன்னறிவிப்பு மாறலாம்."), style=MaterialTheme.typography.bodySmall)
    }
}
