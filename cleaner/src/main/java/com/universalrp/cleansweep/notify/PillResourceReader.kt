package com.universalrp.cleansweep.notify

import android.app.ActivityManager
import android.content.Context
import android.os.SystemClock
import java.io.File

/** System-wide CPU where Android allows it. Never substitute this app's CPU as device CPU. */
object PillResourceReader {
    data class Reading(val cpu: Int?, val ram: Int?)
    private var previous: PillResourcePolicy.CpuCounters? = null
    private var sampledAt = 0L
    private var cachedCpu: Int? = null

    /** N means Android has no validated internet, not that a failed probe proves offline. */
    fun validatedInternet(context: Context): Boolean? = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            ?: return null
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return null
        capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrNull()

    @Synchronized fun read(context: Context): Reading {
        val now = SystemClock.elapsedRealtime()
        if (sampledAt == 0L || now - sampledAt >= 1_000L || now < sampledAt) {
            val current = runCatching {
                File("/proc/stat").bufferedReader().use { it.readLine() }
                    ?.let(PillResourcePolicy::parseCpu)
            }.getOrNull()
            cachedCpu = PillResourcePolicy.cpuPercent(previous, current)
            previous = current
            sampledAt = now
        }
        val ram = runCatching {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val memory = ActivityManager.MemoryInfo()
            manager.getMemoryInfo(memory)
            PillResourcePolicy.ramPercent(memory.totalMem, memory.availMem)
        }.getOrNull()
        return Reading(cachedCpu, ram)
    }
}
