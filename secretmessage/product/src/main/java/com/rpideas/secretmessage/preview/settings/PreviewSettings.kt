package com.rpideas.secretmessage.preview.settings

import android.content.Context
import com.rpideas.secretmessage.preview.audio.BuiltInNotificationSound
import com.rpideas.secretmessage.preview.chat.ChatTimerPolicy
import com.rpideas.secretmessage.preview.chat.DEFAULT_VIEW_SECONDS
import com.rpideas.secretmessage.preview.chat.MessageLifetime

/**
 * Non-content preferences only. Names, lifetimes and sounds live here; message text, drawings,
 * keys and received files never do.
 *
 * Two lifetimes, because they are two different promises:
 *  - [viewSeconds] is the *short* chat countdown (60–300 s) that starts when a message is opened.
 *    It keeps its v1.1.0 meaning and range so no stored setting changes behaviour on update.
 *  - [lifetimeSeconds] is the long, person-chosen life of a message (minutes … 30 days) that both
 *    phones share, whether or not it is ever opened.
 *
 * Storing [lifetimeSeconds] as a separate key rather than reusing `view_seconds` is deliberate. A
 * v1.1.0 setting of `300` means "five minutes counting from when you open it"; a 1.2.0 setting of
 * `300` means "five minutes of life". Reusing the key would silently reinterpret an existing
 * choice, which is exactly the sort of quiet change a person would never think to check.
 */
data class PreviewSettings(
    val viewSeconds: Int = DEFAULT_VIEW_SECONDS,
    val toneId: Int = BuiltInNotificationSound.DEFAULT.id,
    val appLockEnabled: Boolean = false,
    val chatSoundEnabled: Boolean = true,
    /** Both phones apply this. Never a per-phone surprise. */
    val lifetimeSeconds: Long = DEFAULT_LIFETIME_SECONDS,
    /**
     * Received files and voice notes are kept, encrypted, so they survive a restart and can be
     * opened later. Turning this off keeps 1.1.0 behaviour: the file is received, shown once, and
     * discarded when the chat ends.
     */
    val keepFiles: Boolean = true,
    /** How long a stored file lives before the store deletes it. */
    val fileLifetimeSeconds: Long = DEFAULT_FILE_LIFETIME_SECONDS,
) {
    val tone: BuiltInNotificationSound
        get() = BuiltInNotificationSound.fromId(toneId)

    fun sanitized(): PreviewSettings = copy(
        viewSeconds = ChatTimerPolicy.snapViewSeconds(viewSeconds),
        toneId = BuiltInNotificationSound.fromId(toneId).id,
        lifetimeSeconds = MessageLifetime.clampLifetime(lifetimeSeconds),
        fileLifetimeSeconds = MessageLifetime.clampLifetime(fileLifetimeSeconds),
    )

    companion object {
        /** Six hours, from [MessageLifetime]; kept here so settings has one source of truth. */
        val DEFAULT_LIFETIME_SECONDS: Long = MessageLifetime.DEFAULT_LIFETIME_SECONDS

        /**
         * Received files are kept on the same clock as messages. The owner's rule for 1.2.0 is
         * that nothing survives on its own: only a file the person saves to Downloads does, so
         * there is no separate, longer life for an attachment.
         */
        val DEFAULT_FILE_LIFETIME_SECONDS: Long = MessageLifetime.DEFAULT_LIFETIME_SECONDS
    }
}

/** App-private preferences; backup and device transfer are excluded in the manifest rules. */
class PreviewSettingsStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    fun load(): PreviewSettings {
        val defaults = PreviewSettings()
        return PreviewSettings(
            viewSeconds = preferences.getInt(KEY_VIEW_SECONDS, DEFAULT_VIEW_SECONDS),
            toneId = preferences.getInt(KEY_TONE_ID, BuiltInNotificationSound.DEFAULT.id),
            appLockEnabled = preferences.getBoolean(KEY_APP_LOCK, false),
            chatSoundEnabled = preferences.getBoolean(KEY_CHAT_SOUND, true),
            // A missing long-lifetime key means "app upgraded from 1.1.0", not "zero seconds".
            lifetimeSeconds = preferences.getLong(KEY_LIFETIME_SECONDS, defaults.lifetimeSeconds),
            keepFiles = preferences.getBoolean(KEY_KEEP_FILES, true),
            fileLifetimeSeconds = preferences.getLong(KEY_FILE_LIFETIME_SECONDS, defaults.fileLifetimeSeconds),
        ).sanitized()
    }

    fun save(settings: PreviewSettings) {
        val clean = settings.sanitized()
        preferences.edit()
            .putInt(KEY_VIEW_SECONDS, clean.viewSeconds)
            .putInt(KEY_TONE_ID, clean.toneId)
            .putBoolean(KEY_APP_LOCK, clean.appLockEnabled)
            .putBoolean(KEY_CHAT_SOUND, clean.chatSoundEnabled)
            .putLong(KEY_LIFETIME_SECONDS, clean.lifetimeSeconds)
            .putBoolean(KEY_KEEP_FILES, clean.keepFiles)
            .putLong(KEY_FILE_LIFETIME_SECONDS, clean.fileLifetimeSeconds)
            .apply()
    }

    private companion object {
        const val FILE_NAME = "secretmessage_preview_settings"
        const val KEY_VIEW_SECONDS = "view_seconds"
        const val KEY_TONE_ID = "tone_id"
        const val KEY_APP_LOCK = "app_lock_enabled"
        const val KEY_CHAT_SOUND = "chat_sound_enabled"
        const val KEY_LIFETIME_SECONDS = "lifetime_seconds_v2"
        const val KEY_KEEP_FILES = "keep_files"
        const val KEY_FILE_LIFETIME_SECONDS = "file_lifetime_seconds"
    }
}
