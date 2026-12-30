package com.universalrp.animalvoice

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FieldJournalTest {
    private fun tempFile(): File = File(Files.createTempDirectory("field-journal-test").toFile(), "field-journal.json")

    private fun entry(
        id: String = "e1",
        timestamp: Long = 1_700_000_000_000L,
        commonName: String = "House Crow",
        note: String = "",
    ) = FieldJournal.Entry(
        id = id,
        timestamp = timestamp,
        commonName = commonName,
        scientificName = "Corvus splendens",
        tamilName = "வீட்டுக் காகம்",
        score = 0.91f,
        callHintEn = "harsh, repeated bursts",
        callHintTa = "கரகரப்பான மீண்டும் மீண்டும் வரும் ஒலிகள்",
        note = note,
    )

    @Test fun addLoadDeleteAndClearRoundTripThroughFile() {
        val file = tempFile()
        FieldJournal.add(file, entry(id = "older", timestamp = 1_699_000_000_000L))
        val saved = FieldJournal.add(file, entry(id = "newer", timestamp = 1_700_000_000_000L, note = "near the tank"))
        assertEquals(listOf("newer", "older"), saved.map { it.id })
        assertEquals(saved, FieldJournal.load(file))
        assertFalse(File(file.parentFile, file.name + ".tmp").exists())

        val afterDelete = FieldJournal.delete(file, "newer")
        assertEquals(listOf("older"), afterDelete.map { it.id })
        assertEquals(afterDelete, FieldJournal.load(file))

        FieldJournal.clear(file)
        assertEquals(emptyList<FieldJournal.Entry>(), FieldJournal.load(file))
    }

    @Test fun serializationEscapesSpecialCharactersAndParsesBack() {
        val original = entry(
            id = "e\"1",
            commonName = "A \"quoted\"\nname\\test",
            note = "line one\nline \"two\"",
        )
        val parsed = FieldJournal.parse(FieldJournal.serialize(listOf(original)))
        assertEquals(1, parsed.size)
        assertEquals(original.id, parsed[0].id)
        assertEquals(original.commonName, parsed[0].commonName)
        assertEquals(original.scientificName, parsed[0].scientificName)
        assertEquals(original.tamilName, parsed[0].tamilName)
        assertEquals(original.timestamp, parsed[0].timestamp)
        assertEquals(original.score.toDouble(), parsed[0].score.toDouble(), 0.000001)
        assertEquals(original.callHintEn, parsed[0].callHintEn)
        assertEquals(original.callHintTa, parsed[0].callHintTa)
        assertEquals(original.note, parsed[0].note)
    }

    @Test fun saveCapsAt500EntriesKeepingNewestFirst() {
        val file = tempFile()
        val entries = (504 downTo 0).map { entry(id = "e$it") }
        FieldJournal.save(file, entries)
        val loaded = FieldJournal.load(file)
        assertEquals(FieldJournal.MAX_ENTRIES, loaded.size)
        assertEquals("e504", loaded.first().id)
        assertEquals("e5", loaded.last().id)
    }

    @Test fun corruptJournalLoadsEmptyAndBlankIdsAreIgnored() {
        val file = tempFile()
        file.writeText("{not json", Charsets.UTF_8)
        assertEquals(emptyList<FieldJournal.Entry>(), FieldJournal.load(file))

        val parsed = FieldJournal.parse(
            """{"entries":[{"id":"","common":"No id"},{"id":"kept","timestamp":1700000000000,"common":"House Crow","scientific":"Corvus splendens","tamil":"வீட்டுக் காகம்","score":0.5,"hintEn":"harsh","hintTa":"கரகரப்பான","note":""}]}"""
        )
        assertEquals(listOf("kept"), parsed.map { it.id })
        assertEquals(0.5f, parsed[0].score, 0.000001f)
    }

    @Test fun exportsTextInChosenLanguageAndCsvWithQuoting() {
        val entry = entry(note = "said \"hello\", then left")
        val english = FieldJournal.exportText(listOf(entry), tamil = false)
        assertTrue(english.contains("House Crow (Corvus splendens)"))
        assertTrue(english.contains("91%"))
        assertTrue(english.contains("harsh, repeated bursts"))
        assertFalse(english.contains("கரகரப்பான மீண்டும்"))

        val tamil = FieldJournal.exportText(listOf(entry), tamil = true)
        assertTrue(tamil.contains("கரகரப்பான மீண்டும் மீண்டும் வரும் ஒலிகள்"))
        assertFalse(tamil.contains("harsh, repeated bursts"))

        val csv = FieldJournal.exportCsv(listOf(entry))
        val lines = csv.lines()
        assertEquals("timestamp,common_name,scientific_name,tamil_name,score_percent,call_hint_en,call_hint_ta,note", lines[0])
        assertEquals(2, lines.size)
        assertTrue(lines[1].contains(",91,"))
        assertTrue(lines[1].endsWith("\"said \"\"hello\"\", then left\""))
        assertTrue(FieldJournal.exportText(emptyList(), tamil = false).contains("empty"))
    }
}
