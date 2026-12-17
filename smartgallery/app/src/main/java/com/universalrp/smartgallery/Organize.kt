package com.universalrp.smartgallery

import android.content.*
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import kotlinx.coroutines.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

internal fun validSegment(name: String) = name.isNotBlank() && !name.startsWith('.') && name.length <= 120 &&
    name.none { it.code < 32 || it in "/\\:*?\"<>|" }

@androidx.annotation.RequiresApi(29)
internal fun ContentResolver.organize(s: Shot, action: String, name: String) {
    val path = if ('/' in name) name else "Pictures/$name/"
    val values = ContentValues()
    if (action == "rename") values.put("_display_name", name + s.name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" })
    else values.put("relative_path", path)
    if (action != "copy") {
        check(update(s.uri, values, null, null) == 1)
        return
    }
    values.put("_display_name", s.name)
    values.put("mime_type", s.type)
    values.put("is_pending", 1)
    val base = if (s.video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val dest = checkNotNull(insert(base, values))
    try {
        checkNotNull(openInputStream(s.uri)).use { input ->
            checkNotNull(openOutputStream(dest)).use { check(input.copyTo(it) == s.bytes) }
        }
        check(update(dest, ContentValues().apply { put("is_pending", 0) }, null, null) == 1)
    } catch (e: Exception) { delete(dest, null, null); throw e }
}

@Composable internal fun MainActivity.SelectionBar(chosen: List<Shot>, albums: List<Shot>, bin: Boolean, selectAll: () -> Unit, invert: () -> Unit, clear: () -> Unit, done: () -> Unit) {
    var action by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var compare by remember { mutableStateOf(false) }
    var studio by remember { mutableStateOf(false) }
    var pdf by remember { mutableStateOf(false) }
    if (pdf && Build.VERSION.SDK_INT >= 29) PdfDialog(chosen) { pdf=false }
    var tags by remember { mutableStateOf(false) }
    if (studio) Studio(chosen) { studio = false; done() }
    if (tags) TagEditor(chosen) { tags = false; done() }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val failed = tr("Operation unavailable", "செயல்படுத்த இயலவில்லை")
    fun error() = Toast.makeText(this, failed, Toast.LENGTH_LONG).show()
    fun perform() {
        if (Build.VERSION.SDK_INT < 29) return
        val op = action; val target = name.trim(); val batch = chosen; action = ""
        busy = true
        scope.launch {
            val count = withContext(Dispatchers.IO) { batch.count { runCatching { contentResolver.organize(it, op, target) }.isSuccess } }
            Toast.makeText(this@SelectionBar, "$count / ${batch.size} OK", Toast.LENGTH_LONG).show()
            busy = false; done()
        }
    }
    val write = rememberLauncherForActivityResult(StartIntentSenderForResult()) {
        if (it.resultCode == android.app.Activity.RESULT_OK) perform()
    }
    val trash = rememberLauncherForActivityResult(StartIntentSenderForResult()) {
        if (it.resultCode == android.app.Activity.RESULT_OK) { rememberBinEvent(chosen.map { it.id }, bin); done() }
    }
    if (compare && chosen.size == 2) Compare(chosen) { compare = false }
    if (busy) { LinearProgressIndicator(Modifier.fillMaxWidth()); return }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(clear) { Text("×  ${chosen.size}") }
        if (chosen.size > 2000) Text(tr("Use batches of 2000 for Android permissions","2000 வரை தேர்வு செய்யவும்"))
        if (Build.VERSION.SDK_INT >= 30 && chosen.size <= 2000) OutlinedButton({
            runCatching { trash.launch(IntentSenderRequest.Builder(MediaStore.createTrashRequest(contentResolver, chosen.map { it.uri }, !bin)).build()) }.onFailure { error() }
        }) { Text(if (bin) tr("Restore", "மீட்டெடு") else tr("Trash", "குப்பை")) }
        TextButton(selectAll) { Text(tr("Select all","அனைத்தும்")) }
        TextButton(clear) { Text(tr("Deselect all","நீக்கு")) }
        TextButton(invert) { Text(tr("Invert","எதிர்மாற்று")) }
        if (!bin && chosen.size == 1) TextButton({
            val item=chosen.single(); getSharedPreferences("covers",0).edit().putString(item.folder,item.id).apply(); done()
        }) { Text(tr("Set album cover","அட்டைப்படம்")) }
        if (!bin) {
            if (chosen.size == 2 && chosen.none { it.video }) OutlinedButton({ compare = true }) { Text(tr("Compare", "ஒப்பிடு")) }
            if (Build.VERSION.SDK_INT >= 29 && chosen.none { it.video }) OutlinedButton({ studio = true }) { Text(tr("Studio", "ஸ்டுடியோ")) }
            if (Build.VERSION.SDK_INT >= 29 && chosen.size in 1..50 && chosen.none { it.video }) OutlinedButton({ pdf=true }) { Text("PDF") }
            OutlinedButton({ tags = true }) { Text(tr("Tags", "குறிச்சொற்கள்")) }
            if (Build.VERSION.SDK_INT >= 29) OutlinedButton({ action = "copy"; name = "" }) { Text(tr("Copy", "நகல்")) }
            if (Build.VERSION.SDK_INT >= 30 && chosen.size <= 2000) {
                OutlinedButton({ action = "move"; name = "" }) { Text(tr("Move", "நகர்த்து")) }
                if (chosen.size == 1) OutlinedButton({ action = "rename"; name = chosen.first().name.substringBeforeLast('.') }) { Text(tr("Rename", "பெயர் மாற்று")) }
            }
            OutlinedButton({
                val share = Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(chosen.map { it.uri }))
                startActivity(Intent.createChooser(share, null))
            }) { Text(tr("Share", "பகிர்")) }
        }
    }
    if (action.isNotEmpty() && !busy) {
        val paths = remember(albums) { albums.mapNotNull { it.path }.distinct().filter { it.startsWith("Pictures/") || it.startsWith("DCIM/") }.sorted() }
        val rename = action == "rename"
        AlertDialog({ action = "" }, title = { Text(if (rename) tr("Rename file", "பெயர் மாற்று") else tr("Choose or create album", "ஆல்பம் தேர்வு / உருவாக்கு")) },
            text = { Column {
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(if (rename) tr("Name without extension", "கோப்புப் பெயர்") else tr("New album in Pictures", "புதிய ஆல்பம்")) })
                if (!rename) Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                    paths.forEach { path -> TextButton({ name = path }) { Text(path) } }
                }
            } }, confirmButton = { TextButton({
                if (action == "copy") perform() else if (Build.VERSION.SDK_INT >= 30) runCatching {
                    write.launch(IntentSenderRequest.Builder(MediaStore.createWriteRequest(contentResolver, chosen.map { it.uri })).build())
                }.onFailure { error() }
            }, enabled = validSegment(name.trim()) || (!rename && name in paths)) { Text(if (action == "copy") tr("Copy", "நகல்") else tr("Confirm", "உறுதி")) } },
            dismissButton = { TextButton({ action = "" }) { Text(tr("Cancel", "ரத்து")) } })
    }
}

@Composable private fun MainActivity.Compare(chosen: List<Shot>, close: () -> Unit) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                Row {
                    TextButton(close) { Text(tr("Close", "மூடு")) }
                    TextButton({ zoom = 1f; pan = Offset.Zero }) { Text(tr("Reset zoom", "மீட்டமை")) }
                }
                chosen.forEach { s ->
                    Box(Modifier.weight(1f).fillMaxWidth().graphicsLayer { clip = true }.pointerInput(Unit) {
                        detectTransformGestures { _, drag, scale, _ ->
                            zoom = (zoom * scale).coerceIn(1f, 8f)
                            val x = size.width * (zoom-1)/2; val y = size.height * (zoom-1)/2
                            pan = Offset((pan.x+drag.x).coerceIn(-x,x), (pan.y+drag.y).coerceIn(-y,y))
                        }
                    }) {
                        AsyncImage(s.uri, s.name, loader, Modifier.fillMaxSize().graphicsLayer {
                            scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y
                        })
                    }
                }
            }
        }
    }
}

@Composable internal fun CalendarPicker(days: List<LocalDate>, choose: (LocalDate?) -> Unit) {
    val months = remember(days) { days.groupBy { YearMonth.from(it) }.toSortedMap(reverseOrder()) }
    var month by remember { mutableStateOf<YearMonth?>(null) }
    AlertDialog({ choose(null) }, title = { Text(month?.toString() ?: tr("Calendar", "நாட்காட்டி")) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (month == null) months.forEach { (key, photos) ->
                TextButton({ month = key }) { Text("${key.format(DateTimeFormatter.ofPattern("MMMM yyyy"))} · ${photos.size}") }
            } else {
                TextButton({ month = null }) { Text(tr("All months", "அனைத்து மாதங்கள்")) }
                months[month].orEmpty().groupingBy { it }.eachCount().forEach { (date, count) ->
                    TextButton({ choose(date) }) { Text("${date.format(DateTimeFormatter.ofPattern("EEE, d MMM"))} · $count") }
                }
            }
        }
    }, confirmButton = { TextButton({ choose(null) }) { Text(tr("Cancel", "ரத்து")) } })
}
