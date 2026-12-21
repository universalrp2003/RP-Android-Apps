package com.universalrp.tvguard.care

import android.system.Os
import android.system.OsConstants
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption

/** Direct files in Downloads only. Never recurses, follows symlinks or deletes during listing. */
data class DownloadFile(val path: String, val name: String, val bytes: Long, val device: Long, val inode: Long, val modified: Long)
data class DownloadResult(val files: List<DownloadFile>, val truncated: Boolean)

object DownloadsPreview {
    private const val LIMIT = 500

    fun list(directory: File): DownloadResult {
        val root = directory.canonicalFile
        require(root.isDirectory) { "Downloads unavailable" }
        val result = mutableListOf<DownloadFile>()
        var count = 0
        var truncated = false
        Files.newDirectoryStream(root.toPath()).use { entries ->
            val iterator = entries.iterator()
            while (iterator.hasNext()) {
                if (count == LIMIT) { truncated = true; break }
                val path = iterator.next()
                count++
                try {
                    if (Files.isSymbolicLink(path) || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) continue
                    val stat = Os.lstat(path.toString())
                    if (!OsConstants.S_ISREG(stat.st_mode)) continue
                    result.add(DownloadFile(path.toString(), path.fileName.toString(), stat.st_size, stat.st_dev, stat.st_ino, stat.st_mtime))
                } catch (_: Exception) { /* Entry may disappear or be inaccessible. */ }
            }
        }
        return DownloadResult(result.sortedByDescending { it.bytes }.take(50), truncated)
    }

    /** Only after confirmation. Recheck direct parent and identity; deleting a link never follows its target. */
    fun delete(directory: File, file: DownloadFile): Boolean = try {
        val root = directory.canonicalFile
        val target = File(file.path)
        if (target.parentFile?.canonicalFile != root || target.name != file.name || Files.isSymbolicLink(target.toPath())) false
        else {
            val stat = Os.lstat(target.path)
            if (!OsConstants.S_ISREG(stat.st_mode) || stat.st_dev != file.device || stat.st_ino != file.inode ||
                stat.st_size != file.bytes || stat.st_mtime != file.modified) false
            else { Files.delete(target.toPath()); true }
        }
    } catch (_: Exception) { false }
}
