package com.universalrp.smartfiles.core

import org.apache.commons.compress.MemoryLimitException
import org.apache.commons.compress.PasswordRequiredException
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.sevenz.SevenZMethodConfiguration
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.zip.Zip64Mode
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipFile
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.tukaani.xz.LZMA2Options
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipException

enum class ArchiveType(val suffixes: List<String>, val canCreate: Boolean) {
    ZIP(listOf(".zip", ".jar", ".apk"), true),
    SEVEN_Z(listOf(".7z"), true),
    TAR_GZ(listOf(".tar.gz", ".tgz"), true),
    TAR_BZ2(listOf(".tar.bz2", ".tbz2"), false),
    TAR_XZ(listOf(".tar.xz", ".txz"), false),
    TAR(listOf(".tar"), true),
}

class ArchiveEntryInfo(
    /** Folders and name joined by "/", already made safe. Null when the entry points outside. */
    val path: String,
    val isDir: Boolean,
    val size: Long,
    val modified: Long,
    val encrypted: Boolean,
)

/**
 * Opens, extracts and makes ZIP, 7z and TAR archives.
 *
 * An archive is data from someone else. Three rules hold for every entry: its path is rebuilt
 * from its parts and can never leave the chosen folder ("zip slip"); a link stored in the archive
 * is never created; and a name the phone cannot store is changed, not obeyed.
 */
object Archives {
    /** The most memory the 7z reader may ask for at once. A larger dictionary is refused. */
    private const val SEVEN_Z_MEMORY_KIB = 192 * 1024

    fun typeOf(name: String): ArchiveType? {
        val lower = name.lowercase(Locale.ROOT)
        return ArchiveType.values().firstOrNull { t -> t.suffixes.any { lower.endsWith(it) } }
    }

    /** The archive's name without its ending: "photos.tar.gz" gives "photos". */
    fun stem(name: String): String {
        val lower = name.lowercase(Locale.ROOT)
        val suffix = ArchiveType.values().flatMap { it.suffixes }.sortedByDescending { it.length }
            .firstOrNull { lower.endsWith(it) && name.length > it.length }
        return if (suffix == null) name else name.dropLast(suffix.length)
    }

    /** Splits a stored path into safe parts, or null when it tries to climb out with "..". */
    fun safeParts(raw: String): List<String>? {
        val parts = raw.split('/', '\\').filter { it.isNotEmpty() && it != "." }
        if (parts.any { it == ".." }) return null
        return parts.map(Names::sanitize)
    }

    private fun fault(e: Exception, name: String, hadPassword: Boolean): FaultException = when (e) {
        is FaultException -> e
        is PasswordRequiredException -> FaultException(Fault.ENCRYPTED, name)
        is MemoryLimitException -> FaultException(Fault.UNSUPPORTED, name, "needs too much memory")
        is ZipException -> FaultException(Fault.DAMAGED, name, e.message ?: "")
        else -> FaultException(if (hadPassword) Fault.WRONG_PASSWORD else Fault.DAMAGED, name, e.message ?: "")
    }

    private fun open7z(file: File, password: CharArray?): SevenZFile {
        val builder = SevenZFile.builder().setFile(file).setMaxMemoryLimitKb(SEVEN_Z_MEMORY_KIB)
        if (password != null) builder.setPassword(password)
        return builder.get()
    }

    private class Counting(input: InputStream, private val onRead: (Long) -> Unit) : FilterInputStream(input) {
        override fun read(): Int = super.read().also { if (it >= 0) onRead(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) onRead(it.toLong()) }
    }

    private fun tarStream(type: ArchiveType, file: File, onRead: (Long) -> Unit): TarArchiveInputStream {
        val raw = Counting(BufferedInputStream(FileInputStream(file), 64 * 1024), onRead)
        val plain: InputStream = try {
            when (type) {
                ArchiveType.TAR_GZ -> GzipCompressorInputStream(raw, true)
                ArchiveType.TAR_BZ2 -> BZip2CompressorInputStream(raw, true)
                ArchiveType.TAR_XZ -> XZCompressorInputStream(raw, true)
                else -> raw
            }
        } catch (e: IOException) {
            raw.close()
            throw e
        }
        return TarArchiveInputStream(plain)
    }

    /** One entry as the archive stores it, with a way to read its bytes. */
    private class Raw(val name: String, val isDir: Boolean, val size: Long, val modified: Long,
                      val encrypted: Boolean, val link: Boolean, val readable: Boolean)

    /** Visits every entry in turn. [visit] may read the entry's bytes through the function it gets. */
    private fun walk(file: File, password: CharArray?, onCompressedRead: (Long) -> Unit,
                     visit: (Raw, (ByteArray) -> Int) -> Unit) {
        val type = typeOf(file.name) ?: throw FaultException(Fault.UNSUPPORTED, file.name)
        try {
            when (type) {
                ArchiveType.ZIP -> if (password != null) {
                    net.lingala.zip4j.ZipFile(file, password).use { zip ->
                        // Check the password before showing entries or creating an extraction folder.
                        zip.fileHeaders.firstOrNull { it.isEncrypted && !it.isDirectory }?.let { first ->
                            zip.getInputStream(first).use { it.read() }
                        }
                        for (entry in zip.fileHeaders) {
                            val raw = Raw(entry.fileName, entry.isDirectory, entry.uncompressedSize,
                                entry.lastModifiedTimeEpoch, false, false, true)
                            var stream: InputStream? = null
                            try {
                                visit(raw) { buffer ->
                                    val input = stream ?: zip.getInputStream(entry).also { stream = it }
                                    input.read(buffer)
                                }
                            } finally { stream?.close() }
                        }
                    }
                } else ZipFile.builder().setFile(file).get().use { zip ->
                    for (e in zip.entries.toList()) {
                        val encrypted = e.generalPurposeBit.usesEncryption()
                        if (encrypted) throw FaultException(Fault.ENCRYPTED, file.name)
                        val readable = !encrypted && zip.canReadEntryData(e)
                        val raw = Raw(e.name, e.isDirectory, e.size.coerceAtLeast(0), e.time.coerceAtLeast(0), encrypted, e.isUnixSymlink, readable)
                        var stream: InputStream? = null
                        try {
                            visit(raw) { buffer ->
                                val s = stream ?: zip.getInputStream(e).also { stream = it }
                                s.read(buffer)
                            }
                        } finally {
                            stream?.close()
                        }
                    }
                }
                ArchiveType.SEVEN_Z -> open7z(file, password).use { sz ->
                    while (true) {
                        val e = sz.nextEntry ?: break
                        val time = if (e.hasLastModifiedDate) e.lastModifiedDate.time else 0
                        visit(Raw(e.name ?: "", e.isDirectory, e.size.coerceAtLeast(0), time, false, false, true)) { buffer -> sz.read(buffer) }
                    }
                }
                else -> tarStream(type, file, onCompressedRead).use { tar ->
                    while (true) {
                        val e = tar.nextEntry ?: break
                        val link = e.isSymbolicLink || e.isLink
                        val readable = e.isFile && !link
                        visit(Raw(e.name, e.isDirectory, e.size.coerceAtLeast(0), e.lastModifiedDate?.time ?: 0, false, link, readable || e.isDirectory)) { buffer -> tar.read(buffer) }
                    }
                }
            }
        } catch (c: Cancelled) {
            throw c
        } catch (e: IOException) {
            throw fault(e, file.name, password != null)
        } catch (e: RuntimeException) {
            // The readers throw unchecked exceptions for some damaged inputs.
            if (e is Cancelled) throw e
            throw fault(e, file.name, password != null)
        }
    }

    /** The contents, without extracting anything. Unsafe entries are left out. */
    fun list(file: File, password: CharArray? = null, checkpoint: () -> Unit = {}): List<ArchiveEntryInfo> {
        val out = ArrayList<ArchiveEntryInfo>()
        walk(file, password, {}) { raw, _ ->
            checkpoint()
            val parts = safeParts(raw.name)
            if (parts != null && parts.isNotEmpty() && !raw.link) {
                out.add(ArchiveEntryInfo(parts.joinToString("/"), raw.isDir, raw.size, raw.modified, raw.encrypted))
            }
        }
        return out
    }

    /**
     * Extracts into a new folder inside [destDir], named after the archive, and returns it.
     * [only] limits the work to those entry paths; a folder path takes everything below it.
     */
    fun extract(job: Job, file: File, destDir: File, only: Set<String>? = null, password: CharArray? = null): File {
        val type = typeOf(file.name) ?: throw FaultException(Fault.UNSUPPORTED, file.name)
        if (!destDir.isDirectory) throw FaultException(Fault.NOT_FOUND, destDir.name)
        fun wanted(path: String) = only == null || only.any { path == it || path.startsWith("$it/") }
        val streamed = type != ArchiveType.ZIP && type != ArchiveType.SEVEN_Z
        if (streamed) {
            job.totalBytes = file.length()
        } else {
            val entries = list(file, password) { job.checkpoint() }.filter { !it.isDir && wanted(it.path) }
            job.totalBytes = entries.sumOf { it.size }
            job.totalFiles = entries.size
            val free = destDir.usableSpace
            if (free in 1 until job.totalBytes) throw FaultException(Fault.NO_SPACE, Names.size(job.totalBytes - free))
        }
        val folderName = Names.keepBoth(Names.sanitize(stem(file.name)), true) { File(destDir, it).exists() }
        val target = File(destDir, folderName)
        if (!target.mkdir()) throw FaultException(Fault.CANNOT_WRITE, folderName)
        val root = target.canonicalPath
        job.result = target.path
        val buffer = ByteArray(128 * 1024)
        walk(file, password, { if (streamed) job.addBytes(it) }) { raw, read ->
            job.checkpoint()
            val parts = safeParts(raw.name)
            if (parts == null) {
                job.problem(Fault.UNSAFE_PATH, raw.name.take(120))
                return@walk
            }
            if (parts.isEmpty()) return@walk
            val path = parts.joinToString("/")
            if (!wanted(path)) return@walk
            val out = File(target, path)
            // Belt and braces: whatever the parts were, the result must lie inside the new folder.
            if (!out.canonicalPath.startsWith("$root/")) {
                job.problem(Fault.UNSAFE_PATH, raw.name.take(120))
                return@walk
            }
            job.currentName = parts.last()
            if (raw.isDir) {
                out.mkdirs()
                return@walk
            }
            if (raw.link) return@walk
            if (raw.encrypted) { job.problem(Fault.ENCRYPTED, path); job.fileDone(); return@walk }
            if (!raw.readable) { job.problem(Fault.UNSUPPORTED, path); job.fileDone(); return@walk }
            out.parentFile?.mkdirs()
            if (out.exists()) {
                // Two entries with one name (or names that differ only in letters the phone ignores).
                job.problem(Fault.CANNOT_WRITE, path)
                job.fileDone()
                return@walk
            }
            try {
                var outOfSpace = false
                FileOutputStream(out).use { stream ->
                    var sinceCheck = 0L
                    while (true) {
                        job.checkpoint()
                        val n = read(buffer)
                        if (n < 0) break
                        stream.write(buffer, 0, n)
                        if (!streamed) job.addBytes(n.toLong())
                        // Safety floor: never let extraction fill the device. Re-check the
                        // free space every 8 MB and stop (below) with 64 MB still free.
                        sinceCheck += n
                        if (sinceCheck >= 8L * 1024 * 1024) {
                            sinceCheck = 0
                            if ((out.parentFile?.usableSpace ?: Long.MAX_VALUE) < 64L * 1024 * 1024) {
                                outOfSpace = true
                                break
                            }
                        }
                    }
                }
                if (outOfSpace) {
                    out.delete()
                    throw FaultException(Fault.NO_SPACE, path)
                }
                if (raw.modified > 0) out.setLastModified(raw.modified)
                job.fileDone()
            } catch (c: Cancelled) {
                out.delete()
                throw c
            } catch (e: IOException) {
                out.delete()
                if (out.parentFile?.usableSpace ?: 1 < 4096) throw FaultException(Fault.NO_SPACE, path)
                throw e
            }
        }
        return target
    }

    private class Source(val file: File, val entryName: String)

    private fun collect(job: Job, file: File, entryName: String, into: MutableList<Source>) {
        job.checkpoint()
        if (Files.isSymbolicLink(file.toPath())) return
        if (file.isDirectory) {
            into.add(Source(file, "$entryName/"))
            for (c in (file.listFiles() ?: emptyArray()).sortedBy { it.name }) {
                if (c.name == Trash.BIN_NAME) continue
                collect(job, c, "$entryName/${c.name}", into)
            }
        } else if (file.isFile) {
            into.add(Source(file, entryName))
        }
    }

    /** Makes one archive from files and folders. Written under a hidden part name until complete. */
    fun create(job: Job, type: ArchiveType, sources: List<File>, dest: File, password: CharArray? = null): File {
        require(password == null || (type == ArchiveType.ZIP && password.isNotEmpty()))
        if (!type.canCreate) throw FaultException(Fault.UNSUPPORTED, dest.name)
        if (dest.exists()) throw FaultException(Fault.CANNOT_WRITE, dest.name)
        val all = ArrayList<Source>()
        for (s in sources) collect(job, s, s.name, all)
        job.totalFiles = all.count { !it.entryName.endsWith("/") }
        job.totalBytes = all.sumOf { if (it.entryName.endsWith("/")) 0 else it.file.length() }
        val parent = dest.parentFile ?: throw FaultException(Fault.CANNOT_WRITE, dest.name)
        val part = File(parent, ".sfm-" + UUID.randomUUID().toString().take(8) + ".part")
        val buffer = ByteArray(128 * 1024)
        fun pump(source: Source, write: (ByteArray, Int) -> Unit) {
            job.currentName = source.file.name
            FileInputStream(source.file).use { input ->
                while (true) {
                    job.checkpoint()
                    val n = input.read(buffer)
                    if (n < 0) break
                    write(buffer, n)
                    job.addBytes(n.toLong())
                }
            }
            job.fileDone()
        }
        try {
            when (type) {
                ArchiveType.ZIP -> if (password != null) {
                    net.lingala.zip4j.io.outputstream.ZipOutputStream(FileOutputStream(part), password).use { zip ->
                        for (s in all) {
                            job.checkpoint()
                            val directory = s.entryName.endsWith('/')
                            val params = net.lingala.zip4j.model.ZipParameters().apply {
                                fileNameInZip = s.entryName
                                lastModifiedFileTime = s.file.lastModified()
                                isEncryptFiles = !directory
                                encryptionMethod = net.lingala.zip4j.model.enums.EncryptionMethod.AES
                                aesKeyStrength = net.lingala.zip4j.model.enums.AesKeyStrength.KEY_STRENGTH_256
                            }
                            zip.putNextEntry(params)
                            if (!directory) pump(s) { b, n -> zip.write(b, 0, n) }
                            zip.closeEntry()
                        }
                    }
                } else ZipArchiveOutputStream(part).use { zip ->
                    zip.setUseZip64(Zip64Mode.AsNeeded)
                    for (s in all) {
                        val entry = ZipArchiveEntry(s.file, s.entryName)
                        zip.putArchiveEntry(entry)
                        if (!s.entryName.endsWith("/")) pump(s) { b, n -> zip.write(b, 0, n) }
                        zip.closeArchiveEntry()
                    }
                    zip.finish()
                }
                ArchiveType.SEVEN_Z -> SevenZOutputFile(part).use { sz ->
                    // Preset 3 keeps the compressor's memory near 30 MB; the default wants about 90 MB.
                    sz.setContentMethods(listOf(SevenZMethodConfiguration(SevenZMethod.LZMA2, LZMA2Options(3))))
                    for (s in all) {
                        val entry = sz.createArchiveEntry(s.file, s.entryName.trimEnd('/'))
                        sz.putArchiveEntry(entry)
                        if (!s.entryName.endsWith("/")) pump(s) { b, n -> sz.write(b, 0, n) }
                        sz.closeArchiveEntry()
                    }
                    sz.finish()
                }
                else -> {
                    val file = BufferedOutputStream(FileOutputStream(part), 64 * 1024)
                    val wrapped = if (type == ArchiveType.TAR_GZ) GzipCompressorOutputStream(file) else file
                    TarArchiveOutputStream(wrapped).use { tar ->
                        tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                        tar.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
                        for (s in all) {
                            val entry = tar.createArchiveEntry(s.file, s.entryName)
                            tar.putArchiveEntry(entry)
                            if (!s.entryName.endsWith("/")) pump(s) { b, n -> tar.write(b, 0, n) }
                            tar.closeArchiveEntry()
                        }
                        tar.finish()
                    }
                }
            }
            if (dest.exists() || !part.renameTo(dest)) throw FaultException(Fault.CANNOT_WRITE, dest.name)
            job.result = dest.path
            return dest
        } catch (c: Cancelled) {
            part.delete()
            throw c
        } catch (e: IOException) {
            part.delete()
            if (e is FaultException) throw e
            if (parent.usableSpace < 4096) throw FaultException(Fault.NO_SPACE, dest.name)
            throw FaultException(Fault.CANNOT_WRITE, dest.name, e.message ?: "")
        }
    }
}
