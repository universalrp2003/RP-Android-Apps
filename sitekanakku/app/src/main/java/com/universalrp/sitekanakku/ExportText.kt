package com.universalrp.sitekanakku

/** The same Unicode text is used for WhatsApp and for the PDF layout. */
object ExportText {
    fun settlementText(
        data: LedgerData,
        maistry: Maistry,
        range: DateRange,
        language: AppLanguage,
    ): String = (reportHeader(data, "whatsappReport", language) +
        settlementBody(data, maistry, range, language)).joinToString("\n")

    fun settlementPdfText(
        data: LedgerData,
        maistry: Maistry,
        range: DateRange,
        language: AppLanguage,
    ): String = (reportHeader(data, "pdfReport", language) + listOf("") +
        settlementBody(data, maistry, range, language)).joinToString("\n")

    fun siteText(
        data: LedgerData,
        site: Site,
        range: DateRange,
        language: AppLanguage,
    ): String = (reportHeader(data, "whatsappReport", language) +
        siteBody(data, site, range, language)).joinToString("\n")

    fun sitePdfText(
        data: LedgerData,
        site: Site,
        range: DateRange,
        language: AppLanguage,
    ): String = (reportHeader(data, "pdfReport", language) + listOf("") +
        siteBody(data, site, range, language)).joinToString("\n")

    /** Business name is always first; contact and report title form the export banner. */
    private fun reportHeader(
        data: LedgerData,
        reportTitleKey: String,
        language: AppLanguage,
    ): List<String> {
        val lines = mutableListOf<String>()
        data.businessName?.takeIf { it.isNotBlank() }?.let { lines += it }
        data.businessContact?.takeIf { it.isNotBlank() }?.let { lines += it }
        lines += L10n.get(language, reportTitleKey)
        return lines
    }

    private fun settlementBody(
        data: LedgerData,
        maistry: Maistry,
        range: DateRange,
        language: AppLanguage,
    ): List<String> {
        val result = SettlementCalculator.calculate(data, maistry.id, range)
        val lines = mutableListOf(
            L10n.get(language, "maistry") + ": " + maistry.name,
            L10n.get(language, "date") + ": " + rangeLabel(range, language),
            "",
        )
        if (result.siteBreakdowns.isEmpty()) {
            lines += L10n.get(language, "noEntries")
        } else {
            lines += L10n.get(language, "siteWise")
            result.siteBreakdowns.forEach { site ->
                lines += site.siteName
                site.roles.forEach { role ->
                    lines += "  " + roleLine(data, role, language)
                }
            }
        }
        lines += ""
        lines += L10n.get(language, "grossWages") + ": " + Money.format(result.grossWages)
        lines += L10n.get(language, "advancesInPeriod") + ": " + Money.format(result.advancesInPeriod.toDouble())
        if (result.advances.isNotEmpty()) {
            result.advances.forEach { lines += "  " + cashLine(it, language) }
        }
        lines += L10n.get(language, "settlementsInPeriod") + ": " + Money.format(result.settlementsInPeriod.toDouble())
        if (result.settlements.isNotEmpty()) {
            result.settlements.forEach { lines += "  " + cashLine(it, language) }
        }
        lines += L10n.get(language, "previousCarryForward") + ": " + Money.format(result.previousCarryForward)
        lines += L10n.get(language, "netPayable") + ": " + Money.format(result.netPayable)
        return lines
    }

    private fun siteBody(
        data: LedgerData,
        site: Site,
        range: DateRange,
        language: AppLanguage,
    ): List<String> {
        val report = SiteReportCalculator.calculate(data, site.id, range)
        val lines = mutableListOf(
            L10n.get(language, "site") + ": " + site.name,
            L10n.get(language, "date") + ": " + rangeLabel(range, language),
        )
        if (!site.clientName.isNullOrBlank()) lines += L10n.get(language, "client") + ": " + site.clientName
        if (!site.location.isNullOrBlank()) lines += L10n.get(language, "locationLabel") + ": " + site.location
        lines += ""
        lines += L10n.get(language, "roleWise")
        if (report.roleBreakdowns.isEmpty()) {
            lines += L10n.get(language, "noEntries")
        } else {
            report.roleBreakdowns.forEach { lines += roleLine(data, it, language) }
        }
        lines += ""
        lines += L10n.get(language, "maistryWise")
        report.maistryBreakdowns.forEach { maistry ->
            lines += maistry.maistryName + ": " + Money.formatCount(maistry.workerDays) + " " +
                L10n.get(language, "days") + " · " + Money.format(maistry.laborCost)
            maistry.roles.forEach { lines += "  " + roleLine(data, it, language) }
        }
        lines += ""
        lines += L10n.get(language, "dateWise")
        report.dailyBreakdowns.forEach { day ->
            lines += day.date.toString() + ": " + Money.formatCount(day.workerDays) + " " +
                L10n.get(language, "days") + " · " + Money.format(day.laborCost)
            day.entries.forEach { entry ->
                lines += "  " + entry.displayName(language, data.roles) + ": " +
                    Money.formatCount(entry.count) + " × " + Money.format(entry.rateSnapshot.toDouble()) +
                    " = " + Money.format(entry.laborCost)
            }
        }
        lines += ""
        lines += L10n.get(language, "workerDays") + ": " + Money.formatCount(report.totalWorkerDays)
        lines += L10n.get(language, "laborCost") + ": " + Money.format(report.totalLaborCost)
        return lines
    }

    private fun roleLine(data: LedgerData, role: RoleTotal, language: AppLanguage): String {
        val rates = role.rateSnapshots.joinToString("/") { Money.format(it.toDouble()) }
        return role.displayName(language, data.roles) + ": " + Money.formatCount(role.workerDays) +
            " × " + rates + " = " + Money.format(role.laborCost)
    }

    private fun cashLine(transaction: CashTransaction, language: AppLanguage): String {
        val kind = L10n.get(language, if (transaction.type == CashType.ADVANCE) "advance" else "settlement")
        val note = transaction.note?.let { " · " + it } ?: ""
        return transaction.date.toString() + " · " + kind + " · " + Money.format(transaction.amount.toDouble()) + note
    }

    private fun rangeLabel(range: DateRange, language: AppLanguage): String {
        if (range.isAllTime) return L10n.get(language, "allTime")
        return (range.start?.toString() ?: "…") + " → " + (range.end?.toString() ?: "…")
    }
}
