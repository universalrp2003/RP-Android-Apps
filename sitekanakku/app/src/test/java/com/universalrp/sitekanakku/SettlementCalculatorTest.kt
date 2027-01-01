package com.universalrp.sitekanakku

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class SettlementCalculatorTest {
    private val start = LedgerTestFixtures.start

    @Test
    fun multiSiteWagesAdvancesAndCarryForwardAreCalculatedTogether() {
        var data = LedgerTestFixtures.baseData()
        data = LedgerTestFixtures.attendance(data, start.minusDays(1), 1.0) // 1100 prior wage
        data = LedgerActions.recordCash(data, "maistry-1", start.minusDays(1), CashType.ADVANCE, 300)
        data = LedgerActions.recordCash(data, "maistry-1", start.minusDays(1), CashType.SETTLEMENT, 200)
        data = LedgerTestFixtures.attendance(data, start.plusDays(1), 2.0, siteId = "site-a")
        data = LedgerTestFixtures.attendance(data, start.plusDays(2), 1.5, siteId = "site-b", roleIndex = 2)
        data = LedgerActions.recordCash(data, "maistry-1", start.plusDays(3), CashType.ADVANCE, 400)
        data = LedgerActions.recordCash(data, "maistry-1", start.plusDays(4), CashType.SETTLEMENT, 500)

        val result = SettlementCalculator.calculate(data, "maistry-1", DateRange(start, start.plusDays(6)))

        assertEquals(2950.0, result.grossWages, 0.001)
        assertEquals(600.0, result.previousCarryForward, 0.001)
        assertEquals(400, result.advancesInPeriod)
        assertEquals(500, result.settlementsInPeriod)
        assertEquals(2650.0, result.netPayable, 0.001)
        assertEquals(2, result.siteBreakdowns.size)
        assertEquals(2200.0, result.siteBreakdowns.single { it.siteId == "site-a" }.laborCost, 0.001)
        assertEquals(750.0, result.siteBreakdowns.single { it.siteId == "site-b" }.laborCost, 0.001)
    }

    @Test
    fun halfDayCountUsesTheRateSnapshot() {
        var data = LedgerTestFixtures.baseData()
        data = LedgerTestFixtures.attendance(data, start, 0.5)
        val result = SettlementCalculator.calculate(data, "maistry-1", DateRange(start, start))
        assertEquals(0.5, result.siteBreakdowns.single().roles.single().workerDays, 0.001)
        assertEquals(550.0, result.grossWages, 0.001)
    }

    @Test
    fun rateAndNameSnapshotsDoNotChangeWhenRoleIsEdited() {
        var data = LedgerTestFixtures.baseData()
        data = LedgerTestFixtures.attendance(data, start, 2.0)
        val original = data.attendanceEntries.single()
        data = LedgerActions.updateRole(data, "maistry-1-mason", "புதிய கொத்தனார்", "Senior Mason", 1500)
        data = LedgerTestFixtures.attendance(data, start.plusDays(1), 1.0, siteId = "site-b")

        val oldEntry = data.attendanceEntries.first { it.date == start }
        val newEntry = data.attendanceEntries.first { it.date == start.plusDays(1) }
        assertEquals(1100, oldEntry.rateSnapshot)
        assertEquals("Mason", oldEntry.roleNameSnapshot)
        assertEquals(1500, newEntry.rateSnapshot)
        val result = SettlementCalculator.calculate(data, "maistry-1", DateRange(start, start.plusDays(1)))
        assertEquals(2200.0 + 1500.0, result.grossWages, 0.001)
        assertEquals(original.rateSnapshot, oldEntry.rateSnapshot)
        assertEquals("Mason", oldEntry.displayName(AppLanguage.ENGLISH, data.roles))
        assertEquals("Senior Mason", data.attendanceEntries.first { it.date == start.plusDays(1) }
            .displayName(AppLanguage.ENGLISH, data.roles))
        assertEquals(
            listOf("Mason", "Senior Mason"),
            result.roleBreakdowns.map { it.displayName(AppLanguage.ENGLISH, data.roles) }.sorted(),
        )
    }

    @Test
    fun midWeekAdvanceIsSubtractedOnlyInItsOwnPeriod() {
        var data = LedgerTestFixtures.baseData()
        data = LedgerTestFixtures.attendance(data, start, 2.0)
        data = LedgerActions.recordCash(data, "maistry-1", start.plusDays(2), CashType.ADVANCE, 700)
        val current = SettlementCalculator.calculate(data, "maistry-1", DateRange(start, start.plusDays(6)))
        val next = SettlementCalculator.calculate(data, "maistry-1", DateRange(start.plusDays(7), start.plusDays(13)))
        assertEquals(700, current.advancesInPeriod)
        assertEquals(0, next.advancesInPeriod)
        assertEquals(1500.0, current.netPayable, 0.001)
        assertEquals(1500.0, next.previousCarryForward, 0.001)
    }

    @Test
    fun partialSettlementMovesTheRemainingBalanceIntoTheNextWeek() {
        var data = LedgerTestFixtures.withMasonRate(1000)
        data = LedgerTestFixtures.attendance(data, start, 7.0)
        data = LedgerActions.recordCash(data, "maistry-1", start.plusDays(1), CashType.ADVANCE, 1000)
        data = LedgerActions.recordCash(data, "maistry-1", start.plusDays(2), CashType.SETTLEMENT, 2000)
        data = LedgerTestFixtures.attendance(data, start.plusDays(7), 3.5)

        val first = SettlementCalculator.calculate(data, "maistry-1", DateRange(start, start.plusDays(6)))
        val second = SettlementCalculator.calculate(data, "maistry-1", DateRange(start.plusDays(7), start.plusDays(13)))
        assertEquals(4000.0, first.netPayable, 0.001)
        assertEquals(4000.0, second.previousCarryForward, 0.001)
        assertEquals(7500.0, second.netPayable, 0.001)

        data = LedgerActions.recordCash(data, "maistry-1", start.plusDays(8), CashType.SETTLEMENT, 1500)
        val afterPartial = SettlementCalculator.calculate(data, "maistry-1", DateRange(start.plusDays(7), start.plusDays(13)))
        val third = SettlementCalculator.calculate(data, "maistry-1", DateRange(start.plusDays(14), start.plusDays(20)))
        assertEquals(6000.0, afterPartial.netPayable, 0.001)
        assertEquals(6000.0, third.previousCarryForward, 0.001)
    }

    @Test
    fun settlementPeriodMetadataKeepsALatePaymentWithItsWagePeriod() {
        var data = LedgerTestFixtures.withMasonRate(1000)
        data = LedgerTestFixtures.attendance(data, start, 7.0)
        data = LedgerActions.recordCash(
            data = data,
            maistryId = "maistry-1",
            date = start.plusDays(8),
            type = CashType.SETTLEMENT,
            amount = 2000,
            periodStart = start,
            periodEnd = start.plusDays(6),
        )

        val wageWeek = SettlementCalculator.calculate(data, "maistry-1", DateRange(start, start.plusDays(6)))
        val followingWeek = SettlementCalculator.calculate(
            data,
            "maistry-1",
            DateRange(start.plusDays(7), start.plusDays(13)),
        )
        assertEquals(2000, wageWeek.settlementsInPeriod)
        assertEquals(5000.0, wageWeek.netPayable, 0.001)
        assertEquals(5000.0, followingWeek.previousCarryForward, 0.001)
        assertEquals(5000.0, followingWeek.netPayable, 0.001)
    }

    @Test
    fun settlementDayAnchorsThursdayToWednesdayWeek() {
        val range = SettlementCalculator.weekRange(LocalDate.of(2027, 1, 13), java.time.DayOfWeek.THURSDAY)
        assertEquals(start, range.start)
        assertEquals(start.plusDays(6), range.end)
    }
}
