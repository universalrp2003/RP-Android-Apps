package com.universalrp.sitekanakku

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportTextTest {
    private fun reportData(): LedgerData {
        var data = LedgerTestFixtures.baseData()
        data = LedgerTestFixtures.attendance(data, LedgerTestFixtures.start, 2.0)
        data = LedgerActions.recordCash(data, "maistry-1", LedgerTestFixtures.start.plusDays(1), CashType.ADVANCE, 500)
        return data
    }

    @Test
    fun settlementWhatsAppAndPdfTextAreLocalizedInTamilAndEnglish() {
        val data = reportData()
        val range = DateRange(LedgerTestFixtures.start, LedgerTestFixtures.start.plusDays(6))
        val maistry = data.maistry("maistry-1")!!
        val english = ExportText.settlementText(data, maistry, range, AppLanguage.ENGLISH)
        val tamil = ExportText.settlementText(data, maistry, range, AppLanguage.TAMIL)
        val englishPdf = ExportText.settlementPdfText(data, maistry, range, AppLanguage.ENGLISH)
        val tamilPdf = ExportText.settlementPdfText(data, maistry, range, AppLanguage.TAMIL)

        assertTrue(english.contains("Siddiq Site"))
        assertTrue(english.contains("Mason"))
        assertTrue(english.contains("Net payable"))
        assertTrue(english.contains("₹2,200"))
        assertTrue(tamil.contains("சைட்") || tamil.contains("Siddiq Site"))
        assertTrue(tamil.contains("கொத்தனார்"))
        assertTrue(tamil.contains("கொடுக்க வேண்டியது"))
        assertTrue(englishPdf.contains("PDF"))
        assertTrue(tamilPdf.contains("PDF"))
        assertTrue(tamilPdf.contains("கொத்தனார்"))
    }

    @Test
    fun businessProfileHeadsBothWhatsAppMessagesAndBothPdfBanners() {
        val data = LedgerActions.updateBusinessProfile(
            reportData(),
            "Acme Constructions",
            "9999999999 · Trichy",
        )
        val maistry = data.maistry("maistry-1")!!
        val site = data.site("site-a")!!
        val range = DateRange(LedgerTestFixtures.start, LedgerTestFixtures.start.plusDays(6))
        val exports = listOf(
            ExportText.settlementText(data, maistry, range, AppLanguage.ENGLISH),
            ExportText.settlementText(data, maistry, range, AppLanguage.TAMIL),
            ExportText.settlementPdfText(data, maistry, range, AppLanguage.ENGLISH),
            ExportText.settlementPdfText(data, maistry, range, AppLanguage.TAMIL),
            ExportText.siteText(data, site, range, AppLanguage.ENGLISH),
            ExportText.siteText(data, site, range, AppLanguage.TAMIL),
            ExportText.sitePdfText(data, site, range, AppLanguage.ENGLISH),
            ExportText.sitePdfText(data, site, range, AppLanguage.TAMIL),
        )

        exports.forEach { text ->
            assertEquals("Acme Constructions", text.lines().first())
            assertEquals("9999999999 · Trichy", text.lines()[1])
        }
        assertTrue(exports[0].lines()[2].contains("Site Ledger report"))
        assertTrue(exports[2].lines()[2].contains("Site Ledger PDF report"))
        assertTrue(exports[4].lines()[2].contains("Site Ledger report"))
        assertTrue(exports[6].lines()[2].contains("Site Ledger PDF report"))
    }

    @Test
    fun siteReportTextContainsBothLanguagesAndDateBreakdown() {
        val data = reportData()
        val site = data.site("site-a")!!
        val range = DateRange(LedgerTestFixtures.start, LedgerTestFixtures.start.plusDays(6))
        val english = ExportText.siteText(data, site, range, AppLanguage.ENGLISH)
        val tamil = ExportText.sitePdfText(data, site, range, AppLanguage.TAMIL)
        assertTrue(english.contains("Maistry-wise"))
        assertTrue(english.contains("Date-wise"))
        assertTrue(english.contains("Sivasamy Maistry"))
        assertTrue(tamil.contains("மேஸ்திரிவாரியாக"))
        assertTrue(tamil.contains("தேதி வாரியாக"))
        assertTrue(tamil.contains("கொத்தனார்"))
        assertTrue(english.contains("Client: Client A"))
        assertTrue(english.contains("Location: Trichy"))
        assertFalse(english.contains("Client (optional): Client A"))
        assertTrue(tamil.contains("வாடிக்கையாளர்: Client A"))
        assertFalse(tamil.contains("வாடிக்கையாளர் (விருப்பம்): Client A"))
    }
}
