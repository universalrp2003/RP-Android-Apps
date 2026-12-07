package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.system.Os
import android.system.OsConstants
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest

/** Automatic public copies for Phone to Phone, separate from the encrypted mailbox. */
internal object PhoneDownloads {
    private const val SUBDIRECTORY = "Phone to Phone"
    private const val RELATIVE = "Download/Phone to Phone/"
    private val lock = Any()

    fun enabled(context: Context) = context.packageName == "com.rpideas.phonetophone" ||
        context.packageName == "com.rpideas.phonetophone.debug"

    fun needsPermission(context: Context): Boolean = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
        (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED)

    /** Stable transfer ID makes crash recovery possible without overwriting an unrelated download. */
    internal fun publicName(offer: AttachmentSignalCodec.Frame.Offer): String {
        require(offer.id.matches(Regex("[0-9a-f]{32}")))
        val original = AttachmentDownloads.downloadName(offer.name)
        val dot = original.lastIndexOf('.').takeIf { it > 0 && it < original.lastIndex } ?: original.length
        return original.substring(0, dot) + " [" + offer.id + "]" + original.substring(dot)
    }

    /** A successful private marker prevents re-creating a copy deliberately deleted by the user. */
    fun export(context: Context, offer: AttachmentSignalCodec.Frame.Offer, input: () -> InputStream) = synchronized(lock) {
        require(enabled(context))
        if (needsPermission(context)) throw SecurityException("Downloads permission is needed")
        val markerDir = File(context.noBackupFilesDir, "phone-public-downloads-v1")
        check(markerDir.isDirectory || markerDir.mkdirs())
        val name = publicName(offer)
        val marker = File(markerDir, offer.id)
        if (marker.isFile) return@synchronized
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) scoped(context, offer, name, input)
        else legacy(context, offer, name, input)
        // A crash before this marker is reconciled against the complete file on the next attempt.
        val temporary = File(markerDir, ".${offer.id}.pending")
        FileOutputStream(temporary).use { stream -> stream.write(1); stream.fd.sync() }
        check(temporary.renameTo(marker)) { "Could not record saved download" }
    }

    private fun copyVerified(input: InputStream, output: java.io.OutputStream, offer: AttachmentSignalCodec.Frame.Offer) {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(32 * 1024)
        var count = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            if (n == 0) continue
            count += n
            check(count <= offer.size) { "Download is larger than expected" }
            digest.update(buffer, 0, n); output.write(buffer, 0, n)
        }
        check(count == offer.size && MessageDigest.isEqual(digest.digest(), offer.sha256)) { "Download verification failed" }
    }

    private fun matches(input: InputStream, offer: AttachmentSignalCodec.Frame.Offer): Boolean = try {
        input.use { copyVerified(it, object : java.io.OutputStream() { override fun write(b: Int) {} ; override fun write(b: ByteArray, off: Int, len: Int) {} }, offer) }; true
    } catch (_: Exception) { false }

    @Suppress("DEPRECATION")
    private fun scoped(context: Context, offer: AttachmentSignalCodec.Frame.Offer, name: String, source: () -> InputStream) {
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val query = MediaStore.setIncludePending(collection)
        val columns = arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.IS_PENDING, MediaStore.Downloads.OWNER_PACKAGE_NAME)
        val rows = mutableListOf<Pair<Uri, Boolean>>()
        resolver.query(query, columns, "${MediaStore.Downloads.DISPLAY_NAME}=? AND ${MediaStore.Downloads.RELATIVE_PATH}=?",
            arrayOf(name, RELATIVE), null)?.use { cursor ->
            while (cursor.moveToNext()) {
                if (cursor.getString(2) == context.packageName) rows.add(ContentUris.withAppendedId(collection, cursor.getLong(0)) to (cursor.getInt(1) != 0))
            }
        } ?: error("Cannot inspect Downloads")
        for ((uri, pending) in rows) {
            if (pending) {
                check(resolver.delete(uri, null, null) == 1) { "Cannot remove unfinished download" }
            } else {
                val existing = resolver.openInputStream(uri) ?: error("Cannot verify previous download")
                check(matches(existing, offer)) { "A different download already uses this name" }
                return
            }
        }
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, MediaOpener.mimeTypeOf(File(name)).let { if (it == "*/*") "application/octet-stream" else it })
            put(MediaStore.Downloads.RELATIVE_PATH, RELATIVE)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: error("Cannot create download")
        try {
            // MediaStore may silently rename on a collision. Never publish an ambiguous duplicate.
            resolver.query(uri, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)?.use {
                check(it.moveToFirst() && it.getString(0) == name) { "Download name already in use" }
            } ?: error("Cannot inspect new download")
            source().use { input ->
                val output = resolver.openOutputStream(uri, "w") ?: error("Cannot write download")
                output.use { copyVerified(input, it, offer) }
            }
            check(resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null) == 1)
        } catch (failure: Exception) {
            try { if (resolver.delete(uri, null, null) != 1) failure.addSuppressed(IllegalStateException("Could not remove incomplete download")) }
            catch (cleanup: Exception) { failure.addSuppressed(cleanup) }
            throw failure
        }
    }

    @Suppress("DEPRECATION")
    private fun legacy(context: Context, offer: AttachmentSignalCodec.Frame.Offer, name: String, source: () -> InputStream) {
        val directory = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), SUBDIRECTORY)
        if (!directory.isDirectory && !directory.mkdirs()) {
            val reason = runCatching { Os.mkdir(directory.absolutePath, 511) }.exceptionOrNull()
            if (!directory.isDirectory) throw IllegalStateException(
                "Downloads unavailable (${Environment.getExternalStorageState()}): $reason", reason)
        }
        val target = File(directory, name)
        val reservation = File(File(context.noBackupFilesDir, "phone-public-downloads-v1"), ".${offer.id}.reservation")
        fun removeOwnReservation() {
            val inode = reservation.takeIf { it.isFile }?.readText()?.toLongOrNull() ?: return
            if (target.isFile && target.length() == 0L && runCatching { Os.lstat(target.absolutePath).st_ino == inode }.getOrDefault(false)) {
                check(target.delete()) { "Cannot remove interrupted download reservation" }
            }
            reservation.delete()
        }
        removeOwnReservation()
        if (target.exists()) {
            check(target.isFile && matches(target.inputStream(), offer)) { "A different download already uses this name" }
            return
        }
        // Keep interrupted plaintext staging files out of the public Downloads directory. The
        // app-specific external directory is on the same volume, allowing an atomic final rename.
        val staging = File(context.getExternalFilesDir(null) ?: error("External storage unavailable"), "download-staging")
        check(staging.isDirectory || staging.mkdirs()) { "Cannot prepare download" }
        val prefix = "phone-${offer.id}-"
        (staging.listFiles() ?: error("Cannot inspect download staging")).filter {
            it.isFile && it.name.startsWith(prefix) && it.name.endsWith(".part")
        }.forEach { check(it.delete()) { "Cannot remove interrupted staging file" } }
        val temporary = File(staging, "$prefix${java.util.UUID.randomUUID()}.part")
        val fd = Os.open(temporary.absolutePath, OsConstants.O_WRONLY or OsConstants.O_CREAT or OsConstants.O_EXCL or OsConstants.O_NOFOLLOW, 384)
        try {
            FileOutputStream(fd).use { out -> source().use { copyVerified(it, out, offer) }; out.fd.sync() }
            // Android's emulated external storage does not support hard links or renameat2.
            // Exclusively reserve the target only after the full verified staging file exists,
            // record its inode, then atomically replace our own reservation with the staged file.
            val reserved = Os.open(target.absolutePath, OsConstants.O_WRONLY or OsConstants.O_CREAT or OsConstants.O_EXCL or OsConstants.O_NOFOLLOW, 384)
            val inode = try { Os.fstat(reserved).st_ino } finally { Os.close(reserved) }
            FileOutputStream(reservation).use { it.write(inode.toString().toByteArray()); it.fd.sync() }
            check(Os.lstat(target.absolutePath).st_ino == inode && target.length() == 0L) { "Download reservation changed" }
            Os.rename(temporary.absolutePath, target.absolutePath)
            reservation.delete()
            MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), null, null)
        } finally {
            if (temporary.exists()) temporary.delete()
            removeOwnReservation()
        }
    }
}
