package com.rpideas.secretmessage.wifitest

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.io.FileOutputStream

/** Copies a completed, verified private snapshot into public Downloads. Never opens the result. */
internal object AttachmentDownloads {
    fun save(context: Context, source: File, peerName: String): Uri {
        require(source.isFile && source.length() in 1..AttachmentReceiveGuard.MAX_BYTES)
        val safe = downloadName(peerName)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) saveScoped(context, source, safe)
        else saveLegacy(context, source, safe)
    }

    private fun saveScoped(context: Context, source: File, name: String): Uri {
        check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            // The peer-supplied type is untrusted. Preserve the filename but do not auto-open.
            put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("Could not create download")
        try {
            val stream = resolver.openOutputStream(uri, "w") ?: error("Could not write download")
            source.inputStream().use { input -> stream.use { input.copyTo(it) } }
            val published = resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            check(published == 1) { "Could not finish download" }
            return uri
        } catch (failure: Exception) {
            // Delete a failed pending entry; no incomplete file is intentionally exposed.
            try { if (resolver.delete(uri, null, null) != 1) failure.addSuppressed(IllegalStateException("Could not remove pending download")) }
            catch (cleanup: Exception) { failure.addSuppressed(cleanup) }
            throw failure
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacy(context: Context, source: File, name: String): Uri {
        val directory = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        check(directory.isDirectory || directory.mkdirs()) { "Downloads unavailable" }
        // O_EXCL avoids overwriting another download; O_NOFOLLOW rejects a symlink at the target.
        for (number in 0..999) {
            val candidate = File(directory, if (number == 0) name else uniqueName(name, number))
            val fd = try {
                Os.open(candidate.absolutePath, OsConstants.O_WRONLY or OsConstants.O_CREAT or OsConstants.O_EXCL or OsConstants.O_NOFOLLOW, 438)
            } catch (failure: ErrnoException) {
                if (failure.errno == OsConstants.EEXIST) continue
                throw failure
            }
            try {
                FileOutputStream(fd).use { output -> source.inputStream().use { it.copyTo(output) } }
                MediaScannerConnection.scanFile(context, arrayOf(candidate.absolutePath), null, null)
                return Uri.fromFile(candidate)
            } catch (failure: Exception) {
                if (candidate.exists() && !candidate.delete()) failure.addSuppressed(IllegalStateException("Could not remove partial download"))
                throw failure
            }
        }
        error("Too many files with this name")
    }

    internal fun downloadName(peerName: String): String = AttachmentUiController.safeName(peerName).let {
        // Do not allow hidden files such as .nomedia to alter the Downloads directory.
        if (it.startsWith('.')) "attachment$it" else it
    }

    internal fun uniqueName(name: String, number: Int): String {
        require(number in 1..999)
        val dot = name.lastIndexOf('.').takeIf { it > 0 && it < name.lastIndex } ?: name.length
        return name.substring(0, dot) + " ($number)" + name.substring(dot)
    }
}
