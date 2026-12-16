package com.universalrp.smartfiles

import android.graphics.Bitmap
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.rendering.PDFRenderer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.layout.ContentScale
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Xml
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.zip.ZipFile

val documentFormats = setOf("pdf", "docx", "xlsx", "pptx", "odt", "ods", "odp")

private class Preview(val count: Int, val text: String = "", val bitmap: Bitmap? = null)

private fun pdf(context: android.content.Context, file: File, page: Int, password: String): Preview = try {
    platformPdf(file, page, password)
} catch (locked: SecurityException) {
    if (android.os.Build.VERSION.SDK_INT >= 35 || password.isEmpty()) throw locked
    // Older platform renderers reject protected PDFs before a password can be supplied.
    PDFBoxResourceLoader.init(context.applicationContext)
    PDDocument.load(file, password).use { doc ->
        val box = doc.getPage(page).cropBox
        val scale = 2100f / maxOf(box.width, box.height)
        Preview(doc.numberOfPages, bitmap = PDFRenderer(doc).renderImage(page, scale))
    }
}

private fun platformPdf(file: File, page: Int, password: String): Preview =
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        val reader = if (android.os.Build.VERSION.SDK_INT >= 35 && password.isNotEmpty()) {
            PdfRenderer(fd, android.graphics.pdf.LoadParams.Builder().setPassword(password).build())
        } else PdfRenderer(fd)
        reader.use { renderer ->
            renderer.openPage(page).use { p ->
                val scale = 2400f / maxOf(p.width, p.height)
                val image = Bitmap.createBitmap((p.width * scale).toInt().coerceAtLeast(1),
                    (p.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                image.eraseColor(android.graphics.Color.WHITE)
                p.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                Preview(renderer.pageCount, bitmap = image)
            }
        }
    }

// Read only text nodes. Never resolve relationships, run macros or fetch embedded resources.
private fun office(file: File, page: Int): Preview = ZipFile(file).use { zip ->
    val parts = zip.entries().asSequence().map { it.name }.filter {
        it == "word/document.xml" || it == "content.xml" ||
            it.matches(Regex("(ppt/slides/slide|xl/worksheets/sheet)[0-9]+\\.xml"))
    }.sortedBy { it.filter(Char::isDigit).toIntOrNull() ?: 0 }.toList()
    val strings = mutableListOf<String>()
    val out = StringBuilder()
    fun parse(name: String, dictionary: Boolean) {
        val entry = zip.getEntry(name) ?: return
        require(entry.size in 0L..8_000_000L)
        zip.getInputStream(entry).use { input ->
            val xml = Xml.newPullParser()
            xml.setInput(input, null)
            var shared = false
            var stringStart = 0
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                require(out.length < 1_000_000)
                when (xml.eventType) {
                    XmlPullParser.START_TAG -> when (xml.name) {
                        "si" -> stringStart = out.length
                        "c" -> shared = xml.getAttributeValue(null, "t") == "s"
                        "v" -> {
                            val value = xml.nextText()
                            out.append(if (shared) strings.getOrNull(value.toInt()) ?: value else value)
                        }
                        "tab" -> out.append('\t')
                        "br" -> out.append('\n')
                    }
                    XmlPullParser.TEXT -> if (!xml.isWhitespace) out.append(xml.text)
                    XmlPullParser.END_TAG -> when (xml.name) {
                        "si" -> strings.add(out.substring(stringStart))
                        "p", "row", "table-row", "h" -> out.append('\n')
                        "c", "table-cell" -> out.append('\t')
                    }
                }
            }
        }
        if (dictionary) out.clear()
    }
    if (parts[page].startsWith("xl/")) parse("xl/sharedStrings.xml", true)
    parse(parts[page], false)
    require(out.isNotBlank())
    Preview(parts.size, out.toString())
}

@Composable
fun DocumentScreen(file: File) {
    val context = LocalContext.current
    var password by remember(file) { mutableStateOf("") }
    var entered by remember(file) { mutableStateOf("") }
    val isPdf = file.extension.equals("pdf", true)
    val positions = remember { context.getSharedPreferences("pdf-pages", android.content.Context.MODE_PRIVATE) }
    val positionKey = remember(file) { java.util.UUID.nameUUIDFromBytes("${file.path}:${file.lastModified()}:${file.length()}".toByteArray()).toString() }
    var page by remember(file) { mutableIntStateOf(if (isPdf) positions.getInt(positionKey, 0) else 0) }
    var search by remember(file) { mutableStateOf(false) }
    var query by remember(file) { mutableStateOf("") }
    var request by remember(file) { mutableStateOf("") }
    var hits by remember(file) { mutableStateOf<List<Int>?>(null) }
    LaunchedEffect(request) {
        hits = null
        if (request.isBlank()) return@LaunchedEffect
        hits = withContext(Dispatchers.IO) {
            try {
                PDFBoxResourceLoader.init(context.applicationContext)
                PDDocument.load(file, password).use { doc ->
                    val reader = PDFTextStripper()
                    (1..doc.numberOfPages).filter { number ->
                        currentCoroutineContext().ensureActive()
                        reader.startPage = number
                        reader.endPage = number
                        reader.getText(doc).contains(request, ignoreCase = true)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { emptyList() }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Bar(file.name, { ui.pop() }) {
            if (isPdf) BarIcon(R.drawable.ic_search, tr("PDF தேடு", "Search PDF"), "pdfSearch") {
                search = !search
                if (!search) request = ""
            }
            BarIcon(R.drawable.ic_open_with, tr("வேறு செயலியில் திற", "Open with"), "documentOpen") {
                openOutside(context, file, true)
            }
        }
        key(file, page, password) {
            val result by produceState<Result<Preview>?>(null) {
                value = withContext(Dispatchers.IO) {
                    runCatching { if (file.extension.equals("pdf", true)) pdf(context, file, page, password) else office(file, page) }
                }
            }
            val preview = result?.getOrNull()
            val failure = result?.exceptionOrNull()
            if (failure is SecurityException || failure is InvalidPasswordException) {
                Column(Modifier.padding(20.dp)) {
                    Text(if (password.isEmpty()) tr("பூட்டப்பட்ட PDF", "Password-protected PDF")
                        else tr("தவறான கடவுச்சொல்", "Incorrect password. Try again."))
                    PasswordField(entered, tr("PDF கடவுச்சொல்", "PDF password"), Modifier.testTag("pdfPassword")) { entered = it }
                    Button({ password = entered; entered = "" }, enabled = entered.isNotEmpty(), modifier = Modifier.testTag("pdfUnlock")) {
                        Text(tr("திற", "Open"))
                    }
                }
            } else if (preview == null) {
                if (result == null) CircularProgressIndicator() else {
                    Text(tr("முன்னோட்டம் இல்லை", "Preview unavailable"))
                    Button({ openOutside(context, file, true) }) { Text(tr("வேறு செயலியில் திற", "Open with")) }
                }
            } else {
                if (isPdf) LaunchedEffect(page) { positions.edit().putInt(positionKey, page).apply() }
                if (search) {
                    Row(Modifier.fillMaxWidth()) {
                        OutlinedTextField(query, { query = it; request = "" }, Modifier.weight(1f), singleLine = true)
                        TextButton({ request = query.trim() }) { Text(tr("தேடு", "Find")) }
                    }
                    if (request.isNotEmpty()) {
                        val pages = hits
                        when {
                            pages == null -> LinearProgressIndicator()
                            pages.isEmpty() -> Text(tr("உரை கிடைக்கவில்லை", "No matching text"))
                            else -> Row(Modifier.horizontalScroll(rememberScrollState())) {
                                pages.take(100).forEach { number ->
                                    TextButton({ page = number - 1 }) { Text("$number") }
                                }
                            }
                        }
                    }
                }
                var zoom by remember { mutableFloatStateOf(1f) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton({ page-- }, enabled = page > 0) { Text("‹") }
                    Text("${page + 1} / ${preview.count}", Modifier.padding(12.dp))
                    if (preview.bitmap != null) {
                        TextButton({ zoom = if (zoom >= 3f) 1f else zoom + 0.5f }) { Text("${zoom}×") }
                    }
                    TextButton({ page++ }, enabled = page + 1 < preview.count) { Text("›") }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    if (preview.bitmap != null) BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val width = maxWidth * zoom
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            Image(preview.bitmap.asImageBitmap(), file.name, Modifier.testTag("pdfRendered").width(width)
                                .aspectRatio(preview.bitmap.width.toFloat() / preview.bitmap.height), contentScale = ContentScale.Fit)
                        }
                    }
                    else {
                        Text(tr("உரை முன்னோட்டம்", "Text preview"), Modifier.padding(12.dp))
                        SelectionContainer { Text(preview.text, Modifier.padding(12.dp)) }
                    }
                }
            }
        }
    }
}
