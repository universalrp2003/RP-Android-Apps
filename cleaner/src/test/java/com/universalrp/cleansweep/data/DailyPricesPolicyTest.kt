package com.universalrp.cleansweep.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v3.23 — the zero-noise price rule. Every threshold is pinned on both sides, because the whole point
 * of the feature is that it stays quiet unless a change is big enough to interrupt someone for.
 */
class DailyPricesPolicyTest {
    private val today = "2027-01-15"

    private fun item(key: String, price: Double?, prev: Double?, date: String? = today, unit: String = "₹/L", source: String = "test") =
        DailyPricesPolicy.Item(key, unit, price, prev, date, source)

    // -------------------------------------------------------------- fuel

    @Test fun aHalfRupeeFuelChangeIsWorthMentioningAndFortyNinePaiseIsNot() {
        assertTrue(DailyPricesPolicy.significant(item("petrol", 102.50, 102.00), today))
        assertFalse("just below the 0.50 ₹/L line must stay silent",
            DailyPricesPolicy.significant(item("petrol", 102.49, 102.00), today))
        assertTrue(DailyPricesPolicy.significant(item("diesel", 93.10, 93.60), today)) // a fall counts too
    }

    // -------------------------------------------------------------- bullion

    @Test fun goldNeedsFiftyRupeesPerGramAndSilverTwo() {
        assertTrue(DailyPricesPolicy.significant(item("gold_22k", 11_630.0, 11_550.0, unit = "₹/g"), today))
        assertFalse(DailyPricesPolicy.significant(item("gold_22k", 11_599.0, 11_550.0, unit = "₹/g"), today))
        assertTrue(DailyPricesPolicy.significant(item("silver", 94.0, 92.0, unit = "₹/g"), today))
        assertFalse(DailyPricesPolicy.significant(item("silver", 93.9, 92.0, unit = "₹/g"), today))
    }

    // -------------------------------------------------------------- grocery

    @Test fun vegetablesUseRupeesOrPercentWhicheverComesFirst() {
        assertTrue(DailyPricesPolicy.significant(item("tomato", 45.0, 40.0, unit = "₹/kg"), today))
        assertFalse(DailyPricesPolicy.significant(item("tomato", 44.0, 40.0, unit = "₹/kg"), today))
        // 3 ₹ on a 20 ₹ item is under the rupee line but 15 %, which is a real jump for a poor basket.
        assertTrue(DailyPricesPolicy.significant(item("onion", 23.0, 20.0, unit = "₹/kg"), today))
        assertFalse(DailyPricesPolicy.significant(item("onion", 22.0, 20.0, unit = "₹/kg"), today))
    }

    // -------------------------------------------------------------- silence rules

    @Test fun aStaleDateIsNeverSpokenAsToday() {
        assertFalse(DailyPricesPolicy.significant(item("gold_22k", 12_000.0, 11_000.0, date = "2027-01-14"), today))
        assertFalse(DailyPricesPolicy.significant(item("petrol", 110.0, 100.0, date = ""), today))
        assertFalse(DailyPricesPolicy.significant(item("petrol", 110.0, 100.0, date = null), today))
    }

    @Test fun aMissingPreviousPriceMeansNoChangeIsKnown() {
        assertFalse(DailyPricesPolicy.significant(item("petrol", 105.0, null), today))
        assertNull(item("petrol", 105.0, null).delta)
        assertFalse(DailyPricesPolicy.significant(item("petrol", null, 105.0), today))
    }

    @Test fun anUnknownKeyIsNeverTalkedAbout() {
        assertFalse(DailyPricesPolicy.significant(item("crypto", 1.0, 0.5), today))
        assertNull(DailyPricesPolicy.category("crypto"))
    }

    @Test fun nothingCrossingProducesEmptySpeechAndNothingElse() {
        val quiet = listOf(item("petrol", 102.10, 102.00), item("gold_22k", 11_560.0, 11_550.0, unit = "₹/g"))
        assertEquals("", DailyPricesPolicy.speech(quiet, tamil = false, todayIstDate = today))
        assertEquals("", DailyPricesPolicy.speech(quiet, tamil = true, todayIstDate = today))
        assertEquals("", DailyPricesPolicy.morningSpeech(quiet, tamil = true, todayIstDate = today))
        assertEquals("", DailyPricesPolicy.eveningSpeech(quiet, tamil = true, todayIstDate = today))
    }

    // -------------------------------------------------------------- dedupe

    @Test fun oncePerDayUnlessTheNumberActuallyMovesAgain() {
        val gold = item("gold_22k", 11_630.0, 11_550.0, unit = "₹/g")
        val announced = mapOf("gold_22k" to (today to 11_630.0))
        assertTrue(DailyPricesPolicy.pending(listOf(gold), announced, today).isEmpty())
        // A later IBJA update on the same day that moved the price again is still news.
        val moved = gold.copy(price = 11_700.0)
        assertEquals(listOf("gold_22k"), DailyPricesPolicy.pending(listOf(moved), announced, today).map { it.key })
        // Yesterday's announcement does not silence today's.
        assertEquals(listOf("gold_22k"),
            DailyPricesPolicy.pending(listOf(gold), mapOf("gold_22k" to ("2027-01-14" to 11_630.0)), today).map { it.key })
    }

    // -------------------------------------------------------------- speech

    @Test fun tamilGoldSaysBothTheGramAndThePavun() {
        val speech = DailyPricesPolicy.speech(
            listOf(item("gold_22k", 11_630.0, 11_550.0, unit = "₹/g", source = "ibjarates.com")),
            tamil = true, todayIstDate = today)
        assertEquals("இன்றைய விலை மாற்றம்: 22 காரட் தங்கம் கிராமுக்கு 80 ரூபாய் உயர்ந்து 11,630 ரூபாய், பவுனுக்கு 640 ரூபாய் உயர்வு.",
            speech)
    }

    @Test fun englishGoldCarriesTheSameTwoNumbers() {
        val speech = DailyPricesPolicy.speech(
            listOf(item("gold_22k", 11_630.0, 11_550.0, unit = "₹/g")), tamil = false, todayIstDate = today)
        assertEquals("Today's price change: 22 karat gold rose ₹80 per gram to ₹11,630, ₹640 per 8 g pavun higher.", speech)
    }

    @Test fun aFallIsSaidAsAFallInBothLanguages() {
        val tamil = DailyPricesPolicy.speech(listOf(item("petrol", 101.50, 102.00)), tamil = true, todayIstDate = today)
        val english = DailyPricesPolicy.speech(listOf(item("petrol", 101.50, 102.00)), tamil = false, todayIstDate = today)
        assertTrue(tamil, tamil.contains("குறைந்து") && tamil.contains("101.5 ரூபாய்"))
        assertTrue(english, english.contains("fell") && english.contains("₹101.5"))
        assertFalse("a fall must not be read as a rise", tamil.contains("உயர்ந்து"))
    }

    @Test fun morningCarriesFuelAndMarketAndEveningCarriesBullion() {
        val petrol = item("petrol", 103.0, 102.0)
        val gold = item("gold_22k", 12_000.0, 11_550.0, unit = "₹/g")
        assertTrue(DailyPricesPolicy.morningSpeech(listOf(petrol, gold), false, today).contains("Petrol"))
        assertFalse(DailyPricesPolicy.morningSpeech(listOf(petrol, gold), false, today).contains("gold"))
        assertTrue(DailyPricesPolicy.eveningSpeech(listOf(petrol, gold), false, today).contains("22 karat gold"))
        assertFalse(DailyPricesPolicy.eveningSpeech(listOf(petrol, gold), false, today).contains("Petrol"))
    }

    @Test fun speechIsBoundedSoABulletinIsNotSwallowed() {
        val many = (0..9).map { item("tomato", (60 + it * 10).toDouble(), 40.0, unit = "₹/kg", source = "x$it") }
        val speech = DailyPricesPolicy.speech(many, tamil = false, todayIstDate = today, max = 3)
        assertEquals(3, speech.split(".").filter { it.contains("Tomato") }.size)
    }

    // -------------------------------------------------------------- display

    @Test fun arrowsAreOnlyDrawnFromAKnownChange() {
        assertEquals("▲", DailyPricesPolicy.arrow(item("petrol", 103.0, 102.0)))
        assertEquals("▼", DailyPricesPolicy.arrow(item("petrol", 101.0, 102.0)))
        assertEquals("—", DailyPricesPolicy.arrow(item("petrol", 102.0, 102.0)))
        assertEquals("—", DailyPricesPolicy.arrow(item("petrol", 102.0, null)))
    }

    @Test fun theRupeeSignIsPrintedOncePerRow() {
        // v3.24: the published unit is "₹/L" and the sheet prefixed its own ₹, so every row on the
        // price screen read "₹107.74 ₹/L". The number owns the sign; the unit owns the quantity.
        assertEquals("/L", DailyPricesPolicy.unitSuffix("₹/L"))
        assertEquals("/g", DailyPricesPolicy.unitSuffix("₹/g"))
        assertEquals("/kg", DailyPricesPolicy.unitSuffix(" ₹/kg "))
        assertEquals("", DailyPricesPolicy.unitSuffix("₹"))
        assertEquals("", DailyPricesPolicy.unitSuffix(""))
        assertEquals("/litre", DailyPricesPolicy.unitSuffix("Rs./litre"))
        assertEquals("₹107.74 /L", DailyPricesPolicy.priceText(107.74, "₹/L"))
        assertEquals("₹48.41 /kg", DailyPricesPolicy.priceText(48.41, "₹/kg"))
        assertEquals("₹11,630 /g", DailyPricesPolicy.priceText(11630.0, "₹/g"))
        assertEquals("₹99.55", DailyPricesPolicy.priceText(99.55, "₹"))
        assertTrue(DailyPricesPolicy.priceText(107.74, "₹/L").indexOf('₹') ==
            DailyPricesPolicy.priceText(107.74, "₹/L").lastIndexOf('₹'))
    }

    @Test fun theTamilLabelsAreSpelledTheWayTheyAreSaid() {
        // v3.24: two rows were misspelled — "உருளிக்கிழங்கு" doubled the த and "சிறிய வெங்காயம்" is
        // the textbook form, not what anyone in a Chennai market says. These strings are read aloud.
        assertEquals("உருளைக்கிழங்கு", DailyPricesPolicy.labelTa("potato"))
        assertEquals("சின்ன வெங்காயம்", DailyPricesPolicy.labelTa("small_onion"))
        assertEquals("வெங்காயம்", DailyPricesPolicy.labelTa("onion"))
        assertEquals("சமையல் எண்ணெய்", DailyPricesPolicy.labelTa("oil"))
    }

    @Test fun istDateIsTheDateTheProducerWrites() {
        // 2027-01-15 00:30 UTC is already 06:00 IST on the same day; 19:00 UTC is the next IST morning.
        assertEquals("2027-01-15", DailyPricesPolicy.istDate(java.time.Instant.parse("2027-01-15T00:30:00Z").toEpochMilli()))
        assertEquals("2027-01-16", DailyPricesPolicy.istDate(java.time.Instant.parse("2027-01-15T19:00:00Z").toEpochMilli()))
    }
}
