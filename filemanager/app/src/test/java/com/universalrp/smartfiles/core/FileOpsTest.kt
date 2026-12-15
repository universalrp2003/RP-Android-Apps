package com.universalrp.smartfiles.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files

class FileOpsTest {
    private val t = Temp()
    private val local = LocalStorage()
    private val ops = FileOps(Storages(listOf(local)))

    @After fun clean() = t.clean()

    private fun copy(sources: List<File>, dest: File, move: Boolean = false, choice: Choice? = null): Job =
        runJob(prepare = { j -> choice?.let(j::always) }) { ops.transfer(it, sources.map { f -> f.path }, dest.path, move) }

    @Test fun aFolderIsCopiedWithEverythingInIt() {
        t.file("src/a.txt", "A"); t.file("src/sub/b.txt", "BB"); t.dir("src/empty")
        val dest = t.dir("dest")
        val job = copy(listOf(File(t.root, "src")), dest)
        assertEquals(JobState.DONE, job.state)
        assertEquals(listOf("src/a.txt=A", "src/sub/b.txt=BB"), t.tree(dest))
        assertTrue(File(dest, "src/empty").isDirectory)
        assertEquals(2, job.doneFiles); assertEquals(3L, job.doneBytes); assertEquals(3L, job.totalBytes)
        assertEquals(0, job.problemCount)
        assertTrue("the original stays", File(t.root, "src/a.txt").exists())
        assertFalse("no part file is left", dest.walkTopDown().any { it.name.endsWith(".part") })
    }

    @Test fun theModifiedTimeTravelsWithTheFile() {
        val f = t.file("a.txt"); f.setLastModified(1_600_000_000_000)
        copy(listOf(f), t.dir("dest"))
        assertEquals(1_600_000_000_000, File(t.root, "dest/a.txt").lastModified())
    }

    @Test fun anExistingFileIsKeptReplacedOrJoinedAsThePersonChooses() {
        for ((choice, expected) in listOf(
            Choice.SKIP to listOf("a.txt=old"),
            Choice.OVERWRITE to listOf("a.txt=new"),
            Choice.KEEP_BOTH to listOf("a (1).txt=new", "a.txt=old"),
        )) {
            val src = t.file("src-$choice/a.txt", "new")
            val dest = t.dir("dest-$choice"); File(dest, "a.txt").writeText("old")
            val job = copy(listOf(src), dest, choice = choice)
            assertEquals(choice.name, expected, t.tree(dest))
            assertEquals(if (choice == Choice.SKIP) 1 else 0, job.skipped)
        }
    }

    @Test fun theJobWaitsForTheAnswerAndForAllAnswersTheRest() {
        t.file("src/a.txt", "new-a"); t.file("src/b.txt", "new-b")
        val dest = t.dir("dest"); File(dest, "a.txt").writeText("old-a"); File(dest, "b.txt").writeText("old-b")
        val engine = JobEngine { }
        val job = engine.submit(JobKind.COPY, "t", 2, dest.path) {
            ops.transfer(it, listOf(File(t.root, "src/a.txt").path, File(t.root, "src/b.txt").path), dest.path, false)
        }
        val end = System.currentTimeMillis() + 10_000
        while (job.question == null && System.currentTimeMillis() < end) Thread.sleep(5)
        assertEquals(JobState.ASKING, job.state)
        assertEquals("a.txt", job.question!!.incoming.name)
        assertEquals("old-a", File(dest, "a.txt").readText())
        job.answer(Choice.OVERWRITE, applyToAll = true)
        while (!job.finished && System.currentTimeMillis() < end) Thread.sleep(5)
        assertEquals(listOf("a.txt=new-a", "b.txt=new-b"), t.tree(dest))
    }

    @Test fun foldersWithTheSameNameAreMergedWithoutAsking() {
        t.file("src/docs/new.txt", "n"); t.file("src/docs/same.txt", "from-src")
        val dest = t.dir("dest"); t.file("dest/docs/old.txt", "o"); t.file("dest/docs/same.txt", "from-dest")
        copy(listOf(File(t.root, "src/docs")), dest, choice = Choice.SKIP)
        assertEquals(listOf("docs/new.txt=n", "docs/old.txt=o", "docs/same.txt=from-dest"), t.tree(dest))
    }

    @Test fun copyingIntoTheSameFolderMakesANumberedCopy() {
        val f = t.file("a.txt", "A"); t.file("d/x.txt", "X")
        copy(listOf(f, File(t.root, "d")), t.root)
        assertEquals(listOf("a (1).txt=A", "a.txt=A", "d (1)/x.txt=X", "d/x.txt=X"), t.tree())
    }

    @Test fun aFolderCannotBeCopiedIntoItself() {
        t.file("src/a.txt"); val inside = t.dir("src/inner")
        val job = copy(listOf(File(t.root, "src")), inside)
        assertEquals(1, job.problemCount)
        assertEquals(Fault.INTO_ITSELF, job.problems[0].fault)
        assertEquals(listOf("src/a.txt=src/a.txt"), t.tree())
    }

    @Test fun movingTakesTheOriginalAwayAndMergesFolders() {
        t.file("src/docs/a.txt", "A"); t.file("src/docs/deep/b.txt", "B"); t.file("src/one.txt", "1")
        val dest = t.dir("dest"); t.file("dest/docs/c.txt", "C")
        val job = copy(listOf(File(t.root, "src/docs"), File(t.root, "src/one.txt")), dest, move = true)
        assertEquals(JobState.DONE, job.state)
        assertEquals(listOf("docs/a.txt=A", "docs/c.txt=C", "docs/deep/b.txt=B", "one.txt=1"), t.tree(dest))
        assertFalse(File(t.root, "src/docs").exists())
        assertFalse(File(t.root, "src/one.txt").exists())
    }

    @Test fun aSkippedFileStaysWhereItWasAndSoDoesItsFolder() {
        t.file("src/docs/a.txt", "new"); t.file("src/docs/b.txt", "B")
        val dest = t.dir("dest"); t.file("dest/docs/a.txt", "old")
        copy(listOf(File(t.root, "src/docs")), dest, move = true, choice = Choice.SKIP)
        assertEquals(listOf("docs/a.txt=old", "docs/b.txt=B"), t.tree(dest))
        assertEquals("new", File(t.root, "src/docs/a.txt").readText())
    }

    @Test fun movingOntoItselfChangesNothing() {
        val f = t.file("a.txt", "A")
        val job = copy(listOf(f), t.root, move = true)
        assertEquals(JobState.DONE, job.state)
        assertEquals(listOf("a.txt=A"), t.tree())
    }

    /** A storage whose writes can be made to fail or to wait, to stop a copy in the middle. */
    private class Faulty(private val inner: Storage, val failAfter: Int = Int.MAX_VALUE, val onWrite: () -> Unit = {}) : Storage by inner {
        override fun handles(ref: String) = ref.startsWith("faulty:")
        private fun real(ref: String) = ref.removePrefix("faulty:")
        private fun wrap(item: Item?) = item?.copy(ref = "faulty:" + item.ref)
        override fun stat(ref: String) = wrap(inner.stat(real(ref)))
        override fun list(dir: String) = inner.list(real(dir)).map { wrap(it)!! }
        override fun child(dir: String, name: String) = wrap(inner.child(real(dir), name))
        override fun openRead(ref: String): InputStream = inner.openRead(real(ref))
        override fun createFile(dir: String, name: String) = "faulty:" + inner.createFile(real(dir), name)
        override fun createDir(dir: String, name: String) = "faulty:" + inner.createDir(real(dir), name)
        override fun delete(ref: String) = inner.delete(real(ref))
        override fun rename(ref: String, newName: String) = "faulty:" + inner.rename(real(ref), newName)
        override fun moveInto(ref: String, destDir: String, newName: String): String? = null
        override fun setModified(ref: String, time: Long) = inner.setModified(real(ref), time)
        override fun freeSpace(dir: String) = -1L
        override fun isSame(a: String, b: String) = inner.isSame(real(a), real(b))
        override fun isInside(ref: String, dir: String) = inner.isInside(real(ref), real(dir))
        override fun openWrite(ref: String): OutputStream {
            val out = inner.openWrite(real(ref))
            var writes = 0
            return object : OutputStream() {
                override fun write(b: Int) = out.write(b)
                override fun write(b: ByteArray, off: Int, len: Int) {
                    onWrite()
                    if (++writes > failAfter) throw IOException("disk pulled out")
                    out.write(b, off, len)
                }
                override fun close() = out.close()
            }
        }
    }

    @Test fun aFailedOverwriteLeavesTheOldFileUntouchedAndNoHalfFile() {
        val big = t.file("src/a.bin", "x".repeat(600_000))
        val dest = t.dir("dest"); File(dest, "a.bin").writeText("precious")
        val faulty = Faulty(local, failAfter = 1)
        val ops2 = FileOps(Storages(listOf(faulty, local)))
        val job = runJob(prepare = { it.always(Choice.OVERWRITE) }) { ops2.transfer(it, listOf(big.path), "faulty:" + dest.path, false) }
        assertEquals(JobState.DONE, job.state)
        assertEquals(1, job.problemCount)
        assertEquals(listOf("a.bin=precious"), t.tree(dest))
        assertEquals(listOf("a.bin"), dest.list()!!.toList())
    }

    @Test fun aFailedMoveNeverDeletesTheOriginal() {
        val big = t.file("src/a.bin", "x".repeat(600_000))
        val dest = t.dir("dest")
        val faulty = Faulty(local, failAfter = 1)
        val ops2 = FileOps(Storages(listOf(faulty, local)))
        val job = runJob { ops2.transfer(it, listOf(big.path), "faulty:" + dest.path, true) }
        assertEquals(1, job.problemCount)
        assertTrue(big.exists()); assertEquals(600_000L, big.length())
        assertEquals(0, dest.list()!!.size)
    }

    @Test fun cancellingInTheMiddleLeavesNothingBehind() {
        val big = t.file("src/a.bin", "x".repeat(2_000_000))
        val dest = t.dir("dest")
        var job: Job? = null
        val faulty = Faulty(local, onWrite = { job?.cancel() })
        val ops2 = FileOps(Storages(listOf(faulty, local)))
        val done = runJob(prepare = { job = it }) { ops2.transfer(it, listOf(big.path), "faulty:" + dest.path, false) }
        assertEquals(JobState.CANCELLED, done.state)
        assertEquals(0, dest.list()!!.size)
        assertTrue(big.exists())
    }

    @Test fun aPausedJobStopsAndGoesOnWhenResumed() {
        val big = t.file("src/a.bin", "x".repeat(3_000_000))
        val dest = t.dir("dest")
        // The job as its own worker thread sees it: the test thread gets its copy only after submit() returns.
        var inside: Job? = null
        var paused = false
        val faulty = Faulty(local, onWrite = { if (!paused) { paused = true; inside!!.pause() } })
        val ops2 = FileOps(Storages(listOf(faulty, local)))
        val engine = JobEngine { }
        val job = engine.submit(JobKind.COPY, "t", 1, null) { inside = it; ops2.transfer(it, listOf(big.path), "faulty:" + dest.path, false) }
        val end = System.currentTimeMillis() + 10_000
        while (job.state != JobState.PAUSED && System.currentTimeMillis() < end) Thread.sleep(5)
        assertEquals(JobState.PAUSED, job.state)
        val at = job.doneBytes
        Thread.sleep(150)
        assertEquals("nothing is copied while paused", at, job.doneBytes)
        job.resume()
        while (!job.finished && System.currentTimeMillis() < end) Thread.sleep(5)
        assertEquals(JobState.DONE, job.state)
        assertEquals(3_000_000L, File(dest, "a.bin").length())
    }

    @Test fun deletingAFolderTakesEverythingInItButNeverFollowsALink() {
        t.file("keep/precious.txt", "P"); t.file("gone/a.txt"); t.file("gone/sub/b.txt")
        Files.createSymbolicLink(File(t.root, "gone/link").toPath(), File(t.root, "keep").toPath())
        val job = runJob(JobKind.DELETE) { ops.delete(it, listOf(File(t.root, "gone").path)) }
        assertEquals(JobState.DONE, job.state)
        assertEquals(0, job.problemCount)
        assertFalse(File(t.root, "gone").exists())
        assertEquals(listOf("keep/precious.txt=P"), t.tree())
    }

    @Test fun aLinkIsListedAsAFileNotAsAFolder() {
        t.file("real/a.txt")
        Files.createSymbolicLink(File(t.root, "link").toPath(), File(t.root, "real").toPath())
        val link = local.list(t.root.path).first { it.name == "link" }
        assertFalse(link.isDir)
        assertNotNull(local.stat(File(t.root, "link").path))
    }

    @Test fun aMissingSourceIsReportedAndTheRestIsCopied() {
        val a = t.file("a.txt", "A")
        val job = copy(listOf(File(t.root, "nothing.txt"), a), t.dir("dest"))
        assertEquals(1, job.problemCount)
        assertEquals(Fault.NOT_FOUND, job.problems[0].fault)
        assertEquals(listOf("a.txt=A"), t.tree(File(t.root, "dest")))
    }

    @Test fun renamingRefusesATakenNameButAllowsAChangeOfCase() {
        val a = t.file("a.txt", "A"); t.file("b.txt", "B")
        var refused = false
        try { local.rename(a.path, "b.txt") } catch (e: IOException) { refused = true }
        assertTrue(refused)
        assertEquals("B", File(t.root, "b.txt").readText())
        assertEquals(File(t.root, "c.txt").path, local.rename(a.path, "c.txt"))
    }
}
