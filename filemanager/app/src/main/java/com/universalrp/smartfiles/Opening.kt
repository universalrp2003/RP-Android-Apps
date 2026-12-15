package com.universalrp.smartfiles

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.universalrp.smartfiles.core.Names
import java.io.File

/** Hands a file to another app for viewing or sharing, with read access to that one file only. */
object Opening {
    fun mime(name: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(Names.extension(name)) ?: "application/octet-stream"

    private fun uri(context: Context, file: File): Uri? = try {
        FileProvider.getUriForFile(context, context.packageName + ".files", file)
    } catch (e: IllegalArgumentException) { null }

    fun open(context: Context, file: File): Boolean {
        val uri = uri(context, file) ?: return false
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime(file.name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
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
