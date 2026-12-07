package com.rpideas.secretmessage.wifitest

import android.content.ContentUris
import android.os.Build
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneDownloadsNativeTest {
    @Test fun completedCopyRecoversAfterCrashAndNeverRecreatesDeletedCopy() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = app.contentResolver
        assertFalse("Android 10+ must not request legacy storage permission", PhoneDownloads.needsPermission(app))
        val bytes = "A completed PDF example".toByteArray()
        val id = IdentityStore.randomHex(16)
        val offer = AttachmentSignalCodec.Frame.Offer(id, "example.pdf", "application/octet-stream", bytes.size.toLong(),
            MessageDigest.getInstance("SHA-256").digest(bytes), false)
        val name = PhoneDownloads.publicName(offer)
        val marker = File(File(app.noBackupFilesDir, "phone-public-downloads-v1"), id)
        fun rows(): List<Pair<android.net.Uri, Int>> {
            val rows = mutableListOf<Pair<android.net.Uri, Int>>()
            @Suppress("DEPRECATION") val uri = MediaStore.setIncludePending(MediaStore.Downloads.EXTERNAL_CONTENT_URI)
            resolver.query(uri, arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.IS_PENDING),
                "${MediaStore.Downloads.DISPLAY_NAME}=? AND ${MediaStore.Downloads.RELATIVE_PATH}=?",
                arrayOf(name, "Download/Phone to Phone/"), null)!!.use { c ->
                while (c.moveToNext()) rows.add(ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0)) to c.getInt(1))
            }
            return rows
        }
        try {
            PhoneDownloads.export(app, offer) { bytes.inputStream() }
            assertEquals(1, rows().size)
            val first = rows().single()
            assertEquals(0, first.second)
            assertArrayEquals(bytes, resolver.openInputStream(first.first)!!.use { it.readBytes() })
            assertTrue(marker.delete()) // interruption between public commit and private marker
            PhoneDownloads.export(app, offer) { error("existing file should be reused") }
            assertEquals(1, rows().size)
            assertTrue(marker.isFile)
            resolver.delete(first.first, null, null)
            PhoneDownloads.export(app, offer) { error("user-deleted file must not be restored") }
            assertTrue(rows().isEmpty())
        } finally { rows().forEach { resolver.delete(it.first, null, null) }; marker.delete() }
    }

    @Test fun androidNineRefusesWithoutStoragePermission() {
        assumeTrue(Build.VERSION.SDK_INT <= 28)
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val bytes = "legacy complete".toByteArray()
        val offer = AttachmentSignalCodec.Frame.Offer(IdentityStore.randomHex(16), "legacy.txt", "text/plain", bytes.size.toLong(),
            MessageDigest.getInstance("SHA-256").digest(bytes), false)
        assertTrue(PhoneDownloads.needsPermission(app))
        assertTrue(runCatching { PhoneDownloads.export(app, offer) { bytes.inputStream() } }.isFailure)
    }

    @Test fun androidNineCommitsACompleteFileWithStoragePermission() {
        assumeTrue(Build.VERSION.SDK_INT <= 28)
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val bytes = "legacy complete".toByteArray()
        val id = IdentityStore.randomHex(16)
        val offer = AttachmentSignalCodec.Frame.Offer(id, "legacy.txt", "text/plain", bytes.size.toLong(),
            MessageDigest.getInstance("SHA-256").digest(bytes), false)
        val marker = File(File(app.noBackupFilesDir, "phone-public-downloads-v1"), id)
        @Suppress("DEPRECATION") val directory = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "Phone to Phone")
        val target = File(directory, PhoneDownloads.publicName(offer))
        try {
            assertFalse(PhoneDownloads.needsPermission(app))
            try { PhoneDownloads.export(app, offer) { bytes.inputStream() } }
            catch (failure: Exception) {
                val identity = Runtime.getRuntime().exec("id").inputStream.bufferedReader().use { it.readText() }.trim()
                val publicRoot = directory.parentFile
                val detail = "uid=${android.os.Process.myUid()} id=$identity package=${app.packageName} " +
                    "dir=${publicRoot.absolutePath} exists=${publicRoot.exists()} writable=${publicRoot.canWrite()} " +
                    "readPermission=${androidx.core.content.ContextCompat.checkSelfPermission(app, android.Manifest.permission.READ_EXTERNAL_STORAGE)}"
                throw IllegalStateException(detail, failure)
            }
            assertArrayEquals(bytes, target.readBytes())
            assertTrue(marker.delete())
            PhoneDownloads.export(app, offer) { error("previous complete file should be reused") }
            assertTrue(marker.isFile)
        } finally { target.delete(); marker.delete() }
    }

    @Test fun failedVerificationDoesNotExposeIncompleteDownload() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val id = IdentityStore.randomHex(16)
        val offer = AttachmentSignalCodec.Frame.Offer(id, "bad.pdf", "application/pdf", 8,
            MessageDigest.getInstance("SHA-256").digest("expected".toByteArray()), false)
        val name = PhoneDownloads.publicName(offer)
        val marker = File(File(app.noBackupFilesDir, "phone-public-downloads-v1"), id)
        try {
            assertTrue(runCatching { PhoneDownloads.export(app, offer) { "incorrect".toByteArray().inputStream() } }.isFailure)
            assertFalse(marker.exists())
            @Suppress("DEPRECATION") val uri = MediaStore.setIncludePending(MediaStore.Downloads.EXTERNAL_CONTENT_URI)
            app.contentResolver.query(uri, arrayOf(MediaStore.Downloads._ID),
                "${MediaStore.Downloads.DISPLAY_NAME}=? AND ${MediaStore.Downloads.RELATIVE_PATH}=?",
                arrayOf(name, "Download/Phone to Phone/"), null)!!.use { assertEquals(0, it.count) }
        } finally { marker.delete() }
    }
}
