package com.universalrp.sitekanakku.desktop

import com.universalrp.sitekanakku.LedgerData

/** UTF-8 CSV with a BOM so desktop spreadsheet applications preserve Tamil. */
object DesktopCsvExporter {
    private val header = listOf(
        "recordType", "date", "periodStart", "periodEnd", "site", "maistry",
        "roleOrType", "count", "rate", "amount", "note",
    )

    fun ledgerCsv(data: LedgerData, filter: TransactionFilter = TransactionFilter()): String {
        val rows = mutableListOf<List<String>>()
        DesktopLedgerQueries.attendance(data, filter).forEach { entry ->
            rows += listOf(
                "attendance", entry.date.toString(), "", "",
                data.site(entry.siteId)?.name.orEmpty(), data.maistry(entry.maistryId)?.name.orEmpty(),
                entry.displayName(com.universalrp.sitekanakku.AppLanguage.ENGLISH, data.roles),
                entry.count.toString(), entry.rateSnapshot.toString(), entry.laborCost.toString(), entry.note.orEmpty(),
            )
        }
        DesktopLedgerQueries.cash(data, filter).forEach { transaction ->
            rows += listOf(
                "cash", transaction.date.toString(), transaction.periodStart?.toString().orEmpty(), transaction.periodEnd?.toString().orEmpty(),
                "", data.maistry(transaction.maistryId)?.name.orEmpty(), DesktopLedgerQueries.cashTypeLabel(transaction.type),
                "", "", transaction.amount.toString(), transaction.note.orEmpty(),
            )
        }
        return encode(header, rows)
    }

    fun attendanceCsv(data: LedgerData, filter: TransactionFilter = TransactionFilter()): String {
        val rows = DesktopLedgerQueries.attendance(data, filter).map { entry ->
            listOf(
                entry.date.toString(), data.site(entry.siteId)?.name.orEmpty(),
                data.maistry(entry.maistryId)?.name.orEmpty(),
                entry.displayName(com.universalrp.sitekanakku.AppLanguage.ENGLISH, data.roles),
                entry.count.toString(), entry.rateSnapshot.toString(), entry.laborCost.toString(), entry.note.orEmpty(),
            )
        }
        return encode(
            listOf("date", "site", "maistry", "role", "count", "rate", "laborCost", "note"), rows,
        )
    }

    fun cashCsv(data: LedgerData, filter: TransactionFilter = TransactionFilter()): String {
        val rows = DesktopLedgerQueries.cash(data, filter).map { transaction ->
            listOf(
                transaction.date.toString(), transaction.periodStart?.toString().orEmpty(), transaction.periodEnd?.toString().orEmpty(),
                data.maistry(transaction.maistryId)?.name.orEmpty(), DesktopLedgerQueries.cashTypeLabel(transaction.type),
                transaction.amount.toString(), transaction.note.orEmpty(),
            )
        }
        return encode(
            listOf("date", "periodStart", "periodEnd", "maistry", "type", "amount", "note"), rows,
        )
    }

    private fun encode(header: List<String>, rows: List<List<String>>): String =
        buildString {
            append('\uFEFF')
            (listOf(header) + rows).forEachIndexed { index, row ->
                if (index > 0) append("\r\n")
                append(row.joinToString(",") { cell ->
                    "\"" + cell.replace("\"", "\"\"") + "\""
                })
            }
            append("\r\n")
        }
}
