package com.universalrp.sitekanakku

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

class LedgerCodecTest {
    @Test
    fun jsonBackupRoundTripPreservesTheWholeLedger() {
        var data = LedgerTestFixtures.baseData()
        data = LedgerTestFixtures.attendance(data, LedgerTestFixtures.start, 2.5)
        data = LedgerActions.recordCash(
            data,
            "maistry-1",
            LedgerTestFixtures.start.plusDays(1),
            CashType.ADVANCE,
            500,
            LedgerTestFixtures.start,
            LedgerTestFixtures.start.plusDays(6),
            "morning",
        )
        data = LedgerActions.setLanguage(data, AppLanguage.ENGLISH)
        data = LedgerActions.setDarkTheme(data, true)
        data = LedgerActions.updateBusinessProfile(data, "Acme Constructions", "9999999999 · Trichy")

        val decoded = LedgerCodec.decode(LedgerCodec.encode(data))
        assertEquals(data, decoded)
        assertEquals("Acme Constructions", decoded.businessName)
        assertEquals("9999999999 · Trichy", decoded.businessContact)
        assertTrue(LedgerCodec.encode(decoded).contains("attendanceEntries"))
    }

    @Test
    fun businessProfileIsOptionalTrimmedAndClearable() {
        val saved = LedgerActions.updateBusinessProfile(
            LedgerTestFixtures.baseData(),
            "  Acme Constructions  ",
            "  9999999999  ",
        )
        assertEquals("Acme Constructions", saved.businessName)
        assertEquals("9999999999", saved.businessContact)

        val cleared = LedgerActions.updateBusinessProfile(saved, " ", "")
        assertEquals(null, cleared.businessName)
        assertEquals(null, cleared.businessContact)
    }

    @Test
    fun legacyBackupWithoutBusinessProfileStillDecodes() {
        val legacy = org.json.JSONObject(LedgerCodec.encode(LedgerTestFixtures.baseData()))
        legacy.remove("businessName")
        legacy.remove("businessContact")

        val decoded = LedgerCodec.decode(legacy.toString())
        assertEquals(null, decoded.businessName)
        assertEquals(null, decoded.businessContact)
        assertEquals(LedgerTestFixtures.baseData(), decoded)
    }

    @Test
    fun requestedCustomRolePresetsAreBilingual() {
        assertEquals(
            listOf("Carpenter", "Centering", "Electrician", "Plumber", "Painter"),
            LedgerActions.additionalRolePresets.map { it.nameEnglish },
        )
        assertEquals(
            listOf("தச்சர்", "சென்டரிங்", "எலக்ட்ரீஷியன்", "பிளம்பர்", "பெயிண்டர்"),
            LedgerActions.additionalRolePresets.map { it.nameTamil },
        )
    }

    @Test
    fun newMaistryGetsEditablePresetRoles() {
        val data = LedgerActions.addMaistry(LedgerTestFixtures.baseData(), "New Maistry", settlementDay = DayOfWeek.THURSDAY)
        val maistry = data.maistries.last()
        val roles = data.rolesFor(maistry.id)
        assertEquals(3, roles.size)
        assertEquals(1100, roles[0].dailyRate)
        assertEquals(800, roles[1].dailyRate)
        assertEquals(500, roles[2].dailyRate)
        val edited = LedgerActions.updateRole(data, roles[0].id, "கொத்தனார்", "Mason", 1200)
        assertEquals(1200, edited.role(roles[0].id)!!.dailyRate)
    }
}
