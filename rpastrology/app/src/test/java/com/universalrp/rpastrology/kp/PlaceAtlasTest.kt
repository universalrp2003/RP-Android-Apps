package com.universalrp.rpastrology.kp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class PlaceAtlasTest {

    @Test
    fun legacyPresetCoordinatesPreserved() {
        val pallapatti = PlaceAtlas.byNameEn("Pallapatti")!!
        assertEquals(10.716667, pallapatti.lat, 0.0)
        assertEquals(77.883333, pallapatti.lon, 0.0)
        assertEquals("Asia/Kolkata", pallapatti.zoneId)
        val dindigul = PlaceAtlas.byNameEn("Dindigul")!!
        assertEquals(10.366667, dindigul.lat, 0.0)
        assertEquals(77.966667, dindigul.lon, 0.0)
    }

    @Test
    fun allEntriesSane() {
        val names = HashSet<String>()
        for (place in PlaceAtlas.PLACES) {
            assertTrue("lat range ${place.nameEn}", place.lat in -90.0..90.0)
            assertTrue("lon range ${place.nameEn}", place.lon in -180.0..180.0)
            ZoneId.of(place.zoneId) // must parse
            assertTrue("unique ${place.nameEn}", names.add(place.nameEn))
        }
        assertTrue("atlas is substantial", PlaceAtlas.PLACES.size >= 150)
    }

    @Test
    fun searchEnglishAndTamil() {
        assertEquals("Pallapatti", PlaceAtlas.search("pallapatti").first().nameEn)
        assertTrue(PlaceAtlas.search("CHENNAI").any { it.nameEn == "Chennai" })
        assertTrue(PlaceAtlas.search("பள்ளப்பட்டி").any { it.nameEn == "Pallapatti" })
        assertTrue(PlaceAtlas.search("திண்டுக்கல்").any { it.nameEn == "Dindigul" })
        assertTrue(PlaceAtlas.search("").isEmpty())
        assertTrue(PlaceAtlas.search("zzzz").isEmpty())
    }

    @Test
    fun nearestMatchesPastedPallapattiPin() {
        val near = PlaceAtlas.nearest(10.7236858, 77.8915704)
        assertEquals("Pallapatti", near?.nameEn)
        assertEquals(null, PlaceAtlas.nearest(0.0, -150.0))
    }

    @Test
    fun timezoneInference() {
        assertEquals("Asia/Kolkata", PlaceAtlas.inferZoneId(10.72, 77.89).id)
        assertEquals("Asia/Tokyo", PlaceAtlas.inferZoneId(35.68, 139.69).id)
        assertEquals("Asia/Colombo", PlaceAtlas.inferZoneId(6.93, 79.86).id)
        assertEquals("-10:00", PlaceAtlas.inferZoneId(0.0, -150.0).id)
    }

    @Test
    fun referencePlacesPresent() {
        // Places named in the spec test vectors / owner screenshots.
        assertNotNull(PlaceAtlas.byNameEn("Lalgudi"))
        assertNotNull(PlaceAtlas.byNameEn("Vedasandur"))
        assertNotNull(PlaceAtlas.byNameEn("Palani"))
    }
}
