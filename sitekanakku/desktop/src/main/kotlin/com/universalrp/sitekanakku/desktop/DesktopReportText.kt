package com.universalrp.sitekanakku.desktop

import com.universalrp.sitekanakku.AppLanguage
import com.universalrp.sitekanakku.DateRange
import com.universalrp.sitekanakku.ExportText
import com.universalrp.sitekanakku.L10n
import com.universalrp.sitekanakku.LedgerData
import com.universalrp.sitekanakku.Maistry
import com.universalrp.sitekanakku.Money
import com.universalrp.sitekanakku.Site

/** Reuse Android's report wording for maistry and site PDF exports. */
object DesktopReportText {
    fun settlement(data: LedgerData, maistry: Maistry, range: DateRange, language: AppLanguage): String =
        ExportText.settlementPdfText(data, maistry, range, language)

    fun site(data: LedgerData, site: Site, range: DateRange, language: AppLanguage): String =
        ExportText.sitePdfText(data, site, range, language)

    fun ledger(data: LedgerData, range: DateRange, language: AppLanguage): String {
        val totals = DesktopLedgerQueries.totals(data, range)
        val lines = mutableListOf<String>()
        data.businessName?.takeIf { it.isNotBlank() }?.let { lines += it }
        data.businessContact?.takeIf { it.isNotBlank() }?.let { lines += it }
        lines += if (language == AppLanguage.TAMIL) "சைட் கணக்கு டெஸ்க்டாப் அறிக்கை" else "Site Ledger Desktop report"
        lines += ""
        lines += L10n.get(language, "date") + ": " +
            (if (range.isAllTime) L10n.get(language, "allTime") else "${range.start} → ${range.end}")
        lines += L10n.get(language, "grossWages") + ": " + Money.format(totals.grossWages)
        lines += L10n.get(language, "advancesInPeriod") + ": " + Money.format(totals.advances.toDouble())
        lines += L10n.get(language, "settlementsInPeriod") + ": " + Money.format(totals.settlements.toDouble())
        lines += L10n.get(language, "previousCarryForward") + ": " + Money.format(totals.previousCarryForward)
        lines += L10n.get(language, "netPayable") + ": " + Money.format(totals.balance)
        lines += ""
        lines += L10n.get(language, "maistryWise")
        DesktopLedgerQueries.workers(data, range).forEach { worker ->
            lines += worker.maistryName + ": " + Money.formatCount(worker.workerDays) + " " +
                L10n.get(language, "days") + " · " + Money.format(worker.laborCost)
            worker.roles.forEach { role ->
                lines += "  " + role.displayName(language, data.roles) + ": " +
                    Money.formatCount(role.workerDays) + " = " + Money.format(role.laborCost)
            }
        }
        if (DesktopLedgerQueries.workers(data, range).isEmpty()) lines += L10n.get(language, "noEntries")
        return lines.joinToString("\n")
    }
}
