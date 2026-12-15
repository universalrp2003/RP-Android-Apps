package com.universalrp.smartfiles.core

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

class TextFilesTest {
    private val t = Temp()

    @After fun clean() { t.clean() }

    private fun bytes(name: String, content: ByteArray): File = t.file(name, "").also { it.writeBytes(content) }

    /** Opens the file and saves it again without a change: the bytes must be the same. */
    private fun sameAfterSave(content: ByteArray): TextFiles.Loaded {
        val file = bytes("same.txt", content)
        val loaded = TextFiles.load(file)
        assertNull(loaded.readOnly)
        TextFiles.save(file, loaded.text, loaded.bom, loaded.crlf)
        assertArrayEquals(content, file.readBytes())
        return loaded
    }

    @Test fun aFileSavedWithoutAChangeKeepsEveryByte() {
        val plain = sameAfterSave("one\ntwo\nதமிழ் வரி\n".toByteArray())
        assertEquals("one\ntwo\nதமிழ் வரி\n", plain.text); assertFalse(plain.crlf); assertFalse(plain.bom)

        val windows = sameAfterSave("one\r\ntwo\r\nlast".toByteArray())
        assertTrue(windows.crlf); assertEquals("one\ntwo\nlast", windows.text)

        // Both kinds of line end in one file: the text keeps them as they are.
        val mixed = sameAfterSave("one\r\ntwo\nthree\rfour".toByteArray())
        assertFalse(mixed.crlf); assertEquals("one\r\ntwo\nthree\rfour", mixed.text)

        val marked = sameAfterSave(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "a\r\nb\r\n".toByteArray())
        assertTrue(marked.bom); assertTrue(marked.crlf); assertEquals("a\nb\n", marked.text)

        assertEquals("", sameAfterSave(ByteArray(0)).text)
    }

    @Test fun aChangeIsWrittenWithTheFilesOwnLineEndsAndLeavesNoHalfFile() {
        val file = bytes("note.txt", "one\r\ntwo\r\n".toByteArray())
        val loaded = TextFiles.load(file)
        TextFiles.save(file, loaded.text + "மூன்று\n", loaded.bom, loaded.crlf)
        assertArrayEquals("one\r\ntwo\r\nமூன்று\r\n".toByteArray(), file.readBytes())
        assertEquals(listOf("note.txt"), file.parentFile!!.list()!!.toList())
    }

    @Test fun whatIsNotPlainUtf8IsShownButCannotBeChanged() {
        val latin = TextFiles.load(bytes("latin.txt", byteArrayOf('c'.code.toByte(), 'a'.code.toByte(), 'f'.code.toByte(), 0xE9.toByte())))
        assertEquals(TextFiles.ReadOnly.NOT_UTF8, latin.readOnly); assertTrue(latin.text.startsWith("caf"))

        val binary = TextFiles.load(bytes("picture.txt", byteArrayOf(1, 0, 2, 0, 65)))
        assertEquals(TextFiles.ReadOnly.NOT_UTF8, binary.readOnly)

        val wide = TextFiles.load(bytes("wide.txt", "\uFEFFவணக்கம்".toByteArray(Charsets.UTF_16LE)))
        assertEquals(TextFiles.ReadOnly.NOT_UTF8, wide.readOnly); assertEquals("வணக்கம்", wide.text)
    }

    @Test fun aLargeFileIsShownButCannotBeChangedAndAVeryLargeOneIsShownFromItsStart() {
        val line = "0123456789abcdef\n"
        val large = TextFiles.load(bytes("large.log", line.repeat(TextFiles.EDIT_LIMIT / line.length + 1).toByteArray()))
        assertEquals(TextFiles.ReadOnly.TOO_LARGE, large.readOnly); assertFalse(large.cut)
        assertEquals(TextFiles.EDIT_LIMIT / line.length + 1, large.text.count { it == '\n' })

        val atLimit = TextFiles.load(bytes("limit.log", ByteArray(TextFiles.EDIT_LIMIT) { 'a'.code.toByte() }))
        assertNull(atLimit.readOnly)

        val huge = TextFiles.load(bytes("huge.log", ByteArray(TextFiles.VIEW_LIMIT + 10) { 'b'.code.toByte() }))
        assertEquals(TextFiles.ReadOnly.TOO_LARGE, huge.readOnly); assertTrue(huge.cut)
        assertEquals(TextFiles.VIEW_LIMIT, huge.text.length)
    }

    @Test fun aChangeMadeElsewhereIsNoticedBeforeSaving() {
        val file = bytes("shared.txt", "first".toByteArray())
        val loaded = TextFiles.load(file)
        assertTrue(TextFiles.unchanged(file, loaded))
        file.writeText("first and more")
        assertFalse(TextFiles.unchanged(file, loaded))
        assertTrue(file.delete())
        assertFalse(TextFiles.unchanged(file, loaded))
    }

    @Test fun aSaveThatCannotBeFinishedLeavesTheOldFileAndNothingElse() {
        val folder = t.dir("where")
        val file = File(folder, "kept.txt").also { it.writeText("old") }
        // A folder stands where the file should go: the exchange fails after the new text was written.
        val blocked = File(folder, "blocked.txt").also { it.mkdir(); File(it, "inside").writeText("x") }
        try {
            TextFiles.save(blocked, "new", false, false)
            assertTrue("a save over a folder must fail", false)
        } catch (e: IOException) { }
        assertEquals("old", file.readText())
        assertEquals(listOf("blocked.txt", "kept.txt"), folder.list()!!.sorted())
        assertEquals("x", File(blocked, "inside").readText())
    }

    @Test fun theKindsThatOpenAsTextAreNamedByTheirEnding() {
        for (name in listOf("notes.txt", "LOG.LOG", "data.json", "பட்டியல்.csv", "page.html", "movie.srt", "build.gradle.kts")) assertTrue(name, TextFiles.isText(name))
        for (name in listOf("photo.jpg", "song.mp3", "app.apk", "archive.zip", "report.pdf", "noending", "sheet.xlsx")) assertFalse(name, TextFiles.isText(name))
    }
}
