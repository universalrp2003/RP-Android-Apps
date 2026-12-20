package com.universalrp.tvguard.memory

import android.app.ActivityManager
import android.content.Context
import com.universalrp.tvguard.hardware.HardwareAuditor
import java.util.concurrent.TimeUnit

data class TrimResult(
    val memoryBeforeMb: Long,
    val memoryAfterMb: Long,
    val freedMb: Long,
    val droppedKernelCaches: Boolean
)

internal fun availableMemoryChangeMb(beforeMb: Long, afterMb: Long): Long = afterMb - beforeMb

object MemoryTrimmer {

    fun trim(context: Context): TrimResult {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val infoBefore = ActivityManager.MemoryInfo()
        am.getMemoryInfo(infoBefore)
        val beforeAvailMb = infoBefore.availMem / (1024 * 1024)

        // 1. Kill background processes of installed apps
        val pm = context.packageManager
        val runningApps = am.runningAppProcesses ?: emptyList()
        for (process in runningApps) {
            for (pkg in process.pkgList) {
                if (pkg != context.packageName && !pkg.startsWith("com.android.") && !pkg.startsWith("android")) {
                    try {
                        am.killBackgroundProcesses(pkg)
                    } catch (_: Throwable) {}
                }
            }
        }

        // 2. Trigger JVM Garbage Collection
        System.gc()

        // 3. If root is available, drop kernel page caches, dentries and inodes
        var droppedCaches = false
        val root = HardwareAuditor.auditRoot()
        if (root.canExecuteRoot) {
            var proc: Process? = null
            try {
                proc = Runtime.getRuntime().exec(arrayOf("su", "-c", "sync && echo 3 > /proc/sys/vm/drop_caches"))
                droppedCaches = proc.waitFor(5, TimeUnit.SECONDS) && proc.exitValue() == 0
            } catch (interrupted: InterruptedException) {
                throw interrupted
            } catch (_: Exception) {
                // Report that caches were not dropped.
            } finally {
                proc?.destroyForcibly()
            }
        }

        val infoAfter = ActivityManager.MemoryInfo()
        am.getMemoryInfo(infoAfter)
        val afterAvailMb = infoAfter.availMem / (1024 * 1024)
        // This is a snapshot difference, not proof the boost freed memory. It may be negative.
        val freed = availableMemoryChangeMb(beforeAvailMb, afterAvailMb)

        return TrimResult(
            memoryBeforeMb = beforeAvailMb,
            memoryAfterMb = afterAvailMb,
            freedMb = freed,
            droppedKernelCaches = droppedCaches
        )
    }
}
