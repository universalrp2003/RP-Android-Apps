package com.universalrp.smartfiles.core

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream

class ArchivesTest {
    private val t = Temp()

    /** A Tamil file name, unless this computer's own file system setting cannot store one. */
    private val tamil = if (File(t.root, "தமிழ்.txt").let { it.createNewFile() && t.root.list()!!.contains("தமிழ்.txt").also { _ -> it.delete() } }) "தமிழ்.txt" else "tamil.txt"

    @After fun clean() = t.clean()

    private fun sample(): List<File> {
        t.file("in/docs/a.txt", "alpha"); t.file("in/docs/deep/$tamil", "வணக்கம்"); t.dir("in/docs/empty")
        t.file("in/single.bin", "x".repeat(300_000))
        return listOf(File(t.root, "in/docs"), File(t.root, "in/single.bin"))
    }

    @Test fun protectedZipRequiresPasswordAndRestoresNestedFiles() {
        val archive = File(t.root, "locked.zip")
        val sources = sample()
        val key = "test-password".toCharArray()
        val made = runJob(JobKind.COMPRESS) { Archives.create(it, ArchiveType.ZIP, sources, archive, key) }
        assertEquals(JobState.DONE, made.state)
        assertEquals(Fault.ENCRYPTED, (runCatching { Archives.list(archive) }.exceptionOrNull() as FaultException).fault)
        val dest = t.dir("restored")
        val wrong = runJob(JobKind.EXTRACT) { Archives.extract(it, archive, dest, password = "wrong".toCharArray()) }
        assertEquals(Fault.WRONG_PASSWORD, wrong.failure?.fault)
        val restored = runJob(JobKind.EXTRACT) { Archives.extract(it, archive, dest, password = key) }
        assertEquals(JobState.DONE, restored.state)
        assertEquals("வணக்கம்", File(dest, "locked/docs/deep/$tamil").readText())
        assertTrue(File(dest, "locked/docs/empty").isDirectory)
    }

    @Test fun everyKindThatCanBeMadeComesBackTheSame() {
        val sources = sample()
        for (type in ArchiveType.values().filter { it.canCreate }) {
            val archive = File(t.root, "out-$type" + type.suffixes[0])
            val made = runJob(JobKind.COMPRESS) { Archives.create(it, type, sources, archive) }
            assertEquals("$type: ${made.failure?.detail}", JobState.DONE, made.state)
            assertEquals(type.name, 3, made.doneFiles)
            assertTrue(archive.length() > 0)
            assertFalse(t.root.listFiles()!!.any { it.name.endsWith(".part") })

            val listed = Archives.list(archive).map { it.path + if (it.isDir) "/" else "" }.sorted()
            assertEquals(type.name, listOf("docs/", "docs/a.txt", "docs/deep/", "docs/deep/$tamil", "docs/empty/", "single.bin"), listed)

            val dest = t.dir("x-$type")
            val job = runJob(JobKind.EXTRACT) { Archives.extract(it, archive, dest) }
            assertEquals("$type: ${job.failure?.detail}", JobState.DONE, job.state)
            assertEquals(0, job.problemCount)
            val folder = File(job.result!!)
            assertEquals("out-$type", folder.name)
            assertEquals(type.name, t.tree(File(t.root, "in")), t.tree(folder))
            assertTrue(File(folder, "docs/empty").isDirectory)
        }
    }

    @Test fun extractingTwiceMakesASecondFolderInsteadOfMixing() {
        val archive = File(t.root, "a.zip")
        runJob { Archives.create(it, ArchiveType.ZIP, listOf(t.file("in/f.txt", "F")), archive) }
        val first = runJob { Archives.extract(it, archive, t.root) }
        val second = runJob { Archives.extract(it, archive, t.root) }
        assertEquals("a", File(first.result!!).name)
        assertEquals("a (1)", File(second.result!!).name)
    }

    @Test fun onlyTheChosenEntriesAreExtracted() {
        val archive = File(t.root, "a.7z")
        runJob { Archives.create(it, ArchiveType.SEVEN_Z, sample(), archive) }
        val dest = t.dir("dest")
        val job = runJob { Archives.extract(it, archive, dest, only = setOf("docs/deep", "single.bin")) }
        assertEquals(JobState.DONE, job.state)
        assertEquals(listOf("docs/deep/$tamil", "single.bin"), File(job.result!!).walkTopDown().filter { it.isFile }.map { it.relativeTo(File(job.result!!)).path }.sorted().toList())
        assertEquals(2, job.doneFiles)
    }

    @Test fun anEntryThatClimbsOutIsRefusedAndNothingIsWrittenOutside() {
        val evil = File(t.root, "evil.zip")
        ZipArchiveOutputStream(evil).use { zip ->
            for ((name, text) in listOf("../../escaped.txt" to "bad", "ok/../../also.txt" to "bad", "/abs/olute.txt" to "fine", "C:\\win\\path.txt" to "fine", "good.txt" to "good")) {
                zip.putArchiveEntry(ZipArchiveEntry(name)); zip.write(text.toByteArray()); zip.closeArchiveEntry()
            }
        }
        val dest = t.dir("a/b/dest")
        val job = runJob { Archives.extract(it, evil, dest) }
        assertEquals(JobState.DONE, job.state)
        assertEquals(2, job.problemCount)
        assertTrue(job.problems.all { it.fault == Fault.UNSAFE_PATH })
        assertEquals(listOf("a/b/dest/evil/C_/win/path.txt=fine", "a/b/dest/evil/abs/olute.txt=fine", "a/b/dest/evil/good.txt=good"), t.tree().filter { !it.startsWith("evil.zip") })
        assertEquals(3, Archives.list(evil).size)
    }

    @Test fun aLinkStoredInATarIsNeverCreated() {
        val tar = File(t.root, "links.tar")
        TarArchiveOutputStream(FileOutputStream(tar)).use { out ->
            val link = TarArchiveEntry("shortcut", TarArchiveEntry.LF_SYMLINK); link.linkName = "/etc/passwd"
            out.putArchiveEntry(link); out.closeArchiveEntry()
            val file = TarArchiveEntry("real.txt"); file.size = 2
            out.putArchiveEntry(file); out.write("hi".toByteArray()); out.closeArchiveEntry()
        }
        val job = runJob { Archives.extract(it, tar, t.dir("dest")) }
        assertEquals(JobState.DONE, job.state)
        assertEquals(listOf("real.txt"), File(job.result!!).list()!!.toList())
    }

    @Test fun aBrokenArchiveFailsWithAReasonAndAFileThatIsNoArchiveIsNotOne() {
        val broken = File(t.root, "broken.zip"); broken.writeText("this is not a zip at all")
        val job = runJob { Archives.extract(it, broken, t.dir("dest")) }
        assertEquals(JobState.FAILED, job.state)
        assertEquals(Fault.DAMAGED, job.failure!!.fault)
        val broken7z = File(t.root, "broken.7z"); broken7z.writeText("neither is this one, sorry")
        assertEquals(Fault.DAMAGED, runJob { Archives.extract(it, broken7z, t.dir("d2")) }.failure!!.fault)
        val brokenGz = File(t.root, "broken.tar.gz"); brokenGz.writeText("nor this")
        assertEquals(JobState.FAILED, runJob { Archives.extract(it, brokenGz, t.dir("d3")) }.state)
        assertNull(Archives.typeOf("photo.jpg"))
        assertNotNull(Archives.typeOf("Backup.TAR.GZ"))
        assertEquals("Backup", Archives.stem("Backup.TAR.GZ"))
    }

    @Test fun cancellingAnExtractionLeavesNoHalfFile() {
        val archive = File(t.root, "big.zip")
        runJob { Archives.create(it, ArchiveType.ZIP, listOf(t.file("in/big.bin", "y".repeat(3_000_000))), archive) }
        val job = runJob(prepare = { it.cancel() }) { Archives.extract(it, archive, t.dir("dest")) }
        assertEquals(JobState.CANCELLED, job.state)
        assertEquals(0, File(t.root, "dest").walkTopDown().count { it.isFile })
    }

    @Test fun anArchiveIsNeverWrittenOverAnExistingFile() {
        val archive = t.file("taken.zip", "mine")
        val job = runJob { Archives.create(it, ArchiveType.ZIP, listOf(t.file("in/f.txt")), archive) }
        assertEquals(JobState.FAILED, job.state)
        assertEquals("mine", archive.readText())
    }
}
