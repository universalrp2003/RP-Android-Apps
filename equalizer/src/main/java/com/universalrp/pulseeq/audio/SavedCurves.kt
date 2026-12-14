package com.universalrp.pulseeq.audio

import java.util.Locale
import kotlin.math.abs

/** One equalizer curve the user saved under a name: the 20 gains and the preamp. */
data class SavedCurve(
    val name: String,
    val gains: List<Float>,
    val preampDb: Float,
)

/**
 * Rules and storage format for the user's own named curves.
 *
 * The curves are kept as plain text in the app's private preferences, one line per curve:
 * name, preamp and the 20 gains separated by tabs. No Android classes, so it is unit-tested on
 * the JVM. A damaged line is skipped instead of losing the whole list.
 */
object SavedCurves {

    /** Enough for a personal list, small enough to read and scroll. */
    const val MAX_CURVES = 30

    /** Long enough for a real name, short enough for one row on a phone. */
    const val MAX_NAME_LENGTH = 24

    /**
     * The name as it will be stored: control characters (tabs and line breaks would break the
     * storage format) become spaces, runs of spaces become one, and the result is trimmed and cut
     * to [MAX_NAME_LENGTH]. An empty result means the name cannot be used.
     */
    fun cleanName(raw: String): String {
        val spaced = buildString {
            for (ch in raw) append(if (ch < ' ' || ch == '\u007f') ' ' else ch)
        }
        return spaced.trim().split(Regex(" +")).joinToString(" ").take(MAX_NAME_LENGTH).trim()
    }

    /** Built-in preset names and the word "Custom" are taken; a saved curve needs its own name. */
    fun isReserved(name: String): Boolean =
        name.equals(Presets.CUSTOM_NAME, ignoreCase = true) ||
            Presets.ALL.any { it.name.equals(name, ignoreCase = true) }

    /**
     * The list with [curve] saved. A curve with the same name (capital letters do not matter) is
     * replaced where it stands; a new one goes to the end. Null when the list is full.
     */
    fun put(curves: List<SavedCurve>, curve: SavedCurve): List<SavedCurve>? {
        val at = curves.indexOfFirst { it.name.equals(curve.name, ignoreCase = true) }
        if (at >= 0) return curves.toMutableList().also { it[at] = curve }
        if (curves.size >= MAX_CURVES) return null
        return curves + curve
    }

    fun remove(curves: List<SavedCurve>, name: String): List<SavedCurve> =
        curves.filterNot { it.name == name }

    /** The first "My curve N" style name that is still free. */
    fun suggestName(curves: List<SavedCurve>, prefix: String): String {
        val base = cleanName(prefix).ifEmpty { "My curve" }.take(MAX_NAME_LENGTH - 3).trim()
        for (n in 1..MAX_CURVES + 1) {
            val candidate = "$base $n"
            if (curves.none { it.name.equals(candidate, ignoreCase = true) }) return candidate
        }
        return base
    }

    /**
     * What to call these gains: a built-in preset when they match one, else the saved curve they
     * match, else "Custom".
     */
    fun nameFor(gains: List<Float>, curves: List<SavedCurve>): String {
        val builtIn = Presets.matchName(gains)
        if (builtIn != Presets.CUSTOM_NAME) return builtIn
        val saved = curves.firstOrNull { curve ->
            curve.gains.size == gains.size &&
                curve.gains.indices.all { abs(curve.gains[it] - gains[it]) < 0.05f }
        }
        return saved?.name ?: Presets.CUSTOM_NAME
    }

    fun encode(curves: List<SavedCurve>): String =
        curves.take(MAX_CURVES).mapNotNull { curve ->
            val name = cleanName(curve.name)
            if (name.isEmpty()) null
            else name + "\t" +
                String.format(Locale.ROOT, "%.2f", EqSettingsCodec.sanitizePreamp(curve.preampDb)) + "\t" +
                EqSettingsCodec.encodeGains(curve.gains)
        }.joinToString("\n")

    fun decode(raw: String?): List<SavedCurve> {
        if (raw.isNullOrBlank()) return emptyList()
        val curves = ArrayList<SavedCurve>()
        for (line in raw.split('\n')) {
            if (curves.size >= MAX_CURVES) break
            val parts = line.split('\t')
            if (parts.size != 3) continue
            val name = cleanName(parts[0])
            val preamp = parts[1].trim().toFloatOrNull() ?: continue
            if (name.isEmpty() || curves.any { it.name.equals(name, ignoreCase = true) }) continue
            curves.add(
                SavedCurve(
                    name = name,
                    gains = EqSettingsCodec.decodeGains(parts[2]),
                    preampDb = EqSettingsCodec.sanitizePreamp(preamp),
                )
            )
        }
        return curves
    }
}
