package com.universalrp.cleansweep.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.universalrp.cleansweep.data.tr
import com.universalrp.cleansweep.ui.theme.TextSecondary
import com.universalrp.cleansweep.voice.NewsHeadlinesVoiceWatcher
import com.universalrp.cleansweep.voice.NewsPlaybackProgress

/**
 * v3.23 — compact controls that appear only while a news bulletin is actually being spoken.
 *
 * Stop ends the read, Skip next jumps forward one story (the rest of the bulletin still plays), and
 * Open article opens the link of the story being heard right now. The link always comes from the
 * selected headline itself — the same verified URL the headline strip and the article list use —
 * never from a generated summary, so the story you hear and the article you open are the same story.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NewsPlaybackControls(onStop: () -> Unit, modifier: Modifier = Modifier) {
    val progress by NewsPlaybackProgress.state.collectAsState()
    if (!progress.reading) return
    val uriHandler = LocalUriHandler.current
    // A flow row, not a row. Tamil is the wider language here — "அடுத்த செய்தியைத் தவிர்" and
    // "கட்டுரையைத் திற" plus the status word do not fit one line at body width, and in a Row with
    // softWrap = false the last button simply left the screen. This row appears and disappears while
    // the bulletin speaks, so the clipping only ever happened during a read.
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            tr(if (progress.manual) "Reading news…" else "Automatic news"),
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
        )
        if (progress.canSkip) {
            OutlinedButton(onClick = { NewsHeadlinesVoiceWatcher.skipNextStory() }) {
                Text(tr("Skip next story"), maxLines = 1, softWrap = false)
            }
        }
        progress.current?.link?.takeIf { it.isNotBlank() }?.let { link ->
            OutlinedButton(onClick = { runCatching { uriHandler.openUri(link) } }) {
                Text(tr("Open article"), maxLines = 1, softWrap = false)
            }
        }
        OutlinedButton(onClick = onStop) {
            Text(tr("Stop reading"), maxLines = 1, softWrap = false)
        }
    }
}

/**
 * v3.23 — the replay offer. Today's bulletin consumes headlines as it completes them, so a second tap
 * on "Read today's news" honestly finds nothing new; this is how to hear those same stories again
 * without letting old news masquerade as fresh news.
 */
@Composable
internal fun NewsReplayChip(available: Boolean, onReplay: () -> Unit, enabled: Boolean, modifier: Modifier = Modifier) {
    if (!available) return
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = onReplay, enabled = enabled) {
            Text(tr("Replay today's read news"), maxLines = 1, softWrap = false)
        }
    }
}
