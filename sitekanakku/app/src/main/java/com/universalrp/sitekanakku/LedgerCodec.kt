package com.universalrp.sitekanakku

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate

/** Versioned JSON used both for the atomic on-device store and SAF backup/restore. */
object LedgerCodec {
    private const val SCHEMA_VERSION = 1

    fun encode(data: LedgerData): String {
        val root = JSONObject()
        root.put("app", "sitekanakku")
        root.put("schemaVersion", SCHEMA_VERSION)
        root.put("settings", JSONObject()
            .put("language", data.settings.language.name)
            .put("darkTheme", data.settings.darkTheme))
        root.put("businessName", data.businessName)
        root.put("businessContact", data.businessContact)
        root.put("sites", JSONArray().apply {
            data.sites.forEach { site ->
                put(JSONObject()
                    .put("id", site.id)
                    .put("name", site.name)
                    .put("clientName", site.clientName)
                    .put("location", site.location)
                    .put("active", site.active))
            }
        })
        root.put("maistries", JSONArray().apply {
            data.maistries.forEach { maistry ->
                put(JSONObject()
                    .put("id", maistry.id)
                    .put("name", maistry.name)
                    .put("phone", maistry.phone)
                    .put("settlementDay", maistry.settlementDay.name)
                    .put("active", maistry.active))
            }
        })
        root.put("roles", JSONArray().apply {
            data.roles.forEach { role ->
                put(JSONObject()
                    .put("id", role.id)
                    .put("maistryId", role.maistryId)
                    .put("nameTamil", role.nameTamil)
                    .put("nameEnglish", role.nameEnglish)
                    .put("dailyRate", role.dailyRate)
                    .put("active", role.active))
            }
        })
        root.put("attendanceEntries", JSONArray().apply {
            data.attendanceEntries.forEach { entry ->
                put(JSONObject()
                    .put("id", entry.id)
                    .put("date", entry.date.toString())
                    .put("siteId", entry.siteId)
                    .put("maistryId", entry.maistryId)
                    .put("roleId", entry.roleId)
                    .put("roleNameSnapshot", entry.roleNameSnapshot)
                    .put("roleNameSnapshotTamil", entry.roleNameSnapshotTamil)
                    .put("roleNameSnapshotEnglish", entry.roleNameSnapshotEnglish)
                    .put("count", entry.count)
                    .put("rateSnapshot", entry.rateSnapshot)
                    .put("note", entry.note))
            }
        })
        root.put("cashTransactions", JSONArray().apply {
            data.cashTransactions.forEach { transaction ->
                put(JSONObject()
                    .put("id", transaction.id)
                    .put("date", transaction.date.toString())
                    .put("maistryId", transaction.maistryId)
                    .put("type", transaction.type.name)
                    .put("amount", transaction.amount)
                    .put("periodStart", transaction.periodStart?.toString())
                    .put("periodEnd", transaction.periodEnd?.toString())
                    .put("note", transaction.note))
            }
        })
        return root.toString(2)
    }

    fun decode(text: String): LedgerData {
        val root = JSONObject(text)
        require(root.optString("app", "sitekanakku") == "sitekanakku") { "Not a Site Ledger backup" }
        require(root.optInt("schemaVersion", SCHEMA_VERSION) == SCHEMA_VERSION) { "Unsupported backup version" }
        val settingsObject = root.optJSONObject("settings")
        val settings = LedgerSettings(
            language = AppLanguage.valueOf(settingsObject?.optString("language", "TAMIL") ?: "TAMIL"),
            darkTheme = settingsObject?.optBoolean("darkTheme", false) ?: false,
        )
        val sites = array(root, "sites").toList { item ->
            Site(
                id = requiredString(item, "id"),
                name = requiredString(item, "name"),
                clientName = optionalString(item, "clientName"),
                location = optionalString(item, "location"),
                active = item.optBoolean("active", true),
            )
        }
        val maistries = array(root, "maistries").toList { item ->
            Maistry(
                id = requiredString(item, "id"),
                name = requiredString(item, "name"),
                phone = optionalString(item, "phone"),
                settlementDay = DayOfWeek.valueOf(requiredString(item, "settlementDay")),
                active = item.optBoolean("active", true),
            )
        }
        val roles = array(root, "roles").toList { item ->
            WageRole(
                id = requiredString(item, "id"),
                maistryId = requiredString(item, "maistryId"),
                nameTamil = requiredString(item, "nameTamil"),
                nameEnglish = requiredString(item, "nameEnglish"),
                dailyRate = item.getInt("dailyRate"),
                active = item.optBoolean("active", true),
            )
        }
        val attendance = array(root, "attendanceEntries").toList { item ->
            AttendanceEntry(
                id = requiredString(item, "id"),
                date = LocalDate.parse(requiredString(item, "date")),
                siteId = requiredString(item, "siteId"),
                maistryId = requiredString(item, "maistryId"),
                roleId = requiredString(item, "roleId"),
                roleNameSnapshot = requiredString(item, "roleNameSnapshot"),
                roleNameSnapshotTamil = optionalString(item, "roleNameSnapshotTamil"),
                roleNameSnapshotEnglish = optionalString(item, "roleNameSnapshotEnglish"),
                count = item.getDouble("count"),
                rateSnapshot = item.getInt("rateSnapshot"),
                note = optionalString(item, "note"),
            )
        }
        val cash = array(root, "cashTransactions").toList { item ->
            CashTransaction(
                id = requiredString(item, "id"),
                date = LocalDate.parse(requiredString(item, "date")),
                maistryId = requiredString(item, "maistryId"),
                type = CashType.valueOf(requiredString(item, "type")),
                amount = item.getInt("amount"),
                periodStart = optionalDate(item, "periodStart"),
                periodEnd = optionalDate(item, "periodEnd"),
                note = optionalString(item, "note"),
            )
        }
        val data = LedgerData(
            sites = sites,
            maistries = maistries,
            roles = roles,
            attendanceEntries = attendance,
            cashTransactions = cash,
            settings = settings,
            businessName = optionalString(root, "businessName"),
            businessContact = optionalString(root, "businessContact"),
        )
        validate(data)
        return data
    }

    private fun array(root: JSONObject, name: String): JSONArray = root.optJSONArray(name) ?: JSONArray()

    private inline fun <T> JSONArray.toList(convert: (JSONObject) -> T): List<T> {
        val result = mutableListOf<T>()
        for (index in 0 until length()) {
            result += convert(getJSONObject(index))
        }
        return result
    }

    private fun requiredString(objectValue: JSONObject, name: String): String {
        require(!objectValue.isNull(name)) { "Missing $name" }
        return objectValue.getString(name)
    }

    private fun optionalString(objectValue: JSONObject, name: String): String? {
        if (objectValue.isNull(name)) return null
        return objectValue.getString(name).ifEmpty { null }
    }

    private fun optionalDate(objectValue: JSONObject, name: String): LocalDate? =
        optionalString(objectValue, name)?.let { LocalDate.parse(it) }

    private fun validate(data: LedgerData) {
        requireUnique(data.sites.map { it.id }, "site")
        requireUnique(data.maistries.map { it.id }, "maistry")
        requireUnique(data.roles.map { it.id }, "role")
        requireUnique(data.attendanceEntries.map { it.id }, "attendance")
        requireUnique(data.cashTransactions.map { it.id }, "cash transaction")
        val siteIds = data.sites.map { it.id }.toSet()
        val maistryIds = data.maistries.map { it.id }.toSet()
        val roleIds = data.roles.map { it.id }.toSet()
        val roleOwners = data.roles.associate { it.id to it.maistryId }
        data.roles.forEach { require(it.maistryId in maistryIds) { "Role references an unknown maistry" } }
        val attendanceKeys = mutableSetOf<String>()
        data.attendanceEntries.forEach { entry ->
            require(entry.siteId in siteIds) { "Attendance references an unknown site" }
            require(entry.maistryId in maistryIds) { "Attendance references an unknown maistry" }
            require(entry.roleId in roleIds) { "Attendance references an unknown role" }
            require(roleOwners[entry.roleId] == entry.maistryId) {
                "Attendance role belongs to another maistry"
            }
            val key = listOf(entry.date.toString(), entry.siteId, entry.maistryId, entry.roleId).joinToString("|")
            require(attendanceKeys.add(key)) { "Duplicate attendance row for date, site, maistry and role" }
        }
        data.cashTransactions.forEach { require(it.maistryId in maistryIds) { "Cash references an unknown maistry" } }
    }

    private fun requireUnique(values: List<String>, label: String) {
        require(values.size == values.toSet().size) { "Duplicate $label id" }
    }
}
