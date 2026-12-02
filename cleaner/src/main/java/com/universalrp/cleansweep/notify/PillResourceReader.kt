package com.universalrp.cleansweep.notify

import android.app.ActivityManager
import android.content.Context
import com.universalrp.cleansweep.data.CpuReader

/** The same clock and memory readings used by Phone health; no additional privileges. */
object PillResourceReader {
    data class Reading(val cpu: Int?, val ram: Int?)

    /** N means Android has no validated internet, not that a failed probe proves offline. */
    fun validatedInternet(context: Context): Boolean? = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            ?: return null
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return null
        capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrNull()

    fun read(context: Context): Reading {
        val cpu = runCatching {
            PillResourcePolicy.cpuFrequencyPercent(CpuReader.currentFrequencyMhz(), CpuReader.maxFrequencyMhz())
        }.getOrNull()
        val ram = runCatching {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val memory = ActivityManager.MemoryInfo()
            manager.getMemoryInfo(memory)
            PillResourcePolicy.ramPercent(memory.totalMem, memory.availMem)
        }.getOrNull()
        return Reading(cpu, ram)
    }
}
