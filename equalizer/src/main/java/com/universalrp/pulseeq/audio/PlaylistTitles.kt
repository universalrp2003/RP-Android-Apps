package com.universalrp.pulseeq.audio

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns

/** How a queued song is named in the playlist. No Android classes, so it is unit-tested on the JVM. */
object SongNames {

    private const val EXTERNAL_STORAGE = "com.android.externalstorage.documents"

    private val AUDIO_EXTENSIONS = setOf(
        "mp3", "m4a", "m4b", "aac", "flac", "wav", "ogg", "oga", "opus", "amr", "awb", "mka", "weba", "wma", "mp4", "3gp",
    )

    /**
     * The file name inside a phone-storage document id such as `primary:Music/Album/01 Song.mp3`.
     * Other providers use opaque ids such as `audio:1234`, which say nothing about the name, so
     * they give null and the caller asks the provider instead.
     */
    fun fromDocumentId(authority: String?, documentId: String?): String? {
        if (authority != EXTERNAL_STORAGE || documentId.isNullOrBlank()) return null
        val name = documentId.substringAfter(':').substringAfterLast('/').trim()
        return name.ifEmpty { null }
    }

    /** The name shown in the list: the file name without its audio extension. */
    fun display(fileName: String): String {
        val trimmed = fileName.trim()
        val extension = trimmed.substringAfterLast('.', "").lowercase()
        val base = if (extension in AUDIO_EXTENSIONS) trimmed.substringBeforeLast('.').trim() else trimmed
        return base.ifEmpty { trimmed }
    }
}

/**
 * Names for every song in the queue. Songs from a picked folder are named straight from their
 * document id; songs picked one by one need a question to their storage provider, so call this
 * off the main thread.
 */
object PlaylistTitles {

    private val NAME_COLUMN = arrayOf(OpenableColumns.DISPLAY_NAME)

    fun resolve(context: Context, uris: List<Uri>): List<String> = uris.map { titleOf(context, it) }

    private fun titleOf(context: Context, uri: Uri): String {
        val fromId = runCatching {
            SongNames.fromDocumentId(uri.authority, DocumentsContract.getDocumentId(uri))
        }.getOrNull()
        val name = fromId
            ?: providerName(context, uri)
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "Audio file"
        return SongNames.display(name)
    }

    private fun providerName(context: Context, uri: Uri): String? {
        if (uri.scheme != "content") return null
        return runCatching {
            context.contentResolver.query(uri, NAME_COLUMN, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }
}
