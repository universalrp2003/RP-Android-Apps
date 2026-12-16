package com.universalrp.smartfiles

import android.graphics.Bitmap
import android.content.Context
import android.media.MediaMetadataRetriever
import androidx.core.graphics.drawable.toBitmap
import com.universalrp.smartfiles.core.Category
import com.universalrp.smartfiles.core.Item
import com.universalrp.smartfiles.core.Names
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.util.LruCache
import java.io.File

/** Small previews of pictures, made on the phone and kept only in memory. */
object Thumbs {
    private val kinds = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif")
    private val cache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun supports(extension: String): Boolean = extension in kinds
    private fun key(path: String, modified: Long) = "$path|$modified"
    fun cached(path: String, modified: Long): Bitmap? = cache.get(key(path, modified))

    /** Resolve local artwork off the UI thread. Archive member names are not device paths. */
    fun artwork(context: Context, item: Item): Bitmap? {
        if (item.isDir || !File(item.ref).isAbsolute) return null
        cached(item.ref, item.modified)?.let { return it }
        val path = item.ref
        val extension = Names.extension(item.name)
        return try {
            val bitmap = when {
                supports(extension) -> load(path, item.modified, 160)
                extension == "apk" -> {
                    val pm = context.packageManager
                    val app = pm.getPackageArchiveInfo(path, 0)?.applicationInfo ?: return null
                    app.sourceDir = path
                    app.publicSourceDir = path
                    app.loadIcon(pm).toBitmap(144, 144)
                }
                Names.category(item.name) == Category.VIDEO && android.os.Build.VERSION.SDK_INT >= 27 -> {
                    val reader = MediaMetadataRetriever()
                    try {
                        reader.setDataSource(path)
                        reader.getScaledFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, 160)
                    } finally { reader.release() }
                }
                Names.category(item.name) == Category.AUDIO -> {
                    val reader = MediaMetadataRetriever()
                    val bytes = try {
                        reader.setDataSource(path)
                        reader.embeddedPicture ?: return null
                    } finally { reader.release() }
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    opts.inJustDecodeBounds = false
                    opts.inSampleSize = 1
                    while (maxOf(opts.outWidth, opts.outHeight) / opts.inSampleSize > 320) opts.inSampleSize *= 2
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                }
                else -> null
            }
            bitmap?.also { cache.put(key(path, item.modified), it) }
        } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
    }

    /** A picture read for the viewer, with the size the file itself has. */
    class Full(val bitmap: Bitmap, val width: Int, val height: Int)

    /**
     * Reads a picture for the built-in viewer: turned the way the camera held it, and made
     * smaller only as far as needed so that its longer side is about [px]. Not kept in memory
     * after the viewer closes. Call it away from the screen's thread.
     */
    fun full(path: String, px: Int): Full? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            // Halved until the longer side fits: a picture larger than that could not be drawn at all.
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > px) sample *= 2
            var bitmap = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
            val turn = try {
                when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } catch (e: Exception) { 0f }
            if (turn != 0f) {
                val turned = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(turn) }, true)
                if (turned !== bitmap) bitmap.recycle()
                bitmap = turned
            }
            val sideways = turn == 90f || turn == 270f
            Full(bitmap, if (sideways) bounds.outHeight else bounds.outWidth, if (sideways) bounds.outWidth else bounds.outHeight)
        } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null }
    }

    /** Reads and shrinks the picture. Call it away from the screen's thread. */
    fun load(path: String, modified: Long, px: Int): Bitmap? {
        cached(path, modified)?.let { return it }
        return try {
            val file = File(path)
            if (file.length() > 60L * 1024 * 1024) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.RGB_565 }
            var bitmap = BitmapFactory.decodeFile(path, options) ?: return null
            val turn = try {
                when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } catch (e: Exception) { 0f }
            if (turn != 0f) {
                val matrix = Matrix().apply { postRotate(turn) }
                bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            }
            cache.put(key(path, modified), bitmap)
            bitmap
        } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null }
    }
}
