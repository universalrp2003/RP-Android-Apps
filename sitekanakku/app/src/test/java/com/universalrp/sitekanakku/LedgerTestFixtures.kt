package com.universalrp.sitekanakku

import java.time.DayOfWeek
import java.time.LocalDate

internal object LedgerTestFixtures {
    val start: LocalDate = LocalDate.of(2027, 1, 7) // Thursday

    fun baseData(): LedgerData = LedgerData(
        sites = listOf(
            Site("site-a", "Siddiq Site", clientName = "Client A", location = "Trichy"),
            Site("site-b", "Anna Site"),
        ),
        maistries = listOf(
            Maistry("maistry-1", "Sivasamy Maistry", phone = "9999999999", settlementDay = DayOfWeek.THURSDAY),
            Maistry("maistry-2", "Murugan Maistry", settlementDay = DayOfWeek.FRIDAY),
        ),
        roles = LedgerActions.defaultRoles("maistry-1") + LedgerActions.defaultRoles("maistry-2"),
    )

    fun attendance(
        data: LedgerData,
        date: LocalDate,
        count: Double,
        siteId: String = "site-a",
        maistryId: String = "maistry-1",
        roleIndex: Int = 0,
    ): LedgerData {
        val role = data.rolesFor(maistryId)[roleIndex]
        return LedgerActions.upsertAttendance(data, date, siteId, maistryId, role.id, count)
    }

    fun withMasonRate(rate: Int): LedgerData {
        val data = baseData()
        return data.copy(
            roles = data.roles.map { role ->
                if (role.id == "maistry-1-mason") role.copy(dailyRate = rate) else role
            },
        )
    }
}
