package com.universalrp.smartvision

import android.graphics.Bitmap
import android.webkit.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import org.json.JSONArray
import java.io.ByteArrayOutputStream

@Suppress("SetJavaScriptEnabled")
@Composable internal fun ReadText(photo: Bitmap, speak: (String)->Unit, stop:()->Unit, busy:()->Boolean, autoplay:Boolean=false, close: () -> Unit) {
    var result by remember { mutableStateOf<String?>(null) }
    var web by remember { mutableStateOf<WebView?>(null) }
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(web) {
        val engine = web ?: return@LaunchedEffect
        repeat(180) {
            delay(500)
            if (result != null) return@LaunchedEffect
            engine.evaluateJavascript("[window.result]") { json ->
                runCatching { JSONArray(json).optString(0, "") }.getOrNull()?.takeIf { it.isNotBlank() && it != "null" }?.let { result = it }
            }
        }
        if (result == null) result = "OCR timed out"
    }
    var index by remember {mutableIntStateOf(0)}
    var reading by remember {mutableStateOf(false)}
    val lines=remember(result){result.orEmpty().split(Regex("(?<=[.!?])\\s+|\\n+")).filter{it.isNotBlank()}}
    LaunchedEffect(result){if(autoplay && !result.isNullOrBlank() && result!="OCR timed out") reading=true}
    val ctx=androidx.compose.ui.platform.LocalContext.current
    val save=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/plain")){uri-> if(uri!=null) runCatching{ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use{it.write(result.orEmpty())}} }
    DisposableEffect(Unit){onDispose{stop()}}
    LaunchedEffect(reading,index){
        if(reading && index in lines.indices){
            speak(lines[index]);delay(650)
            while(busy())delay(250)
            if(index<lines.lastIndex)index++ else reading=false
        }
    }
    AlertDialog(close, title = { Text(tr("Copy text · தமிழ் / English", "உரையை நகலெடு")) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (result == null) {
                LinearProgressIndicator()
                AndroidView(factory = { context -> WebView(context).apply {
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.javaScriptEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                            val path = request.url.lastPathSegment.orEmpty()
                            val allowed = setOf("worker.min.js", "tesseract.min.js", "tesseract-core-lstm.wasm.js", "eng.traineddata.gz.bin", "tam.traineddata.gz.bin")
                            val bytes = when {
                                request.url.host != "gallery.invalid" -> null
                                path == "read.html" -> context.assets.open(path)
                                path == "photo.jpg" -> ByteArrayOutputStream().apply { photo.compress(Bitmap.CompressFormat.JPEG,95,this) }.toByteArray().inputStream()
                                path in allowed -> context.assets.open("ocr/$path")
                                else -> null
                            }
                            val mime = when { path.endsWith("js") -> "application/javascript"; path.endsWith("html") -> "text/html"; else -> "application/octet-stream" }
                            return WebResourceResponse(mime, null, bytes)
                        }
                    }
                    loadUrl("https://gallery.invalid/read.html")
                    web = this
                } }, modifier = Modifier.size(1.dp), onRelease = { web = null; it.destroy() }, update = {})
            } else {
                Row(Modifier.horizontalScroll(rememberScrollState())){
                    Button({if(reading) stop();reading=!reading}){Text(if(reading) "Pause / நிறுத்து" else "Read / படி")}
                    TextButton({reading=false;stop();index=(index-1).coerceAtLeast(0)}){Text("←")}
                    TextButton({reading=false;lines.getOrNull(index)?.let(speak)}){Text("Repeat / மீண்டும்")}
                    TextButton({save.launch("Page.txt")}){Text("TXT")}
                }
                lines.forEachIndexed{i,line-> Text(line,Modifier.fillMaxWidth().clickable{stop();reading=false;index=i}.padding(5.dp),color=if(i==index)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)}
            }
        }
    }, confirmButton = { TextButton({ clipboard.setText(AnnotatedString(result.orEmpty())); close() }, enabled = result != null) { Text(tr("Copy", "நகல்")) } },
        dismissButton = { TextButton(close) { Text(tr("Close", "மூடு")) } })
}
