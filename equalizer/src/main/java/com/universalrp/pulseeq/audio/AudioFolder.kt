package com.universalrp.pulseeq.audio

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/**
 * Which entries of a chosen folder are songs, and the order they play in. No Android classes
 * here, so the rules are unit-tested on the JVM.
 */
object AudioFolderRules {

    /** The player's queue never holds more than this many songs. */
    const val MAX_SONGS = 1000

    /** Folders inside the chosen folder are read this many levels down. */
    const val MAX_DEPTH = 3

    /** Upper bound on folder listings, so a huge tree cannot keep the scan running. */
    const val MAX_FOLDERS = 200

    private val AUDIO_EXTENSIONS = setOf(
        "mp3", "m4a", "m4b", "aac", "flac", "wav", "ogg", "oga", "opus", "amr", "awb", "mka", "weba",
    )

    /** Playlists carry an audio MIME type on many phones, but they are text, not sound. */
    private val PLAYLIST_EXTENSIONS = setOf("m3u", "m3u8", "pls", "wpl", "cue")
    private val PLAYLIST_MIME_TYPES = setOf(
        "audio/x-mpegurl", "audio/mpegurl", "audio/x-scpls", "application/vnd.apple.mpegurl",
    )

    fun isSong(displayName: String?, mimeType: String?): Boolean {
        val name = displayName.orEmpty()
        // Hidden entries are trash and sync leftovers, not songs the user sees in the file manager.
        if (name.startsWith(".")) return false
        val extension = name.substringAfterLast('.', "").lowercase()
        val mime = mimeType.orEmpty().lowercase()
        if (extension in PLAYLIST_EXTENSIONS || mime in PLAYLIST_MIME_TYPES) return false
        if (mime.startsWith("audio/") || mime == "application/ogg") return true
        // Some storage providers report every file as a generic type; trust the extension then.
        val generic = mime.isEmpty() || mime == "application/octet-stream" || mime == "*/*"
        return generic && extension in AUDIO_EXTENSIONS
    }

    /**
     * File-manager order: letters compare without case and a run of digits compares as a number,
     * so "2 - song" plays before "10 - song".
     */
    fun compareNames(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca in '0'..'9' && cb in '0'..'9') {
                val startA = i
                while (i < a.length && a[i] in '0'..'9') i++
                val startB = j
                while (j < b.length && b[j] in '0'..'9') j++
                val numberA = a.substring(startA, i).trimStart('0')
                val numberB = b.substring(startB, j).trimStart('0')
                if (numberA.length != numberB.length) return numberA.length.compareTo(numberB.length)
                val byDigits = numberA.compareTo(numberB)
                if (byDigits != 0) return byDigits
            } else {
                val la = ca.lowercaseChar()
                val lb = cb.lowercaseChar()
                if (la != lb) return la.compareTo(lb)
                i++
                j++
            }
        }
        val byRemainder = (a.length - i).compareTo(b.length - j)
        // Names that only differ by case or leading zeros still need one fixed order.
        return if (byRemainder != 0) byRemainder else a.compareTo(b)
    }
}

/**
 * Lists the songs of a folder the user picked with Android's folder picker.
 *
 * Only that folder is read, through the read access the picker granted; nothing is copied,
 * changed or uploaded. Call it off the main thread — a storage provider can be slow.
 */
object AudioFolder {

    private val COLUMNS = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
    )

    private class Entry(val name: String, val documentId: String)

    private val BY_NAME = Comparator<Entry> { x, y -> AudioFolderRules.compareNames(x.name, y.name) }

    /** Songs of the folder first, then each sub-folder's songs, every level in file-manager order. */
    fun listSongs(context: Context, treeUri: Uri): List<Uri> {
        val songs = ArrayList<Uri>()
        val pending = ArrayDeque<Pair<String, Int>>()
        pending.addLast(Pair(DocumentsContract.getTreeDocumentId(treeUri), 0))
        var foldersRead = 0
        while (pending.isNotEmpty() && songs.size < AudioFolderRules.MAX_SONGS && foldersRead < AudioFolderRules.MAX_FOLDERS) {
            val (folderId, depth) = pending.removeFirst()
            foldersRead++
            val files = ArrayList<Entry>()
            val folders = ArrayList<Entry>()
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, folderId)
            context.contentResolver.query(children, COLUMNS, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val documentId = cursor.getString(0)
                    if (documentId.isNullOrEmpty()) continue
                    val name = cursor.getString(1).orEmpty()
                    val mime = cursor.getString(2)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (!name.startsWith(".")) folders.add(Entry(name, documentId))
                    } else if (AudioFolderRules.isSong(name, mime)) {
                        files.add(Entry(name, documentId))
                    }
                }
            }
            files.sortWith(BY_NAME)
            for (file in files) {
                if (songs.size >= AudioFolderRules.MAX_SONGS) break
                songs.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, file.documentId))
            }
            if (depth < AudioFolderRules.MAX_DEPTH) {
                folders.sortWith(BY_NAME)
                // Sub-folders go to the front, in order, so a whole album plays before the next one.
                for (index in folders.indices.reversed()) {
                    pending.addFirst(Pair(folders[index].documentId, depth + 1))
                }
            }
        }
        return songs
    }
}
