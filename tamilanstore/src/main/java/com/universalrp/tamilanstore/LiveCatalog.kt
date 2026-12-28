package com.universalrp.tamilanstore

import android.content.Context
import java.net.HttpURLConnection

/** HTTPS transport + pinned package identities; APK signer/hash verification remains separate. */
object LiveCatalog {
    const val URL = Catalog.WEBSITE + "catalog-v13.json"
    private val FALLBACKS = listOf(
        Catalog.WEBSITE + "catalog-v12.json", Catalog.WEBSITE + "catalog-v11.json",
        Catalog.WEBSITE + "catalog-v10.json", Catalog.WEBSITE + "catalog-v9.json",
        Catalog.WEBSITE + "catalog-v8.json", Catalog.WEBSITE + "catalog-v7.json",
        Catalog.WEBSITE + "catalog-v6.json", Catalog.WEBSITE + "catalog-v5.json")

    fun validate(text: String, baseline: List<StoreApp>): List<StoreApp> {
        val next = Catalog.parseLive(text)
        // A live feed can lag this build: the website is regenerated from public releases on its own
        // deployment, so a phone that refreshes in that window sees fewer apps than it ships with.
        // That must not be called "rejected" - the app the user already has keeps working, and the
        // feed only ever updates the entries it does list. Every listed id that this build already
        // knows must keep the same package and never roll back; an id this build does not know yet
        // is a newly released app that joined the Store after this build shipped, and it is adopted
        // (appended in feed order) after the same field-by-field validation parseLive applied.
        // Adoption never widens trust: the download URL, hash, package and version rules are
        // identical, and the signer check at install time still pins every archive.
        val identities = baseline.associateBy { it.id }
        next.forEach { app ->
            val previous = identities[app.id] ?: return@forEach
            require(app.packageName == previous.packageName)
            val state = InstalledStatus.resolve(InstalledApp(previous.version, true), app.version)
            require(state == AppStatus.CURRENT || state == AppStatus.UPDATE_AVAILABLE)
            // A version cannot silently acquire different content under the same label.
            if (state == AppStatus.CURRENT) require(app.sha256 == previous.sha256 && app.size == previous.size && app.url == previous.url)
        }
        // Keep the apps this build knows about if the feed is short, so nothing disappears from the
        // list; the feed's own values win for every id it does carry. Brand-new verified ids from
        // the feed are appended after them, in feed order.
        val updated = next.associateBy { it.id }
        return baseline.map { updated[it.id] ?: it } + next.filter { it.id !in identities }
    }
    /** A failed or invalid live refresh falls back to the bundled catalog, never to unvalidated data. */
    fun forUpdateCheck(bundled: List<StoreApp>, fetchLive: () -> String): List<StoreApp> = try {
        validate(fetchLive(), bundled)
    } catch (cancelled: java.util.concurrent.CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        bundled
    }

    /**
     * Conditional fetch: the last good body and its ETag are kept per endpoint, so a refresh that
     * finds nothing new costs one small 304 instead of re-downloading the whole catalog (and there
     * is no per-request cache-busting nonce any more). A 304 without a cached body (fresh process,
     * cleared prefs) simply refetches unconditionally. Fallbacks are tried only on 404: the older
     * endpoints keep their frozen identity sets for older Store builds.
     */
    fun fetch(context: Context): String {
        val prefs = context.getSharedPreferences("live_catalog_cache_v1", Context.MODE_PRIVATE)
        return fetchAt(URL, FALLBACKS, prefs)
    }
    private fun fetchAt(endpoint: String, fallbacks: List<String>, prefs: android.content.SharedPreferences): String {
        val cachedBody = prefs.getString("body:$endpoint", null)
        val cachedEtag = prefs.getString("etag:$endpoint", null)
        val connection = java.net.URL(endpoint).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        if (cachedEtag != null && cachedBody != null) connection.setRequestProperty("If-None-Match", cachedEtag)
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        try {
            if (connection.responseCode == 404 && fallbacks.isNotEmpty()) return fetchAt(fallbacks.first(), fallbacks.drop(1), prefs)
            if (connection.responseCode == 304 && cachedBody != null) return cachedBody
            check(connection.responseCode == 200)
            val body = connection.inputStream.use { stream ->
                val bytes = stream.readBytesLimited(512 * 1024)
                String(bytes, Charsets.UTF_8)
            }
            // Only a body that parses as a catalog is worth caching for the next conditional check;
            // validation itself still runs on every refresh, cached or not.
            if (runCatching { Catalog.parseLive(body) }.isSuccess) {
                val etag = connection.getHeaderField("ETag")
                prefs.edit().putString("body:$endpoint", body)
                    .apply { if (etag != null) putString("etag:$endpoint", etag) else remove("etag:$endpoint") }
                    .apply()
            }
            return body
        } finally { connection.disconnect() }
    }
    private fun java.io.InputStream.readBytesLimited(limit: Int): ByteArray {
        val result = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            require(result.size() + count <= limit)
            result.write(buffer, 0, count)
        }
        return result.toByteArray()
    }
}
