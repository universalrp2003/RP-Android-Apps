package com.universalrp.sitekanakku

import org.junit.Assert.assertEquals
import org.junit.Test

class SiteReportCalculatorTest {
    @Test
    fun siteCostAggregatesRolesMaistriesAndDates() {
        var data = LedgerTestFixtures.baseData()
        val start = LedgerTestFixtures.start
        data = LedgerTestFixtures.attendance(data, start, 2.0, siteId = "site-a", maistryId = "maistry-1", roleIndex = 0)
        data = LedgerTestFixtures.attendance(data, start, 1.0, siteId = "site-a", maistryId = "maistry-2", roleIndex = 2)
        data = LedgerTestFixtures.attendance(data, start.plusDays(1), 0.5, siteId = "site-a", maistryId = "maistry-1", roleIndex = 1)
        data = LedgerTestFixtures.attendance(data, start.plusDays(1), 4.0, siteId = "site-b", maistryId = "maistry-1", roleIndex = 0)

        val report = SiteReportCalculator.calculate(data, "site-a", DateRange(start, start.plusDays(6)))

        assertEquals(3.5, report.totalWorkerDays, 0.001)
        assertEquals(2200.0 + 500.0 + 400.0, report.totalLaborCost, 0.001)
        assertEquals(2, report.maistryBreakdowns.size)
        assertEquals(2, report.dailyBreakdowns.size)
        // Roles are owned by a maistry, so the two maistries' Helper roles are distinct.
        assertEquals(3, report.roleBreakdowns.size)
        assertEquals(2600.0, report.maistryBreakdowns.single { it.maistryId == "maistry-1" }.laborCost, 0.001)
        assertEquals(500.0, report.maistryBreakdowns.single { it.maistryId == "maistry-2" }.laborCost, 0.001)
        assertEquals(2700.0, report.dailyBreakdowns.first { it.date == start }.laborCost, 0.001)
    }

    @Test
    fun allTimeReportIncludesEntriesOutsideTheCurrentWeek() {
        var data = LedgerTestFixtures.baseData()
        data = LedgerTestFixtures.attendance(data, LedgerTestFixtures.start.minusDays(30), 1.0)
        val report = SiteReportCalculator.allTime(data, "site-a")
        assertEquals(1100.0, report.totalLaborCost, 0.001)
    }
}
