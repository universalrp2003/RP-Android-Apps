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
    private val URL_3D4D = Regex("!3d(-?\\d+(?:\\.\\d+)?)!4d(-?\\d+(?:\\.\\d+)?)")
    private val PLUS_FULL = Regex("(?i)\\b([23456789CFGHJMPQRVWX]{8})\\+([23456789CFGHJMPQRVWX]{2,3})")
    private val PLUS_SHORT = Regex(
        "(?i)(?<![23456789CFGHJMPQRVWX])([23456789CFGHJMPQRVWX]{2,6})\\+([23456789CFGHJMPQRVWX]{2,3})(?![23456789CFGHJMPQRVWX])"
    )
    private val PLAIN = Regex("(-?\\d{1,3}\\.\\d+)\\s*,\\s*(-?\\d{1,3}\\.\\d+)")
    private val SPACE = Regex("(-?\\d{1,3}\\.\\d+)\\s+(-?\\d{1,3}\\.\\d+)")

    fun parse(text: String, reference: LatLon? = null): LatLon? {
        val input = text.trim()
        if (input.isEmpty()) return null

        dmsPair(input)?.let { return it }
        decDegPair(input)?.let { return it }

        for (regex in listOf(GEO, URL_PAIR, URL_3D4D)) {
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
        // Plus Codes (full codes always; short codes need a locality reference).
        for (m in PLUS_FULL.findAll(input)) {
            val ll = plusDecodeFull((m.groupValues[1] + "+" + m.groupValues[2]).uppercase())
            if (valid(ll.lat, ll.lon)) return ll
        }
        if (reference != null) {
            for (m in PLUS_SHORT.findAll(input)) {
                plusDecodeShort(m.groupValues[1] + "+" + m.groupValues[2], reference)?.let { return it }
            }
        }
        return null
    }

    /**
     * Best-effort place name from a Maps share text: the first line that is
     * not a URL, a coordinate pair or a bare Plus Code (e.g.
     * "Madramapur, Civil Lines, Jaipur, Rajasthan 302006"). Null for plain
     * coordinate pastes.
     */
    fun placeNameOf(text: String): String? {
        for (rawLine in text.lines()) {
            val line = rawLine.trim().trimEnd(',')
            if (line.isEmpty()) continue
            if (line.startsWith("http", true) || line.startsWith("geo:", true)) continue
            if (parse(line) != null) continue
            return line.take(80)
        }
        return null
    }

    // ---------- Plus Code (Open Location Code) decoding ----------

    private const val PLUS_ALPHABET = "23456789CFGHJMPQRVWX"
    private val PLUS_PAIR_UNITS = doubleArrayOf(20.0, 1.0, 0.05, 0.0025, 0.000125)

    /** Returns [southLat, southLon, cellSizeDegrees] for decoded [digits]. */
    private fun plusDecodeArea(digits: String): DoubleArray {
        var lat = -90.0
        var lon = -180.0
        val pairs = minOf(digits.length / 2, 5)
        for (p in 0 until pairs) {
            val unit = PLUS_PAIR_UNITS[p]
            lat += PLUS_ALPHABET.indexOf(digits[p * 2]) * unit
            lon += PLUS_ALPHABET.indexOf(digits[p * 2 + 1]) * unit
        }
        var cell = PLUS_PAIR_UNITS[pairs - 1]
        if (digits.length > 10) {
            val grid = PLUS_ALPHABET.indexOf(digits[10])
            val gridCell = cell / 5.0
            lat += (grid / 5) * gridCell
            lon += (grid % 5) * gridCell
            cell = gridCell
        }
        return doubleArrayOf(lat, lon, cell)
    }

    private fun plusEncode(latIn: Double, lonIn: Double): String {
        var lat = latIn.coerceIn(-90.0, 90.0) + 90.0
        var lon = ((lonIn + 180.0) % 360.0 + 360.0) % 360.0
        val sb = StringBuilder()
        for (unit in PLUS_PAIR_UNITS) {
            val latIdx = minOf(19, (lat / unit).toInt())
            val lonIdx = minOf(19, (lon / unit).toInt())
            sb.append(PLUS_ALPHABET[latIdx]).append(PLUS_ALPHABET[lonIdx])
            lat -= latIdx * unit
            lon -= lonIdx * unit
        }
        return sb.toString()
    }

    private fun plusDecodeFull(code: String): LatLon {
        val area = plusDecodeArea(code.replace("+", ""))
        return LatLon(area[0] + area[2] / 2, area[1] + area[2] / 2)
    }

    /**
     * Short Plus Code recovery (official algorithm): expand the missing
     * prefix from the locality [reference] code, then shift by whole
     * prefix-cell steps so the result is nearest to the reference.
     */
    private fun plusDecodeShort(codeRaw: String, reference: LatLon): LatLon? {
        val parts = codeRaw.uppercase().split("+")
        if (parts.size != 2) return null
        val before = parts[0]
        val after = parts[1]
        if (before.length % 2 != 0 || before.length >= 8 || after.length !in 2..3) return null
        if ((before + after).any { it !in PLUS_ALPHABET }) return null
        val refCode = plusEncode(reference.lat, reference.lon)
        val full = refCode.substring(0, 8 - before.length) + before + after
        val area = plusDecodeArea(full)
        var lat = area[0] + area[2] / 2
        var lon = area[1] + area[2] / 2
        val prefixPairs = (8 - before.length) / 2
        if (prefixPairs > 0) {
            val unit = PLUS_PAIR_UNITS[prefixPairs - 1]
            while (lat - reference.lat > unit / 2) lat -= unit
            while (reference.lat - lat > unit / 2) lat += unit
            while (lon - reference.lon > unit / 2) lon -= unit
            while (reference.lon - lon > unit / 2) lon += unit
        }
        return if (valid(lat, lon)) LatLon(lat, lon) else null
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
