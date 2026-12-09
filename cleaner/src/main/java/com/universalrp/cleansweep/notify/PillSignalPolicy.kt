package com.universalrp.cleansweep.notify

import com.universalrp.cleansweep.data.SimSignalPolicy
import com.universalrp.cleansweep.data.WifiLink

/**
 * Per-slot measured dBm, never a copy of the default-data SIM or Android's four bars.
 *
 * 2.95 — the owner asked for a compact pill: no `S1`/`S2` slot labels and no `≈` marker, just the
 * coloured percentages in physical-slot order (`46% 76%`). The slot order is unchanged, and the
 * "this is an estimate" explanation now lives in the Guide and the pill settings text, not in the
 * few pixels of the floating pill itself.
 *
 * 3.14 — the owner asked for Wi-Fi to be measured "like same as mobile signal %, calculations from
 * dBm". While Wi-Fi is the link that is actually carrying the phone's traffic the pill shows the
 * Wi-Fi reading with a small `W` in front of it instead of the SIM percentages. The letter is not
 * decoration: without it `72%` in the pill would be indistinguishable from a SIM reading on the
 * same phone, and the whole point of the SIM number is that it is a *measured* SIM reading. On
 * mobile data (or with no Wi-Fi link) the SIM labels appear exactly as before. A Wi-Fi link with no
 * usable dBm reading hides the Wi-Fi label rather than borrowing a SIM number.
 */
object PillSignalPolicy {
    enum class Mode { FIRST, BOTH, OFF }
    data class Sample(val slot: Int, val dbm: Int?, val kind: String?)
    data class Label(val text: String, val tone: Int)
    fun mode(saved: String?): Mode = Mode.values().firstOrNull { it.name == saved } ?: Mode.FIRST

    /**
     * The labels the pill draws: Wi-Fi first (if it is the live link), then the SIM percentages.
     *
     * [wifi] is the phone's current Wi-Fi link; when `null`, or when it is not connected, the SIM
     * labels are returned unchanged.
     *
     * The Wi-Fi reading used to carry a `W ` letter ("W 100% 46%"). The owner asked for it gone in
     * December 2026: a few pixels of pill should show numbers, and the two radios are already told
     * apart by position (Wi-Fi first) and by colour (both use [SimSignalPolicy.tone], so a weak link
     * never looks like a strong one). Nothing else in the pill gained a letter as a result.
     */
    fun labels(samples: List<Sample>, mode: Mode, wifi: WifiLink? = null): List<Label> {
        if (mode == Mode.OFF) return emptyList()
        val wifiLabel = wifi?.percent?.let { Label("$it%", SimSignalPolicy.tone(it)) }
        return listOfNotNull(wifiLabel) + simLabels(samples, mode)
    }

    /**
     * Only the SIM percentages. Kept separate so a Wi-Fi reading can be added without ever being
     * mistaken for a SIM value that came out of [SimSignalPolicy].
     */
    fun simLabels(samples: List<Sample>, mode: Mode): List<Label> {
        if (mode == Mode.OFF) return emptyList()
        val slots = samples.filter { it.slot in 1..2 }.distinctBy { it.slot }.sortedBy { it.slot }
        // Select the physical slot first; an unknown first SIM must not silently become SIM2.
        val selected = if (mode == Mode.BOTH) (1..2).map { slot ->
            slots.firstOrNull { it.slot == slot } ?: Sample(slot, null, null)
        } else listOf(slots.firstOrNull() ?: Sample(1, null, null))
        return selected.mapNotNull {
            val percent = SimSignalPolicy.percent(it.dbm, it.kind) ?: return@mapNotNull null
            Label("$percent%", SimSignalPolicy.tone(percent))
        }
    }
}
