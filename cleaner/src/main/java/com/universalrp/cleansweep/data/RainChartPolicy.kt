package com.universalrp.cleansweep.data

import com.universalrp.weather.WeatherNowcastSnapshot

/** Presentation only: no resampling, no impact on alert input. */
object RainChartPolicy {
    // Fixed display scale; category labels are approximate, not official warnings.
    const val LIGHT_MAX = 2.5
    const val MODERATE_MAX = 7.5
    const val AXIS_MAX = 10.0
    fun heightFraction(rate: Double): Double = if (rate.isFinite()) (rate / AXIS_MAX).coerceIn(0.0, 1.0) else 0.0
    fun clipped(rate: Double): Boolean = rate.isFinite() && rate > AXIS_MAX

    /**
     * True when every sample in the window reports no rain, which is the signal to draw no chart at all.
     *
     * The owner asked for this in December 2026: a window of `0.00 mm/h` samples rendered a framed
     * empty plot with a flat dotted baseline, which reads as either "broken" or "a forecast of nothing
     * at exactly zero" — and the app's own note says `0.0` means the model showed no rain in that
     * sample, not a zero chance. So the plot is dropped and one plain sentence replaces it.
     *
     * Two rules keep this honest, and they are the reason it is a function instead of an inline check:
     * an empty window is **not** dry (there is no data, which is a different thing to say), and only a
     * sample that literally reports `0.0` counts — a `NaN` or an impossible negative stays "unknown",
     * never "dry". `chart()` filters non-finite and negative rates out already, so this is the belt
     * for a caller that builds a `Chart` by hand.
     */
    fun allDry(chart: Chart): Boolean =
        chart.points.isNotEmpty() && chart.points.all { it.rate == 0.0 }
    val ranges = listOf(1, 3, 6)
    fun range(hours: Int) = hours.takeIf { it in ranges } ?: 6
    data class Point(val atMs: Long, val rate: Double)
    data class Chart(val startMs: Long, val endMs: Long, val points: List<Point>)
    fun chart(snapshot: WeatherNowcastSnapshot, nowMs: Long, hours: Int = 6): Chart? {
        val age = nowMs - snapshot.fetchedAtMs
        if (snapshot.fetchedAtMs <= 0 || age !in 0..SimpleWeatherPolicy.FRESH_MS) return null
        val end = nowMs + range(hours) * 60 * 60_000L
        val points = (snapshot.timeline + snapshot.outlookTimeline).asSequence()
            .filter { it.minutesAhead in 0..360 && it.precipMmPerHour.isFinite() && it.precipMmPerHour in 0.0..1000.0 }
            .map { Point(snapshot.fetchedAtMs + it.minutesAhead * 60_000L, it.precipMmPerHour) }
            .filter { it.atMs in nowMs..end }.sortedBy { it.atMs }.distinctBy { it.atMs }.toList()
        if (points.isEmpty()) return null
        return Chart(nowMs, end, points)
    }
}
