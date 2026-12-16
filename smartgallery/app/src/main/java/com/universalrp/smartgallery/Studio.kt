package com.universalrp.smartgallery

import android.content.ContentValues
import android.graphics.*
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.exifinterface.media.ExifInterface
import coil.request.ImageRequest
import coil.request.CachePolicy
import coil.size.Scale
import kotlinx.coroutines.*
import kotlin.math.*

@Composable internal fun MainActivity.TagEditor(items: List<Shot>, close:()->Unit) {
    val prefs = remember { getSharedPreferences("tags",0) }
    var text by remember { mutableStateOf(if (items.size == 1) prefs.getString(items.first().id,"").orEmpty() else "") }
    AlertDialog(close,title = { Text(tr("Personal tags", "குறிச்சொற்கள்")) },text = {
        OutlinedTextField(text, { text = it.take(250) }, label = { Text(tr("Replace tags · comma separated", "காற்புள்ளியால் பிரிக்கவும்")) })
    },confirmButton = { TextButton({
        val edit = prefs.edit()
        items.forEach { if (text.isBlank()) edit.remove(it.id) else edit.putString(it.id,text.trim()) }
        edit.apply(); close()
    }) { Text(tr("Save", "சேமி")) } },dismissButton = { TextButton(close) { Text(tr("Cancel", "ரத்து")) } })
}

private suspend fun MainActivity.loadPhoto(uri: Uri, max: Int): Bitmap {
    val request = ImageRequest.Builder(this).data(uri).allowHardware(false).size(max,max).scale(Scale.FIT)
        .memoryCachePolicy(CachePolicy.DISABLED).build()
    return (loader.execute(request).drawable as BitmapDrawable).bitmap
}

internal data class LayoutSpec(val mode: Int = 0, val width: Int = 35, val height: Int = 45, val sheet: Boolean = true,
    val columns: Int = 2, val watermark: String = "", val logo: Uri? = null, val opacity: Int = 180)

private fun Canvas.cover(source: Bitmap, left: Int, top: Int, w: Int, h: Int) {
    val scale = max(w.toFloat()/source.width, h.toFloat()/source.height)
    val dx = (source.width*scale - w)/2; val dy = (source.height*scale - h)/2
    save(); clipRect(left,top,left+w,top+h)
    drawBitmap(source,null,RectF(left-dx,top-dy,left+w+dx,top+h+dy), Paint(Paint.FILTER_BITMAP_FLAG))
    restore()
}

internal suspend fun MainActivity.composePrint(items: List<Shot>, spec: LayoutSpec): Bitmap {
    require(items.isNotEmpty())
    if (spec.mode == 1) {
        val w = (spec.width * 300 / 25.4).roundToInt(); val h = (spec.height * 300 / 25.4).roundToInt()
        require(w in 118..1182 && h in 118..1182)
        val image = loadPhoto(items.first().uri, 1800)
        val result = Bitmap.createBitmap(if (spec.sheet) 1200 else w, if (spec.sheet) 1800 else h, Bitmap.Config.ARGB_8888)
        Canvas(result).apply {
            drawColor(Color.WHITE)
            val across = (width+12)/(w+12); val down = (height+12)/(h+12)
            val l = (width-across*(w+12)+12)/2; val t = (height-down*(h+12)+12)/2
            for (x in 0 until across) for (y in 0 until down) cover(image,l+x*(w+12),t+y*(h+12),w,h)
        }
        return result
    }
    if (spec.mode == 2) {
        require(items.size in 2..16)
        val across = min(spec.columns, items.size); val rows = (items.size+across-1)/across
        val side = 2400 / max(across, rows)
        val result = Bitmap.createBitmap(side*across,side*rows,Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result); canvas.drawColor(Color.WHITE)
        items.forEachIndexed { i,s ->
            val bitmap = loadPhoto(s.uri,side*2)
            canvas.cover(bitmap, (i%across)*side+6,(i/across)*side+6,side-12,side-12)
        }
        return result
    }
    val input = loadPhoto(items.first().uri,3072)
    if (spec.mode != 3) return input
    val result = input.copy(Bitmap.Config.ARGB_8888,true)
    val logo = spec.logo?.let { loadPhoto(it, 512) }
    Canvas(result).apply {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            color = Color.WHITE; alpha = spec.opacity; textAlign = Paint.Align.RIGHT
            textSize = minOf(width,height)*.06f; setShadowLayer(4f,1f,1f,Color.BLACK)
            if (measureText(spec.watermark) > width*.9f) textSize *= width*.9f/measureText(spec.watermark)
        }
        drawText(spec.watermark,width*.96f,height*.95f,paint)
        if (logo != null) {
            val scale = min(width*.24f/logo.width,height*.2f/logo.height)
            drawBitmap(logo,null,RectF(width*.04f,height*.04f,width*.04f+logo.width*scale,height*.04f+logo.height*scale),paint)
        }
    }
    return result
}

@androidx.annotation.RequiresApi(29)
private fun MainActivity.publishImage(bitmap: Bitmap, ext: String, quality: Int, kb: Int, print: Boolean) {
    val uri = checkNotNull(contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,ContentValues().apply {
        put("_display_name","SmartGallery_${System.nanoTime()}.$ext"); put("mime_type",if (ext=="jpg") "image/jpeg" else "image/$ext")
        put("is_pending",1); put("relative_path","Pictures/Smart Gallery")
    }))
    try {
        checkNotNull(contentResolver.openOutputStream(uri)).use { out ->
            if (ext == "jpg") bitmap.jpeg(out,quality,kb)
            else check(bitmap.compress(if (ext=="png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.WEBP,quality,out))
        }
        if (print && ext == "jpg") checkNotNull(contentResolver.openFileDescriptor(uri,"rw")).use {
            val exif = ExifInterface(it.fileDescriptor)
            exif.setAttribute(ExifInterface.TAG_X_RESOLUTION,"300/1"); exif.setAttribute(ExifInterface.TAG_Y_RESOLUTION,"300/1")
            exif.setAttribute(ExifInterface.TAG_RESOLUTION_UNIT,"2"); exif.saveAttributes()
        }
        check(contentResolver.update(uri, ContentValues().apply { put("is_pending",0) },null,null)==1)
    } catch (e: Exception) { contentResolver.delete(uri,null,null); throw e }
}

@Composable internal fun MainActivity.Studio(items: List<Shot>, close: ()->Unit) {
    if (items.isEmpty() || Build.VERSION.SDK_INT < 29) return
    var spec by remember { mutableStateOf(LayoutSpec()) }
    var width by remember { mutableStateOf("35") }; var height by remember { mutableStateOf("45") }
    var ext by remember { mutableStateOf("jpg") }; var quality by remember { mutableIntStateOf(92) }; var kb by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { spec = spec.copy(logo = it) }
    val layout = spec.copy(width = width.toIntOrNull() ?: 0,height = height.toIntOrNull() ?: 0)
    val preview by produceState<Bitmap?>(null,layout,items) {
        value = null
        delay(200)
        value = withContext(Dispatchers.IO) { runCatching { composePrint(items, layout) }.getOrNull() }
    }
    Dialog({ if (!busy) close() },properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(16.dp).safeDrawingPadding().imePadding()) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(close,enabled = !busy) { Text(tr("Close","மூடு")) }
                    Button({
                        val image = preview ?: return@Button
                        busy = true
                        val format = ext; val q = quality; val budget = kb
                        scope.launch {
                            val count = if (layout.mode in 1..2) 1 else items.size
                            val saved = withContext(Dispatchers.IO) {
                                (0 until count).count { i ->
                                    ensureActive()
                                    runCatching {
                                        val bitmap = if (i == 0) image else composePrint(listOf(items[i]),layout)
                                        publishImage(bitmap,format,q,if (layout.mode == 1) 0 else budget,layout.mode == 1)
                                    }.isSuccess
                                }
                            }
                            busy = false; Toast.makeText(this@Studio, "$saved / $count saved",Toast.LENGTH_LONG).show()
                            if (saved > 0) close()
                        }
                    },enabled = !busy && preview != null) { Text(tr("Save copies","நகல்கள் சேமி")) }
                }
                val photo = preview
                if (photo != null) Image(photo.asImageBitmap(), null, Modifier.fillMaxWidth().weight(1f)) else Spacer(Modifier.weight(1f))
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Column(Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState())) {
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        listOf(tr("Convert","மாற்று"),tr("Passport","கடவுச்சீட்டு"),tr("Collage","படத்தொகுப்பு"),tr("Watermark","நீர்க்குறி")).forEachIndexed { i,title ->
                            if ((i != 2 || items.size in 2..16) && (i != 1 || items.size == 1)) FilterChip(spec.mode == i,{ spec = spec.copy(mode=i) },{ Text(title) })
                        }
                    }
                    when (spec.mode) {
                        1 -> {
                            Text(tr("10–100 mm · centre crop · 300 dpi · print at actual size", "10–100 மிமீ · 300 dpi"))
                            Row {
                                OutlinedTextField(width,{ width=it.filter(Char::isDigit).take(3) },Modifier.weight(1f),label={ Text("W mm") })
                                OutlinedTextField(height,{ height=it.filter(Char::isDigit).take(3) },Modifier.weight(1f),label={ Text("H mm") })
                            }
                            FilterChip(spec.sheet,{ spec=spec.copy(sheet=!spec.sheet) },{ Text("4 × 6 in · 1200 × 1800") })
                        }
                        2 -> { Text(tr("Columns","நெடுவரிசை")); Slider(spec.columns.toFloat(),{ spec=spec.copy(columns=it.roundToInt()) }, valueRange=1f..4f,steps=2) }
                        3 -> {
                            OutlinedTextField(spec.watermark,{ spec=spec.copy(watermark=it.take(100)) },label={ Text("© Name") })
                            Row {
                                TextButton({ spec=spec.copy(watermark=spec.watermark+" "+java.time.LocalDate.now()) }) { Text(tr("Date","தேதி")) }
                                TextButton({ pick.launch("image/*") }) { Text(tr("Logo","சின்னம்")) }
                            }
                            Slider(spec.opacity.toFloat(),{ spec=spec.copy(opacity=it.toInt()) }, valueRange=40f..255f)
                        }
                        else -> Text(tr("${items.size} photos · up to 3072 px · copies omit original metadata", "${items.size} படங்கள் · 3072 px · அசல் விவரங்கள் இல்லாத நகல்"))
                    }
                    Row { listOf("jpg","png","webp").forEach { format -> FilterChip(ext==format,{ ext=format },{ Text(format.uppercase()) }) } }
                    if (ext != "png") { Text(tr("Quality", "தரம்")+" · $quality%"); Slider(quality.toFloat(),{quality=it.toInt()},valueRange=30f..100f) }
                    if (ext == "jpg" && spec.mode != 1) Row(Modifier.horizontalScroll(rememberScrollState())) {
                        for (n in listOf(0,100,200,500,1024,2048)) FilterChip(kb==n,{kb=n},{Text(if(n==0) "Auto" else "$n KB")})
                    }
                }
            }
        }
    }
}
