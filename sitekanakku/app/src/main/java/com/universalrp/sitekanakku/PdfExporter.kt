package com.universalrp.sitekanakku

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File

/** Android PdfDocument with real text layout, so Tamil shaping is not flattened to glyphs. */
object PdfExporter {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36

    fun write(context: Context, fileName: String, text: String): File {
        val directory = File(context.filesDir, "reports").apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val outputName = if (safeName.endsWith(".pdf")) safeName else safeName + ".pdf"
        val output = File(directory, outputName)
        val document = PdfDocument()
        try {
            // Bundle a Tamil-capable font instead of relying on device font fallback.
            // The fallback keeps export usable if an asset is ever missing.
            val unicodeTypeface = runCatching {
                Typeface.createFromAsset(context.assets, "fonts/NotoSansTamil.ttf")
            }.getOrElse { Typeface.create(Typeface.DEFAULT, Typeface.NORMAL) }
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                color = Color.BLACK
                textSize = 30f
                typeface = unicodeTypeface
            }
            val unicodeText = text.ifBlank { " " }
            val layout = StaticLayout.Builder.obtain(
                unicodeText,
                0,
                unicodeText.length,
                paint,
                PAGE_WIDTH - 2 * MARGIN,
            )
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(1f, 1.15f)
                .setIncludePad(true)
                .build()
            val usableHeight = PAGE_HEIGHT - 2 * MARGIN
            var firstLine = 0
            var pageNumber = 1
            while (firstLine < layout.lineCount) {
                val pageInfo = PdfDocument.PageInfo.Builder(
                    PAGE_WIDTH,
                    PAGE_HEIGHT,
                    pageNumber,
                ).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas
                var lastLine = firstLine
                while (lastLine + 1 < layout.lineCount &&
                    layout.getLineBottom(lastLine + 1) - layout.getLineTop(firstLine) <= usableHeight
                ) {
                    lastLine++
                }
                val usedHeight = layout.getLineBottom(lastLine) - layout.getLineTop(firstLine)
                canvas.save()
                canvas.clipRect(
                    MARGIN.toFloat(),
                    MARGIN.toFloat(),
                    (PAGE_WIDTH - MARGIN).toFloat(),
                    (MARGIN + usedHeight).toFloat(),
                )
                canvas.translate(
                    MARGIN.toFloat(),
                    (MARGIN - layout.getLineTop(firstLine)).toFloat(),
                )
                layout.draw(canvas)
                canvas.restore()
                document.finishPage(page)
                firstLine = lastLine + 1
                pageNumber++
            }
            output.outputStream().buffered().use { document.writeTo(it) }
            return output
        } finally {
            document.close()
        }
    }
}
