package com.universalrp.tamilanstore

import java.net.URI
import org.json.JSONObject

data class StoreApp(val id: String, val name: String, val tamilName: String, val packageName: String,
    val version: String, val url: String, val size: Long, val sha256: String, val releaseUrl: String,
    /** Optional live-feed metadata (absent in older feeds/snapshots): a short slug such as "daily",
     *  "tamil", "privacy", "audio" or "seniors"; "" means uncategorised and shows only under All. */
    val category: String = "",
    /** True only when the app works fully without internet; drives the "100% Offline · Zero Ads" badge. */
    val offlineOnly: Boolean = false,
    /** Short release-note lines in each language; "" when the feed carries none. */
    val whatsNewEn: String = "", val whatsNewTa: String = "")

object Catalog {
    const val SIGNER = "7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d"
    // Matches tools/prepare_release_signing.py and the immutable replacement releases.
    // Never accept the retired certificate as an alternative for new archives.
    // Secret Message has its own long-standing release key, not the legacy batch key.
    fun signerFor(packageName: String): String = if (packageName == "com.rpideas.secretmessage")
        "58e370e417cf6f33234689acd5bf379474f5a8c55f79181d9e892a321bc04f08" else SIGNER
    const val WEBSITE = "https://universalrp2003.github.io/RP-Android-Apps/"
    /** Apps bundled in this build's offline fallback (26 with Site Ledger). Display/about only:
     *  neither the bundled parse nor the live feed is capped at this number any more. */
    const val BUNDLED_APPS = 26
    /** Sanity ceiling for any parsed catalog: far above the real list, far below abuse. A live
     *  feed may legitimately list MORE apps than this build bundles (a newly released app joins
     *  the Store without a Store update); every entry is still validated field by field. */
    const val MAX_APPS = 500
    /**
     * Display-only minimum Android API per app id, mirroring each module's Gradle minSdk (every
     * suite module is 26 except Phone to Phone and Vocal Remover, both 29). The card shows it so
     * a visitor can see compatibility before downloading; installation never trusts this map —
     * verify() reads minSdkVersion from the downloaded APK itself and blocks with TransferFailure.SDK.
     */
    fun minSdkFor(id: String): Int = if (id in setOf("phonetophone", "vocalremover")) 29 else 26
    /** Marketing name for a minSdk API level, the same values the website's install help states. */
    fun androidVersion(api: Int): String = when (api) {
        26 -> "8.0"; 27 -> "8.1"; 28 -> "9"; 29 -> "10"; 30 -> "11"; 31 -> "12"; 32 -> "12L"
        33 -> "13"; 34 -> "14"; 35 -> "15"; 36 -> "16"; else -> api.toString()
    }
    /** Bundled and snapshot catalogs: any sane count (the bundled asset ships [BUNDLED_APPS]). */
    fun parse(text: String): List<StoreApp> {
        val count = JSONObject(text).getJSONArray("apps").length()
        require(count in 1..MAX_APPS) { "catalog entry count out of range" }
        return parse(text, count)
    }
    /** The catalog's own "updated" day, so the About screen can never quote a date the list does not carry. */
    fun updated(text: String): String {
        val day = JSONObject(text).getString("updated")
        require(Regex("""\d{4}-\d{2}-\d{2}""").matches(day)) { "catalog updated must be an ISO day" }
        return day
    }
    /** The bundled day in the two forms the About screen shows, so a stale literal can never come back. */
    data class CatalogDay(val en: String, val ta: String)
    fun catalogDay(iso: String): CatalogDay {
        require(Regex("""\d{4}-\d{2}-\d{2}""").matches(iso)) { "catalog updated must be an ISO day" }
        val (y, m, d) = iso.split('-').map { it.toInt() }
        require(m in 1..12 && d in 1..31) { "catalog updated must be a real day" }
        val en = listOf("January","February","March","April","May","June","July","August","September","October","November","December")[m - 1]
        val ta = listOf("ஜனவரி","பிப்ரவரி","மார்ச்","ஏப்ரல்","மே","ஜூன்","ஜூலை","ஆகஸ்ட்","செப்டம்பர்","அக்டோபர்","நவம்பர்","டிசம்பர்")[m - 1]
        return CatalogDay("$d $en $y", "$d $ta $y")
    }
    /**
     * A live feed may be shorter than this build's snapshot for a while after an app is added: the
     * website is regenerated from public releases on its own deployment, and a phone that refreshes
     * in that window must keep working on what it already has instead of calling the feed invalid.
     * It may also be LONGER: a newly released app joins the live list without a Store update, and
     * [LiveCatalog.validate] adopts it after the same field-by-field validation applied here.
     */
    fun parseLive(text: String): List<StoreApp> = parse(text)
    /** Used for the frozen legacy endpoints, which keep serving their original twelve entries. */
    fun parse(text: String, expected: Int): List<StoreApp> {
        val root = JSONObject(text)
        require(root.getInt("schema") == 1)
        val entries = root.getJSONArray("apps")
        require(entries.length() == expected)
        val apps = (0 until entries.length()).map { i ->
            val a = entries.getJSONObject(i)
            StoreApp(a.getString("id"), a.getString("name"), a.getString("tamilName"),
                a.getString("packageName"), a.getString("version"), a.getString("url"),
                a.getLong("size"), a.getString("sha256"), a.getString("releaseUrl"),
                // Optional metadata from Store 0.33: older feeds and saved download snapshots lack
                // these keys and parse as uncategorised/online/unknown. Present-but-mistyped values
                // throw here and reject the whole entry, exactly like the identity fields.
                category = if (a.has("category")) a.getString("category") else "",
                offlineOnly = if (a.has("offlineOnly")) a.getBoolean("offlineOnly") else false,
                whatsNewEn = if (a.has("whatsNewEn")) a.getString("whatsNewEn") else "",
                whatsNewTa = if (a.has("whatsNewTa")) a.getString("whatsNewTa") else "").also {
                require(it.category.isEmpty() || it.category.matches(Regex("[a-z][a-z0-9-]{0,23}")))
                require(it.whatsNewEn.length <= 400 && it.whatsNewTa.length <= 400)
                val uri = URI(it.url)
                require(uri.scheme == "https" && uri.host == "github.com" && uri.port == -1 && uri.rawUserInfo == null && uri.rawQuery == null && uri.fragment == null)
                require(uri.path.startsWith("/universalrp2003/RP-Android-Apps/releases/download/") && uri.path.endsWith(".apk"))
                require(it.sha256.matches(Regex("[a-f0-9]{64}")))
                require(it.size in 1..(if (it.id == "speechengine") 270_000_000L else 200_000_000L))
                require(it.packageName.matches(Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+")))
                require(it.id.matches(Regex("[a-z][a-z0-9]*")))
                require(it.version.matches(Regex("[0-9]+(?:\\.[0-9]+){1,3}")))
                val release = URI(it.releaseUrl)
                require(release.scheme == "https" && release.host == "github.com" && release.port == -1 && release.rawUserInfo == null && release.rawQuery == null && release.rawFragment == null)
                require(release.path.matches(Regex("/universalrp2003/RP-Android-Apps/releases/tag/[a-z0-9-]+-v[0-9]+(?:\\.[0-9]+){1,3}")))
                val releaseTag = release.path.substringAfterLast('/')
                require(releaseTag.endsWith("-v${it.version}"))
                require(uri.path.substringAfter("/releases/download/").substringBefore('/') == releaseTag)
            }
        }
        require(apps.map { it.id }.distinct().size == expected && apps.map { it.packageName }.distinct().size == expected)
        return apps
    }
    fun allowedDownloadHost(host: String) = host == "github.com" || host == "release-assets.githubusercontent.com" || host == "objects.githubusercontent.com"
}
