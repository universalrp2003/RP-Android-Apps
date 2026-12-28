package com.universalrp.tamilanstore

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfUpdateCheckTest {
    private fun release(
        tag: String,
        draft: Boolean = false,
        prerelease: Boolean = false,
        assetName: String = "Tamilan-Store-v${tag.removePrefix("tamilan-store-v")}.apk"
    ) = JSONObject()
        .put("tag_name", tag)
        .put("draft", draft)
        .put("prerelease", prerelease)
        .put("assets", JSONArray().put(JSONObject().put("name", assetName)))

    @Test fun findsStoreReleaseWhenItAppearsOnLaterApiPage() {
        val firstPage = JSONArray().put(release("unrelated-v9.0"))
        val secondPage = JSONArray()
            .put(release("tamilan-store-v0.5"))
            .put(release("tamilan-store-v0.10"))
            .put(release("tamilan-store-v0.99", draft = true))

        val candidates = with(SelfUpdateCheck) {
            firstPage.parseStoreCandidates() + secondPage.parseStoreCandidates()
        }
        assertEquals("0.10", SelfUpdateCheck.newest(candidates)?.first)
        assertEquals(
            "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamilan-store-v0.10",
            SelfUpdateCheck.newest(candidates)?.second
        )
    }

    @Test fun excludesDraftPrereleaseAndMissingExpectedApk() {
        val page = JSONArray()
            .put(release("tamilan-store-v9.0", draft = true))
            .put(release("tamilan-store-v8.0", prerelease = true))
            .put(release("tamilan-store-v7.0", assetName = "Tamilan-Store-v6.9.apk"))
            .put(release("tamilan-store-v6.0"))

        val candidates = with(SelfUpdateCheck) { page.parseStoreCandidates() }
        assertEquals(listOf("6.0"), candidates.map { it.first })
    }

    @Test fun versionOrderingIsNumericAndIgnoresOverflowingTags() {
        val candidates = listOf(
            "1.9" to "older",
            "1.10" to "newer",
            "1.999999999999999999999999" to "overflow"
        )
        assertEquals("1.10", SelfUpdateCheck.newest(candidates)?.first)
        assertNull(SelfUpdateCheck.newest(emptyList()))
    }

    @Test fun releaseLookupHasBoundedPagination() {
        assertEquals(100, SelfUpdateCheck.PAGE_SIZE)
        assertTrue(SelfUpdateCheck.MAX_RELEASE_PAGES in 1..10)
    }
    private fun latestJson(
        version: String = "0.33",
        apkUrl: String = "https://github.com/universalrp2003/RP-Android-Apps/releases/download/tamilan-store-v$version/Tamilan-Store-v$version.apk",
        size: Long = 3_000_000,
        sha256: String = "a".repeat(64),
        releaseUrl: String = "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamilan-store-v$version"
    ) = JSONObject().put("version", version).put("apkUrl", apkUrl).put("size", size)
        .put("sha256", sha256).put("releaseUrl", releaseUrl)
        .put("whatsNewEn", "Smaller Store.").put("whatsNewTa", "சிறிய அங்காடி.").toString()

    @Test fun staticLatestJsonParsesWhenEveryPinMatches() {
        val release = checkNotNull(SelfUpdateCheck.parseLatestJson(latestJson()))
        assertEquals("0.33", release.version)
        assertTrue(release.downloadable)
        assertEquals(3_000_000L, release.size)
        assertEquals("Smaller Store.", release.whatsNewEn)
    }

    @Test fun staticLatestJsonRefusesAnythingOffPin() {
        for (bad in listOf(
            latestJson(apkUrl = "https://evil.example/Tamilan-Store-v0.33.apk"),
            latestJson(apkUrl = "http://github.com/universalrp2003/RP-Android-Apps/releases/download/tamilan-store-v0.33/Tamilan-Store-v0.33.apk"),
            latestJson(apkUrl = "https://github.com/universalrp2003/RP-Android-Apps/releases/download/tamilan-store-v0.32/Tamilan-Store-v0.33.apk"),
            latestJson(releaseUrl = "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamilan-store-v0.32"),
            latestJson(sha256 = "A".repeat(64)),
            latestJson(sha256 = "a".repeat(63)),
            latestJson(size = 0),
            latestJson(size = 200_000_001),
            latestJson(version = "0.33-rc1"),
            "{not json"
        )) {
            assertNull(SelfUpdateCheck.parseLatestJson(bad))
        }
    }

    @Test fun stableReleaseSupersedesItsRcButNotItselfOrANewerInstall() {
        assertTrue(SelfUpdateCheck.isNewerRelease("0.9-rc1", "0.9"))
        assertTrue(SelfUpdateCheck.isNewerRelease("0.9.0-rc2", "0.9"))
        assertTrue(SelfUpdateCheck.isNewerRelease("0.8", "0.9"))
        assertFalse(SelfUpdateCheck.isNewerRelease("0.9", "0.9"))
        assertFalse(SelfUpdateCheck.isNewerRelease("0.10-rc1", "0.9"))
        for (invalid in listOf("", "broken", "0.9-surprise", "0.99999999999999999999999")) {
            assertFalse(SelfUpdateCheck.isNewerRelease(invalid, "0.9"))
        }
        assertFalse(SelfUpdateCheck.isNewerRelease("0.8", "0.9-rc1"))
    }

}
