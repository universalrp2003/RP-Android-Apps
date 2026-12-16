package com.universalrp.smartgallery

import android.app.WallpaperManager
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Composable internal fun MainActivity.WallpaperMenu(shot: Shot, refresh: () -> Unit, image: Bitmap?, pause: () -> Unit, share: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var visible by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(false) }
    var studio by remember { mutableStateOf(false) }
    var tags by remember { mutableStateOf(false) }
    if (studio) Studio(listOf(shot)) { studio = false; refresh() }
    if (tags) TagEditor(listOf(shot)) { tags = false; refresh() }
    if (reading && image != null) ReadText(image) { reading = false }
    var busy by remember { mutableStateOf(false) }
    val success = tr("Wallpaper updated", "பின்னணி மாற்றப்பட்டது")
    val failure = tr("Could not change wallpaper on this device", "பின்னணியை மாற்ற இயலவில்லை")
    Box {
        IconButton({ pause(); visible = true }, enabled = !busy) { Icon(Icons.Default.MoreVert, tr("Set wallpaper", "பின்னணி அமை")) }
        DropdownMenu(visible, { visible = false }) {
            DropdownMenuItem({ Text(tr("Private share", "பாதுகாப்பாகப் பகிர்")) }, enabled = image != null,
                onClick = { visible = false; share() })
            DropdownMenuItem({ Text(tr("Copy text (OCR)", "உரை நகல்")) }, enabled = image != null, onClick = { visible = false; reading = true })
            if (Build.VERSION.SDK_INT >= 29) DropdownMenuItem({ Text(tr("Photo studio", "ஸ்டுடியோ")) }, onClick = { visible = false; studio = true })
            DropdownMenuItem({ Text(tr("Tags", "குறிச்சொற்கள்")) }, onClick = { visible = false; tags = true })
            HorizontalDivider()
            Text(tr("Set as wallpaper", "பின்னணி அமை"), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.primary)
            val home = WallpaperManager.FLAG_SYSTEM
            val lock = WallpaperManager.FLAG_LOCK
            for ((label, flags) in listOf(tr("Home screen", "முகப்புத் திரை") to home, tr("Lock screen", "பூட்டுத் திரை") to lock,
                tr("Both screens", "இரண்டு திரைகளும்") to (home or lock))) {
                DropdownMenuItem({ Text(label) }, enabled = image != null, onClick = {
                    visible = false
                    busy = true
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            runCatching {
                                val manager = WallpaperManager.getInstance(context)
                                manager.isWallpaperSupported && manager.isSetWallpaperAllowed &&
                                    manager.setBitmap(checkNotNull(image), null, false, flags) > 0
                            }.getOrDefault(false)
                        }
                        busy = false
                        Toast.makeText(context, if (ok) success else failure, Toast.LENGTH_LONG).show()
                    }
                })
            }
        }
    }
}

internal data class Details(val origin: Map<String,String>, val camera: Map<String,String>, val dimensions: Map<String,String>,
    val file: Map<String,String>, val raw: Map<String,String>)

internal fun Context.metadata(shot: Shot, original: Boolean): Details {
    val media = sortedMapOf<String,String>()
    runCatching {
        contentResolver.query(shot.uri, null, null, null, null)?.use { row ->
            if (row.moveToFirst()) row.columnNames.forEachIndexed { i, name ->
                if (!row.isNull(i) && row.getType(i) != Cursor.FIELD_TYPE_BLOB) {
                    row.getString(i)?.takeIf { it.isNotBlank() }?.let { media[name] = it.take(4096) }
                }
            }
        }
    }
    fun read(uri: android.net.Uri) = runCatching {
        contentResolver.openInputStream(uri)?.use { ExifInterface(it) }
    }.getOrNull()
    val exif = if (shot.video) null else if (original && Build.VERSION.SDK_INT >= 29)
        read(MediaStore.setRequireOriginal(shot.uri)) ?: read(shot.uri) else read(shot.uri)
    val tags = sortedMapOf<String,String>()
    if (exif != null) {
        // Enumerate the public EXIF vocabulary, including tags not used in the summary cards.
        for (field in ExifInterface::class.java.fields) {
            if (!field.name.startsWith("TAG_") || field.type != String::class.java) continue
            runCatching {
                val key = field.get(null) as String
                exif.getAttribute(key)?.takeIf { it.isNotBlank() }?.let { tags[key] = it.take(4096) }
            }
        }
    }
    fun time(ms: Long) = DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm:ss a (XXX)")
        .format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
    val origin = linkedMapOf<String,String>()
    val captured = tags["DateTimeOriginal"]
    if (captured != null) origin["Captured"] = listOfNotNull(captured, tags["OffsetTimeOriginal"]).joinToString(" ")
    else media["datetaken"]?.toLongOrNull()?.takeIf { it > 0 }?.let { origin["Captured"] = time(it) }
    exif?.latLong?.let { origin["GPS"] = "${it[0]}, ${it[1]}" }
    val camera = linkedMapOf<String,String>()
    val device = listOfNotNull(tags["Make"],tags["Model"]).distinct().joinToString(" ")
    if (device.isNotBlank()) camera["Camera"] = device
    tags["LensModel"]?.let { camera["Lens"] = it }
    fun number(tag: String) = exif?.getAttributeDouble(tag, -1.0)?.takeIf { it.isFinite() && it > 0 }
    number("FNumber")?.let { camera["Aperture"] = "ƒ/$it" }
    number("ExposureTime")?.let { camera["Shutter"] = if (it < .5) "1/${(1/it).roundToInt()} s" else "$it s" }
    number("FocalLength")?.let { camera["Focal length"] = "%.1f mm".format(it) }
    (tags["PhotographicSensitivity"] ?: tags["ISOSpeedRatings"])?.let { camera["ISO"] = it }
    tags["Flash"]?.toIntOrNull()?.let { camera["Flash"] = if (it and 1 == 1) "Fired" else "No flash" }
    tags["WhiteBalance"]?.let { camera["White balance"] = if (it == "0") "Auto" else "Manual" }
    val props = linkedMapOf<String,String>()
    val w = (media["width"] ?: tags["ImageWidth"])?.toIntOrNull()
    val h = (media["height"] ?: tags["ImageLength"])?.toIntOrNull()
    if (w != null && h != null) props["Resolution"] = "$w × $h · %.1f MP".format(w * h.toDouble() / 1e6)
    media["orientation"]?.let { props["Rotation"] = "$it°" }
    if (shot.video) props["Duration"] = "${shot.seconds} s"
    val file = linkedMapOf("File name" to shot.name, "Album" to shot.album)
    media["date_added"]?.toLongOrNull()?.let { file["Added"] = time(it * 1000) }
    file["Modified"] = time(shot.modified * 1000)
    file["Type"] = shot.type
    file["Size"] = android.text.format.Formatter.formatFileSize(this, shot.bytes) + " · ${shot.bytes} bytes"
    media["relative_path"]?.let { file["Folder"] = it }
    file["URI"] = shot.id
    return Details(origin, camera, props, file, tags + media)
}

@Composable private fun Section(title: String, values: Map<String,String>) {
    if (values.isNotEmpty()) Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            values.forEach { (label, value) ->
                if (value.length > 36 || label.length > 16) {
                    Text(label, style = MaterialTheme.typography.labelMedium)
                    Text(value)
                } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(label, Modifier.weight(1f))
                    Text(value, Modifier.weight(1.6f), fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun PhotoDetails(shot: Shot, index: Int, count: Int, close: () -> Unit, move: (Int) -> Unit) {
    val context = LocalContext.current
    var location by remember { mutableStateOf(Build.VERSION.SDK_INT < 29 || context.checkSelfPermission(
        android.Manifest.permission.ACCESS_MEDIA_LOCATION) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { location = it }
    val details by key(shot, location) { produceState<Details?>(null) {
        value = withContext(Dispatchers.IO) { context.metadata(shot, location) }
    } }
    var expanded by remember { mutableStateOf(false) }
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(shot.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton({ move(index-1) }, enabled = index > 0) { Icon(Icons.Default.ArrowBack, tr("Previous", "முந்தைய")) }
            IconButton({ move(index+1) }, enabled = index+1 < count) { Icon(Icons.Default.ArrowForward, tr("Next", "அடுத்தது")) }
        }
        SelectionContainer {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                details?.let { data ->
                    Section(tr("Origin", "மூலம்"), data.origin)
                    if (!location && !shot.video && Build.VERSION.SDK_INT >= 29) {
                        TextButton({ ask.launch(android.Manifest.permission.ACCESS_MEDIA_LOCATION) }) {
                            Text(tr("Allow embedded GPS details", "GPS விவரங்களை அனுமதி"))
                        }
                    }
                    Section(tr("Camera", "கேமரா"), data.camera)
                    Section(tr("Image properties", "பட விவரம்"), data.dimensions)
                    Section(tr("File information", "கோப்பு விவரம்"), data.file)
                    TextButton({ expanded = !expanded }) { Text(tr("All metadata", "அனைத்து விவரங்கள்") + " (${data.raw.size})") }
                    if (expanded) Section("EXIF · MediaStore", data.raw)
                } ?: CircularProgressIndicator()
            }
        }
    }
}
