package com.rpideas.secretmessage.wifitest

import java.io.File
import java.io.IOException

/** A missing key may be created only when there is definitely no existing queue data. */
internal object AttachmentQueueKeyPolicy {
    fun hasQueueData(root: File): Boolean {
        if (!root.exists()) return false
        if (!root.isDirectory) throw IOException("Invalid attachment queue directory")
        val entries = root.listFiles() ?: throw IOException("Cannot inspect attachment queue directory")
        return entries.any { entry ->
            if (!entry.isDirectory) true
            else (entry.listFiles() ?: throw IOException("Cannot inspect attachment queue store")).isNotEmpty()
        }
    }
}
