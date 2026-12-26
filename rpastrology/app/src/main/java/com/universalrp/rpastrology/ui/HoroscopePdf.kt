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
import android.graphics.pdf.PdfDocument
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
import java.time.format.TextStyle
import java.util.Locale

/** Bilingual label pick for PDF text (the PDF follows the in-app language). */
private fun L(tamil: Boolean, en: String, ta: String): String = if (tamil) ta else en

private fun safeFileComponent(raw: String): String =
    raw.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").trim('_').take(40)
        .ifBlank { "horoscope" }

/**
 * Minimal paginating PDF writer (framework PdfDocument, no dependencies,
 * no permissions). All colours are print-friendly darks on white.
 */
private class PdfWriter {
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
        color = Color.rgb(0x1B, 0x27, 0x45)
    }
    private val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 16f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = Color.rgb(0x8A, 0x5F, 0x00)
    }
    private val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 14.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = Color.rgb(0x1B, 0x27, 0x45)
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11.5f
        color = Color.rgb(0x22, 0x22, 0x22)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = Color.rgb(0x33, 0x33, 0x33)
    }
    private val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 10f
        color = Color.rgb(0x66, 0x66, 0x66)
    }
    private val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0xBB, 0xC4, 0xD9)
        strokeWidth = 1f
    }
    private val zebraPaint = Paint().apply { color = Color.rgb(0xEE, 0xF2, 0xF9) }

    fun beginPage() {
        pageNo++
        page = doc.startPage(
            PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create()
        )
        canvas = page?.canvas
        y = margin + 14f
    }

    private fun finishPage() {
        page?.let { doc.finishPage(it) }
        page = null
        canvas = null
    }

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
        ensure(38f)
        y += 12f
        canvas?.drawText(text, margin, y, sectionPaint)
        y += 8f
        canvas?.drawLine(margin, y, pageW - margin, y, rulePaint)
        y += 18f
    }

    fun row(label: String, value: String) {
        ensure(19f)
        canvas?.drawText("$label:", margin, y, labelPaint)
        canvas?.drawText(value, margin + 150f, y, bodyPaint)
        y += 18f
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
    w.nameLine(input.name.ifBlank { formatLocalInput(input.localDateTime, tamil) })

    val weekday = input.localDateTime.dayOfWeek.getDisplayName(
        TextStyle.FULL, Locale(if (tamil) "ta" else "en")
    )
    val placeName = PlaceAtlas.nearest(input.latitudeDeg, input.longitudeDeg)
        ?.name(tamil) ?: "—"
    w.birthSection(
        tamil = tamil,
        name = input.name,
        dateTime = formatLocalInput(input.localDateTime, tamil),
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
        val cGraha = 48f
        val cSign = 176f
        val cDeg = 288f
        val cStar = 395f
        val cHouse = 492f
        w.tableHeader(
            listOf(
                cGraha to L(tamil, "Graha", "கிரகம்"),
                cSign to L(tamil, "Sign", "ராசி"),
                cDeg to L(tamil, "Degree", "பாகை"),
                cStar to L(tamil, "Star-Pada", "நட்சத்திரம்-பாதம்"),
                cHouse to L(tamil, "Bhava", "பாவம்")
            )
        )
        result.planets.forEachIndexed { i, p ->
            val house = ((p.signIndex - ascSign + 12) % 12) + 1
            w.tableRow(
                listOf(
                    cGraha to p.graha.name(tamil) + if (p.retrograde) " (R)" else "",
                    cSign to Names.sign(p.signIndex, tamil),
                    cDeg to AstroMath.formatInSign(p.siderealLon),
                    cStar to "${Names.star(p.starIndex, tamil)}-${p.pada}",
                    cHouse to house.toString()
                ),
                zebra = i % 2 == 1
            )
        }

        val birthInstant = input.localDateTime.atZone(zone).toInstant()
        val periods = Vimshottari.mahadashas(birthInstant, moon.siderealLon, count = 9)
        w.section(L(tamil, "Vimshottari Dasha", "விம்சோத்தரி தசா"))
        w.tableHeader(
            listOf(
                cGraha to L(tamil, "Lord", "அதிபதி"),
                cSign to L(tamil, "From", "தொடக்கம்"),
                356f to L(tamil, "To", "முடிவு")
            )
        )
        periods.forEachIndexed { i, per ->
            w.tableRow(
                listOf(
                    cGraha to per.lord.name(tamil),
                    cSign to formatInstant(per.start, zone, tamil),
                    356f to formatInstant(per.end, zone, tamil)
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
    val file = pdfFile(
        context,
        "RP_Profile_${p.name.ifBlank { p.dateIso }}"
    )
    val w = PdfWriter()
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
        (activity ?: context).startActivity(
            Intent.createChooser(send, subject).apply {
                if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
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
