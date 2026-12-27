package com.universalrp.rpastrology.kp

/**
 * Tarabalam (தாராபலம்): strength of the moment judged by counting
 * nakshatras from the birth star to the transit Moon's star. The count
 * (1..9, wrapping every 9) names the tara: Janma, Sampat, Vipat,
 * Kshema, Pratyak, Sadhana, Naidhana, Mitra, Atimitra.
 */
enum class Tarabala(
    val count: Int,
    val en: String,
    val ta: String,
    val qualityEn: String,
    val qualityTa: String,
    val meaningEn: String,
    val meaningTa: String
) {
    JANMA(
        1, "Janma", "ஜன்மம்", "Neutral", "நடுநிலை",
        "Moon over the birth star itself. Traditionally a resting tara — start nothing new.",
        "பிறந்த நட்சத்திரத்தின் மீதே சந்திரன். புதிய செயலைத் தொடங்காமல் ஓய்வுக்குரிய தாரம்."
    ),
    SAMPAT(
        2, "Sampat", "சம்பத்", "Very Good", "மிக நல்லது",
        "Wealth and gain tara: work, money and new ventures prosper.",
        "செல்வம் பெருகும் தாரம்: தொழில், பணம், புதிய முயற்சிகளுக்கு நல்லது."
    ),
    VIPAT(
        3, "Vipat", "விபத்", "Bad", "கெடுதல்",
        "Obstruction tara: delay and disappointment are likely — avoid important beginnings.",
        "தடை தாரம்: தாமதமும் ஏமாற்றமும் வரலாம் — முக்கிய தொடக்கங்களைத் தவிர்க்கவும்."
    ),
    KSHEMA(
        4, "Kshema", "க்ஷேமம்", "Good", "நல்லது",
        "Safe and steady tara: good for routine work, agreements and travel.",
        "பாதுகாப்பான தாரம்: வழக்கமான வேலைகள், ஒப்பந்தங்கள், பயணத்திற்கு நல்லது."
    ),
    PRATYAK(
        5, "Pratyak", "பிரத்யக்", "Bad", "கெடுதல்",
        "Loss tara: effort may not bear fruit — postpone big decisions.",
        "இழப்பு தாரம்: முயற்சி பலனளிக்காமல் போகலாம் — பெரிய முடிவுகளைத் தள்ளிவைக்கவும்."
    ),
    SADHANA(
        6, "Sadhana", "சாதனம்", "Good", "நல்லது",
        "Achievement tara: goals are reached through steady effort.",
        "சாதனை தாரம்: நிலையான முயற்சியால் இலக்குகள் கிட்டும்."
    ),
    NAIDANA(
        7, "Naidhana", "நைதனம்", "Very Bad", "மிகக் கெடுதல்",
        "The hardest tara: quarrels and losses threaten — keep a low profile today.",
        "மிகக் கடினமான தாரம்: சண்டையும் இழப்பும் வரலாம் — இன்று அமைதி காக்கவும்."
    ),
    MITRA(
        8, "Mitra", "மித்திரம்", "Good", "நல்லது",
        "Friendship tara: help from others, cordial relations and support.",
        "நட்பு தாரம்: பிறர் உதவி, நல்லுறவுகள், ஆதரவு கிட்டும்."
    ),
    ATIMITRA(
        9, "Atimitra", "அதிமித்திரம்", "Very Good", "மிக நல்லது",
        "Best tara: exceptional support, success and happiness in undertakings.",
        "சிறந்த தாரம்: விதிவிலக்கான ஆதரவு, வெற்றி, மகிழ்ச்சி கிட்டும்."
    );

    fun name(tamil: Boolean): String = if (tamil) ta else en
    fun quality(tamil: Boolean): String = if (tamil) qualityTa else qualityEn
    fun meaning(tamil: Boolean): String = if (tamil) meaningTa else meaningEn

    companion object {
        /** Tara for birth star index -> transit Moon star index (both 0..26). */
        fun of(birthStarIndex: Int, transitStarIndex: Int): Tarabala {
            val count = (((transitStarIndex - birthStarIndex) % 27) + 27) % 27 + 1
            return entries[(count - 1) % 9]
        }

        /** All nine taras in order (for the reference list UI). */
        fun all(): List<Tarabala> = entries.toList()
    }
}
