package com.universalrp.smartfiles.core

import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID

/** Copy, move and delete between any two storages, with progress, pause and questions. */
class FileOps(private val storages: Storages) {

    private class Tally(var files: Int = 0, var bytes: Long = 0)

    private fun measure(job: Job, st: Storage, item: Item, into: Tally) {
        job.checkpoint()
        if (!item.isDir) {
            into.files++
            into.bytes += item.size
            return
        }
        val children = try { st.list(item.ref) } catch (e: IOException) { emptyList() }
        for (c in children) measure(job, st, c, into)
    }

    fun transfer(job: Job, sources: List<String>, destDir: String, move: Boolean) {
        val dst = storages.of(destDir)
        val slow = ArrayList<Item>()
        for (ref in sources) {
            job.checkpoint()
            val st = storages.of(ref)
            val item = st.stat(ref)
            if (item == null) { job.problem(Fault.NOT_FOUND, ref.substringAfterLast('/')); continue }
            if (item.isDir && st === dst && st.isInside(destDir, ref)) { job.problem(Fault.INTO_ITSELF, item.name); continue }
            // Moving inside one storage needs no copying: do it at once, before counting anything.
            if (move && st === dst && dst.child(destDir, item.name) == null) {
                job.currentName = item.name
                if (st.moveInto(ref, destDir, item.name) != null) { job.totalFiles++; job.fileDone(); continue }
            }
            slow += item
        }
        val tally = Tally()
        for (item in slow) measure(job, storages.of(item.ref), item, tally)
        job.totalFiles += tally.files
        job.totalBytes = tally.bytes
        val free = dst.freeSpace(destDir)
        val crossing = slow.any { !move || storages.of(it.ref) !== dst }
        if (crossing && free in 0 until tally.bytes) throw FaultException(Fault.NO_SPACE, Names.size(tally.bytes - free))
        for (item in slow) one(job, storages.of(item.ref), item, dst, destDir, move)
    }

    /** Returns true when the item is completely at the destination (so a moved folder may go). */
    private fun one(job: Job, st: Storage, item: Item, dst: Storage, destDir: String, move: Boolean): Boolean {
        job.checkpoint()
        job.currentName = item.name
        val existing = dst.child(destDir, item.name)
        val same = existing != null && st === dst && dst.isSame(existing.ref, item.ref)
        var name = item.name
        var replace: String? = null
        if (existing != null) {
            if (same) {
                if (move) { skipTree(job, st, item, counted = false); return true }
                name = freeName(dst, destDir, item)
            } else if (!(item.isDir && existing.isDir)) {
                when (job.ask(Question(existing, item))) {
                    Choice.SKIP -> { skipTree(job, st, item, counted = true); return false }
                    Choice.KEEP_BOTH -> name = freeName(dst, destDir, item)
                    Choice.OVERWRITE -> {
                        if (existing.isDir != item.isDir) {
                            // A folder is never replaced by a file, nor a file by a folder: too much to lose.
                            job.problem(Fault.CANNOT_WRITE, item.name)
                            skipTree(job, st, item, counted = false)
                            return false
                        }
                        replace = existing.ref
                    }
                }
            }
        }
        if (item.isDir) {
            val merge = existing != null && existing.isDir && !same
            if (!merge && move && st === dst) {
                val tally = Tally().also { measure(job, st, item, it) }
                if (st.moveInto(item.ref, destDir, name) != null) {
                    repeat(tally.files) { job.fileDone() }
                    job.addBytes(tally.bytes)
                    return true
                }
            }
            val target = if (merge) existing.ref else try {
                dst.createDir(destDir, name)
            } catch (e: IOException) {
                job.problem(Fault.CANNOT_WRITE, name)
                skipTree(job, st, item, counted = false)
                return false
            }
            val children = try { st.list(item.ref) } catch (e: IOException) {
                job.problem(Fault.CANNOT_READ, item.name)
                return false
            }
            var all = true
            for (c in children) if (!one(job, st, c, dst, target, move)) all = false
            if (all) dst.setModified(target, item.modified)
            if (move && all) {
                try { st.delete(item.ref) } catch (e: IOException) { job.problem(Fault.CANNOT_DELETE, item.name); return false }
            }
            return all
        }
        if (move && st === dst) {
            // Rename replaces an existing file in one step.
            if (st.moveInto(item.ref, destDir, name) != null) {
                job.addBytes(item.size)
                job.fileDone()
                return true
            }
        }
        if (!copyFile(job, st, item, dst, destDir, name, replace, sync = move)) return false
        if (move) {
            try { st.delete(item.ref) } catch (e: IOException) { job.problem(Fault.CANNOT_DELETE, item.name); return false }
        }
        return true
    }

    private fun freeName(dst: Storage, destDir: String, item: Item): String =
        Names.keepBoth(item.name, item.isDir) { dst.child(destDir, it) != null }

    private fun skipTree(job: Job, st: Storage, item: Item, counted: Boolean) {
        val tally = Tally().also { measure(job, st, item, it) }
        if (counted) {
            repeat(tally.files) { job.fileSkipped(0) }
        } else {
            repeat(tally.files) { job.fileDone() }
        }
        job.addBytes(tally.bytes)
    }

    /**
     * Copies into a hidden part file and gives it the real name only when every byte arrived, so
     * a stopped copy never leaves half a file under a real name, and an overwrite destroys the
     * old file only after the new one is complete.
     */
    private fun copyFile(job: Job, st: Storage, item: Item, dst: Storage, destDir: String, name: String, replace: String?, sync: Boolean): Boolean {
        val partName = ".sfm-" + UUID.randomUUID().toString().take(8) + ".part"
        var part: String? = null
        var written = 0L
        try {
            part = dst.createFile(destDir, partName)
            st.openRead(item.ref).use { input ->
                dst.openWrite(part).use { out ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        job.checkpoint()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        written += n
                        job.addBytes(n.toLong())
                    }
                    out.flush()
                    // A move deletes the original next: make sure the copy is on the disk first.
                    if (sync && out is FileOutputStream) try { out.fd.sync() } catch (e: IOException) { }
                }
            }
            if (written < item.size) throw FaultException(Fault.INCOMPLETE, item.name)
            dst.setModified(part, item.modified)
            if (replace != null) dst.delete(replace)
            val done = dst.rename(part, name)
            dst.setModified(done, item.modified)
            job.fileDone()
            return true
        } catch (c: Cancelled) {
            part?.let { try { dst.delete(it) } catch (e: IOException) { } }
            throw c
        } catch (e: IOException) {
            part?.let { try { dst.delete(it) } catch (x: IOException) { } }
            val fault = when {
                e is FaultException -> e.fault
                part == null -> Fault.CANNOT_WRITE
                dst.freeSpace(destDir) in 0 until (item.size - written) -> Fault.NO_SPACE
                written == 0L && st.stat(item.ref) == null -> Fault.NOT_FOUND
                else -> Fault.CANNOT_WRITE
            }
            job.problem(fault, item.name, e.message ?: "")
            job.addBytes(item.size - written)
            job.fileDone()
            return false
        }
    }

    fun delete(job: Job, refs: List<String>) {
        val items = ArrayList<Item>()
        val tally = Tally()
        for (ref in refs) {
            val st = storages.of(ref)
            val item = st.stat(ref)
            if (item == null) { job.problem(Fault.NOT_FOUND, ref.substringAfterLast('/')); continue }
            items += item
            measure(job, st, item, tally)
        }
        job.totalFiles = tally.files
        job.totalBytes = tally.bytes
        for (item in items) deleteTree(job, storages.of(item.ref), item)
    }

    private fun deleteTree(job: Job, st: Storage, item: Item): Boolean {
        job.checkpoint()
        job.currentName = item.name
        var all = true
        if (item.isDir) {
            val children = try { st.list(item.ref) } catch (e: IOException) {
                job.problem(Fault.CANNOT_READ, item.name)
                return false
            }
            for (c in children) if (!deleteTree(job, st, c)) all = false
            if (!all) return false
        }
        return try {
            st.delete(item.ref)
            if (!item.isDir) { job.addBytes(item.size); job.fileDone() }
            true
        } catch (e: IOException) {
            job.problem(Fault.CANNOT_DELETE, item.name)
            false
        }
    }

    /** Total size and file count of a selection, for the Details window. */
    fun measure(refs: List<String>, cancelled: () -> Boolean): Pair<Int, Long> {
        var files = 0
        var bytes = 0L
        fun walk(st: Storage, item: Item) {
            if (cancelled()) return
            if (!item.isDir) { files++; bytes += item.size; return }
            val children = try { st.list(item.ref) } catch (e: IOException) { emptyList() }
            for (c in children) walk(st, c)
        }
        for (ref in refs) storages.stat(ref)?.let { walk(storages.of(ref), it) }
        return files to bytes
    }
}
