package com.universalrp.animalvoice

import android.content.Context

/**
 * Offline Tamil-name dictionary for common Tamil Nadu / Indian species, bundled as
 * `assets/tamil_species.csv` (columns: scientific_name,tamil_name,region).
 *
 * This is a display aid only: it never filters a guess by itself, never uses location,
 * and a species missing from the list is not assumed absent from the region — the list
 * covers ~200 familiar species out of the model's 11,709, by design.
 */
object RegionalSpecies {
    enum class Region(val pref: String) { TAMIL_NADU("TN"), INDIA("IN") }

    /** Manual region setting (Settings). "all" is the default and changes nothing. */
    enum class RegionFilter(val pref: String) {
        ALL("all"), INDIA("india"), TAMIL_NADU("tamilnadu");
        companion object {
            fun fromPref(value: String?): RegionFilter = entries.firstOrNull { it.pref == value } ?: ALL
        }
    }

    data class Entry(val scientific: String, val tamilName: String, val region: Region)

    /** Pure parser, also used by the unit tests with an in-memory document. Malformed lines are skipped. */
    fun parseCsv(text: String): List<Entry> {
        val seen = mutableSetOf<String>()
        val out = mutableListOf<Entry>()
        for (raw in text.removePrefix("\uFEFF").lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.equals("scientific_name,tamil_name,region", true)) continue
            val parts = line.split(",", limit = 3).map { it.trim() }
            if (parts.size != 3) continue
            val (scientific, tamil, regionText) = parts
            val region = when (regionText.uppercase()) {
                Region.TAMIL_NADU.pref -> Region.TAMIL_NADU
                Region.INDIA.pref -> Region.INDIA
                else -> continue
            }
            if (scientific.isEmpty() || tamil.isEmpty()) continue
            if (!seen.add(scientific.lowercase())) continue
            out.add(Entry(scientific, tamil, region))
        }
        return out
    }

    @Volatile private var cached: List<Entry>? = null

    /** Lazily reads the bundled CSV once; failures fall back to an empty dictionary. */
    fun load(context: Context): List<Entry> {
        cached?.let { return it }
        return synchronized(this) {
            cached ?: runCatching {
                context.assets.open("tamil_species.csv").bufferedReader(Charsets.UTF_8).use { parseCsv(it.readText()) }
            }.getOrDefault(emptyList()).also { cached = it }
        }
    }

    fun entryFor(entries: List<Entry>, scientific: String): Entry? {
        val key = scientific.trim().lowercase()
        return entries.firstOrNull { it.scientific.trim().lowercase() == key }
    }

    /** TN entries belong to both filters; IN entries only to the India filter. ALL matches everything. */
    fun matches(entry: Entry, filter: RegionFilter): Boolean = when (filter) {
        RegionFilter.ALL -> true
        RegionFilter.INDIA -> true
        RegionFilter.TAMIL_NADU -> entry.region == Region.TAMIL_NADU
    }

    fun isRegional(entries: List<Entry>, scientific: String, filter: RegionFilter): Boolean {
        if (filter == RegionFilter.ALL) return true
        val entry = entryFor(entries, scientific) ?: return false
        return matches(entry, filter)
    }
}
