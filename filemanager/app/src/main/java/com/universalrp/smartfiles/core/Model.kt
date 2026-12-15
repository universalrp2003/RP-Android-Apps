package com.universalrp.smartfiles.core

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.attribute.BasicFileAttributes

/**
 * One file or folder on any kind of storage.
 *
 * [ref] is the absolute path of a file on the phone, or the document address of a file in a
 * location that was added through Android's folder picker. Nothing outside [Storage] looks
 * inside it.
 */
data class Item(
    val ref: String,
    val name: String,
    val isDir: Boolean,
    val size: Long,
    val modified: Long,
) {
    val hidden: Boolean get() = name.startsWith(".")
}

/** What went wrong, without words: the screen turns it into Tamil or English. */
enum class Fault {
    NOT_FOUND, INTO_ITSELF, CANNOT_READ, CANNOT_WRITE, CANNOT_DELETE, NO_SPACE, NAME_INVALID,
    INCOMPLETE, ENCRYPTED, WRONG_PASSWORD, DAMAGED, UNSUPPORTED, UNSAFE_PATH, NO_BIN, OTHER,
}

class Problem(val fault: Fault, val name: String, val detail: String = "")

class FaultException(val fault: Fault, val name: String, detail: String = "") : IOException(
    if (detail.isEmpty()) "$fault: $name" else "$fault: $name ($detail)"
)

/** Every kind of storage answers the same questions, so copying works between any two. */
interface Storage {
    fun handles(ref: String): Boolean
    fun stat(ref: String): Item?

    @Throws(IOException::class)
    fun list(dir: String): List<Item>
    fun parent(ref: String): String?
    fun child(dir: String, name: String): Item?

    @Throws(IOException::class)
    fun openRead(ref: String): InputStream

    /** Creates an empty file and returns its ref. Fails when the name is taken. */
    @Throws(IOException::class)
    fun createFile(dir: String, name: String): String

    @Throws(IOException::class)
    fun openWrite(ref: String): OutputStream

    @Throws(IOException::class)
    fun createDir(dir: String, name: String): String

    /** Deletes a file or an empty folder. */
    @Throws(IOException::class)
    fun delete(ref: String)

    @Throws(IOException::class)
    fun rename(ref: String, newName: String): String

    /** Moves without copying when the storage can; null when it cannot. */
    fun moveInto(ref: String, destDir: String, newName: String): String? = null
    fun setModified(ref: String, time: Long) {}
    fun freeSpace(dir: String): Long = -1
    fun isSame(a: String, b: String): Boolean = a == b

    /** True when [ref] is [dir] itself or lies below it. */
    fun isInside(ref: String, dir: String): Boolean
}

class Storages(private val all: List<Storage>) {
    fun of(ref: String): Storage =
        all.firstOrNull { it.handles(ref) } ?: throw FaultException(Fault.UNSUPPORTED, ref)
    fun stat(ref: String): Item? = all.firstOrNull { it.handles(ref) }?.stat(ref)
}

/** Files reachable by path: phone storage, and SD cards Android exposes as a path. */
class LocalStorage : Storage {
    override fun handles(ref: String) = ref.startsWith("/")

    private fun item(f: File): Item {
        val path = f.toPath()
        // A symbolic link is shown as a file and never entered: deleting or copying a folder
        // must not walk out of it through a link.
        val link = try { Files.isSymbolicLink(path) } catch (e: Exception) { false }
        val attrs = try {
            if (link) Files.readAttributes(path, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
            else Files.readAttributes(path, BasicFileAttributes::class.java)
        } catch (e: Exception) { null }
        val name = f.name.ifEmpty { "/" }
        if (attrs == null) return Item(f.path, name, !link && f.isDirectory, if (f.isFile) f.length() else 0, f.lastModified())
        val dir = !link && attrs.isDirectory
        return Item(f.path, name, dir, if (dir) 0 else attrs.size(), attrs.lastModifiedTime().toMillis())
    }

    override fun stat(ref: String): Item? {
        val f = File(ref)
        return if (f.exists() || Files.isSymbolicLink(f.toPath())) item(f) else null
    }

    override fun list(dir: String): List<Item> {
        val files = File(dir).listFiles() ?: throw FaultException(Fault.CANNOT_READ, File(dir).name)
        return files.map(::item)
    }

    override fun parent(ref: String): String? = File(ref).parent
    override fun child(dir: String, name: String): Item? = stat(File(dir, name).path)
    override fun openRead(ref: String): InputStream = FileInputStream(ref)

    override fun createFile(dir: String, name: String): String {
        val f = File(dir, name)
        if (!f.createNewFile()) throw FaultException(Fault.CANNOT_WRITE, name)
        return f.path
    }

    override fun openWrite(ref: String): OutputStream = FileOutputStream(ref)

    override fun createDir(dir: String, name: String): String {
        val f = File(dir, name)
        if (f.exists() || !f.mkdir()) throw FaultException(Fault.CANNOT_WRITE, name)
        return f.path
    }

    override fun delete(ref: String) {
        val f = File(ref)
        if (!f.delete() && (f.exists() || Files.isSymbolicLink(f.toPath()))) throw FaultException(Fault.CANNOT_DELETE, f.name)
    }

    override fun rename(ref: String, newName: String): String {
        val from = File(ref)
        val to = File(from.parentFile, newName)
        // On a case-insensitive card "a.txt" and "A.txt" are one file: allow that rename.
        val sameFile = to.exists() && from.canonicalPath.equals(to.canonicalPath, ignoreCase = true) &&
            Files.isSameFile(from.toPath(), to.toPath())
        if (to.exists() && !sameFile) throw FaultException(Fault.CANNOT_WRITE, newName)
        if (!from.renameTo(to)) throw FaultException(Fault.CANNOT_WRITE, newName)
        return to.path
    }

    override fun moveInto(ref: String, destDir: String, newName: String): String? {
        val to = File(destDir, newName)
        return if (File(ref).renameTo(to)) to.path else null
    }

    override fun setModified(ref: String, time: Long) {
        if (time > 0) File(ref).setLastModified(time)
    }

    override fun freeSpace(dir: String): Long = File(dir).usableSpace.let { if (it > 0) it else -1 }

    override fun isSame(a: String, b: String): Boolean {
        if (a == b) return true
        return try { File(a).canonicalPath == File(b).canonicalPath } catch (e: IOException) { false }
    }

    override fun isInside(ref: String, dir: String): Boolean {
        val r = try { File(ref).canonicalPath } catch (e: IOException) { ref }
        val d = try { File(dir).canonicalPath } catch (e: IOException) { dir }
        return r == d || r.startsWith(d.trimEnd('/') + "/")
    }
}
