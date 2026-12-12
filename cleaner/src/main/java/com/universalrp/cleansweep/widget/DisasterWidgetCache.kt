package com.universalrp.cleansweep.widget

import android.content.Context
import com.universalrp.cleansweep.data.*
import com.universalrp.weather.WeatherForecastClient
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

/** Last verified home-region reports from existing news checks. No fetcher or spoken/notification ledger. */
object DisasterWidgetCache {
    const val PREFS = "disaster_widget_292"

    /**
     * What [display] returns when the check finished cleanly and found nothing in range: no storm section
     * at all, so the widget shows rain only. Named because it is a decision with a requirement behind it
     * (owner, 10 December 2026) and the python gates pin this identifier, not a sentence.
     */
    internal const val RAIN_ONLY = ""
    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, 0)
    private fun scope(c: Context): String? = WeatherAlertStore.savedPlace(c)?.let { "${it.latitude}|${it.longitude}|${it.name}" }
    fun save(c: Context, events: List<NewsDisasterPolicy.Event>, origin: NewsDisasterPolicy.Origin, now: Long, complete: Boolean = true, manual: Boolean = false) {
        val home = WeatherAlertStore.savedPlace(c) ?: return
        // The widget refers to saved home, never a distant moving GPS place used by a news bulletin.
        if (WeatherForecastClient.haversineKm(home.latitude, home.longitude, origin.lat, origin.lon) > 1.2) {
            prefs(c).edit().clear().apply(); CleanSweepWidget.refresh(c); return
        }
        val savedScope = "${home.latitude}|${home.longitude}|${home.name}"
        val rows = JSONArray()
        events.filter { NewsDisasterPolicy.fresh(it, now) && it.distanceKm.isFinite() &&
            it.distanceKm in 0.0..(when (it.type) { "TC" -> 2000.0; "FL" -> 500.0; "EQ" -> 300.0; else -> -1.0 }) &&
            (it.type != "TC" || it.positionAt != null) }.take(3).forEach { e ->
            val bulletin = e.official
            if (bulletin != null && (!bulletin.fresh(now) || !bulletin.matches(e) ||
                    bulletin.observedAt != e.positionAt || bulletin.authority !in setOf("IMD", "JTWC"))) return@forEach
            val wind = bulletin?.windHigh ?: e.windKmh?.takeIf { it.isFinite() && it in 1.0..350.0 }?.roundToInt()
            rows.put(JSONObject().put("type", e.type).put("name", NamedWeatherPlace.clean(e.name).take(80))
                .put("km", e.distanceKm.roundToInt().coerceAtLeast(0))
                .put("at", e.positionAt ?: e.updated).put("updated", e.updated)
                .put("source", e.official?.authority ?: if (e.type == "TC") "GDACS/JTWC" else "GDACS")
                .put("wind", wind ?: JSONObject.NULL)
                .put("low", bulletin?.windLow)
                .put("direction", bulletin?.direction?.takeIf { (bulletin.movementKmh ?: 0) in 1..150 }))
        }
        prefs(c).edit().putString("scope", savedScope).putString("rows", rows.toString()).putLong("checked", now)
            .putBoolean("complete", complete && (events.isEmpty() || rows.length() > 0)).putBoolean("manual", manual).putBoolean("failed", false).apply()
        CleanSweepWidget.refresh(c)
    }
    fun failed(c: Context) {
        prefs(c).edit().putBoolean("failed", true).apply()
        CleanSweepWidget.refresh(c)
    }
    /**
     * The storm line under the rain block: what the widget is allowed to claim about disaster reports.
     *
     * A check that could not be made always says so - no home set, fetch failed, news off, scope moved,
     * stale, or only some feeds answered. That is the surviving half of the December 2026 rule "never
     * render silence as a result": a broken check must never look like a safe one.
     *
     * What changed on 10 December 2026 is the clean case. The owner asked that the widget show the
     * cyclone/quake rows "only when something threatens the saved place", so a check that COMPLETED and
     * found nothing in range returns [RAIN_ONLY] and the section is not drawn - rain only. Silence there
     * is an answer about threats, not about whether the check ran, and the rain block's own
     * "Checked <time>" line still tells him the check happened.
     */
    fun display(c: Context, tamil: Boolean, now: Long): String {
        fun words(en: String, ta: String) = if (tamil) ta else en
        val p = prefs(c)
        val report = text(c, tamil, now)
        if (report != null) return (if (p.getBoolean("failed", false))
            words("Refresh failed · cached report\n", "புதுப்பித்தல் தோல்வி · சேமித்த அறிக்கை\n") else "") + report
        if (scope(c) == null) return words("Set home in app for disaster reports", "பேரிடர் அறிக்கைக்கு ஆப்பில் வீட்டை அமைக்கவும்")
        if (p.getBoolean("failed", false)) return words("Reports unavailable · tap Refresh to retry", "அறிக்கைகள் கிடைக்கவில்லை · மீண்டும் புதுப்பிக்கவும்")
        if (!NewsDisasterUpdates.enabled(c) && !p.getBoolean("manual", false))
            return words("Disaster news off · Refresh for manual reports", "பேரிடர் செய்திகள் அணைப்பு · அறிக்கைக்கு புதுப்பி")
        if (p.getString("scope", null) != scope(c)) return words("Reports not checked · tap Refresh", "அறிக்கைகள் சரிபார்க்கப்படவில்லை · புதுப்பி")
        val age = now - p.getLong("checked", 0)
        if (age !in 0..3_600_000L) return words("Reports need refresh · tap Refresh", "அறிக்கைகளைப் புதுப்பிக்கவும் · புதுப்பி")
        if (!p.getBoolean("complete", false)) return words("Some reports unavailable · tap Refresh", "சில அறிக்கைகள் கிடைக்கவில்லை · புதுப்பி")
        // Nonempty data that could not be rendered (expired or malformed) is not an empty check.
        if (p.getString("rows", null) != "[]") return words("Reports need refresh · tap Refresh", "அறிக்கைகளைப் புதுப்பிக்கவும் · புதுப்பி")
        // Completed check, nothing in range: rain only, per the owner. Every unclean state
        // above still returns words, which is where the "silence is not safety" duty lives.
        return RAIN_ONLY
    }
    fun text(c: Context, tamil: Boolean, now: Long): String? {
        if ((!NewsDisasterUpdates.enabled(c) && !prefs(c).getBoolean("manual", false)) || prefs(c).getString("scope", null) != scope(c)) return null
        return runCatching {
            val raw = prefs(c).getString("rows", "[]")!!; require(raw.length <= 6000)
            val rows = JSONArray(raw); require(rows.length() <= 3)
            (0 until rows.length()).mapNotNull { i ->
                val r = rows.getJSONObject(i); val type = r.getString("type")
                require(type in setOf("TC", "FL", "EQ"))
                val at = r.getLong("at"); val updated = r.getLong("updated")
                val maxAge = (if (type == "EQ") 24 else 18) * 3_600_000L
                if (now - at !in 0..maxAge || now - updated !in 0..maxAge) return@mapNotNull null
                val kind = when(type) { "TC" -> if(tamil) "புயல்" else "Cyclone"; "FL" -> if(tamil) "வெள்ளம்" else "Flood"; else -> if(tamil) "நிலநடுக்கம்" else "Earthquake" }
                val source = r.getString("source").takeIf { it in setOf("IMD","JTWC","GDACS","GDACS/JTWC") } ?: return@mapNotNull null
                val wind = r.optInt("wind", -1).takeIf { type == "TC" && it in 1..350 }?.let { high ->
                    val low = r.optInt("low", high).takeIf { it in 1..high } ?: return@let ""
                    val speed = if (low == high) "$high" else "$low–$high"
                    if (tamil) " · புயல் காற்று $speed km/h" else " · storm wind $speed km/h"
                }.orEmpty()
                val movement = if (type == "TC" && source in setOf("IMD", "JTWC")) {
                    OfficialCyclonePolicy.directionLabel(r.optString("direction"), tamil)?.let {
                        if (tamil) " · நகரும் திசை: $it" else " · moving $it"
                    }.orEmpty()
                } else ""
                // Distance from the saved home to the report reference/observed point, as the app screen shows it.
                val km = r.optInt("km", -1).takeIf { it in 0..2000 }?.let { " · $it km" }.orEmpty()
                val stamp = java.time.format.DateTimeFormatter.ofPattern("d MMM h:mm a",
                    if (tamil) java.util.Locale.forLanguageTag("ta-IN") else java.util.Locale.ENGLISH).withZone(java.time.ZoneId.systemDefault())
                    .format(java.time.Instant.ofEpochMilli(at))
                "$kind ${NamedWeatherPlace.clean(r.getString("name")).take(80)}$km$wind$movement · $source · $stamp"
            }.takeIf { it.isNotEmpty() }?.joinToString("\n")
        }.getOrNull()
    }
}
