package com.universalrp.rpastrology.kp

/** Red / Amber / Green day classification for the Monthly Good-Day Calendar. */
enum class CalendarMood { RED, AMBER, GREEN }

/**
 * Strict day classification (owner 0.8.0):
 * - RED (தவிர்க்கவும் / Avoid): Chandrashtamam (transit Moon in the
 *   8th sign from the natal Moon), Naidhana (7th) / Vipat (3rd) /
 *   Pratyak (5th) Tara from the natal star, Amavasya, Ashtami,
 *   Navami, Chaturdashi, or Rikta Tithi (4th / 9th / 14th of a
 *   paksha).
 * - AMBER (நடுநிலை / Neutral): Janma Tara (1st), Marana/Dusta Yoga,
 *   or a mixed favorable/unfavorable combination.
 * - GREEN (சாதகம் / Favorable): Sampat (2), Kshema (4), Sadhana (6),
 *   Mitra (8), Parama Mitra/Atimitra (9) Tara with a non-Rikta Tithi
 *   and no Chandrashtamam.
 *
 * With no natal chart (General Panchangam) only the Tithi/Yoga rules
 * apply and [fallbackGood] (e.g. a good Gowri) decides Green vs Amber.
 * [tithiIndex] is 0-based from the new moon (0=Pratipada … 29=Amavasya).
 */
object MonthlyGoodDaysEngine {

    // Ashtami {7,22}, Navami {8,23}, Chaturdashi {13,28}, Amavasya {29},
    // Rikta (paksha 4/9/14 -> {3,8,13} and {18,23,28}).
    private val BAD_TITHIS: Set<Int> = setOf(3, 7, 8, 13, 18, 22, 23, 28, 29)

    // Marana/Kari (Dusta) yogas — same classical set as MuhurthamEngine:
    // Atiganda(5), Shoola(8), Ganda(9), Vyaghata(12), Vajra(14),
    // Vyatipata(16), Parigha(18), Vaidhriti(26).
    private val DUSTA_YOGAS: Set<Int> = setOf(5, 8, 9, 12, 14, 16, 18, 26)

    fun classify(
        natalMoonSign: Int?,
        natalMoonStar: Int?,
        transitMoonSign: Int,
        transitMoonStar: Int,
        tithiIndex: Int,
        yogaIndex: Int?,
        fallbackGood: Boolean = false
    ): CalendarMood {
        val chandrashtamam = natalMoonSign != null &&
            MuhurthamEngine.isChandrashtamam(natalMoonSign, transitMoonSign)
        val tara = if (natalMoonStar != null) Tarabala.of(natalMoonStar, transitMoonStar) else null
        val badTithi = tithiIndex in BAD_TITHIS

        if (chandrashtamam || badTithi || (tara != null && tara in MuhurthamEngine.BAD_TARAS)) {
            return CalendarMood.RED
        }
        if (tara == Tarabala.JANMA) return CalendarMood.AMBER
        if (yogaIndex != null && yogaIndex in DUSTA_YOGAS) return CalendarMood.AMBER
        if (tara == null) return if (fallbackGood) CalendarMood.GREEN else CalendarMood.AMBER
        if (tara in MuhurthamEngine.GOOD_TARAS) return CalendarMood.GREEN
        return CalendarMood.AMBER
    }
}
