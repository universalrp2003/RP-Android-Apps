package com.universalrp.tamilanstore

import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class LiveCatalogTest {
    private fun raw() = File("src/main/assets/catalog.json").readText()
    private fun changed(edit: (JSONObject) -> Unit): String {
        val root = JSONObject(raw()); edit(root.getJSONArray("apps").getJSONObject(0)); return root.toString()
    }
    @Test fun acceptsUnchangedSnapshot() {
        assertEquals(Catalog.BUNDLED_APPS, LiveCatalog.validate(raw(), Catalog.parse(raw())).size)
    }
    /** A feed regenerated before this build shipped still lists 13 apps; it must not be rejected. */
    @Test fun acceptsShorterFeedAndKeepsTheAppsThisBuildShips() {
        val root = JSONObject(raw())
        val apps = root.getJSONArray("apps")
        val kept = (0 until apps.length()).filter { apps.getJSONObject(it).getString("id") != "appdisabler" }
        val shortList = org.json.JSONArray()
        kept.forEach { shortList.put(apps.getJSONObject(it)) }
        root.put("apps", shortList)
        val merged = LiveCatalog.validate(root.toString(), Catalog.parse(raw()))
        assertEquals(Catalog.BUNDLED_APPS, merged.size)
        assertTrue(merged.any { it.id == "appdisabler" })
    }
    @Test fun notificationCatalogUsesNewerValidatedFeedAndFallsBackOnFailure() {
        val bundled = Catalog.parse(raw())
        val root = JSONObject(raw())
        val apps = root.getJSONArray("apps")
        val phone = (0 until apps.length()).map { apps.getJSONObject(it) }
            .single { it.getString("id") == "phonetophone" }
        val oldVersion = phone.getString("version")
        phone.put("version", "9.9.9")
        phone.put("url", phone.getString("url").replace("v$oldVersion", "v9.9.9"))
        phone.put("releaseUrl", phone.getString("releaseUrl").replace("v$oldVersion", "v9.9.9"))
        phone.put("sha256", "b".repeat(64))
        val live = LiveCatalog.forUpdateCheck(bundled) { root.toString() }
        val changed = live.single { it.id == "phonetophone" }
        assertEquals("9.9.9", changed.version)
        assertEquals(AppStatus.UPDATE_AVAILABLE, InstalledStatus.resolve(InstalledApp(oldVersion, true), changed.version))
        assertEquals(bundled, LiveCatalog.forUpdateCheck(bundled) { throw java.io.IOException("offline") })
        assertEquals(bundled, LiveCatalog.forUpdateCheck(bundled) { "not a catalog" })
        assertThrows(java.util.concurrent.CancellationException::class.java) {
            LiveCatalog.forUpdateCheck(bundled) { throw java.util.concurrent.CancellationException() }
        }
    }

    /** Store 0.33: a brand-new verified app in the feed is adopted without a Store update, but
     *  adoption never widens the rules — a malformed entry is still refused outright. */
    @Test fun adoptsNewVerifiedAppFromFeedAndRefusesMalformedOnes() {
        val baseline = Catalog.parse(raw())
        fun feedWith(extra: JSONObject): String {
            val root = JSONObject(raw())
            root.getJSONArray("apps").put(extra)
            return root.toString()
        }
        val good = JSONObject().put("id", "brandnewapp").put("name", "Brand New").put("tamilName", "புதியது")
            .put("packageName", "com.universalrp.brandnewapp").put("version", "1.0")
            .put("url", "https://github.com/universalrp2003/RP-Android-Apps/releases/download/brand-new-v1.0/Brand-New-v1.0.apk")
            .put("size", 1).put("sha256", "a".repeat(64))
            .put("releaseUrl", "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/brand-new-v1.0")
            .put("category", "daily").put("offlineOnly", true)
        val merged = LiveCatalog.validate(feedWith(good), baseline)
        assertEquals(baseline.size + 1, merged.size)
        assertEquals("brandnewapp", merged.last().id)
        assertEquals(baseline.map { it.id }, merged.dropLast(1).map { it.id })
        assertEquals("daily", merged.last().category)
        // A foreign download host on the new entry refuses the whole feed, exactly as before.
        val evil = JSONObject(good.toString()).put("url", "https://evil.example/Brand-New-v1.0.apk")
        try { LiveCatalog.validate(feedWith(evil), baseline); fail("malformed new app accepted") }
        catch (_: IllegalArgumentException) { }
        // A new id can never smuggle a package change for a known app.
        val renamed = JSONObject(good.toString()).put("id", "smsguard")
        try { LiveCatalog.validate(feedWith(renamed), baseline); fail("package change smuggled as a new app") }
        catch (_: IllegalArgumentException) { }
    }
    @Test fun rejectsIdentityRollbackAndSameVersionMutation() {
        val baseline = Catalog.parse(raw())
        for (bad in listOf(
            changed { it.put("packageName", "com.attacker.app") },
            changed { it.put("version", "0.1") },
            changed { it.put("sha256", "a".repeat(64)) },
            changed { it.put("url", it.getString("url").replace("github.com", "user@github.com")) }
        )) {
            try { LiveCatalog.validate(bad, baseline); fail("invalid feed accepted") }
            catch (_: IllegalArgumentException) { }
        }
    }
}
