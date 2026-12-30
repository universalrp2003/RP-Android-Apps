package com.universalrp.animalvoice

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class RegionalSpeciesTest {
    private val sample = """
        scientific_name,tamil_name,region
        Corvus splendens,வீட்டுக் காகம்,TN
        Pavo cristatus,மயில்,TN
        Leiothrix lutea,செம்மூக்குச் சிரிப்பான்,IN

        broken line without commas
        Corvus splendens,duplicate row,TN
        Unknown region species,மர்மம்,XX
    """.trimIndent()

    @Test fun csvParsingSkipsHeaderBlanksMalformedAndDuplicates() {
        val entries = RegionalSpecies.parseCsv(sample)
        assertEquals(3, entries.size)
        assertEquals("வீட்டுக் காகம்", entries[0].tamilName)
        assertEquals(RegionalSpecies.Region.TAMIL_NADU, entries[0].region)
        assertEquals(RegionalSpecies.Region.INDIA, entries[2].region)
    }

    @Test fun lookupIsCaseInsensitiveAndUnknownSpeciesMiss() {
        val entries = RegionalSpecies.parseCsv(sample)
        assertEquals("மயில்", RegionalSpecies.entryFor(entries, "  pavo CRISTATUS ")?.tamilName)
        assertNull(RegionalSpecies.entryFor(entries, "Corvus corax"))
        assertNull(RegionalSpecies.entryFor(entries, ""))
    }

    @Test fun regionTagsDriveFilterMatching() {
        val entries = RegionalSpecies.parseCsv(sample)
        val tn = RegionalSpecies.entryFor(entries, "Pavo cristatus")!!
        val india = RegionalSpecies.entryFor(entries, "Leiothrix lutea")!!
        assertTrue(RegionalSpecies.matches(tn, RegionalSpecies.RegionFilter.TAMIL_NADU))
        assertTrue(RegionalSpecies.matches(tn, RegionalSpecies.RegionFilter.INDIA))
        assertTrue(RegionalSpecies.matches(tn, RegionalSpecies.RegionFilter.ALL))
        assertFalse(RegionalSpecies.matches(india, RegionalSpecies.RegionFilter.TAMIL_NADU))
        assertTrue(RegionalSpecies.matches(india, RegionalSpecies.RegionFilter.INDIA))
        assertTrue(RegionalSpecies.isRegional(entries, "Corvus corax", RegionalSpecies.RegionFilter.ALL))
        assertFalse(RegionalSpecies.isRegional(entries, "Corvus corax", RegionalSpecies.RegionFilter.INDIA))
    }

    @Test fun badPreferenceFallsBackToAll() {
        assertEquals(RegionalSpecies.RegionFilter.ALL, RegionalSpecies.RegionFilter.fromPref(null))
        assertEquals(RegionalSpecies.RegionFilter.ALL, RegionalSpecies.RegionFilter.fromPref("everywhere"))
        assertEquals(RegionalSpecies.RegionFilter.INDIA, RegionalSpecies.RegionFilter.fromPref("india"))
        assertEquals(RegionalSpecies.RegionFilter.TAMIL_NADU, RegionalSpecies.RegionFilter.fromPref("tamilnadu"))
    }

    @Test fun bundledDictionaryCoversCommonRegionalSpecies() {
        val file = listOf(
            File("src/main/assets/tamil_species.csv"),
            File("animalvoice/app/src/main/assets/tamil_species.csv"),
        ).firstOrNull { it.isFile } ?: throw AssertionError("tamil_species.csv not found from ${File("").absolutePath}")
        val entries = RegionalSpecies.parseCsv(file.readText(Charsets.UTF_8))
        assertTrue("expected at least 150 entries, found ${entries.size}", entries.size >= 150)
        assertEquals("வீட்டுக் காகம்", RegionalSpecies.entryFor(entries, "Corvus splendens")?.tamilName)
        assertEquals("மயில்", RegionalSpecies.entryFor(entries, "Pavo cristatus")?.tamilName)
        assertEquals(RegionalSpecies.Region.TAMIL_NADU, RegionalSpecies.entryFor(entries, "Eudynamys scolopaceus")?.region)
        assertEquals("தேரை", RegionalSpecies.entryFor(entries, "Duttaphrynus melanostictus")?.tamilName)
        assertEquals("பச்சைத் தவளை", RegionalSpecies.entryFor(entries, "Hoplobatrachus tigerinus")?.tamilName)
    }

    @Test fun presentationUsesDictionaryForTamilDisplayBadgeAndCaveat() {
        SpeciesPresentation.registerRegionalNames(RegionalSpecies.parseCsv(sample))
        assertEquals("மயில் (Pavo cristatus)", SpeciesPresentation.display("Pavo cristatus", "Indian Peafowl", true))
        assertEquals("Indian Peafowl (Pavo cristatus)", SpeciesPresentation.display("Pavo cristatus", "Indian Peafowl", false))
        // Hardcoded names keep priority over the dictionary.
        assertEquals("வீட்டுக் காகம் (Corvus splendens)", SpeciesPresentation.display("Corvus splendens", "House Crow", true))
        assertEquals("தமிழ்நாடு / தென்னிந்தியா", SpeciesPresentation.regionBadge("Pavo cristatus", RegionalSpecies.RegionFilter.TAMIL_NADU, true))
        assertEquals("India", SpeciesPresentation.regionBadge("Leiothrix lutea", RegionalSpecies.RegionFilter.INDIA, false))
        assertNull(SpeciesPresentation.regionBadge("Pavo cristatus", RegionalSpecies.RegionFilter.ALL, true))
        assertNull(SpeciesPresentation.regionBadge("Leiothrix lutea", RegionalSpecies.RegionFilter.TAMIL_NADU, false))
        assertNotNull(SpeciesPresentation.regionalCaveat("Corvus corax", RegionalSpecies.RegionFilter.INDIA, false))
        assertNull(SpeciesPresentation.regionalCaveat("Pavo cristatus", RegionalSpecies.RegionFilter.TAMIL_NADU, true))
        assertNull(SpeciesPresentation.regionalCaveat("Corvus corax", RegionalSpecies.RegionFilter.ALL, false))
        assertTrue(SpeciesPresentation.isRegionalMatch("Pavo cristatus", RegionalSpecies.RegionFilter.INDIA))
        assertFalse(SpeciesPresentation.isRegionalMatch("Corvus corax", RegionalSpecies.RegionFilter.INDIA))
    }
}
