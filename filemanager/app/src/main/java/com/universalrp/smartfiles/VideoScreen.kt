package com.universalrp.smartfiles

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

// The built-in video player (owner's request, 15 December 2026). A tap on a video file plays it
// here with the phone's own decoders: no library is added, no permission is asked for, and
// nothing leaves the phone. A file the phone cannot decode goes to another app with one press.

/** Behind the buttons, so that white letters can be read on a bright picture. */
private val Veil = Color(0x99000000)

/** Plays one video file onto a surface of the screen. Everything here runs on the screen's thread. */
private class VideoPlayer(context: Context) {
    var ready by mutableStateOf(false)
    var playing by mutableStateOf(false)
    var failed by mutableStateOf(false)
    /** Counts the videos that played to their end. */
    var ended by mutableIntStateOf(0)
    var length by mutableIntStateOf(0)
    /** The picture's width divided by its height; 0 until the file has said it. */
    var shape by mutableFloatStateOf(0f)
    private var media: MediaPlayer? = null
    private var surface: SurfaceHolder? = null
    private val audio = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build()
    // When a call or another player takes the sound, this one pauses and stays paused.
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { change -> if (change != AudioManager.AUDIOFOCUS_GAIN) pause() }.build()

    /** Starts [path]; [from] is where it goes on from, in thousandths of a second. */
    fun load(path: String, from: Int) {
        close()
        failed = false
        length = 0
        shape = 0f
        val player = MediaPlayer()
        media = player
        try {
            player.setAudioAttributes(attributes)
            player.setOnVideoSizeChangedListener { _, width, height ->
                if (media === player && width > 0 && height > 0) shape = width.toFloat() / height.toFloat()
            }
            player.setOnPreparedListener {
                if (media === player) {
                    ready = true
                    length = player.duration.coerceAtLeast(0)
                    // Not when it had come to its last seconds: then it begins again.
                    if (from > 0 && from < length - 3000) seek(from)
                    play()
                }
            }
            player.setOnCompletionListener {
                if (media === player) {
                    playing = false
                    ended++
                }
            }
            player.setOnErrorListener { _, _, _ ->
                if (media === player) {
                    failed = true
                    playing = false
                    ready = false
                }
                true
            }
            player.setDataSource(path)
            surface?.let { player.setDisplay(it) }
            player.prepareAsync()
        } catch (e: Exception) {
            failed = true
        }
    }

    /** The screen has a surface to draw on. */
    fun attach(holder: SurfaceHolder) {
        surface = holder
        val player = media ?: return
        try {
            player.setDisplay(holder)
            // A paused video draws nothing on a new surface by itself; a jump to where it stands draws that picture.
            if (ready && !playing) player.seekTo(player.currentPosition)
        } catch (e: Exception) {
        }
    }

    /** The surface is gone: the app left the screen, or the page was closed. */
    fun detach(holder: SurfaceHolder) {
        if (surface !== holder) return
        surface = null
        try { media?.setDisplay(null) } catch (e: Exception) { }
    }

    fun play() {
        val player = media ?: return
        if (!ready) return
        try {
            if (audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                player.start()
                playing = true
            }
        } catch (e: IllegalStateException) {
            failed = true
        }
    }

    fun pause() {
        val player = media ?: return
        try { if (ready && player.isPlaying) player.pause() } catch (e: IllegalStateException) { }
        playing = false
    }

    fun position(): Int = try { if (ready) media?.currentPosition ?: 0 else 0 } catch (e: IllegalStateException) { 0 }

    fun seek(to: Int) {
        try { if (ready) media?.seekTo(to) } catch (e: IllegalStateException) { }
    }

    fun close() {
        val player = media
        media = null
        try { player?.release() } catch (e: Exception) { }
        try { audio.abandonAudioFocusRequest(focus) } catch (e: Exception) { }
        playing = false
        ready = false
    }
}

@Composable
fun VideoScreen(start: File) {
    BackToPrevious()
    val context = LocalContext.current
    var file by remember(start) { mutableStateOf(start) }
    val hidden = ui.showHidden
    val list by produceState(listOf(start), start, hidden) {
        value = withContext(Dispatchers.IO) { neighbours(start, hidden) { isWatchable(it) } }
    }
    val player = remember { VideoPlayer(context) }
    val latest by rememberUpdatedState(file)
    DisposableEffect(Unit) {
        onDispose {
            // Turning the phone draws the page anew; the video goes on from here.
            ui.videoPlace = latest.path to player.position()
            player.close()
        }
    }
    LaunchedEffect(file) { player.load(file.path, ui.videoPlace?.takeIf { it.first == file.path }?.second ?: 0) }
    var position by remember { mutableIntStateOf(0) }
    var dragged by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(file, player.ready) {
        position = 0
        while (player.ready) {
            if (dragged == null) position = player.position()
            delay(400)
        }
    }
    // The video stops when the app leaves the screen: this player has no part that runs in the background.
    val onScreen = ui.shown
    LaunchedEffect(onScreen) { if (!onScreen) player.pause() }
    val index = list.indexOfFirst { it.path == file.path }
    // The buttons lie over the picture and go away by themselves while it plays; a tap on the picture brings them back.
    var controls by remember { mutableStateOf(true) }
    var touched by remember { mutableIntStateOf(0) }
    val sliding = dragged != null
    LaunchedEffect(controls, player.playing, sliding, touched) {
        if (controls && player.playing && !sliding) {
            delay(5000)
            controls = false
        }
    }
    val ended = player.ended
    LaunchedEffect(ended) {
        if (ended > 0) {
            position = player.length
            controls = true
        }
    }
    val window = LocalActivity.current?.window
    val playing = player.playing
    DisposableEffect(window, playing) {
        if (playing) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    // While the buttons are away, Android's own bars are away too and the picture has the whole screen.
    DisposableEffect(window, controls) {
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (bars != null && !controls) {
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    fun step(count: Int) {
        val next = list.getOrNull(index + count) ?: return
        ui.videoPlace = null
        touched++
        file = next
    }
    val quiet = remember { MutableInteractionSource() }
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Box(
            Modifier.fillMaxSize().background(Color.Black)
                .clickable(interactionSource = quiet, indication = null, onClickLabel = tr("பொத்தான்களைக் காட்டு அல்லது மறை", "Show or hide the buttons")) { controls = !controls }
                .testTag("videoScreen"),
        ) {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val shape = player.shape
                val fitted = when {
                    shape <= 0f || maxHeight.value <= 0f -> Modifier.fillMaxSize()
                    maxWidth.value / maxHeight.value > shape -> Modifier.fillMaxHeight().aspectRatio(shape, matchHeightConstraintsFirst = true)
                    else -> Modifier.fillMaxWidth().aspectRatio(shape)
                }
                AndroidView(
                    factory = { made ->
                        SurfaceView(made).apply {
                            holder.addCallback(object : SurfaceHolder.Callback {
                                override fun surfaceCreated(on: SurfaceHolder) { player.attach(on) }
                                override fun surfaceChanged(on: SurfaceHolder, format: Int, width: Int, height: Int) { }
                                override fun surfaceDestroyed(on: SurfaceHolder) { player.detach(on) }
                            })
                        }
                    },
                    modifier = fitted.testTag("videoSurface"),
                )
            }
            if (player.failed) {
                Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(tr("இந்த வீடியோவை இங்கே இயக்க முடியவில்லை.", "This video cannot be played here."), textAlign = TextAlign.Center, modifier = Modifier.testTag("videoFailed"))
                    Button(onClick = { openOutside(context, file, choose = true) }, modifier = Modifier.testTag("videoOutside")) { Text(tr("வேறு செயலியில் திற", "Open with another app")) }
                }
            }
            if (controls) {
                Row(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Veil)
                        .clickable(interactionSource = quiet, indication = null) { touched++ }.padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { ui.pop() }, modifier = Modifier.testTag("back")) {
                        Icon(painterResource(R.drawable.ic_back), contentDescription = tr("பின்செல்", "Back"))
                    }
                    Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.MiddleEllipsis, modifier = Modifier.weight(1f).padding(horizontal = 4.dp).testTag("videoTitle"))
                    IconButton(onClick = { player.pause(); openOutside(context, file, choose = true) }, modifier = Modifier.testTag("viewOpenWith")) {
                        Icon(painterResource(R.drawable.ic_open_with), contentDescription = tr("வேறு செயலியில் திற", "Open with"))
                    }
                }
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Veil)
                        .clickable(interactionSource = quiet, indication = null) { touched++ }.padding(bottom = 4.dp),
                ) {
                    val length = player.length.coerceAtLeast(1)
                    Slider(
                        value = (dragged ?: position.toFloat()).coerceIn(0f, length.toFloat()),
                        onValueChange = { dragged = it },
                        onValueChangeFinished = {
                            dragged?.let { player.seek(it.toInt()); position = it.toInt() }
                            dragged = null
                            touched++
                        },
                        valueRange = 0f..length.toFloat(), enabled = player.ready,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("videoSeek"),
                    )
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(playTime((dragged ?: position.toFloat()).toInt()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("videoPosition"))
                        Text(
                            if (list.size > 1 && index >= 0) "${index + 1} / ${list.size}" else "",
                            style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).testTag("videoPlace"),
                        )
                        Text(if (player.ready) playTime(player.length) else "", style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("videoLength"))
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { step(-1) }, enabled = index > 0, modifier = Modifier.size(56.dp).testTag("videoPrevious")) {
                            Icon(painterResource(R.drawable.ic_previous), contentDescription = tr("முந்தைய வீடியோ", "Previous video"), modifier = Modifier.size(32.dp))
                        }
                        Spacer(Modifier.width(20.dp))
                        FilledIconButton(
                            onClick = { touched++; if (player.playing) player.pause() else player.play() }, enabled = player.ready,
                            modifier = Modifier.size(64.dp).testTag(if (player.playing) "videoPause" else "videoPlay"),
                        ) {
                            Icon(
                                painterResource(if (player.playing) R.drawable.ic_pause else R.drawable.ic_play),
                                contentDescription = if (player.playing) tr("இடைநிறுத்து", "Pause") else tr("இயக்கு", "Play"), modifier = Modifier.size(36.dp),
                            )
                        }
                        Spacer(Modifier.width(20.dp))
                        IconButton(onClick = { step(1) }, enabled = index >= 0 && index < list.size - 1, modifier = Modifier.size(56.dp).testTag("videoNext")) {
                            Icon(painterResource(R.drawable.ic_next), contentDescription = tr("அடுத்த வீடியோ", "Next video"), modifier = Modifier.size(32.dp))
                        }
                    }
                }
            }
        }
    }
}
