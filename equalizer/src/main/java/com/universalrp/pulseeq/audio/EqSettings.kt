package com.universalrp.pulseeq.audio

import android.content.Context
import android.content.SharedPreferences
import java.util.Locale

/**
 * Everything PulseEQ remembers, in one small preferences file.
 * SharedPreferences (not DataStore) on purpose: the foreground service reads this
 * synchronously while starting up, before any coroutine could be collected.
 */
class EqSettings(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("pulseeq", Context.MODE_PRIVATE)

    init {
        // The LED spectrum was removed in 1.14; its two saved values are deleted once.
        if (prefs.contains("led_animation") || prefs.contains("led_brightness")) {
            prefs.edit().remove("led_animation").remove("led_brightness").apply()
        }
    }

    var gains: List<Float>
        get() = decodeGains(prefs.getString(KEY_GAINS, null))
        set(value) = prefs.edit().putString(KEY_GAINS, encodeGains(value)).apply()

    var presetName: String
        get() = prefs.getString(KEY_PRESET, Presets.FLAT.name) ?: Presets.FLAT.name
        set(value) = prefs.edit().putString(KEY_PRESET, value).apply()

    var preampDb: Float
        get() = EqSettingsCodec.sanitizePreamp(prefs.getFloat(KEY_PREAMP, 0f))
        set(value) = prefs.edit().putFloat(KEY_PREAMP, EqSettingsCodec.sanitizePreamp(value)).apply()

    var bypass: Boolean
        get() = prefs.getBoolean(KEY_BYPASS, false)
        set(value) = prefs.edit().putBoolean(KEY_BYPASS, value).apply()

    /** User wants the service (and therefore the system effect) to stay alive. */
    var serviceWanted: Boolean
        get() = prefs.getBoolean(KEY_SERVICE, false)
        set(value) = prefs.edit().putBoolean(KEY_SERVICE, value).apply()

    /** Try to attach to the global output mix on start-up. */
    var systemEqWanted: Boolean
        get() = prefs.getBoolean(KEY_SYSTEM_EQ, false)
        set(value) = prefs.edit().putBoolean(KEY_SYSTEM_EQ, value).apply()

    /** Attach to sessions announced by other players. */
    var cooperating: Boolean
        get() = prefs.getBoolean(KEY_COOPERATING, true)
        set(value) = prefs.edit().putBoolean(KEY_COOPERATING, value).apply()

    @Volatile
    private var curvesCache: List<SavedCurve>? = null

    /**
     * The user's own named curves. Read on every fader move to name the current curve, so the
     * decoded list is kept in memory and only written through when it changes.
     */
    var savedCurves: List<SavedCurve>
        get() = curvesCache ?: SavedCurves.decode(prefs.getString(KEY_SAVED_CURVES, null)).also { curvesCache = it }
        set(value) {
            val kept = value.take(SavedCurves.MAX_CURVES)
            curvesCache = kept
            prefs.edit().putString(KEY_SAVED_CURVES, SavedCurves.encode(kept)).apply()
        }

    /** Last played track, so the player can resume the same file. */
    var lastUri: String?
        get() = prefs.getString(KEY_LAST_URI, null)
        set(value) = prefs.edit().putString(KEY_LAST_URI, value).apply()

    var lastTitle: String?
        get() = prefs.getString(KEY_LAST_TITLE, null)
        set(value) = prefs.edit().putString(KEY_LAST_TITLE, value).apply()

    // ------------------------------------------------------------------ codec

    private fun encodeGains(values: List<Float>): String = EqSettingsCodec.encodeGains(values)

    private fun decodeGains(raw: String?): List<Float> = EqSettingsCodec.decodeGains(raw)

    private companion object {
        const val KEY_GAINS = "gains"
        const val KEY_PRESET = "preset"
        const val KEY_PREAMP = "preamp"
        const val KEY_BYPASS = "bypass"
        const val KEY_SERVICE = "service_wanted"
        const val KEY_SYSTEM_EQ = "system_eq"
        const val KEY_COOPERATING = "cooperating"
        const val KEY_SAVED_CURVES = "saved_curves"
        const val KEY_LAST_URI = "last_uri"
        const val KEY_LAST_TITLE = "last_title"
    }
}

/** Locale-stable persistence and bounds for user-controlled equalizer values. */
internal object EqSettingsCodec {
    fun sanitizeGain(value: Float): Float =
        value.takeIf { it.isFinite() }?.coerceIn(Bands.MIN_DB, Bands.MAX_DB) ?: 0f

    fun sanitizePreamp(value: Float): Float =
        value.takeIf { it.isFinite() }?.coerceIn(-24f, 12f) ?: 0f

    fun encodeGains(values: List<Float>): String = values.joinToString(",") { value ->
        String.format(Locale.ROOT, "%.2f", sanitizeGain(value))
    }

    fun decodeGains(raw: String?): List<Float> {
        if (raw.isNullOrBlank()) return List(Bands.COUNT) { 0f }
        val parts = raw.split(',').take(Bands.COUNT).map { token ->
            token.trim().toFloatOrNull()?.let { sanitizeGain(it) } ?: 0f
        }
        return parts + List(Bands.COUNT - parts.size) { 0f }
    }
}
