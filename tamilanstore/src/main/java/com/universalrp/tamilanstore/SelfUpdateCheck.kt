package com.universalrp.tamilanstore

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/**
 * Read-only public release discovery, not an automatic APK installer or a remotely trusted catalog.
 *
 * Primary source is the tiny static `store-latest.json` on the official website: one small request
 * with no rate limit. The GitHub releases API scan is only a fallback — unauthenticated API calls
 * share a 60/hour budget per IP (a whole carrier NAT can exhaust it), and the scan hard-fails once
 * a repo passes its bounded pagination. When the static file validates, its pinned size and
 * SHA-256 let the Store download and verify the update itself; the API fallback carries only the
 * release-page URL, so the banner opens that page instead.
 */
object SelfUpdateCheck {
    const val RELEASES = "https://github.com/universalrp2003/RP-Android-Apps/releases?q=tamilan-store"
    const val LATEST_JSON = Catalog.WEBSITE + "store-latest.json"
    private const val API = "https://api.github.com/repos/universalrp2003/RP-Android-Apps/releases"
    internal const val PAGE_SIZE = 100
    internal const val MAX_RELEASE_PAGES = 5

    /** A validated store self-release. [apkUrl] is "" (with size 0 and an empty hash) when only
     *  the API fallback answered, meaning there is nothing store-verified to download. */
    data class SelfRelease(val version: String, val apkUrl: String, val size: Long,
        val sha256: String, val releaseUrl: String,
        val whatsNewEn: String = "", val whatsNewTa: String = "") {
        val downloadable: Boolean get() = apkUrl.isNotBlank() && sha256.matches(Regex("[a-f0-9]{64}"))
    }

    suspend fun latestRelease(): SelfRelease? {
        fetchLatestJson()?.let { return it }
        return latestFromApi()
    }

    private suspend fun fetchLatestJson(): SelfRelease? = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val connection = URL(LATEST_JSON).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        try {
            if (connection.responseCode != 200) return@withContext null
            val bytes = connection.inputStream.use { it.readBytesLimited(64 * 1024) }
            parseLatestJson(String(bytes, Charsets.UTF_8))
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Strict structural validation, mirroring the catalog rules for this one release: the APK URL
     * must be exactly the official `Tamilan-Store-v<version>.apk` download under the same tag the
     * release page names, with a bounded size and a lowercase hex SHA-256. Anything else is treated
     * as "no static answer" and the caller falls back — never partially trusted.
     */
    internal fun parseLatestJson(text: String): SelfRelease? = try {
        val root = JSONObject(text)
        val version = root.getString("version")
        if (versionParts(version) == null) return null
        val release = SelfRelease(
            version = version,
            apkUrl = root.getString("apkUrl"),
            size = root.getLong("size"),
            sha256 = root.getString("sha256"),
            releaseUrl = root.getString("releaseUrl"),
            whatsNewEn = if (root.has("whatsNewEn")) root.getString("whatsNewEn") else "",
            whatsNewTa = if (root.has("whatsNewTa")) root.getString("whatsNewTa") else "")
        val uri = URI(release.apkUrl)
        require(uri.scheme == "https" && uri.host == "github.com" && uri.port == -1 &&
            uri.rawUserInfo == null && uri.rawQuery == null && uri.fragment == null)
        require(uri.path == "/universalrp2003/RP-Android-Apps/releases/download/tamilan-store-v$version/Tamilan-Store-v$version.apk")
        require(release.sha256.matches(Regex("[a-f0-9]{64}")))
        require(release.size in 1..200_000_000L)
        val page = URI(release.releaseUrl)
        require(page.scheme == "https" && page.host == "github.com" && page.port == -1 &&
            page.rawUserInfo == null && page.rawQuery == null && page.rawFragment == null)
        require(page.path == "/universalrp2003/RP-Android-Apps/releases/tag/tamilan-store-v$version")
        require(release.whatsNewEn.length <= 400 && release.whatsNewTa.length <= 400)
        release
    } catch (_: Exception) {
        null
    }

    private suspend fun latestFromApi(): SelfRelease? = withContext(Dispatchers.IO) {
        val candidates = mutableListOf<Pair<String, String>>()
        for (page in 1..MAX_RELEASE_PAGES) {
            currentCoroutineContext().ensureActive()
            val connection = URL("$API?per_page=$PAGE_SIZE&page=$page").openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            val releases = try {
                check(connection.responseCode == 200)
                val bytes = connection.inputStream.use { it.readBytesLimited(2_000_000) }
                JSONArray(String(bytes, Charsets.UTF_8))
            } finally {
                connection.disconnect()
            }
            candidates += releases.parseStoreCandidates()
            if (releases.length() < PAGE_SIZE) {
                return@withContext newest(candidates)?.let { (version, url) ->
                    SelfRelease(version, "", 0L, "", url)
                }
            }
        }
        // Do not silently return a possibly stale version if a future repo exceeds our bounded scan.
        error("Release pagination limit reached")
    }

    internal fun JSONArray.parseStoreCandidates(): List<Pair<String, String>> =
        (0 until length()).mapNotNull { i ->
            val release = getJSONObject(i)
            val tag = release.getString("tag_name")
            if (release.getBoolean("draft") || release.getBoolean("prerelease") ||
                !tag.matches(Regex("tamilan-store-v[0-9]+(?:\\.[0-9]+){1,3}"))) return@mapNotNull null

            val version = tag.removePrefix("tamilan-store-v")
            if (versionParts(version) == null) return@mapNotNull null
            val assets = release.optJSONArray("assets") ?: return@mapNotNull null
            val hasApk = (0 until assets.length()).any { j ->
                assets.getJSONObject(j).optString("name") == "Tamilan-Store-v$version.apk"
            }
            if (!hasApk) return@mapNotNull null
            version to "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/$tag"
        }

    internal fun newest(candidates: List<Pair<String, String>>): Pair<String, String>? =
        candidates.filter { versionParts(it.first) != null }
            .maxWithOrNull { a, b -> compareVersions(a.first, b.first) }

    /** A stable release also supersedes its own RC; stripping '-rc1' alone hides that update. */
    internal fun isNewerRelease(currentVersion: String, stableVersion: String): Boolean {
        if (versionParts(stableVersion) == null) return false
        val match = Regex("([0-9]+(?:\\.[0-9]+){1,3})(?:-(rc[0-9]+))?").matchEntire(currentVersion)
            ?: return false
        val current = match.groupValues[1]
        if (versionParts(current) == null) return false
        val compared = compareVersions(stableVersion, current)
        return compared > 0 || (compared == 0 && match.groupValues[2].isNotEmpty())
    }

    private fun compareVersions(a: String, b: String): Int {
        val av = versionParts(a) ?: return -1
        val bv = versionParts(b) ?: return 1
        for (i in 0 until maxOf(av.size, bv.size)) {
            val result = av.getOrElse(i) { 0L }.compareTo(bv.getOrElse(i) { 0L })
            if (result != 0) return result
        }
        return 0
    }

    private fun versionParts(version: String): List<Long>? {
        if (!version.matches(Regex("[0-9]+(?:\\.[0-9]+){1,3}"))) return null
        return version.split('.').map { it.toLongOrNull() ?: return null }
    }

    private fun java.io.InputStream.readBytesLimited(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = read(buffer)
            if (n < 0) break
            check(out.size() + n <= max)
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }
}
