package com.universalrp.rpastrology.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.content.ContentValues
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.StaticLayout
import androidx.activity.ComponentActivity
import androidx.core.content.FileProvider
import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.CoordinateParser
import com.universalrp.rpastrology.engine.ChartProfile
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.Nakshatra
import com.universalrp.rpastrology.kp.PanchangamEngine
import com.universalrp.rpastrology.kp.PlaceAtlas
import com.universalrp.rpastrology.kp.Vimshottari
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Bilingual label pick for PDF text (the PDF follows the in-app language). */
private fun L(tamil: Boolean, en: String, ta: String): String = if (tamil) ta else en

/**
 * File-name safe piece. Keeps letters, combining marks (\p{M}: Tamil vowel
 * signs and pulli) and digits; everything else becomes '_' (0.8.22: the old
 * class dropped \p{M} and garbled Tamil names into fragments).
 */
internal fun safeFileComponent(raw: String): String =
    raw.replace(Regex("[^\\p{L}\\p{M}\\p{N}_-]+"), "_").trim('_').take(40)
        .ifBlank { "horoscope" }

/**
 * Minimal paginating PDF writer (framework PdfDocument, no dependencies,
 * no permissions). All colours are print-friendly darks on white.
 */
private class PdfWriter(private val dark: Boolean = false) {
    private val doc = PdfDocument()
    private val pageW = 595 // A4 in points
    private val pageH = 842
    private val margin = 48f
    private var page: PdfDocument.Page? = null
    private var canvas: Canvas? = null
    private var y = 0f
    private var pageNo = 0

    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 23f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = if (dark) Color.rgb(0xF5, 0xC5, 0x42) else Color.rgb(0x1B, 0x27, 0x45)
    }
    private val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 16f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = if (dark) Color.rgb(0xF5, 0xC5, 0x42) else Color.rgb(0x8A, 0x5F, 0x00)
    }
    private val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 14.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = if (dark) Color.rgb(0xF5, 0xC5, 0x42) else Color.rgb(0x1B, 0x27, 0x45)
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11.5f
        color = if (dark) Color.rgb(0xF4, 0xF7, 0xFF) else Color.rgb(0x22, 0x22, 0x22)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = if (dark) Color.rgb(0xBC, 0xCB, 0xEF) else Color.rgb(0x33, 0x33, 0x33)
    }
    private val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 10f
        color = if (dark) Color.rgb(0x8E, 0x9B, 0xB8) else Color.rgb(0x66, 0x66, 0x66)
    }
    private val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (dark) Color.rgb(0x5A, 0x6E, 0x9E) else Color.rgb(0xBB, 0xC4, 0xD9)
        strokeWidth = 1f
    }
    private val zebraPaint = Paint().apply {
        color = if (dark) Color.rgb(0x1B, 0x27, 0x45) else Color.rgb(0xEE, 0xF2, 0xF9)
    }

    fun beginPage() {
        pageNo++
        page = doc.startPage(
            PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create()
        )
        canvas = page?.canvas
        // Page background mirrors the app theme (owner request):
        // dark theme -> dark PDF page, light theme -> cream page.
        canvas?.drawColor(
            if (dark) Color.rgb(0x0C, 0x13, 0x22) else Color.rgb(0xFF, 0xFB, 0xF2)
        )
        y = margin + 14f
    }

    private fun finishPage() {
        page?.let { doc.finishPage(it) }
        page = null
        canvas = null
    }

    /** Reserves vertical space, starting a new page when needed.
     *  Used so a chart and its section title never split across pages. */
    fun ensureSpace(height: Float) = ensure(height)

    private fun ensure(height: Float) {
        if (page == null) beginPage()
        if (y + height > pageH - margin) {
            finishPage()
            beginPage()
        }
    }

    fun title(text: String) {
        ensure(34f)
        canvas?.drawText(text, margin, y, titlePaint)
        y += 30f
    }

    fun nameLine(text: String) {
        ensure(24f)
        canvas?.drawText(text, margin, y, namePaint)
        y += 22f
    }

    fun subtitle(text: String) {
        ensure(18f)
        canvas?.drawText(text, margin, y, smallPaint)
        y += 20f
    }

    fun section(text: String) {
        // Keep the heading together with its content: reserve room for
        // the heading itself plus a table header and first rows, so a
        // heading never strands alone at a page foot (owner 0.6.0).
        ensure(120f)
        y += 12f
        canvas?.drawText(text, margin, y, sectionPaint)
        y += 8f
        canvas?.drawLine(margin, y, pageW - margin, y, rulePaint)
        y += 18f
    }

    fun row(label: String, value: String) {
        // Value column follows the widest label (long Tamil labels must
        // never overrun their values); long values word-wrap inside the
        // remaining page width so nothing clips at the right edge.
        val labelText = "$label:"
        val valueX = margin + maxOf(150f, labelPaint.measureText(labelText) + 14f)
        val availW = (pageW - margin - valueX).toInt().coerceAtLeast(60)
        val layout = StaticLayout.Builder.obtain(
            value, 0, value.length, android.text.TextPaint(bodyPaint), availW
        ).build()
        ensure(layout.height.toFloat() + 19f)
        val c = canvas ?: return
        c.drawText(labelText, margin, y, labelPaint)
        c.save()
        c.translate(valueX, y - bodyPaint.textSize)
        layout.draw(c)
        c.restore()
        y += maxOf(18f, layout.height.toFloat() + 2f)
    }

    fun tableHeader(cols: List<Pair<Float, String>>) {
        ensure(22f)
        cols.forEach { (x, text) -> canvas?.drawText(text, x, y, labelPaint) }
        y += 5f
        canvas?.drawLine(margin, y, pageW - margin, y, rulePaint)
        y += 17f
    }

    fun tableRow(cells: List<Pair<Float, String>>, zebra: Boolean) {
        ensure(19f)
        if (zebra) {
            canvas?.drawRect(margin - 4f, y - 12f, pageW - margin + 4f, y + 5f, zebraPaint)
        }
        cells.forEach { (x, text) -> canvas?.drawText(text, x, y, bodyPaint) }
        y += 18f
    }

    // ---- South Indian chart drawing (mirrors the app chart) ----
    private val chartSignPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 9.5f
        color = if (dark) Color.rgb(0xBC, 0xCB, 0xEF) else Color.rgb(0x5A, 0x4A, 0x2A)
    }
    private val chartPlanetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = if (dark) Color.rgb(0x7B, 0xE0, 0xB8) else Color.rgb(0xAD, 0x14, 0x57)
    }
    private val chartBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.8f
        color = if (dark) Color.rgb(0x5A, 0x6E, 0x9E) else Color.rgb(0xB0, 0x89, 0x54)
    }
    private val chartLagnaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f
        color = if (dark) Color.rgb(0xF5, 0xC5, 0x42) else Color.rgb(0x9A, 0x62, 0x00)
    }
    private val chartCentrePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 14.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        color = if (dark) Color.rgb(0xF5, 0xC5, 0x42) else Color.rgb(0x9A, 0x62, 0x00)
    }
    // Compact variants for the 2-per-row varga grid.
    private val chartSignPaintSm = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 8f
        color = if (dark) Color.rgb(0xBC, 0xCB, 0xEF) else Color.rgb(0x5A, 0x4A, 0x2A)
    }
    private val chartPlanetPaintSm = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 8.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = if (dark) Color.rgb(0x7B, 0xE0, 0xB8) else Color.rgb(0xAD, 0x14, 0x57)
    }
    private val chartPlanetPaintXs = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 7.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = if (dark) Color.rgb(0x7B, 0xE0, 0xB8) else Color.rgb(0xAD, 0x14, 0x57)
    }
    private val chartCentrePaintSm = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 10f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        color = if (dark) Color.rgb(0xF5, 0xC5, 0x42) else Color.rgb(0x9A, 0x62, 0x00)
    }

    /** Draws the South Indian grid exactly like the app screen: sign
     *  labels, planets in ascending degree order with distance gaps,
     *  lagna cell highlighted, varga name in the centre. */
    fun southIndianChart(result: ChartResult, tamil: Boolean, centerTitle: String) {
        val chartW = pageW - 2 * margin
        val totalH = (chartW / 4f) * 1.25f * 4f
        ensure(totalH + 10f)
        val drawn = southIndianChartAt(result, tamil, centerTitle, margin, y, chartW)
        y += drawn + 12f
    }

    /** Draws a South Indian chart at an explicit origin/width (compact
     *  2-per-row varga grid) and returns its height. Does not paginate. */
    fun southIndianChartAt(
        result: ChartResult,
        tamil: Boolean,
        centerTitle: String,
        x0: Float,
        y0: Float,
        chartW: Float
    ): Float {
        val cells = listOf(11, 0, 1, 2, 10, null, null, 3, 9, null, null, 4, 8, 7, 6, 5)
        fun degInSign(lon: Double): Double = ((lon % 30.0) + 30.0) % 30.0
        val bySign = result.planets
            .filter { it.graha in Names.GRAHAS_9 }
            .groupBy { it.signIndex }
            .mapValues { (_, ps) -> ps.sortedBy { degInSign(it.siderealLon) } }
        val ascSign = com.universalrp.rpastrology.kp.Nakshatra.signIndexOf(result.ascendantSidereal)
        val compact = chartW < 300f
        val signPaint = if (compact) chartSignPaintSm else chartSignPaint
        val planetPaint = if (compact) chartPlanetPaintSm else chartPlanetPaint
        val centrePaint = if (compact) chartCentrePaintSm else chartCentrePaint
        val planetStart = if (compact) 24f else 30f
        val lineStep = if (compact) 11f else 14f
        val cellW = chartW / 4f
        val cellH = cellW * 1.25f
        val totalH = cellH * 4f
        val c = canvas ?: return totalH
        for (row in 0 until 4) {
            for (col in 0 until 4) {
                val sign = cells[row * 4 + col] ?: continue
                val x = x0 + col * cellW
                val top = y0 + row * cellH
                val isAsc = sign == ascSign
                c.drawRect(
                    x, top, x + cellW, top + cellH,
                    if (isAsc) chartLagnaPaint else chartBorderPaint
                )
                c.drawText(
                    Names.sign(sign, tamil) + if (isAsc) " \u2605" else "",
                    x + 5f, top + if (compact) 11f else 13f, signPaint
                )
                val cellPlanets = bySign[sign].orEmpty()
                // Lay out natural positions first, then compress the whole
                // stack if it would spill past the cell border (crowded
                // signs like 7 planets in D2 கடகம்) — never overflow.
                val rawYs = ArrayList<Float>(cellPlanets.size)
                var rawY = planetStart
                var prevDeg = -1.0
                cellPlanets.forEach { pl ->
                    val d = degInSign(pl.siderealLon)
                    if (prevDeg >= 0) {
                        val gap = d - prevDeg
                        rawY += when {
                            gap > 8.0 -> if (compact) 5f else 7f
                            gap > 4.0 -> if (compact) 3f else 4f
                            gap > 2.0 -> 2f
                            else -> 0f
                        }
                    }
                    prevDeg = d
                    rawYs += rawY
                    rawY += lineStep
                }
                val lastRaw = rawYs.lastOrNull() ?: planetStart
                val fitLimit = cellH - 5f
                val shrink = if (lastRaw > fitLimit && lastRaw > planetStart) {
                    ((fitLimit - planetStart) / (lastRaw - planetStart)).coerceIn(0.4f, 1f)
                } else 1f
                val cellPaint = if (compact && shrink < 0.85f) chartPlanetPaintXs else planetPaint
                cellPlanets.forEachIndexed { idx, pl ->
                    val ty = top + planetStart + (rawYs[idx] - planetStart) * shrink
                    c.drawText(
                        "${pl.graha.short(tamil)} ${AstroMath.formatShortInSign(pl.siderealLon)}" +
                            if (pl.retrograde) " (R)" else "",
                        x + 5f, ty, cellPaint
                    )
                }
            }
        }
        if (centerTitle.isNotBlank()) {
            val cx = x0 + chartW / 2f
            val cy = y0 + totalH / 2f
            val lines = centerTitle.split("\n")
            // Auto-scale long varga names so the title always stays
            // strictly inside the centre square with padding.
            val maxW = chartW / 2f - 12f
            val savedSize = centrePaint.textSize
            var fitted = savedSize
            lines.forEach { line ->
                val wdt = centrePaint.measureText(line)
                if (wdt > maxW && wdt > 0f) fitted = minOf(fitted, savedSize * maxW / wdt)
            }
            centrePaint.textSize = maxOf(fitted, 5.5f)
            var ty = cy - (lines.size - 1) * (if (compact) 8f else 10f) + 5f
            lines.forEach { line ->
                c.drawText(line, cx, ty, centrePaint)
                ty += if (compact) 15f else 20f
            }
            centrePaint.textSize = savedSize
        }
        return totalH
    }

    /** Visual KP (Placidus) bhava chart: South Indian grid where each
     *  cell shows the cusp(s) falling in that sign (Roman numeral +
     *  degree) and the planets placed by their Placidus bhava. */
    fun kpBhavaChart(result: ChartResult, tamil: Boolean) {
        val cells = listOf(11, 0, 1, 2, 10, null, null, 3, 9, null, null, 4, 8, 7, 6, 5)
        val roman = listOf(
            "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII"
        )
        val chartW = pageW - 2 * margin
        val cellW = chartW / 4f
        val cellH = cellW * 1.25f
        val totalH = cellH * 4f
        ensure(totalH + 10f)
        val c = canvas ?: return
        val cuspsBySign = (1..12).groupBy { h ->
            Nakshatra.signIndexOf(result.cuspsSidereal[h - 1])
        }
        val planetsBySign = result.planets
            .filter { it.graha in Names.GRAHAS_9 }
            .groupBy { pl ->
                val bhava = com.universalrp.rpastrology.kp.KpSignificatorEngine
                    .cuspHouseOf(result, pl.siderealLon)
                Nakshatra.signIndexOf(result.cuspsSidereal[bhava - 1])
            }
        val ascSign = Nakshatra.signIndexOf(result.ascendantSidereal)
        val x0 = margin
        val y0 = y
        for (row in 0 until 4) {
            for (col in 0 until 4) {
                val sign = cells[row * 4 + col] ?: continue
                val x = x0 + col * cellW
                val top = y0 + row * cellH
                val isAsc = sign == ascSign
                c.drawRect(
                    x, top, x + cellW, top + cellH,
                    if (isAsc) chartLagnaPaint else chartBorderPaint
                )
                c.drawText(
                    Names.sign(sign, tamil) + if (isAsc) " \u2605" else "",
                    x + 5f, top + 13f, chartSignPaint
                )
                var ty = top + 28f
                cuspsBySign[sign].orEmpty().forEach { h ->
                    val cusp = result.cuspsSidereal[h - 1]
                    c.drawText(
                        "${roman[h - 1]} ${AstroMath.formatShortInSign(cusp)}",
                        x + 5f, ty, chartSignPaint
                    )
                    ty += 13f
                }
                ty += 4f
                planetsBySign[sign].orEmpty().forEach { pl ->
                    c.drawText(
                        "${pl.graha.short(tamil)} ${AstroMath.formatShortInSign(pl.siderealLon)}" +
                            if (pl.retrograde) " (R)" else "",
                        x + 5f, ty, chartPlanetPaint
                    )
                    ty += 14f
                }
            }
        }
        y = y0 + totalH + 12f
    }

    fun note(text: String) {
        val width = (pageW - 2 * margin).toInt()
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, android.text.TextPaint(smallPaint), width)
            .build()
        ensure(layout.height.toFloat() + 10f)
        val c = canvas ?: return
        c.save()
        c.translate(margin, y - smallPaint.textSize)
        layout.draw(c)
        c.restore()
        y += layout.height + 8f
    }

    /** Wrapped paragraph in body text (narrative summaries). */
    fun paragraph(text: String) {
        val width = (pageW - 2 * margin).toInt()
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, android.text.TextPaint(bodyPaint), width)
            .build()
        ensure(layout.height.toFloat() + 10f)
        val c = canvas ?: return
        c.save()
        c.translate(margin, y - bodyPaint.textSize)
        layout.draw(c)
        c.restore()
        y += layout.height + 8f
    }

    fun cursorY(): Float = y

    fun advanceY(delta: Float) {
        y += delta
    }

    /** Side-by-side captions for a compact chart pair (2-per-row grid). */
    fun pairCaptions(left: String, right: String) {
        val c = canvas ?: return
        c.drawText(left, margin, y, sectionPaint)
        if (right.isNotBlank()) {
            c.drawText(right, margin + (pageW - 2 * margin - 9f) / 2f + 9f, y, sectionPaint)
        }
        y += 20f
    }

    fun writeTo(file: File) {
        finishPage()
        FileOutputStream(file).use { out -> doc.writeTo(out) }
        doc.close()
    }
}

private fun pdfFile(context: Context, baseName: String): File {
    val dir = File(context.cacheDir, "horoscopes").apply { mkdirs() }
    return File(dir, "${safeFileComponent(baseName)}.pdf")
}

private fun PdfWriter.birthSection(
    tamil: Boolean,
    name: String,
    dateTime: String,
    weekday: String?,
    place: String,
    latLon: String,
    zone: String,
    mapsLink: String
) {
    section(L(tamil, "Birth Details", "பிறப்பு விவரம்"))
    if (name.isNotBlank()) row(L(tamil, "Name", "பெயர்"), name)
    row(
        L(tamil, "Date & Time", "தேதி & நேரம்"),
        if (weekday.isNullOrBlank()) dateTime else "$dateTime · $weekday"
    )
    row(L(tamil, "Place", "பிறப்பிடம்"), place)
    row(L(tamil, "Coordinates", "ஆயத்தொலைவுகள்"), latLon)
    row(L(tamil, "Time Zone", "நேர மண்டலம்"), zone)
    row(L(tamil, "Map", "வரைபடம்"), mapsLink)
}

/**
 * Full horoscope PDF for a calculated chart: birth details, lagna/moon,
 * graha position table, Vimshottari timetable and panchangam at birth.
 */
fun createHoroscopePdf(
    context: Context,
    input: BirthInput,
    result: ChartResult?,
    tamil: Boolean
): File {
    val file = pdfFile(context, "RP_Horoscope_${input.name.ifBlank { "Chart" }}")
    val w = PdfWriter()
    val zone = input.zoneId
    val mapsLink = "google.com/maps?q=" +
        CoordinateParser.format(input.latitudeDeg) + "," +
        CoordinateParser.format(input.longitudeDeg)

    w.title(L(tamil, "RP Astrology", "ஆர்.பி. ஜோதிடம்"))
    w.subtitle(L(tamil, "Horoscope · KP System", "ஜாதகம் · KP முறை"))
    w.nameLine(input.name.ifBlank { pdfLocalDateTime(input.localDateTime) })

    val weekday = input.localDateTime.dayOfWeek.getDisplayName(
        TextStyle.FULL, Locale(if (tamil) "ta" else "en")
    )
    val placeName = PlaceAtlas.nearest(input.latitudeDeg, input.longitudeDeg)
        ?.name(tamil) ?: "—"
    w.birthSection(
        tamil = tamil,
        name = input.name,
        dateTime = pdfLocalDateTime(input.localDateTime),
        weekday = weekday,
        place = placeName,
        latLon = "${CoordinateParser.format(input.latitudeDeg)}, " +
            CoordinateParser.format(input.longitudeDeg),
        zone = zone.id,
        mapsLink = mapsLink
    )

    if (result != null) {
        val ascSign = Nakshatra.signIndexOf(result.ascendantSidereal)
        val ascStar = Nakshatra.starIndexOf(result.ascendantSidereal)
        val ascPada = Nakshatra.padaOf(result.ascendantSidereal)
        val moon = result.moon
        val (balY, balM, balD) = Vimshottari.splitDays(result.dashaBalanceDays)

        w.section(L(tamil, "Key Points", "முக்கிய குறிப்புகள்"))
        w.row(
            L(tamil, "Lagna", "லக்னம்"),
            "${Names.sign(ascSign, tamil)} ${AstroMath.formatInSign(result.ascendantSidereal)}" +
                " · ${Names.star(ascStar, tamil)}-$ascPada"
        )
        w.row(
            L(tamil, "Moon", "சந்திரன்"),
            "${Names.sign(moon.signIndex, tamil)} ${AstroMath.formatInSign(moon.siderealLon)}" +
                " · ${Names.star(moon.starIndex, tamil)}-${moon.pada}"
        )
        w.row(
            L(tamil, "Star Lord", "நட்சத்திர அதிபதி"),
            moon.starLord.name(tamil)
        )
        w.row(
            L(tamil, "Dasha Balance", "தசா இருப்பு"),
            "${result.dashaBalanceLord.name(tamil)} — ${balY}y ${balM}m ${balD}d"
        )

        w.section(L(tamil, "Graha Positions", "கிரக நிலைகள்"))
        grahaTable(w, result, tamil)

        val birthInstant = input.localDateTime.atZone(zone).toInstant()
        val periods = Vimshottari.mahadashas(birthInstant, moon.siderealLon, count = 9)
        w.section(L(tamil, "Vimshottari Dasha", "விம்சோத்தரி தசா"))
        w.tableHeader(
            listOf(
                48f to L(tamil, "Lord", "அதிபதி"),
                176f to L(tamil, "From", "தொடக்கம்"),
                356f to L(tamil, "To", "முடிவு")
            )
        )
        periods.forEachIndexed { i, per ->
            w.tableRow(
                listOf(
                    48f to per.lord.name(tamil),
                    176f to pdfInstantDate(per.start, zone),
                    356f to pdfInstantDate(per.end, zone)
                ),
                zebra = i % 2 == 1
            )
        }

        val sunLon = result.planet(com.universalrp.rpastrology.kp.Graha.SUN).siderealLon
        val tithi = PanchangamEngine.tithi(sunLon, moon.siderealLon)
        w.section(L(tamil, "Panchangam (at birth)", "பஞ்சாங்கம் (பிறப்பில்)"))
        w.row(
            L(tamil, "Weekday", "வாரம்"),
            weekday
        )
        w.row(
            L(tamil, "Tithi", "திதி"),
            PanchangamEngine.tithiName(tithi, tamil) + " · " +
                if (tithi.waxing) L(tamil, "Shukla Paksha", "வளர்பிறை")
                else L(tamil, "Krishna Paksha", "தேய்பிறை")
        )
        w.row(
            L(tamil, "Yoga", "யோகம்"),
            PanchangamEngine.yogaName(
                PanchangamEngine.yogaIndex(sunLon, moon.siderealLon), tamil
            )
        )
        w.row(
            L(tamil, "Karana", "கரணம்"),
            PanchangamEngine.karanaName(
                PanchangamEngine.karanaIndex(sunLon, moon.siderealLon), tamil
            )
        )
        w.row(
            L(tamil, "Star", "நட்சத்திரம்"),
            "${Names.star(moon.starIndex, tamil)}-${moon.pada}"
        )
    }

    w.note(
        L(
            tamil,
            "Generated by RP Astrology · KP New ayanamsa · Placidus houses · " +
                "Mean Node · Vimshottari year = 365.256364 days.",
            "RP Astrology யால் உருவாக்கப்பட்டது · KP New அயனாம்சம் · " +
                "Placidus பாவங்கள் · மீன் நோட் · விம்சோத்தரி ஆண்டு = 365.256364 நாட்கள்."
        )
    )
    w.writeTo(file)
    return file
}

/** Profile-only PDF (birth details; open the profile in the app for the chart). */
fun createProfilePdf(context: Context, p: ChartProfile, tamil: Boolean): File {
    val wDark = com.universalrp.rpastrology.engine.AppPrefs.dark(context.applicationContext)
    val file = pdfFile(
        context,
        "RP_Profile_${p.name.ifBlank { p.dateIso }}"
    )
    val w = PdfWriter(wDark)
    w.title(L(tamil, "RP Astrology", "ஆர்.பி. ஜோதிடம்"))
    w.subtitle(L(tamil, "Horoscope · KP System", "ஜாதகம் · KP முறை"))
    w.nameLine(p.name.ifBlank { "${p.dateIso} ${p.timeHms}" })
    w.birthSection(
        tamil = tamil,
        name = p.name,
        dateTime = "${p.dateIso} ${p.timeHms}",
        weekday = null,
        place = p.placeLabel.ifBlank { "—" },
        latLon = "${CoordinateParser.format(p.lat)}, ${CoordinateParser.format(p.lon)}",
        zone = p.zoneId,
        mapsLink = "google.com/maps?q=" +
            CoordinateParser.format(p.lat) + "," + CoordinateParser.format(p.lon)
    )
    w.note(
        L(
            tamil,
            "Open this profile in RP Astrology to view the full chart and share " +
                "the complete horoscope PDF.",
            "முழு ஜாதகத்தையும் முழுமையான PDF ஐயும் காண இந்த சுயவிவரத்தை " +
                "RP Astrology-இல் திறக்கவும்."
        )
    )
    w.writeTo(file)
    return file
}

private fun unwrapToActivity(context: Context): ComponentActivity? {
    var ctx: Context? = context
    while (ctx is ContextWrapper) {
        if (ctx is ComponentActivity) return ctx
        ctx = ctx.baseContext
    }
    return ctx as? ComponentActivity
}

/**
 * Shares a generated PDF file via the system chooser (FileProvider URI,
 * no permissions). Falls back to copying [fallbackText] to the clipboard
 * so sharing can never crash the app.
 */
fun sharePdfFile(context: Context, subject: String, file: File, fallbackText: String) {
    val activity = unwrapToActivity(context)
    val uri = runCatching {
        FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    }.getOrNull()
    val shared = uri != null && runCatching {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        safeStartActivity(
            context,
            Intent.createChooser(send, subject).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        )
        true
    }.getOrDefault(false)
    if (!shared) {
        runCatching {
            val clipboard =
                context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(subject, fallbackText))
        }
    }
}

// ---------------------------------------------------------------------
// Page-specific PDF: the Share button exports the CURRENT page with
// its full details (requested 2026-12-26). Call from a background
// thread: transit/hora pages use the native ephemeris.
// ---------------------------------------------------------------------

/** One app page (tab) that can be exported as its own PDF. */
enum class PdfPage(val en: String, val ta: String) {
    // Order = all-pages PDF order, mirroring the result tabs:
    // Details first, Prediction near the end, Porutham last.
    // (Hora is a home-page tool now; its PDF page stays, second-to-last.)
    DETAILS("Details & Panchangam", "விவரங்கள் & பஞ்சாங்கம்"),
    KUNDALI("Kundali & Graha Positions", "குண்டலி & கிரக நிலைகள்"),
    BHAVA("Bhava Chart (Cusps)", "பாவ கட்டம் (முனைகள்)"),
    CUSPAL("Cuspal Links", "முனை இணைப்புகள்"),
    DASHA("Vimshottari Dasha", "விம்சோத்தரி தசா"),
    TRANSIT("Transit Cuspal Links", "கோசார முனை இணைப்புகள்"),
    SIGNIFICATORS("Significators", "காரகர்கள்"),
    ASPECTS("Aspects", "அம்சங்கள்"),
    TARABALAM("Tarabalam", "தாராபலம்"),
    ASHTAKAVARGA("Ashtakavarga", "அஷ்டகவர்கம்"),
    SHADBALA("Shadbala & Bhava Bala", "ஷட்பலம் & பாவ பலம்"),
    PREDICTION("Prediction (KP)", "பலன் (KP)"),
    HORA("Hora Chart", "ஹோரா கட்டம்"),
    PORUTHAM("Porutham Match", "பொருத்தம்");

    fun title(tamil: Boolean): String = if (tamil) ta else en
}

/** Clock time only (hh:mm:ss AM/PM) for compact PDF hora rows. */
private fun formatTimeOnlyPdf(
    instant: java.time.Instant,
    zone: java.time.ZoneId,
    tamil: Boolean
): String = java.time.format.DateTimeFormatter.ofPattern(
    "hh:mm:ss a", java.util.Locale(if (tamil) "ta" else "en")
).format(instant.atZone(zone))

/** Tab index in ChartResultScreen -> exported page. */
fun pageForTab(tab: Int): PdfPage = when (tab) {
    1 -> PdfPage.KUNDALI
    2 -> PdfPage.BHAVA
    3 -> PdfPage.CUSPAL
    4 -> PdfPage.DASHA
    5 -> PdfPage.TRANSIT
    6 -> PdfPage.SIGNIFICATORS
    7 -> PdfPage.ASPECTS
    8 -> PdfPage.PREDICTION
    9 -> PdfPage.TARABALAM
    10 -> PdfPage.HORA
    11 -> PdfPage.ASHTAKAVARGA
    12 -> PdfPage.SHADBALA
    13 -> PdfPage.PORUTHAM
    else -> PdfPage.DETAILS
}

/**
 * Full-details PDF of a single page. [partnerStar]/[partnerSign] are the
 * Porutham partner's Moon star/sign (0-based, -1 = not selected).
 */
fun createPagePdf(
    context: Context,
    input: BirthInput,
    result: ChartResult,
    tamil: Boolean,
    page: PdfPage,
    partnerStar: Int = -1,
    partnerSign: Int = -1,
    dark: Boolean = false,
    settings: com.universalrp.rpastrology.engine.AstrologySettings =
        com.universalrp.rpastrology.engine.AstrologySettings.DEFAULT,
    now: java.time.Instant = java.time.Instant.now()
): File {
    val file = pdfFile(context, "RP_${page.name}_${input.name.ifBlank { "Chart" }}")
    val w = PdfWriter(dark)
    val zone = input.zoneId
    val ascSign = com.universalrp.rpastrology.kp.Nakshatra.signIndexOf(result.ascendantSidereal)
    val moon = result.moon
    val weekday = input.localDateTime.dayOfWeek.getDisplayName(
        TextStyle.FULL, Locale(if (tamil) "ta" else "en")
    )
    val placeName = PlaceAtlas.nearest(input.latitudeDeg, input.longitudeDeg)?.name(tamil) ?: "—"

    w.title(L(tamil, "RP Astrology", "ஆர்.பி. ஜோதிடம்"))
    w.subtitle(L(tamil, "Horoscope · KP System", "ஜாதகம் · KP முறை"))
    w.nameLine(input.name.ifBlank { pdfLocalDateTime(input.localDateTime) })
    w.section(page.title(tamil))
    w.birthSection(
        tamil = tamil,
        name = input.name,
        dateTime = pdfLocalDateTime(input.localDateTime),
        weekday = weekday,
        place = placeName,
        latLon = "${CoordinateParser.format(input.latitudeDeg)}, " +
            CoordinateParser.format(input.longitudeDeg),
        zone = zone.id,
        mapsLink = "google.com/maps?q=" +
            CoordinateParser.format(input.latitudeDeg) + "," +
            CoordinateParser.format(input.longitudeDeg)
    )

    writePdfPage(w, context, input, result, tamil, page, partnerStar, partnerSign, ascSign, moon, weekday, settings, now)

    w.note(
        L(
            tamil,
            "Generated by RP Astrology · KP New ayanamsa · Placidus houses · " +
                "Mean Node · Vimshottari year = 365.256364 days. Page: " + page.title(false) + ".",
            "RP Astrology யால் உருவாக்கப்பட்டது · KP New அயனாம்சம் · " +
                "Placidus பாவங்கள் · மீன் நோட் · விம்சோத்தரி ஆண்டு = 365.256364 நாட்கள். " +
                "பக்கம்: " + page.title(true) + "."
        )
    )
    w.writeTo(file)
    return file
}

private fun writePdfPage(
    w: PdfWriter,
    context: Context,
    input: BirthInput,
    result: ChartResult,
    tamil: Boolean,
    page: PdfPage,
    partnerStar: Int,
    partnerSign: Int,
    ascSign: Int,
    moon: com.universalrp.rpastrology.engine.PlanetPosition,
    weekday: String,
    settings: com.universalrp.rpastrology.engine.AstrologySettings,
    now: java.time.Instant
) {
    val zone = input.zoneId
    val sunSid = result.planet(com.universalrp.rpastrology.kp.Graha.SUN).siderealLon
    when (page) {
        PdfPage.DETAILS -> {
            val (balY, balM, balD) = Vimshottari.splitDays(result.dashaBalanceDays)
            w.section(L(tamil, "Key Points", "முக்கிய குறிப்புகள்"))
            w.row(
                L(tamil, "Lagna", "லக்னம்"),
                "${Names.sign(ascSign, tamil)} ${AstroMath.formatInSign(result.ascendantSidereal)}" +
                    " · ${Names.star(com.universalrp.rpastrology.kp.Nakshatra.starIndexOf(result.ascendantSidereal), tamil)}-" +
                    "${com.universalrp.rpastrology.kp.Nakshatra.padaOf(result.ascendantSidereal)}"
            )
            w.row(
                L(tamil, "Moon", "சந்திரன்"),
                "${Names.sign(moon.signIndex, tamil)} ${AstroMath.formatInSign(moon.siderealLon)}" +
                    " · ${Names.star(moon.starIndex, tamil)}-${moon.pada}"
            )
            w.row(L(tamil, "Dasha Balance", "தசா இருப்பு"),
                "${result.dashaBalanceLord.name(tamil)} — ${balY}y ${balM}m ${balD}d")
            val tithi = PanchangamEngine.tithi(sunSid, moon.siderealLon)
            val sunSign = com.universalrp.rpastrology.kp.Nakshatra.signIndexOf(sunSid)
            val times = sunTimesForDay(context, input.localDateTime.toLocalDate(), zone,
                input.latitudeDeg, input.longitudeDeg)
            w.section(L(tamil, "Panchangam (at birth)", "பஞ்சாங்கம் (பிறப்பில்)"))
            w.row(L(tamil, "Weekday", "வாரம்"), weekday)
            w.row(L(tamil, "Tithi", "திதி"),
                PanchangamEngine.tithiName(tithi, tamil) + " · " +
                    if (tithi.waxing) L(tamil, "Shukla Paksha", "வளர்பிறை")
                    else L(tamil, "Krishna Paksha", "தேய்பிறை"))
            w.row(L(tamil, "Tithi lord", "திதி அதிபதி"),
                PanchangamEngine.tithiLord(tithi.index).name(tamil))
            w.row(L(tamil, "Yoga", "யோகம்"),
                PanchangamEngine.yogaName(PanchangamEngine.yogaIndex(sunSid, moon.siderealLon), tamil) +
                    " · " + PanchangamEngine.yogaLord(
                        PanchangamEngine.yogaIndex(sunSid, moon.siderealLon)).name(tamil))
            w.row(L(tamil, "Karana", "கரணம்"),
                PanchangamEngine.karanaName(PanchangamEngine.karanaIndex(sunSid, moon.siderealLon), tamil))
            w.row(L(tamil, "Star", "நட்சத்திரம்"), "${Names.star(moon.starIndex, tamil)}-${moon.pada}")
            w.row(L(tamil, "Star lord", "நட்சத்திர அதிபதி"), moon.starLord.name(tamil))
            w.row(L(tamil, "Star devata", "நட்சத்திர தேவதை"),
                PanchangamEngine.nakshatraDevataName(moon.starIndex, tamil))
            w.row(L(tamil, "Tamil year", "தமிழ் வருடம்"),
                PanchangamEngine.tamilYearName(input.localDateTime.toLocalDate(), tamil))
            w.row(L(tamil, "Tamil month", "தமிழ் மாதம்"),
                PanchangamEngine.tamilMonthName(sunSign, tamil) + " · " +
                    PanchangamEngine.seasonName(sunSign, tamil) + " · " +
                    PanchangamEngine.monthTatwa(sunSign).name(tamil))
            val sr = times.sunrise
            val ss = times.sunset
            val nsr = times.nextSunrise
            if (sr != null && ss != null && nsr != null) {
                val birth = input.localDateTime.atZone(zone).toInstant()
                val wd = sr.atZone(zone).dayOfWeek
                if (!birth.isBefore(sr)) {
                    w.row(L(tamil, "Sunrise / Sunset", "சூரிய உதயம்/மறைவு"),
                        "${pdfInstantDateTime(sr, zone)} / ${pdfInstantDateTime(ss, zone)}")
                    w.row(L(tamil, "Hora lord", "ஹோரா அதிபதி"),
                        PanchangamEngine.horaLordAt(sr, ss, nsr, birth, wd).name(tamil))
                    val rk = PanchangamEngine.kalamWindow(
                        PanchangamEngine.KalamKind.RAHU_KALAM, wd, sr, ss)
                    val yg = PanchangamEngine.kalamWindow(
                        PanchangamEngine.KalamKind.YAMAGANDAM, wd, sr, ss)
                    val gl = PanchangamEngine.kalamWindow(
                        PanchangamEngine.KalamKind.GULIKAI, wd, sr, ss)
                    w.row(L(tamil, "Rahu Kalam", "ராகு காலம்"),
                        "${pdfInstantDateTime(rk.first, zone)}–${pdfInstantDateTime(rk.second, zone)}")
                    w.row(L(tamil, "Yamagandam", "எமகண்டம்"),
                        "${pdfInstantDateTime(yg.first, zone)}–${pdfInstantDateTime(yg.second, zone)}")
                    w.row(L(tamil, "Gulikai", "குளிகை"),
                        "${pdfInstantDateTime(gl.first, zone)}–${pdfInstantDateTime(gl.second, zone)}")
                    val bmStart = sr.minusSeconds(96 * 60)
                    val bmEnd = sr.minusSeconds(48 * 60)
                    w.row(L(tamil, "Brahma Muhurtham", "பிரம்ம முகூர்த்தம்"),
                        "${pdfInstantDateTime(bmStart, zone)}–${pdfInstantDateTime(bmEnd, zone)}")
                    if (!birth.isAfter(ss)) {
                        val nazhigai = (birth.toEpochMilli() - sr.toEpochMilli()) / 1_440_000.0
                        w.row(L(tamil, "Udhayathi Nazhigai", "உதயாதி நாழிகை"),
                            "%.2f".format(nazhigai))
                    }
                }
            }
            val avk = PanchangamEngine.avkahada(moon.signIndex, moon.starIndex)
            w.section(L(tamil, "Avkahada Basics", "அவகஹட அடிப்படைகள்"))
            w.row(L(tamil, "Varna", "வர்ணம்"), avk.varna.name(tamil))
            w.row(L(tamil, "Tatwa", "தத்துவம்"), avk.tatwa.name(tamil))
            w.row(L(tamil, "Nadi", "நாடி"), avk.nadi.name(tamil))
            w.row(L(tamil, "Gana", "கணம்"), avk.gana.name(tamil))
        }

        PdfPage.KUNDALI -> {
            w.ensureSpace(685f)
            w.section(L(tamil, "Rasi Chart (D1)", "இராசி கட்டம் (D1)"))
            w.southIndianChart(result, tamil, Names.vargaCenter(1, tamil))
            w.section(L(tamil, "Graha Positions", "கிரக நிலைகள்"))
            grahaTable(w, result, tamil)
            w.section(L(tamil, "Navamsa (D9) Signs", "நவாம்ச (D9) ராசிகள்"))
            w.tableHeader(
                listOf(
                    48f to L(tamil, "Graha", "கிரகம்"),
                    143f to L(tamil, "D9 Sign", "D9 ராசி"),
                    213f to L(tamil, "Degree", "பாகை"),
                    288f to L(tamil, "D9 Star-Pada", "D9 நட்சத்திரம்-பாதம்")
                )
            )
            result.planets.filter { it.graha in com.universalrp.rpastrology.kp.Names.GRAHAS_9 }
                .forEachIndexed { i, p ->
                val d9Sign = com.universalrp.rpastrology.kp.Vargas.signOf(p.siderealLon, 9)
                val d9Lon = d9Sign * 30.0 +
                    com.universalrp.rpastrology.kp.Vargas.degreeInVargaSign(p.siderealLon, 9)
                val d9Star = com.universalrp.rpastrology.kp.Nakshatra.starIndexOf(d9Lon)
                w.tableRow(
                    listOf(
                        48f to p.graha.name(tamil) + if (p.retrograde) " (R)" else "",
                        143f to Names.sign(d9Sign, tamil),
                        213f to AstroMath.formatInSign(d9Lon),
                        288f to "${Names.star(d9Star, tamil)}-" +
                            "${com.universalrp.rpastrology.kp.Nakshatra.padaOf(d9Lon)}"
                    ),
                    zebra = i % 2 == 1
                )
            }
            // Divisional charts D2..D144 in a compact 2-per-row grid
            // (D1 above stays full-sized; owner 0.6.0).
            val vargas = com.universalrp.rpastrology.kp.Vargas.SUPPORTED.filter { it != 1 }
            val miniW = (595f - 96f - 9f) / 2f
            val miniH = (miniW / 4f) * 1.25f * 4f
            fun syntheticFor(v: Int): ChartResult {
                fun vLon(lon: Double): Double =
                    com.universalrp.rpastrology.kp.Vargas.signOf(lon, v) * 30.0 +
                        com.universalrp.rpastrology.kp.Vargas.degreeInVargaSign(lon, v)
                return result.copy(
                    ascendantSidereal = vLon(result.ascendantSidereal),
                    planets = result.planets.map { p ->
                        p.copy(
                            signIndex = com.universalrp.rpastrology.kp.Vargas.signOf(p.siderealLon, v),
                            siderealLon = vLon(p.siderealLon)
                        )
                    }
                )
            }
            w.ensureSpace(miniH + 110f)
            w.section(L(tamil, "Divisional Charts (D2-D144)", "பிரிவு கட்டங்கள் (D2-D144)"))
            vargas.chunked(2).forEach { pair ->
                w.ensureSpace(miniH + 36f)
                val leftTitle = Names.vargaCenter(pair[0], tamil).replace("\n", " \u00b7 ")
                val rightTitle = pair.getOrNull(1)
                    ?.let { Names.vargaCenter(it, tamil).replace("\n", " \u00b7 ") } ?: ""
                w.pairCaptions(leftTitle, rightTitle)
                val yTop = w.cursorY()
                w.southIndianChartAt(
                    syntheticFor(pair[0]), tamil, Names.vargaCenter(pair[0], tamil),
                    48f, yTop, miniW
                )
                pair.getOrNull(1)?.let { v2 ->
                    w.southIndianChartAt(
                        syntheticFor(v2), tamil, Names.vargaCenter(v2, tamil),
                        48f + miniW + 9f, yTop, miniW
                    )
                }
                w.advanceY(miniH + 14f)
            }
        }

        PdfPage.BHAVA -> {
            w.section(L(tamil, "Bhava Cusps", "பாவ முனைகள்"))
            w.tableHeader(listOf(
                48f to L(tamil, "Bhava", "பாவம்"),
                100f to L(tamil, "Sign", "ராசி"),
                205f to L(tamil, "Degree", "பாகை"),
                305f to L(tamil, "Star-Pada", "நட்சத்திரம்-பாதம்"),
                430f to L(tamil, "Lord", "அதிபதி"),
                492f to L(tamil, "Sub", "சப்")
            ))
            for (h in 1..12) {
                val cusp = result.cuspsSidereal[h - 1]
                val signIdx = com.universalrp.rpastrology.kp.Nakshatra.signIndexOf(cusp)
                val starIdx = com.universalrp.rpastrology.kp.Nakshatra.starIndexOf(cusp)
                val sub = com.universalrp.rpastrology.kp.SubLordTable.subLordOf(cusp).lord
                w.tableRow(
                    listOf(
                        48f to h.toString(),
                        100f to Names.sign(signIdx, tamil),
                        205f to AstroMath.formatInSign(cusp),
                        305f to "${Names.star(starIdx, tamil)}-${com.universalrp.rpastrology.kp.Nakshatra.padaOf(cusp)}",
                        430f to Names.SIGN_LORDS[signIdx].name(tamil),
                        492f to sub.name(tamil)
                    ),
                    zebra = h % 2 == 0
                )
            }
            w.section(L(tamil, "KP Bhava Chart (Placidus)", "KP பாவ கட்டம் (Placidus)"))
            w.kpBhavaChart(result, tamil)
        }

        PdfPage.CUSPAL -> {
            w.section(L(tamil, "Cuspal (Sub Lord) Links — Devaraj Method", "முனை (சப்) இணைப்புகள் — தேவராஜ் முறை"))
            w.tableHeader(listOf(
                48f to L(tamil, "Bhava", "பாவம்"),
                100f to L(tamil, "Sub Lord (A)", "சப் (A)"),
                195f to L(tamil, "A's Star Lord", "A நட். அதிபதி"),
                315f to L(tamil, "A's Sub Lord", "A சப்"),
                410f to L(tamil, "Effective links", "பயன் இணைப்புகள்")
            ))
            com.universalrp.rpastrology.kp.KpSignificatorEngine.cuspLinks(result)
                .filter { it.subLordA in com.universalrp.rpastrology.kp.Names.GRAHAS_9 }
                .forEachIndexed { i, link ->
                    w.tableRow(
                        listOf(
                            48f to link.house.toString(),
                            100f to link.subLordA.name(tamil),
                            195f to link.aStarLord.name(tamil),
                            315f to link.aSubLord.name(tamil),
                            410f to link.effectiveLinks.joinToString(", ")
                        ),
                        zebra = i % 2 == 1
                    )
                }
            w.section(L(tamil, "Cuspal Links — Baskaran Method", "முனை இணைப்புகள் — பாஸ்கரன் முறை"))
            val bcusps = com.universalrp.rpastrology.kp.KpSignificatorEngine.baskaranCusps(result)
            w.tableHeader(listOf(
                48f to L(tamil, "Bhava", "பாவம்"),
                120f to L(tamil, "Sub Lord", "சப்"),
                210f to L(tamil, "Bhava", "பாவம்"),
                320f to L(tamil, "Star (Bhava)", "நட்.அதி (பாவம்)"),
                440f to L(tamil, "Sub (Bhava)", "சப் (பாவம்)")
            ))
            bcusps.forEachIndexed { i, c ->
                w.tableRow(
                    listOf(
                        48f to c.house.toString(),
                        120f to c.subLord.name(tamil),
                        210f to c.subLordHouse.toString(),
                        320f to c.subLordStarLordHouse.toString(),
                        440f to c.subLordSubLordHouse.toString()
                    ),
                    zebra = i % 2 == 1
                )
            }
            w.section(L(tamil, "Baskaran Planet Significators", "பாஸ்கரன் கிரக காரகர்கள்"))
            w.tableHeader(listOf(
                48f to L(tamil, "Graha", "கிரகம்"),
                180f to L(tamil, "Significator Houses", "காரக பாவங்கள்"),
                380f to L(tamil, "Cusps", "முனைகள்")
            ))
            com.universalrp.rpastrology.kp.KpSignificatorEngine.baskaranPlanets(result)
                .filter { it.planet in com.universalrp.rpastrology.kp.Names.GRAHAS_9 }
                .forEachIndexed { i, p ->
                    w.tableRow(
                        listOf(
                            48f to p.planet.name(tamil),
                            180f to p.significatorHouses.joinToString(", "),
                            380f to p.cusps.joinToString(", ")
                        ),
                        zebra = i % 2 == 1
                    )
                }
        }

        PdfPage.DASHA -> {
            val birthInstant = input.localDateTime.atZone(zone).toInstant()
            val chain = Vimshottari.runningChain(birthInstant, moon.siderealLon, java.time.Instant.now())
            if (chain.isNotEmpty()) {
                w.section(L(tamil, "Running Periods (now)", "நடக்கும் காலங்கள் (தற்போது)"))
                chain.forEachIndexed { idx, per ->
                    val levelLabel = when (idx) {
                        0 -> L(tamil, "Mahadasha", "மகாதசை")
                        1 -> L(tamil, "Bhukti", "புக்தி")
                        else -> L(tamil, "Antara", "அந்தரம்")
                    }
                    w.row(
                        "$levelLabel: ${per.lord.name(tamil)}",
                        "${pdfInstantDate(per.start, zone)} – ${pdfInstantDate(per.end, zone)}"
                    )
                }
            }
            val periods = Vimshottari.mahadashas(birthInstant, moon.siderealLon, count = 9)
            w.section(L(tamil, "Vimshottari Mahadashas", "விம்சோத்தரி மகாதசைகள்"))
            w.tableHeader(listOf(
                48f to L(tamil, "Lord", "அதிபதி"),
                176f to L(tamil, "From", "தொடக்கம்"),
                356f to L(tamil, "To", "முடிவு")
            ))
            periods.forEachIndexed { i, per ->
                w.tableRow(
                    listOf(
                        48f to per.lord.name(tamil),
                        176f to pdfInstantDate(per.start, zone),
                        356f to pdfInstantDate(per.end, zone)
                    ),
                    zebra = i % 2 == 1
                )
            }
        }

        PdfPage.TRANSIT -> {
            val transit = com.universalrp.rpastrology.engine.ChartEngine.calculate(
                context, input.copy(localDateTime = java.time.LocalDateTime.now(zone))
            )
            w.row(L(tamil, "Transit at", "கோசார நேரம்"),
                pdfLocalDateTime(java.time.LocalDateTime.now(zone)))
            w.section(L(tamil, "Transit Planets vs Natal Bhava", "கோசார கிரகங்கள் vs ஜன்ம பாவம்"))
            w.tableHeader(listOf(
                48f to L(tamil, "Graha", "கிரகம்"),
                116f to L(tamil, "Sign", "ராசி"),
                176f to L(tamil, "Degree", "பாகை"),
                240f to L(tamil, "Star-Pada", "நட்-பாதம்"),
                372f to L(tamil, "Bhava", "பாவம்"),
                458f to L(tamil, "Links", "இணைப்புகள்")
            ))
            val links = com.universalrp.rpastrology.kp.KpSignificatorEngine
                .planetLinks(transit).associateBy { it.planet }
            transit.planets.filter { it.graha in Names.GRAHAS_9 }.forEachIndexed { i, p ->
                val natalHouse = com.universalrp.rpastrology.kp.KpSignificatorEngine
                    .cuspHouseOf(result, p.siderealLon)
                w.tableRow(
                    listOf(
                        48f to p.graha.name(tamil) + if (p.retrograde) " (R)" else "",
                        116f to Names.sign(p.signIndex, tamil),
                        176f to AstroMath.formatInSign(p.siderealLon),
                        240f to "${Names.star(p.starIndex, tamil)}-${p.pada}",
                        372f to natalHouse.toString(),
                        458f to (links[p.graha]?.effectiveLinks?.joinToString(", ") ?: "")
                    ),
                    zebra = i % 2 == 1
                )
            }
        }

        PdfPage.SIGNIFICATORS -> {
            w.section(L(tamil, "Significators A-D per Graha", "கிரகம் வாரியாக A-D காரகர்கள்"))
            w.tableHeader(listOf(
                48f to L(tamil, "Graha", "கிரகம்"),
                150f to "A",
                255f to "B",
                360f to "C",
                465f to "D"
            ))
            val houseSigs = com.universalrp.rpastrology.kp.KpSignificatorEngine.houseSignificators(result)
            com.universalrp.rpastrology.kp.KpSignificatorEngine.GRAHA_ORDER
                .filter { it in com.universalrp.rpastrology.kp.Names.GRAHAS_9 }
                .forEachIndexed { i, graha ->
                fun houses(level: (com.universalrp.rpastrology.kp.KpSignificatorEngine.HouseSignificators) -> List<com.universalrp.rpastrology.kp.Graha>): String =
                    houseSigs.filter { graha in level(it) }
                        .joinToString(", ") { it.house.toString() }.ifBlank { "–" }
                w.tableRow(
                    listOf(
                        48f to graha.name(tamil),
                        150f to houses { it.levelA },
                        255f to houses { it.levelB },
                        360f to houses { it.levelC },
                        465f to houses { it.levelD }
                    ),
                    zebra = i % 2 == 1
                )
            }
            w.section(L(tamil, "Significators A-D per House (+ CSL)", "பாவம் வாரியாக A-D காரகர்கள் (+ CSL)"))
            w.tableHeader(listOf(
                48f to L(tamil, "Bhava", "பாவம்"),
                120f to "A",
                215f to "B",
                310f to "C",
                405f to "D",
                480f to "CSL"
            ))
            houseSigs.forEachIndexed { i, hs ->
                fun shorts(level: List<com.universalrp.rpastrology.kp.Graha>): String =
                    level.filter { it in com.universalrp.rpastrology.kp.Names.GRAHAS_9 }
                        .joinToString(", ") { it.short(tamil) }.ifBlank { "–" }
                w.tableRow(
                    listOf(
                        48f to hs.house.toString(),
                        120f to shorts(hs.levelA),
                        215f to shorts(hs.levelB),
                        310f to shorts(hs.levelC),
                        405f to shorts(hs.levelD),
                        480f to hs.levelE.short(tamil)
                    ),
                    zebra = i % 2 == 1
                )
            }
            val (rahuRep, ketuRep) = com.universalrp.rpastrology.kp.KpSignificatorEngine
                .nodesRepresent(result)
            w.section(L(tamil, "Rahu / Ketu Represent", "ராகு/கேது பிரதிநிதித்துவம்"))
            w.tableHeader(listOf(
                48f to L(tamil, "Node", "நோடு"),
                140f to L(tamil, "Method", "முறை"),
                260f to L(tamil, "Houses", "பாவங்கள்"),
                380f to L(tamil, "Planets", "கிரகங்கள்")
            ))
            listOf(rahuRep, ketuRep).forEachIndexed { i, rep2 ->
                val methodLabel = when (rep2.method) {
                    com.universalrp.rpastrology.kp.KpSignificatorEngine.NodeMethod.CONJUNCTION ->
                        L(tamil, "Conjunction", "சேர்க்கை")
                    com.universalrp.rpastrology.kp.KpSignificatorEngine.NodeMethod.ASPECT ->
                        L(tamil, "Aspect", "அம்சம்")
                    com.universalrp.rpastrology.kp.KpSignificatorEngine.NodeMethod.STAR_LORD ->
                        L(tamil, "Star Lord", "நட்சத்திர அதிபதி")
                    com.universalrp.rpastrology.kp.KpSignificatorEngine.NodeMethod.SIGN_LORD ->
                        L(tamil, "Sign Lord", "ராசி அதிபதி")
                }
                w.tableRow(
                    listOf(
                        48f to rep2.node.name(tamil),
                        140f to methodLabel,
                        260f to rep2.houses.joinToString(", "),
                        380f to rep2.planets
                            .filter { it in com.universalrp.rpastrology.kp.Names.GRAHAS_9 }
                            .joinToString(", ") { it.short(tamil) }
                    ),
                    zebra = i % 2 == 1
                )
            }
        }

        PdfPage.ASPECTS -> {
            w.section(L(tamil, "Planet-Planet Aspects", "கிரக-கிரக அம்சங்கள்"))
            w.tableHeader(listOf(
                48f to L(tamil, "Pair", "ஜோடி"),
                220f to L(tamil, "Aspect", "அம்சம்"),
                330f to L(tamil, "Orb", "விலகல்"),
                420f to L(tamil, "Weight", "எடை")
            ))
            com.universalrp.rpastrology.kp.KpAspectEngine.planetPairs(result)
                .filter { it.a in com.universalrp.rpastrology.kp.Names.GRAHAS_9 && it.b in com.universalrp.rpastrology.kp.Names.GRAHAS_9 }
                .forEachIndexed { i, pa ->
                    w.tableRow(
                        listOf(
                            48f to "${pa.a.name(tamil)} – ${pa.b.name(tamil)}",
                            220f to pa.hit.def.short(tamil),
                            330f to "%.2f°".format(pa.hit.orbDeg),
                            420f to "%.2f".format(pa.hit.weight)
                        ),
                        zebra = i % 2 == 1
                    )
                }
            w.section(L(tamil, "Planet-Cusp Aspects", "கிரக-முனை அம்சங்கள்"))
            w.tableHeader(listOf(
                48f to L(tamil, "Graha", "கிரகம்"),
                150f to L(tamil, "Bhava", "பாவம்"),
                230f to L(tamil, "Aspect", "அம்சம்"),
                340f to L(tamil, "Orb", "விலகல்"),
                430f to L(tamil, "Weight", "எடை")
            ))
            com.universalrp.rpastrology.kp.KpAspectEngine.planetCusps(result)
                .filter { it.planet in com.universalrp.rpastrology.kp.Names.GRAHAS_9 }
                .forEachIndexed { i, ca ->
                    w.tableRow(
                        listOf(
                            48f to ca.planet.name(tamil),
                            150f to ca.house.toString(),
                            230f to ca.hit.def.short(tamil),
                            340f to "%.2f°".format(ca.hit.orbDeg),
                            430f to "%.2f".format(ca.hit.weight)
                        ),
                        zebra = i % 2 == 1
                    )
                }
        }

        PdfPage.PREDICTION -> {
            val report = com.universalrp.rpastrology.kp.KpPredictionEngine.predict(result)
            report.lagna?.let { lagna ->
                w.section(L(tamil, "Lagna & Personality", "லக்னம் & ஆளுமை"))
                w.row(
                    L(tamil, "Lagna", "லக்னம்"),
                    "${Names.sign(lagna.signIndex, tamil)} " +
                        "${AstroMath.formatInSign(lagna.degreeInSign)} \u00b7 " +
                        "${Names.star(lagna.starIndex, tamil)}-${lagna.pada}"
                )
                w.row(
                    L(tamil, "Sub-Lord (1st)", "உபநாதன் (1)"),
                    "${lagna.subLord.name(tamil)} \u00b7 " +
                        "${L(tamil, "Star-Lord", "நட்சத்திர அதிபதி")} ${lagna.starLord.name(tamil)} \u00b7 " +
                        "${L(tamil, "Sub-Sub", "உபஉபநாதன்")} ${lagna.subSubLord.name(tamil)}"
                )
                w.paragraph(if (tamil) lagna.summaryTa else lagna.summaryEn)
                lagna.strengths.forEach { pt ->
                    w.note("\u2713 " + if (tamil) pt.ta else pt.en)
                }
                lagna.cautions.forEach { pt ->
                    w.note("! " + if (tamil) pt.ta else pt.en)
                }
            }
            report.timing?.let { timing ->
                w.section(L(tamil, "Current Timing (DBAS)", "தற்போதைய காலம் (DBAS)"))
                w.row(L(tamil, "MD \u2013 BD \u2013 AD", "மகாதசை \u2013 புக்தி \u2013 அந்தரம்"),
                    "${timing.mdLord.name(tamil)} \u2013 ${timing.bdLord.name(tamil)} \u2013 ${timing.adLord.name(tamil)}")
                w.row(L(tamil, "Antara ends", "அந்தரம் முடிவு"),
                    pdfInstantDate(timing.adEnd, zone))
                report.current?.let { reading ->
                    w.section(L(tamil, "Current Dasha\u2013Bhukti\u2013Antara Reading",
                        "தற்போதைய தசை\u2013புக்தி\u2013அந்தரம் பலன்"))
                    w.paragraph(if (tamil) reading.summaryTa else reading.summaryEn)
                    reading.points.forEach { pt ->
                        w.note("\u2022 " + if (tamil) pt.ta else pt.en)
                    }
                }
            }
            if (report.upcoming5y.isNotEmpty()) {
                w.section(L(tamil, "Next 5 Years \u2014 Bhukti Forecast",
                    "அடுத்த 5 ஆண்டு கால பலன்"))
                w.tableHeader(listOf(
                    48f to L(tamil, "MD \u2013 BD", "மத\u2013புக்தி"),
                    170f to L(tamil, "From", "தொடக்கம்"),
                    300f to L(tamil, "To", "முடிவு"),
                    430f to L(tamil, "Window", "வகை")
                ))
                report.upcoming5y.forEachIndexed { i, per ->
                    w.tableRow(
                        listOf(
                            48f to "${per.mdLord.short(tamil)}\u2013${per.bdLord.short(tamil)}",
                            170f to pdfInstantDate(per.start, zone),
                            300f to pdfInstantDate(per.end, zone),
                            430f to if (per.favorable) L(tamil, "Favourable", "சாதகம்")
                            else L(tamil, "Caution", "கவனம்")
                        ),
                        zebra = i % 2 == 1
                    )
                    w.note(if (tamil) per.guidanceTa else per.guidanceEn)
                }
            }
            report.domains.forEach { domain ->
                val title = if (tamil) domain.titleTa else domain.titleEn
                val verdict = if (tamil) domain.verdictTa else domain.verdictEn
                w.section("$title \u2014 ${domain.scorePercent}%")
                w.row(L(tamil, "Verdict", "தீர்ப்பு"), verdict)
                w.paragraph(if (tamil) domain.summaryTa else domain.summaryEn)
                domain.strengths.forEach { pt ->
                    w.note("\u2713 " + if (tamil) pt.ta else pt.en)
                }
                val cautions = domain.cautions.ifEmpty { domain.warnings }
                cautions.forEach { pt ->
                    w.note("! " + if (tamil) pt.ta else pt.en)
                }
                w.row(L(tamil, "Timing", "கால நிர்ணயம்"),
                    if (tamil) domain.timingTa else domain.timingEn)
                report.timing?.nextAlignedEnd?.get(domain.domainKey)?.let { end ->
                    w.row(L(tamil, "Next aligned window ends", "அடுத்த சீரமைந்த காலம் முடிவு"),
                        pdfInstantDate(end, zone))
                }
                // The takeaway text already starts with its label; print the
                // body only so the label is not shown twice (0.8.22).
                w.row(L(tamil, "Practical takeaway", "நடைமுறை ஆலோசனை"),
                    (if (tamil) domain.takeawayTa else domain.takeawayEn).substringAfter(": "))
                w.note(if (tamil) domain.proofTa else domain.proofEn)
                domain.points.forEach { point ->
                    w.note("\u2022 " + if (tamil) point.ta else point.en)
                }
            }
            // 5-Gate Convergence (owner 0.8.15).
            writeConvergenceSection(w, result, tamil, zone, settings, now)
        }

        PdfPage.TARABALAM -> {
            val transit = com.universalrp.rpastrology.engine.ChartEngine.calculate(
                context, input.copy(localDateTime = java.time.LocalDateTime.now(zone))
            )
            val tMoon = transit.moon
            val tara = com.universalrp.rpastrology.kp.Tarabala.of(moon.starIndex, tMoon.starIndex)
            w.section(L(tamil, "Tarabalam (now)", "தாராபலம் (தற்போது)"))
            w.row(L(tamil, "Transit at", "கோசார நேரம்"),
                pdfLocalDateTime(java.time.LocalDateTime.now(zone)))
            w.row(L(tamil, "Birth star", "பிறந்த நட்சத்திரம்"),
                "${Names.star(moon.starIndex, tamil)}-${moon.pada}")
            w.row(L(tamil, "Transit Moon star", "கோசார சந்திர நட்சத்திரம்"),
                "${Names.star(tMoon.starIndex, tamil)}-${tMoon.pada}")
            w.row(L(tamil, "Tarabalam", "தாராபலம்"),
                "${Names.star(tMoon.starIndex, tamil)}: ${tara.name(tamil)} — ${tara.quality(tamil)}")
            w.note(tara.meaning(tamil))
        }

        PdfPage.HORA -> {
            val today = java.time.LocalDate.now(zone)
            val times = sunTimesForDay(context, today, zone, input.latitudeDeg, input.longitudeDeg)
            val sr = times.sunrise
            val ss = times.sunset
            val nsr = times.nextSunrise
            if (sr != null && ss != null && nsr != null) {
                val wd = sr.atZone(zone).dayOfWeek
                w.row(L(tamil, "Date", "தேதி"),
                    today.format(java.time.format.DateTimeFormatter.ofPattern("dd-MM-yyyy")))
                w.row(L(tamil, "Sunrise / Sunset", "சூரிய உதயம்/மறைவு"),
                    "${pdfInstantDateTime(sr, zone)} / ${pdfInstantDateTime(ss, zone)}")
                w.section(L(tamil, "24 Horas", "24 ஹோராக்கள்"))
                w.tableHeader(listOf(
                    48f to "#",
                    110f to L(tamil, "Lord", "அதிபதி"),
                    250f to L(tamil, "From", "தொடக்கம்"),
                    380f to L(tamil, "To", "முடிவு")
                ))
                PanchangamEngine.horas(sr, ss, nsr, wd).forEachIndexed { i, slot ->
                    w.tableRow(
                        listOf(
                            48f to (slot.index + 1).toString(),
                            110f to slot.lord.name(tamil),
                            250f to formatTimeOnlyPdf(slot.start, zone, tamil),
                            380f to formatTimeOnlyPdf(slot.end, zone, tamil)
                        ),
                        zebra = slot.index % 2 == 1
                    )
                }
            } else {
                w.note(L(tamil, "Sunrise could not be computed for today.",
                    "இன்றைய சூரிய உதயம் கணக்கிட முடியவில்லை."))
            }
        }

        PdfPage.ASHTAKAVARGA -> {
            val bavs = com.universalrp.rpastrology.kp.AshtakavargaEngine.allBav(result)
            val sav = com.universalrp.rpastrology.kp.AshtakavargaEngine.sav(bavs)
            w.section(L(tamil, "Sarvashtakavarga (total 337)", "சர்வாஷ்டகவர்கம் (மொத்தம் 337)"))
            w.tableHeader(listOf(
                48f to L(tamil, "Sign", "ராசி"),
                200f to L(tamil, "Bindus", "புள்ளிகள்"),
                320f to L(tamil, "Sign", "ராசி"),
                470f to L(tamil, "Bindus", "புள்ளிகள்")
            ))
            for (s in 0 until 6) {
                w.tableRow(
                    listOf(
                        48f to Names.sign(s, tamil),
                        200f to sav[s].toString(),
                        320f to Names.sign(s + 6, tamil),
                        470f to sav[s + 6].toString()
                    ),
                    zebra = s % 2 == 1
                )
            }
            w.section(L(tamil, "Bhinnashtakavarga totals", "பின்னாஷ்டகவர்க மொத்தங்கள்"))
            com.universalrp.rpastrology.kp.AshtakavargaEngine.OWNERS.forEachIndexed { i, graha ->
                w.row(graha.name(tamil),
                    bavs.getValue(graha).sum().toString() + "  ·  " +
                        bavs.getValue(graha).joinToString(", "))
            }
        }

        PdfPage.SHADBALA -> {
            val times = sunTimesForDay(context, input.localDateTime.toLocalDate(), zone,
                input.latitudeDeg, input.longitudeDeg)
            val birth = input.localDateTime.atZone(zone).toInstant()
            val wd = times.sunrise?.atZone(zone)?.dayOfWeek ?: input.localDateTime.dayOfWeek
            val balas = com.universalrp.rpastrology.kp.ShadbalaEngine.compute(
                result, birth, times.prevSunset, times.sunrise, times.sunset, times.nextSunrise, wd)
            w.section(L(tamil, "Shadbala (virupas, max 315)", "ஷட்பலம் (விருபங்கள், அதிகம் 315)"))
            w.tableHeader(listOf(
                48f to L(tamil, "Graha", "கிரகம்"),
                130f to L(tamil, "Sthana", "ஸ்தானம்"),
                210f to L(tamil, "Dig", "திக்"),
                270f to L(tamil, "Kala", "காலம்"),
                335f to L(tamil, "Cheshta", "சேஷ்டை"),
                420f to L(tamil, "Total", "மொத்தம்")
            ))
            balas.forEachIndexed { i, bala ->
                w.tableRow(
                    listOf(
                        48f to bala.graha.name(tamil),
                        130f to "%.1f".format(bala.sthana),
                        210f to "%.1f".format(bala.dig),
                        270f to "%.1f".format(bala.kala),
                        335f to "%.1f".format(bala.cheshta),
                        420f to "%.1f".format(bala.total)
                    ),
                    zebra = i % 2 == 1
                )
            }
            val bhavaBala = com.universalrp.rpastrology.kp.ShadbalaEngine.bhavaBala(result, balas)
            w.section(L(tamil, "Bhava Bala", "பாவ பலம்"))
            bhavaBala.forEachIndexed { idx, value ->
                w.row(L(tamil, "Bhava", "பாவம்") + " ${idx + 1}", "%.1f".format(value))
            }
            w.note(L(tamil,
                "Simplified BPHS shadbala; Nishta/Drik follow other schools.",
                "எளிமைப்படுத்தப்பட்ட BPHS ஷட்பலம்; நிஷ்டா/திரிக் பலன் வேறு முறைகளில்."))
        }

        PdfPage.PORUTHAM -> {
            if (partnerStar < 0 || partnerSign < 0) {
                w.note(L(tamil,
                    "Select the partner in the Porutham tab, then share again.",
                    "பொருத்தம் பக்கத்தில் பங்குதாரரைத் தேர்ந்தெடுத்து மீண்டும் பகிரவும்."))
            } else {
                val report = com.universalrp.rpastrology.kp.PoruthamEngine.match(
                    moon.starIndex, moon.signIndex, partnerStar, partnerSign)
                w.section(L(tamil, "Partner", "பங்குதாரர்"))
                w.row(L(tamil, "Birth star", "பிறந்த நட்சத்திரம்"),
                    Names.star(partnerStar, tamil))
                w.row(L(tamil, "Moon sign", "சந்திர ராசி"),
                    Names.sign(partnerSign, tamil))
                val scoreText = if (report.totalScore % 1.0 == 0.0) {
                    report.totalScore.toInt().toString()
                } else {
                    "%.1f".format(report.totalScore)
                }
                w.row(L(tamil, "Poruthams matched", "பொருந்திய பொருத்தங்கள்"),
                    "$scoreText / 10")
                // Unambiguous critical-gate labels (0.8.23).
                w.row(L(tamil, "Rajju", "ரஜ்ஜு"),
                    com.universalrp.rpastrology.kp.PoruthamEngine.rajjuLabel(report.rajjuMet, tamil))
                w.row(L(tamil, "Vedha", "வேதம்"),
                    com.universalrp.rpastrology.kp.PoruthamEngine.vedhaLabel(report.vedhaMet, tamil))
                val overallPdf = com.universalrp.rpastrology.kp.PoruthamEngine
                    .overallSummary(report, null, null)
                w.row(L(tamil, "Verdict (10 poruthams)", "தீர்ப்பு (10 பொருத்தங்கள்)"),
                    if (tamil) overallPdf.verdictTa else overallPdf.verdictEn)
                w.paragraph(if (tamil) overallPdf.interpretationTa else overallPdf.interpretationEn)
                w.section(L(tamil, "Ten Poruthams", "பத்து பொருத்தங்கள்"))
                report.rows.forEach { porutham ->
                    w.ensureSpace(70f)
                    w.row(
                        porutham.name(tamil),
                        porutham.status.label(tamil)
                    )
                    w.note(porutham.detail(tamil))
                    if (porutham.explanation(tamil).isNotBlank()) {
                        w.note(porutham.explanation(tamil))
                    }
                }
                w.paragraph(
                    com.universalrp.rpastrology.kp.PoruthamEngine
                        .tenPoruthamPracticalNote(report, tamil)
                )
            }
        }
    }
}

/**
 * Complete report PDF: every page (all tabs) plus today's daily
 * panchangam, in ONE file (requested 2026-12-26). Background thread.
 */
/** Copies a generated PDF into the public Downloads/RP Astrology folder
 *  (MediaStore on API 29+, app-external Download folder below) and returns
 *  the saved display path, or null when saving failed. Owner 0.6.1. */
fun savePdfToDownloads(context: Context, file: File): String? {
    val displayName = file.name
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(
                    MediaStore.Downloads.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/RP Astrology"
                )
            }
            val uri = context.contentResolver
                .insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
            context.contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } ?: return null
            "Downloads/RP Astrology/$displayName"
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "RP Astrology")
            dir.mkdirs()
            val dest = File(dir, displayName)
            file.inputStream().use { input -> dest.outputStream().use { out -> input.copyTo(out) } }
            dest.absolutePath
        }
    }.getOrNull()
}

fun createAllPagesPdf(
    context: Context,
    input: BirthInput,
    result: ChartResult,
    tamil: Boolean,
    partnerStar: Int = -1,
    partnerSign: Int = -1,
    dark: Boolean = false,
    settings: com.universalrp.rpastrology.engine.AstrologySettings =
        com.universalrp.rpastrology.engine.AstrologySettings.DEFAULT,
    now: java.time.Instant = java.time.Instant.now()
): File {
    val file = pdfFile(context, "RP_ALL_${input.name.ifBlank { "Chart" }}")
    val w = PdfWriter(dark)
    val zone = input.zoneId
    val ascSign = com.universalrp.rpastrology.kp.Nakshatra.signIndexOf(result.ascendantSidereal)
    val moon = result.moon
    val weekday = input.localDateTime.dayOfWeek.getDisplayName(
        TextStyle.FULL, Locale(if (tamil) "ta" else "en")
    )
    val placeName = PlaceAtlas.nearest(input.latitudeDeg, input.longitudeDeg)?.name(tamil) ?: "—"

    w.title(L(tamil, "RP Astrology", "ஆர்.பி. ஜோதிடம்"))
    w.subtitle(L(tamil, "Complete Horoscope · KP System", "முழு ஜாதகம் · KP முறை"))
    w.nameLine(input.name.ifBlank { pdfLocalDateTime(input.localDateTime) })
    w.section(L(tamil, "Complete Report — All Pages", "முழு அறிக்கை — அனைத்துப் பக்கங்கள்"))
    w.birthSection(
        tamil = tamil,
        name = input.name,
        dateTime = pdfLocalDateTime(input.localDateTime),
        weekday = weekday,
        place = placeName,
        latLon = "${CoordinateParser.format(input.latitudeDeg)}, " +
            CoordinateParser.format(input.longitudeDeg),
        zone = zone.id,
        mapsLink = "google.com/maps?q=" +
            CoordinateParser.format(input.latitudeDeg) + "," +
            CoordinateParser.format(input.longitudeDeg)
    )
    PdfPage.entries.forEach { page ->
        // Porutham page only when the user actually matched a partner;
        // a default-partner page in every PDF reads as an error (owner).
        if (page == PdfPage.PORUTHAM && partnerStar < 0) return@forEach
        // Kundali leads with the full-size D1 chart: reserve room before
        // the page title so the title never strands at a page foot.
        if (page == PdfPage.KUNDALI) w.ensureSpace(685f + 90f)
        w.section(page.title(tamil))
        writePdfPage(w, context, input, result, tamil, page, partnerStar, partnerSign, ascSign, moon, weekday, settings, now)
    }
    // No daily-panchangam appendix in the all-pages PDF (owner markup):
    // the daily panchangam is a home-page tool, not a PDF page.
    w.note(
        L(
            tamil,
            "Generated by RP Astrology · KP New ayanamsa · Placidus houses · " +
                "Mean Node · Vimshottari year = 365.256364 days. Complete report (all pages).",
            "RP Astrology யால் உருவாக்கப்பட்டது · KP New அயனாம்சம் · " +
                "Placidus பாவங்கள் · மீன் நோட் · விம்சோத்தரி ஆண்டு = 365.256364 நாட்கள். " +
                "முழு அறிக்கை (அனைத்துப் பக்கங்கள்)."
        )
    )
    w.writeTo(file)
    return file
}

/**
 * 5-Gate Convergence section (owner 0.8.15): the same gate scoring the
 * KP Brain card shows, printed on the Prediction page so a horoscope
 * carries its own cross-check. Ephemeris-free runs print the gates that
 * can be scored and say plainly which ones could not be. Never claims
 * certainty.
 */
private fun writeConvergenceSection(
    w: PdfWriter,
    result: ChartResult,
    tamil: Boolean,
    zone: java.time.ZoneId,
    settings: com.universalrp.rpastrology.engine.AstrologySettings,
    now: java.time.Instant
) {
    // Owner 0.8.21: same settings and Gate-3 instant as KP Brain and the AI Dossier.
    val report = runCatching {
        val question = com.universalrp.rpastrology.kp.KpBrainEngine.QUESTIONS
            .firstOrNull { it.id == "current_dbas" } ?: return@runCatching null
        val today = now.atZone(zone).toLocalDate()
        val transit = com.universalrp.rpastrology.kp.ConvergenceEngine.transitSnapshot(
            result,
            now,
            com.universalrp.rpastrology.kp.ConvergenceEngine.swissTransitProvider(settings)
        )
        com.universalrp.rpastrology.kp.ConvergenceEngine.evaluate(
            natal = result,
            question = question,
            settings = settings,
            today = today,
            transitChart = transit,
            transitPlanets = transit?.planets.orEmpty()
        )
    }.getOrNull() ?: return

    w.section(
        L(
            tamil,
            "5-Gate Convergence \u2014 ${report.badge(false)}",
            "5-நிலை ஒருமித்த கணிப்பு \u2014 ${report.badge(true)}"
        )
    )
    report.gates.forEach { gate ->
        val title = if (tamil) gate.titleTa else gate.titleEn
        w.row(
            L(tamil, "Gate ${gate.index} \u2014 $title", "கேட் ${gate.index} \u2014 $title"),
            if (gate.passed) {
                L(tamil, "Agrees \u2713", "ஒத்துப்போகிறது \u2713")
            } else {
                L(tamil, "Not confirmed \u2717", "உறுதி இல்லை \u2717")
            }
        )
        w.note(if (tamil) gate.detailTa else gate.detailEn)
    }
    (if (tamil) report.boundaryWarningsTa else report.boundaryWarningsEn).forEach { warning ->
        w.note("! $warning")
    }
    w.note(
        if (tamil) {
            com.universalrp.rpastrology.kp.ConvergenceEngine.CERTAINTY_NOTE_TA
        } else {
            com.universalrp.rpastrology.kp.ConvergenceEngine.CERTAINTY_NOTE_EN
        }
    )
}

private fun appendDailyPanchangam(w: PdfWriter, context: Context, input: BirthInput, tamil: Boolean) {
    val zone = PlaceAtlas.inferZoneId(input.latitudeDeg, input.longitudeDeg)
    val d = computePanchDay(context, LocalDate.now(zone), input.latitudeDeg, input.longitudeDeg)
    val ends = L(tamil, "ends", "முடிவு")
    fun endsAt(at: java.time.Instant): String = "$ends ${pdfInstantDateTime(at, zone)}"
    val (sunyaA, sunyaB) = PanchangamEngine.thithiSunyaRasis(d.sunSignAtSunrise, d.tithi.number)

    w.section(L(tamil, "Daily Panchangam (today)", "தினசரி பஞ்சாங்கம் (இன்று)"))
    w.row(
        L(tamil, "Nakshatra", "நட்சத்திரம்"),
        "${Names.star(d.moonStar, tamil)}-${d.moonPada} · ${endsAt(d.starEnd)}"
    )
    w.row(
        L(tamil, "Next Nakshatra", "அடுத்த நட்சத்திரம்"),
        "${Names.star((d.moonStar + 1) % 27, tamil)} · ${endsAt(d.nextStarEnd)}"
    )
    w.row(
        L(tamil, "Tithi", "திதி"),
        "${PanchangamEngine.tithiName(d.tithi, tamil)} · ${endsAt(d.tithiEnd)}"
    )
    w.row(
        L(tamil, "Yoga", "யோகம்"),
        "${PanchangamEngine.yogaName(d.yoga, tamil)} · ${endsAt(d.yogaEnd)}"
    )
    w.row(
        L(tamil, "Karana", "கரணம்"),
        "${PanchangamEngine.karanaName(d.karana, tamil)} · ${endsAt(d.karanaEnd)}"
    )
    w.row(
        L(tamil, "Tithi lord / devatha", "திதி அதிபதி / தேவதை"),
        "${PanchangamEngine.tithiLord(d.tithi.index).name(tamil)} · " +
            PanchangamEngine.tithiDevataName(d.tithi, tamil)
    )
    w.row(
        L(tamil, "Yoga lord", "யோக ஆதிபதி"),
        PanchangamEngine.yogaLord(d.yoga).name(tamil)
    )
    w.row(
        L(tamil, "Karana lord / devatha", "கரண ஆதிபதி / தேவதை"),
        "${PanchangamEngine.karanaLord(d.karana).name(tamil)} · " +
            PanchangamEngine.karanaDevataName(d.karana, tamil)
    )
    w.row(
        L(tamil, "Nakshatra devatha", "நட்சத்திர தேவதை"),
        PanchangamEngine.nakshatraDevataName(d.moonStar, tamil)
    )
    w.row(
        L(tamil, "Thithi Sunya Rasi", "திதி சூன்ய ராசி"),
        "${Names.sign(sunyaA, tamil)} + ${Names.sign(sunyaB, tamil)}"
    )
    w.row(
        L(tamil, "Tamil year", "தமிழ் ஆண்டு"),
        PanchangamEngine.tamilYearName(LocalDate.now(zone), tamil)
    )
    w.row(
        L(tamil, "Surya Matham", "சூரிய மாதம்"),
        PanchangamEngine.tamilMonthName(d.sunSignAtSunrise, tamil)
    )
    w.row(
        L(tamil, "Chandra Matham", "சந்திர மாதம்"),
        (if (tamil) PanchangamEngine.LUNAR_MONTH_TA else PanchangamEngine.LUNAR_MONTH_EN)[d.lunarMonthIdx]
    )
    w.row(L(tamil, "Season", "பருவம்"), PanchangamEngine.seasonName(d.sunSignAtSunrise, tamil))
    w.row(L(tamil, "Hora lord", "ஹோரா அதிபதி"), d.horaLord.name(tamil))
    if (d.sunrise != null) {
        w.row(L(tamil, "Sunrise", "சூரிய உதயம்"), pdfInstantDateTime(d.sunrise, zone))
    }
    if (d.sunset != null) {
        w.row(L(tamil, "Sunset", "சூரிய அஸ்தமனம்"), pdfInstantDateTime(d.sunset, zone))
    }
    if (d.rahu != null) {
        w.row(
            L(tamil, "Rahu Kalam", "ராகு காலம்"),
            "${pdfInstantDateTime(d.rahu.first, zone)} – ${pdfInstantDateTime(d.rahu.second, zone)}"
        )
    }
    if (d.yama != null) {
        w.row(
            L(tamil, "Yamagandam", "எமகண்டம்"),
            "${pdfInstantDateTime(d.yama.first, zone)} – ${pdfInstantDateTime(d.yama.second, zone)}"
        )
    }
    if (d.guligai != null) {
        w.row(
            L(tamil, "Kuligai", "குளிகை"),
            "${pdfInstantDateTime(d.guligai.first, zone)} – ${pdfInstantDateTime(d.guligai.second, zone)}"
        )
    }
    if (d.brahma != null) {
        w.row(
            L(tamil, "Brahma Muhurtham", "பிரம்ம முகூர்த்தம்"),
            "${pdfInstantDateTime(d.brahma.first, zone)} – ${pdfInstantDateTime(d.brahma.second, zone)}"
        )
    }
    w.row(L(tamil, "Ayanamsam", "அயனாம்சம்"), formatDegMinSec(d.ayanamsaDeg))
}

private fun grahaTableHeader(w: PdfWriter, tamil: Boolean) {
    w.tableHeader(
        listOf(
            48f to L(tamil, "Graha", "கிரகம்"),
            143f to L(tamil, "Sign", "ராசி"),
            213f to L(tamil, "Degree", "பாகை"),
            288f to L(tamil, "Star-Pada", "நட்சத்திரம்-பாதம்"),
            400f to L(tamil, "Rasi House", "ராசி வீடு"),
            470f to L(tamil, "KP Bhava", "KP பாவம்")
        )
    )
}

private fun grahaTable(w: PdfWriter, result: ChartResult, tamil: Boolean) {
    val ascSign = com.universalrp.rpastrology.kp.Nakshatra.signIndexOf(result.ascendantSidereal)
    grahaTableHeader(w, tamil)
    result.planets.filter { it.graha in com.universalrp.rpastrology.kp.Names.GRAHAS_9 }.forEachIndexed { i, p ->
        // Whole-sign house (from lagna sign) AND KP Placidus bhava, shown
        // side by side so the table can never contradict the KP tables.
        val rasiHouse = ((p.signIndex - ascSign + 12) % 12) + 1
        val kpBhava = com.universalrp.rpastrology.kp.KpSignificatorEngine
            .cuspHouseOf(result, p.siderealLon)
        w.tableRow(
            listOf(
                48f to p.graha.name(tamil) + if (p.retrograde) " (R)" else "",
                143f to Names.sign(p.signIndex, tamil),
                213f to AstroMath.formatInSign(p.siderealLon),
                288f to "${Names.star(p.starIndex, tamil)}-${p.pada}",
                400f to rasiHouse.toString(),
                470f to kpBhava.toString()
            ),
            zebra = i % 2 == 1
        )
    }
}

/**
 * PDF-safe date (owner 0.8.21): always numeric or English month names, so the
 * PDF font never has to draw Tamil month glyphs (a missing-glyph risk). The
 * on-screen UI keeps its localised format; only the PDF uses this.
 */
private fun pdfDate(date: java.time.LocalDate): String =
    date.format(java.time.format.DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH))

private fun pdfInstantDate(instant: java.time.Instant, zone: java.time.ZoneId): String =
    pdfDate(instant.atZone(zone).toLocalDate())

/** English-locale `dd-MMM-yyyy hh:mm:ss a` for PDF text (0.8.22: no Tamil month glyphs). */
private fun pdfInstantDateTime(instant: java.time.Instant, zone: java.time.ZoneId): String =
    pdfLocalDateTime(instant.atZone(zone).toLocalDateTime())

private fun pdfLocalDateTime(local: java.time.LocalDateTime): String =
    pdfDate(local.toLocalDate()) + " " +
        local.toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("hh:mm:ss a", Locale.ENGLISH))
