package com.universalrp.smartfiles.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SearchTest {
    private val t = Temp()
    private val local = LocalStorage()

    @After fun clean() = t.clean()

    private fun find(query: String, hidden: Boolean = false): List<String> {
        val out = ArrayList<String>()
        Search.run(local, t.root.path, query, hidden, { false }) { out.add(File(it.ref).relativeTo(t.root).path) }
        return out
    }

    @Test fun everyWordMustBeInTheNameInAnyOrderAndCase() {
        t.file("Holiday Photo 2026.JPG"); t.file("sub/photo of holiday.png"); t.file("sub/holiday.txt")
        assertEquals(listOf("Holiday Photo 2026.JPG", "sub/photo of holiday.png"), find("photo HOLIDAY"))
    }

    @Test fun starAndQuestionMarkMakeAPatternForTheWholeName() {
        t.file("a.pdf"); t.file("b.PDF"); t.file("a.pdf.bak"); t.file("img_01.jpg"); t.file("img_001.jpg")
        assertEquals(listOf("a.pdf", "b.PDF"), find("*.pdf"))
        assertEquals(listOf("img_01.jpg"), find("img_??.jpg"))
        // Other signs of a pattern language are ordinary letters here.
        t.file("price (1).txt")
        assertEquals(listOf("price (1).txt"), find("price (1)*"))
    }

    @Test fun foldersAreFoundTooAndNearerOnesComeFirst() {
        t.file("deep/er/music/x.mp3"); t.dir("music")
        assertEquals(listOf("music", "deep/er/music"), find("music"))
    }

    @Test fun hiddenThingsAndTheBinAreLeftOutUnlessAsked() {
        t.file(".secret/plan.txt"); t.file("plan.txt"); t.file(Trash.BIN_NAME + "/1/plan.txt")
        assertEquals(listOf("plan.txt"), find("plan"))
        assertEquals(listOf("plan.txt", ".secret/plan.txt"), find("plan", hidden = true))
    }

    @Test fun anEmptyQueryFindsNothingAndCancellingStopsTheWalk() {
        t.file("a.txt")
        assertEquals(0, find("   ").size)
        var seen = 0
        assertTrue(Search.run(local, t.root.path, "a", false, { true }) { seen++ })
        assertEquals(0, seen)
    }

    @Test fun theSearchStopsAtItsLimitAndSaysSo() {
        val d = t.dir("many")
        repeat(Search.LIMIT + 5) { File(d, "f$it.txt").createNewFile() }
        var seen = 0
        assertFalse(Search.run(local, t.root.path, "f", false, { false }) { seen++ })
        assertEquals(Search.LIMIT, seen)
    }
}
