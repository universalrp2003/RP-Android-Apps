package com.universalrp.tvguard

import android.system.Os
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.universalrp.tvguard.care.DownloadsPreview
import com.universalrp.tvguard.ui.ApkScanner
import com.universalrp.tvguard.ui.recentApps
import com.universalrp.tvguard.launcher.LaunchableApp
import java.io.File
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Uses only synthetic files in the test app's private cache, never the TV's Downloads. */
@RunWith(AndroidJUnit4::class)
class DownloadsPreviewTest {
    private lateinit var base: File
    private lateinit var folder: File
    @Before fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        base = File(context.cacheDir, "safe-download-preview-test").apply { deleteRecursively(); mkdirs() }
        folder = File(base, "downloads").apply { mkdirs() }
    }
    @After fun cleanup() { base.deleteRecursively() }

    @Test fun listsOnlyDirectRegularFilesAndRequiresExplicitDeletion() {
        val keep = File(folder, "keep.apk").apply { writeText("keep") }
        val target = File(base, "outside.txt").apply { writeText("outside") }
        val nested = File(folder, "nested").apply { mkdirs() }
        File(nested, "hidden.txt").writeText("nested")
        Os.symlink(target.path, File(folder, "link.txt").path)
        val result = DownloadsPreview.list(folder)
        assertEquals(listOf("keep.apk"), result.files.map { it.name })
        assertTrue(keep.exists()); assertTrue(target.exists())
        assertTrue(DownloadsPreview.delete(folder, result.files.single()))
        assertFalse(keep.exists()); assertTrue(target.exists()); assertTrue(nested.exists())
    }

    @Test fun apkScanIsBoundedToRealAccessibleFiles() {
        val nested = File(folder, "nested").apply { mkdirs() }
        val apk = File(nested, "test.APK").apply { writeText("synthetic") }
        File(nested, "other.txt").writeText("not an APK")
        val outside = File(base, "outside.apk").apply { writeText("outside") }
        Os.symlink(outside.path, File(folder, "link.apk").path)
        File(folder, "Android/data").mkdirs()
        val scan = ApkScanner.scan(folder)
        assertEquals(listOf(apk.canonicalPath), scan.files.map { it.canonicalPath })
        assertTrue(scan.incomplete)
        assertTrue(ApkScanner.validFile(folder, apk))
        assertFalse(ApkScanner.validFile(folder, outside))
        assertFalse(ApkScanner.validFile(folder, File(folder, "link.apk")))
    }

    @Test fun recentHistoryUsesOnlyKnownUnexpiredLauncherRecords() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("launcher_recent_history", Context.MODE_PRIVATE)
        val original = prefs.all.toMap()
        try {
            val now = System.currentTimeMillis()
            prefs.edit().clear().putLong("test.recent.first", now - 1000)
                .putLong("test.recent.second", now - 500)
                .putLong("test.recent.old", now - 8L * 24 * 60 * 60 * 1000)
                .putLong("test.recent.unknown", now).commit()
            val apps = listOf("test.recent.first", "test.recent.second", "test.recent.old")
                .map { LaunchableApp(it, it, null, false) }
            assertEquals(listOf("test.recent.second", "test.recent.first"), recentApps(context, apps).first.map { it.packageName })
        } finally {
            val edit = prefs.edit().clear()
            original.forEach { (key, value) -> if (value is Long) edit.putLong(key, value) }
            edit.commit()
        }
    }

    @Test fun rejectsChangedOrReplacedFileAndPathsOutsideFolder() {
        val first = File(folder, "first.txt").apply { writeText("initial") }
        val selected = DownloadsPreview.list(folder).files.single()
        first.writeText("changed and longer")
        assertFalse(DownloadsPreview.delete(folder, selected)); assertTrue(first.exists())
        val outside = File(base, "outside.txt").apply { writeText("outside") }
        first.delete(); Os.symlink(outside.path, first.path)
        assertFalse(DownloadsPreview.delete(folder, selected)); assertTrue(outside.exists())
        assertFalse(DownloadsPreview.delete(folder, selected.copy(path = outside.path, name = outside.name)))
    }
}
