package com.universalrp.smartfiles

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.universalrp.smartfiles.core.Names
import java.io.File

/**
 * Hands a file to another app for viewing or sharing, or to Android's installer, with read
 * access to that one file only.
 */
object Opening {
    private const val APK_TYPE = "application/vnd.android.package-archive"

    /** What an app file says about itself. Read from the file; nothing is installed or run. */
    class ApkInfo(val label: String, val version: String, val packageName: String)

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
            ApkInfo(label, info.versionName ?: "", info.packageName)
        } catch (e: Exception) { null }
    }

    /** True when the person has allowed this app, on Android's own page, as a source of app files. */
    fun mayInstall(context: Context): Boolean = try { context.packageManager.canRequestPackageInstalls() } catch (e: SecurityException) { false }

    /** Android's page where the person allows or forbids this app as a source of app files. */
    fun installSettings(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null))

    /**
     * Opens Android's own installer with this app file. The installer shows the app and asks the
     * person; this app cannot install anything by itself and never does so unasked.
     */
    fun install(context: Context, file: File): Boolean {
        val uri = uri(context, file) ?: return false
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, APK_TYPE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) { false } catch (e: SecurityException) { false }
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
