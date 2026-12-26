package com.universalrp.rpastrology.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Offline JSON backup/restore round-trip (owner 0.7.0 upgrade D). */
class ProfileJsonBackupTest {

    private val profile = ChartProfile(
        id = 42L,
        name = "Test Native",
        dateIso = "1990-05-01",
        timeHms = "07:30:00",
        lat = 10.7905,
        lon = 78.7047,
        placeLabel = "Tiruchirappalli",
        zoneId = "Asia/Kolkata"
    )

    @Test
    fun backupRoundTripPreservesProfilesAndSettings() {
        val settings = AstrologySettings(
            ayanamsa = AyanamsaMode.RAMAN,
            yearDays = 365.25,
            defaultLat = 13.0827,
            defaultLon = 80.2707
        )
        val text = ProfileJson.encodeBackup(listOf(profile), settings)
        val decoded = ProfileJson.decodeBackup(text)
        assertNotNull(decoded)
        val (profiles, restored) = decoded!!
        assertEquals(1, profiles.size)
        assertEquals("Test Native", profiles[0].name)
        assertEquals(AyanamsaMode.RAMAN, restored.ayanamsa)
        assertEquals(365.25, restored.yearDays, 0.0)
        assertEquals(13.0827, restored.defaultLat, 0.0)
    }

    @Test
    fun legacyBareArrayDecodesWithDefaultSettings() {
        val text = ProfileJson.encode(listOf(profile))
        val decoded = ProfileJson.decodeBackup(text)
        assertNotNull(decoded)
        assertEquals(1, decoded!!.first.size)
        assertEquals(AstrologySettings.DEFAULT, decoded.second)
        assertTrue(text.startsWith("["))
    }
}
