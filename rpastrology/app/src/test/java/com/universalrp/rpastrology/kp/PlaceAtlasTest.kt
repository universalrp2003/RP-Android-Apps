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
    fun rowKeyFoldsCaseSpacingAndRounding() {
        // Same place, different spelling of the name/coords (owner 0.8.18:
        // the picker listed பள்ளப்பட்டி and திண்டுக்கல் two or three times).
        val a = Place("Pallapatti", "பள்ளப்பட்டி", 10.716667, 77.883333, "Asia/Kolkata")
        val b = Place("  pallapatti ", "பள்ளப்பட்டி", 10.7166, 77.8834, "Asia/Kolkata")
        assertEquals(PlaceAtlas.rowKey(a), PlaceAtlas.rowKey(b))
        // A different town at a nearby-but-distinct point stays separate.
        val other = Place("Dindigul", "திண்டுக்கல்", 10.366667, 77.966667, "Asia/Kolkata")
        assertTrue(PlaceAtlas.rowKey(a) != PlaceAtlas.rowKey(other))
        // A profile saved with the Tamil label shares the coordinates but not
        // the English name, so it folds in by point, not by rowKey.
        val tamilOnly = Place("பள்ளப்பட்டி", "பள்ளப்பட்டி", 10.7167, 77.8833, "Asia/Kolkata")
        assertTrue(PlaceAtlas.rowKey(a) != PlaceAtlas.rowKey(tamilOnly))
        assertEquals(PlaceAtlas.pointKey(a.lat, a.lon), PlaceAtlas.pointKey(tamilOnly.lat, tamilOnly.lon))
        assertEquals(
            listOf("Pallapatti"),
            PlaceAtlas.dedupeRows(listOf(a, tamilOnly)).map { it.nameEn }
        )
    }

    @Test
    fun dedupeRowsCoversCurrentSavedAndFrequent() {
        val current = PlaceAtlas.byNameEn("Pallapatti")!!
        val dindigul = PlaceAtlas.byNameEn("Dindigul")!!
        val seen = mutableSetOf<String>()
        // current place → saved profile places → frequent defaults
        val saved = listOf(
            Place("Pallapatti", "பள்ளப்பட்டி", 10.716667, 77.883333, "Asia/Kolkata"),
            Place("Dindigul", "திண்டுக்கல்", 10.366667, 77.966667, "Asia/Kolkata")
        )
        val frequent = listOf(current, dindigul, PlaceAtlas.byNameEn("Chennai")!!)
        val pinned = PlaceAtlas.dedupeRows(listOf(current) + saved, seen)
        val frequentRows = PlaceAtlas.dedupeRows(frequent, seen)
        // Pallapatti is current AND saved AND frequently used: it is printed
        // once. Dindigul is a genuinely different place and survives.
        assertEquals(listOf("Pallapatti", "Dindigul"), pinned.map { it.nameEn })
        assertEquals(listOf("Chennai"), frequentRows.map { it.nameEn })
    }

    @Test
    fun searchNeverRepeatsAPlace() {
        // "a" hits most of the atlas; every row must be distinct by key and
        // every result must really contain the query in English or Tamil.
        val rows = PlaceAtlas.search("a", 40)
        assertTrue(rows.isNotEmpty())
        assertEquals(rows.size, rows.map { PlaceAtlas.rowKey(it) }.toSet().size)
        assertEquals(rows.size, rows.map { it.nameEn }.toSet().size)
        rows.forEach { place ->
            assertTrue(place.nameEn.lowercase().contains("a") || place.nameTa.contains("a"))
        }
        // Case-insensitive on both sides of the Tamil/Latin divide.
        assertEquals(PlaceAtlas.search("MADURAI").map { it.nameEn }, PlaceAtlas.search("madurai").map { it.nameEn })
    }

    @Test
    fun referencePlacesPresent() {
        // Places named in the spec test vectors / owner screenshots.
        assertNotNull(PlaceAtlas.byNameEn("Lalgudi"))
        assertNotNull(PlaceAtlas.byNameEn("Vedasandur"))
        assertNotNull(PlaceAtlas.byNameEn("Palani"))
    }
}
