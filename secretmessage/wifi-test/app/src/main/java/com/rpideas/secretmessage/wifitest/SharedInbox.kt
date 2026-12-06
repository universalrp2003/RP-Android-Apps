package com.rpideas.secretmessage.wifitest

import android.content.Intent
import android.net.Uri
import java.io.File

/**
 * Things shared into Phone to Phone from Android's share sheet.
 *
 * The owner's screenshot of that sheet had no Phone to Phone row — *"share not showing our
 * application"* — so the app is now a share target for text, pictures, video, audio and files. The
 * handling lives here rather than in the activity so it can be tested without Android.
 *
 * What happens to a share depends on whether a chat is open, and there is no pretending otherwise:
 *
 *  - **A chat is open** → a shared file or text is put straight into that chat's attach row, which
 *    is the one place this app sends anything from.
 *  - **No chat is open** → the invite text is read as an invite when it is one; anything else is held
 *    and the screen says to start a chat first, because a message with no chat has nowhere to go.
 *
 * Nothing shared is copied anywhere by this class: a file arrives as a URI with a read grant that
 * lasts as long as this activity, and the app's own attach path takes it from there.
 */
internal object SharedInbox {

    /** What a share turned out to be. */
    sealed interface Received {
        /** Text from another app. [invite] is true when it looks like an invite link. */
        data class Text(val value: String, val invite: Boolean) : Received

        /** One or more files shared from another app. */
        data class Files(val uris: List<Uri>, val names: List<String>) : Received

        /** A share this app cannot use, with the reason in words. */
        data class Unusable(val why: String) : Received
    }

    /**
     * Reads a share from [intent].
     *
     * Returns null when the intent is not a share at all, so an ordinary launch is untouched.
     */
    fun read(intent: Intent?): Received? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_SEND -> {
                val type = intent.type.orEmpty()
                if (type.startsWith("text/")) {
                    val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
                    if (text.isNullOrEmpty()) Received.Unusable("Nothing was shared: the other app sent no text.")
                    else Received.Text(text, invite = inviteIn(text) != null)
                } else {
                    val uri = singleUri(intent)
                    if (uri == null) Received.Unusable("The other app shared a file this phone cannot read.")
                    else Received.Files(listOf(uri), listOf(displayName(uri)))
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = multipleUris(intent)
                if (uris.isEmpty()) Received.Unusable("The other app shared no files this phone can read.")
                else Received.Files(uris, uris.map { displayName(it) })
            }
            else -> null
        }
    }

    /**
     * The invite is `${BuildConfig.INVITE_SCHEME}://chat?...` (with the old `secretmessage://` still
     * accepted), so a shared text is read for a link inside it rather than requiring the whole
     * message to be one.
     */
    fun inviteIn(text: String): String? =
        Regex("(?:${InviteLink.SCHEME}|${InviteLink.LEGACY_SCHEME})://${InviteLink.HOST}\\S+")
            .find(text)?.value

    private fun singleUri(intent: Intent): Uri? {
        @Suppress("DEPRECATION")
        return intent.getParcelableExtra(Intent.EXTRA_STREAM)
    }

    private fun multipleUris(intent: Intent): List<Uri> {
        @Suppress("DEPRECATION")
        val list = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
        return list.orEmpty().filterNotNull()
    }

    /** A readable name for a shared file: its own last path segment, never a content:// id. */
    fun displayName(uri: Uri): String {
        val segment = uri.lastPathSegment?.substringAfterLast('/').orEmpty()
        val cleaned = segment.substringAfterLast(':').ifEmpty { segment }
        return cleaned.takeIf { it.isNotBlank() && !it.startsWith("msf") } ?: "shared file"
    }

    /** True when the file is small enough to be worth attaching without a warning. */
    fun withinLimit(file: File, limitBytes: Long): Boolean = file.length() in 1..limitBytes
}
