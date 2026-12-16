package com.universalrp.smartfiles

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.universalrp.smartfiles.core.Kinds
import com.universalrp.smartfiles.core.Names
import java.io.File

/** Hands a file to another app for viewing, sharing or installing, with read access to that one file only. */
object Opening {
    private const val APK_TYPE = "application/vnd.android.package-archive"
    /** Android's page with the hotspot switch. Most phones have it; where it is missing, the page of the networks opens. */
    private const val HOTSPOT_PAGE = "android.settings.TETHER_SETTINGS"

    /**
     * Opens Android's settings where the person switches the hotspot on. The app cannot switch it
     * on by itself, and holds no permission for it: the person does it there.
     */
    fun hotspotSettings(context: Context): Boolean {
        for (action in listOf(HOTSPOT_PAGE, Settings.ACTION_WIRELESS_SETTINGS)) {
            try {
                context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (e: RuntimeException) {
                // This device has no such page, or keeps it to itself; the next one is tried.
            }
        }
        return false
    }

    /** What an app file says about itself. Read from the file; nothing is installed or run. */
    class ApkInfo(val label: String, val version: String, val packageName: String, val installed: String?, val newer: Boolean)

    @Suppress("DEPRECATION")
    fun apkInfo(context: Context, file: File): ApkInfo? {
        return try {
            val manager = context.packageManager
            val info = manager.getPackageArchiveInfo(file.path, 0) ?: return null
            val app = info.applicationInfo
            val label = if (app == null) info.packageName else {
                // The name is inside the file itself; without these two lines Android looks for an installed app.
                app.sourceDir = file.path
                app.publicSourceDir = file.path
                app.loadLabel(manager).toString()
            }
            val installed = try { manager.getPackageInfo(info.packageName, 0) }
                catch (_: android.content.pm.PackageManager.NameNotFoundException) { null }
            val newer = installed != null && androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info) >
                androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(installed)
            ApkInfo(label, info.versionName ?: "", info.packageName, installed?.versionName, newer)
        } catch (e: Exception) { null }
    }

    /**
     * Hands an app file to another app that takes app files. What that app does with it is its
     * own matter: some offer to install it, some only show what is inside (CX File Explorer did
     * so on the owner's phone, 15 December 2026). This app cannot start Android's installer itself: since Android 8 the installer
     * answers only an app that holds REQUEST_INSTALL_PACKAGES, and this app does not hold it
     * (Play Protect blocked version 0.4, which did). Android's installer is therefore left out
     * of the list: choosing it would do nothing. False when no other app takes the file.
     */
    fun handOver(context: Context, file: File): Boolean {
        val uri = uri(context, file) ?: return false
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, APK_TYPE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        view.clipData = ClipData.newRawUri(null, uri)
        return try {
            val takers = context.packageManager.queryIntentActivities(view, 0).mapNotNull { it.activityInfo }
            val installers = takers.filter { Kinds.isInstaller(it.packageName) }
            if (takers.size == installers.size) return false
            val chooser = Intent.createChooser(view, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (installers.isNotEmpty()) {
                chooser.putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, installers.map { ComponentName(it.packageName, it.name) }.toTypedArray())
            }
            context.startActivity(chooser)
            true
        } catch (e: ActivityNotFoundException) { false } catch (e: RuntimeException) { false }
    }

    /** A content address of the file for another app, or null when the file lies where none can be given. */
    fun address(context: Context, file: File): Uri? = uri(context, file)

    fun mime(name: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(Names.extension(name)) ?: "application/octet-stream"

    private fun uri(context: Context, file: File): Uri? = try {
        FileProvider.getUriForFile(context, context.packageName + ".files", file)
    } catch (e: IllegalArgumentException) { null }

    /** [choose] always shows the list of apps, also when one of them is set as the usual one. */
    fun open(context: Context, file: File, choose: Boolean = false): Boolean {
        val uri = uri(context, file) ?: return false
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime(file.name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        view.clipData = ClipData.newRawUri(null, uri)
        val intent = if (choose) Intent.createChooser(view, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) else view
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) { false } catch (e: SecurityException) { false }
    }

    /** Hands a few words (the address of the Wi-Fi transfer) to a message app the user chooses. */
    fun shareText(context: Context, text: String): Boolean {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        // No look-up of the apps first: Android hides most of them from such a question, and the
        // chooser itself says so when the device has none.
        return try {
            context.startActivity(Intent.createChooser(send, null))
            true
        } catch (e: ActivityNotFoundException) { false } catch (e: RuntimeException) { false }
    }

    fun share(context: Context, files: List<File>): Boolean {
        val uris = ArrayList(files.filter { it.isFile }.mapNotNull { uri(context, it) })
        if (uris.isEmpty()) return false
        val types = files.map { mime(it.name) }.distinct()
        val type = if (types.size == 1) types[0] else "*/*"
        val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        intent.type = type
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val clip = ClipData.newRawUri(null, uris[0])
        for (i in 1 until uris.size) clip.addItem(ClipData.Item(uris[i]))
        intent.clipData = clip
        return try {
            context.startActivity(Intent.createChooser(intent, null))
            true
        } catch (e: ActivityNotFoundException) { false }
    }
}
