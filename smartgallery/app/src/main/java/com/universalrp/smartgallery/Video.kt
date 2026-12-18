package com.universalrp.smartgallery

import android.content.ContentValues
import android.app.PictureInPictureParams
import android.media.AudioManager
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.os.Build
import android.provider.MediaStore
import android.widget.VideoView
import android.widget.MediaController
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.Presentation
import androidx.media3.transformer.*
import androidx.media3.transformer.Composition
import kotlinx.coroutines.*
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Composable internal fun MainActivity.Movie(shot: Shot, refresh: () -> Unit, landscape: Boolean, rotate: () -> Unit, next: () -> Unit) {
    val prefs = remember { getSharedPreferences("gallery",0) }
    val positions = remember { getSharedPreferences("positions",0) }
    val posKey = shot.id + ":" + shot.modified
    val advance by rememberUpdatedState(next)
    var loop by remember { mutableStateOf(prefs.getBoolean("loop",false)) }
    var auto by remember { mutableStateOf(prefs.getBoolean("continuous",false)) }
    var elapsed by remember { mutableFloatStateOf(0f) }
    var completed by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf("") }
    LaunchedEffect(hint) { delay(1200); hint = "" }
    DisposableEffect(shot) {
        val old = window.attributes.screenBrightness
        onDispose { window.attributes = window.attributes.apply { screenBrightness = old } }
    }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var video by remember { mutableStateOf<VideoView?>(null) }
    var foreground by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var tools by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var position by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { foreground = true }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { if (!isInPictureInPictureMode) { foreground = false; video?.pause() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { foreground = false; video?.pause() }
    LaunchedEffect(player) {
        while (player != null) {
            delay(1000)
            video?.let { if (it.isPlaying) { elapsed=it.currentPosition.toFloat(); completed=false; positions.edit().putInt(posKey,it.currentPosition).apply() } }
        }
    }
    LaunchedEffect(player, foreground) {
        if (foreground && player != null && !tools) video?.start()
    }
    if (error) Text(tr("Cannot play this video", "காணொளியை இயக்க முடியவில்லை")) else Column {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            AndroidView(factory = { context -> VideoView(context).apply {
                video = this
                tag = "playing-video"
                setMediaController(MediaController(context))
                setOnPreparedListener { media ->
                    player = media
                    media.isLooping = loop
                    val saved = positions.getInt(posKey,0)
                    if (saved in 1000 until (duration - 1200)) seekTo(saved)
                    if (foreground && !tools) start()
                }
                setOnCompletionListener {
                    completed=true; positions.edit().remove(posKey).apply()
                    if (auto && !loop) advance()
                }
                setOnErrorListener { _, _, _ -> error = true; true }
                setVideoURI(shot.uri)
            } }, modifier = Modifier.testTag("movie"), onRelease = {
                if (!completed && it.currentPosition > 0) positions.edit().putInt(posKey,it.currentPosition).apply()
                it.stopPlayback(); video = null; player = null
            }, update = {})
            // Observe taps before VideoView consumes them, without stealing horizontal paging.
            if (!pip) Box(Modifier.matchParentSize().pointerInput(shot) {
                detectTapGestures(onTap = { video?.performClick(); if (video?.isPlaying == true) video?.pause() else video?.start() }, onDoubleTap = {
                    val delta = if (it.x < size.width/2) -10000 else 10000
                    video?.let { v -> v.seekTo((v.currentPosition + delta).coerceIn(0,v.duration.coerceAtLeast(0))) }
                    hint = if (delta < 0) "−10 s" else "+10 s"
                })
            }.pointerInput(shot) {
                val audio = getSystemService(AudioManager::class.java)
                var left = false
                var level = .5f
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                detectVerticalDragGestures(onDragStart = { p ->
                    left = p.x < size.width/2
                    level = if (left) window.attributes.screenBrightness.takeIf { it >= 0 } ?: .5f else audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()/max
                }) { change,dy ->
                    change.consume(); level=(level-dy/size.height).coerceIn(0f,1f)
                    if (left) window.attributes = window.attributes.apply { screenBrightness = level.coerceAtLeast(.03f) }
                    else runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC,(level*max+.5f).toInt(),0) }
                    hint = (if (left) "☀ " else "Volume ") + "${(level*100).toInt()}%"
                }
            })
            if (hint.isNotEmpty()) Surface { Text(hint, Modifier.padding(10.dp)) }
        }
        if (!pip && player != null) Slider(elapsed, { elapsed=it; video?.seekTo(it.toInt()) }, valueRange = 0f..(video?.duration ?: 1).coerceAtLeast(1).toFloat())
        if (!pip) Row(Modifier.horizontalScroll(rememberScrollState())) {
            TextButton(rotate) { Text(if (landscape) tr("Exit full screen","வெளியேறு") else tr("Landscape","கிடைமட்டம்")) }
            if (packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) TextButton({
                runCatching { enterPictureInPictureMode(PictureInPictureParams.Builder().build()) }
            }) { Text("PiP") }
            TextButton({
                position = video?.currentPosition ?: 0
                video?.pause(); tools = true
            }, enabled = player != null) { Text(tr("Video tools", "காணொளிக் கருவிகள்")) }
            FilterChip(loop,{
                loop=!loop; if(loop) auto=false; player?.isLooping=loop
                prefs.edit().putBoolean("loop",loop).putBoolean("continuous",auto).apply()
            },{Text(tr("Loop","மீண்டும்"))})
            FilterChip(auto,{
                auto=!auto; if(auto) { loop=false; player?.isLooping=false }
                prefs.edit().putBoolean("loop",loop).putBoolean("continuous",auto).apply()
            },{Text(tr("Play next","அடுத்தது"))})
            for (rate in listOf(.5f,1f,1.25f,1.5f,2f)) FilterChip(speed == rate, {
                runCatching {
                    val media = checkNotNull(player)
                    media.playbackParams = media.playbackParams.setSpeed(rate)
                    speed = rate
                }.onFailure { Toast.makeText(this@Movie, "Speed unavailable", Toast.LENGTH_SHORT).show() }
            }, { Text("$rate×") })
        }
    }
    if (tools) MovieTools(shot, position, video?.duration ?: 0, refresh) {
        tools = false
        if (foreground) video?.start()
    }
}

@Composable private fun MainActivity.MovieTools(shot: Shot, position: Int, duration: Int, refresh: () -> Unit, close: () -> Unit) {
    var trim by remember { mutableStateOf(0f..duration.coerceAtLeast(1).toFloat()) }
    var mute by remember { mutableStateOf(false) }
    var height by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val destination=outputFolder()
    fun save(frame: Boolean, audio: Boolean = false) {
        val folder=if(Build.VERSION.SDK_INT<29)destination()?:return else null
        busy = true
        scope.launch {
            val result = runCatching {
                if (frame) withContext(Dispatchers.IO) {
                    val reader = MediaMetadataRetriever()
                    try {
                        reader.setDataSource(this@MovieTools, shot.uri)
                        contentResolver.saveCopy(checkNotNull(reader.getFrameAtTime(position * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)),folder=folder)
                    } finally { reader.release() }
                } else exportMovie(shot,trim,mute,height,audio,folder)
            }
            busy = false
            Toast.makeText(this@MovieTools, if (result.isSuccess) "Copy saved" else "Could not export on this device", Toast.LENGTH_LONG).show()
            if (result.isSuccess) { refresh(); close() }
        }
    }
    AlertDialog({ if (!busy) close() }, title = { Text(tr("Video tools", "காணொளிக் கருவிகள்")) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            OutlinedButton({ save(true) }, enabled = !busy) { Text(tr("Save frame", "படம் சேமி") + " · ${position/1000f} s") }
            OutlinedButton({ save(false,true) },enabled=!busy) { Text(tr("Extract audio · M4A","ஒலி பிரி")) }
            Text(tr("Trim", "வெட்டு") + " · %.1f – %.1f s".format(trim.start/1000, trim.endInclusive/1000))
            RangeSlider(trim, { if (it.endInclusive-it.start >= 300) trim = it }, enabled = !busy, valueRange = 0f..duration.coerceAtLeast(1).toFloat())
            FilterChip(mute, { mute = !mute }, { Text(tr("Remove audio", "ஒலி நீக்கு")) }, enabled = !busy)
            Text(tr("Compression · output height", "சுருக்கம் · உயரம்"))
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                for (h in listOf(0,480,720,1080)) FilterChip(height == h, { height = h }, { Text(if (h == 0) tr("Original", "அசல்") else "${h}p") }, enabled = !busy)
            }
            if (busy) LinearProgressIndicator()
        }
    }, confirmButton = { Button({ save(false) }, enabled = !busy) { Text(tr("Save MP4", "MP4 சேமி")) } },
        dismissButton = { TextButton(close, enabled = !busy) { Text(tr("Close", "மூடு")) } })
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal suspend fun MainActivity.exportMovie(shot: Shot, range: ClosedFloatingPointRange<Float>, mute: Boolean, height: Int, audio: Boolean = false, folder:android.net.Uri?=null) {
    val output = File(cacheDir, "movie-${System.nanoTime()}.mp4")
    try {
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine<Unit> { cont ->
                val clip = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(range.start.toLong()).setEndPositionMs(range.endInclusive.toLong()).build()
                val media = MediaItem.Builder().setUri(shot.uri).setClippingConfiguration(clip).build()
                val edit = EditedMediaItem.Builder(media).setRemoveAudio(mute && !audio).setRemoveVideo(audio)
                val builder = Transformer.Builder(this@exportMovie)
                if (audio) builder.setAudioMimeType(MimeTypes.AUDIO_AAC) else builder.setVideoMimeType(MimeTypes.VIDEO_H264)
                if (!audio && height > 0) {
                    edit.setEffects(Effects(emptyList(), listOf(Presentation.createForHeight(height))))
                    val config = VideoEncoderSettings.Builder().setBitrate(if (height == 480) 900000 else if (height == 720) 1800000 else 3500000).build()
                    builder.setEncoderFactory(DefaultEncoderFactory.Builder(this@exportMovie).setRequestedVideoEncoderSettings(config).build())
                }
                val transformer = builder.addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) { if (cont.isActive) cont.resume(Unit) }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        if (cont.isActive) cont.resumeWithException(exportException)
                    }
                }).build()
                cont.invokeOnCancellation { runOnUiThread { transformer.cancel() } }
                transformer.start(edit.build(), output.absolutePath)
            }
        }
        withContext(Dispatchers.IO) {
            check(output.length() > 0)
            if(folder!=null){
                contentResolver.newCopy(folder,if(audio)"audio/mp4" else "video/mp4",if(audio)"m4a" else "mp4"){uri->
                    checkNotNull(contentResolver.openOutputStream(uri)).use{out->output.inputStream().use{it.copyTo(out)}}
                }
                return@withContext
            }
            val uri = checkNotNull(contentResolver.insert(if(audio) MediaStore.Audio.Media.EXTERNAL_CONTENT_URI else MediaStore.Video.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
                put("_display_name", "SmartGallery_${System.currentTimeMillis()}." + if(audio) "m4a" else "mp4")
                put("mime_type", if(audio) "audio/mp4" else "video/mp4"); put("relative_path", if(audio) "Music/Smart Gallery" else "Movies/Smart Gallery"); put("is_pending",1)
            }))
            try {
                checkNotNull(contentResolver.openOutputStream(uri)).use { stream -> output.inputStream().use { it.copyTo(stream) } }
                check(contentResolver.update(uri,ContentValues().apply { put("is_pending",0) },null,null)==1)
            } catch (e: Exception) { contentResolver.delete(uri,null,null); throw e }
        }
    } finally { output.delete() }
}
