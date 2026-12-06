package com.rpideas.secretmessage.wifitest

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File

/**
 * Opens a received file with whatever app this phone already uses for it — the photo viewer, the
 * video player, the PDF reader — instead of drawing it inside Phone to Phone.
 *
 * The owner asked for WhatsApp's behaviour by name: *"I need look like same whatsapp chat, the
 * inside image view if clicked open default image viewer, video for video player other files to"*.
 * That is a good rule for a second reason: the file stays under this app's private cache, and only
 * a single-use read permission to that one file is handed to the viewer. Nothing is copied out of
 * the app, nothing is uploaded, and the viewer cannot read any other file.
 *
 * Two rules:
 *
 *  1. **Ask the system, do not guess.** The MIME type is taken from the file's own extension, and
 *     the Intent is a plain ACTION_VIEW, so the phone picks the viewer the owner already trusts.
 *  2. **Say so when there is no viewer.** A phone with no PDF reader installed must see a sentence,
 *     not an app crash.
 */
internal object MediaOpener {

    /** What happened, in words, so the caller can show it without knowing about Intents. */
    sealed interface Result {
        /** A viewer was asked to open the file. */
        data object Opened : Result

        /** Nothing on this phone claims to open this kind of file. */
        data object NoViewer : Result

        /** The file is gone, empty, or not readable. */
        data class Unavailable(val why: String) : Result
    }

    /**
     * Hands [file] to the phone's own viewer.
     *
     * @param context any context; the activity context is preferred so the chooser belongs to it
     * @param authority the FileProvider authority from the manifest
     */
    fun open(context: Context, file: File?, authority: String): Result {
        if (file == null) return Result.Unavailable("This file is no longer on the phone.")
        if (!file.isFile) return Result.Unavailable("This file is no longer on the phone.")
        if (file.length() <= 0L) return Result.Unavailable("This file arrived empty.")
        val uri = runCatching { FileProvider.getUriForFile(context, authority, file) }.getOrNull()
            ?: return Result.Unavailable("This file cannot be shared with another app.")
        val type = mimeTypeOf(file)
        val view = Intent(Intent.ACTION_VIEW)
        // Written as statements rather than one chain: setClipData is the call whose return value
        // this code does not need, and a chain is only worth reading when every step returns the
        // same thing.
        view.setDataAndType(uri, type)
        view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // The viewer must not be able to keep the grant after its own task ends.
        view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        view.clipData = ClipData.newRawUri(file.name, uri)
        // resolveActivity needs its flags argument; there is no one-argument form.
        val resolvable = runCatching {
            context.packageManager.resolveActivity(view, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
        }.getOrNull() != null
        if (!resolvable) return Result.NoViewer
        return runCatching {
            context.startActivity(view)
            Result.Opened
        }.getOrElse { Result.Unavailable("This phone could not open the file.") }
    }

    /** Share a received file with another app the owner picks, the same way WhatsApp does. */
    fun share(context: Context, file: File?, authority: String, title: String): Result {
        if (file == null || !file.isFile) return Result.Unavailable("This file is no longer on the phone.")
        val uri = runCatching { FileProvider.getUriForFile(context, authority, file) }.getOrNull()
            ?: return Result.Unavailable("This file cannot be shared with another app.")
        val send = Intent(Intent.ACTION_SEND)
        send.type = mimeTypeOf(file)
        send.putExtra(Intent.EXTRA_STREAM, uri)
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        send.clipData = ClipData.newRawUri(file.name, uri)
        return runCatching {
            context.startActivity(Intent.createChooser(send, title))
            Result.Opened
        }.getOrElse { Result.Unavailable("This phone has no app to share with.") }
    }

    /**
     * The MIME type from the file's name.
     *
     * The name is what the sender chose, so it is the only evidence available; when it says nothing
     * the type is the wildcard, which asks the phone for a chooser rather than claiming a wrong
     * viewer. (The wildcard is written in code below: inside a comment the characters would close
     * the comment.)
     */
    fun mimeTypeOf(file: File): String {
        val extension = file.name.substringAfterLast('.', "").lowercase()
        if (extension.isEmpty()) return "*/*"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: when (extension) {
            "apk" -> "application/vnd.android.package-archive"
            "mkv" -> "video/x-matroska"
            "m4a" -> "audio/mp4"
            "opus" -> "audio/ogg"
            else -> "*/*"
        }
    }

    /** True for the kinds of file the chat shows as a picture rather than a file row. */
    fun isImage(file: File): Boolean = mimeTypeOf(file).startsWith("image/")

    /** True for the kinds the chat shows with a video bubble. */
    fun isVideo(file: File): Boolean = mimeTypeOf(file).startsWith("video/")

    /** The name a viewer will show: the sender's own name, never an internal cache name. */
    fun displayName(uri: Uri?, fallback: String): String {
        val name = uri?.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: return fallback
        // The picker mangles some names; a readable name beats an exact one.
        return name.replace('_', ' ').trim().ifEmpty { fallback }
    }
}
