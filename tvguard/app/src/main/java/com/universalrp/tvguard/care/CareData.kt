package com.universalrp.tvguard.care

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.Settings
import com.universalrp.tvguard.hardware.StorageTruth
import com.universalrp.tvguard.hardware.ThermalReader
import com.universalrp.tvguard.diagnostics.ShizukuDiagnostics
import java.util.Locale

/** A snapshot of public platform reports, never a verified physical capacity. */
data class CareSnapshot(
    val model: String, val android: String, val sdk: Int,
    val ramAvailable: Long?, val ramTotal: Long?,
    val dataAvailable: Long?, val dataTotal: Long?, val allocatable: Long?,
    val temperature: String?, val network: String,
    val developer: Boolean?, val usb: Boolean?, val wireless: Boolean?, val shizuku: Boolean,
    val statsTotal: Long? = null, val sharedAvailable: Long? = null, val sharedTotal: Long? = null,
)

object CareData {
    fun snapshot(context: Context): CareSnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mem = ActivityManager.MemoryInfo()
        val ramOk = try { if (am == null) false else { am.getMemoryInfo(mem); mem.totalMem > 0 && mem.availMem in 0..mem.totalMem } } catch (_: Exception) { false }
        val data = try { StatFs(Environment.getDataDirectory().path) } catch (_: Exception) { null }
        val storage = StorageTruth.internalAvailable(context)
        @Suppress("DEPRECATION")
        val shared = try { StatFs(Environment.getExternalStorageDirectory().path) } catch (_: Exception) { null }
        fun flag(key: String): Boolean? = try {
            when (Settings.Global.getInt(context.contentResolver, key)) { 1 -> true; 0 -> false; else -> null }
        } catch (_: Exception) { null }
        val caps = try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.getNetworkCapabilities(cm.activeNetwork)
        } catch (_: Exception) { null }
        val net = when {
            caps == null -> "unavailable"
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) -> "Android reports internet validated"
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> "network connected; internet not validated"
            else -> "internet capability unavailable"
        }
        val temp = try { ThermalReader.read().celsius?.let { String.format(Locale.US, "%.1f °C", it) } } catch (_: Exception) { null }
        return CareSnapshot(
            Build.MODEL ?: "Unknown", Build.VERSION.RELEASE ?: "Unknown", Build.VERSION.SDK_INT,
            if (ramOk) mem.availMem else null, if (ramOk) mem.totalMem else null,
            data?.availableBytes, data?.totalBytes, storage?.availableBytes, temp, net,
            flag(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED), flag(Settings.Global.ADB_ENABLED),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) flag("adb_wifi_enabled") else null,
            try { ShizukuDiagnostics.ready() } catch (_: Exception) { false },
            storage?.totalBytes, shared?.availableBytes, shared?.totalBytes,
        )
    }

    fun size(bytes: Long?): String = if (bytes == null || bytes < 0) "Unavailable" else
        String.format(Locale.US, "%.2f GB / %.2f GiB", bytes / 1e9, bytes / 1073741824.0)

    fun flag(value: Boolean?): String = when (value) { true -> "On"; false -> "Off"; null -> "Unavailable / unknown" }

    /** Explicit allowlist. No serial, device IDs, addresses, package names or file paths. */
    fun report(s: CareSnapshot, appVersion: String): String = listOf(
        "Android TV Guard support report", "App version: $appVersion",
        "Android: ${s.android}, API ${s.sdk}", "RAM available: ${size(s.ramAvailable)}; total: ${size(s.ramTotal)}",
        "Data filesystem available: ${size(s.dataAvailable)}; total: ${size(s.dataTotal)}",
        "Android StorageStats internal free: ${size(s.allocatable)}; total: ${size(s.statsTotal)}",
        "Shared-storage filesystem available: ${size(s.sharedAvailable)}; total: ${size(s.sharedTotal)}",
        "Different Android APIs can use different accounting; a mismatch does not prove capacity.",
        "Temperature: ${s.temperature ?: "Unavailable"}",
        "Network: ${s.network}", "Developer options: ${flag(s.developer)}", "USB debugging: ${flag(s.usb)}",
        "Wireless debugging: ${flag(s.wireless)}", "Shizuku ready: ${if (s.shizuku) "Yes" else "No / unavailable"}",
        "These are OS reports, not physical-capacity verification. Network addresses and identifiers are excluded."
    ).joinToString("\n") + "\n"
}

data class CleanupFile(val uri: Uri, val name: String, val bytes: Long, val canDelete: Boolean)
data class CleanupResult(val files: List<CleanupFile>, val truncated: Boolean)

/** Only scans direct children of the user-selected document tree; never recurses or deletes in a scan. */
object CleanupPreview {
    private const val LIMIT = 500
    fun list(context: Context, tree: Uri): CleanupResult {
        val parent = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
        val cols = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_FLAGS)
        val files = mutableListOf<CleanupFile>()
        var seen = 0
        val cursor = context.contentResolver.query(children, cols, null, null, null) ?: return CleanupResult(emptyList(), false)
        cursor.use { c ->
            val id = c.getColumnIndexOrThrow(cols[0]); val name = c.getColumnIndexOrThrow(cols[1]); val mime = c.getColumnIndexOrThrow(cols[2])
            val size = c.getColumnIndexOrThrow(cols[3]); val flags = c.getColumnIndexOrThrow(cols[4])
            while (seen < LIMIT && c.moveToNext()) {
                seen++
                if (c.isNull(id) || c.getString(mime) == DocumentsContract.Document.MIME_TYPE_DIR) continue
                val uri = DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(id))
                files.add(CleanupFile(uri, if (c.isNull(name)) "Unnamed" else c.getString(name),
                    if (c.isNull(size)) -1 else c.getLong(size),
                    !c.isNull(flags) && (c.getInt(flags) and DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0))
            }
        }
        return CleanupResult(files.sortedByDescending { it.bytes }.take(50), seen >= LIMIT)
    }
    /** Called only after an individual file selection and explicit confirmation. */
    fun delete(context: Context, file: CleanupFile): Boolean = file.canDelete && DocumentsContract.deleteDocument(context.contentResolver, file.uri)
}
