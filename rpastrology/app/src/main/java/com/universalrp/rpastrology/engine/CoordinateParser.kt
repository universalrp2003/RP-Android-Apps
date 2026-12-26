package com.universalrp.rpastrology.engine

import java.util.Locale

/** A latitude/longitude pair in decimal degrees (north/east positive). */
data class LatLon(val lat: Double, val lon: Double)

/**
 * Extracts coordinates from text a user pastes or shares out of Google
 * Maps (Phase 3):
 *  - plain "10.7236858, 77.8915704" (also found inside a longer share text)
 *  - "geo:10.7236858,77.8915704" URIs
 *  - Google Maps URLs: "/@10.72,77.89,17z", "?q=10.72,77.89",
 *    "?ll=…", "…%2C…"-encoded pairs
 *  - DMS "10°43'25.3\"N 77°53'30.1\"E" and decimal degrees "10.72° N, 77.89° E"
 *
 * Shortened maps.app.goo.gl links cannot be resolved offline (the app has
 * no network permission); opening the link in Maps and sharing the
 * resulting coordinates works. Returns null when nothing valid is found.
 */
object CoordinateParser {

    private val GEO = Regex("(?i)geo:\\s*(-?\\d+(?:\\.\\d+)?)\\s*,\\s*(-?\\d+(?:\\.\\d+)?)")
    private val URL_PAIR = Regex(
        "(?i)(?:[@?&](?:q|query|ll|center|destination)=|/@)(-?\\d+(?:\\.\\d+)?)(?:%2C|,\\s*)(-?\\d+(?:\\.\\d+)?)"
    )
    private val DMS = Regex(
        "(\\d{1,3})°\\s*(\\d{1,2})['′]\\s*([\\d.]+)[\"″]\\s*([NSEW])\\s*[, ]\\s*" +
            "(\\d{1,3})°\\s*(\\d{1,2})['′]\\s*([\\d.]+)[\"″]\\s*([NSEW])",
        RegexOption.IGNORE_CASE
    )
    private val DEC_DEG = Regex(
        "(-?\\d+(?:\\.\\d+)?)\\s*°\\s*([NSEW])\\s*[, ]\\s*(-?\\d+(?:\\.\\d+)?)\\s*°\\s*([NSEW])",
        RegexOption.IGNORE_CASE
    )
    private val PLAIN = Regex("(-?\\d{1,3}\\.\\d+)\\s*,\\s*(-?\\d{1,3}\\.\\d+)")
    private val SPACE = Regex("(-?\\d{1,3}\\.\\d+)\\s+(-?\\d{1,3}\\.\\d+)")

    fun parse(text: String): LatLon? {
        val input = text.trim()
        if (input.isEmpty()) return null

        dmsPair(input)?.let { return it }
        decDegPair(input)?.let { return it }

        for (regex in listOf(GEO, URL_PAIR)) {
            for (m in regex.findAll(input)) {
                val lat = m.groupValues[1].toDoubleOrNull()
                val lon = m.groupValues[2].toDoubleOrNull()
                if (lat != null && lon != null && valid(lat, lon)) return LatLon(lat, lon)
            }
        }
        for (regex in listOf(PLAIN, SPACE)) {
            for (m in regex.findAll(input)) {
                val lat = m.groupValues[1].toDoubleOrNull()
                val lon = m.groupValues[2].toDoubleOrNull()
                if (lat != null && lon != null && valid(lat, lon)) return LatLon(lat, lon)
            }
        }
        return null
    }

    private fun valid(lat: Double, lon: Double): Boolean =
        lat in -90.0..90.0 && lon in -180.0..180.0 && !(lat == 0.0 && lon == 0.0)

    private fun hemiSign(h: String): Double =
        if (h.equals("S", true) || h.equals("W", true)) -1.0 else 1.0

    private fun dmsPair(input: String): LatLon? {
        val m = DMS.find(input) ?: return null
        val g = m.groupValues
        val aDeg = g[1].toDoubleOrNull() ?: return null
        val aMin = g[2].toDoubleOrNull() ?: return null
        val aSec = g[3].toDoubleOrNull() ?: return null
        val bDeg = g[5].toDoubleOrNull() ?: return null
        val bMin = g[6].toDoubleOrNull() ?: return null
        val bSec = g[7].toDoubleOrNull() ?: return null
        if (aMin >= 60.0 || bMin >= 60.0 || aSec >= 60.0 || bSec >= 60.0) return null
        val a = (aDeg + aMin / 60.0 + aSec / 3600.0) * hemiSign(g[4])
        val b = (bDeg + bMin / 60.0 + bSec / 3600.0) * hemiSign(g[8])
        // First component should be a latitude (N/S), second a longitude (E/W).
        return if (g[4].equals("N", true) || g[4].equals("S", true)) {
            if (valid(a, b)) LatLon(a, b) else null
        } else {
            if (valid(b, a)) LatLon(b, a) else null
        }
    }

    private fun decDegPair(input: String): LatLon? {
        val m = DEC_DEG.find(input) ?: return null
        val g = m.groupValues
        val aNum = g[1].toDoubleOrNull() ?: return null
        val bNum = g[3].toDoubleOrNull() ?: return null
        val a = kotlin.math.abs(aNum) * hemiSign(g[2])
        val b = kotlin.math.abs(bNum) * hemiSign(g[4])
        return if (g[2].equals("N", true) || g[2].equals("S", true)) {
            if (valid(a, b)) LatLon(a, b) else null
        } else {
            if (valid(b, a)) LatLon(b, a) else null
        }
    }

    /** "10.7236858, 77.8915704" style formatting for fields and shares. */
    fun format(value: Double): String {
        var s = String.format(Locale.US, "%.7f", value)
        if (s.contains(".")) {
            s = s.trimEnd('0').trimEnd('.')
        }
        return if (s == "-0") "0" else s
    }

    fun formatPair(coords: LatLon): String = "${format(coords.lat)}, ${format(coords.lon)}"
}
