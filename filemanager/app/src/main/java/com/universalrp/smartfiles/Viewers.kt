package com.universalrp.smartfiles

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalrp.smartfiles.core.Category
import com.universalrp.smartfiles.core.Names
import com.universalrp.smartfiles.core.TextFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale

// The built-in viewers. A tap on a picture, a song or a text file opens it here, inside the
// app; nothing is handed to another app unless the person presses "Open with". The video
// player is in VideoScreen.kt.

/** The files of the same folder that the same viewer shows, in the order of their names. */
fun neighbours(file: File, hidden: Boolean, accept: (String) -> Boolean): List<File> {
    val all = try { file.parentFile?.listFiles() } catch (e: SecurityException) { null } ?: return listOf(file)
    val list = all.filter { it.isFile && visibleInList(it.name, hidden) && accept(it.name) }.sortedWith { a, b -> Names.natural(a.name, b.name) }
    return if (list.any { it.path == file.path }) list else listOf(file)
}

@Composable
private fun StepRow(index: Int, count: Int, middle: String, onStep: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onStep(-1) }, enabled = index > 0, modifier = Modifier.testTag("viewPrevious")) {
            Icon(painterResource(R.drawable.ic_previous), contentDescription = tr("முந்தையது", "Previous"))
        }
        Text(
            (if (count > 1 && index >= 0) "${index + 1} / $count · " else "") + middle,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).testTag("viewPlace"),
        )
        IconButton(onClick = { onStep(1) }, enabled = index >= 0 && index < count - 1, modifier = Modifier.testTag("viewNext")) {
            Icon(painterResource(R.drawable.ic_next), contentDescription = tr("அடுத்தது", "Next"))
        }
    }
}

// ---------------------------------------------------------------- pictures

@Composable
fun PictureScreen(start: File) {
    BackToPrevious()
    val context = LocalContext.current
    var file by remember(start) { mutableStateOf(start) }
    val hidden = ui.showHidden
    val list by produceState(listOf(start), start, hidden) {
        value = withContext(Dispatchers.IO) { neighbours(start, hidden) { Names.category(it) == Category.IMAGE && Thumbs.supports(Names.extension(it)) } }
    }
    // Read no larger than twice the screen, and never above 4096 points on its longer side; a camera photo is far larger.
    val px = remember { context.resources.displayMetrics.let { maxOf(it.widthPixels, it.heightPixels) * 2 }.coerceIn(2048, 4096) }
    var picture by remember { mutableStateOf<Thumbs.Full?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(file) {
        picture = null
        failed = false
        val read = withContext(Dispatchers.IO) { Thumbs.full(file.path, px) }
        picture = read
        failed = read == null
    }
    var zoom by remember(file) { mutableFloatStateOf(1f) }
    var shift by remember(file) { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    fun held(to: Offset, at: Float): Offset {
        val x = box.width * (at - 1f) / 2f
        val y = box.height * (at - 1f) / 2f
        return Offset(to.x.coerceIn(-x, x), to.y.coerceIn(-y, y))
    }
    val index = list.indexOfFirst { it.path == file.path }
    Column(Modifier.fillMaxSize()) {
        Bar(file.name, onBack = { ui.pop() }) {
            BarIcon(R.drawable.ic_open_with, tr("வேறு செயலியில் திற", "Open with"), "viewOpenWith") { openOutside(context, file, choose = true) }
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().background(Color.Black).clipToBounds().onSizeChanged { box = it }
                .pointerInput(file) {
                    detectTransformGestures { _, pan, change, _ ->
                        val next = (zoom * change).coerceIn(1f, 8f)
                        zoom = next
                        shift = if (next == 1f) Offset.Zero else held(shift + pan, next)
                    }
                }
                .pointerInput(file) {
                    detectTapGestures(onDoubleTap = {
                        if (zoom > 1f) { zoom = 1f; shift = Offset.Zero } else zoom = 2.5f
                    })
                },
            contentAlignment = Alignment.Center,
        ) {
            val shown = picture
            when {
                shown != null -> Image(
                    shown.bitmap.asImageBitmap(), contentDescription = file.name, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = zoom, scaleY = zoom, translationX = shift.x, translationY = shift.y).testTag("pictureShown"),
                )
                failed -> Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(tr("இந்தப் படத்தை இங்கே காட்ட முடியவில்லை.", "This picture cannot be shown here."), color = Color.White, modifier = Modifier.testTag("pictureFailed"))
                    Button(onClick = { openOutside(context, file, choose = true) }) { Text(tr("வேறு செயலியில் திற", "Open with another app")) }
                }
                else -> Text(tr("படிக்கிறது…", "Reading…"), color = Color.White)
            }
        }
        val shown = picture
        StepRow(index, list.size, (if (shown != null) "${shown.width} × ${shown.height} · " else "") + Names.size(file.length())) { step ->
            list.getOrNull(index + step)?.let { file = it }
        }
        // A remote control has no two fingers: these two buttons do what pinching does.
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.Center) {
            TextButton(onClick = { zoom = (zoom / 1.5f).coerceAtLeast(1f); shift = if (zoom == 1f) Offset.Zero else held(shift, zoom) }, enabled = zoom > 1f, modifier = Modifier.testTag("pictureSmaller")) {
                Text(tr("சிறிதாக்கு", "Smaller"))
            }
            Spacer(Modifier.width(12.dp))
            TextButton(onClick = { zoom = (zoom * 1.5f).coerceAtMost(8f) }, enabled = shown != null && zoom < 8f, modifier = Modifier.testTag("pictureLarger")) {
                Text(tr("பெரிதாக்கு", "Larger"))
            }
        }
    }
}

// ---------------------------------------------------------------- audio

/** Plays one file with the phone's own decoder. Everything here runs on the screen's thread. */
private class SoundPlayer(context: Context) {
    var ready by mutableStateOf(false)
    var playing by mutableStateOf(false)
    var failed by mutableStateOf(false)
    /** Counts the songs that played to their end, so the screen can go on to the next one. */
    var ended by mutableIntStateOf(0)
    var length by mutableIntStateOf(0)
    private var media: MediaPlayer? = null
    private val audio = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    // When a call or another player takes the sound, this one pauses and stays paused.
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { change -> if (change != AudioManager.AUDIOFOCUS_GAIN) pause() }.build()

    fun load(path: String) {
        close()
        failed = false
        length = 0
        val player = MediaPlayer()
        media = player
        try {
            player.setAudioAttributes(attributes)
            player.setOnPreparedListener {
                if (media === player) {
                    ready = true
                    length = player.duration.coerceAtLeast(0)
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
            player.prepareAsync()
        } catch (e: Exception) {
            failed = true
        }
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

fun playTime(ms: Int): String {
    val seconds = ms / 1000
    return if (seconds >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    else String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
}

@Composable
fun SoundScreen(start: File) {
    BackToPrevious()
    val context = LocalContext.current
    var file by remember(start) { mutableStateOf(start) }
    val hidden = ui.showHidden
    val list by produceState(listOf(start), start, hidden) {
        value = withContext(Dispatchers.IO) { neighbours(start, hidden) { isPlayable(it) } }
    }
    val player = remember { SoundPlayer(context) }
    DisposableEffect(Unit) { onDispose { player.close() } }
    LaunchedEffect(file) { player.load(file.path) }
    var position by remember { mutableIntStateOf(0) }
    var dragged by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(file, player.ready) {
        position = 0
        while (player.ready) {
            if (dragged == null) position = player.position()
            delay(400)
        }
    }
    // The sound stops when the app leaves the screen: this player has no part that runs in the background.
    val onScreen = ui.shown
    LaunchedEffect(onScreen) { if (!onScreen) player.pause() }
    val index = list.indexOfFirst { it.path == file.path }
    val ended = player.ended
    LaunchedEffect(ended) {
        if (ended > 0) {
            val next = list.getOrNull(index + 1)
            if (index >= 0 && next != null) file = next else position = player.length
        }
    }
    Column(Modifier.fillMaxSize()) {
        Bar(tr("ஒலி இயக்கி", "Audio player"), onBack = { ui.pop() }) {
            BarIcon(R.drawable.ic_open_with, tr("வேறு செயலியில் திற", "Open with"), "viewOpenWith") { player.pause(); openOutside(context, file, choose = true) }
        }
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Badge(R.drawable.ic_audio, badgeColor(Category.AUDIO), 96.dp)
            Spacer(Modifier.height(18.dp))
            Text(file.name, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("soundTitle"))
            Text(Names.size(file.length()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (player.failed) {
                Spacer(Modifier.height(14.dp))
                Text(tr("இந்தக் கோப்பை இங்கே இயக்க முடியவில்லை.", "This file cannot be played here."), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("soundFailed"))
                Button(onClick = { openOutside(context, file, choose = true) }, modifier = Modifier.padding(top = 8.dp)) { Text(tr("வேறு செயலியில் திற", "Open with another app")) }
            }
        }
        val length = player.length.coerceAtLeast(1)
        Slider(
            value = (dragged ?: position.toFloat()).coerceIn(0f, length.toFloat()),
            onValueChange = { dragged = it },
            onValueChangeFinished = { dragged?.let { player.seek(it.toInt()); position = it.toInt() }; dragged = null },
            valueRange = 0f..length.toFloat(), enabled = player.ready,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).testTag("soundSeek"),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Text(playTime((dragged ?: position.toFloat()).toInt()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).testTag("soundPosition"))
            Text(if (player.ready) playTime(player.length) else "", style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("soundLength"))
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { list.getOrNull(index - 1)?.let { file = it } }, enabled = index > 0, modifier = Modifier.size(56.dp).testTag("soundPrevious")) {
                Icon(painterResource(R.drawable.ic_previous), contentDescription = tr("முந்தைய பாடல்", "Previous"), modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.width(20.dp))
            FilledIconButton(
                onClick = { if (player.playing) player.pause() else player.play() }, enabled = player.ready,
                modifier = Modifier.size(72.dp).testTag(if (player.playing) "soundPause" else "soundPlay"),
            ) {
                Icon(
                    painterResource(if (player.playing) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = if (player.playing) tr("இடைநிறுத்து", "Pause") else tr("இயக்கு", "Play"), modifier = Modifier.size(40.dp),
                )
            }
            Spacer(Modifier.width(20.dp))
            IconButton(onClick = { list.getOrNull(index + 1)?.let { file = it } }, enabled = index >= 0 && index < list.size - 1, modifier = Modifier.size(56.dp).testTag("soundNext")) {
                Icon(painterResource(R.drawable.ic_next), contentDescription = tr("அடுத்த பாடல்", "Next"), modifier = Modifier.size(32.dp))
            }
        }
        Text(
            (if (list.size > 1 && index >= 0) "${index + 1} / ${list.size} · " else "") +
                tr("இந்தப் பக்கம் திறந்திருக்கும் வரை இயங்கும்; அடுத்த பாடல் தானாகத் தொடங்கும்.", "Plays while this page is open; the next song of the folder starts by itself."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp).testTag("soundNote"),
        )
    }
}

// ---------------------------------------------------------------- text

private enum class WordsAsk { LEAVE, CHANGED }

@Composable
fun WordsScreen(file: File) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loaded by remember(file) { mutableStateOf<TextFiles.Loaded?>(null) }
    var failed by remember(file) { mutableStateOf(false) }
    var text by remember(file) { mutableStateOf("") }
    var editing by remember(file) { mutableStateOf(false) }
    var dirty by remember(file) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<WordsAsk?>(null) }
    LaunchedEffect(file) {
        val got = withContext(Dispatchers.IO) { try { TextFiles.load(file) } catch (e: IOException) { null } }
        loaded = got
        failed = got == null
        text = got?.text ?: ""
    }

    fun save(force: Boolean, thenLeave: Boolean) {
        val was = loaded ?: return
        if (busy) return
        busy = true
        val content = text
        scope.launch {
            // Null: could not be written. False: something else has written the file meanwhile.
            val result: Any? = withContext(Dispatchers.IO) {
                try {
                    if (!force && !TextFiles.unchanged(file, was)) false
                    else {
                        TextFiles.save(file, content, was.bom, was.crlf)
                        TextFiles.load(file)
                    }
                } catch (e: IOException) { null }
            }
            busy = false
            when (result) {
                is TextFiles.Loaded -> {
                    loaded = result
                    dirty = false
                    editing = false
                    Hub.rescan(listOf(file.path))
                    Hub.filesChanged()
                    ui.message = tr("சேமிக்கப்பட்டது", "Saved")
                    if (thenLeave) ui.pop()
                }
                false -> ask = WordsAsk.CHANGED
                else -> ui.message = tr("சேமிக்க முடியவில்லை. பழைய கோப்பு அப்படியே உள்ளது.", "Could not save. The old file is as it was.")
            }
        }
    }

    fun leave() {
        if (editing && dirty) ask = WordsAsk.LEAVE else ui.pop()
    }
    BackHandler { leave() }

    val now = loaded
    Column(Modifier.fillMaxSize()) {
        Bar(file.name, onBack = { leave() }) {
            if (editing) {
                BarIcon(R.drawable.ic_done, tr("சேமி", "Save"), "textSave") { if (dirty) save(force = false, thenLeave = false) else editing = false }
            } else if (now != null) {
                if (now.readOnly == null) BarIcon(R.drawable.ic_edit, tr("திருத்து", "Edit"), "textEdit") { editing = true }
                BarIcon(R.drawable.ic_copy, tr("அனைத்தையும் நகலெடு", "Copy all"), "textCopy") {
                    copyText(context, text)
                    ui.message = tr("உரை நகலெடுக்கப்பட்டது", "The text was copied")
                }
                BarIcon(R.drawable.ic_open_with, tr("வேறு செயலியில் திற", "Open with"), "viewOpenWith") { openOutside(context, file, choose = true) }
            }
        }
        when {
            failed -> Text(tr("இந்தக் கோப்பைப் படிக்க முடியவில்லை.", "This file could not be read."), modifier = Modifier.padding(24.dp).testTag("textFailed"), color = MaterialTheme.colorScheme.error)
            now == null -> Text(tr("படிக்கிறது…", "Reading…"), modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> {
                val why = when (now.readOnly) {
                    TextFiles.ReadOnly.TOO_LARGE -> tr(
                        "இது ${Names.size(TextFiles.EDIT_LIMIT.toLong())} ஐ விடப் பெரியது; இங்கே பார்க்கலாம், திருத்த முடியாது.",
                        "This file is larger than ${Names.size(TextFiles.EDIT_LIMIT.toLong())}; it can be read here but not changed.",
                    ) + if (now.cut) tr(" முதல் ${Names.size(TextFiles.VIEW_LIMIT.toLong())} மட்டும் காட்டப்படுகிறது.", " Only the first ${Names.size(TextFiles.VIEW_LIMIT.toLong())} are shown.") else ""
                    TextFiles.ReadOnly.NOT_UTF8 -> tr(
                        "இது சாதாரண (UTF-8) உரை அல்ல. முடிந்தவரை காட்டப்படுகிறது; சேமிப்பதால் கோப்பு கெடாமல் இருக்க, இங்கே திருத்த முடியாது.",
                        "This is not plain (UTF-8) text. It is shown as well as it can be; so that saving cannot damage the file, it cannot be changed here.",
                    )
                    null -> null
                }
                if (why != null) Text(why, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp).testTag("textReadOnly"))
                val style = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontFamily = FontFamily.Monospace, fontSize = 15.sp, lineHeight = 22.sp)
                if (editing) {
                    BasicTextField(
                        value = text, onValueChange = { text = it; dirty = true }, textStyle = style,
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).testTag("textField"),
                    )
                } else {
                    // Line by line, so that a long log opens at once and scrolls without waiting.
                    val lines = remember(text) { text.split('\n') }
                    LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("textShown")) {
                        items(lines.size) { at -> Text(lines[at].ifEmpty { " " }, style = style, modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)) }
                    }
                }
            }
        }
    }

    when (ask) {
        WordsAsk.LEAVE -> AlertDialog(
            onDismissRequest = { ask = null },
            title = { Text(tr("மாற்றங்களைச் சேமிக்கவா?", "Save the changes?")) },
            text = { Text(file.name) },
            confirmButton = {
                Column(Modifier.fillMaxWidth()) {
                    TextButton(onClick = { ask = null; save(force = false, thenLeave = true) }, modifier = Modifier.testTag("textLeaveSave")) { Text(tr("சேமி", "Save")) }
                    TextButton(onClick = { ask = null; ui.pop() }, modifier = Modifier.testTag("textDiscard")) { Text(tr("சேமிக்காமல் வெளியேறு", "Leave without saving"), color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { ask = null }, modifier = Modifier.testTag("textStay")) { Text(tr("திருத்துவதைத் தொடர்", "Keep editing")) }
                }
            },
        )
        WordsAsk.CHANGED -> AlertDialog(
            onDismissRequest = { ask = null },
            title = { Text(tr("கோப்பு வேறு இடத்தில் மாறியுள்ளது", "The file was changed elsewhere")) },
            text = { Text(tr(
                "இங்கே திறந்த பிறகு, வேறொன்று இந்தக் கோப்பை மாற்றியுள்ளது. இப்போது சேமித்தால் அந்த மாற்றம் அழியும்.",
                "After it was opened here, something else changed this file. Saving now replaces that change.",
            ), modifier = Modifier.testTag("textChanged")) },
            confirmButton = { TextButton(onClick = { ask = null; save(force = true, thenLeave = false) }, modifier = Modifier.testTag("textForce")) { Text(tr("இருந்தாலும் சேமி", "Save anyway"), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { ask = null }) { Text(tr("ரத்து", "Cancel")) } },
        )
        null -> {}
    }
}
