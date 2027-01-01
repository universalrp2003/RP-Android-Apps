package com.universalrp.cleansweep.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * v3.23 — the daily essential-price alert policy: what counts as a *significant* change, and how it
 * is said.
 *
 * The producer half is `.github/workflows/liveguard-daily-prices.yml` plus
 * `tools/fetch_daily_prices.py`, which writes `daily-prices.json` to the orphan `daily-prices`
 * branch twice a day. This file is the noise filter. Fuel prices move by paise, bullion moves every
 * weekday, and vegetable retail prices wander by a few rupees — reading all of that out loud would
 * turn a useful alert into the notification spam this app has spent dozens of releases removing.
 *
 * So three rules hold the line, in this order:
 *  1. the item's own `date` must be today (IST) — a stale value is never disguised as fresh;
 *  2. `prev_price` must exist — a first sighting has no change to report;
 *  3. the change must cross the item's threshold.
 *
 * Zero items crossing means zero speech: an empty string, and the caller announces nothing at all.
 */
object DailyPricesPolicy {

    /** Which briefing carries which items, and which switch the owner can turn off. */
    enum class Category { FUEL, BULLION, GROCERY }

    /** One price line, exactly as published. Absent numbers stay null; nothing is invented. */
    data class Item(
        val key: String,
        val unit: String,
        val price: Double?,
        val prevPrice: Double?,
        val date: String?,
        val source: String,
    ) {
        val category: Category? get() = CATEGORIES[key]
        /** Signed change; null when either side is missing, so an unknown never becomes zero. */
        val delta: Double? get() = if (price != null && prevPrice != null) price - prevPrice else null
        val deltaPercent: Double? get() {
            val previous = prevPrice ?: return null
            val current = price ?: return null
            if (previous <= 0.0) return null
            return (current - previous) / previous * 100.0
        }
        val rising: Boolean get() = (delta ?: 0.0) > 0.0
        val falling: Boolean get() = (delta ?: 0.0) < 0.0
    }

    /** The published keys we are willing to speak, with the briefing category each belongs to. */
    private val CATEGORIES = mapOf(
        "petrol" to Category.FUEL,
        "diesel" to Category.FUEL,
        "gold_22k" to Category.BULLION,
        "gold_24k" to Category.BULLION,
        "silver" to Category.BULLION,
        "rice" to Category.GROCERY,
        "dal" to Category.GROCERY,
        "tomato" to Category.GROCERY,
        "onion" to Category.GROCERY,
        "small_onion" to Category.GROCERY,
        "potato" to Category.GROCERY,
    )

    val SPEAKABLE_KEYS = CATEGORIES.keys.toList()
    val MORNING_KEYS = listOf("petrol", "diesel", "rice", "dal", "tomato", "onion", "small_onion", "potato")
    val EVENING_KEYS = listOf("gold_22k", "gold_24k", "silver")

    /** Which switch governs a published key; null for anything this build does not speak about. */
    fun category(key: String): Category? = CATEGORIES[key]

    /**
     * `|delta| >= absolute` rupees, or `|delta_pct| >= percent` when a percent is given.
     *
     * Fuel moves in paise per litre and the owner only cares about a real jump, so 0.50 ₹/L.
     * Gold 22K is quoted per gram, and 50 ₹/g is 400 ₹ per 8 g பவுன் — a change worth mentioning
     * before someone buys jewellery. Silver is a tenth of gold's rupee value per gram, so 2.0 ₹/g is
     * the equivalent jump. Rice, dal and vegetables are cheap per kilogram, where a rupee or two is
     * routine daily noise: 5.0 ₹/kg, or 15 percent, which catches a doubling of a 20 ₹ item.
     */
    private class Rule(val absolute: Double, val percent: Double? = null) {
        fun crossed(delta: Double, deltaPercent: Double?): Boolean =
            kotlin.math.abs(delta) >= absolute || (percent != null && deltaPercent != null && kotlin.math.abs(deltaPercent) >= percent)
    }

    private fun rule(key: String): Rule? = when (CATEGORIES[key]) {
        Category.FUEL -> Rule(0.50)
        Category.BULLION -> if (key == "silver") Rule(2.0) else Rule(50.0)
        Category.GROCERY -> Rule(5.0, 15.0)
        null -> null // an unknown key is never spoken about
    }

    /** The published date is an IST calendar date; the reader compares it in the same zone. */
    val IST: ZoneId = ZoneId.of("Asia/Kolkata")
    private val ISO_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)

    fun istDate(nowMs: Long): String = LocalDate.ofInstant(Instant.ofEpochMilli(nowMs), IST).format(ISO_DATE)

    /**
     * Fresh, complete and big enough to say. A missing or older `date` fails first: an alert about
     * yesterday's gold price, spoken today, is exactly the kind of confident-wrong news this app
     * refuses to produce.
     */
    fun significant(item: Item, todayIstDate: String): Boolean {
        val threshold = rule(item.key) ?: return false
        if (item.date != todayIstDate) return false
        val delta = item.delta ?: return false // prev_price absent => no change is known
        return threshold.crossed(delta, item.deltaPercent)
    }

    fun significant(items: List<Item>, nowMs: Long = System.currentTimeMillis()): List<Item> {
        val today = istDate(nowMs)
        return items.filter { significant(it, today) }
    }

    /**
     * Items to speak now, after the once-per-day dedupe.
     *
     * [announced] maps an item key to the (date, price) pair that was already spoken. Re-announcing
     * on the same day happens only when the publisher posted a *different* price later that day —
     * which by construction has also moved by at least the threshold again, because that is what
     * [significant] checked.
     */
    fun pending(items: List<Item>, announced: Map<String, Pair<String, Double>>, todayIstDate: String): List<Item> =
        items.filter { significant(it, todayIstDate) &&
            !(announced[it.key]?.let { done -> done.first == todayIstDate && done.second == it.price } == true) }

    // ------------------------------------------------------------------ spoken sentences

    /**
     * 11630.0 -> "11,630", 102.34 -> "102.34", 101.50 -> "101.5". A price is spoken as a number, so a
     * trailing zero that nobody says out loud is dropped rather than read as "one hundred one point
     * five zero".
     */
    private fun plainNumber(value: Double): String =
        if (value == value.toLong().toDouble()) String.format(Locale.US, "%,d", value.toLong())
        else String.format(Locale.US, "%,.2f", value).trimEnd('0').trimEnd('.')

    /** Tamil retail speech uses "ரூபாய்"; English uses the ₹ sign, matching the rest of the app. */
    private fun clause(item: Item, tamil: Boolean): String {
        val delta = item.delta ?: return ""
        val price = item.price ?: return ""
        val change = plainNumber(kotlin.math.abs(delta))
        val up = if (tamil) "உயர்ந்து" else "rose"
        val down = if (tamil) "குறைந்து" else "fell"
        val move = if (item.rising) up else down
        val amount = if (tamil) "$change ரூபாய்" else "₹$change"
        val now = if (tamil) "${plainNumber(price)} ரூபாய்" else "₹${plainNumber(price)}"
        val per = when (item.key) {
            "petrol", "diesel" -> if (tamil) "லிட்டருக்கு" else "per litre"
            "gold_22k", "gold_24k", "silver" -> if (tamil) "கிராமுக்கு" else "per gram"
            else -> if (tamil) "கிலோவுக்கு" else "per kg"
        }
        val name = if (tamil) labelTa(item.key) else labelEn(item.key)
        // Gold is bought by the பவுன் (8 g) in Tamil Nadu, so a gram change is spoken both ways:
        // the headline number the market quotes, and the amount a buyer actually pays.
        val pavun = if (item.key.startsWith("gold_")) {
            val perPavun = plainNumber(kotlin.math.abs(delta) * 8.0)
            if (tamil) ", பவுனுக்கு $perPavun ரூபாய் ${if (item.rising) "உயர்வு" else "குறைவு"}"
            else ", ₹$perPavun per 8 g pavun ${if (item.rising) "higher" else "lower"}"
        } else ""
        // Tamil puts the amount before the verb ("80 ரூபாய் உயர்ந்து"), English after it
        // ("rose ₹80 per gram"), so the two languages are built in their own order rather than one
        // template read aloud in both.
        val sentence = if (tamil) "$name $per $amount $move $now" else "$name $move $amount $per to $now"
        return "$sentence$pavun."
    }

    fun labelEn(key: String): String = when (key) {
        "petrol" -> "Petrol"
        "diesel" -> "Diesel"
        "gold_22k" -> "22 karat gold"
        "gold_24k" -> "24 karat gold"
        "silver" -> "Silver"
        "rice" -> "Rice"
        "dal" -> "Dal"
        "oil" -> "Cooking oil"
        "tomato" -> "Tomato"
        "onion" -> "Onion"
        "small_onion" -> "Small onion"
        "potato" -> "Potato"
        else -> key.replace('_', ' ')
    }

    fun labelTa(key: String): String = when (key) {
        "petrol" -> "பெட்ரோல்"
        "diesel" -> "டீசல்"
        "gold_22k" -> "22 காரட் தங்கம்"
        "gold_24k" -> "24 காரட் தங்கம்"
        "silver" -> "வெள்ளி"
        "rice" -> "அரிசி"
        "dal" -> "பருப்பு"
        "oil" -> "சமையல் எண்ணெய்"
        "tomato" -> "தக்காளி"
        "onion" -> "வெங்காயம்"
        "small_onion" -> "சின்ன வெங்காயம்"
        "potato" -> "உருளைக்கிழங்கு"
        else -> key
    }

    /**
     * One short paragraph, or `""` when nothing crossed. The caller must treat the empty string as
     * "say nothing at all" rather than an apology line about prices being unavailable.
     */
    fun speech(items: List<Item>, tamil: Boolean, todayIstDate: String, max: Int = 3): String {
        val crossing = items.filter { significant(it, todayIstDate) }.take(max)
        if (crossing.isEmpty()) return ""
        val clauses = crossing.map { clause(it, tamil) }.filter { it.isNotBlank() }
        if (clauses.isEmpty()) return ""
        val intro = if (tamil) "இன்றைய விலை மாற்றம்: " else "Today's price change: "
        return intro + clauses.joinToString(if (tamil) " " else " ").trim()
    }

    fun morningSpeech(items: List<Item>, tamil: Boolean, todayIstDate: String): String =
        speech(items.filter { it.key in MORNING_KEYS }, tamil, todayIstDate)

    fun eveningSpeech(items: List<Item>, tamil: Boolean, todayIstDate: String): String =
        speech(items.filter { it.key in EVENING_KEYS }, tamil, todayIstDate)

    // ------------------------------------------------------------------ sheet display
    /**
     * ₹11,630 / ₹102.34 — always US grouping, because this is the one formatter that both the sheet's
     * rows and the spoken sentence use. Two files rounding prices their own way is how a screen and a
     * voice start disagreeing about the same number.
     */
    fun rupee(value: Double): String = plainNumber(value)

    /** A published unit that repeats the currency sign, e.g. "₹/L". */
    private val CURRENCY_PREFIX = Regex("^(?:₹|Rs\\.?|INR|ரூபாய்)\\s*", RegexOption.IGNORE_CASE)

    /**
     * The part of a unit worth printing after a number that already carries its own ₹: "₹/L" -> "/L",
     * "₹/kg" -> "/kg", "" -> "".
     *
     * v3.24: the sheet used to write "₹" + price + " " + unit, and the unit strings published in
     * `daily-prices.json` begin with ₹ themselves, so every row read "₹107.74 ₹/L". The number owns
     * the currency sign; the unit owns the quantity.
     */
    fun unitSuffix(unit: String): String {
        var text = unit.trim()
        while (true) {
            val stripped = CURRENCY_PREFIX.replaceFirst(text, "").trim()
            if (stripped == text) return stripped
            text = stripped
        }
    }

    /** One price line, e.g. "₹107.74 /L". Never two currency signs, and never a bare "₹107.74 ₹". */
    fun priceText(price: Double, unit: String): String =
        "₹" + plainNumber(price) + (unitSuffix(unit).takeIf { it.isNotBlank() }?.let { " $it" } ?: "")

    /** ▲ / ▼ / — for the price sheet. Unknown change is a dash, never a fake arrow. */
    fun arrow(item: Item): String = when {
        item.delta == null || item.delta == 0.0 -> "—"
        item.rising -> "▲"
        else -> "▼"
    }

    fun deltaLabel(item: Item, tamil: Boolean): String {
        val delta = item.delta ?: return if (tamil) "முந்தைய விலை இல்லை" else "no previous price"
        val sign = if (delta > 0) "+" else if (delta < 0) "-" else ""
        val value = plainNumber(kotlin.math.abs(delta))
        return if (tamil) "$sign$value ரூபாய்" else "₹$sign$value"
    }
}
