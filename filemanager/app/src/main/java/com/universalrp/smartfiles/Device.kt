package com.universalrp.smartfiles

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.Settings
import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/** One storage the phone has mounted: its own storage, a memory card, or a USB drive. */
class Volume(val root: File, val description: String, val primary: Boolean, val removable: Boolean) {
    val total: Long get() = root.totalSpace
    val free: Long get() = root.usableSpace
}

object Device {
    fun volumes(context: Context): List<Volume> {
        val out = ArrayList<Volume>()
        if (Build.VERSION.SDK_INT >= 30) {
            val manager = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager
            for (v in manager.storageVolumes) {
                val state = v.state
                if (state != Environment.MEDIA_MOUNTED && state != Environment.MEDIA_MOUNTED_READ_ONLY) continue
                val dir = v.directory ?: continue
                out.add(Volume(dir, v.getDescription(context) ?: dir.name, v.isPrimary, v.isRemovable))
            }
        } else {
            // Android 8 to 10 do not tell the folder of a volume directly; the app's own folder
            // on each volume does: <volume>/Android/data/<package>/files.
            val dirs = context.getExternalFilesDirs(null)
            dirs.forEachIndexed { index, dir ->
                if (dir == null) return@forEachIndexed
                val cut = dir.path.indexOf("/Android/data/")
                if (cut <= 0) return@forEachIndexed
                val root = File(dir.path.substring(0, cut))
                val removable = try { Environment.isExternalStorageRemovable(dir) } catch (e: IllegalArgumentException) { index > 0 }
                out.add(Volume(root, root.name, index == 0, removable))
            }
        }
        if (out.none { it.primary }) {
            @Suppress("DEPRECATION")
            val root = Environment.getExternalStorageDirectory()
            if (out.none { it.root == root }) out.add(0, Volume(root, root.name, true, false))
        }
        return out.sortedByDescending { it.primary }
    }

    /** True when the app may read and change the files of the shared storage. */
    fun hasAccess(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    /** Android 11 and later: the system page where the person switches "all files access" on. */
    fun accessIntents(context: Context): List<Intent> = listOf(
        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + context.packageName)),
        Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)),
    )

    /**
     * The phone's address on the local network: Wi-Fi, its own hotspot, or a cable network.
     * Mobile-data and VPN interfaces are left out on purpose, so the transfer page is never
     * offered there. No permission is needed for this.
     */
    fun localAddress(): InetAddress? {
        val wanted = listOf("wlan", "swlan", "softap", "ap", "wifi", "eth")
        val found = ArrayList<Pair<Int, InetAddress>>()
        val interfaces = try { NetworkInterface.getNetworkInterfaces() } catch (e: Exception) { null } ?: return null
        for (ni in interfaces) {
            try {
                if (!ni.isUp || ni.isLoopback) continue
                val rank = wanted.indexOfFirst { ni.name.startsWith(it) }
                if (rank < 0) continue
                for (a in ni.inetAddresses) if (a is Inet4Address && a.isSiteLocalAddress) found.add(rank to a)
            } catch (e: Exception) {
            }
        }
        return found.minByOrNull { it.first }?.second
    }
}
