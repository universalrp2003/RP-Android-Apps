package com.universalrp.pulseeq.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedCurvesTest {

    private fun curve(name: String, seed: Float = 1f, preamp: Float = 0f) =
        SavedCurve(name, List(Bands.COUNT) { index -> ((index % 5) - 2) * seed }, preamp)

    @Test fun namesAreTrimmedCollapsedAndCutToTheLimit() {
        assertEquals("My TV", SavedCurves.cleanName("  My   TV  "))
        assertEquals("Hall speakers", SavedCurves.cleanName("Hall\tspeakers\n"))
        assertEquals("", SavedCurves.cleanName(" \t \n "))
        assertEquals(SavedCurves.MAX_NAME_LENGTH, SavedCurves.cleanName("x".repeat(80)).length)
        assertEquals("என் டிவி", SavedCurves.cleanName("என் டிவி"))
    }

    @Test fun builtInNamesAndCustomAreReserved() {
        assertTrue(SavedCurves.isReserved(Presets.CUSTOM_NAME))
        assertTrue(SavedCurves.isReserved("custom"))
        assertTrue(SavedCurves.isReserved(Presets.FLAT.name))
        assertTrue(SavedCurves.isReserved(Presets.ALL.last().name.uppercase()))
        assertFalse(SavedCurves.isReserved("My TV"))
    }

    @Test fun savingTheSameNameReplacesTheCurveInPlace() {
        val first = requireNotNull(SavedCurves.put(emptyList(), curve("My TV", 1f)))
        val second = requireNotNull(SavedCurves.put(first, curve("Car", 2f)))
        val third = requireNotNull(SavedCurves.put(second, curve("my tv", 3f)))

        assertEquals(listOf("my tv", "Car"), third.map { it.name })
        assertEquals(curve("x", 3f).gains, third[0].gains)
    }

    @Test fun aFullListRefusesANewNameButStillReplacesAnOldOne() {
        var curves = emptyList<SavedCurve>()
        for (n in 1..SavedCurves.MAX_CURVES) {
            curves = requireNotNull(SavedCurves.put(curves, curve("Curve $n")))
        }
        assertNull(SavedCurves.put(curves, curve("One more")))
        val replaced = requireNotNull(SavedCurves.put(curves, curve("Curve 7", 4f)))
        assertEquals(SavedCurves.MAX_CURVES, replaced.size)
        assertEquals(curve("x", 4f).gains, replaced[6].gains)
    }

    @Test fun removingDeletesOnlyTheNamedCurve() {
        val curves = listOf(curve("A"), curve("B"), curve("C"))
        assertEquals(listOf("A", "C"), SavedCurves.remove(curves, "B").map { it.name })
        assertEquals(curves, SavedCurves.remove(curves, "missing"))
    }

    @Test fun theSuggestedNameIsTheFirstFreeNumber() {
        assertEquals("My curve 1", SavedCurves.suggestName(emptyList(), "My curve"))
        val taken = listOf(curve("My curve 1"), curve("my curve 2"))
        assertEquals("My curve 3", SavedCurves.suggestName(taken, "My curve"))
        assertEquals("My curve 1", SavedCurves.suggestName(emptyList(), "   "))
        val suggestion = SavedCurves.suggestName(emptyList(), "y".repeat(60))
        assertTrue(suggestion.length <= SavedCurves.MAX_NAME_LENGTH)
        assertEquals(suggestion, SavedCurves.cleanName(suggestion))
    }

    @Test fun theCurrentCurveIsNamedAfterAPresetThenASavedCurveThenCustom() {
        val mine = SavedCurve("My TV", List(Bands.COUNT) { if (it == 3) 7.5f else -1.25f }, 0f)
        val curves = listOf(mine)

        assertEquals(Presets.FLAT.name, SavedCurves.nameFor(List(Bands.COUNT) { 0f }, curves))
        assertEquals("My TV", SavedCurves.nameFor(mine.gains, curves))
        val moved = mine.gains.toMutableList().also { it[0] = it[0] + 1f }
        assertEquals(Presets.CUSTOM_NAME, SavedCurves.nameFor(moved, curves))
        assertEquals(Presets.CUSTOM_NAME, SavedCurves.nameFor(mine.gains, emptyList()))
    }

    @Test fun storageRoundTripKeepsNamesGainsAndPreamp() {
        val curves = listOf(
            SavedCurve("My TV", List(Bands.COUNT) { it * 0.5f - 4f }, -3.5f),
            SavedCurve("என் டிவி", List(Bands.COUNT) { 0f }, 0f),
            SavedCurve("Bass, loud; 100%", List(Bands.COUNT) { if (it < 4) 12f else -12f }, -12f),
        )

        val decoded = SavedCurves.decode(SavedCurves.encode(curves))

        assertEquals(curves.map { it.name }, decoded.map { it.name })
        for (i in curves.indices) {
            assertEquals(curves[i].preampDb, decoded[i].preampDb, 0.01f)
            for (band in 0 until Bands.COUNT) {
                assertEquals(curves[i].gains[band], decoded[i].gains[band], 0.01f)
            }
        }
    }

    @Test fun damagedStorageLosesOnlyTheDamagedLines() {
        val good = SavedCurves.encode(listOf(curve("Good one", 1f, -2f)))
        val raw = listOf(
            "no tabs at all",
            "Name\tnot-a-number\t1,2,3",
            good,
            "\t0.00\t1,2,3",
            good,
            "Wild\t999\t99,-99,abc",
        ).joinToString("\n")

        val decoded = SavedCurves.decode(raw)

        assertEquals(listOf("Good one", "Wild"), decoded.map { it.name })
        // Out-of-range values are pulled back inside the limits the equalizer accepts.
        assertEquals(12f, decoded[1].preampDb, 0f)
        assertEquals(Bands.COUNT, decoded[1].gains.size)
        assertEquals(Bands.MAX_DB, decoded[1].gains[0], 0f)
        assertEquals(Bands.MIN_DB, decoded[1].gains[1], 0f)
        assertEquals(0f, decoded[1].gains[2], 0f)
        assertTrue(SavedCurves.decode(null).isEmpty())
        assertTrue(SavedCurves.decode("   ").isEmpty())
    }

    @Test fun storageNeverHoldsMoreThanTheLimit() {
        val many = List(SavedCurves.MAX_CURVES + 12) { curve("Curve $it") }
        assertEquals(SavedCurves.MAX_CURVES, SavedCurves.decode(SavedCurves.encode(many)).size)
    }
}
