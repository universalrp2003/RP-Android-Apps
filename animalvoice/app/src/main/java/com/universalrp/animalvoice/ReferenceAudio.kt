package com.universalrp.animalvoice

import android.content.Context
import android.text.Html
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

/**
 * Licence-verified reference call audio from Wikimedia Commons, fetched only on an
 * explicit user tap — never automatically. Mirrors [ReferencePhoto]'s security model:
 * HTTPS to an allowlist of Wikimedia hosts only, approved Creative Commons licences
 * (BY / BY-SA / CC0) only, non-empty artist/credit required before anything is
 * downloaded, and a hard 5 MB cap. The downloaded file lives in the cache directory
 * and is the caller's responsibility to delete after playback.
 */
object ReferenceAudio {
    data class Licence(val name: String, val url: String)
    data class Result(
        val file: File,
        val title: String,
        val artist: String,
        val licence: String,
        val licenceUrl: String,
        val creditUrl: String,
        val mime: String,
    )

    private const val MAX_BYTES = 5_000_000
    private val hosts = setOf("en.wikipedia.org", "commons.wikimedia.org", "upload.wikimedia.org")
    // audio/x-wav is the MIME Commons reports for .wav files; it is the same audio/wav family.
    private val mimes = setOf("audio/ogg", "audio/mpeg", "audio/wav", "audio/x-wav", "audio/flac")

    fun allowed(url: URL): Boolean = url.protocol == "https" && url.userInfo == null &&
        (url.port == -1 || url.port == 443) && url.host.lowercase() in hosts

    fun validMime(raw: String?): Boolean {
        val mime = raw?.substringBefore(';')?.trim()?.lowercase() ?: return false
        return mime in mimes
    }

    private fun extensionFor(mime: String): String = when (mime.trim().lowercase()) {
        "audio/ogg" -> "ogg"
        "audio/mpeg" -> "mp3"
        "audio/wav", "audio/x-wav" -> "wav"
        "audio/flac" -> "flac"
        else -> "bin"
    }

    /** Same reuse-safe licence policy as [ReferencePhoto], plus CC0. No NC/ND, ever. */
    fun licence(rawUrl: String): Licence? {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true) || !uri.host.equals("creativecommons.org", ignoreCase = true)) return null
        if (uri.userInfo != null || (uri.port != -1 && uri.port != 443) || uri.query != null || uri.fragment != null) return null
        val path = uri.path?.trimEnd('/')?.lowercase() ?: return null
        val name = when (path) {
            "/licenses/by/2.0" -> "CC BY 2.0"
            "/licenses/by-sa/2.0" -> "CC BY-SA 2.0"
            "/licenses/by/3.0" -> "CC BY 3.0"
            "/licenses/by-sa/3.0" -> "CC BY-SA 3.0"
            "/licenses/by/4.0" -> "CC BY 4.0"
            "/licenses/by-sa/4.0" -> "CC BY-SA 4.0"
            "/publicdomain/zero/1.0" -> "CC0 1.0"
            else -> return null
        }
        return Licence(name, "https://creativecommons.org$path/")
    }

    private fun encode(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun text(html: String) = Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString().replace(Regex("\\s+"), " ").trim()

    private fun open(raw: String): Pair<HttpsURLConnection, String> {
        val conn = URL(raw).openConnection() as HttpsURLConnection
        conn.instanceFollowRedirects = false
        conn.connectTimeout = 15_000; conn.readTimeout = 15_000
        conn.setRequestProperty("User-Agent", "AnimalSounds/${BuildConfig.VERSION_NAME} (https://github.com/universalrp2003/RP-Android-Apps)")
        return conn to (conn.getHeaderField("Location") ?: "")
    }

    private fun getBytes(raw: String, expected: Set<String>): ByteArray {
        var url = URL(raw)
        for (redirect in 0..3) {
            if (!allowed(url)) throw IOException("Untrusted host")
            val (conn, location) = open(url.toString())
            try {
                val status = conn.responseCode
                if (status in setOf(301, 302, 303, 307, 308)) {
                    url = URL(url, location.ifBlank { throw IOException("Missing redirect") }); continue
                }
                val type = conn.contentType?.substringBefore(';')?.trim()?.lowercase()
                if (status != 200 || conn.contentLengthLong > MAX_BYTES || type !in expected) throw IOException("Unexpected response")
                val out = java.io.ByteArrayOutputStream()
                conn.inputStream.use { input ->
                    val chunk = ByteArray(8192)
                    while (true) {
                        if (Thread.currentThread().isInterrupted) throw InterruptedException()
                        val n = input.read(chunk); if (n < 0) break
                        if (out.size() + n > MAX_BYTES) throw IOException("Response too large")
                        out.write(chunk, 0, n)
                    }
                }
                return out.toByteArray()
            } finally { conn.disconnect() }
        }
        throw IOException("Too many redirects")
    }

    private fun json(url: String) = JSONObject(getBytes(url, setOf("application/json")).toString(Charsets.UTF_8))

    /** Downloads the audio to [dest]; returns the validated MIME type. Deletes partial files itself. */
    private fun getToFile(raw: String, dest: File): String {
        var url = URL(raw)
        for (redirect in 0..3) {
            if (!allowed(url)) throw IOException("Untrusted host")
            val (conn, location) = open(url.toString())
            try {
                val status = conn.responseCode
                if (status in setOf(301, 302, 303, 307, 308)) {
                    url = URL(url, location.ifBlank { throw IOException("Missing redirect") }); continue
                }
                val type = conn.contentType?.substringBefore(';')?.trim()?.lowercase()
                if (status != 200 || conn.contentLengthLong > MAX_BYTES || !validMime(type)) throw IOException("Unexpected response")
                dest.outputStream().use { output ->
                    conn.inputStream.use { input ->
                        val chunk = ByteArray(8192)
                        var total = 0
                        while (true) {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException()
                            val n = input.read(chunk); if (n < 0) break
                            total += n
                            if (total > MAX_BYTES) throw IOException("Response too large")
                            output.write(chunk, 0, n)
                        }
                    }
                }
                return type!!
            } catch (e: Exception) {
                dest.delete()
                throw e
            } finally { conn.disconnect() }
        }
        throw IOException("Too many redirects")
    }

    fun load(context: Context, scientific: String): Result {
        val name = scientific.trim()
        if (!ReferencePhoto.validScientific(name)) throw IOException("No species name")
        // Same ambiguity guard as reference photos: a disambiguation article is not a species.
        val wiki = json("https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&redirects=1&prop=pageprops&ppprop=disambiguation&titles=" + encode(name))
        val page = wiki.getJSONObject("query").getJSONArray("pages").getJSONObject(0)
        if (page.optJSONObject("pageprops")?.has("disambiguation") == true) throw IOException("Ambiguous name")
        // Licence-verified Commons audio search; candidates are checked in relevance order and
        // the first one passing every metadata gate is downloaded. A failed download moves on.
        val search = json(
            "https://commons.wikimedia.org/w/api.php?action=query&format=json&formatversion=2" +
                "&generator=search&gsrsearch=" + encode("\"$name\" filetype:audio") +
                "&gsrnamespace=6&gsrlimit=5&prop=imageinfo&iiprop=url%7Cmime%7Csize%7Cextmetadata"
        )
        val pages = search.optJSONObject("query")?.optJSONArray("pages") ?: throw IOException("No reference audio")
        val safeName = name.replace(Regex("[^A-Za-z0-9]"), "_").take(40)
        var lastFailure: Exception? = null
        for (idx in 0 until pages.length()) {
            val candidate = pages.getJSONObject(idx)
            val info = candidate.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            val mime = info.optString("mime")
            val size = info.optLong("size", Long.MAX_VALUE)
            if (!validMime(mime) || size > MAX_BYTES) continue
            val meta = info.optJSONObject("extmetadata") ?: continue
            fun metaText(key: String) = meta.optJSONObject(key)?.optString("value").orEmpty()
            val approvedLicence = licence(metaText("LicenseUrl")) ?: continue
            if (text(metaText("Restrictions")).isNotBlank()) continue
            val artist = text(metaText("Artist")).ifBlank { text(metaText("Credit")) }
            val title = text(candidate.optString("title"))
            val credit = info.optString("descriptionurl")
            val creditUrl = runCatching { URL(credit) }.getOrNull() ?: continue
            if (artist.isBlank() || artist.length > 250 || title.isBlank() || title.length > 300 ||
                creditUrl.host.lowercase() != "commons.wikimedia.org" || !allowed(creditUrl)
            ) continue
            val fileUrl = info.optString("url")
            val dest = File(context.cacheDir, "reference-call-$safeName-${System.currentTimeMillis()}.${extensionFor(mime)}")
            try {
                val actualMime = getToFile(fileUrl, dest)
                return Result(dest, title, artist, approvedLicence.name, approvedLicence.url, credit, actualMime)
            } catch (e: Exception) {
                lastFailure = e
                dest.delete()
            }
        }
        throw lastFailure ?: IOException("No usable reference audio")
    }
}
