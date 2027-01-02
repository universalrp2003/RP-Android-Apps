package com.universalrp.rpastrology.engine

import java.io.File
import java.time.LocalDate
import com.universalrp.rpastrology.kp.Place
import com.universalrp.rpastrology.kp.PlaceAtlas

/**
 * One saved chart profile (Phase 3 quick record): everything needed to
 * refill the birth input form and recalculate offline.
 */
data class ChartProfile(
    val id: Long,
    val name: String,
    /** ISO date yyyy-MM-dd. */
    val dateIso: String,
    /** Local time HH:mm:ss. */
    val timeHms: String,
    val lat: Double,
    val lon: Double,
    val placeLabel: String,
    val zoneId: String,
    /** Life events entered in the BTR screen for this chart (owner 0.8.19). */
    val btrEvents: List<BtrSavedEvent> = emptyList()
) {
    /** Same-chart key used to find this profile from an open chart. */
    val chartKey: String get() = ChartKey.of(name, dateIso, lat, lon)
}

/**
 * One BTR life-event row as the user entered it (owner 0.8.19). [dateText]
 * is the dd/MM/yyyy text the row shows, so a restored row looks exactly as
 * it did; [negative] is the "did NOT happen" flag.
 */
data class BtrSavedEvent(
    val kindKey: String,
    val dateText: String,
    val negative: Boolean = false
)

/**
 * Stable identity of a chart for the BTR session and its saved events
 * (owner 0.8.19). Time is deliberately left out: a rectified birth time
 * is the same person, so the events survive a corrected time.
 */
object ChartKey {
    fun of(name: String, dateIso: String, lat: Double, lon: Double): String =
        name.trim().lowercase(java.util.Locale.ROOT) + "|" + dateIso + "|" +
            String.format(java.util.Locale.US, "%.3f", lat) + "|" +
            String.format(java.util.Locale.US, "%.3f", lon)
}

/**
 * JSON encode/decode for chart profiles. Hand-rolled (no JSON library
 * dependency) and tolerant on decode: malformed entries are skipped, a
 * non-array or unparseable document yields an empty list. The same JSON
 * is the backup/restore format shared between devices.
 */
object ProfileJson {

    fun encode(profiles: List<ChartProfile>): String =
        profiles.joinToString(separator = ",", prefix = "[", postfix = "]") { p ->
            buildString {
                append('{')
                append("\"id\":").append(p.id)
                append(",\"name\":").append(quote(p.name))
                append(",\"date\":").append(quote(p.dateIso))
                append(",\"time\":").append(quote(p.timeHms))
                append(",\"lat\":").append(CoordinateParser.format(p.lat))
                append(",\"lon\":").append(CoordinateParser.format(p.lon))
                append(",\"place\":").append(quote(p.placeLabel))
                append(",\"zone\":").append(quote(p.zoneId))
                if (p.btrEvents.isNotEmpty()) {
                    append(",\"btr\":[")
                    p.btrEvents.forEachIndexed { i, e ->
                        if (i > 0) append(',')
                        append("{\"kind\":").append(quote(e.kindKey))
                        append(",\"date\":").append(quote(e.dateText))
                        append(",\"neg\":").append(if (e.negative) "true" else "false")
                        append('}')
                    }
                    append(']')
                }
                append('}')
            }
        }

    fun decode(text: String): List<ChartProfile> {
        val root = try {
            JsonParser(text).parseRoot()
        } catch (e: Exception) {
            return emptyList()
        }
        val array = root as? List<*> ?: return emptyList()
        val out = ArrayList<ChartProfile>()
        for (item in array) {
            val obj = item as? Map<*, *> ?: continue
            val lat = (obj["lat"] as? Number)?.toDouble() ?: continue
            val lon = (obj["lon"] as? Number)?.toDouble() ?: continue
            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) continue
            val dateIso = obj["date"] as? String ?: continue
            try {
                LocalDate.parse(dateIso)
            } catch (e: Exception) {
                continue
            }
            out.add(
                ChartProfile(
                    id = (obj["id"] as? Number)?.toLong() ?: 0L,
                    name = obj["name"] as? String ?: "",
                    dateIso = dateIso,
                    timeHms = obj["time"] as? String ?: "00:00:00",
                    lat = lat,
                    lon = lon,
                    placeLabel = obj["place"] as? String ?: "",
                    zoneId = obj["zone"] as? String ?: "Asia/Kolkata",
                    btrEvents = decodeBtr(obj["btr"])
                )
            )
        }
        return out
    }

    /** Tolerant BTR list decode: a malformed row is skipped, never fatal. */
    private fun decodeBtr(raw: Any?): List<BtrSavedEvent> {
        val rows = raw as? List<*> ?: return emptyList()
        return rows.mapNotNull { row ->
            val obj = row as? Map<*, *> ?: return@mapNotNull null
            val kind = obj["kind"] as? String ?: return@mapNotNull null
            val date = obj["date"] as? String ?: return@mapNotNull null
            BtrSavedEvent(kind, date, obj["neg"] as? Boolean ?: false)
        }
    }

    /**
     * Backup document (owner 0.7.0): wraps the profiles array plus the
     * astrology settings map so one file restores everything offline.
     * Decoding also accepts the legacy bare profiles array.
     */
    fun encodeBackup(profiles: List<ChartProfile>, settings: AstrologySettings): String =
        buildString {
            append("{\"app\":\"RP Astrology\",\"version\":1,\"profiles\":")
            append(encode(profiles))
            append(",\"settings\":{")
            var first = true
            for ((k, v) in settings.toMap()) {
                if (!first) append(',')
                first = false
                append(quote(k)).append(':').append(quote(v))
            }
            append("}}")
        }

    fun decodeBackup(text: String): Pair<List<ChartProfile>, AstrologySettings>? {
        val root = try {
            JsonParser(text).parseRoot()
        } catch (e: Exception) {
            return null
        }
        return when (root) {
            is List<*> -> decode(text) to AstrologySettings.DEFAULT
            is Map<*, *> -> {
                val profiles = decode(toJsonText(root["profiles"]))
                val rawSettings = root["settings"] as? Map<*, *> ?: emptyMap<Any, Any>()
                val settingsMap = rawSettings.entries.associate { (k, v) -> k.toString() to v.toString() }
                profiles to AstrologySettings.fromMap(settingsMap)
            }
            else -> null
        }
    }

    private fun toJsonText(value: Any?): String = when (value) {
        null -> "null"
        is String -> quote(value)
        is Number, is Boolean -> value.toString()
        is List<*> -> value.joinToString(",", "[", "]") { toJsonText(it) }
        is Map<*, *> -> value.entries.joinToString(",", "{", "}") { (k, v) ->
            quote(k.toString()) + ":" + toJsonText(v)
        }
        else -> quote(value.toString())
    }

    private fun quote(value: String): String = buildString {
        append('"')
        for (c in value) {
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> if (c.code < 0x20) {
                    append(String.format(java.util.Locale.US, "\\u%04x", c.code))
                } else {
                    append(c)
                }
            }
        }
        append('"')
    }

    /** Minimal JSON parser: objects, arrays, strings, numbers, literals. */
    private class JsonParser(private val s: String) {
        private var i = 0

        fun parseRoot(): Any? {
            val v = parseValue()
            skipWs()
            return v
        }

        private fun skipWs() {
            while (i < s.length && (s[i] == ' ' || s[i] == '\n' || s[i] == '\r' || s[i] == '\t')) i++
        }

        private fun parseValue(): Any? {
            skipWs()
            if (i >= s.length) throw IllegalArgumentException("eof")
            return when (s[i]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); null }
                else -> parseNumber()
            }
        }

        private fun expect(lit: String) {
            if (!s.startsWith(lit, i)) throw IllegalArgumentException("bad literal")
            i += lit.length
        }

        private fun parseObject(): Map<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            i++ // {
            skipWs()
            if (i < s.length && s[i] == '}') {
                i++
                return out
            }
            while (true) {
                skipWs()
                val key = parseString()
                skipWs()
                if (i >= s.length || s[i] != ':') throw IllegalArgumentException("expected :")
                i++
                out[key] = parseValue()
                skipWs()
                if (i >= s.length) throw IllegalArgumentException("eof in object")
                if (s[i] == '}') {
                    i++
                    return out
                }
                if (s[i] != ',') throw IllegalArgumentException("expected ,")
                i++
            }
        }

        private fun parseArray(): List<Any?> {
            val out = ArrayList<Any?>()
            i++ // [
            skipWs()
            if (i < s.length && s[i] == ']') {
                i++
                return out
            }
            while (true) {
                out.add(parseValue())
                skipWs()
                if (i >= s.length) throw IllegalArgumentException("eof in array")
                if (s[i] == ']') {
                    i++
                    return out
                }
                if (s[i] != ',') throw IllegalArgumentException("expected ,")
                i++
            }
        }

        private fun parseString(): String {
            if (i >= s.length || s[i] != '"') throw IllegalArgumentException("expected string")
            i++
            val sb = StringBuilder()
            while (i < s.length) {
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (i >= s.length) throw IllegalArgumentException("eof in escape")
                        when (val e = s[i++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) throw IllegalArgumentException("bad \\u")
                                sb.append(s.substring(i, i + 4).toInt(16).toChar())
                                i += 4
                            }
                            else -> throw IllegalArgumentException("bad escape $e")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("unterminated string")
        }

        private fun parseNumber(): Double {
            val start = i
            if (i < s.length && s[i] == '-') i++
            while (i < s.length && (s[i].isDigit() || s[i] == '.' || s[i] == 'e' || s[i] == 'E' || s[i] == '+' || s[i] == '-')) i++
            if (start == i) throw IllegalArgumentException("bad value")
            return s.substring(start, i).toDouble()
        }
    }
}

/** On-device profile storage: a single JSON file in internal storage. */
class ProfileStore(context: RpContext) {
    private val file = File(context.filesDir, "profiles.json")

    fun load(): List<ChartProfile> = try {
        if (!file.exists()) emptyList() else ProfileJson.decode(file.readText(Charsets.UTF_8))
    } catch (e: Exception) {
        emptyList()
    }

    fun saveAll(profiles: List<ChartProfile>) {
        try {
            file.writeText(ProfileJson.encode(profiles), Charsets.UTF_8)
        } catch (e: Exception) {
            // Internal storage write failure: profiles remain in memory for
            // this session; nothing else sensible to do offline.
        }
    }

    /**
     * In-place edit (owner 0.8.22). Keeps the profile's [id] and carries its
     * BTR events over to the new [ChartKey], since the events live inside the
     * profile and the key is derived from name, date and place. Returns false
     * when no profile has [id].
     */
    fun update(id: Long, updated: ChartProfile): Boolean {
        val next = applyUpdate(load(), id, updated) ?: return false
        saveAll(next)
        return true
    }

    companion object {
        /** Pure core of [update]: null when [id] is absent. */
        fun applyUpdate(
            profiles: List<ChartProfile>,
            id: Long,
            updated: ChartProfile
        ): List<ChartProfile>? {
            val old = profiles.firstOrNull { it.id == id } ?: return null
            val migrated = updated.copy(id = id, btrEvents = old.btrEvents)
            return profiles.map { if (it.id == id) migrated else it }
        }
    }
}

/** Small persisted UI preferences (language + last-used birth inputs). */
object AppPrefs {

    data class LastInput(
        val name: String,
        val dateIso: String,
        val timeHms: String,
        val latText: String,
        val lonText: String,
        val placeLabel: String,
        val zoneId: String
    )

    private fun prefs(context: RpContext) =
        context.getSharedPreferences("rp_prefs", RpContext.MODE_PRIVATE)

    fun tamil(context: RpContext): Boolean = prefs(context).getBoolean("tamil", true)

    fun setTamil(context: RpContext, value: Boolean) {
        prefs(context).edit().putBoolean("tamil", value).apply()
    }

    /** Wisdom disclaimer seen on first launch (owner 0.8.5). */
    fun seenFirstLaunchDisclaimer(context: RpContext): Boolean =
        prefs(context).getBoolean("seen_first_launch_disclaimer", false)

    fun setSeenFirstLaunchDisclaimer(context: RpContext) {
        prefs(context).edit().putBoolean("seen_first_launch_disclaimer", true).apply()
    }

    /** Birth date/time (ISO local date-time) of the last calculated
     *  chart; a change triggers the wisdom disclaimer again. */
    fun lastCalculatedBirth(context: RpContext): String? =
        prefs(context).getString("last_calc_birth", null)

    fun setLastCalculatedBirth(context: RpContext, value: String) {
        prefs(context).edit().putString("last_calc_birth", value).apply()
    }

    fun lastInput(context: RpContext): LastInput? {
        val p = prefs(context)
        if (!p.contains("last_date")) return null
        return LastInput(
            name = p.getString("last_name", "") ?: "",
            dateIso = p.getString("last_date", "1981-08-13") ?: "1981-08-13",
            timeHms = p.getString("last_time", "12:26:30") ?: "12:26:30",
            latText = p.getString("last_lat", "10.716667") ?: "10.716667",
            lonText = p.getString("last_lon", "77.883333") ?: "77.883333",
            placeLabel = p.getString("last_place", "") ?: "",
            zoneId = p.getString("last_zone", "Asia/Kolkata") ?: "Asia/Kolkata"
        )
    }

    fun dark(context: RpContext): Boolean = prefs(context).getBoolean("dark", true)

    fun setDark(context: RpContext, value: Boolean) {
        prefs(context).edit().putBoolean("dark", value).apply()
    }

    // Frequently used places (owner request): most recently picked first,
    // so the shortcut chips always reflect real usage. Stored as
    // tab-separated nameEn/nameTa/lat/lon/zoneId lines, capped at 10.
    fun frequentPlaces(context: RpContext): List<Place> = runCatching {
        frequentPlacesOrThrow(context)
    }.getOrElse { frequentDefaults() }

    private fun frequentDefaults(): List<Place> =
        listOf("Pallapatti", "Dindigul", "Tiruchirappalli", "Chennai", "Madurai", "Coimbatore")
            .mapNotNull { PlaceAtlas.byNameEn(it) }

    private fun frequentPlacesOrThrow(context: RpContext): List<Place> {
        val raw = prefs(context).getString("frequent_places", null)
        if (raw.isNullOrBlank()) {
            return frequentDefaults()
        }
        return raw.lines().mapNotNull { line ->
            val p = line.split("\t")
            if (p.size != 5) null else {
                val lat = p[2].toDoubleOrNull()
                val lon = p[3].toDoubleOrNull()
                if (lat == null || lon == null) null else Place(p[0], p[1], lat, lon, p[4])
            }
        }
    }

    fun recordFrequent(context: RpContext, place: Place) {
        val rest = frequentPlaces(context).filter {
            !(it.nameEn == place.nameEn && it.lat == place.lat && it.lon == place.lon)
        }
        val updated = (listOf(place) + rest).take(10)
        prefs(context).edit().putString(
            "frequent_places",
            updated.joinToString("\n") {
                listOf(it.nameEn, it.nameTa, it.lat.toString(), it.lon.toString(), it.zoneId)
                    .joinToString("\t")
            }
        ).apply()
    }

    data class PoruthamPerson(
        val name: String,
        val dateIso: String,
        val timeHms: String,
        val latText: String,
        val lonText: String,
        val placeLabel: String
    )

    private fun poruthamPerson(context: RpContext, prefix: String): PoruthamPerson? {
        val p = prefs(context)
        if (!p.contains("${prefix}_date")) return null
        return PoruthamPerson(
            name = p.getString("${prefix}_name", "") ?: "",
            dateIso = p.getString("${prefix}_date", "") ?: "",
            timeHms = p.getString("${prefix}_time", "12:00:00") ?: "12:00:00",
            latText = p.getString("${prefix}_lat", "") ?: "",
            lonText = p.getString("${prefix}_lon", "") ?: "",
            placeLabel = p.getString("${prefix}_place", "") ?: ""
        )
    }

    fun poruthamMale(context: RpContext): PoruthamPerson? = poruthamPerson(context, "por_m")

    fun poruthamFemale(context: RpContext): PoruthamPerson? = poruthamPerson(context, "por_f")

    fun savePoruthamPair(context: RpContext, male: PoruthamPerson, female: PoruthamPerson) {
        val e = prefs(context).edit()
        fun put(prefix: String, p: PoruthamPerson) {
            e.putString("${prefix}_name", p.name)
            e.putString("${prefix}_date", p.dateIso)
            e.putString("${prefix}_time", p.timeHms)
            e.putString("${prefix}_lat", p.latText)
            e.putString("${prefix}_lon", p.lonText)
            e.putString("${prefix}_place", p.placeLabel)
        }
        put("por_m", male)
        put("por_f", female)
        e.apply()
    }

    // ---- Default Person + daily forecast notification (owner 0.8.8) ----

    /** The ★ Default Person chart id, or null when none is marked. */
    fun defaultChartId(context: RpContext): Long? {
        val v = prefs(context).getLong("default_chart_id", -1L)
        return v.takeIf { it >= 0L }
    }

    fun setDefaultChartId(context: RpContext, id: Long?) {
        val e = prefs(context).edit()
        if (id == null) e.remove("default_chart_id") else e.putLong("default_chart_id", id)
        e.apply()
    }

    /** One-time prompt (single saved chart, no default yet) already shown. */
    fun defaultPromptSeen(context: RpContext): Boolean =
        prefs(context).getBoolean("default_prompt_seen", false)

    fun setDefaultPromptSeen(context: RpContext) {
        prefs(context).edit().putBoolean("default_prompt_seen", true).apply()
    }

    fun dailyNotificationEnabled(context: RpContext): Boolean =
        prefs(context).getBoolean("daily_notif_enabled", false)

    fun setDailyNotificationEnabled(context: RpContext, enabled: Boolean) {
        prefs(context).edit().putBoolean("daily_notif_enabled", enabled).apply()
    }

    /** Notification permission auto-asked once from the forecast card (owner 0.8.14). */
    fun notificationAutoAskSeen(context: RpContext): Boolean =
        prefs(context).getBoolean("notif_auto_ask_seen", false)

    fun setNotificationAutoAskSeen(context: RpContext) {
        prefs(context).edit().putBoolean("notif_auto_ask_seen", true).apply()
    }

    /** Preferred daily forecast time as (hour 0-23, minute); 07:00 default. */
    fun dailyNotificationTime(context: RpContext): Pair<Int, Int> {
        val p = prefs(context)
        return (p.getInt("daily_notif_hour", 7) and 23) to (p.getInt("daily_notif_minute", 0) and 59)
    }

    fun setDailyNotificationTime(context: RpContext, hour: Int, minute: Int) {
        prefs(context).edit()
            .putInt("daily_notif_hour", hour and 23)
            .putInt("daily_notif_minute", minute and 59)
            .apply()
    }

    fun saveLastInput(context: RpContext, input: LastInput) {
        prefs(context).edit()
            .putString("last_name", input.name)
            .putString("last_date", input.dateIso)
            .putString("last_time", input.timeHms)
            .putString("last_lat", input.latText)
            .putString("last_lon", input.lonText)
            .putString("last_place", input.placeLabel)
            .putString("last_zone", input.zoneId)
            .apply()
    }
}
