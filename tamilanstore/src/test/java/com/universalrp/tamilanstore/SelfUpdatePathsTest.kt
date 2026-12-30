package com.universalrp.tamilanstore

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression guard for the 0.35 self-update fix: the verified self-update APK
 * lives in cacheDir/self-update, so apk_paths.xml must declare that cache
 * directory or FileProvider.getUriForFile throws before the installer opens.
 */
class SelfUpdatePathsTest {
    @Test fun apkPathsDeclareVerifiedAndSelfUpdateCacheDirs() {
        val candidates = listOf(
            File("src/main/res/xml/apk_paths.xml"),
            File("tamilanstore/src/main/res/xml/apk_paths.xml"),
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: throw AssertionError("apk_paths.xml not found from ${File("").absolutePath}")
        val xml = file.readText()
        assertTrue(xml.contains("<cache-path"))
        assertTrue("verified-apks/ must stay declared", xml.contains("path=\"verified-apks/\""))
        assertTrue("self-update/ must be declared for the self-update handoff", xml.contains("path=\"self-update/\""))
    }
}
