package com.universalrp.smartgallery

import android.content.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color as Swatch
import android.graphics.Canvas
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.unit.Dp
import java.io.File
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
import androidx.compose.foundation.pager.*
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.request.ImageRequest
import coil.size.Scale
import kotlinx.coroutines.*

@Composable internal fun ColumnScope.Viewer(items: List<Shot>, index: Int, restoring: Boolean, starred: Boolean, open: (String?) -> Unit,
    star: () -> Unit, trash: () -> Unit, refresh: () -> Unit) {
    val shot = items[index]
    val host = androidx.activity.compose.LocalActivity.current as MainActivity
    val pager = key(items) { rememberPagerState(initialPage = index) { items.size } }
    val latestOpen by rememberUpdatedState(open)
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { page -> items.getOrNull(page)?.let { latestOpen(it.id) } }
    }
    val strip = rememberLazyListState(index)
    LaunchedEffect(index) { strip.animateScrollToItem((index - 2).coerceAtLeast(0)) }
    val scope = rememberCoroutineScope()
    val prefs = remember { host.getSharedPreferences("gallery", 0) }
    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(playing, shot) {
        if (playing) {
            delay(prefs.getInt("interval", 4) * 1000L)
            val next = (1 until items.size).asSequence().map { items[(index + it) % items.size] }.firstOrNull { !it.video }
            if (next == null) playing = false else pager.scrollToPage(items.indexOf(next))
        }
    }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { playing = false }
    var edit by remember(shot) { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    var zoom by remember(shot) { mutableFloatStateOf(1f) }
    val bitmap by key(shot) {
        produceState<Bitmap?>(null, shot) {
            if (!shot.video) {
                val request = ImageRequest.Builder(host).data(shot.uri).allowHardware(false)
                    .memoryCacheKey("full:${shot.id}:${shot.modified}").size(3072, 3072).scale(Scale.FIT).build()
                value = (host.loader.execute(request).drawable as? BitmapDrawable)?.bitmap
            }
        }
    }
    var fullMovie by remember { mutableStateOf(false) }
    var hiddenControls by remember { mutableStateOf(false) }
    val immersive = host.pip || fullMovie || hiddenControls
    DisposableEffect(fullMovie) {
        if (fullMovie) host.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { host.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
    LaunchedEffect(shot) { if (!shot.video) fullMovie = false }
    DisposableEffect(immersive) {
        val previous = host.window.decorView.keepScreenOn
        if (prefs.getBoolean("awake",false)) host.window.decorView.keepScreenOn = true
        val bars = androidx.core.view.WindowCompat.getInsetsController(host.window, host.window.decorView)
        val mask = androidx.core.view.WindowInsetsCompat.Type.systemBars()
        if (immersive) {
            bars.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(mask)
        }
        onDispose { bars.show(mask); host.window.decorView.keepScreenOn = previous }
    }
    BackHandler(immersive) { hiddenControls = false; fullMovie = false }
    if (edit && bitmap != null) {
        Editor(shot, bitmap!!, { edit = false }, refresh)
    } else {
        BackHandler(zoom > 1f) { zoom = 1f }
        if (!immersive) Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ open(null) }) { Icon(Icons.Default.ArrowBack, tr("Back", "பின்")) }
            Column(Modifier.weight(1f)) {
                Text("${shot.date}   ·   ${index + 1} / ${items.size}")
                Text(shot.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
            }
            IconButton({ playing = false; info = true }) { Icon(Icons.Default.Info, tr("Details", "விவரம்")) }
            if (!shot.video && !restoring) host.WallpaperMenu(shot, refresh, bitmap, { playing = false }, {
                bitmap?.let { image -> scope.launch { host.cleanShare(image) } }
            })
        }
        if (info) PhotoDetails(shot, index, items.size, { info = false }) { page -> scope.launch { pager.scrollToPage(page) } }
        HorizontalPager(pager, Modifier.fillMaxWidth().weight(1f), beyondViewportPageCount = 1,
            userScrollEnabled = zoom == 1f, key = { items[it].id }) { page ->
            val entry = items[page]
            val active = index == page
            var error by remember(entry) { mutableStateOf(false) }
            val screen by produceState<Bitmap?>(null, entry) {
                if (!entry.video) {
                    val request = ImageRequest.Builder(host).data(entry.uri).allowHardware(false)
                        .memoryCacheKey("screen:${entry.id}:${entry.modified}").size(1440,1440).scale(Scale.FIT).build()
                    value = (host.loader.execute(request).drawable as? BitmapDrawable)?.bitmap
                    error = value == null
                }
            }
            val image = if (active && zoom > 1f) bitmap ?: screen else screen ?: bitmap.takeIf { active }
            val opacity by androidx.compose.animation.core.animateFloatAsState(
                if (playing && prefs.getBoolean("fade", true) && !active) 0f else 1f)
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = opacity }, Alignment.Center) {
                when {
                    entry.video && active -> host.Movie(entry, refresh, fullMovie, { fullMovie = !fullMovie }) {
                        val next = (index+1 until items.size).firstOrNull { items[it].video }
                        if (next != null) scope.launch { pager.scrollToPage(next) }
                    }
                    image != null -> ViewerBitmap(image, entry.name, if (active) "photo" else "neighbour",
                        if (active) zoom else 1f, { if (active) zoom = it }, prefs.getFloat("zoom",2.5f), { open(null) }) { hiddenControls = !hiddenControls }
                    error -> Text(tr("Cannot display this file", "கோப்பைக் காட்ட முடியவில்லை"))
                    else -> coil.compose.AsyncImage(remember(entry) {
                        ImageRequest.Builder(host).data(entry.uri).size(320).memoryCacheKey("${entry.id}:${entry.modified}").build()
                    }, null, host.loader, Modifier.fillMaxSize())
                }
            }
        }
        if (!immersive) LazyRow(state = strip, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items(items, key = { it.id }) { entry ->
                val shape = RoundedCornerShape(10.dp)
                Cover(entry, Modifier.size(54.dp).then(if (entry == shot) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
                    .clip(shape).clickable { playing = false; scope.launch { pager.scrollToPage(items.indexOf(entry)) } })
            }
        }
        if (!host.pip && hiddenControls && shot.video) TextButton({ hiddenControls = false; fullMovie = false }) { Text(tr("Show controls", "கட்டுப்பாடுகள்")) }
        if (!immersive && restoring) Button(trash, Modifier.fillMaxWidth()) { Text(tr("Restore", "மீட்டெடு")) }
        else if (!immersive) Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton({
                if (!shot.video && prefs.getBoolean("cleanShare",false)) {
                    bitmap?.let { image -> scope.launch { host.cleanShare(image) } }
                } else {
                val send = Intent(Intent.ACTION_SEND).setType(shot.type).putExtra(Intent.EXTRA_STREAM, shot.uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                host.startActivity(Intent.createChooser(send, null))
                }
            }) { Icon(Icons.Default.Share, tr("Share", "பகிர்")) }
            IconToggleButton(starred, { star() }) {
                Icon(if (starred) Icons.Default.Favorite else Icons.Default.FavoriteBorder, tr("Favourite", "விருப்பம்"))
            }
            if (!shot.video) IconButton({ playing = false; edit = true }, enabled = bitmap != null) { Icon(Icons.Default.Edit, tr("Edit", "திருத்து")) }
            if (!shot.video) {
                IconButton({ playing = !playing }, enabled = bitmap != null) { Icon(if (playing) Icons.Default.Close else Icons.Default.PlayArrow, tr("Slideshow", "படத் தொடர்")) }
            }
            IconButton({ playing=false;host.saveOriginal(shot,scope) }) { Icon(Icons.Default.Lock,tr("Encrypt original copy","அசல் நகல் பூட்டு")) }
            if (Build.VERSION.SDK_INT >= 30) IconButton({ playing = false; trash() }, enabled = !pager.isScrollInProgress) { Icon(Icons.Default.Delete, tr("Move to trash", "குப்பைக்கு நகர்த்து")) }
        }
    }
}

internal data class Adjust(val turns: Int = 0, val flip: Boolean = false, val square: Boolean = false,
    val light: Float = 0f, val saturation: Float = 1f, val contrast: Float = 1f, val warmth: Float = 0f,
    val tilt: Float = 0f, val cropX: ClosedFloatingPointRange<Float> = 0f..1f,
    val cropY: ClosedFloatingPointRange<Float> = 0f..1f, val caption: String = "", val ink: Int = Color.WHITE,
    val position: Offset = Offset(.5f,.5f), val font: Float = .08f, val strokes: List<Stroke> = emptyList(), val quad: List<Offset> = corners)

internal data class Stroke(val points: List<Offset>, val color: Int, val width: Float, val tool: Int, val strength: Float = .025f)

internal fun Adjust.render(source: Bitmap): Bitmap {
    val side = minOf(source.width, source.height)
    val w = if (square) side else source.width
    val h = if (square) side else source.height
    val target = Bitmap.createBitmap(if (turns % 2 == 0) w else h, if (turns % 2 == 0) h else w, Bitmap.Config.ARGB_8888)
    val matrix = ColorMatrix().apply {
        setSaturation(saturation)
        for (i in 0..14) array[i] *= contrast
        val bias = light + 128f * (1f - contrast)
        array[4] = bias + warmth; array[9] = bias; array[14] = bias - warmth
    }
    Canvas(target).apply {
        drawColor(Color.BLACK)
        if (quad != corners) {
            fun coords(ps: List<Offset>) = FloatArray(8) { if (it % 2 == 0) ps[it/2].x*width else ps[it/2].y*height }
            val warp = Matrix()
            if (warp.setPolyToPoly(coords(quad),0,coords(corners),0,4)) concat(warp)
        }
        translate(width / 2f, height / 2f)
        rotate(90f * turns + tilt)
        if (flip) scale(-1f, 1f)
        drawBitmap(source, -source.width / 2f, -source.height / 2f, Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        })
    }
    val left = (cropX.start * target.width).toInt().coerceAtMost(target.width - 1)
    val top = (cropY.start * target.height).toInt().coerceAtMost(target.height - 1)
    val result = Bitmap.createBitmap(target, left, top, ((cropX.endInclusive * target.width).toInt() - left).coerceAtLeast(1),
        ((cropY.endInclusive * target.height).toInt() - top).coerceAtLeast(1))
    Canvas(result).apply {
        val unit = minOf(width, height).toFloat()
        val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        for (line in strokes) {
            pen.color = line.color; pen.strokeWidth = line.width * unit
            pen.style = Paint.Style.STROKE
            val a = line.points.first(); val b = line.points.last()
            when (line.tool) {
                7, 8 -> privacy(result, line, pen)
                5 -> drawRect(minOf(a.x,b.x)*width, minOf(a.y,b.y)*height, maxOf(a.x,b.x)*width, maxOf(a.y,b.y)*height, pen)
                6 -> {
                    pen.style = Paint.Style.FILL; pen.color = Color.BLACK
                    drawRect(minOf(a.x,b.x)*width, minOf(a.y,b.y)*height, maxOf(a.x,b.x)*width, maxOf(a.y,b.y)*height, pen)
                }
                else -> {
                    val path = Path().apply { moveTo(a.x*width,a.y*height); line.points.forEach { lineTo(it.x*width,it.y*height) } }
                    drawPath(path, pen)
                }
            }
        }
        pen.style = Paint.Style.FILL; pen.color = ink; pen.textSize = unit * font; pen.textAlign = Paint.Align.CENTER
        pen.setShadowLayer(unit * .006f, 1f, 1f, Color.BLACK)
        caption.lines().forEachIndexed { i, text -> drawText(text, position.x*width, position.y*height + i*pen.fontSpacing, pen) }
    }
    return result
}

internal fun ContentResolver.saveCopy(bitmap: Bitmap, quality: Int = 95, targetKB: Int = 0, folder: android.net.Uri?=null): android.net.Uri {
    if(folder!=null)return newCopy(folder,"image/jpeg","jpg"){uri->checkNotNull(openOutputStream(uri)).use{bitmap.jpeg(it,quality,targetKB)}}
    val values = ContentValues().apply {
        put("_display_name", "SmartGallery_${System.currentTimeMillis()}.jpg")
        put("mime_type", "image/jpeg")
        put("relative_path", "Pictures/Smart Gallery")
        put("is_pending", 1)
    }
    val uri = checkNotNull(insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
    try {
        checkNotNull(openOutputStream(uri)).use { bitmap.jpeg(it, quality, targetKB) }
        check(update(uri, ContentValues().apply { put("is_pending", 0) }, null, null) == 1)
        return uri
    } catch (e: Exception) {
        delete(uri, null, null)
        throw e
    }
}

@Composable private fun ColumnScope.Editor(shot: Shot, source: Bitmap, close: () -> Unit, refresh: () -> Unit) {
    val context = LocalContext.current
    val history = remember { History() }
    var adjust by history
    var before by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val saved = tr("Copy saved in Pictures/Smart Gallery", "நகல் சேமிக்கப்பட்டது")
    val failure = tr("Could not save copy", "நகலைச் சேமிக்க முடியவில்லை")
    val small = remember(source) {
        val scale = minOf(1f, 900f / maxOf(source.width, source.height))
        Bitmap.createScaledBitmap(source, (source.width * scale).toInt().coerceAtLeast(1), (source.height * scale).toInt().coerceAtLeast(1), true)
    }
    var tool by remember { mutableIntStateOf(1) }
    val previewSpec = if (tool == 10) adjust.copy(quad=corners,cropX=0f..1f,cropY=0f..1f,caption="",strokes=emptyList()) else if (tool == 1) adjust.copy(cropX = 0f..1f, cropY = 0f..1f, caption = "", strokes = emptyList()) else adjust
    val preview by produceState(small, previewSpec) {
        value = withContext(Dispatchers.Default) { previewSpec.render(small) }
    }
    var keepDate by remember { mutableStateOf(false) }
    var keepCamera by remember { mutableStateOf(false) }
    var full by remember { mutableStateOf(false) }
    var quality by remember { mutableIntStateOf(95) }
    var target by remember { mutableIntStateOf(0) }
    var strength by remember { mutableFloatStateOf(.025f) }
    var brush by remember { mutableFloatStateOf(.015f) }
    var warning by remember { mutableStateOf(false) }
    val host = androidx.activity.compose.LocalActivity.current as MainActivity
    val destination=outputFolder()
    fun save(replace: Boolean) {
        if(busy)return
        val folder=if(Build.VERSION.SDK_INT<29)destination()?:return else null
        val spec = adjust
        val original = full
        val preserveDate = keepDate
        val preserveCamera = keepCamera
        val q = quality
        val kb = target
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val output = spec.render(if (original) host.original(shot, source) else source)
                    if (replace) host.overwrite(shot, output, preserveDate, preserveCamera) else context.contentResolver.saveCopy(output, q, kb,folder)
                }.isSuccess
            }
            busy = false
            Toast.makeText(context, if (!ok && original) "Full-resolution export failed. Try standard size." else if (!ok) failure else if (replace) "Original updated" else if(folder!=null) "Copy saved" else saved, Toast.LENGTH_LONG).show()
            if (ok) {
                host.loader.memoryCache?.clear()
                refresh(); close()
            }
        }
    }
    val permission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()) {
        if (it.resultCode == android.app.Activity.RESULT_OK) save(true)
    }
    if (warning) AlertDialog({ warning = false }, title = { Text(tr("Replace original?", "அசலை மாற்றவா?")) },
        text = { Text(tr("This permanently replaces the file with a flattened image at the selected resolution (standard: up to 3072 px). GPS, unselected metadata and transparency are lost. Save a copy first if needed.",
            "அசல், மெட்டாடேட்டா மற்றும் வெளிப்படைத்தன்மை இழக்கப்படும். அதிகபட்சம் 3072 px. முதலில் நகல் சேமிக்கவும்.")) },
        confirmButton = { TextButton({
            warning = false
            if (Build.VERSION.SDK_INT >= 30) runCatching {
                val request = MediaStore.createWriteRequest(context.contentResolver, listOf(shot.uri))
                permission.launch(androidx.activity.result.IntentSenderRequest.Builder(request).build())
            }.onFailure { Toast.makeText(context, failure, Toast.LENGTH_LONG).show() }
        }) { Text(tr("Replace", "மாற்று")) } }, dismissButton = { TextButton({ warning = false }) { Text(tr("Cancel", "ரத்து")) } })
    BackHandler { if (!busy) close() }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        IconButton(close, enabled = !busy) { Icon(Icons.Default.Close, tr("Cancel", "ரத்து")) }
        TextButton({ adjust = Adjust() }) { Text(tr("Reset", "மீட்டமை")) }
        if (Build.VERSION.SDK_INT >= 30 && shot.type in listOf("image/jpeg", "image/png")) {
            TextButton({ warning = true }, enabled = !busy) { Text(tr("Replace", "மாற்று")) }
        }
        Button({ save(false) }, enabled = !busy) { Text(tr("Save copy", "நகல் சேமி")) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        TextButton(history::undo,enabled = history.canUndo) { Text(tr("Undo edit","மீட்டெடு")) }
        TextButton(history::redo,enabled = history.canRedo) { Text(tr("Redo","மீண்டும்")) }
        Text(tr("Hold · Before","அசலைப் பார்க்க அழுத்தவும்"),Modifier.pointerInput(Unit) {
            detectTapGestures(onPress = {
                before = true; try { tryAwaitRelease() } finally { before = false }
            })
        }.padding(12.dp),color = MaterialTheme.colorScheme.primary)
    }
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(6.dp), contentAlignment = Alignment.Center) {
        val shown = if (before) small else preview
        val ratio = shown.width.toFloat() / shown.height
        val width = minOf(maxWidth, maxHeight * ratio)
        Image(shown.asImageBitmap(), null, Modifier.size(width, width / ratio).pointerInput(tool) {
            fun point(p: Offset) = Offset((p.x / size.width).coerceIn(0f,1f), (p.y / size.height).coerceIn(0f,1f))
            if (tool in 3..8) detectDragGestures(onDragStart = {
                if (tool == 3) adjust = adjust.copy(position = point(it))
                else adjust = adjust.copy(strokes = adjust.strokes + Stroke(listOf(point(it)), adjust.ink, brush, tool, strength))
            }) { change, _ ->
                change.consume()
                val p = point(change.position)
                if (tool == 3) adjust = adjust.copy(position = p)
                else adjust.strokes.lastOrNull()?.let { last ->
                    adjust = adjust.copy(strokes = adjust.strokes.dropLast(1) + last.copy(points = last.points + p))
                }
            }
        })
        if (!before && tool == 10) Quad(Modifier.size(width,width/ratio),adjust.quad) { adjust=adjust.copy(quad=it) }
        if (!before && tool == 1) CropFrame(Modifier.size(width, width / ratio), adjust) { adjust = it }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(tr("Transform", "மாற்றம்"), tr("Free crop", "விருப்ப வெட்டு"), tr("Adjust", "சீரமை"), tr("Text", "உரை"),
            tr("Draw", "வரை"), tr("Box", "பெட்டி"), tr("Redact", "மறை"), tr("Blur", "மங்கல்"),
            tr("Pixelate", "பிக்சல்"), tr("Export", "ஏற்றுமதி"), tr("Perspective", "கோணம்")).forEachIndexed { i, label ->
            FilterChip(tool == i, { tool = i }, { Text(label) })
        }
    }
    Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
        when (tool) {
            0 -> {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton({ adjust = adjust.copy(turns = (adjust.turns + 1) % 4) }) { Text(tr("Rotate", "சுழற்று")) }
                    TextButton({ adjust = adjust.copy(flip = !adjust.flip) }) { Text(tr("Flip", "புரட்டு")) }
                    FilterChip(adjust.square, { adjust = adjust.copy(square = !adjust.square) }, { Text(tr("Square crop", "சதுரம்")) })
                }
                Text(tr("Straighten", "சாய்வு")); Slider(adjust.tilt, { adjust = adjust.copy(tilt = it) }, valueRange = -45f..45f)
                TextButton({ tool = 9 }) { Text(tr("Resolution & compression", "அளவு மற்றும் சுருக்கம்")) }
            }
            1 -> {
                Text(tr("Drag corners or edges to resize · drag inside to move", "மூலைகளை இழுக்கவும் · உள்ளே இழுத்து நகர்த்தவும்"))
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton({ adjust = adjust.copy(cropX = 0f..1f, cropY = 0f..1f, square = false) }) { Text(tr("Full", "முழு")) }
                    for ((w,h) in listOf(1 to 1, 4 to 3, 3 to 4, 16 to 9, 9 to 16)) {
                        TextButton({
                            val ratio = (w.toFloat() / h) * preview.height / preview.width
                            val dx = minOf(1f, ratio) / 2; val dy = minOf(1f, 1f / ratio) / 2
                            adjust = adjust.copy(cropX = (.5f-dx)..(.5f+dx), cropY = (.5f-dy)..(.5f+dy))
                        }) { Text("$w:$h") }
                    }
                }
                Button({ tool = 0 }) { Text(tr("Apply crop", "வெட்டைச் செய்")) }
            }
            2 -> {
                Row {
                    TextButton({ adjust = adjust.copy(saturation = 0f) }) { Text(tr("Mono", "கருப்பு வெள்ளை")) }
                    TextButton({ adjust = adjust.copy(saturation = 1.4f, contrast = 1.15f) }) { Text(tr("Vivid", "தெளிவு")) }
                }
                Text(tr("Brightness", "ஒளிர்வு")); Slider(adjust.light, { adjust = adjust.copy(light = it) }, valueRange = -100f..100f)
                Text(tr("Contrast", "மாறுபாடு")); Slider(adjust.contrast, { adjust = adjust.copy(contrast = it) }, valueRange = 0f..2f)
                Text(tr("Saturation", "வண்ணச் செறிவு")); Slider(adjust.saturation, { adjust = adjust.copy(saturation = it) }, valueRange = 0f..2f)
                Text(tr("Warmth", "வெப்பம்")); Slider(adjust.warmth, { adjust = adjust.copy(warmth = it) }, valueRange = -90f..90f)
            }
            10 -> {
                Text(tr("Drag the four corners to the edges of your document.","ஆவணத்தின் நான்கு மூலைகளையும் தேர்ந்தெடுக்கவும்."))
                Button({ tool=0 }) { Text(tr("Apply perspective","பயன்படுத்து")) }
            }
            9 -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Original resolution", "அசல் அளவு"), Modifier.weight(1f))
                    Switch(full, { full = it })
                }
                Text(tr("Standard: up to 3072 px. Copies are JPEG; transparency becomes black. Size targets can reduce resolution.", "சாதாரண அளவு 3072 px வரை. JPEG நகல்கள். சுருக்கம் அளவைக் குறைக்கலாம்."))
                if (shot.type == "image/jpeg" && Build.VERSION.SDK_INT >= 30) {
                    Text(tr("Replace: strip GPS and metadata. Optionally retain:","மாற்றுகையில் GPS நீக்கப்படும். தக்கவைக்க:"))
                    Row {
                        FilterChip(keepDate,{ keepDate=!keepDate },{ Text(tr("Date","தேதி")) })
                        FilterChip(keepCamera,{ keepCamera=!keepCamera },{ Text(tr("Camera","கேமரா")) })
                    }
                }
                Text(tr("Copy quality", "நகல் தரம்") + " · $quality%")
                Slider(quality.toFloat(), { quality = it.toInt() }, valueRange = 30f..100f)
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    listOf(0,100,200,500,1024,2048).forEach { kb ->
                        FilterChip(target == kb, { target = kb }, { Text(if (kb == 0) tr("No limit", "வரம்பில்லை") else "$kb KB") })
                    }
                }
            }
            else -> {
                if (tool == 3) OutlinedTextField(adjust.caption, { adjust = adjust.copy(caption = it.take(500)) },
                    Modifier.fillMaxWidth(), label = { Text(tr("Text · drag on image to move", "உரை · படத்தில் இழுக்கவும்")) })
                else Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Drag on the photo", "படத்தில் இழுக்கவும்"))
                    TextButton({ adjust = adjust.copy(strokes = adjust.strokes.dropLast(1)) }) { Text(tr("Undo", "திரும்பு")) }
                }
                if (tool == 7 || tool == 8) {
                    Text(tr("Brush size", "தூரிகை அளவு"))
                    Slider(brush, { brush = it }, valueRange = 0.01f..0.4f)
                    Text(tr("Strength", "தீவிரம்"))
                    Slider(strength, { strength = it }, valueRange = 0.005f..0.1f)
                    Text(tr("Use Redact for sensitive text.", "முக்கிய உரைக்கு மறை பயன்படுத்தவும்."))
                } else if (tool != 6) {
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        for (color in listOf(Color.WHITE, Color.BLACK, Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN, Color.BLUE, Color.MAGENTA)) {
                            Box(Modifier.size(42.dp).padding(4.dp).border(if (adjust.ink == color) 4.dp else 1.dp, Swatch.Gray,
                                androidx.compose.foundation.shape.CircleShape).background(Swatch(color), androidx.compose.foundation.shape.CircleShape)
                                .clickable { adjust = adjust.copy(ink = color) })
                        }
                    }
                    if (tool == 3) Slider(adjust.font, { adjust = adjust.copy(font = it) }, valueRange = 0.02f..0.4f)
                    else Slider(brush, { brush = it }, valueRange = 0.003f..0.15f)
                }
            }
        }
    }
}

private fun MainActivity.overwrite(shot: Shot, image: Bitmap, date: Boolean, camera: Boolean) {
    val backup = File.createTempFile("original", ".bak", noBackupFilesDir)
    val encoded = File.createTempFile("edit", ".tmp", cacheDir)
    var retain = false
    try {
        val format = if (shot.type == "image/png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        encoded.outputStream().use { check(image.compress(format, 95, it)) }
        checkNotNull(contentResolver.openInputStream(shot.uri)).use { input -> backup.outputStream().use { input.copyTo(it) } }
        check(backup.length() == shot.bytes && shot.bytes > 0)
        if (shot.type == "image/jpeg" && (date || camera)) {
            val src = androidx.exifinterface.media.ExifInterface(backup)
            val dst = androidx.exifinterface.media.ExifInterface(encoded)
            val names = mutableListOf<String>()
            if (date) names.addAll(listOf("DateTimeOriginal","OffsetTimeOriginal","DateTimeDigitized"))
            if (camera) names.addAll(listOf("Make","Model","FNumber","FocalLength","ExposureTime","PhotographicSensitivity","LensModel"))
            for (name in names) src.getAttribute(name)?.let { dst.setAttribute(name,it) }
            dst.saveAttributes()
        }
        fun write(file: File) {
            checkNotNull(contentResolver.openOutputStream(shot.uri, "wt")).use { out -> file.inputStream().use { it.copyTo(out) } }
        }
        try { write(encoded) } catch (e: Exception) {
            retain = true
            write(backup)
            retain = false
            throw e
        }
    } finally {
        if (!retain) backup.delete()
        encoded.delete()
    }
}

private suspend fun MainActivity.cleanShare(photo: Bitmap) {
    val uri = withContext(Dispatchers.IO) {
        runCatching {
            val folder = File(cacheDir, "exports").apply { mkdirs() }
            folder.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86400000L }?.forEach { it.delete() }
            val file = File.createTempFile("Photo", ".jpg", folder)
            file.outputStream().use { check(photo.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
            androidx.core.content.FileProvider.getUriForFile(this@cleanShare, "$packageName.exports", file)
        }.getOrNull()
    }
    if (uri == null) Toast.makeText(this, "Cannot create metadata-free copy", Toast.LENGTH_SHORT).show()
    else startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "JPEG without location metadata"))
}
