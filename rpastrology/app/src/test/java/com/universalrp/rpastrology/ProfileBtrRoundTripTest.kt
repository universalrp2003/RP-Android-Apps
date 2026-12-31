package com.universalrp.rpastrology

import com.universalrp.rpastrology.engine.BtrSavedEvent
import com.universalrp.rpastrology.engine.ChartKey
import com.universalrp.rpastrology.engine.ChartProfile
import com.universalrp.rpastrology.engine.ProfileJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Owner 0.8.19: BTR events persist per saved profile and reload intact. */
class ProfileBtrRoundTripTest {

    private fun profile(id: Long, name: String, events: List<BtrSavedEvent>) = ChartProfile(
        id = id, name = name, dateIso = "1990-05-14", timeHms = "06:30:00",
        lat = 10.7905, lon = 78.7047, placeLabel = "Tiruchirappalli",
        zoneId = "Asia/Kolkata", btrEvents = events
    )

    @Test
    fun btrEventsRoundTripPerProfile() {
        val a = profile(
            1L, "Asha",
            listOf(
                BtrSavedEvent("marriage", "12/06/2015", negative = false),
                BtrSavedEvent("job_change", "03/11/2018", negative = true)
            )
        )
        val b = profile(2L, "Ravi", listOf(BtrSavedEvent("child", "22/01/2020")))
        val decoded = ProfileJson.decode(ProfileJson.encode(listOf(a, b)))

        assertEquals(2, decoded.size)
        assertEquals(a.btrEvents, decoded[0].btrEvents)
        assertEquals(b.btrEvents, decoded[1].btrEvents)
    }

    @Test
    fun profileWithoutEventsStaysByteIdenticalToLegacyFormat() {
        val plain = profile(3L, "Meena", emptyList())
        val json = ProfileJson.encode(listOf(plain))
        assertTrue("no btr key when empty", !json.contains("\"btr\""))
        assertEquals(emptyList<BtrSavedEvent>(), ProfileJson.decode(json)[0].btrEvents)
    }

    @Test
    fun malformedBtrRowsAreSkippedNotFatal() {
        val json = "[{\"id\":4,\"name\":\"X\",\"date\":\"1990-05-14\",\"time\":\"06:30:00\"," +
            "\"lat\":10.79,\"lon\":78.70,\"place\":\"\",\"zone\":\"Asia/Kolkata\"," +
            "\"btr\":[{\"kind\":\"marriage\",\"date\":\"01/01/2000\",\"neg\":true},{\"kind\":5},\"junk\"]}]"
        val events = ProfileJson.decode(json)[0].btrEvents
        assertEquals(listOf(BtrSavedEvent("marriage", "01/01/2000", true)), events)
    }

    @Test
    fun chartKeyIgnoresTimeAndNormalisesName() {
        val k1 = ChartKey.of("  Asha ", "1990-05-14", 10.7905, 78.7047)
        val k2 = ChartKey.of("asha", "1990-05-14", 10.79050001, 78.7047)
        assertEquals(k1, k2)
        assertTrue(k1 != ChartKey.of("asha", "1990-05-15", 10.7905, 78.7047))
    }
}
