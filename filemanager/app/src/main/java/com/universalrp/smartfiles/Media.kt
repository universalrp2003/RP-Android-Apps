package com.universalrp.smartfiles

import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import com.universalrp.smartfiles.core.Category
import com.universalrp.smartfiles.core.Item
import com.universalrp.smartfiles.core.Names
import com.universalrp.smartfiles.core.Trash
import java.io.File

/**
 * Photos, videos, music and documents of the whole phone, read from Android's own media index
 * (the list the gallery uses), so the home screen does not have to walk every folder.
 * The index can lag behind for a moment after files change.
 */
object Media {
    class Total(var count: Int = 0, var bytes: Long = 0)

    private fun <T> rows(context: Context, sort: String?, each: (path: String, size: Long, modified: Long) -> T?): List<T> {
        val out = ArrayList<T>()
        @Suppress("DEPRECATION")
        val columns = arrayOf(MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED)
        try {
            context.contentResolver.query(MediaStore.Files.getContentUri("external"), columns, null, null, sort)?.use { c ->
                while (c.moveToNext()) {
                    val path = c.getString(0) ?: continue
                    each(path, c.getLong(1), c.getLong(2) * 1000)?.let(out::add) ?: continue
                    if (out.size >= 20_000) break
                }
            }
        } catch (e: Exception) {
        }
        return out
    }

    private fun shown(path: String, showHidden: Boolean): Boolean =
        !path.contains("/" + Trash.BIN_NAME + "/") && (showHidden || !path.contains("/.")) && !path.contains("/Android/data/") && !path.contains("/Android/obb/")

    /** How many files of each kind there are, and how much room they take. */
    fun totals(context: Context, showHidden: Boolean): Map<Category, Total> {
        val totals = Category.values().associateWith { Total() }
        rows<Unit>(context, null) { path, size, _ ->
            if (shown(path, showHidden)) {
                val category = Names.category(path.substringAfterLast('/'))
                // The index can still name a file that is gone; the lists leave such a row out, so the count does too.
                if (category != Category.OTHER && size > 0 && File(path).isFile) totals.getValue(category).let { it.count++; it.bytes += size }
            }
            null
        }
        return totals
    }

    fun files(context: Context, category: Category, showHidden: Boolean): List<Item> =
        rows(context, MediaStore.MediaColumns.DATE_MODIFIED + " DESC") { path, size, modified ->
            val name = path.substringAfterLast('/')
            if (shown(path, showHidden) && Names.category(name) == category && File(path).isFile) Item(path, name, false, size, modified) else null
        }

    fun recent(context: Context, showHidden: Boolean, limit: Int = 100): List<Item> {
        val out = ArrayList<Item>()
        @Suppress("DEPRECATION")
        val columns = arrayOf(MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED)
        try {
            context.contentResolver.query(MediaStore.Files.getContentUri("external"), columns, null, null, MediaStore.MediaColumns.DATE_MODIFIED + " DESC")?.use { c ->
                var looked = 0
                while (c.moveToNext() && out.size < limit && looked < 5000) {
                    looked++
                    val path = c.getString(0) ?: continue
                    if (!shown(path, showHidden)) continue
                    val file = File(path)
                    if (file.isFile) out.add(Item(path, file.name, false, c.getLong(1), c.getLong(2) * 1000))
                }
            }
        } catch (e: Exception) {
        }
        return out
    }

    fun downloads(): File = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
}
