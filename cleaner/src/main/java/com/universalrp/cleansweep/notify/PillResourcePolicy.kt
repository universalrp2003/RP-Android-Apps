package com.universalrp.cleansweep.notify

/** Pure calculations; null is an unavailable reading, not 0% usage. */
object PillResourcePolicy {
    data class CpuCounters(val total: Long, val idle: Long)

    fun parseCpu(line: String): CpuCounters? {
        val fields = line.trim().split(Regex("\\s+"))
        if (fields.firstOrNull() != "cpu" || fields.size < 5) return null
        // Linux /proc/stat includes guest time in user/nice already; avoid double counting.
        val values = fields.drop(1).take(8).map { it.toLongOrNull() ?: return null }
        if (values.any { it < 0 }) return null
        return try {
            val total = values.fold(0L) { acc, v -> Math.addExact(acc, v) }
            val idle = Math.addExact(values[3], values.getOrElse(4) { 0L })
            CpuCounters(total, idle)
        } catch (_: ArithmeticException) { null }
    }

    fun cpuPercent(previous: CpuCounters?, current: CpuCounters?): Int? {
        if (previous == null || current == null) return null
        val total = current.total - previous.total
        val idle = current.idle - previous.idle
        if (total <= 0 || idle < 0 || idle > total) return null
        return (((total - idle).toDouble() / total) * 100).toInt().coerceIn(0, 100)
    }

    fun ramPercent(total: Long, available: Long): Int? =
        if (total <= 0 || available < 0 || available > total) null
        else (((total - available).toDouble() / total) * 100).toInt().coerceIn(0, 100)

    /** Each lit segment represents an occupied 25% band; 0% has none. */
    fun segments(percent: Int?): Int? = percent?.takeIf { it in 0..100 }?.let { (it + 24) / 25 }
}
