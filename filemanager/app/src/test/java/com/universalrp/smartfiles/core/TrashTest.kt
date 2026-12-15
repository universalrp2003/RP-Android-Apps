package com.universalrp.smartfiles.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TrashTest {
    private val t = Temp()
    private val volume = t.dir("volume")
    private val card = t.dir("volume/card")   // a second volume mounted below the first
    private val trash = Trash { listOf(volume, card) }

    @After fun clean() = t.clean()

    @Test fun aBinnedFileComesBackWhereItWas() {
        val f = t.file("volume/Download/report.pdf", "R")
        val entry = trash.bin(f, now = 1000)
        assertFalse(f.exists())
        assertEquals(listOf("report.pdf"), trash.list().map { it.name })
        assertEquals(f.path, trash.list()[0].originalPath)
        assertEquals(1L, trash.list()[0].size)
        val back = trash.restore(entry)
        assertEquals(f.path, back.path)
        assertEquals("R", f.readText())
        assertEquals(0, trash.list().size)
        assertEquals(listOf(".nomedia"), File(volume, Trash.BIN_NAME).list()!!.toList())
    }

    @Test fun aFolderIsBinnedWholeAndItsSizeIsRemembered() {
        t.file("volume/Pictures/trip/a.jpg", "12345"); t.file("volume/Pictures/trip/more/b.jpg", "678")
        val entry = trash.bin(File(volume, "Pictures/trip"))
        assertTrue(entry.isDir)
        assertEquals(8L, entry.size)
        trash.restore(trash.list().single())
        assertEquals("678", File(volume, "Pictures/trip/more/b.jpg").readText())
    }

    @Test fun restoringNextToANewFileWithTheSameNameKeepsBoth() {
        val f = t.file("volume/a.txt", "old")
        val entry = trash.bin(f)
        f.writeText("new")
        val back = trash.restore(entry)
        assertEquals("a (1).txt", back.name)
        assertEquals("new", f.readText()); assertEquals("old", back.readText())
    }

    @Test fun restoringMakesTheFolderAgainWhenItIsGone() {
        val f = t.file("volume/deep/er/a.txt", "A")
        val entry = trash.bin(f)
        File(volume, "deep").deleteRecursively()
        assertEquals("A", trash.restore(entry).readText())
    }

    @Test fun eachVolumeHasItsOwnBinSoNothingIsCopiedAcross() {
        val onCard = t.file("volume/card/DCIM/x.jpg", "X")
        val entry = trash.bin(onCard)
        assertEquals(File(card, Trash.BIN_NAME).canonicalPath, entry.bin.canonicalPath)
        assertFalse(File(volume, Trash.BIN_NAME).exists())
    }

    @Test fun twoFilesWithOneNameCanBothBeInTheBin() {
        val a = t.file("volume/one/a.txt", "1"); val b = t.file("volume/two/a.txt", "2")
        trash.bin(a, now = 1000); trash.bin(b, now = 2000)
        assertEquals(listOf("2", "1"), trash.list().map { it.payload.readText() })
        trash.list().forEach(trash::restore)
        assertEquals("1", a.readText()); assertEquals("2", b.readText())
    }

    @Test fun namesWithLineBreaksAndPercentSignsSurviveTheNote() {
        val f = t.file("volume/50% off\nsale.txt", "S")
        trash.bin(f)
        val entry = trash.list().single()
        assertEquals(f.path, entry.originalPath)
        assertEquals("S", trash.restore(entry).readText())
    }

    @Test fun whatIsOlderThanTheLimitIsRemovedAndTheRestStays() {
        val day = 24L * 60 * 60 * 1000
        trash.bin(t.file("volume/old.txt"), now = 0)
        trash.bin(t.file("volume/new.txt"), now = 25 * day)
        assertEquals(1, trash.purge(days = 30, now = 31 * day))
        assertEquals(listOf("new.txt"), trash.list().map { it.name })
        assertEquals(0, trash.purge(days = 0, now = 1000 * day))
    }

    @Test fun deletingForeverRemovesTheItemAndItsNote() {
        t.file("volume/d/a.txt"); t.file("volume/d/e/b.txt")
        val entry = trash.bin(File(volume, "d"))
        var files = 0
        assertTrue(trash.deleteForever(entry, onFile = { files++ }))
        assertEquals(2, files)
        assertEquals(listOf(".nomedia"), File(volume, Trash.BIN_NAME).list()!!.toList())
    }

    @Test fun whatIsOutsideEveryVolumeOrAlreadyInTheBinCannotBeBinned() {
        val outside = t.file("elsewhere/a.txt")
        assertFalse(trash.canBin(outside))
        val entry = trash.bin(t.file("volume/a.txt"))
        assertFalse(trash.canBin(entry.payload))
        assertTrue(trash.isInBin(entry.payload))
        var refused = false
        try { trash.bin(outside) } catch (e: FaultException) { refused = e.fault == Fault.NO_BIN }
        assertTrue(refused)
        assertTrue(outside.exists())
    }

    @Test fun aNoteWithoutItsItemIsIgnored() {
        val entry = trash.bin(t.file("volume/a.txt"))
        entry.payload.delete()
        assertEquals(0, trash.list().size)
    }
}
