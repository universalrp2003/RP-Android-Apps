package com.universalrp.rpastrology

import com.universalrp.rpastrology.engine.BtrSavedEvent
import com.universalrp.rpastrology.engine.ChartKey
import com.universalrp.rpastrology.engine.ChartProfile
import com.universalrp.rpastrology.engine.ProfileStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Owner 0.8.22: in-place profile edit keeps the id and migrates BTR events. */
class ProfileUpdateTest {

    private fun profile(
        id: Long,
        name: String = "Asha",
        dateIso: String = "1990-05-14",
        lat: Double = 10.7905,
        events: List<BtrSavedEvent> = emptyList()
    ) = ChartProfile(
        id = id, name = name, dateIso = dateIso, timeHms = "06:30:00",
        lat = lat, lon = 78.7047, placeLabel = "Tiruchirappalli",
        zoneId = "Asia/Kolkata", btrEvents = events
    )

    @Test
    fun updatePreservesIdAndOtherProfiles() {
        val a = profile(1L, "Asha")
        val b = profile(2L, "Ravi")
        val edited = profile(1L, "Asha Devi", dateIso = "1990-05-15")
        val next = ProfileStore.applyUpdate(listOf(a, b), 1L, edited)!!
        assertEquals(listOf(1L, 2L), next.map { it.id })
        assertEquals("Asha Devi", next[0].name)
        assertEquals(b, next[1])
    }

    @Test
    fun updateMigratesBtrEventsToNewChartKey() {
        val events = listOf(BtrSavedEvent("marriage", "12/06/2015"))
        val old = profile(7L, "Asha", events = events)
        val edited = profile(99L, "Asha Devi", dateIso = "1990-05-15")
        assertNotEquals(old.chartKey, edited.chartKey)

        val next = ProfileStore.applyUpdate(listOf(old), 7L, edited)!!.single()
        assertEquals(7L, next.id)
        assertEquals(events, next.btrEvents)
        assertEquals(ChartKey.of("Asha Devi", "1990-05-15", 10.7905, 78.7047), next.chartKey)
    }

    @Test
    fun updateWithUnknownIdReturnsNull() {
        assertNull(ProfileStore.applyUpdate(listOf(profile(1L)), 42L, profile(42L)))
    }
}
