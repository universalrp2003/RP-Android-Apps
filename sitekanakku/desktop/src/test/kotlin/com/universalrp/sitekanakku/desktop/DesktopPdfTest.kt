package com.universalrp.sitekanakku.desktop

import com.universalrp.sitekanakku.AppLanguage
import com.universalrp.sitekanakku.CashType
import com.universalrp.sitekanakku.DateRange
import com.universalrp.sitekanakku.LedgerActions
import com.universalrp.sitekanakku.LedgerTestFixtures
import java.io.File
import java.nio.file.Files
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.font.PDType0Font
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopPdfTest {
    @Test
    fun pdfBoxExportsContainReadableTextAndEmbeddedUnicodeFonts() {
        var data = LedgerTestFixtures.baseData()
        data = LedgerTestFixtures.attendance(data, LedgerTestFixtures.start, 2.0)
        data = LedgerActions.recordCash(data, "maistry-1", LedgerTestFixtures.start,
            CashType.ADVANCE, 500, note = "morning → site")
        data = LedgerActions.updateBusinessProfile(data, "Acme Constructions", "9999999999 · Trichy")
        val directory = Files.createTempDirectory("site-ledger-pdf").toFile()
        val english = File(directory, "ledger-en.pdf")
        val tamil = File(directory, "ledger-ta.pdf")
        val range = DateRange(LedgerTestFixtures.start, LedgerTestFixtures.start.plusDays(6))
        val exporter = DesktopPdfExporter()
        exporter.write(english, "Site Ledger report",
            DesktopReportText.ledger(data, range, AppLanguage.ENGLISH))
        exporter.write(tamil, "சைட் கணக்கு அறிக்கை",
            DesktopReportText.ledger(data, range, AppLanguage.TAMIL))
        assertTrue(english.length() > 1000)
        assertTrue(tamil.length() > 1000)
        Loader.loadPDF(english).use { document ->
            val text = PDFTextStripper().getText(document).replace(Regex("\\s+"), " ")
            assertTrue("Missing business name: ${text.take(1000)}", text.contains("Acme Constructions"))
            assertTrue("Missing report totals", text.contains("Gross wages"))
            assertTrue("Missing rupee or fallback glyph", text.contains("₹") || text.contains("Rs"))
            assertEmbeddedFonts(document)
        }
        Loader.loadPDF(tamil).use { document ->
            val text = PDFTextStripper().getText(document)
            assertTrue("Tamil PDF has no extractable text", text.isNotBlank())
            assertEmbeddedFonts(document)
        }
    }

    private fun assertEmbeddedFonts(document: PDDocument) {
        val fonts = document.getPage(0).resources.fontNames.map {
            document.getPage(0).resources.getFont(it)
        }
        assertTrue("Expected embedded Noto and fallback fonts", fonts.count { it is PDType0Font } >= 2)
    }
}
