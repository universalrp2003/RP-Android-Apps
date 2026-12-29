package com.universalrp.tamilnadufm.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Searches the live open radio directory (radio-browser.info).
 *
 * The app ships a seed list so it works immediately, but a directory is the only
 * honest way to keep hundreds of Tamil/world stations current — stream URLs come
 * and go. The directory is free, needs no key and no account, and the request is
 * made straight from the phone: no server in the middle.
 */
object DirectoryClient {

    /** Hard cap on one directory response; anything larger is not a station list. */
    private const val MAX_BODY_BYTES = 2 * 1024 * 1024

    private val mirrors = listOf(
        "https://de1.api.radio-browser.info",
        "https://de2.api.radio-browser.info",
        "https://nl1.api.radio-browser.info",
        "https://at1.api.radio-browser.info",
    )

    /** Free-text search across the whole directory. */
    suspend fun search(text: String, limit: Int = 60): List<RadioStation> =
        query(mapOf("name" to text), limit)

    /** Popular Tamil stations (used by "Discover Tamil stations"). */
    suspend fun popularTamil(limit: Int = 80): List<RadioStation> =
        query(
            mapOf("language" to "tamil", "order" to "votes", "reverse" to "true"),
            limit,
        )

    /** News stations in a given language, e.g. English or Tamil. */
    suspend fun news(language: String, limit: Int = 60): List<RadioStation> =
        query(
            mapOf(
                "language" to language,
                "tag" to "news",
                "order" to "votes",
                "reverse" to "true",
            ),
            limit,
        )

    private suspend fun query(params: Map<String, String>, limit: Int): List<RadioStation> =
        withContext(Dispatchers.IO) {
            val full = params + mapOf(
                "limit" to limit.toString(),
                "hidebroken" to "true",
                "order" to (params["order"] ?: "votes"),
                "reverse" to (params["reverse"] ?: "true"),
            )
            val queryString = full.entries.joinToString("&") { (key, value) ->
                "$key=${URLEncoder.encode(value, "UTF-8")}"
            }

            for (mirror in mirrors) {
                try {
                    // An empty successful answer is not a connection error; don't wait for
                    // every mirror when the directory simply has no matching station.
                    return@withContext fetch("$mirror/json/stations/search?$queryString")
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Try another mirror only after a failed request.
                }
            }
            emptyList()
        }

    private fun fetch(url: String): List<RadioStation> {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5_000
            readTimeout = 8_000
            // Never silently follow redirects (they can bounce to unexpected
            // places, including across protocols); a redirecting mirror just
            // fails over to the next one via the caller's catch.
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "RameshRadio/1.34 (Android)")
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (connection.responseCode !in 200..299) throw IOException("Directory HTTP ${connection.responseCode}")
            val body = String(readCapped(connection), Charsets.UTF_8)
            val array = JSONArray(body)
            val stations = ArrayList<RadioStation>(array.length())
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val station = RadioStation.fromJson(item)
                if (station.url.isBlank()) continue
                if (station.url.startsWith("http://") || station.url.startsWith("https://")) {
                    stations.add(
                        station.copy(
                            category = categoryFor(station, Category.OTHER),
                            verified = item.optInt("lastcheckok", 1) == 1,
                        )
                    )
                }
            }
            // The directory returns the same stream URL more than once (relays, duplicate
            // entries, the same station under two names). Compose's LazyColumn treats the
            // key as unique and THROWS "Key <url> was already used" when it is not — which
            // is why opening the live station list only crashed sometimes: it depended on
            // whether that particular directory answer happened to contain a duplicate.
            return stations.distinctBy { it.url }
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    /** Streams the body with a byte counter and refuses anything past
     * [MAX_BODY_BYTES] instead of trusting the network with unbounded memory. */
    private fun readCapped(connection: HttpURLConnection): ByteArray {
        val buffer = ByteArray(16 * 1024)
        val out = ByteArrayOutputStream()
        connection.inputStream.use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (out.size() + read > MAX_BODY_BYTES) {
                    throw IOException("Directory response exceeds the 2 MiB cap")
                }
                out.write(buffer, 0, read)
            }
        }
        return out.toByteArray()
    }

    /** Maps a directory hit onto one of our categories, for chip filtering. */
    fun categoryFor(station: RadioStation, fallback: String): String {
        val text = (station.name + " " + station.tags).lowercase()
        val tamil = station.language.lowercase().contains("tamil")
        // A generic community "news" tag is not evidence of a news-focused station.
        val newsName = station.name.lowercase().contains("news")
        return when {
            newsName && tamil -> Category.TAMIL_NEWS
            newsName && station.countryCode == "IN" -> Category.INDIA_NEWS
            newsName -> Category.WORLD_NEWS
            tamil && (text.contains("bakthi") || text.contains("devotional") ||
                text.contains("bhakti") || text.contains("temple")) -> Category.TAMIL_DEVOTIONAL
            tamil && station.countryCode in listOf("LK", "MY", "SG") -> Category.TAMIL_FM
            tamil -> Category.TAMIL
            else -> fallback
        }
    }
}
