package com.universalrp.sitekanakku.desktop

import com.universalrp.sitekanakku.AttendanceEntry
import com.universalrp.sitekanakku.CashTransaction
import com.universalrp.sitekanakku.CashType
import com.universalrp.sitekanakku.LedgerActions
import com.universalrp.sitekanakku.LedgerData
import java.time.LocalDate

/**
 * Desktop-only editing operations. They use the existing Android model and do
 * not add desktop fields to its JSON document.
 */
object DesktopLedgerActions {
    private fun optional(value: String?): String? = value?.trim()?.ifEmpty { null }

    fun updateAttendance(
        data: LedgerData,
        id: String,
        count: Double,
        note: String?,
    ): LedgerData {
        val existing = data.attendanceEntries.firstOrNull { it.id == id }
            ?: throw IllegalArgumentException("Unknown attendance entry")
        require(count.isFinite() && count >= 0.0) { "Attendance count must be finite and non-negative" }
        if (count == 0.0) return deleteAttendance(data, id)
        val updated = existing.copy(count = count, note = optional(note))
        return data.copy(attendanceEntries = data.attendanceEntries.map { if (it.id == id) updated else it })
    }

    fun deleteAttendance(data: LedgerData, id: String): LedgerData = data.copy(
        attendanceEntries = data.attendanceEntries.filterNot { it.id == id },
    )

    fun updateCash(
        data: LedgerData,
        id: String,
        date: LocalDate,
        type: CashType,
        amount: Int,
        periodStart: LocalDate?,
        periodEnd: LocalDate?,
        note: String?,
    ): LedgerData {
        require(data.cashTransactions.any { it.id == id }) { "Unknown cash transaction" }
        require(data.maistry(data.cashTransactions.first { it.id == id }.maistryId) != null) {
            "Unknown maistry"
        }
        require(amount > 0) { "Cash amount must be positive" }
        require(periodStart == null || periodEnd == null || !periodStart.isAfter(periodEnd)) {
            "Cash period start must not be after period end"
        }
        val updated = CashTransaction(
            id = id,
            date = date,
            maistryId = data.cashTransactions.first { it.id == id }.maistryId,
            type = type,
            amount = amount,
            periodStart = periodStart,
            periodEnd = periodEnd,
            note = optional(note),
        )
        return data.copy(cashTransactions = data.cashTransactions.map { if (it.id == id) updated else it })
    }

    fun deleteCash(data: LedgerData, id: String): LedgerData = data.copy(
        cashTransactions = data.cashTransactions.filterNot { it.id == id },
    )

    /** Delete only an unreferenced site; used sites can still be archived. */
    fun deleteSite(data: LedgerData, siteId: String): LedgerData {
        require(data.site(siteId) != null) { "Unknown site" }
        require(data.attendanceEntries.none { it.siteId == siteId }) {
            "Site has attendance history; archive it instead"
        }
        return data.copy(sites = data.sites.filterNot { it.id == siteId })
    }

    /** Delete an empty crew and its roles without touching ledger history. */
    fun deleteMaistry(data: LedgerData, maistryId: String): LedgerData {
        require(data.maistry(maistryId) != null) { "Unknown maistry" }
        require(data.attendanceEntries.none { it.maistryId == maistryId } &&
            data.cashTransactions.none { it.maistryId == maistryId }) {
            "Maistry has ledger history; archive it instead"
        }
        return data.copy(
            maistries = data.maistries.filterNot { it.id == maistryId },
            roles = data.roles.filterNot { it.maistryId == maistryId },
        )
    }

    fun deleteRole(data: LedgerData, roleId: String): LedgerData {
        require(data.role(roleId) != null) { "Unknown role" }
        require(data.attendanceEntries.none { it.roleId == roleId }) {
            "Role has attendance history; archive it instead"
        }
        return data.copy(roles = data.roles.filterNot { it.roleId == roleId })
    }

    /** Add a cash row through the same validation as the Android action. */
    fun addCash(
        data: LedgerData,
        maistryId: String,
        date: LocalDate,
        type: CashType,
        amount: Int,
        periodStart: LocalDate? = null,
        periodEnd: LocalDate? = null,
        note: String? = null,
    ): LedgerData = LedgerActions.recordCash(
        data, maistryId, date, type, amount, periodStart, periodEnd, note,
    )

    fun addAttendance(
        data: LedgerData,
        date: LocalDate,
        siteId: String,
        maistryId: String,
        roleId: String,
        count: Double,
        note: String? = null,
    ): LedgerData = LedgerActions.upsertAttendance(
        data, date, siteId, maistryId, roleId, count, note,
    )
}
