package com.universalrp.sitekanakku

/** Per-site worker-day, maistry and date aggregation for client-ready reports. */
object SiteReportCalculator {
    fun calculate(data: LedgerData, siteId: String, range: DateRange): SiteReport {
        val entries = data.attendanceEntries.filter {
            it.siteId == siteId && range.contains(it.date)
        }
        val roleBreakdowns = roleTotals(entries, data.roles).sortedBy { it.roleNameSnapshot }
        val maistryBreakdowns = entries.groupBy { it.maistryId }.map { (maistryId, rows) ->
            MaistryTotal(
                maistryId = maistryId,
                maistryName = data.maistry(maistryId)?.name ?: maistryId,
                workerDays = rows.sumOf { it.count },
                laborCost = rows.sumOf { it.laborCost },
                roles = roleTotals(rows, data.roles),
            )
        }.sortedBy { it.maistryName }
        val dailyBreakdowns = entries.groupBy { it.date }.map { (date, rows) ->
            DayTotal(
                date = date,
                workerDays = rows.sumOf { it.count },
                laborCost = rows.sumOf { it.laborCost },
                entries = rows.sortedBy { it.roleNameSnapshot },
            )
        }.sortedBy { it.date }
        return SiteReport(
            siteId = siteId,
            range = range,
            totalWorkerDays = entries.sumOf { it.count },
            totalLaborCost = entries.sumOf { it.laborCost },
            roleBreakdowns = roleBreakdowns,
            maistryBreakdowns = maistryBreakdowns,
            dailyBreakdowns = dailyBreakdowns,
        )
    }

    fun allTime(data: LedgerData, siteId: String): SiteReport = calculate(data, siteId, DateRange())
}
