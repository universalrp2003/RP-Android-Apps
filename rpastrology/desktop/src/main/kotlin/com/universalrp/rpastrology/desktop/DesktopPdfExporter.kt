package com.universalrp.rpastrology.desktop

import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.kp.KpSignificatorEngine
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.Nakshatra
import com.universalrp.rpastrology.kp.PanchangamEngine
import com.universalrp.rpastrology.kp.PoruthamEngine
import com.universalrp.rpastrology.kp.TodayForecast
import java.io.File
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDType0Font

/** Pure-JVM, native PDF export.  No Android PDF or graphics classes are used. */
class DesktopPdfExporter {
    private data class Line(val text: String, val size: Float = 10f, val gap: Float = 5f)

    private fun text(tamil: Boolean, english: String, tamilText: String): String =
        if (tamil) tamilText else english

    private fun degrees(value: Double): String = String.format(Locale.US, "%.4f°", value)

    private fun signStar(longitude: Double, tamil: Boolean): String {
        val sign = Nakshatra.signIndexOf(longitude)
        val star = Nakshatra.starIndexOf(longitude)
        return "${Names.sign(sign, tamil)} ${degrees(longitude % 30.0)} · " +
            "${Names.star(star, tamil)}-${Nakshatra.padaOf(longitude)}"
    }

    private fun grahas(values: List<com.universalrp.rpastrology.kp.Graha>, tamil: Boolean): String =
        values.joinToString(", ") { it.name(tamil) }.ifBlank { "—" }

    private fun font(document: PDDocument): PDType0Font {
        val stream = javaClass.classLoader.getResourceAsStream("fonts/NotoSansTamil.ttf")
            ?: throw IllegalStateException("Bundled Tamil font is missing")
        return stream.use { PDType0Font.load(document, it) }
    }

    /** Replace glyphs absent from the bundled Noto Sans Tamil subset. */
    internal fun pdfSafe(value: String): String = value
        .replace("✓", "OK").replace("✗", "X")
        .replace("•", "-").replace("→", "to").replace("↔", "<->").replace("⇒", "=>")
        .replace("↺", "Reset").replace("●", "*").replace("★", "*")
        .replace("▶", "Play").replace("▾", "v")
        .replace("◎", "focus").replace("❚", "||")
        .replace("±", "+/-").replace("α", "alpha").replace("β", "beta")
        .replace("δ", "delta").replace("λ", "lambda")
        .replace("′", "'").replace("″", "\"")
        .replace("≈", "~").replace("≤", "<=").replace("≥", ">=")
        .replace("①", "1.").replace("②", "2.").replace("③", "3.")
        .replace("④", "4.").replace("⑤", "5.")
        // U+0B98 is the Tamil "Gha" syllable, absent from this font subset.
        .replace("஘", "Gha")

    private fun write(
        output: File,
        title: String,
        subtitle: String,
        lines: List<Line>
    ) {
        output.parentFile?.mkdirs()
        PDDocument().use { document ->
            val font = font(document)
            var page = PDPage(PDRectangle.A4)
            document.addPage(page)
            var stream = PDPageContentStream(document, page)
            var y = PDRectangle.A4.height - 48f
            val left = 48f
            val width = PDRectangle.A4.width - 96f

            fun newPage() {
                stream.close()
                page = PDPage(PDRectangle.A4)
                document.addPage(page)
                stream = PDPageContentStream(document, page)
                y = PDRectangle.A4.height - 48f
            }

            fun drawLine(text: String, size: Float, x: Float = left) {
                if (y < 48f) newPage()
                stream.beginText()
                stream.setFont(font, size)
                stream.newLineAtOffset(x, y)
                stream.showText(text)
                stream.endText()
                y -= size + 3f
            }

            fun wrap(text: String, size: Float): List<String> {
                if (text.isEmpty()) return listOf("")
                val result = mutableListOf<String>()
                var remaining = text
                while (remaining.isNotEmpty()) {
                    var fit = remaining.length
                    while (fit > 1 && (font.getStringWidth(remaining.substring(0, fit)) / 1000f * size) > width) {
                        fit--
                    }
                    // Prefer a word boundary, but never split a Tamil grapheme
                    // into an invalid empty fragment.
                    val boundary = remaining.substring(0, fit).lastIndexOf(' ')
                    if (boundary > fit / 2) fit = boundary + 1
                    result += remaining.substring(0, fit).trimEnd()
                    remaining = remaining.substring(fit).trimStart()
                }
                return result
            }

            drawLine(pdfSafe(title), 20f)
            y -= 3f
            drawLine(pdfSafe(subtitle), 11f)
            y -= 8f
            for (line in lines) {
                val size = line.size.coerceIn(8f, 20f)
                val wrapped = wrap(pdfSafe(line.text), size)
                for (part in wrapped) drawLine(part, size)
                y -= line.gap
            }
            stream.close()
            document.save(output)
        }
    }

    fun horoscope(chart: ChartResult, forecast: TodayForecast?, tamil: Boolean, output: File) {
        val input = chart.input
        val zone = input.zoneId
        val formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss", Locale.ENGLISH)
        val lines = mutableListOf<Line>()
        fun add(text: String, size: Float = 10f, gap: Float = 5f) { lines += Line(text, size, gap) }
        fun section(value: String) { add(value, 14f, 7f) }
        fun row(label: String, value: String) { add("$label: $value") }

        section(text(tamil, "Birth Details", "பிறப்பு விவரம்"))
        row(text(tamil, "Name", "பெயர்"), input.name.ifBlank { "—" })
        row(text(tamil, "Date & Time", "தேதி & நேரம்"), formatter.format(input.localDateTime))
        row(text(tamil, "Place", "பிறப்பிடம்"), input.name.ifBlank { "—" })
        row(text(tamil, "Coordinates", "ஆயத்தொலைவுகள்"), "${input.latitudeDeg}, ${input.longitudeDeg}")
        row(text(tamil, "Time Zone", "நேர மண்டலம்"), zone.id)
        section(text(tamil, "South Indian Rasi / KP Chart", "தென்னிந்திய ராசி / KP ஜாதகம்"))
        row(text(tamil, "Lagna", "லக்னம்"), signStar(chart.ascendantSidereal, tamil))
        row(text(tamil, "Moon / Rasi", "சந்திரன் / ராசி"), signStar(chart.moon.siderealLon, tamil))
        row(text(tamil, "Ayanamsa", "அயனாம்சம்"), degrees(chart.ayanamsaDeg))
        section(text(tamil, "Planetary Longitudes and KP Lords", "கோள் தீர்க்கங்கள் மற்றும் KP அதிபதிகள்"))
        for (planet in chart.planets.filter { it.graha in Names.GRAHAS_9 }) {
            add("${planet.graha.name(tamil)}  ${degrees(planet.siderealLon)}  ${signStar(planet.siderealLon, tamil)}")
            row(text(tamil, "Star / Sub / Sub-Sub / Sub-Sub-Sub", "நட்சத்திர / உப / உப-உப / உப-உப-உப"),
                "${planet.starLord.name(tamil)} / ${planet.subLord.name(tamil)} / " +
                    "${planet.subSubLord.name(tamil)} / ${planet.subSubSubLord.name(tamil)}")
        }
        section(text(tamil, "House Cusps and Significators", "பாவ தீர்க்கங்கள் மற்றும் காரகர்கள்"))
        for (house in 1..12) {
            val significators = KpSignificatorEngine.houseSignificators(chart).first { it.house == house }
            add("${text(tamil, "House", "வீடு")} $house  ${degrees(chart.cuspsSidereal[house - 1])}  " +
                "${signStar(chart.cuspsSidereal[house - 1], tamil)}")
            row(text(tamil, "A / B / C / D / E", "அ / ஆ / இ / ஈ / உ"),
                "${grahas(significators.levelA, tamil)} / ${grahas(significators.levelB, tamil)} / " +
                    "${grahas(significators.levelC, tamil)} / ${grahas(significators.levelD, tamil)} / " +
                    significators.levelE.name(tamil))
        }
        section(text(tamil, "Vimshottari Dasha / Bhukti / Antara", "விம்சோத்தரி தசா / புக்தி / அந்தரம்"))
        val chain = DesktopAstrology.dashaChain(chart)
        if (chain.isEmpty()) add(text(tamil, "No running chain is available.", "சுழற்சி கிடைக்கவில்லை."))
        chain.forEachIndexed { index, period ->
            val level = text(tamil, listOf("Dasha", "Bhukti", "Antara")[index.coerceAtMost(2)],
                listOf("தசை", "புக்தி", "அந்தரம்")[index.coerceAtMost(2)])
            add("$level · ${period.lord.name(tamil)} · " +
                DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ENGLISH).format(period.start.atZone(zone)) +
                " – " + DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ENGLISH).format(period.end.atZone(zone)))
        }
        if (forecast != null) {
            section(text(tamil, "Today's Forecast", "இன்றைய கணிப்பு"))
            add(forecast.verdict(tamil))
            forecast.summary(tamil).forEach { add(it) }
            add(if (tamil) forecast.transitTa else forecast.transitEn)
        }
        add(text(tamil,
            "Generated by RP Astrology · KP New ayanamsa · Placidus houses · offline Swiss Ephemeris.",
            "RP Astrology யால் உருவாக்கப்பட்டது · KP New அயனாம்சம் · Placidus பாவங்கள் · ஆஃப்லைன் Swiss Ephemeris."), 8f)
        write(output, text(tamil, "RP Astrology — Horoscope", "ஆர்.பி. ஜோதிடம் — ஜாதகம்"),
            text(tamil, "KP System · English", "KP முறை · தமிழ்"), lines)
    }

    fun porutham(data: DesktopPorutham, tamil: Boolean, output: File) {
        val lines = mutableListOf<Line>()
        fun add(value: String, size: Float = 10f, gap: Float = 5f) { lines += Line(value, size, gap) }
        fun section(value: String) { add(value, 14f, 7f) }
        val overall = data.overall
        section(text(tamil, "Overall Verdict", "ஒட்டுமொத்த பொருத்தம்"))
        add(overall.verdict(tamil), 16f, 7f)
        add(text(tamil, "10-Porutham", "10-பொருத்தம்") + " (${"%.1f".format(Locale.ENGLISH, overall.score)} / 10)")
        add(PoruthamEngine.rajjuLabel(overall.rajjuMet, tamil))
        add(PoruthamEngine.vedhaLabel(overall.vedhaMet, tamil))
        add(text(tamil, "KP Lagna & Star", "KP லக்னம் & நட்சத்திரம்") +
            ": ${overall.stellarFavourableCount}/4 " + text(tamil, "favourable", "சாதகம்"))
        section(text(tamil, "Strengths", "சாதகமான அம்சங்கள்"))
        overall.strengths(tamil).forEach { add("✓ $it") }
        section(text(tamil, "Watch-outs", "கவனிக்க வேண்டியவை"))
        overall.watchouts(tamil).forEach { add("• $it") }
        section(text(tamil, "Practical Interpretation", "நடைமுறை விளக்கம்"))
        add(overall.interpretation(tamil))

        section(text(tamil, "Ten Porutham", "10 பொருத்தங்கள்"))
        data.ten.rows.forEach { row ->
            add("${row.name(tamil)} · ${row.status.label(tamil)} · ${"%.1f".format(Locale.ENGLISH, row.score)}")
            add(row.detail(tamil), 9f)
            add(row.explanation(tamil), 9f)
        }
        add(PoruthamEngine.tenPoruthamPracticalNote(data.ten, tamil), 9f)

        val stellar = PoruthamEngine.stellarExplanation(data.stellar)
        section(text(tamil, "Stellar / Lagna & Star Comparison", "ஸ்டெல்லார் / லக்னம் & நட்சத்திர ஒப்பீடு"))
        add(text(tamil, "Groom→Bride Lagna", "மணமகன்→மணமகள் லக்னம்") + ": " + stellar.lagnaMaleToFemalelet(tamil))
        add(text(tamil, "Bride→Groom Lagna", "மணமகள்→மணமகன் லக்னம்") + ": " + stellar.lagnaFemaleToMalelet(tamil))
        add(text(tamil, "Groom→Bride Star", "மணமகன்→மணமகள் நட்சத்திரம்") + ": " + stellar.starMaleToFemalelet(tamil))
        add(text(tamil, "Bride→Groom Star", "மணமகள்→மணமகன் நட்சத்திரம்") + ": " + stellar.starFemaleToMalelet(tamil))
        add(stellar.lagnaElementlet(tamil))
        add(stellar.moonElementlet(tamil))
        add(stellar.summarylet(tamil))

        section(text(tamil, "Blessings", "ஆசீர்வாதங்கள்"))
        data.stellar.blessings.forEach { row ->
            add("${if (tamil) row.nameTa else row.nameEn} · ${row.maleHouses} / ${row.femaleHouses}")
            add(row.meaning(tamil), 9f)
        }
        add(PoruthamEngine.blessingsTakeaway(data.stellar, tamil))

        section(text(tamil, "Relationships", "உறவுகள்"))
        val relationship = PoruthamEngine.relationshipExplanation(data.stellar)
        add(relationship.header(tamil))
        add(text(tamil, "5/7/11 — Groom", "5/7/11 — மணமகன்") + ": " + grahas(data.stellar.rel579Male, tamil))
        add(text(tamil, "5/7/11 — Bride", "5/7/11 — மணமகள்") + ": " + grahas(data.stellar.rel579Female, tamil))
        add(text(tamil, "6/8/12 — Groom", "6/8/12 — மணமகன்") + ": " + grahas(data.stellar.rel6812Male, tamil))
        add(text(tamil, "6/8/12 — Bride", "6/8/12 — மணமகள்") + ": " + grahas(data.stellar.rel6812Female, tamil))
        add(relationship.takeaway(tamil))

        section(text(tamil, "KP Porutham", "KP பொருத்தம்"))
        for (house in listOf(7, 5, 11)) {
            val maleLord = when (house) { 7 -> data.kp.maleCsl7; 5 -> data.kp.maleCsl5; else -> data.kp.maleCsl11 }
            val femaleLord = when (house) { 7 -> data.kp.femaleCsl7; 5 -> data.kp.femaleCsl5; else -> data.kp.femaleCsl11 }
            val maleHouses = when (house) { 7 -> data.kp.maleCsl7Houses; 5 -> data.kp.maleCsl5Houses; else -> data.kp.maleCsl11Houses }
            val femaleHouses = when (house) { 7 -> data.kp.femaleCsl7Houses; 5 -> data.kp.femaleCsl5Houses; else -> data.kp.femaleCsl11Houses }
            add("${text(tamil, "House", "பாவம்")} $house · ${maleLord.name(tamil)} / ${femaleLord.name(tamil)}")
            add(PoruthamEngine.cslRole(house, tamil) + " — " + PoruthamEngine.cslAssessment(maleHouses, tamil), 9f)
            add(PoruthamEngine.cslRole(house, tamil) + " — " + PoruthamEngine.cslAssessment(femaleHouses, tamil), 9f)
        }
        add(data.kp.punarpuNote(tamil))
        add(if (tamil) data.kp.verdictTa else data.kp.verdictEn)
        write(output, text(tamil, "RP Astrology — Porutham", "ஆர்.பி. ஜோதிடம் — பொருத்தம்"),
            text(tamil, "Two-chart comparison · English", "இரண்டு ஜாதக ஒப்பீடு · தமிழ்"), lines)
    }

    // Keep the PDF code readable while selecting the already-computed bilingual
    // explanation fields.  These extensions avoid duplicating long Tamil text.
    private fun PoruthamEngine.StellarExplanation.lagnaMaleToFemalelet(tamil: Boolean) =
        if (tamil) lagnaMaleToFemaleTa else lagnaMaleToFemaleEn
    private fun PoruthamEngine.StellarExplanation.lagnaFemaleToMalelet(tamil: Boolean) =
        if (tamil) lagnaFemaleToMaleTa else lagnaFemaleToMaleEn
    private fun PoruthamEngine.StellarExplanation.starMaleToFemalelet(tamil: Boolean) =
        if (tamil) starMaleToFemaleTa else starMaleToFemaleEn
    private fun PoruthamEngine.StellarExplanation.starFemaleToMalelet(tamil: Boolean) =
        if (tamil) starFemaleToMaleTa else starFemaleToMaleEn
    private fun PoruthamEngine.StellarExplanation.lagnaElementlet(tamil: Boolean) =
        if (tamil) lagnaElementTa else lagnaElementEn
    private fun PoruthamEngine.StellarExplanation.moonElementlet(tamil: Boolean) =
        if (tamil) moonElementTa else moonElementEn
    private fun PoruthamEngine.StellarExplanation.summarylet(tamil: Boolean) =
        if (tamil) summaryTa else summaryEn
}

/** Swing/AWT choosers are native desktop dialogs, not Android activities. */
object DesktopFileDialogs {
    private fun <T> onEdt(call: () -> T): T {
        if (javax.swing.SwingUtilities.isEventDispatchThread()) return call()
        var result: T? = null
        var failure: Throwable? = null
        javax.swing.SwingUtilities.invokeAndWait {
            try { result = call() } catch (throwable: Throwable) { failure = throwable }
        }
        failure?.let { throw it }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    fun openJson(): File? = onEdt {
        val chooser = javax.swing.JFileChooser()
        chooser.dialogTitle = "Open RP Astrology charts"
        chooser.fileFilter = javax.swing.filechooser.FileNameExtensionFilter("JSON (*.json)", "json")
        if (chooser.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
    }

    fun saveJson(initial: File = DesktopPaths.chartsFile()): File? = onEdt {
        val chooser = javax.swing.JFileChooser(initial)
        chooser.dialogTitle = "Save RP Astrology charts"
        chooser.fileFilter = javax.swing.filechooser.FileNameExtensionFilter("JSON (*.json)", "json")
        if (chooser.showSaveDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) {
            chooser.selectedFile.let { if (it.extension.equals("json", true)) it else File(it.absolutePath + ".json") }
        } else null
    }

    fun savePdf(initialName: String): File? = onEdt {
        val chooser = javax.swing.JFileChooser()
        chooser.dialogTitle = "Export RP Astrology PDF"
        chooser.selectedFile = File(initialName + ".pdf")
        chooser.fileFilter = javax.swing.filechooser.FileNameExtensionFilter("PDF (*.pdf)", "pdf")
        if (chooser.showSaveDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) {
            chooser.selectedFile.let { if (it.extension.equals("pdf", true)) it else File(it.absolutePath + ".pdf") }
        } else null
    }
}
