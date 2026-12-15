package com.universalrp.smartfiles.core

import java.io.File
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom

/**
 * The recycle bin.
 *
 * Each storage volume keeps its own hidden bin folder at its top, so that binning a file is a
 * rename on the same volume: instant, whatever the size, and it needs no free space. Beside each
 * binned item lies a small text file that remembers where it came from and when.
 *
 *     <volume>/.SmartFileManagerBin/
 *         .nomedia                      keeps binned photos out of the gallery
 *         <id>/<original name>          the item itself, untouched
 *         <id>.info                     version, time, size, kind, original path
 */
class Trash(private val volumes: () -> List<File>) {

    class Entry(
        val id: String,
        val bin: File,
        val name: String,
        val originalPath: String,
        val deletedAt: Long,
        val size: Long,
        val isDir: Boolean,
    ) {
        val payload: File get() = File(File(bin, id), name)
        internal val holder: File get() = File(bin, id)
        internal val info: File get() = File(bin, "$id.info")
    }

    companion object {
        const val BIN_NAME = ".SmartFileManagerBin"
        private val random = SecureRandom()
    }

    private fun volumeOf(file: File): File? {
        val path = try { file.canonicalPath } catch (e: IOException) { file.absolutePath }
        return volumes().map { try { it.canonicalFile } catch (e: IOException) { it } }
            .filter { path.startsWith(it.path.trimEnd('/') + "/") }
            .maxByOrNull { it.path.length }
    }

    fun isInBin(file: File): Boolean {
        val volume = volumeOf(file) ?: return false
        val bin = File(volume, BIN_NAME).path
        val path = try { file.canonicalPath } catch (e: IOException) { file.absolutePath }
        return path == bin || path.startsWith("$bin/")
    }

    /** True when a deleted [file] can go to a bin (it lies on a volume that has one). */
    fun canBin(file: File): Boolean = volumeOf(file) != null && !isInBin(file)

    private fun sizeOf(file: File, checkpoint: () -> Unit): Long {
        checkpoint()
        if (java.nio.file.Files.isSymbolicLink(file.toPath())) return 0
        if (!file.isDirectory) return file.length()
        var total = 0L
        for (c in file.listFiles() ?: emptyArray()) total += sizeOf(c, checkpoint)
        return total
    }

    /** Moves [file] into its volume's bin. Throws [FaultException] with [Fault.NO_BIN] when it cannot. */
    fun bin(file: File, now: Long = System.currentTimeMillis(), checkpoint: () -> Unit = {}): Entry {
        val volume = volumeOf(file) ?: throw FaultException(Fault.NO_BIN, file.name)
        if (isInBin(file)) throw FaultException(Fault.NO_BIN, file.name)
        if (!file.exists()) throw FaultException(Fault.NOT_FOUND, file.name)
        val bin = File(volume, BIN_NAME)
        if (!bin.isDirectory && !bin.mkdirs()) throw FaultException(Fault.NO_BIN, file.name)
        File(bin, ".nomedia").let { if (!it.exists()) try { it.createNewFile() } catch (e: IOException) { } }
        val isDir = file.isDirectory
        val size = sizeOf(file, checkpoint)
        val id = now.toString() + "-" + ByteArray(4).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val entry = Entry(id, bin, file.name, file.absolutePath, now, size, isDir)
        if (!entry.holder.mkdir()) throw FaultException(Fault.NO_BIN, file.name)
        // The note is written first: an item in the bin without its note could not be put back.
        try {
            entry.info.writeText(
                listOf("1", now.toString(), size.toString(), if (isDir) "d" else "f",
                    URLEncoder.encode(file.absolutePath, "UTF-8")).joinToString("\n") + "\n",
                Charsets.UTF_8,
            )
        } catch (e: IOException) {
            entry.holder.delete()
            throw FaultException(Fault.NO_BIN, file.name)
        }
        if (!file.renameTo(entry.payload)) {
            entry.info.delete()
            entry.holder.delete()
            throw FaultException(Fault.NO_BIN, file.name)
        }
        return entry
    }

    private fun read(bin: File, info: File): Entry? {
        val id = info.name.removeSuffix(".info")
        val lines = try { info.readLines(Charsets.UTF_8) } catch (e: IOException) { return null }
        if (lines.size < 5 || lines[0] != "1") return null
        val path = try { URLDecoder.decode(lines[4], "UTF-8") } catch (e: Exception) { return null }
        val name = File(path).name
        val entry = Entry(id, bin, name, path, lines[1].toLongOrNull() ?: 0, lines[2].toLongOrNull() ?: 0, lines[3] == "d")
        return if (entry.payload.exists()) entry else null
    }

    /** Everything in every bin, newest first. */
    fun list(): List<Entry> {
        val out = ArrayList<Entry>()
        for (volume in volumes()) {
            val bin = File(volume, BIN_NAME)
            val infos = bin.listFiles { f -> f.isFile && f.name.endsWith(".info") } ?: continue
            for (info in infos) read(bin, info)?.let(out::add)
        }
        return out.sortedByDescending { it.deletedAt }
    }

    /**
     * Puts an item back where it was. The folder is made again if it is gone; if something else
     * now has the name, the restored item gets "name (1)". Returns the path it now has.
     */
    fun restore(entry: Entry): File {
        val original = File(entry.originalPath)
        val parent = original.parentFile ?: throw FaultException(Fault.CANNOT_WRITE, entry.name)
        if (!parent.isDirectory && !parent.mkdirs()) throw FaultException(Fault.CANNOT_WRITE, entry.name)
        val name = Names.keepBoth(original.name, entry.isDir) { File(parent, it).exists() }
        val target = File(parent, name)
        if (!entry.payload.renameTo(target)) throw FaultException(Fault.CANNOT_WRITE, entry.name)
        entry.info.delete()
        entry.holder.delete()
        return target
    }

    private fun deleteTree(file: File, checkpoint: () -> Unit, onFile: (Long) -> Unit): Boolean {
        checkpoint()
        var ok = true
        val link = java.nio.file.Files.isSymbolicLink(file.toPath())
        val isDir = !link && file.isDirectory
        if (isDir) {
            for (c in file.listFiles() ?: emptyArray()) if (!deleteTree(c, checkpoint, onFile)) ok = false
        }
        val size = if (!isDir && !link) file.length() else 0
        if (!file.delete() && file.exists()) return false
        if (!isDir) onFile(size)
        return ok
    }

    fun deleteForever(entry: Entry, checkpoint: () -> Unit = {}, onFile: (Long) -> Unit = {}): Boolean {
        val ok = deleteTree(entry.payload, checkpoint, onFile)
        if (ok) {
            entry.holder.delete()
            entry.info.delete()
        }
        return ok
    }

    /** Removes what has been in the bin longer than [days]. Returns how many items went. */
    fun purge(days: Int, now: Long = System.currentTimeMillis()): Int {
        if (days <= 0) return 0
        val limit = now - days * 24L * 60 * 60 * 1000
        var removed = 0
        for (entry in list()) if (entry.deletedAt < limit && deleteForever(entry)) removed++
        return removed
    }

    fun totalSize(): Long = list().sumOf { it.size }
}
