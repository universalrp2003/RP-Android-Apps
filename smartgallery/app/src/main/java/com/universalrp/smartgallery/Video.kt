package com.universalrp.smartgallery

import android.content.ContentValues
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

@Composable internal fun MainActivity.Movie(shot: Shot, refresh: () -> Unit) {
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var video by remember { mutableStateOf<VideoView?>(null) }
    var foreground by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var tools by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var position by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { foreground = true }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { foreground = false; video?.pause() }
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
                    if (foreground && !tools) start()
                }
                setOnErrorListener { _, _, _ -> error = true; true }
                setVideoURI(shot.uri)
            } }, modifier = Modifier.testTag("movie"), onRelease = {
                it.stopPlayback(); video = null; player = null
            }, update = {})
        }
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            if (Build.VERSION.SDK_INT >= 29) TextButton({
                position = video?.currentPosition ?: 0
                video?.pause(); tools = true
            }, enabled = player != null) { Text(tr("Video tools", "காணொளிக் கருவிகள்")) }
            for (rate in listOf(.5f,1f,1.25f,1.5f,2f)) FilterChip(speed == rate, {
                runCatching {
                    val media = checkNotNull(player)
                    media.playbackParams = media.playbackParams.setSpeed(rate)
                    speed = rate
                }.onFailure { Toast.makeText(this@Movie, "Speed unavailable", Toast.LENGTH_SHORT).show() }
            }, { Text("$rate×") })
        }
    }
    if (tools && Build.VERSION.SDK_INT >= 29) MovieTools(shot, position, video?.duration ?: 0, refresh) {
        tools = false
        if (foreground) video?.start()
    }
}

@androidx.annotation.RequiresApi(29)
@Composable private fun MainActivity.MovieTools(shot: Shot, position: Int, duration: Int, refresh: () -> Unit, close: () -> Unit) {
    var trim by remember { mutableStateOf(0f..duration.coerceAtLeast(1).toFloat()) }
    var mute by remember { mutableStateOf(false) }
    var height by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun save(frame: Boolean) {
        busy = true
        scope.launch {
            val result = runCatching {
                if (frame) withContext(Dispatchers.IO) {
                    val reader = MediaMetadataRetriever()
                    try {
                        reader.setDataSource(this@MovieTools, shot.uri)
                        contentResolver.saveCopy(checkNotNull(reader.getFrameAtTime(position * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)))
                    } finally { reader.release() }
                } else exportMovie(shot,trim,mute,height)
            }
            busy = false
            Toast.makeText(this@MovieTools, if (result.isSuccess) "Copy saved" else "Could not export on this device", Toast.LENGTH_LONG).show()
            if (result.isSuccess) { refresh(); close() }
        }
    }
    AlertDialog({ if (!busy) close() }, title = { Text(tr("Video tools", "காணொளிக் கருவிகள்")) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            OutlinedButton({ save(true) }, enabled = !busy) { Text(tr("Save frame", "படம் சேமி") + " · ${position/1000f} s") }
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

@androidx.annotation.RequiresApi(29)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal suspend fun MainActivity.exportMovie(shot: Shot, range: ClosedFloatingPointRange<Float>, mute: Boolean, height: Int) {
    val output = File(cacheDir, "movie-${System.nanoTime()}.mp4")
    try {
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine<Unit> { cont ->
                val clip = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(range.start.toLong()).setEndPositionMs(range.endInclusive.toLong()).build()
                val media = MediaItem.Builder().setUri(shot.uri).setClippingConfiguration(clip).build()
                val edit = EditedMediaItem.Builder(media).setRemoveAudio(mute)
                val builder = Transformer.Builder(this@exportMovie).setVideoMimeType(MimeTypes.VIDEO_H264)
                if (height > 0) {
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
            val uri = checkNotNull(contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
                put("_display_name", "SmartGallery_${System.currentTimeMillis()}.mp4")
                put("mime_type", "video/mp4"); put("relative_path", "Movies/Smart Gallery"); put("is_pending",1)
            }))
            try {
                checkNotNull(contentResolver.openOutputStream(uri)).use { stream -> output.inputStream().use { it.copyTo(stream) } }
                check(contentResolver.update(uri,ContentValues().apply { put("is_pending",0) },null,null)==1)
            } catch (e: Exception) { contentResolver.delete(uri,null,null); throw e }
        }
    } finally { output.delete() }
}
