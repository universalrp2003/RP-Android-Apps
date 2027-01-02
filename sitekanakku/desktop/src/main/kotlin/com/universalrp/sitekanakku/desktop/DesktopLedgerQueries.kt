package com.universalrp.sitekanakku.desktop

import com.universalrp.sitekanakku.AttendanceEntry
import com.universalrp.sitekanakku.CashTransaction
import com.universalrp.sitekanakku.CashType
import com.universalrp.sitekanakku.DateRange
import com.universalrp.sitekanakku.LedgerData
import com.universalrp.sitekanakku.RoleTotal
import com.universalrp.sitekanakku.SettlementCalculator
import java.time.LocalDate

/** Pure desktop projections; all monetary values come from Android's calculators. */
data class LedgerTotals(
    val grossWages: Double,
    val advances: Int,
    val settlements: Int,
    val previousCarryForward: Double,
    val balance: Double,
)

data class WorkerSummary(
    val maistryId: String,
    val maistryName: String,
    val workerDays: Double,
    val laborCost: Double,
    val roles: List<RoleTotal>,
)

data class TransactionFilter(
    val range: DateRange = DateRange(),
    val query: String = "",
    val siteId: String? = null,
    val maistryId: String? = null,
)

object DesktopLedgerQueries {
    fun totals(data: LedgerData, range: DateRange = DateRange()): LedgerTotals {
        var gross = 0.0
        var previous = 0.0
        var advances = 0
        var settlements = 0
        data.maistries.forEach { maistry ->
            val result = SettlementCalculator.calculate(data, maistry.id, range)
            gross += result.grossWages
            previous += result.previousCarryForward
            advances += result.advancesInPeriod
            settlements += result.settlementsInPeriod
        }
        return LedgerTotals(gross, advances, settlements, previous, previous + gross - advances - settlements)
    }

    fun workers(data: LedgerData, range: DateRange = DateRange()): List<WorkerSummary> =
        data.maistries.map { maistry ->
            val entries = data.attendanceEntries.filter { it.maistryId == maistry.id && range.contains(it.date) }
            val result = SettlementCalculator.calculate(data, maistry.id, range)
            WorkerSummary(
                maistryId = maistry.id,
                maistryName = maistry.name,
                workerDays = entries.sumOf { it.count },
                laborCost = result.grossWages,
                roles = result.roleBreakdowns,
            )
        }.filter { it.workerDays > 0.0 }.sortedBy { it.maistryName.lowercase() }

    fun attendance(
        data: LedgerData,
        filter: TransactionFilter = TransactionFilter(),
    ): List<AttendanceEntry> = data.attendanceEntries.filter { entry ->
        filter.range.contains(entry.date) &&
            (filter.siteId == null || entry.siteId == filter.siteId) &&
            (filter.maistryId == null || entry.maistryId == filter.maistryId) && matches(
            filter.query,
            entry.date.toString(), data.site(entry.siteId)?.name, data.maistry(entry.maistryId)?.name,
            data.role(entry.roleId)?.nameEnglish, data.role(entry.roleId)?.nameTamil, entry.note,
            entry.roleNameSnapshot, entry.roleNameSnapshotTamil, entry.roleNameSnapshotEnglish,
        )
    }.sortedWith(compareByDescending<AttendanceEntry> { it.date }.thenBy { it.roleNameSnapshot })

    fun cash(
        data: LedgerData,
        filter: TransactionFilter = TransactionFilter(),
    ): List<CashTransaction> = data.cashTransactions.filter { transaction ->
        val accountingDate = transaction.periodStart ?: transaction.periodEnd ?: transaction.date
        filter.range.contains(accountingDate) &&
            (filter.maistryId == null || transaction.maistryId == filter.maistryId) && matches(
            filter.query,
            transaction.date.toString(), data.maistry(transaction.maistryId)?.name,
            transaction.type.name, transaction.note, transaction.amount.toString(),
        )
    }.sortedByDescending { it.date }

    private fun matches(query: String, vararg values: String?): Boolean {
        if (query.isBlank()) return true
        val needle = query.trim().lowercase()
        return values.filterNotNull().any { it.lowercase().contains(needle) }
    }

    fun cashTypeLabel(type: CashType): String = if (type == CashType.ADVANCE) "Advance" else "Settlement"

    fun dateInRange(date: LocalDate, range: DateRange): Boolean = range.contains(date)
}
