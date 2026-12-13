package com.universalrp.smsguard.service

import android.content.Context
import android.util.Log
import com.universalrp.smsguard.engine.AnnouncementLogCodec
import com.universalrp.smsguard.engine.AnnouncementRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Remembers what happened to the last few voice announcements so that "it did not speak"
 * has an answer on the phone itself. Stored on the device only. A record holds a time and an
 * outcome; it never holds message text, a sender, an amount or a code.
 */
object AnnouncementDiagnostics {
    private const val PREFS = "smsguard_voice_diagnostics"
    private const val KEY = "recent"
    private const val LOG_TAG = "SmsGuardVoice"

    private val _recent = MutableStateFlow<List<AnnouncementRecord>>(emptyList())
    val recent: StateFlow<List<AnnouncementRecord>> = _recent.asStateFlow()

    @Volatile
    private var loaded = false

    @Synchronized
    fun ensureLoaded(context: Context) {
        if (loaded) return
        val raw = runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        }.getOrNull()
        _recent.value = AnnouncementLogCodec.decode(raw)
        loaded = true
    }

    @Synchronized
    fun record(context: Context, record: AnnouncementRecord) {
        ensureLoaded(context)
        val next = AnnouncementLogCodec.append(_recent.value, record)
        _recent.value = next
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY, AnnouncementLogCodec.encode(next)).apply()
        }
        // Outcome and timings only - nothing from the message.
        Log.i(
            LOG_TAG,
            "announcement outcome=${record.outcome.code} engine=${record.engine.ifEmpty { "none" }} " +
                "waitMs=${record.waitMs} runMs=${record.runMs} keptAwake=${record.keptAwake} " +
                "mediaVolumeZero=${record.mediaVolumeZero}",
        )
    }

    /** Marks the moment an announcement was accepted for speaking. Says nothing about it. */
    fun noteRequested() {
        Log.i(LOG_TAG, "announcement requested")
    }

    @Synchronized
    fun clear(context: Context) {
        _recent.value = emptyList()
        loaded = true
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
        }
    }
}
