package com.universalrp.cleansweep.notify

/** Pure calculations; null is an unavailable reading, not 0% usage. */
object PillResourcePolicy {
    /** Fastest currently reported clock divided by the fastest reported maximum,
     * matching Phone health. This is frequency, not CPU load or utilisation. */
    fun cpuFrequencyPercent(currentMhz: Long?, maxMhz: Long?): Int? {
        if (currentMhz == null || maxMhz == null || currentMhz <= 0 || maxMhz <= 0 || currentMhz > maxMhz) return null
        return ((currentMhz.toDouble() / maxMhz) * 100).toInt()
    }

    fun ramPercent(total: Long, available: Long): Int? =
        if (total <= 0 || available < 0 || available > total) null
        else (((total - available).toDouble() / total) * 100).toInt().coerceIn(0, 100)

    /** Each lit segment represents an occupied 25% band; 0% has none. */
    fun segments(percent: Int?): Int? = percent?.takeIf { it in 0..100 }?.let { (it + 24) / 25 }

    /** Fraction of each 25% band filled, with no artificial animation or guessed readings. */
    fun segmentFill(percent: Int?, index: Int): Float? {
        if (percent == null || percent !in 0..100 || index !in 0..3) return null
        return ((percent - index * 25) / 25f).coerceIn(0f, 1f)
    }
}
