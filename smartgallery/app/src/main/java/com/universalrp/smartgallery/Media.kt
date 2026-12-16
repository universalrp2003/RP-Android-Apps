package com.universalrp.smartgallery

import android.content.ContentResolver
import android.content.ContentUris
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.time.*

internal data class Shot(val uri: Uri, val name: String, val folder: String, val album: String,
    val date: LocalDate, val bytes: Long, val type: String, val seconds: Long, val modified: Long, val expires: Long = 0L, val path: String? = null, val keep: Boolean = false, val pixels: Long = 0, val taken: Long = 0) {
    val video get() = type.startsWith("video/")
    val id get() = uri.toString()
}

internal fun ContentResolver.library(trashed: Boolean = false): List<Shot> = buildList {
    val modern = Build.VERSION.SDK_INT >= 29
    val zone = ZoneId.systemDefault()
    for (video in listOf(false, true)) {
        val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val fields = mutableListOf("_id", "_display_name", "bucket_id", "bucket_display_name", "datetaken",
            "date_modified", "_size", "mime_type")
        if (modern) fields.add("volume_name")
        if (trashed && Build.VERSION.SDK_INT >= 30) fields.add("date_expires")
        if (modern) fields.add("relative_path")
        fields.add("width"); fields.add("height")
        if (video) fields.add("duration")
        try {
            val cursor = if (trashed && Build.VERSION.SDK_INT >= 30) {
                query(base, fields.toTypedArray(), android.os.Bundle().apply {
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
                }, null)
            } else query(base, fields.toTypedArray(), "_size > 0", null, "date_modified DESC")
            cursor?.use { c ->
                while (c.moveToNext()) {
                    val volume = if (modern) c.getString(8) ?: "external" else "external"
                    val collection = if (video) MediaStore.Video.Media.getContentUri(volume)
                        else MediaStore.Images.Media.getContentUri(volume)
                    val changed = c.getLong(5)
                    val time = c.getLong(4).takeIf { it > 0 } ?: (changed * 1000)
                    add(Shot(ContentUris.withAppendedId(collection, c.getLong(0)), c.getString(1).orEmpty(),
                        "$volume:${c.getString(2)}", c.getString(3).orEmpty(),
                        Instant.ofEpochMilli(time).atZone(zone).toLocalDate(), c.getLong(6),
                        c.getString(7) ?: if (video) "video/*" else "image/*",
                        if (video) c.getLong(fields.lastIndex) / 1000 else 0, changed, if (trashed && Build.VERSION.SDK_INT >= 30) c.getLong(9) else 0, if (modern) c.getString(fields.indexOf("relative_path")) else null, taken = time, pixels = c.getLong(fields.indexOf("width")) * c.getLong(fields.indexOf("height"))))
                }
            }
        } catch (_: SecurityException) { /* Android lets users allow images or videos independently. */ }
    }
}.sortedByDescending { it.date }
