package com.universalrp.animalvoice

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Opt-in on-device field journal. Entries are written only when the user taps
 * "Save to Journal" on a result; no audio is ever stored. The journal lives in
 * `field-journal.json` in the app's private files directory, capped at [MAX_ENTRIES]
 * newest entries, and is saved atomically (temp file + rename) so a kill mid-write
 * cannot corrupt the previous journal.
 */
object FieldJournal {
    const val MAX_ENTRIES = 500
    const val FILE_NAME = "field-journal.json"

    data class Entry(
        val id: String,
        val timestamp: Long,
        val commonName: String,
        val scientificName: String,
        val tamilName: String,
        val score: Float,
        val callHintEn: String,
        val callHintTa: String,
        val note: String,
    )

    fun file(context: Context): File = File(context.filesDir, FILE_NAME)

    fun newId(): String = "e" + System.currentTimeMillis().toString(36) + "-" + (0..999_999).random()

    fun load(file: File): List<Entry> = runCatching {
        if (file.isFile) parse(file.readText(Charsets.UTF_8)) else emptyList()
    }.getOrDefault(emptyList())

    fun load(context: Context): List<Entry> = load(file(context))

    /** Atomic save: write a sibling temp file, then rename over the journal. */
    fun save(file: File, entries: List<Entry>) {
        val capped = entries.take(MAX_ENTRIES)
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(serialize(capped), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }

    fun add(file: File, entry: Entry): List<Entry> {
        val updated = (listOf(entry) + load(file)).take(MAX_ENTRIES)
        save(file, updated)
        return updated
    }

    fun add(context: Context, entry: Entry): List<Entry> = add(file(context), entry)

    fun delete(file: File, id: String): List<Entry> {
        val updated = load(file).filter { it.id != id }
        save(file, updated)
        return updated
    }

    fun delete(context: Context, id: String): List<Entry> = delete(file(context), id)

    fun clear(file: File) { save(file, emptyList()) }
    fun clear(context: Context) { clear(file(context)) }

    fun timestampLabel(epochMs: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(epochMs))

    fun serialize(entries: List<Entry>): String {
        val sb = StringBuilder()
        sb.append("{\"entries\":[")
        entries.forEachIndexed { index, e ->
            if (index > 0) sb.append(',')
            sb.append('{')
            appendField(sb, "id", e.id, true)
            appendField(sb, "timestamp", e.timestamp.toString(), false)
            appendField(sb, "common", e.commonName, false)
            appendField(sb, "scientific", e.scientificName, false)
            appendField(sb, "tamil", e.tamilName, false)
            appendField(sb, "score", e.score.toDouble().toString(), false)
            appendField(sb, "hintEn", e.callHintEn, false)
            appendField(sb, "hintTa", e.callHintTa, false)
            appendField(sb, "note", e.note, false)
            sb.append('}')
        }
        sb.append("]}")
        return sb.toString()
    }

    private fun appendField(sb: StringBuilder, key: String, value: String, first: Boolean) {
        if (!first) sb.append(',')
        sb.append('"').append(key).append("\":")
        if (key == "timestamp" || key == "score") sb.append(value)
        else sb.append('"').append(escapeJson(value)).append('"')
    }

    private fun escapeJson(value: String): String = buildString {
        for (c in value) when (c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            '\b' -> append("\\b")
            '\u000C' -> append("\\f")
            else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
        }
    }

    fun parse(text: String): List<Entry> {
        val root = JsonParser(text).parse()
        val list: List<*> = when (root) {
            is Map<*, *> -> root["entries"] as? List<*> ?: return emptyList()
            is List<*> -> root
            else -> return emptyList()
        }
        return list.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            fun s(key: String) = m[key] as? String ?: ""
            val ts = (m["timestamp"] as? Number)?.toLong() ?: 0L
            val score = (m["score"] as? Number)?.toFloat() ?: 0f
            Entry(
                id = s("id"), timestamp = ts, commonName = s("common"),
                scientificName = s("scientific"), tamilName = s("tamil"), score = score,
                callHintEn = s("hintEn"), callHintTa = s("hintTa"), note = s("note"),
            )
        }.filter { it.id.isNotEmpty() }.take(MAX_ENTRIES)
    }

    /** Plain-text journal summary for the Share sheet, newest first as stored. */
    fun exportText(entries: List<Entry>, tamil: Boolean): String {
        if (entries.isEmpty()) return if (tamil) "குறிப்பேடு காலி." else "Field journal is empty."
        val out = StringBuilder()
        entries.forEachIndexed { index, e ->
            if (index > 0) out.append("\n\n")
            out.append(timestampLabel(e.timestamp)).append(" · ")
                .append(e.commonName).append(" (").append(e.scientificName).append(") · ")
                .append((e.score * 100).roundToLong().toString()).append('%')
            if (e.tamilName.isNotBlank()) out.append('\n').append(e.tamilName)
            val hint = if (tamil) e.callHintTa else e.callHintEn
            if (hint.isNotBlank()) out.append('\n').append(hint)
            if (e.note.isNotBlank()) out.append('\n').append(e.note)
        }
        return out.toString()
    }

    fun exportCsv(entries: List<Entry>): String {
        val out = StringBuilder()
        out.append("timestamp,common_name,scientific_name,tamil_name,score_percent,call_hint_en,call_hint_ta,note")
        for (e in entries) {
            out.append('\n')
            out.append(csvField(timestampLabel(e.timestamp))).append(',')
            out.append(csvField(e.commonName)).append(',')
            out.append(csvField(e.scientificName)).append(',')
            out.append(csvField(e.tamilName)).append(',')
            out.append((e.score * 100).roundToLong().toString()).append(',')
            out.append(csvField(e.callHintEn)).append(',')
            out.append(csvField(e.callHintTa)).append(',')
            out.append(csvField(e.note))
        }
        return out.toString()
    }

    private fun csvField(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' })
            "\"" + value.replace("\"", "\"\"") + "\""
        else value

    /** Minimal JSON reader for our own journal file (no org.json dependency, unit-testable). */
    private class JsonParser(private val text: String) {
        private var pos = 0

        fun parse(): Any? {
            val value = value()
            ws()
            require(pos == text.length) { "Trailing content" }
            return value
        }

        private fun ws() { while (pos < text.length && text[pos].isWhitespace()) pos++ }

        private fun value(): Any? {
            ws()
            require(pos < text.length) { "Unexpected end" }
            return when (text[pos]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> num()
            }
        }

        private fun obj(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            pos++
            ws()
            if (pos < text.length && text[pos] == '}') { pos++; return map }
            while (true) {
                ws()
                val key = str()
                ws(); require(pos < text.length && text[pos] == ':') { "Expected :" }; pos++
                map[key] = value()
                ws()
                require(pos < text.length) { "Unterminated object" }
                if (text[pos] == '}') { pos++; return map }
                require(text[pos] == ',') { "Expected ," }; pos++
            }
        }

        private fun arr(): List<Any?> {
            val list = mutableListOf<Any?>()
            pos++
            ws()
            if (pos < text.length && text[pos] == ']') { pos++; return list }
            while (true) {
                list.add(value())
                ws()
                require(pos < text.length) { "Unterminated array" }
                if (text[pos] == ']') { pos++; return list }
                require(text[pos] == ',') { "Expected ," }; pos++
            }
        }

        private fun str(): String {
            require(pos < text.length && text[pos] == '"') { "Expected string" }
            pos++
            val sb = StringBuilder()
            while (pos < text.length) {
                when (val c = text[pos++]) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        require(pos < text.length) { "Bad escape" }
                        when (text[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> {
                                require(pos + 4 <= text.length) { "Bad unicode escape" }
                                sb.append(text.substring(pos, pos + 4).toInt(16).toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Bad escape")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun num(): Double {
            val start = pos
            while (pos < text.length && text[pos] in "-+0123456789.eE") pos++
            require(pos > start) { "Bad value" }
            return text.substring(start, pos).toDouble()
        }

        private fun lit(word: String, result: Any?): Any? {
            require(text.startsWith(word, pos)) { "Bad literal" }
            pos += word.length
            return result
        }
    }
}
