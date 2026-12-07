package com.rpideas.secretmessage.wifitest

import android.content.Intent
import android.net.Uri
import java.io.File

/** Parse untrusted shares without reading the URI or sending anything. */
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
                val uri = singleUri(intent) ?: intent.clipData?.takeIf { it.itemCount == 1 }?.getItemAt(0)?.uri
                when {
                    uri != null && uri.scheme == "content" -> Received.Files(listOf(uri), listOf(displayName(uri)))
                    uri != null -> Received.Unusable("Only content files shared by another app can be used.")
                    intent.type.orEmpty().startsWith("text/") -> {
                        val text = runCatching { intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() }.getOrNull()
                        if (text.isNullOrBlank()) Received.Unusable("Nothing was shared: the other app sent no text.")
                        else if (text.length > com.rpideas.secretmessage.preview.model.PayloadLimits.MAX_TEXT_CHARS)
                            Received.Unusable("The shared text is too long for one message.")
                        else Received.Text(text, invite = inviteIn(text) != null)
                    }
                    else -> Received.Unusable("The other app shared a file this phone cannot read.")
                }
            }
            // Never silently send just the first of several files.
            Intent.ACTION_SEND_MULTIPLE -> Received.Unusable("Share one file at a time.")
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

    private fun singleUri(intent: Intent): Uri? = runCatching {
        @Suppress("DEPRECATION")
        intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
    }.getOrNull()

    /** A readable name for a shared file: its own last path segment, never a content:// id. */
    fun displayName(uri: Uri): String {
        val segment = uri.lastPathSegment?.substringAfterLast('/').orEmpty()
        val cleaned = segment.substringAfterLast(':').ifEmpty { segment }
        return cleaned.takeIf { it.isNotBlank() && !it.startsWith("msf") } ?: "shared file"
    }

    /** True when the file is small enough to be worth attaching without a warning. */
    fun withinLimit(file: File, limitBytes: Long): Boolean = file.length() in 1..limitBytes
}
