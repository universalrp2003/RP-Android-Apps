package com.universalrp.cleansweep.data

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.ZonedDateTime

/**
 * v3.24 — the price file must actually parse on Android.
 *
 * `LIVE_PAYLOAD` below is `daily-prices.json` exactly as `.github/workflows/liveguard-daily-prices.yml`
 * published it to the `daily-prices` branch on 2027-01-01, copied without editing a character. The
 * point of this class is that [DailyPricesRepo.parse] runs against Android's own `org.json` — which is
 * what Robolectric gives it — and not against a JVM JSON library that happens to be more forgiving
 * than the one on the phone. That distinction is the whole bug this file exists for: the reader used
 * to rebuild the parsed array through a second `JSONArray(...)` constructor, and `org.json.JSONArray`
 * is both a JSON type and a `java.util.List`, so which copy constructor that call binds to is a
 * property of the platform, not of this code. An empty list was the worst possible failure, because
 * every other path in the feature treats "no items" as a source being down and stays quiet.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DailyPricesParseTest {
    private val app: Context get() = RuntimeEnvironment.getApplication()

    /** Noon in IST on the day this file was published, so `item.date` is "today" without a clock. */
    private val nowMs = ZonedDateTime.of(2027, 1, 1, 12, 0, 0, 0, DailyPricesPolicy.IST).toInstant().toEpochMilli()

    @Test fun thePublishedFileParsesIntoSpeakableItems() {
        val items = DailyPricesRepo.parse(LIVE_PAYLOAD)
        assertTrue("the live file must parse into items, got ${items.map { it.key }}", items.isNotEmpty())
        val byKey = items.associateBy { it.key }
        listOf("petrol", "diesel", "gold_22k", "gold_24k", "silver", "rice", "dal", "tomato", "onion",
            "small_onion", "potato").forEach { key ->
            assertNotNull("live payload is missing a parsed $key: ${byKey.keys}", byKey[key])
        }
    }

    @Test fun everyNumberAndDateSurvivesTheParse() {
        val byKey = DailyPricesRepo.parse(LIVE_PAYLOAD).associateBy { it.key }
        val petrol = byKey.getValue("petrol")
        assertEquals(107.74, petrol.price!!, 0.0001)
        assertEquals(107.74, petrol.prevPrice!!, 0.0001)
        assertEquals("2027-01-01", petrol.date)
        assertEquals("www.livemint.com", petrol.source)
        assertEquals(99.55, byKey.getValue("diesel").price!!, 0.0001)
        assertEquals(48.41, byKey.getValue("rice").price!!, 0.0001)
        // Bullion markets were shut on New Year's Day. A row that exists with no number is kept as
        // "unavailable" — it is not dropped, and it is never read out as a zero price.
        val gold = byKey.getValue("gold_22k")
        assertEquals(null, gold.price)
        assertEquals(null, gold.date)
    }

    @Test fun theUnitReachesTheSheetExactlyAsPublished() {
        val byKey = DailyPricesRepo.parse(LIVE_PAYLOAD).associateBy { it.key }
        assertEquals("₹/L", byKey.getValue("petrol").unit)
        assertEquals("₹/g", byKey.getValue("silver").unit)
        assertEquals("₹/kg", byKey.getValue("onion").unit)
        // And it is the reason v3.24 had to stop the sheet printing "₹107.74 ₹/L".
        assertEquals("₹107.74 /L", DailyPricesPolicy.priceText(107.74, byKey.getValue("petrol").unit))
    }

    @Test fun aCookingOilRowIsParsedButNotSpoken() {
        // The publisher sends `oil`; this build deliberately does not speak it, and the filter that
        // decides that is DailyPricesPolicy.SPEAKABLE_KEYS, not a parse failure.
        val items = DailyPricesRepo.parse(LIVE_PAYLOAD)
        assertTrue("the live file carries an oil row that the reader must not invent a slot for",
            items.none { it.key == "oil" })
        assertEquals(11, items.size)
    }

    // ------------------------------------------------------------------ the shapes that must be quiet

    @Test fun noItemsArrayMeansNoItemsAndNoCrash() {
        listOf(null, "", "{}", "[]", "{\"items\": {}}", "{\"items\": \"today\"}").forEach { raw ->
            assertEquals("parse($raw)", emptyList<DailyPricesPolicy.Item>(), DailyPricesRepo.parse(raw))
        }
    }

    @Test fun damagedRowsAreDroppedWithoutTakingTheFileWithThem() {
        val raw = """{"items":[
            {"key":"petrol","unit":"₹/L","price":107.74,"prev_price":107.24,"date":"2027-01-01","source":"a"},
            {"key":"","price":1.0},
            {"unit":"₹/g","price":90.0},
            {"key":"gold_22k","unit":"₹/g","price":"not a number","date":"2027-01-01"},
            {"key":"gold_24k","unit":"₹/g","price":null,"prev_price":null,"date":"2027-01-01"},
            {"key":"sand","price":5.0}
        ]}"""
        val items = DailyPricesRepo.parse(raw)
        assertEquals(listOf("petrol", "gold_22k", "gold_24k"), items.map { it.key })
        assertEquals(null, items[1].price) // a value this reader cannot read stays unknown
        assertEquals(null, items[1].delta) // and an unknown never becomes a "no change" of zero
    }

    @Test fun truncatedJsonIsNotAPriceList() {
        // A 64 KB cap can cut the file mid-array. That must read as "nothing new", not as half a day
        // of prices, and it must not throw out of the caller's runCatching either.
        val cut = LIVE_PAYLOAD.substring(0, LIVE_PAYLOAD.length / 2)
        assertEquals(emptyList<DailyPricesPolicy.Item>(), DailyPricesRepo.parse(cut))
    }

    @Test fun aJsonNullIsNeverReadAsTheWordNull() {
        // The live file writes `"date": null, "source": ""` for a row it could not read. Android's
        // own `optString` turns that null into the four characters "null", which reached the sheet as
        // a date of "null" — indistinguishable from a broken feed. Unknown has to stay blank.
        val byKey = DailyPricesRepo.parse(LIVE_PAYLOAD).associateBy { it.key }
        listOf("gold_22k", "gold_24k", "silver", "small_onion").forEach { key ->
            // getValue throws with the key in the message if the row was dropped instead of kept.
            val row = byKey.getValue(key)
            assertEquals("$key has no date, not the word null", null, row.date)
            assertTrue("$key has no source, not the word null", row.source.isNotBlank().not())
            assertEquals(null, row.price)
            assertEquals(null, row.prevPrice)
            assertEquals(null, row.delta)
            assertFalse("$key is never spoken about", DailyPricesPolicy.significant(row, "2027-01-01"))
        }
        assertTrue(byKey.getValue("petrol").source.isNotBlank())
        assertFalse(LIVE_PAYLOAD.contains("\"date\": \"null\""))
    }

    // ------------------------------------------------------------------ the sheet's own two bugs

    @Test fun previewSpeechChecksEveryEnabledCategoryNotJustTheEvening() {
        // Only fuel moved. The evening briefing genuinely has nothing to say, and before v3.24 the
        // sheet's "Preview speech" button asked the evening question and reported silence.
        prime("""{"date_ist":"2027-01-01","items":[
            {"key":"petrol","unit":"₹/L","price":107.74,"prev_price":106.74,"date":"2027-01-01","source":"www.livemint.com"},
            {"key":"gold_22k","unit":"₹/g","price":null,"prev_price":null,"date":null,"source":""}
        ]}""", rows = 2)
        assertEquals("", DailyPricesRepo.previewSpeech(app, false, morning = false, nowMs = nowMs))
        val all = DailyPricesRepo.previewSpeech(app, false, nowMs = nowMs, allCategories = true)
        assertTrue("expected the fuel change in the preview, got: $all", all.contains("Petrol"))
        assertTrue(all.contains("₹1"))
        // The same list read the other way round: a preview must not consume the announcement.
        assertEquals(all, DailyPricesRepo.previewSpeech(app, false, nowMs = nowMs, allCategories = true))
    }

    @Test fun aCategorySwitchStillGatesThePreview() {
        prime("""{"date_ist":"2027-01-01","items":[
            {"key":"petrol","unit":"₹/L","price":107.74,"prev_price":106.74,"date":"2027-01-01","source":"www.livemint.com"}
        ]}""", rows = 1)
        DailyPricesRepo.setCategoryEnabled(app, DailyPricesPolicy.Category.FUEL, false)
        assertEquals("", DailyPricesRepo.previewSpeech(app, false, nowMs = nowMs, allCategories = true))
        DailyPricesRepo.setCategoryEnabled(app, DailyPricesPolicy.Category.FUEL, true)
        assertTrue(DailyPricesRepo.previewSpeech(app, false, nowMs = nowMs, allCategories = true).isNotBlank())
        DailyPricesRepo.setAlertsEnabled(app, false)
        assertEquals("", DailyPricesRepo.previewSpeech(app, false, nowMs = nowMs, allCategories = true))
    }

    /** Writes the cache exactly as `refresh` would, so no test in this class needs the network. */
    private fun prime(body: String, rows: Int) {
        app.getSharedPreferences("cleansweep_daily_prices", Context.MODE_PRIVATE).edit()
            .putString("body_v1", body)
            .putLong("fetched_at_ms", nowMs)
            .remove("announced_v1")
            .apply()
        assertEquals(rows, DailyPricesRepo.cached(app).items.size)
    }

    companion object {
        /** `daily-prices.json`, commit 6f5a37e2d on the orphan `daily-prices` branch, verbatim. */
        private val LIVE_PAYLOAD = """
{
  "schema": "liveguard-daily-prices/1",
  "generated_at_utc": "2027-01-01T09:11:47Z",
  "timezone": "Asia/Kolkata",
  "date_ist": "2027-01-01",
  "items": [
    {
      "key": "petrol",
      "category": "fuel",
      "unit": "₹/L",
      "label_en": "Petrol (Tamil Nadu)",
      "label_ta": "பெட்ரோல் (தமிழ்நாடு)",
      "price": 107.74,
      "prev_price": 107.74,
      "date": "2027-01-01",
      "source": "www.livemint.com",
      "delta": 0.0,
      "delta_pct": 0.0
    },
    {
      "key": "diesel",
      "category": "fuel",
      "unit": "₹/L",
      "label_en": "Diesel (Tamil Nadu)",
      "label_ta": "டீசல் (தமிழ்நாடு)",
      "price": 99.55,
      "prev_price": 99.55,
      "date": "2027-01-01",
      "source": "www.livemint.com",
      "delta": 0.0,
      "delta_pct": 0.0
    },
    {
      "key": "gold_22k",
      "category": "bullion",
      "unit": "₹/g",
      "label_en": "Gold 22K (916)",
      "label_ta": "22 காரட் தங்கம்",
      "price": null,
      "prev_price": null,
      "date": null,
      "source": "",
      "delta": null,
      "delta_pct": null
    },
    {
      "key": "gold_24k",
      "category": "bullion",
      "unit": "₹/g",
      "label_en": "Gold 24K (999)",
      "label_ta": "24 காரட் தங்கம்",
      "price": null,
      "prev_price": null,
      "date": null,
      "source": "",
      "delta": null,
      "delta_pct": null
    },
    {
      "key": "silver",
      "category": "bullion",
      "unit": "₹/g",
      "label_en": "Silver 999",
      "label_ta": "வெள்ளி",
      "price": null,
      "prev_price": null,
      "date": null,
      "source": "",
      "delta": null,
      "delta_pct": null
    },
    {
      "key": "rice",
      "category": "grocery",
      "unit": "₹/kg",
      "label_en": "Rice",
      "label_ta": "அரிசி",
      "price": 48.41,
      "prev_price": 48.41,
      "date": "2027-01-01",
      "source": "fcainfoweb.nic.in",
      "delta": 0.0,
      "delta_pct": 0.0
    },
    {
      "key": "dal",
      "category": "grocery",
      "unit": "₹/kg",
      "label_en": "Dal",
      "label_ta": "பருப்பு",
      "price": 96.83,
      "prev_price": 96.83,
      "date": "2027-01-01",
      "source": "fcainfoweb.nic.in",
      "delta": 0.0,
      "delta_pct": 0.0
    },
    {
      "key": "oil",
      "category": "grocery",
      "unit": "₹/kg",
      "label_en": "Cooking oil",
      "label_ta": "சமையல் எண்ணெய்",
      "price": 212.46,
      "prev_price": 212.46,
      "date": "2027-01-01",
      "source": "fcainfoweb.nic.in",
      "delta": 0.0,
      "delta_pct": 0.0
    },
    {
      "key": "tomato",
      "category": "grocery",
      "unit": "₹/kg",
      "label_en": "Tomato",
      "label_ta": "தக்காளி",
      "price": 31.89,
      "prev_price": 31.89,
      "date": "2027-01-01",
      "source": "fcainfoweb.nic.in",
      "delta": 0.0,
      "delta_pct": 0.0
    },
    {
      "key": "onion",
      "category": "grocery",
      "unit": "₹/kg",
      "label_en": "Onion",
      "label_ta": "வெங்காயம்",
      "price": 41.01,
      "prev_price": 41.01,
      "date": "2027-01-01",
      "source": "fcainfoweb.nic.in",
      "delta": 0.0,
      "delta_pct": 0.0
    },
    {
      "key": "small_onion",
      "category": "grocery",
      "unit": "₹/kg",
      "label_en": "Small onion",
      "label_ta": "சிறிய வெங்காயம்",
      "price": null,
      "prev_price": null,
      "date": null,
      "source": "",
      "delta": null,
      "delta_pct": null
    },
    {
      "key": "potato",
      "category": "grocery",
      "unit": "₹/kg",
      "label_en": "Potato",
      "label_ta": "உருளிக்கிழங்கு",
      "price": 22.29,
      "prev_price": 22.29,
      "date": "2027-01-01",
      "source": "fcainfoweb.nic.in",
      "delta": 0.0,
      "delta_pct": 0.0
    }
  ],
  "note": "Public price pages, fetched by GitHub Actions. An item keeps the date it was read on, so a source being down never looks like today's price."
}
        """.trimIndent()
    }
}
