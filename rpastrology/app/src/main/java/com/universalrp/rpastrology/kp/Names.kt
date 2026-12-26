package com.universalrp.rpastrology.kp

/**
 * Bilingual (English / Tamil) names for grahas, signs and nakshatras.
 * These are data, not UI strings: the UI picks the language from app state.
 */
enum class Graha(val en: String, val ta: String, val shortEn: String, val shortTa: String) {
    SUN("Sun", "சூரியன்", "Su", "சூ"),
    MOON("Moon", "சந்திரன்", "Mo", "சந்"),
    MARS("Mars", "செவ்வாய்", "Ma", "செவ்"),
    MERCURY("Mercury", "புதன்", "Me", "புத"),
    JUPITER("Jupiter", "குரு", "Ju", "குரு"),
    VENUS("Venus", "சுக்கிரன்", "Ve", "சுக்"),
    SATURN("Saturn", "சனி", "Sa", "சனி"),
    RAHU("Rahu", "ராகு", "Ra", "ரா"),
    KETU("Ketu", "கேது", "Ke", "கே"),
    URANUS("Uranus", "யுரேனஸ்", "Ur", "யூ"),
    NEPTUNE("Neptune", "நெப்டியூன்", "Ne", "நெப்"),
    PLUTO("Pluto", "புளூட்டோ", "Pl", "புளு");

    fun name(tamil: Boolean): String = if (tamil) ta else en
    fun short(tamil: Boolean): String = if (tamil) shortTa else shortEn
}

/** Vimshottari sequence starting at Ketu. */
val VIMSHOTTARI_ORDER: List<Graha> = listOf(
    Graha.KETU, Graha.VENUS, Graha.SUN, Graha.MOON, Graha.MARS,
    Graha.RAHU, Graha.JUPITER, Graha.SATURN, Graha.MERCURY
)

/** Dasha lengths in years; the Vimshottari cycle totals 120. */
val DASHA_YEARS: Map<Graha, Int> = mapOf(
    Graha.KETU to 7, Graha.VENUS to 20, Graha.SUN to 6, Graha.MOON to 10,
    Graha.MARS to 7, Graha.RAHU to 18, Graha.JUPITER to 16,
    Graha.SATURN to 19, Graha.MERCURY to 17
)

object Names {

    /** Varga (divisional chart) display name, e.g. D1 Rasi / இராசி,
     *  D7 Saptamsa (children), D9 Navamsa (spouse). Shown in the centre
     *  of the South Indian chart (owner request). */
    fun vargaName(varga: Int, tamil: Boolean): String = when (varga) {
        1 -> if (tamil) "இராசி (லக்னம்)" else "Rasi (Lagna)"
        2 -> if (tamil) "ஹோரா (செல்வம்)" else "Hora (Wealth)"
        3 -> if (tamil) "திரேக்காணம் (தைரியம்)" else "Drekkana (Courage)"
        4 -> if (tamil) "சதுர்த்தாம்சம் (சுகம்)" else "Chaturthamsa (Comfort)"
        5 -> if (tamil) "பஞ்சாம்சம் (புகழ்)" else "Panchamsa (Fame)"
        6 -> if (tamil) "சஷ்டாம்சம் (நோய்)" else "Shashthamsa (Health)"
        7 -> if (tamil) "சப்தாம்சம் (குழந்தைகள்)" else "Saptamsa (Children)"
        8 -> if (tamil) "அஷ்டாம்சம் (ஆயுள்)" else "Ashtamsa (Longevity)"
        9 -> if (tamil) "நவாம்சம் (மனைவி)" else "Navamsa (Spouse)"
        10 -> if (tamil) "தசாம்சம் (தொழில்)" else "Dasamsa (Career)"
        11 -> if (tamil) "ருத்ராம்சம் (லாபம்)" else "Rudramsa (Gains)"
        12 -> if (tamil) "துவாதசாம்சம் (பெற்றோர்)" else "Dwadasamsa (Parents)"
        16 -> if (tamil) "சோடசாம்சம் (வாகனம்)" else "Shodasamsa (Vehicles)"
        20 -> if (tamil) "விம்சாம்சம் (தெய்வம்)" else "Vimsamsa (Divinity)"
        24 -> if (tamil) "சதுர்விம்சாம்சம் (கல்வி)" else "Chatusvimshamsa (Education)"
        27 -> if (tamil) "நட்சத்திராம்சம் (பலம்)" else "Nakshatramsa (Strength)"
        30 -> if (tamil) "திரிம்சாம்சம் (கஷ்டம்)" else "Trimsamsa (Hardship)"
        40 -> if (tamil) "கவேதாம்சம்" else "Khavedamsa"
        45 -> if (tamil) "அட்சவேதாம்சம்" else "Akshavedamsa"
        60 -> if (tamil) "சஷ்டியாம்சம் (கர்மம்)" else "Shastiamsa (Karma)"
        81 -> if (tamil) "நவநவாம்சம்" else "Navanavamsa"
        108 -> if (tamil) "அஷ்டோத்தராம்சம்" else "Ashtottaramsa"
        144 -> if (tamil) "துவாதச-துவாதசாம்சம்" else "Dwadasa-Dwadasamsa"
        else -> "D$varga"
    }

    /** Centre-of-chart label: "D9\nநவாம்சம்" / "D9\nNavamsa". */
    fun vargaCenter(varga: Int, tamil: Boolean): String =
        "D$varga\n" + vargaName(varga, tamil)

    /** The nine traditional grahas shown in the UI/PDF (owner request:
     *  Uranus, Neptune and Pluto are not displayed anywhere). */
    val GRAHAS_9: List<Graha> = listOf(
        Graha.SUN, Graha.MOON, Graha.MARS, Graha.MERCURY, Graha.JUPITER,
        Graha.VENUS, Graha.SATURN, Graha.RAHU, Graha.KETU
    )
    val SIGNS_EN = listOf(
        "Aries", "Taurus", "Gemini", "Cancer", "Leo", "Virgo",
        "Libra", "Scorpio", "Sagittarius", "Capricorn", "Aquarius", "Pisces"
    )
    val SIGNS_TA = listOf(
        "மேஷம்", "ரிஷபம்", "மிதுனம்", "கடகம்", "சிம்மம்", "கன்னி",
        "துலாம்", "விருச்சிகம்", "தனுசு", "மகரம்", "கும்பம்", "மீனம்"
    )

    val STARS_EN = listOf(
        "Ashwini", "Bharani", "Krittika", "Rohini", "Mrigashira", "Ardra",
        "Punarvasu", "Pushya", "Ashlesha", "Magha", "Purva Phalguni",
        "Uttara Phalguni", "Hasta", "Chitra", "Swati", "Vishakha", "Anuradha",
        "Jyeshtha", "Mula", "Purva Ashadha", "Uttara Ashadha", "Shravana",
        "Dhanishta", "Shatabhisha", "Purva Bhadrapada", "Uttara Bhadrapada", "Revati"
    )
    val STARS_TA = listOf(
        "அஸ்வினி", "பரணி", "கார்த்திகை", "ரோகிணி", "மிருகசீரிடம்", "திருவாதிரை",
        "புனர்பூசம்", "பூசம்", "ஆயில்யம்", "மகம்", "பூரம்", "உத்திரம்",
        "அஸ்தம்", "சித்திரை", "சுவாதி", "விசாகம்", "அனுஷம்", "கேட்டை",
        "மூலம்", "பூராடம்", "உத்திராடம்", "திருவோணம்", "அவிட்டம்", "சதயம்",
        "பூரட்டாதி", "உத்திரட்டாதி", "ரேவதி"
    )

    fun sign(index: Int, tamil: Boolean): String = if (tamil) SIGNS_TA[index] else SIGNS_EN[index]
    fun star(index: Int, tamil: Boolean): String = if (tamil) STARS_TA[index] else STARS_EN[index]

    /** Sign lords: Mars, Venus, Mercury, Moon, Sun, Mercury, Venus, Mars,
     *  Jupiter, Saturn, Saturn, Jupiter. */
    val SIGN_LORDS: List<Graha> = listOf(
        Graha.MARS, Graha.VENUS, Graha.MERCURY, Graha.MOON, Graha.SUN, Graha.MERCURY,
        Graha.VENUS, Graha.MARS, Graha.JUPITER, Graha.SATURN, Graha.SATURN, Graha.JUPITER
    )

    /** Natural (naisaargika) friends among the seven grahas (Parashari). */
    val FRIENDS: Map<Graha, Set<Graha>> = mapOf(
        Graha.SUN to setOf(Graha.MOON, Graha.MARS, Graha.JUPITER),
        Graha.MOON to setOf(Graha.SUN, Graha.MERCURY),
        Graha.MARS to setOf(Graha.SUN, Graha.MOON, Graha.JUPITER),
        Graha.MERCURY to setOf(Graha.SUN, Graha.VENUS),
        Graha.JUPITER to setOf(Graha.SUN, Graha.MOON, Graha.MARS, Graha.VENUS),
        Graha.VENUS to setOf(Graha.MERCURY, Graha.SATURN),
        Graha.SATURN to setOf(Graha.MERCURY, Graha.VENUS)
    )

    /** Natural enemies among the seven grahas (Parashari). */
    val ENEMIES: Map<Graha, Set<Graha>> = mapOf(
        Graha.SUN to setOf(Graha.VENUS, Graha.SATURN),
        Graha.MOON to emptySet(),
        Graha.MARS to setOf(Graha.MERCURY),
        Graha.MERCURY to setOf(Graha.MOON),
        Graha.JUPITER to setOf(Graha.MERCURY, Graha.VENUS),
        Graha.VENUS to setOf(Graha.SUN, Graha.MOON),
        Graha.SATURN to setOf(Graha.SUN, Graha.MOON, Graha.MARS)
    )
}
