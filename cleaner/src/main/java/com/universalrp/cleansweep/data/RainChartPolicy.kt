package com.universalrp.cleansweep.data

import com.universalrp.weather.WeatherNowcastSnapshot

/** Presentation only: no resampling, no impact on alert input. */
object RainChartPolicy {
    // Fixed display scale; category labels are approximate, not official warnings.
    const val LIGHT_MAX = 2.5
    const val MODERATE_MAX = 7.5
    const val AXIS_MAX = 10.0
    /**
     * Ladder of allowed axis tops, smallest first. Round values only, so the number printed next to the
     * plot is one the owner can divide mentally; 2.5 and 7.5 are repeated from the category thresholds on
     * purpose so a window whose peak is exactly "medium" tops out at the medium line.
     */
    val AXIS_STEPS = listOf(0.5, 1.0, 2.5, 5.0, 7.5, AXIS_MAX)

    /**
     * Top of the value axis for this window.
     *
     * Chosen by the owner on 10 December 2026 ("only the graph and widget need to refined" -> auto-scale):
     * with a fixed 10 mm/h axis, a 0.4 mm/h drizzle window plotted at 4% of the frame height and looked
     * like a flat line, which is the same visual answer as "no rain" - and the app has already been told
     * to stop drawing that. Scaling to the window's peak shows the variation that is actually there.
     *
     * Three limits keep it honest, and they are why this is a policy function and not an inline max():
     * the axis never exceeds [AXIS_MAX] (so heavy rain is still visibly heavy and still gets the cap
     * warning), an all-zero or unreadable window keeps the full axis rather than collapsing to nothing,
     * and both renderers print [axisLabel] so a reader can never mistake a zoomed 0.5 mm/h axis for a
     * 10 mm/h one. The category thresholds stay where they are: 2.5 and 7.5 are properties of the
     * forecast product, not of the axis.
     */
    fun axisMax(chart: Chart): Double {
        val peak = chart.points.map { it.rate }.filter { it.isFinite() }.maxOrNull() ?: return AXIS_MAX
        if (peak <= 0.0) return AXIS_MAX
        return AXIS_STEPS.firstOrNull { peak <= it } ?: AXIS_MAX
    }

    /** Plain-language axis top: "10", "2.5", "0.5" - never "10.0" on a phone widget. */
    fun axisLabel(axisTop: Double): String =
        if (axisTop == axisTop.toLong().toDouble()) axisTop.toLong().toString() else axisTop.toString()

    fun heightFraction(rate: Double, axisTop: Double): Double =
        if (rate.isFinite() && axisTop > 0.0) (rate / axisTop).coerceIn(0.0, 1.0) else 0.0

    fun clipped(rate: Double, axisTop: Double): Boolean =
        rate.isFinite() && rate > axisTop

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
