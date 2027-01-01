package com.universalrp.sitekanakku

import java.time.DayOfWeek
import java.time.LocalDate

/** The two languages supported by the UI, exports and JSON backup. */
enum class AppLanguage {
    TAMIL,
    ENGLISH,
}

enum class CashType {
    ADVANCE,
    SETTLEMENT,
}

/** A nullable bound means that side of the range is open. */
data class DateRange(
    val start: LocalDate? = null,
    val end: LocalDate? = null,
) {
    init {
        require(start == null || end == null || !start.isAfter(end)) {
            "Range start must not be after range end"
        }
    }

    val isAllTime: Boolean get() = start == null && end == null

    fun contains(date: LocalDate): Boolean =
        (start == null || !date.isBefore(start)) && (end == null || !date.isAfter(end))
}

data class Site(
    val id: String,
    val name: String,
    val clientName: String? = null,
    val location: String? = null,
    val active: Boolean = true,
)

data class Maistry(
    val id: String,
    val name: String,
    val phone: String? = null,
    val settlementDay: DayOfWeek = DayOfWeek.THURSDAY,
    val active: Boolean = true,
)

data class WageRole(
    val id: String,
    val maistryId: String,
    val nameTamil: String,
    val nameEnglish: String,
    val dailyRate: Int,
    val active: Boolean = true,
) {
    init {
        require(dailyRate >= 0) { "Daily rate cannot be negative" }
    }

    fun name(language: AppLanguage): String =
        if (language == AppLanguage.TAMIL) nameTamil else nameEnglish
}

/** A bilingual starting point for a custom role; the user can still edit its rate. */
data class RolePreset(
    val nameTamil: String,
    val nameEnglish: String,
)

/**
 * Count-based attendance; worker names are intentionally not part of this model.
 * The snapshots make an entry independent of later role renames or rate changes.
 */
data class AttendanceEntry(
    val id: String,
    val date: LocalDate,
    val siteId: String,
    val maistryId: String,
    val roleId: String,
    val roleNameSnapshot: String,
    val count: Double,
    val rateSnapshot: Int,
    val note: String? = null,
    val roleNameSnapshotTamil: String? = null,
    val roleNameSnapshotEnglish: String? = null,
) {
    init {
        require(count.isFinite() && count >= 0.0) { "Attendance count must be finite and non-negative" }
        require(rateSnapshot >= 0) { "Rate snapshot cannot be negative" }
    }

    val laborCost: Double get() = count * rateSnapshot

    fun displayName(language: AppLanguage, roles: List<WageRole>): String {
        // A report is a historical record: never replace its saved name with a
        // later edit to the role catalog.
        if (language == AppLanguage.TAMIL) {
            roleNameSnapshotTamil?.let { return it }
        } else {
            roleNameSnapshotEnglish?.let { return it }
        }
        if (!roleNameSnapshot.isBlank()) return roleNameSnapshot
        return roles.firstOrNull { it.id == roleId }?.name(language) ?: roleNameSnapshot
    }
}

data class CashTransaction(
    val id: String,
    val date: LocalDate,
    val maistryId: String,
    val type: CashType,
    val amount: Int,
    val periodStart: LocalDate? = null,
    val periodEnd: LocalDate? = null,
    val note: String? = null,
) {
    init {
        require(amount > 0) { "Cash transaction amount must be positive" }
        require(periodStart == null || periodEnd == null || !periodStart.isAfter(periodEnd)) {
            "Cash period start must not be after period end"
        }
    }
}

data class LedgerSettings(
    val language: AppLanguage = AppLanguage.TAMIL,
    val darkTheme: Boolean = false,
)

data class LedgerData(
    val sites: List<Site> = emptyList(),
    val maistries: List<Maistry> = emptyList(),
    val roles: List<WageRole> = emptyList(),
    val attendanceEntries: List<AttendanceEntry> = emptyList(),
    val cashTransactions: List<CashTransaction> = emptyList(),
    val settings: LedgerSettings = LedgerSettings(),
    /** Optional business/owner identity printed on the home screen and exports. */
    val businessName: String? = null,
    /** Optional phone number and/or address, kept together as requested by the owner. */
    val businessContact: String? = null,
) {
    fun site(id: String): Site? = sites.firstOrNull { it.id == id }
    fun maistry(id: String): Maistry? = maistries.firstOrNull { it.id == id }
    fun role(id: String): WageRole? = roles.firstOrNull { it.id == id }
    fun rolesFor(maistryId: String): List<WageRole> = roles.filter { it.maistryId == maistryId }
}

data class RoleTotal(
    val roleId: String,
    val roleNameSnapshot: String,
    val workerDays: Double,
    val laborCost: Double,
    val rateSnapshots: List<Int> = emptyList(),
    val roleNameSnapshotTamil: String? = null,
    val roleNameSnapshotEnglish: String? = null,
) {
    fun displayName(language: AppLanguage, roles: List<WageRole>): String {
        if (language == AppLanguage.TAMIL) {
            roleNameSnapshotTamil?.let { return it }
        } else {
            roleNameSnapshotEnglish?.let { return it }
        }
        if (!roleNameSnapshot.isBlank()) return roleNameSnapshot
        return roles.firstOrNull { it.id == roleId }?.name(language) ?: roleNameSnapshot
    }
}

data class SiteTotal(
    val siteId: String,
    val siteName: String,
    val workerDays: Double,
    val laborCost: Double,
    val roles: List<RoleTotal>,
)

data class SettlementResult(
    val maistryId: String,
    val range: DateRange,
    val grossWages: Double,
    val advancesInPeriod: Int,
    val settlementsInPeriod: Int,
    val previousCarryForward: Double,
    val netPayable: Double,
    val siteBreakdowns: List<SiteTotal>,
    val roleBreakdowns: List<RoleTotal>,
    val advances: List<CashTransaction>,
    val settlements: List<CashTransaction>,
) {
    val grossWagesRounded: Int get() = Money.roundRupees(grossWages)
    val netPayableRounded: Int get() = Money.roundRupees(netPayable)
}

data class MaistryTotal(
    val maistryId: String,
    val maistryName: String,
    val workerDays: Double,
    val laborCost: Double,
    val roles: List<RoleTotal>,
)

data class DayTotal(
    val date: LocalDate,
    val workerDays: Double,
    val laborCost: Double,
    val entries: List<AttendanceEntry>,
)

data class SiteReport(
    val siteId: String,
    val range: DateRange,
    val totalWorkerDays: Double,
    val totalLaborCost: Double,
    val roleBreakdowns: List<RoleTotal>,
    val maistryBreakdowns: List<MaistryTotal>,
    val dailyBreakdowns: List<DayTotal>,
)
