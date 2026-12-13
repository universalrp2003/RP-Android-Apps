package com.universalrp.pulseeq.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AllInclusive
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text as PlainText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.universalrp.pulseeq.EqUiState
import com.universalrp.pulseeq.EqViewModel
import com.universalrp.pulseeq.audio.EqCore
import com.universalrp.pulseeq.audio.PlayerEngine
import com.universalrp.updates.AppStrings

@Composable
fun PlayerScreen(state: EqUiState, vm: EqViewModel) {
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) vm.playFiles(uris)
    }
    // One tap on a folder queues every song inside it, instead of ticking songs one by one.
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { folder ->
        if (folder != null) vm.playFolder(folder)
    }
    val playing = state.playerState == PlayerEngine.State.PLAYING
    // The song list scrolls inside its own area; a taller phone gets a taller list.
    val listHeight = (LocalConfiguration.current.screenHeightDp * 0.45f).dp.coerceIn(260.dp, 480.dp)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.MusicNote, contentDescription = null, tint = Cyan)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        "PulseEQ player",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "The only player where the full 20-band engine is guaranteed: samples pass " +
                            "through PulseEQ's own DSP before they reach the speaker",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }

        item {
            LedSpectrum(
                engine = EqCore.eq,
                gains = state.gains,
                bypassed = state.bypass,
                brightness = state.ledBrightness,
                animate = state.ledAnimation,
                live = playing,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        item {
            PanelCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        when (state.playerState) {
                            PlayerEngine.State.PLAYING -> "Playing"
                            PlayerEngine.State.PAUSED -> "Paused"
                            PlayerEngine.State.FINISHED -> "Finished"
                            PlayerEngine.State.ERROR -> "Could not play that file"
                            PlayerEngine.State.IDLE -> "Nothing loaded"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = when (state.playerState) {
                            PlayerEngine.State.PLAYING -> Good
                            PlayerEngine.State.ERROR -> Danger
                            else -> TextSecondary
                        },
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(4.dp))
                    // Two lines at most: the room below belongs to the playlist, which shows every name.
                    Text(
                        state.playerTitle.ifBlank { state.lastTitle ?: "Choose an audio file that is saved on your phone" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    state.playerError?.let { err ->
                        Spacer(Modifier.height(4.dp))
                        Text(err, style = MaterialTheme.typography.bodySmall, color = Danger)
                    }
                    Spacer(Modifier.height(6.dp))
                    SongSeekBar(
                        positionMs = state.playerPositionMs,
                        durationMs = state.playerDurationMs,
                        enabled = playing || state.playerState == PlayerEngine.State.PAUSED,
                        onSeek = { vm.seekTo(it) },
                    )
                    if (EqStatsRef.sampleRate > 0) {
                        Text(
                            "${EqStatsRef.sampleRate} Hz stereo",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                    Spacer(Modifier.height(10.dp))

                    // Transport: previous, play or pause, next, stop — symbols only.
                    val playLabel = AppStrings.translate("Play / pause")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SymbolButton(
                            icon = Icons.Outlined.SkipPrevious,
                            description = AppStrings.translate("Previous song"),
                        ) { vm.previousTrack() }
                        Button(
                            onClick = { vm.togglePlayPause() },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .semantics { contentDescription = playLabel },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Cyan,
                                contentColor = Color(0xFF04202A),
                            ),
                        ) {
                            Icon(
                                if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        SymbolButton(
                            icon = Icons.Outlined.SkipNext,
                            description = AppStrings.translate("Next song"),
                        ) { vm.nextTrack() }
                        SymbolButton(
                            icon = Icons.Outlined.Stop,
                            description = AppStrings.translate("Stop"),
                        ) { vm.stopPlayer() }
                    }
                    Spacer(Modifier.height(8.dp))

                    // Modes on the left (lit when on), song sources on the right.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SymbolButton(
                            icon = Icons.Outlined.Shuffle,
                            description = if (state.randomMode) AppStrings.translate("Random: on")
                            else AppStrings.translate("Random: off"),
                            lit = state.randomMode,
                            mode = true,
                        ) { vm.toggleRandom() }
                        SymbolButton(
                            icon = if (state.repeatMode == 1) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat,
                            description = when (state.repeatMode) {
                                1 -> AppStrings.translate("Repeat: one")
                                2 -> AppStrings.translate("Repeat: all")
                                else -> AppStrings.translate("Repeat: off")
                            },
                            lit = state.repeatMode != 0,
                            mode = true,
                        ) { vm.cycleRepeat() }
                        SymbolButton(
                            icon = Icons.Outlined.AllInclusive,
                            description = if (state.continuous) AppStrings.translate("Continuous: on")
                            else AppStrings.translate("Continuous: off"),
                            lit = state.continuous,
                            mode = true,
                        ) { vm.toggleContinuous() }
                        Spacer(Modifier.weight(1f))
                        if (state.folderBusy) {
                            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = Cyan,
                                    strokeWidth = 2.dp,
                                )
                            }
                        } else {
                            SymbolButton(
                                icon = Icons.Outlined.FolderOpen,
                                description = AppStrings.translate("Choose a folder"),
                            ) { folderPicker.launch(null) }
                        }
                        SymbolButton(
                            icon = Icons.Outlined.LibraryMusic,
                            description = AppStrings.translate("Choose audio files"),
                        ) { picker.launch(arrayOf("audio/*")) }
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = OutlineC)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        AppStrings.translate("Playlist") + " · ${state.playlist.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(6.dp))
                    if (state.playlist.isEmpty()) {
                        Text(
                            "No songs yet. Tap the folder symbol to choose a song folder.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Start,
                        )
                    } else {
                        Playlist(
                            titles = state.playlist,
                            currentIndex = state.queueIndex,
                            playing = playing,
                            onPlay = { vm.playAt(it) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = listHeight),
                        )
                    }
                }
            }
        }
    }
}

/**
 * A round control that is a symbol only. A mode button ([mode]) is dim while off and lit in cyan
 * while on; the other buttons are plain actions. The words are kept as the accessibility label.
 */
@Composable
private fun SymbolButton(
    icon: ImageVector,
    description: String,
    lit: Boolean = false,
    mode: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = when {
        lit -> Cyan
        mode -> TextSecondary
        else -> TextPrimary
    }
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (lit) Cyan.copy(alpha = 0.16f) else SurfaceHigh)
            .border(1.dp, if (lit) Cyan else OutlineC, CircleShape),
    ) {
        Icon(icon, contentDescription = description, tint = tint)
    }
}

/**
 * Every queued song, in play order, in its own scrolling area. A tap plays that song; the song
 * that is loaded is lit and kept in view when the player moves on by itself.
 */
@Composable
private fun Playlist(
    titles: List<String>,
    currentIndex: Int,
    playing: Boolean,
    onPlay: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val playLabel = AppStrings.translate("Play")

    LaunchedEffect(currentIndex, titles.size) {
        // Do not pull the list away from a finger that is browsing it.
        if (currentIndex in titles.indices && !listState.isScrollInProgress) {
            val inView = listState.layoutInfo.visibleItemsInfo.any { it.index == currentIndex }
            if (!inView) listState.scrollToItem((currentIndex - 1).coerceAtLeast(0))
        }
    }

    LazyColumn(state = listState, modifier = modifier) {
        items(count = titles.size, key = { it }) { index ->
            val current = index == currentIndex
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (current) SurfaceHigh else Color.Transparent)
                    .clickable(onClickLabel = playLabel) { onPlay(index) }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(34.dp), contentAlignment = Alignment.Center) {
                    if (current) {
                        Icon(
                            if (playing) Icons.Outlined.GraphicEq else Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            tint = Cyan,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        PlainText(
                            (index + 1).toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                // Song names are shown as they are; they are not interface text to translate.
                PlainText(
                    titles[index],
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (current) Cyan else TextPrimary,
                    fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Read-only view of the engine's sample rate for the transport readout. */
private object EqStatsRef {
    val sampleRate: Int get() = com.universalrp.pulseeq.audio.EqStats.currentSampleRate
}

/**
 * The seek slider with the current and total time under it. While the thumb is being dragged the
 * left-hand time follows the finger, so the wanted minute is visible before the song jumps; the
 * jump itself happens once, when the finger lifts.
 */
@Composable
private fun SongSeekBar(
    positionMs: Long,
    durationMs: Long,
    enabled: Boolean,
    onSeek: (Long) -> Unit,
) {
    var dragMs by remember { mutableStateOf<Float?>(null) }
    val seekable = enabled && durationMs > 0L
    val total = if (durationMs > 0L) durationMs.toFloat() else 1f
    val shown = (if (seekable) dragMs ?: positionMs.toFloat() else positionMs.toFloat()).coerceIn(0f, total)
    val label = AppStrings.translate("Song position")

    Slider(
        value = if (durationMs > 0L) shown else 0f,
        onValueChange = { dragMs = it },
        onValueChangeFinished = {
            val wanted = dragMs
            dragMs = null
            if (wanted != null) onSeek(wanted.toLong())
        },
        valueRange = 0f..total,
        enabled = seekable,
        colors = SliderDefaults.colors(thumbColor = Cyan, activeTrackColor = Cyan),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = label },
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            formatMs(if (durationMs > 0L) shown.toLong() else positionMs),
            style = MaterialTheme.typography.bodySmall,
            color = if (dragMs != null && seekable) Cyan else TextSecondary,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            if (durationMs > 0L) formatMs(durationMs) else "–:––",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )
    }
}

private fun formatMs(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val m = total / 60
    val s = total % 60
    return "%d:%02d".format(m, s)
}
