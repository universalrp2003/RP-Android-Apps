package com.universalrp.pulseeq.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text as PlainText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.universalrp.pulseeq.audio.SongTone
import com.universalrp.pulseeq.audio.ToneRange
import com.universalrp.pulseeq.audio.ToneSnapshot
import com.universalrp.updates.AppStrings
import java.util.Locale

/** A range this far below the strongest one has an empty bar. */
private const val BAR_FLOOR_DB = -36f

/**
 * "This song's sound": which sound ranges are strong and weak in the song that is playing.
 *
 * It replaces the LED spectrum. Nothing here animates: the two summary lines and the six plain
 * bars change only when a new measurement arrives, about once per second of music, and the bars
 * are drawn only while the section is opened with a tap.
 */
@Composable
fun SongToneSection(tone: ToneSnapshot?, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val title = AppStrings.translate("This song's sound")
    val toggleLabel = AppStrings.translate(if (open) "Hide details" else "Show details")

    PanelCard(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = tone != null, onClickLabel = toggleLabel) { open = !open }
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.GraphicEq,
                    contentDescription = null,
                    tint = Cyan,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                PlainText(
                    title,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (tone != null) {
                    Icon(
                        if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = toggleLabel,
                        tint = TextSecondary,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))

            val strongest = tone?.let { SongTone.RANGES.getOrNull(it.strongest) }
            val weakest = tone?.let { SongTone.RANGES.getOrNull(it.weakest) }
            if (tone == null || strongest == null || weakest == null) {
                Text(
                    "Play a song to see its strong and weak sound ranges.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            } else {
                val strongestWord = AppStrings.translate("Strongest")
                val weakestWord = AppStrings.translate("Weakest")
                PlainText(
                    strongestWord + ": " + AppStrings.translate(strongest.name) + " (" + strongest.faders + ")",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Good,
                    fontWeight = FontWeight.SemiBold,
                )
                PlainText(
                    weakestWord + ": " + AppStrings.translate(weakest.name) + " (" + weakest.faders + ")",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Warn,
                    fontWeight = FontWeight.SemiBold,
                )
                if (open) {
                    Spacer(Modifier.height(8.dp))
                    for (i in SongTone.RANGES.indices) {
                        ToneRow(SongTone.RANGES[i], tone.levelsDb.getOrElse(i) { Float.NaN })
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Measured from the song before the equalizer. The numbers are the faders of each range.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }
    }
}

/** One range: its name and faders, a plain bar, and how far it is below the strongest range. */
@Composable
private fun ToneRow(range: ToneRange, levelDb: Float) {
    // A range the song's sample rate cannot carry was not measured, so it is not listed.
    if (levelDb.isNaN()) return
    val fraction = ((levelDb - BAR_FLOOR_DB) / -BAR_FLOOR_DB).coerceIn(0.03f, 1f)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(116.dp)) {
            PlainText(
                AppStrings.translate(range.name),
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            PlainText(
                range.faders,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
            )
        }
        Box(
            Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(OutlineC),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(Cyan),
            )
        }
        Spacer(Modifier.width(8.dp))
        PlainText(
            if (levelDb > -0.5f) "0 dB" else String.format(Locale.ROOT, "%.0f dB", levelDb),
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(48.dp),
        )
    }
}
