package com.universalrp.cleansweep.data

import com.universalrp.weather.WeatherNowcastSnapshot

/** Actual forecast samples only; shared by the screen and optional notification image. */
object RainChartPolicy {
    data class Point(val atMs: Long, val rate: Double)
    data class Chart(val startMs: Long, val endMs: Long, val points: List<Point>)
    fun chart(snapshot: WeatherNowcastSnapshot, nowMs: Long): Chart? {
        val age = nowMs - snapshot.fetchedAtMs
        if (snapshot.fetchedAtMs <= 0 || age !in 0..SimpleWeatherPolicy.FRESH_MS) return null
        val elapsed = ((age + 59_999L) / 60_000L).toInt()
        val points = snapshot.timeline.asSequence()
            .filter { it.minutesAhead in elapsed..120 && it.precipMmPerHour.isFinite() && it.precipMmPerHour in 0.0..1000.0 }
            .sortedBy { it.minutesAhead }.distinctBy { it.minutesAhead }
            .map { Point(snapshot.fetchedAtMs + it.minutesAhead * 60_000L, it.precipMmPerHour) }.toList()
        if (points.isEmpty()) return null
        // Stable 2-hour range, with no assumptions about missing or hourly samples.
        return Chart(nowMs, snapshot.fetchedAtMs + 120 * 60_000L, points)
    }
}
