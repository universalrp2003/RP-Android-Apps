package com.universalrp.sitekanakku

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

enum class SettlementRangePreset {
    THIS_WEEK,
    LAST_WEEK,
    THIS_MONTH,
    ALL_UNSETTLED,
    CUSTOM,
}

/**
 * Pure wage and cash-balance calculations. A cash row with period metadata is
 * accounted to that period; otherwise its transaction date is used. This keeps
 * a late settlement attached to the wages it actually settled.
 */
object SettlementCalculator {
    private fun CashTransaction.accountingDate(): LocalDate = periodStart ?: periodEnd ?: date

    fun weekRange(today: LocalDate, settlementDay: DayOfWeek): DateRange {
        val daysSinceStart = Math.floorMod(today.dayOfWeek.value - settlementDay.value, 7)
        val start = today.minusDays(daysSinceStart.toLong())
        return DateRange(start, start.plusDays(6))
    }

    fun lastWeekRange(today: LocalDate, settlementDay: DayOfWeek): DateRange {
        val current = weekRange(today, settlementDay)
        val start = current.start!!.minusWeeks(1)
        return DateRange(start, start.plusDays(6))
    }

    fun monthRange(today: LocalDate): DateRange {
        val month = YearMonth.from(today)
        return DateRange(month.atDay(1), month.atEndOfMonth())
    }

    fun rangeFor(
        preset: SettlementRangePreset,
        maistry: Maistry,
        today: LocalDate,
        customStart: LocalDate? = null,
        customEnd: LocalDate? = null,
    ): DateRange = when (preset) {
        SettlementRangePreset.THIS_WEEK -> weekRange(today, maistry.settlementDay)
        SettlementRangePreset.LAST_WEEK -> lastWeekRange(today, maistry.settlementDay)
        SettlementRangePreset.THIS_MONTH -> monthRange(today)
        SettlementRangePreset.ALL_UNSETTLED -> DateRange()
        SettlementRangePreset.CUSTOM -> DateRange(customStart ?: today.minusDays(6), customEnd ?: today)
    }

    fun calculate(data: LedgerData, maistryId: String, range: DateRange): SettlementResult {
        val maistryEntries = data.attendanceEntries.filter { it.maistryId == maistryId }
        val entries = maistryEntries.filter { range.contains(it.date) }
        val priorEntries = if (range.start == null) {
            emptyList()
        } else {
            maistryEntries.filter { it.date.isBefore(range.start) }
        }
        val maistryCash = data.cashTransactions.filter { it.maistryId == maistryId }
        val cashInRange = maistryCash.filter { range.contains(it.accountingDate()) }
        val priorCash = if (range.start == null) {
            emptyList()
        } else {
            maistryCash.filter { it.accountingDate().isBefore(range.start) }
        }
        val advances = cashInRange.filter { it.type == CashType.ADVANCE }.sortedBy { it.date }
        val settlements = cashInRange.filter { it.type == CashType.SETTLEMENT }.sortedBy { it.date }
        val priorAdvances = priorCash.filter { it.type == CashType.ADVANCE }.sumOf { it.amount }
        val priorSettlements = priorCash.filter { it.type == CashType.SETTLEMENT }.sumOf { it.amount }
        val priorWages = priorEntries.sumOf { it.laborCost }
        val grossWages = entries.sumOf { it.laborCost }
        val previousCarryForward = priorWages - priorAdvances - priorSettlements
        val advancesInPeriod = advances.sumOf { it.amount }
        val settlementsInPeriod = settlements.sumOf { it.amount }
        val netPayable = previousCarryForward + grossWages - advancesInPeriod - settlementsInPeriod

        val siteBreakdowns = entries.groupBy { it.siteId }.map { (siteId, rows) ->
            SiteTotal(
                siteId = siteId,
                siteName = data.site(siteId)?.name ?: siteId,
                workerDays = rows.sumOf { it.count },
                laborCost = rows.sumOf { it.laborCost },
                roles = roleTotals(rows, data.roles),
            )
        }.sortedBy { it.siteName }

        return SettlementResult(
            maistryId = maistryId,
            range = range,
            grossWages = grossWages,
            advancesInPeriod = advancesInPeriod,
            settlementsInPeriod = settlementsInPeriod,
            previousCarryForward = previousCarryForward,
            netPayable = netPayable,
            siteBreakdowns = siteBreakdowns,
            roleBreakdowns = roleTotals(entries, data.roles).sortedBy { it.roleNameSnapshot },
            advances = advances,
            settlements = settlements,
        )
    }

    fun currentWeek(data: LedgerData, maistry: Maistry, today: LocalDate): SettlementResult =
        calculate(data, maistry.id, weekRange(today, maistry.settlementDay))

    fun allUnsettled(data: LedgerData, maistryId: String): SettlementResult =
        calculate(data, maistryId, DateRange())
}

private data class RoleSnapshotKey(
    val roleId: String,
    val roleName: String,
    val tamilName: String?,
    val englishName: String?,
)

internal fun roleTotals(entries: List<AttendanceEntry>, roles: List<WageRole>): List<RoleTotal> =
    entries.groupBy {
        RoleSnapshotKey(
            roleId = it.roleId,
            roleName = it.roleNameSnapshot,
            tamilName = it.roleNameSnapshotTamil,
            englishName = it.roleNameSnapshotEnglish,
        )
    }.map { (key, rows) ->
        RoleTotal(
            roleId = key.roleId,
            roleNameSnapshot = key.roleName,
            workerDays = rows.sumOf { it.count },
            laborCost = rows.sumOf { it.laborCost },
            rateSnapshots = rows.map { it.rateSnapshot }.distinct().sorted(),
            roleNameSnapshotTamil = key.tamilName,
            roleNameSnapshotEnglish = key.englishName,
        )
    }
