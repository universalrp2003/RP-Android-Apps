package com.universalrp.rpastrology.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileJsonTest {

    private val sample = listOf(
        ChartProfile(
            id = 1735123456789L,
            name = "ரமேஷ் \"மாஸ்டர்\"\nline2",
            dateIso = "1981-08-13",
            timeHms = "12:26:30",
            lat = 10.7236858,
            lon = 77.8915704,
            placeLabel = "பள்ளப்பட்டி",
            zoneId = "Asia/Kolkata"
        ),
        ChartProfile(
            id = 1735123456790L,
            name = "Sydney made-up",
            dateIso = "2000-01-01",
            timeHms = "00:00:00",
            lat = -33.8688,
            lon = 151.2093,
            placeLabel = "Sydney",
            zoneId = "Australia/Sydney"
        )
    )

    @Test
    fun roundTrip() {
        val decoded = ProfileJson.decode(ProfileJson.encode(sample))
        assertEquals(sample, decoded)
    }

    @Test
    fun emptyListRoundTrip() {
        assertEquals("[]", ProfileJson.encode(emptyList()))
        assertTrue(ProfileJson.decode("[]").isEmpty())
        assertTrue(ProfileJson.decode("").isEmpty())
    }

    @Test
    fun garbageDecodesToEmpty() {
        assertTrue(ProfileJson.decode("not json at all").isEmpty())
        assertTrue(ProfileJson.decode("{}").isEmpty())
        assertTrue(ProfileJson.decode("[{\"name\":\"no coords\"}]").isEmpty())
        assertTrue(ProfileJson.decode("[{\"lat\":10.5").isEmpty())
    }

    @Test
    fun badEntriesSkippedGoodOnesKept() {
        val json = """[{"id":1,"name":"Good","date":"1981-08-13","time":"12:26:30","lat":10.5,"lon":77.5,"place":"X","zone":"Asia/Kolkata"},""" +
            """{"id":2,"name":"BadDate","date":"13/08/1981","lat":10.5,"lon":77.5},""" +
            """{"id":3,"name":"BadLat","date":"1981-08-13","lat":999.0,"lon":77.5}]"""
        val decoded = ProfileJson.decode(json)
        assertEquals(1, decoded.size)
        assertEquals("Good", decoded[0].name)
        assertEquals(1L, decoded[0].id)
    }

    @Test
    fun defaultsForMissingFields() {
        val decoded = ProfileJson.decode(
            """[{"lat":10.5,"lon":77.5,"date":"1981-08-13"}]"""
        )
        assertEquals(1, decoded.size)
        assertEquals("", decoded[0].name)
        assertEquals("00:00:00", decoded[0].timeHms)
        assertEquals("", decoded[0].placeLabel)
        assertEquals("Asia/Kolkata", decoded[0].zoneId)
    }
}
