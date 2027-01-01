package com.universalrp.sitekanakku

import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID

/** Pure ledger mutations shared by the Compose screens and the unit tests. */
object LedgerActions {
    val additionalRolePresets: List<RolePreset> = listOf(
        RolePreset("தச்சர்", "Carpenter"),
        RolePreset("சென்டரிங்", "Centering"),
        RolePreset("எலக்ட்ரீஷியன்", "Electrician"),
        RolePreset("பிளம்பர்", "Plumber"),
        RolePreset("பெயிண்டர்", "Painter"),
    )

    private fun id(prefix: String): String = prefix + "-" + UUID.randomUUID().toString()

    private fun required(value: String, label: String): String {
        val trimmed = value.trim()
        require(trimmed.isNotEmpty()) { "$label is required" }
        return trimmed
    }

    private fun optional(value: String?): String? = value?.trim()?.ifEmpty { null }

    /** The three presets are created with every new maistry, never shared between maistries. */
    fun defaultRoles(maistryId: String): List<WageRole> = listOf(
        WageRole(
            id = maistryId + "-mason",
            maistryId = maistryId,
            nameTamil = "கொத்தனார்",
            nameEnglish = "Mason",
            dailyRate = 1100,
        ),
        WageRole(
            id = maistryId + "-male-helper",
            maistryId = maistryId,
            nameTamil = "மெக்கட்",
            nameEnglish = "Male Helper",
            dailyRate = 800,
        ),
        WageRole(
            id = maistryId + "-helper",
            maistryId = maistryId,
            nameTamil = "சித்தாள்",
            nameEnglish = "Helper",
            dailyRate = 500,
        ),
    )

    fun addSite(
        data: LedgerData,
        name: String,
        clientName: String? = null,
        location: String? = null,
    ): LedgerData {
        val site = Site(
            id = id("site"),
            name = required(name, "Site name"),
            clientName = optional(clientName),
            location = optional(location),
        )
        return data.copy(sites = data.sites + site)
    }

    fun updateSite(
        data: LedgerData,
        siteId: String,
        name: String,
        clientName: String? = null,
        location: String? = null,
        active: Boolean = true,
    ): LedgerData = data.copy(
        sites = data.sites.map { site ->
            if (site.id == siteId) {
                site.copy(
                    name = required(name, "Site name"),
                    clientName = optional(clientName),
                    location = optional(location),
                    active = active,
                )
            } else {
                site
            }
        },
    )

    fun setSiteActive(data: LedgerData, siteId: String, active: Boolean): LedgerData =
        data.copy(sites = data.sites.map { if (it.id == siteId) it.copy(active = active) else it })

    fun addMaistry(
        data: LedgerData,
        name: String,
        phone: String? = null,
        settlementDay: DayOfWeek = DayOfWeek.THURSDAY,
    ): LedgerData {
        val maistry = Maistry(
            id = id("maistry"),
            name = required(name, "Maistry name"),
            phone = optional(phone),
            settlementDay = settlementDay,
        )
        return data.copy(
            maistries = data.maistries + maistry,
            roles = data.roles + defaultRoles(maistry.id),
        )
    }

    fun updateMaistry(
        data: LedgerData,
        maistryId: String,
        name: String,
        phone: String? = null,
        settlementDay: DayOfWeek = DayOfWeek.THURSDAY,
        active: Boolean = true,
    ): LedgerData = data.copy(
        maistries = data.maistries.map { maistry ->
            if (maistry.id == maistryId) {
                maistry.copy(
                    name = required(name, "Maistry name"),
                    phone = optional(phone),
                    settlementDay = settlementDay,
                    active = active,
                )
            } else {
                maistry
            }
        },
    )

    fun setMaistryActive(data: LedgerData, maistryId: String, active: Boolean): LedgerData =
        data.copy(maistries = data.maistries.map { if (it.id == maistryId) it.copy(active = active) else it })

    fun addRole(
        data: LedgerData,
        maistryId: String,
        nameTamil: String,
        nameEnglish: String,
        dailyRate: Int,
    ): LedgerData {
        require(data.maistry(maistryId) != null) { "Unknown maistry" }
        require(dailyRate >= 0) { "Daily rate cannot be negative" }
        val role = WageRole(
            id = id("role"),
            maistryId = maistryId,
            nameTamil = required(nameTamil, "Tamil role name"),
            nameEnglish = required(nameEnglish, "English role name"),
            dailyRate = dailyRate,
        )
        return data.copy(roles = data.roles + role)
    }

    fun updateRole(
        data: LedgerData,
        roleId: String,
        nameTamil: String,
        nameEnglish: String,
        dailyRate: Int,
        active: Boolean = true,
    ): LedgerData {
        require(dailyRate >= 0) { "Daily rate cannot be negative" }
        return data.copy(
            roles = data.roles.map { role ->
                if (role.id == roleId) {
                    role.copy(
                        nameTamil = required(nameTamil, "Tamil role name"),
                        nameEnglish = required(nameEnglish, "English role name"),
                        dailyRate = dailyRate,
                        active = active,
                    )
                } else {
                    role
                }
            },
        )
    }

    fun setRoleActive(data: LedgerData, roleId: String, active: Boolean): LedgerData =
        data.copy(roles = data.roles.map { if (it.id == roleId) it.copy(active = active) else it })

    /**
     * Upsert the unique Date × Site × Maistry × Role row. An existing row keeps its
     * original rate and name snapshots, so editing a count cannot rewrite history.
     */
    fun upsertAttendance(
        data: LedgerData,
        date: LocalDate,
        siteId: String,
        maistryId: String,
        roleId: String,
        count: Double,
        note: String? = null,
    ): LedgerData {
        require(count.isFinite() && count >= 0.0) { "Attendance count must be finite and non-negative" }
        require(data.site(siteId) != null) { "Unknown site" }
        require(data.maistry(maistryId) != null) { "Unknown maistry" }
        val role = data.role(roleId) ?: error("Unknown role")
        require(role.maistryId == maistryId) { "Role belongs to another maistry" }
        val existing = data.attendanceEntries.firstOrNull {
            it.date == date && it.siteId == siteId && it.maistryId == maistryId && it.roleId == roleId
        }
        if (count == 0.0) {
            return if (existing == null) data else data.copy(
                attendanceEntries = data.attendanceEntries.filterNot { it.id == existing.id },
            )
        }
        val entry = if (existing != null) {
            existing.copy(count = count, note = optional(note))
        } else {
            AttendanceEntry(
                id = id("attendance"),
                date = date,
                siteId = siteId,
                maistryId = maistryId,
                roleId = roleId,
                roleNameSnapshot = role.nameEnglish,
                roleNameSnapshotTamil = role.nameTamil,
                roleNameSnapshotEnglish = role.nameEnglish,
                count = count,
                rateSnapshot = role.dailyRate,
                note = optional(note),
            )
        }
        val entries = if (existing == null) {
            data.attendanceEntries + entry
        } else {
            data.attendanceEntries.map { if (it.id == existing.id) entry else it }
        }
        return data.copy(attendanceEntries = entries)
    }

    /** Copy counts for the same site and maistry from the previous calendar day. */
    fun copyYesterday(
        data: LedgerData,
        date: LocalDate,
        siteId: String,
        maistryId: String,
    ): LedgerData {
        val source = data.attendanceEntries.filter {
            it.date == date.minusDays(1) && it.siteId == siteId && it.maistryId == maistryId
        }
        var result = data
        source.forEach { entry ->
            result = upsertAttendance(
                data = result,
                date = date,
                siteId = siteId,
                maistryId = maistryId,
                roleId = entry.roleId,
                count = entry.count,
                note = entry.note,
            )
        }
        return result
    }

    fun recordCash(
        data: LedgerData,
        maistryId: String,
        date: LocalDate,
        type: CashType,
        amount: Int,
        periodStart: LocalDate? = null,
        periodEnd: LocalDate? = null,
        note: String? = null,
    ): LedgerData {
        require(data.maistry(maistryId) != null) { "Unknown maistry" }
        require(amount > 0) { "Cash amount must be positive" }
        val transaction = CashTransaction(
            id = id("cash"),
            date = date,
            maistryId = maistryId,
            type = type,
            amount = amount,
            periodStart = periodStart,
            periodEnd = periodEnd,
            note = optional(note),
        )
        return data.copy(cashTransactions = data.cashTransactions + transaction)
    }

    fun setLanguage(data: LedgerData, language: AppLanguage): LedgerData =
        data.copy(settings = data.settings.copy(language = language))

    fun setDarkTheme(data: LedgerData, dark: Boolean): LedgerData =
        data.copy(settings = data.settings.copy(darkTheme = dark))

    /** Save the optional business/owner identity without requiring either field. */
    fun updateBusinessProfile(
        data: LedgerData,
        name: String?,
        phoneAddress: String?,
    ): LedgerData = data.copy(
        businessName = optional(name),
        businessContact = optional(phoneAddress),
    )
}
