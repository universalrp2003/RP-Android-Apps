package com.universalrp.smartgallery

import android.content.*
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.provider.MediaStore
import android.widget.VideoView
import android.widget.MediaController
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.request.ImageRequest
import coil.size.Scale
import kotlinx.coroutines.*

@Composable internal fun ColumnScope.Viewer(items: List<Shot>, index: Int, starred: Boolean, open: (String?) -> Unit,
    star: () -> Unit, trash: () -> Unit, refresh: () -> Unit) {
    val shot = items[index]
    val host = androidx.activity.compose.LocalActivity.current as MainActivity
    val strip = rememberLazyListState(index)
    LaunchedEffect(index) { strip.animateScrollToItem((index - 2).coerceAtLeast(0)) }
    key(shot) {
        var edit by remember { mutableStateOf(false) }
        var info by remember { mutableStateOf(false) }
        var zoom by remember { mutableFloatStateOf(1f) }
        var error by remember { mutableStateOf(false) }
        val bitmap by produceState<Bitmap?>(null, shot) {
            if (!shot.video) {
                val request = ImageRequest.Builder(host).data(shot.uri).allowHardware(false)
                    .size(3072, 3072).scale(Scale.FIT).build()
                value = (host.loader.execute(request).drawable as? BitmapDrawable)?.bitmap
                error = value == null
            }
        }
        if (edit && bitmap != null) {
            Editor(bitmap!!, { edit = false }, refresh)
        } else {
            BackHandler(zoom > 1f) { zoom = 1f }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ open(null) }) { Icon(Icons.Default.ArrowBack, tr("Back", "பின்")) }
                Column(Modifier.weight(1f)) {
                    Text("${shot.date}   ·   ${index + 1} / ${items.size}")
                    Text(shot.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                }
                IconButton({ info = true }) { Icon(Icons.Default.Info, tr("Details", "விவரம்")) }
            }
            if (info) AlertDialog({ info = false }, confirmButton = { TextButton({ info = false }) { Text("OK") } },
                title = { Text(shot.name) }, text = { Text("${shot.album}\n${shot.type}\n${android.text.format.Formatter.formatFileSize(host, shot.bytes)}\n${shot.date}") })
            Box(Modifier.fillMaxWidth().weight(1f), Alignment.Center) {
                when {
                    error -> Text(tr("Cannot display this file", "கோப்பைக் காட்ட முடியவில்லை"))
                    shot.video -> AndroidView(factory = { context -> VideoView(context).apply {
                        setVideoURI(shot.uri)
                        setMediaController(MediaController(context))
                        setOnPreparedListener { seekTo(1) }
                        setOnErrorListener { _, _, _ -> error = true; true }
                    } }, onRelease = { it.stopPlayback() }, update = {})
                    bitmap != null -> ViewerBitmap(bitmap!!, shot.name, "photo", zoom, { zoom = it }, false) { delta ->
                        items.getOrNull(index + delta)?.let { open(it.id) }
                    }
                    else -> CircularProgressIndicator()
                }
            }
            LazyRow(state = strip, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(items, key = { it.id }) { entry ->
                    val shape = RoundedCornerShape(10.dp)
                    Cover(entry, Modifier.size(54.dp).then(if (entry == shot) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
                        .clip(shape).clickable { open(entry.id) })
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                IconButton({
                    val send = Intent(Intent.ACTION_SEND).setType(shot.type).putExtra(Intent.EXTRA_STREAM, shot.uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    host.startActivity(Intent.createChooser(send, null))
                }) { Icon(Icons.Default.Share, tr("Share", "பகிர்")) }
                IconToggleButton(starred, { star() }) {
                    Icon(if (starred) Icons.Default.Favorite else Icons.Default.FavoriteBorder, tr("Favourite", "விருப்பம்"))
                }
                if (bitmap != null && Build.VERSION.SDK_INT >= 29) IconButton({ edit = true }) { Icon(Icons.Default.Edit, tr("Edit", "திருத்து")) }
                if (Build.VERSION.SDK_INT >= 30) IconButton(trash) { Icon(Icons.Default.Delete, tr("Move to trash", "குப்பைக்கு நகர்த்து")) }
            }
        }
    }
}

internal data class Adjust(val turns: Int = 0, val flip: Boolean = false, val square: Boolean = false,
    val light: Float = 0f, val saturation: Float = 1f)

internal fun Adjust.render(source: Bitmap): Bitmap {
    val side = minOf(source.width, source.height)
    val w = if (square) side else source.width
    val h = if (square) side else source.height
    val target = Bitmap.createBitmap(if (turns % 2 == 0) w else h, if (turns % 2 == 0) h else w, Bitmap.Config.ARGB_8888)
    val matrix = ColorMatrix().apply {
        setSaturation(saturation)
        array[4] = light; array[9] = light; array[14] = light
    }
    Canvas(target).apply {
        drawColor(Color.BLACK)
        translate(width / 2f, height / 2f)
        rotate(90f * turns)
        if (flip) scale(-1f, 1f)
        drawBitmap(source, -source.width / 2f, -source.height / 2f, Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        })
    }
    return target
}

@androidx.annotation.RequiresApi(29)
internal fun ContentResolver.saveCopy(bitmap: Bitmap): android.net.Uri {
    val values = ContentValues().apply {
        put("_display_name", "SmartGallery_${System.currentTimeMillis()}.jpg")
        put("mime_type", "image/jpeg")
        put("relative_path", "Pictures/Smart Gallery")
        put("is_pending", 1)
    }
    val uri = checkNotNull(insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
    try {
        checkNotNull(openOutputStream(uri)).use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
        check(update(uri, ContentValues().apply { put("is_pending", 0) }, null, null) == 1)
        return uri
    } catch (e: Exception) {
        delete(uri, null, null)
        throw e
    }
}

@Composable private fun ColumnScope.Editor(source: Bitmap, close: () -> Unit, refresh: () -> Unit) {
    val context = LocalContext.current
    var adjust by remember { mutableStateOf(Adjust()) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val saved = tr("Copy saved in Pictures/Smart Gallery", "நகல் சேமிக்கப்பட்டது")
    val failure = tr("Could not save copy", "நகலைச் சேமிக்க முடியவில்லை")
    val small = remember(source) {
        val scale = minOf(1f, 900f / maxOf(source.width, source.height))
        Bitmap.createScaledBitmap(source, (source.width * scale).toInt().coerceAtLeast(1), (source.height * scale).toInt().coerceAtLeast(1), true)
    }
    val preview by produceState(small, adjust) {
        val spec = adjust
        value = withContext(Dispatchers.Default) { spec.render(small) }
    }
    BackHandler { if (!busy) close() }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        IconButton(close, enabled = !busy) { Icon(Icons.Default.Close, tr("Cancel", "ரத்து")) }
        TextButton({ adjust = Adjust() }) { Text(tr("Reset", "மீட்டமை")) }
        Button({
            if (Build.VERSION.SDK_INT >= 29) {
                val spec = adjust
                busy = true
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { runCatching { context.contentResolver.saveCopy(spec.render(source)) }.isSuccess }
                    busy = false
                    Toast.makeText(context, if (ok) saved else failure, Toast.LENGTH_LONG).show()
                    if (ok) { refresh(); close() }
                }
            }
        }, enabled = !busy && Build.VERSION.SDK_INT >= 29) { Text(tr("Save copy", "நகல் சேமி")) }
    }
    Image(preview.asImageBitmap(), null, Modifier.weight(1f).fillMaxWidth())
    Column(Modifier.heightIn(max = 250.dp).verticalScroll(rememberScrollState())) {
        Text(tr("JPEG · up to 3072 px · transparency becomes black", "JPEG · அதிகபட்சம் 3072 px · வெளிப்படை பகுதிகள் கருப்பாகும்"), style = MaterialTheme.typography.labelSmall)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            TextButton({ adjust = adjust.copy(turns = (adjust.turns + 1) % 4) }) { Text(tr("Rotate", "சுழற்று")) }
            TextButton({ adjust = adjust.copy(flip = !adjust.flip) }) { Text(tr("Flip", "புரட்டு")) }
            FilterChip(adjust.square, { adjust = adjust.copy(square = !adjust.square) }, { Text(tr("Square crop", "சதுரம்")) })
        }
        Text(tr("Brightness", "ஒளிர்வு"))
        Slider(adjust.light, { adjust = adjust.copy(light = it) }, valueRange = -100f..100f)
        Text(tr("Saturation", "வண்ணச் செறிவு"))
        Slider(adjust.saturation, { adjust = adjust.copy(saturation = it) }, valueRange = 0f..2f)
    }
}
