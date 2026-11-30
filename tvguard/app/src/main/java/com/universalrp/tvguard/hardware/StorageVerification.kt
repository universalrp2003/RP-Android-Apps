package com.universalrp.tvguard.hardware

import android.app.usage.StorageStatsManager
import android.content.Context
import android.os.storage.StorageManager
import java.util.UUID

/** Android-reported free bytes for the built-in private volume backing internal shared storage.
 * This is not a physical capacity verification. Never choose the largest removable volume or
 * scale a filesystem figure by a candidate disk size. OEM Settings may use different accounting.
 */
object StorageTruth {
    data class Volume(val availableBytes: Long, val totalBytes: Long) {
        val percentFree: Int get() = ((availableBytes.toDouble() / totalBytes) * 100).toInt().coerceIn(0, 100)
    }

    internal fun readInternal(read: (UUID) -> Pair<Long, Long>): Volume? = try {
        val (available, total) = read(StorageManager.UUID_DEFAULT)
        if (total > 0 && available in 0..total) Volume(available, total) else null
    } catch (_: Exception) {
        null
    }

    fun internalAvailable(context: Context): Volume? {
        val stats = context.getSystemService(StorageStatsManager::class.java) ?: return null
        return readInternal { uuid -> stats.getFreeBytes(uuid) to stats.getTotalBytes(uuid) }
    }
}

object StorageVerification {
    /** A warning, not proof: the candidate disk may be removable or not back /data. */
    fun isSizeMismatch(candidateBytes: Long?, dataBytes: Long): Boolean {
        if (candidateBytes == null || candidateBytes <= 0 || dataBytes <= candidateBytes) return false
        return dataBytes - candidateBytes > candidateBytes / 10
    }
}
