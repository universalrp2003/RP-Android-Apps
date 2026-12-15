package com.universalrp.smartfiles

import android.graphics.Bitmap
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
