package com.universalrp.cleansweep.data

import android.content.Context
import org.json.JSONObject

/**
 * v3.23 — reads and caches the repository's daily price file.
 *
 * The producer is a GitHub Actions schedule that writes `daily-prices.json` to the orphan
 * `daily-prices` branch; the app only ever fetches the raw file over HTTPS through
 * [com.universalrp.cleansweep.net.BoundedHttp], which bounds the response size and the thread it runs
 * on and never forwards an Authorization header on a redirect.
 *
 * What the app knows afterwards stays local: the cached file body and a small per-item record of the
 * date and price it already spoke. No account, no device identifier and no location goes out — the
 * request is one static public URL, identical for every installation, so it reveals nothing about
 * the owner beyond the fact that Live Guard fetched something from GitHub.
 */
object DailyPricesRepo {

    /** Raw file on the orphan branch. Never a path in the site tree on `main`, so a data
     *  refresh never rebuilds GitHub Pages. */
    const val SOURCE_URL = "https://raw.githubusercontent.com/universalrp2003/RP-Android-Apps/daily-prices/daily-prices.json"

    private const val PREFS = "cleansweep_daily_prices"
    private const val KEY_BODY = "body_v1"
    private const val KEY_FETCHED_AT = "fetched_at_ms"
    private const val KEY_ANNOUNCED = "announced_v1"

    /** A day is plenty: the producer runs twice daily, and a manual "Refresh now" bypasses this. */
    private const val REFRESH_MS = 60 * 60 * 1000L

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    data class Snapshot(val items: List<DailyPricesPolicy.Item>, val fetchedAtMs: Long, val generatedAt: String, val stale: Boolean)

    /**
     * Parses one JSON document. Any damaged row is dropped on its own; the rest still loads.
     *
     * v3.24: the `items` array is read straight out of the document instead of being rebuilt through
     * a second `JSONArray(...)` constructor. That wrapper was a needless copy on every parse, and
     * which constructor it binds to is not stable: `org.json.JSONArray` is both a JSON type and a
     * `java.util.List`, so the same call resolves to a copy constructor on one implementation and to
     * the collection constructor on another, and a build that takes the wrong one ends up walking an
     * empty array over a file that parsed perfectly on the JVM. To an owner that is not a type
     * mismatch, it is "prices never load". Reading the array directly leaves nothing to resolve, and
     * a document with no `items` array returns early instead of looping over an empty stand-in.
     * `DailyPricesParseTest` runs the published payload through Android's own `org.json` so this
     * cannot regress silently again.
     */
    internal fun parse(raw: String?): List<DailyPricesPolicy.Item> = runCatching {
        val items = JSONObject(raw ?: "{}").optJSONArray("items") ?: return emptyList()
        (0 until items.length()).mapNotNull { index ->
            val row = items.optJSONObject(index) ?: return@mapNotNull null
            val key = text(row, "key").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            if (key !in DailyPricesPolicy.SPEAKABLE_KEYS) return@mapNotNull null
            DailyPricesPolicy.Item(
                key = key,
                unit = text(row, "unit"),
                price = number(row, "price"),
                prevPrice = number(row, "prev_price"),
                date = text(row, "date").takeIf { it.isNotBlank() },
                source = text(row, "source"),
            )
        }
    }.getOrDefault(emptyList())

    /**
     * A published string read as a string: never the four characters `null`. v3.24 — the producer
     * writes a real JSON null into `date`, `source` and `generated_at_utc` for every row it could not
     * read (a market holiday, a mandi that has not listed an item), and the platform's `optString`
     * turns that null into the *word* "null". A bullion row therefore arrived in the sheet dated
     * "null" instead of the em dash that means "no number today", which reads like a broken file
     * rather than an honest unknown. The same helper serves the document header for the same reason.
     */
    private fun text(row: JSONObject, field: String): String =
        if (row.isNull(field)) "" else row.optString(field).takeIf { it != "null" }.orEmpty()

    /** A published number, or null. A missing or non-numeric price is never read as zero. */
    private fun number(row: JSONObject, field: String): Double? =
        if (!row.has(field) || row.isNull(field)) null
        else row.optString(field).toDoubleOrNull() ?: row.optDouble(field).takeIf { it.isFinite() }

    private fun generatedAt(raw: String?): String = runCatching {
        text(JSONObject(raw ?: "{}"), "generated_at_utc")
    }.getOrDefault("")

    fun cached(c: Context): Snapshot {
        val p = prefs(c)
        val body = p.getString(KEY_BODY, null)
        return Snapshot(parse(body), p.getLong(KEY_FETCHED_AT, 0L), generatedAt(body),
            body.isNullOrBlank() || System.currentTimeMillis() - p.getLong(KEY_FETCHED_AT, 0L) > 2 * REFRESH_MS)
    }

    /**
     * Fetches when the cache is older than [REFRESH_MS] (or when forced) and returns the usable list.
     * A failure keeps the previous cache instead of clearing it: no prices is honest, wrong prices is
     * not.
     */
    suspend fun refresh(c: Context, force: Boolean = false): Snapshot {
        val app = c.applicationContext
        val p = prefs(app)
        val now = System.currentTimeMillis()
        if (!force && now - p.getLong(KEY_FETCHED_AT, 0L) < REFRESH_MS) return cached(app)
        val response = runCatching {
            com.universalrp.cleansweep.net.BoundedHttp.request(
                url = SOURCE_URL,
                timeoutMs = 12_000,
                maxBytes = 64 * 1024,
                headers = mapOf("Accept" to "application/json"),
            )
        }.getOrNull()
        if (response == null || response.code !in 200..299 || response.body.isBlank()) return cached(app)
        val items = parse(response.body)
        if (items.isEmpty()) return cached(app) // a truncated or reformatting response must not wipe the cache
        p.edit().putString(KEY_BODY, response.body).putLong(KEY_FETCHED_AT, now).apply()
        return cached(app)
    }

    // ------------------------------------------------------------------ once-per-day dedupe

    /** key -> (IST date, price that was spoken that day). */
    fun announced(c: Context): Map<String, Pair<String, Double>> = runCatching {
        val json = JSONObject(prefs(c).getString(KEY_ANNOUNCED, "{}") ?: "{}")
        json.keys().asSequence().mapNotNull { key ->
            val row = json.optJSONObject(key) ?: return@mapNotNull null
            val date = row.optString("announced_date").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val price = row.optDouble("announced_price").takeIf { it.isFinite() } ?: return@mapNotNull null
            key to (date to price)
        }.toMap()
    }.getOrDefault(emptyMap())

    /**
     * Records what was just spoken. A later same-day update that moves the price again is therefore
     * still eligible, while the identical second reading of the same number never repeats.
     */
    fun markAnnounced(c: Context, items: List<DailyPricesPolicy.Item>, nowMs: Long = System.currentTimeMillis()) {
        if (items.isEmpty()) return
        val app = c.applicationContext
        val today = DailyPricesPolicy.istDate(nowMs)
        val json = runCatching { JSONObject(prefs(app).getString(KEY_ANNOUNCED, "{}") ?: "{}") }.getOrDefault(JSONObject())
        items.forEach { item ->
            val price = item.price ?: return@forEach
            json.put(item.key, JSONObject().put("announced_date", today).put("announced_price", price))
        }
        prefs(app).edit().putString(KEY_ANNOUNCED, json.toString()).apply()
    }

    /** Clears the dedupe record, so "Refresh now" can be tested from a clean slate. */
    fun clearAnnounced(c: Context) { prefs(c.applicationContext).edit().remove(KEY_ANNOUNCED).apply() }

    // ------------------------------------------------------------------ settings

    private const val KEY_ALERTS_ON = "price_alerts_on"
    private const val KEY_FUEL = "price_category_fuel"
    private const val KEY_BULLION = "price_category_bullion"
    private const val KEY_GROCERY = "price_category_grocery"

    /**
     * Master switch, default ON.
     *
     * v3.23 review: the owner installed Live Guard to be told when something about their phone or
     * their money changed, and a price line is the least surprising announcement in the app. It is on
     * from the first boot, along with the three category switches under it.
     *
     * "On" is not "chatty". The announcer still speaks only when [DailyPricesPolicy.pending] finds a
     * same-day change that crossed that item's threshold — petrol or diesel by 50 paise a litre, gold
     * by 50 rupees a gram, silver by 2 rupees a gram, a grocery item by 5 rupees a kilo or 15 per cent
     * — and a change is said once a day. With no significant change today this says nothing at all,
     * in either language, on either briefing: that silence is the contract, and it is pinned by
     * DailyPricesPolicyTest rather than by a switch.
     */
    fun alertsEnabled(c: Context): Boolean = prefs(c).getBoolean(KEY_ALERTS_ON, true)
    fun setAlertsEnabled(c: Context, enabled: Boolean) { prefs(c).edit().putBoolean(KEY_ALERTS_ON, enabled).apply() }

    fun categoryEnabled(c: Context, category: DailyPricesPolicy.Category): Boolean {
        if (!alertsEnabled(c)) return false
        val key = when (category) {
            DailyPricesPolicy.Category.FUEL -> KEY_FUEL
            DailyPricesPolicy.Category.BULLION -> KEY_BULLION
            DailyPricesPolicy.Category.GROCERY -> KEY_GROCERY
        }
        return prefs(c).getBoolean(key, true)
    }

    fun setCategoryEnabled(c: Context, category: DailyPricesPolicy.Category, enabled: Boolean) {
        val key = when (category) {
            DailyPricesPolicy.Category.FUEL -> KEY_FUEL
            DailyPricesPolicy.Category.BULLION -> KEY_BULLION
            DailyPricesPolicy.Category.GROCERY -> KEY_GROCERY
        }
        prefs(c).edit().putBoolean(key, enabled).apply()
    }

    /** Category switch state without the master gate, for the sheet's own checkbox display. */
    fun categoryStored(c: Context, category: DailyPricesPolicy.Category): Boolean =
        prefs(c).getBoolean(when (category) {
            DailyPricesPolicy.Category.FUEL -> KEY_FUEL
            DailyPricesPolicy.Category.BULLION -> KEY_BULLION
            DailyPricesPolicy.Category.GROCERY -> KEY_GROCERY
        }, true)

    /**
     * The briefing line for this moment, with the items it speaks about. `""` and an empty list when
     * nothing crossed, when every crossing item was already heard today, or when the owner switched
     * the feature or the matching category off.
     *
     * [claim] records the dedupe, so the next briefing on the same numbers stays silent. Callers that
     * are only *showing* what would be said (the price sheet, a preview button) must leave it false,
     * or a preview would eat the announcement.
     */
    fun briefingSpeech(c: Context, tamil: Boolean, morning: Boolean, nowMs: Long = System.currentTimeMillis(),
                       claim: Boolean = false): Pair<String, List<DailyPricesPolicy.Item>> {
        val keys = if (morning) DailyPricesPolicy.MORNING_KEYS else DailyPricesPolicy.EVENING_KEYS
        return speechFor(c, tamil, keys, nowMs, claim)
    }

    /**
     * The body both entry points share: [keys] intersected with the owner's category switches, then
     * [DailyPricesPolicy.pending], then one paragraph of speech.
     *
     * The window is a parameter rather than an `if (morning)` inside, because v3.24 added a caller
     * that belongs to no window at all — the price sheet's preview. The sentences themselves are
     * identical in every window ([DailyPricesPolicy.speech] says "Today's price change:" and names
     * each item by its own label), so widening the key list is the only change a preview needs.
     */
    private fun speechFor(c: Context, tamil: Boolean, keys: List<String>, nowMs: Long,
                          claim: Boolean): Pair<String, List<DailyPricesPolicy.Item>> {
        val app = c.applicationContext
        if (!alertsEnabled(app)) return "" to emptyList()
        val today = DailyPricesPolicy.istDate(nowMs)
        val allowed = keys.filter { key -> DailyPricesPolicy.category(key)?.let { categoryEnabled(app, it) } == true }.toSet()
        val items = cached(app).items.filter { it.key in allowed }
        val crossing = DailyPricesPolicy.pending(items, announced(app), today)
        val speech = DailyPricesPolicy.speech(crossing, tamil, today)
        if (speech.isBlank()) return "" to emptyList()
        if (claim) markAnnounced(app, crossing, nowMs)
        return speech to crossing
    }

    /**
     * Preview only: what would be said right now, changing nothing — `claim` stays false, so a
     * preview never eats the announcement the next briefing would have made.
     *
     * v3.24: [allCategories] widens the check from one briefing window's keys to every key the owner
     * left switched on. Before this, the sheet's "Preview speech" button asked for the evening window,
     * which is gold and silver only, so on a morning when petrol crossed its line the button answered
     * "no price change big enough to speak today" while the briefing had a sentence ready. A preview
     * of the feature should show the feature, not one of its two schedules.
     */
    fun previewSpeech(c: Context, tamil: Boolean, morning: Boolean = false,
                      nowMs: Long = System.currentTimeMillis(), allCategories: Boolean = false): String {
        val keys = when {
            allCategories -> DailyPricesPolicy.SPEAKABLE_KEYS
            morning -> DailyPricesPolicy.MORNING_KEYS
            else -> DailyPricesPolicy.EVENING_KEYS
        }
        return speechFor(c, tamil, keys, nowMs, claim = false).first
    }
}
