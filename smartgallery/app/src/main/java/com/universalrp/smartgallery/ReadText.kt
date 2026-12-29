package com.universalrp.smartgallery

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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@Suppress("SetJavaScriptEnabled")
@Composable internal fun ReadText(photo: Bitmap, close: () -> Unit) {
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
                                path == "photo.jpg" -> {
                                    // Cap the OCR image at 1800 px on its longest side so huge
                                    // photos do not exhaust memory in the WASM engine.
                                    val longest = maxOf(photo.width, photo.height)
                                    val scaled = if (longest > 1800) {
                                        val f = 1800f / longest
                                        Bitmap.createScaledBitmap(photo, (photo.width * f).toInt().coerceAtLeast(1),
                                            (photo.height * f).toInt().coerceAtLeast(1), true)
                                    } else photo
                                    try {
                                        ByteArrayOutputStream().apply { scaled.compress(Bitmap.CompressFormat.JPEG,95,this) }.toByteArray().inputStream()
                                    } finally {
                                        if (scaled !== photo) scaled.recycle()
                                    }
                                }
                                path in allowed -> context.assets.open("ocr/$path")
                                else -> null
                            }
                            if (bytes == null) return WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                            val mime = when { path.endsWith("js") -> "application/javascript"; path.endsWith("html") -> "text/html"; else -> "application/octet-stream" }
                            return WebResourceResponse(mime, null, bytes)
                        }
                    }
                    loadUrl("https://gallery.invalid/read.html")
                    web = this
                } }, modifier = Modifier.size(1.dp), onRelease = { web = null; it.destroy() }, update = {})
            } else SelectionContainer { Text(result.orEmpty()) }
        }
    }, confirmButton = { TextButton({ clipboard.setText(AnnotatedString(result.orEmpty())); close() }, enabled = result != null) { Text(tr("Copy", "நகல்")) } },
        dismissButton = { TextButton(close) { Text(tr("Close", "மூடு")) } })
}
