package com.universalrp.tamilanstore

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** One explicit user-started transfer. Android owns transport, never installation. */
internal class ManagedApkDownload(private val context: Context) {
    private val manager = checkNotNull(context.getSystemService(DownloadManager::class.java))
    private val prefs = context.getSharedPreferences("active_download_v1", Context.MODE_PRIVATE)
    data class Saved(val app: StoreApp, val id: Long, val fileName: String)
    data class Progress(val status: Int, val bytes: Long)

    fun restore(): Saved? = runCatching {
        val text = prefs.getString("catalog", null) ?: return null
        // The snapshot is whatever catalog the user was browsing when the download began, and the
        // live feed may legitimately carry a different number of entries than this build bundles
        // (Catalog.parseLive accepts 1..MAX_APPS). The old strict parse rejected exactly that, so a download
        // started from a shorter feed was never restored after a relaunch. The saved app must
        // still be inside the snapshot, and every entry is still validated field by field.
        val app = Catalog.parseLive(text).single { it.id == prefs.getString("app", null) }
        val name = prefs.getString("file", null) ?: return null
        require(name.matches(Regex("[a-f0-9-]+\\.transfer")))
        require(prefs.contains("id"))
        Saved(app, prefs.getLong("id", -1), name)
    }.getOrNull()

    fun begin(app: StoreApp, catalog: List<StoreApp>): Saved {
        require(app in catalog)
        val entries = JSONArray()
        catalog.forEach { a -> entries.put(JSONObject().put("id", a.id).put("name", a.name)
            .put("tamilName", a.tamilName).put("packageName", a.packageName).put("version", a.version)
            .put("url", a.url).put("size", a.size).put("sha256", a.sha256).put("releaseUrl", a.releaseUrl)
            .put("category", a.category).put("offlineOnly", a.offlineOnly)
            .put("whatsNewEn", a.whatsNewEn).put("whatsNewTa", a.whatsNewTa)) }
        val snapshot = JSONObject().put("schema", 1).put("apps", entries).toString()
        require(Catalog.parse(snapshot).contains(app))
        val destination = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: throw TransferVerificationException(TransferFailure.STORAGE)
        val active = prefs.getString("file", null)
        val cutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        destination.listFiles()?.forEach { file ->
            if (file.name != active && file.isFile && file.lastModified() in 1 until cutoff &&
                file.name.endsWith(".transfer") && runCatching {
                    UUID.fromString(file.name.removeSuffix(".transfer")).toString() + ".transfer" == file.name
                }.getOrDefault(false)) file.delete()
        }
        // DownloadManager's transfer and the verified private copy coexist until verification.
        val privateDir = context.filesDir
        val storage = checkNotNull(context.getSystemService(android.os.storage.StorageManager::class.java))
        val sameVolume = runCatching { storage.getUuidForPath(destination) == storage.getUuidForPath(privateDir) }.getOrDefault(true)
        val reserve = 16L * 1024 * 1024
        val required = app.size * (if (sameVolume) 2 else 1) + reserve
        verifyGate(destination.usableSpace >= required && privateDir.usableSpace >= required, TransferFailure.STORAGE)
        cancel()
        val name = UUID.randomUUID().toString() + ".transfer"
        val request = DownloadManager.Request(Uri.parse(app.url))
            .setTitle(app.name)
            .setDescription("Tamilan Store · user-requested download")
            .setMimeType("application/octet-stream")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setAllowedOverMetered(true)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, name)
        val id = manager.enqueue(request)
        if (!prefs.edit().putString("catalog", snapshot).putString("app", app.id)
                .putString("file", name).putLong("id", id).commit()) {
            manager.remove(id)
            error("Could not save download state")
        }
        return Saved(app, id, name)
    }

    fun progress(saved: Saved): Progress {
        manager.query(DownloadManager.Query().setFilterById(saved.id)).use { cursor ->
            check(cursor != null && cursor.moveToFirst()) { "System download no longer exists" }
            return Progress(cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)))
        }
    }

    fun file(saved: Saved): File = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        ?: error("Download storage unavailable"), saved.fileName)

    // Read the system-owned completed request through its provider descriptor, not a
    // second external-storage/FUSE path view. The caller still checks size/hash/signer.
    fun openCompleted(saved: Saved): java.io.InputStream =
        android.os.ParcelFileDescriptor.AutoCloseInputStream(manager.openDownloadedFile(saved.id))

    fun completed(saved: Saved) {
        // First persist recovery of the private verified copy, then discard untrusted transport.
        check(prefs.edit().putLong("id", -1).commit())
        manager.remove(saved.id)
        file(saved).delete()
    }

    fun cancel() {
        restore()?.let { saved ->
            if (saved.id >= 0) manager.remove(saved.id)
            file(saved).delete()
        }
        check(prefs.edit().clear().commit())
    }
}
