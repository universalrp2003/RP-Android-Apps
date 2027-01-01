package com.universalrp.tamilanstore

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Real app screens from public galleries or owner-authorized uploads; never synthetic screens.
 *
 * Since Store 0.33 the pictures live on the official website (WebP under `screenshots/`, a few MB
 * total) instead of inside the APK, which drops the Store from ~28 MB to a few MB. They are fetched
 * lazily — only when a card's screenshots are opened — and cached on disk (with the bundled asset
 * still honoured when present). Offline, uncached thumbnails show a plain placeholder; nothing is
 * ever fabricated.
 */
@Composable
fun AppScreenshots(appId: String, tamil: Boolean) {
    val context = LocalContext.current
    val files = remember(appId) {
        val root = context.assets.open("screenshots/index.json").bufferedReader().use { JSONObject(it.readText()) }
        val list = root.optJSONArray(appId)
        if (list == null) emptyList() else (0 until list.length()).map { list.getString(it) }
    }
    var selected by remember(appId) { mutableStateOf<String?>(null) }
    if (files.isEmpty()) {
        Text(if (tamil) "திரைப் படங்கள் விரைவில் · உண்மையான படங்கள் இன்னும் சேர்க்கப்படவில்லை." else "Screenshots pending · real app screens not yet supplied.", style = MaterialTheme.typography.labelSmall)
        return
    }
    Text(if (appId == "kurippu") {
        if (tamil) "உரிமையாளர் அளித்த 1.1 சோதனைத் திரைகள் · பெரிதாக்கத் தொடவும்" else "Owner-supplied 1.1 test screens · tap to enlarge"
    } else if (appId == "tamilkeyboard") {
        if (tamil) "உரிமையாளர் அளித்த விசைப்பலகைத் திரைகள் · பெரிதாக்கத் தொடவும்" else "Owner-supplied keyboard screens · tap to enlarge"
    } else if (appId == "phonetophone") {
        if (tamil) "உரிமையாளர் அளித்த Phone to Phone 1.3.3 திரைகள் · பெரிதாக்கத் தொடவும்" else "Owner-supplied Phone to Phone 1.3.3 screens · tap to enlarge"
    } else if (appId == "sitekanakku") {
        if (tamil) "உரிமையாளர் அளித்த Site Ledger 1.0 திரைகள் · பெரிதாக்கத் தொடவும்" else "Owner-supplied Site Ledger 1.0 screens · tap to enlarge"
    } else if (appId == "smsguard" || appId == "dailyvault" || appId == "weeklymoney" || appId == "filemanager" || appId == "smartgallery" || appId == "announcer" || appId == "voiceengine" || appId == "speechengine") {
        if (tamil) "உரிமையாளர் அளித்த திரைகள் · பெரிதாக்கத் தொடவும்" else "Owner-supplied app screens · tap to enlarge"
    } else {
        if (tamil) "முந்தைய செயலித் திரைகள் · பெரிதாக்கத் தொடவும்" else "Earlier app screens · tap to enlarge"
    }, style = MaterialTheme.typography.labelSmall)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        files.forEachIndexed { index, name ->
            // Decode to thumbnail dimensions, not full-res for each card.
            val image = rememberScreenshot(name, sample = true)
            if (image != null) {
                Image(image, contentDescription = if (tamil) "திரைப் படம் ${index + 1}; பெரிதாக்கு" else "Screenshot ${index + 1}; enlarge",
                    modifier = Modifier.width(64.dp).height(114.dp).clickable { selected = name }, contentScale = ContentScale.Fit)
            } else {
                // Not downloaded yet (offline or still loading): an honest empty tile, no fake image.
                Box(Modifier.width(64.dp).height(114.dp).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                    Text("…", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
    selected?.let { name ->
        val image = rememberScreenshot(name, sample = false)
        AlertDialog(onDismissRequest = { selected = null }, title = { Text(if (tamil) "செயலித் திரை" else "App screenshot") }, text = {
            if (image != null) Image(image, contentDescription = if (tamil) "பெரிதாக்கிய திரைப் படம்" else "Expanded screenshot", modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp), contentScale = ContentScale.Fit)
            else Text(if (tamil) "படம் ஏற்றப்படவில்லை · இணையம் இருந்தால் மீண்டும் திறக்கவும்." else "Picture not loaded · reopen with internet to fetch it.", style = MaterialTheme.typography.bodySmall)
        }, confirmButton = { TextButton(onClick = { selected = null }) { Text(if (tamil) "மூடு" else "Close") } })
    }
}

@Composable
private fun rememberScreenshot(name: String, sample: Boolean): ImageBitmap? {
    val context = LocalContext.current
    var image by remember(name, sample) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(name, sample) {
        image = withContext(Dispatchers.IO) { loadScreenshot(context, name, sample) }
    }
    return image
}

/** Disk cache first, then any bundled copy (older builds), then the website. Null when offline. */
private fun loadScreenshot(context: Context, name: String, sample: Boolean): ImageBitmap? {
    val cached = screenshotFile(context, name)
    val fromCache = if (cached.isFile && cached.length() > 0) decodeFile(cached, sample) else null
    if (fromCache != null) return fromCache
    val fromAsset = runCatching {
        context.assets.open("screenshots/$name").use { BitmapFactory.decodeStream(it, null, options(sample)) }
    }.getOrNull()
    if (fromAsset != null) return fromAsset.asImageBitmap()
    return if (downloadScreenshot(context, name)) decodeFile(cached, sample) else null
}

private fun screenshotFile(context: Context, name: String): File =
    File(context.filesDir, "screenshot-cache/$name")

private fun options(sample: Boolean) = BitmapFactory.Options().apply { if (sample) inSampleSize = 4 }

/** Bounded, redirect-free fetch of one public WebP; written atomically (tmp + rename). */
private fun downloadScreenshot(context: Context, name: String): Boolean = runCatching {
    val target = screenshotFile(context, name)
    target.parentFile?.mkdirs()
    val url = Catalog.WEBSITE + "screenshots/" + URLEncoder.encode(name, "UTF-8")
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.instanceFollowRedirects = false
    connection.useCaches = false
    connection.connectTimeout = 15_000
    connection.readTimeout = 15_000
    try {
        if (connection.responseCode != 200) return false
        val bytes = connection.inputStream.use { stream ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                require(out.size() + count <= 4 * 1024 * 1024)
                out.write(buffer, 0, count)
            }
            out.toByteArray()
        }
        val tmp = File(target.parentFile, name + ".tmp")
        tmp.writeBytes(bytes)
        tmp.renameTo(target)
    } finally {
        connection.disconnect()
    }
}.getOrDefault(false)

private fun decodeFile(file: File, sample: Boolean): ImageBitmap? =
    BitmapFactory.decodeFile(file.absolutePath, options(sample))?.asImageBitmap()
