package com.universalrp.sitekanakku.desktop

import java.io.File
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDFont
import org.apache.pdfbox.pdmodel.font.PDType0Font

/**
 * Native PDFBox 3 report writer. Noto Sans Tamil is embedded for Indian
 * languages; DejaVu Sans is embedded as a Unicode fallback for symbols that
 * are absent from the Android font subset.
 */
class DesktopPdfExporter {
    internal data class Fonts(val tamil: PDType0Font, val fallback: PDType0Font)
    private data class Segment(val font: PDFont, val text: String)

    private val pageWidth = PDRectangle.A4.width
    private val pageHeight = PDRectangle.A4.height
    private val margin = 42f
    private val textWidth = pageWidth - 2 * margin

    private fun resource(name: String) = javaClass.classLoader.getResourceAsStream(name)
        ?: throw IllegalStateException("Bundled PDF font is missing: $name")

    private fun fonts(document: PDDocument): Fonts {
        val tamil = resource("fonts/NotoSansTamil.ttf").use { PDType0Font.load(document, it) }
        val fallback = resource("fonts/DejaVuSans.ttf").use { PDType0Font.load(document, it) }
        return Fonts(tamil, fallback)
    }

    // PDType0Font.hasGlyph inspects the descendant CID mapping and can return
    // true for characters that showText cannot encode. Use the writing cmap.
    private fun supports(font: PDType0Font, codePoint: Int): Boolean =
        codePoint > 0 && runCatching { font.cmapLookup.getGlyphId(codePoint) > 0 }.getOrDefault(false)

    private fun fontFor(codePoint: Int, fonts: Fonts): PDFont? = when {
        supports(fonts.tamil, codePoint) -> fonts.tamil
        supports(fonts.fallback, codePoint) -> fonts.fallback
        else -> null
    }

    /** Replace only code points for which neither embedded font has a glyph. */
    internal fun fallbackText(value: String, fonts: Fonts): String {
        val result = StringBuilder()
        var offset = 0
        while (offset < value.length) {
            val codePoint = value.codePointAt(offset)
            offset += Character.charCount(codePoint)
            if (fontFor(codePoint, fonts) != null || codePoint == '\n'.code || codePoint == '\r'.code || codePoint == '\t'.code) {
                result.appendCodePoint(codePoint)
            } else {
                val replacement = when (codePoint) {
                    0x0B98 -> "Gha" // Tamil Gha is absent from this Noto subset.
                    0x200D, 0xFEFF -> ""
                    else -> "?"
                }
                result.append(replacement)
            }
        }
        return result.toString()
    }

    private fun segments(value: String, fonts: Fonts): List<Segment> {
        val result = mutableListOf<Segment>()
        var offset = 0
        while (offset < value.length) {
            val codePoint = value.codePointAt(offset)
            offset += Character.charCount(codePoint)
            val font = fontFor(codePoint, fonts) ?: fonts.fallback
            val piece = String(Character.toChars(codePoint))
            val previous = result.lastOrNull()
            if (previous != null && previous.font == font) {
                result[result.lastIndex] = previous.copy(text = previous.text + piece)
            } else {
                result += Segment(font, piece)
            }
        }
        return result
    }

    private fun width(value: String, size: Float, fonts: Fonts): Float =
        segments(value, fonts).sumOf { segment ->
            runCatching { segment.font.getStringWidth(segment.text) / 1000f * size }.getOrDefault(0f).toDouble()
        }.toFloat()

    private fun splitLongWord(word: String, size: Float, fonts: Fonts): List<String> {
        if (word.isEmpty()) return listOf("")
        val result = mutableListOf<String>()
        var current = ""
        var offset = 0
        while (offset < word.length) {
            val codePoint = word.codePointAt(offset)
            val piece = String(Character.toChars(codePoint))
            offset += Character.charCount(codePoint)
            val candidate = current + piece
            if (current.isNotEmpty() && width(candidate, size, fonts) > textWidth) {
                result += current
                current = piece
            } else {
                current = candidate
            }
        }
        if (current.isNotEmpty()) result += current
        return result
    }

    private fun wrap(value: String, size: Float, fonts: Fonts): List<String> {
        if (value.isBlank()) return listOf("")
        val result = mutableListOf<String>()
        var current = ""
        value.trim().split(Regex("\\s+")).forEach { word ->
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (width(candidate, size, fonts) <= textWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) result += current
                if (width(word, size, fonts) <= textWidth) {
                    current = word
                } else {
                    val parts = splitLongWord(word, size, fonts)
                    result += parts.dropLast(1)
                    current = parts.lastOrNull().orEmpty()
                }
            }
        }
        if (current.isNotEmpty()) result += current
        return result.ifEmpty { listOf(value) }
    }

    fun write(output: File, title: String, text: String) {
        output.parentFile?.mkdirs()
        PDDocument().use { document ->
            val fonts = fonts(document)
            document.addPage(PDPage(PDRectangle.A4))
            var page = document.getPage(document.numberOfPages - 1)
            var stream = PDPageContentStream(document, page)
            var y = pageHeight - margin

            fun newPage() {
                stream.close()
                page = PDPage(PDRectangle.A4)
                document.addPage(page)
                stream = PDPageContentStream(document, page)
                y = pageHeight - margin
            }

            fun drawStyled(value: String, size: Float) {
                if (y < margin) newPage()
                var x = margin
                segments(value, fonts).forEach { segment ->
                    if (segment.text.isNotEmpty()) {
                        stream.beginText()
                        stream.setFont(segment.font, size)
                        stream.newLineAtOffset(x, y)
                        stream.showText(segment.text)
                        stream.endText()
                        x += segment.font.getStringWidth(segment.text) / 1000f * size
                    }
                }
                y -= size + 4f
            }

            fun drawLine(value: String, size: Float = 10f) {
                val safe = fallbackText(value, fonts).replace('\t', ' ')
                wrap(safe, size, fonts).forEach { drawStyled(it, size) }
            }

            document.documentInformation.title = fallbackText(title, fonts)
            document.documentInformation.author = "Site Ledger"
            drawLine(fallbackText(title, fonts), 18f)
            y -= 5f
            text.ifBlank { " " }.lines().forEach { line ->
                if (line.isBlank()) y -= 7f else drawLine(line)
            }
            stream.close()
            document.save(output)
        }
    }
}
