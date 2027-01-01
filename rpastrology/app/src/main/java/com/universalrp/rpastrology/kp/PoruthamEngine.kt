package com.universalrp.rpastrology.kp

/**
 * South Indian ten-porutham (dasavidha) marriage matching from the two
 * Moon birth stars and Moon signs. Roles matter: counts run from the
 * bride-side star to the groom-side star (here: partner = bride side,
 * native = groom side), except the checks noted as symmetric.
 *
 * Rules applied (Tamil tradition):
 * - Dina/Tara: star counts both ways; 3 (Vipat), 5 (Pratyak) or
 *   7 (Naidhana) in either count fails.
 * - Gana: same class, or Deva–Manushya pair, passes; Manushya–Rakshasa
 *   is partial; Deva–Rakshasa fails.
 * - Mahendra: bride->groom count in {4,7,10,13,16,19,22,25} passes
 *   (symmetric set, same-star count 1 does not pass).
 * - Stree Deergha: bride->groom count > 13 full, 8..13 partial,
 *   <= 7 fails.
 * - Yoni: same yoni or non-enemy pair passes; the six classical enemy
 *   pairs fail.
 * - Rasi: groom sign counted from bride sign; positions
 *   3,4,5,7,9,10,11 pass; 2,6,8,12 fail; same sign passes only when
 *   the bride's star is not before the groom's star.
 * - Rasi Athipathi: Moon-sign lords — same lord or mutual friends
 *   pass; enmity either way fails; the mixed case is partial.
 * - Vashya: dedicated Tamil sign-pair table (either direction).
 * - Rajju: the two stars must not fall in the same of the five body
 *   bands (feet, thigh, navel, neck, face).
 * - Vedha: the twelve classical obstructing star pairs, plus the
 *   Mrigashira–Chitra–Dhanishta Mars triangle, must not occur.
 *
 * Score is out of 10 with partials counting 1/2. Rajju and Vedha are
 * also reported as separate gates, as tradition weighs them singly.
 */
object PoruthamEngine {

    enum class Status(val en: String, val ta: String) {
        MATCH("Matched", "பொருந்துகிறது"),
        PARTIAL("Partial", "பகுதி பொருத்தம்"),
        MISMATCH("Not matched", "பொருந்தவில்லை");

        fun label(tamil: Boolean): String = if (tamil) ta else en
    }

    data class PoruthamRow(
        val key: String,
        val nameEn: String,
        val nameTa: String,
        val status: Status,
        val detailEn: String,
        val detailTa: String,
        val score: Double,
        /** Plain-language explanation (0.8.23): what this porutham governs
         *  in married life, in both languages. */
        val explanationEn: String = "",
        val explanationTa: String = ""
    ) {
        fun name(tamil: Boolean): String = if (tamil) nameTa else nameEn
        fun detail(tamil: Boolean): String = if (tamil) detailTa else detailEn
        fun explanation(tamil: Boolean): String = if (tamil) explanationTa else explanationEn
        /** Rajju & Vedha are the two critical gates tradition weighs singly. */
        val critical: Boolean get() = key == "rajju" || key == "vedha"
    }

    data class Report(
        val rows: List<PoruthamRow>,
        val totalScore: Double,
        val rajjuMet: Boolean,
        val vedhaMet: Boolean
    )

    private fun count(fromStar: Int, toStar: Int): Int =
        (((toStar - fromStar) % 27) + 27) % 27 + 1

    // ---- Yoni animals by star (0..26) ----
    private enum class Yoni(val en: String, val ta: String) {
        HORSE("Horse", "குதிரை"), ELEPHANT("Elephant", "யானை"),
        SHEEP("Sheep", "ஆடு"), SERPENT("Serpent", "பாம்பு"),
        DOG("Dog", "நாய்"), CAT("Cat", "பூனை"), RAT("Rat", "எலி"),
        COW("Cow", "பசு"), BUFFALO("Buffalo", "எருமை"),
        TIGER("Tiger", "புலி"), DEER("Deer", "மான்"),
        MONKEY("Monkey", "குரங்கு"), LION("Lion", "சிங்கம்")
    }

    private val YONI_BY_STAR: List<Yoni> = listOf(
        Yoni.HORSE, // Ashwini
        Yoni.ELEPHANT, // Bharani
        Yoni.SHEEP, // Krittika
        Yoni.SERPENT, // Rohini
        Yoni.SERPENT, // Mrigashira
        Yoni.DOG, // Ardra
        Yoni.CAT, // Punarvasu
        Yoni.SHEEP, // Pushya
        Yoni.CAT, // Ashlesha
        Yoni.RAT, // Magha
        Yoni.RAT, // Purva Phalguni
        Yoni.COW, // Uttara Phalguni
        Yoni.BUFFALO, // Hasta
        Yoni.TIGER, // Chitra
        Yoni.BUFFALO, // Swati
        Yoni.TIGER, // Vishakha
        Yoni.DEER, // Anuradha
        Yoni.DEER, // Jyeshtha
        Yoni.DOG, // Mula
        Yoni.MONKEY, // Purva Ashadha
        Yoni.COW, // Uttara Ashadha
        Yoni.MONKEY, // Shravana
        Yoni.LION, // Dhanishta
        Yoni.HORSE, // Shatabhisha
        Yoni.LION, // Purva Bhadrapada
        Yoni.COW, // Uttara Bhadrapada
        Yoni.ELEPHANT // Revati
    )

    private val YONI_ENEMIES: Set<Set<Yoni>> = setOf(
        setOf(Yoni.HORSE, Yoni.BUFFALO),
        setOf(Yoni.ELEPHANT, Yoni.LION),
        setOf(Yoni.SHEEP, Yoni.MONKEY),
        setOf(Yoni.DOG, Yoni.DEER),
        setOf(Yoni.CAT, Yoni.RAT),
        setOf(Yoni.COW, Yoni.TIGER)
    )

    // ---- Rajju body bands by star index ----
    enum class Rajju(val en: String, val ta: String) {
        FEET("Feet (Pada)", "பாதம்"), THIGH("Thigh (Uru)", "தொடை"),
        NAVEL("Navel (Nabhi)", "நாபி"), NECK("Neck (Kantha)", "கழுத்து"),
        FACE("Face (Mukha)", "முகம்")
    }

    // Classical ascending-descending wave (owner 0.8.13), star index 0..26.
    fun rajjuOf(starIndex: Int): Rajju = when (starIndex.coerceIn(0, 26)) {
        0, 8, 9, 17, 18, 26 -> Rajju.FEET // Ashwini, Ashlesha, Magha, Jyeshtha, Mula, Revati
        1, 7, 10, 16, 19, 25 -> Rajju.THIGH // Bharani, Pushya, P.Phalguni, Anuradha, P.Ashadha, U.Bhadrapada
        2, 6, 11, 15, 20, 24 -> Rajju.NAVEL // Krittika, Punarvasu, U.Phalguni, Vishakha, U.Ashadha, P.Bhadrapada
        3, 5, 12, 14, 21, 23 -> Rajju.NECK // Rohini, Ardra, Hasta, Swati, Shravana, Shatabhisha
        else -> Rajju.FACE // 4, 13, 22: Mrigashira, Chitra, Dhanishta
    }

    // ---- Vedha pairs (star indexes) + Mars triangle ----
    private val VEDHA_PAIRS: List<Pair<Int, Int>> = listOf(
        0 to 17, // Ashwini – Jyeshtha
        1 to 16, // Bharani – Anuradha
        2 to 15, // Krittika – Vishakha
        3 to 14, // Rohini – Swati
        5 to 21, // Ardra – Shravana
        6 to 20, // Punarvasu – Uttara Ashadha
        7 to 19, // Pushya – Purva Ashadha
        8 to 18, // Ashlesha – Mula
        9 to 26, // Magha – Revati
        10 to 25, // Purva Phalguni – Uttara Bhadrapada
        11 to 24, // Uttara Phalguni – Purva Bhadrapada
        12 to 23 // Hasta – Shatabhisha
    )
    private val VEDHA_TRIANGLE: Set<Int> = setOf(4, 13, 22) // Mrigashira, Chitra, Dhanishta

    fun isVedha(aStar: Int, bStar: Int): Boolean {
        if (aStar in VEDHA_TRIANGLE && bStar in VEDHA_TRIANGLE && aStar != bStar) return true
        return VEDHA_PAIRS.any { (x, y) -> (aStar == x && bStar == y) || (aStar == y && bStar == x) }
    }

    // ---- Vashya sign pairs (Tamil table, either direction) ----
    private val VASHYA_PAIRS: Set<Set<Int>> = setOf(
        setOf(0, 4), setOf(0, 7), setOf(0, 9), setOf(0, 10),
        setOf(1, 3), setOf(1, 6),
        setOf(2, 5),
        setOf(3, 7), setOf(3, 8),
        setOf(4, 6),
        setOf(5, 6), setOf(5, 11),
        setOf(6, 9),
        setOf(8, 11),
        setOf(9, 10), setOf(9, 11)
    )

    /**
     * Full ten-porutham match. Groom = native side, bride = partner side.
     * Stars are nakshatra indices 0..26, signs are 0..11 (Aries..Pisces).
     */
    fun match(groomStar: Int, groomSign: Int, brideStar: Int, brideSign: Int): Report {
        val g = groomStar.coerceIn(0, 26)
        val b = brideStar.coerceIn(0, 26)
        val gs = groomSign.coerceIn(0, 11)
        val bs = brideSign.coerceIn(0, 11)
        val rows = mutableListOf<PoruthamRow>()

        fun row(
            key: String, en: String, ta: String, status: Status,
            dEn: String, dTa: String, xEn: String, xTa: String
        ) {
            val score = when (status) {
                Status.MATCH -> 1.0
                Status.PARTIAL -> 0.5
                Status.MISMATCH -> 0.0
            }
            rows += PoruthamRow(key, en, ta, status, dEn, dTa, score, xEn, xTa)
        }

        // 1. Dina (Tara)
        val cBG = count(b, g)
        val cGB = count(g, b)
        // 9-cycle tara numbers (owner 0.8.13): counts 12/14/16 map to
        // taras 3/5/7 of the second cycle, 21/23/25 to the third.
        val taraBG = ((cBG - 1) % 9) + 1
        val taraGB = ((cGB - 1) % 9) + 1
        val badTaras = setOf(3, 5, 7)
        row(
            "dina", "Dina (Tara)", "தினம் (தாரம்)",
            if (taraBG in badTaras || taraGB in badTaras) Status.MISMATCH else Status.MATCH,
            "Star counts $cBG / $cGB; 3, 5, 7 are adverse taras",
            "நட்சத்திர எண்ணிக்கை $cBG / $cGB; 3, 5, 7 கெடுதலான தாரங்கள்",
            "Dinam/Tara governs health, daily routine and day-to-day harmony between the couple.",
            "தினம் (தாரம்) இருவரின் உடல் நலம், தினசரி பழக்கம் மற்றும் அன்றாட இணக்கத்தைக் குறிக்கிறது."
        )

        // 2. Gana
        val ganaG = PanchangamEngine.ganaOfStar(g)
        val ganaB = PanchangamEngine.ganaOfStar(b)
        val ganaStatus = when {
            ganaG == ganaB -> Status.MATCH
            setOf(ganaG, ganaB) == setOf(
                PanchangamEngine.GanaType.DEVA,
                PanchangamEngine.GanaType.MANUSHYA
            ) -> Status.MATCH
            setOf(ganaG, ganaB) == setOf(
                PanchangamEngine.GanaType.DEVA,
                PanchangamEngine.GanaType.RAKSHASA
            ) -> Status.MISMATCH
            else -> Status.PARTIAL // Manushya–Rakshasa
        }
        row(
            "gana", "Gana", "கணம்", ganaStatus,
            "${ganaG.en} / ${ganaB.en}",
            "${ganaG.ta} / ${ganaB.ta}",
            "Ganam governs temperament: how each person naturally reacts, adjusts and expresses feelings.",
            "கணம் மனப்பான்மையைக் குறிக்கிறது: ஒவ்வொருவரும் இயற்கையாக எப்படி உணர்வார்கள், பழகுவார்கள் என்பது இது."
        )

        // 3. Mahendra
        val mahendraCounts = setOf(4, 7, 10, 13, 16, 19, 22, 25)
        row(
            "mahendra", "Mahendra", "மகேந்திரம்",
            if (cBG in mahendraCounts) Status.MATCH else Status.MISMATCH,
            "Bride->groom star count $cBG" + if (cBG in mahendraCounts) " is a Mahendra count" else " is not a Mahendra count",
            "மணமகள்->மணமகன் நட்சத்திர எண்ணிக்கை $cBG" + if (cBG in mahendraCounts) " மகேந்திர எண்ணிக்கை" else " மகேந்திர எண்ணிக்கை அல்ல",
            "Mahendram governs progeny, family growth and lasting prosperity after marriage.",
            "மகேந்திரம் திருமணத்திற்குப் பின் புத்திர பாக்கியம், குடும்ப வளர்ச்சி மற்றும் நிலையான செல்வத்தைக் குறிக்கிறது."
        )

        // 4. Stree Deergha
        val streeStatus = when {
            cBG > 13 -> Status.MATCH
            cBG >= 8 -> Status.PARTIAL
            else -> Status.MISMATCH
        }
        row(
            "stree", "Stree Deergha", "ஸ்திரீ தீர்க்கம்", streeStatus,
            "Bride->groom star count $cBG (above 13 full, 8-13 partial)",
            "மணமகள்->மணமகன் நட்சத்திர எண்ணிக்கை $cBG (13க்கு மேல் முழு, 8-13 பகுதி)",
            "Stree Deergham traditionally governs the wife's well-being, longevity and the couple's lasting prosperity.",
            "ஸ்திரீ தீர்க்கம் மரபுப்படி மனைவியின் நலம், நீண்ட ஆயுள் மற்றும் இருவரின் நிலையான வளத்தைக் குறிக்கிறது."
        )

        // 5. Yoni
        val yoniG = YONI_BY_STAR[g]
        val yoniB = YONI_BY_STAR[b]
        val yoniEnemy = yoniG != yoniB && setOf(yoniG, yoniB) in YONI_ENEMIES
        row(
            "yoni", "Yoni", "யோனி",
            if (yoniEnemy) Status.MISMATCH else Status.MATCH,
            if (yoniG == yoniB) "Both ${yoniG.en} yoni"
            else if (yoniEnemy) "${yoniG.en} and ${yoniB.en} are enemy yonis"
            else "${yoniG.en} / ${yoniB.en} — not an enemy pair",
            if (yoniG == yoniB) "இருவரும் ${yoniG.ta} யோனி"
            else if (yoniEnemy) "${yoniG.ta}–${yoniB.ta} பகை யோனிகள்"
            else "${yoniG.ta} / ${yoniB.ta} — பகை யோனி அல்ல",
            "Yoni governs physical and emotional bonding — mutual comfort, desire and closeness.",
            "யோனி உடல் மற்றும் உணர்வு பிணைப்பைக் குறிக்கிறது — பரஸ்பர நெருக்கம், ஆசை மற்றும் இணக்கம்."
        )

        // 6. Rasi
        val rasiPos = ((gs - bs) % 12 + 12) % 12 + 1
        val rasiStatus = when {
            rasiPos == 1 -> if (b >= g) Status.MATCH else Status.MISMATCH
            rasiPos in setOf(3, 4, 5, 7, 9, 10, 11) -> Status.MATCH
            else -> Status.MISMATCH
        }
        row(
            "rasi", "Rasi", "ராசி", rasiStatus,
            when {
                rasiPos == 1 && status(rasiStatus) -> "Same Moon sign; bride's star not before groom's"
                rasiPos == 1 -> "Same Moon sign; bride's star before groom's star"
                else -> "Groom's sign is the $rasiPos-th from bride's sign"
            },
            when {
                rasiPos == 1 && status(rasiStatus) -> "ஒரே சந்திர ராசி; மணமகள் நட்சத்திரம் முன்னதல்ல"
                rasiPos == 1 -> "ஒரே சந்திர ராசி; மணமகள் நட்சத்திரம் மணமகனுக்கு முன்"
                else -> "மணமகள் ராசியிலிருந்து மணமகன் ராசி $rasiPos-வது"
            },
            "Rasi governs lineage, family continuity and whether both move in the same life direction.",
            "ராசி குடும்ப வம்சம், தொடர்ச்சி மற்றும் இருவரும் ஒரே திசையில் வாழ்க்கையை நகர்த்துவதைக் குறிக்கிறது."
        )

        // 7. Rasi Athipathi (sign-lord friendship)
        val lordG = Names.SIGN_LORDS[gs]
        val lordB = Names.SIGN_LORDS[bs]
        val rasiAthipathiStatus = when {
            lordG == lordB -> Status.MATCH
            lordG in Names.ENEMIES.getValue(lordB) || lordB in Names.ENEMIES.getValue(lordG) ->
                Status.MISMATCH
            lordG in Names.FRIENDS.getValue(lordB) && lordB in Names.FRIENDS.getValue(lordG) ->
                Status.MATCH
            else -> Status.PARTIAL
        }
        row(
            "rasiAthipathi", "Rasi Athipathi", "ராசி அதிபதி", rasiAthipathiStatus,
            "Sign lords ${lordG.en} / ${lordB.en}",
            "ராசி அதிபதிகள் ${lordG.ta} / ${lordB.ta}",
            "Rasi Athipathi governs mutual friendship and respect — whether the two Moon-sign lords support each other.",
            "ராசி அதிபதி பரஸ்பர நட்பு மற்றும் மதிப்பைக் குறிக்கிறது — இரு சந்திர ராசி அதிபதிகளும் ஒருவருக்கொருவர் துணை நிற்கிறார்களா என்பது."
        )

        // 8. Vashya
        val vashya = gs != bs && setOf(gs, bs) in VASHYA_PAIRS
        row(
            "vashya", "Vashya", "வசியம்",
            if (vashya) Status.MATCH else Status.MISMATCH,
            "${Names.sign(gs, false)} / ${Names.sign(bs, false)}" +
                if (vashya) " form a vasya pair" else " do not form a vasya pair",
            "${Names.sign(gs, true)} / ${Names.sign(bs, true)}" +
                if (vashya) " வசிய ஜோடி" else " வசிய ஜோடி அல்ல",
            "Vasiyam governs mutual attraction — being naturally drawn to, and influenced by, each other.",
            "வசியம் பரஸ்பர ஈர்ப்பைக் குறிக்கிறது — இயற்கையாக ஒருவர்பால் ஒருவர் ஈர்க்கப்படுவதும் தாக்கம் கொள்வதும்."
        )

        // 9. Rajju
        val rajjuG = rajjuOf(g)
        val rajjuB = rajjuOf(b)
        val rajjuMet = rajjuG != rajjuB
        row(
            "rajju", "Rajju", "ரஜ்ஜு",
            if (rajjuMet) Status.MATCH else Status.MISMATCH,
            if (rajjuMet) "${rajjuG.en} vs ${rajjuB.en} bands"
            else "Both in the ${rajjuG.en} band",
            if (rajjuMet) "${rajjuG.ta} vs ${rajjuB.ta} பிரிவுகள்"
            else "இருவரும் ${rajjuG.ta} பிரிவில்",
            "Rajju is a CRITICAL gate: it governs marital longevity, the Mangalya bond and life together without early separation.",
            "ரஜ்ஜு முக்கியமான வாயில்: இது திருமண வாழ்வின் நீளம், மாங்கல்ய பிணைப்பு மற்றும் பிரிவின்றி இணைந்து வாழ்வதைக் குறிக்கிறது."
        )

        // 10. Vedha
        val vedha = isVedha(g, b)
        row(
            "vedha", "Vedha", "வேதம்",
            if (vedha) Status.MISMATCH else Status.MATCH,
            if (vedha) "The two stars obstruct each other (vedha pair)"
            else "The two stars are not a vedha pair",
            if (vedha) "இரு நட்சத்திரங்களும் வேத ஜோடி"
            else "இரு நட்சத்திரங்களும் வேத ஜோடி அல்ல",
            "Vedham is a CRITICAL gate: it checks for hidden obstacles and obstruction between the two stars in married life.",
            "வேதம் முக்கியமான வாயில்: திருமண வாழ்வில் இரு நட்சத்திரங்களுக்கும் இடையே மறைவான தடைகள் உள்ளனவா எனச் சரிபார்க்கிறது."
        )

        return Report(
            rows = rows,
            totalScore = rows.sumOf { it.score },
            rajjuMet = rajjuMet,
            vedhaMet = !vedha
        )
    }

    private fun status(s: Status): Boolean = s == Status.MATCH

    // ---------- Stellar (KP) matching ----------

    /** Sign-count from [fromSign] to [toSign] inclusive (1..12). */
    fun signCount(fromSign: Int, toSign: Int): Int =
        (((toSign - fromSign) % 12) + 12) % 12 + 1

    /** Favourable sign counts (2, 6, 8, 12 adverse), as in the rasi rule. */
    fun countFavourable(count: Int): Boolean =
        count in setOf(1, 3, 4, 5, 7, 9, 10, 11)

    data class BlessingRow(
        val nameEn: String,
        val nameTa: String,
        val maleHouses: String,
        val femaleHouses: String,
        /** Compact meaning label shown under the row (0.8.23). */
        val meaningEn: String = "",
        val meaningTa: String = ""
    ) {
        fun meaning(tamil: Boolean): String = if (tamil) meaningTa else meaningEn
    }

    data class StellarReport(
        val maleLagnaSign: Int,
        val femaleLagnaSign: Int,
        val maleMoonSign: Int,
        val femaleMoonSign: Int,
        val lagnaCountMaleToFemale: Int,
        val lagnaCountFemaleToMale: Int,
        val starCountMaleToFemale: Int,
        val starCountFemaleToMale: Int,
        val blessings: List<BlessingRow>,
        val rel579Male: List<Graha>,
        val rel579Female: List<Graha>,
        val rel6812Male: List<Graha>,
        val rel6812Female: List<Graha>
    )

    /**
     * KP stellar-system matching (Brahma Ved style): lagna-sign and
     * Moon-sign count compatibility both ways, blessing houses from
     * KP cusp sub-lord effective links, and relationship grahas
     * (sub-lords of the 5/7/11 and 6/8/12 cusps).
     */
    fun stellar(male: com.universalrp.rpastrology.engine.ChartResult,
                female: com.universalrp.rpastrology.engine.ChartResult): StellarReport {
        val maleLagna = Nakshatra.signIndexOf(male.ascendantSidereal)
        val femaleLagna = Nakshatra.signIndexOf(female.ascendantSidereal)
        val maleMoon = male.moon.signIndex
        val femaleMoon = female.moon.signIndex

        fun effCusp(r: com.universalrp.rpastrology.engine.ChartResult, house: Int): String =
            KpSignificatorEngine.cuspLinks(r).firstOrNull { it.house == house }
                ?.effectiveLinks?.joinToString(", ")?.ifBlank { "–" } ?: "–" 

        fun effPlanet(r: com.universalrp.rpastrology.engine.ChartResult, graha: Graha): String =
            KpSignificatorEngine.planetLinks(r).firstOrNull { it.planet == graha }
                ?.effectiveLinks?.joinToString(", ")?.ifBlank { "–" } ?: "–"

        fun runningLords(r: com.universalrp.rpastrology.engine.ChartResult): Pair<Graha, Graha> {
            val birth = r.input.localDateTime.atZone(r.input.zoneId).toInstant()
            val chain = Vimshottari.runningChain(birth, r.moon.siderealLon, java.time.Instant.now(), levels = 2)
            val md = chain.getOrNull(0)?.lord ?: r.dashaBalanceLord
            val bd = chain.getOrNull(1)?.lord ?: md
            return md to bd
        }
        val (maleMd, maleBd) = runningLords(male)
        val (femaleMd, femaleBd) = runningLords(female)

        fun subLordsOf(r: com.universalrp.rpastrology.engine.ChartResult, houses: Set<Int>): List<Graha> =
            KpSignificatorEngine.cuspLinks(r)
                .filter { it.house in houses }
                .map { it.subLordA }
                .distinct()
                .sortedBy { KpSignificatorEngine.GRAHA_ORDER.indexOf(it) }

        fun meaningOf(enRow: String): Pair<String, String> = when (enRow) {
            "7th Bhava" -> "7th bhava — marriage stability" to "7-ஆம் பாவம் — திருமண உறுதி"
            "Venus / Mars" -> "Venus / Mars — love & marital harmony" to "சுக்கிரன் / செவ்வாய் — காதல் & தாம்பத்தியம்"
            "Lagna" -> "Lagna — personal strength & health" to "லக்னம் — சுய பலம் & ஆரோக்கியம்"
            "5th Bhava / Jupiter" -> "5th bhava / Jupiter — progeny & love" to "5-ஆம் பாவம் / குரு — புத்திர பாக்கியம் & அன்பு"
            "9th Bhava" -> "9th bhava — fortune & blessings" to "9-ஆம் பாவம் — பாக்கியம்"
            "11th Bhava" -> "11th bhava — fulfilment of desires" to "11-ஆம் பாவம் — ஆசை நிறைவேற்றம்"
            "Present Dasha" -> "Present dasha — current-period support" to "தற்போதைய தசை — தற்போதைய கால ஆதரவு"
            else -> "Present bhukti — current-period support" to "தற்போதைய புக்தி — தற்போதைய கால ஆதரவு"
        }
        fun blessing(
            enRow: String, taRow: String, maleHouses: String, femaleHouses: String
        ): BlessingRow {
            val (mEn, mTa) = meaningOf(enRow)
            return BlessingRow(enRow, taRow, maleHouses, femaleHouses, mEn, mTa)
        }
        val blessings = listOf(
            blessing("7th Bhava", "7-ஆம் பாவம்", effCusp(male, 7), effCusp(female, 7)),
            blessing("Venus / Mars", "சுக்கிரன் / செவ்வாய்", effPlanet(male, Graha.VENUS), effPlanet(female, Graha.MARS)),
            blessing("Lagna", "லக்னம்", effCusp(male, 1), effCusp(female, 1)),
            blessing(
                "5th Bhava / Jupiter", "5-ஆம் பாவம் / குரு",
                effCusp(male, 5) + " / " + effPlanet(male, Graha.JUPITER),
                effCusp(female, 5) + " / " + effPlanet(female, Graha.JUPITER)
            ),
            blessing("9th Bhava", "9-ஆம் பாவம்", effCusp(male, 9), effCusp(female, 9)),
            blessing("11th Bhava", "11-ஆம் பாவம்", effCusp(male, 11), effCusp(female, 11)),
            blessing("Present Dasha", "தற்போதைய தசை", effPlanet(male, maleMd), effPlanet(female, femaleMd)),
            blessing("Present Bhukti", "தற்போதைய புக்தி", effPlanet(male, maleBd), effPlanet(female, femaleBd))
        )

        return StellarReport(
            maleLagnaSign = maleLagna,
            femaleLagnaSign = femaleLagna,
            maleMoonSign = maleMoon,
            femaleMoonSign = femaleMoon,
            lagnaCountMaleToFemale = signCount(maleLagna, femaleLagna),
            lagnaCountFemaleToMale = signCount(femaleLagna, maleLagna),
            starCountMaleToFemale = signCount(maleMoon, femaleMoon),
            starCountFemaleToMale = signCount(femaleMoon, maleMoon),
            blessings = blessings,
            rel579Male = subLordsOf(male, setOf(5, 7, 11)),
            rel579Female = subLordsOf(female, setOf(5, 7, 11)),
            rel6812Male = subLordsOf(male, setOf(6, 8, 12)),
            rel6812Female = subLordsOf(female, setOf(6, 8, 12))
        )
    }

    // ------------------------------------------------------------------
    // KP Porutham upgrade (owner 0.7.0): deciding-cusp Sub-Lords of
    // both charts, Punarphoo (Moon-Saturn) dosha, 5-year dasha sync.
    // ------------------------------------------------------------------

    data class KpReport(
        val maleCsl7: Graha,
        val femaleCsl7: Graha,
        val maleCsl5: Graha,
        val femaleCsl5: Graha,
        val maleCsl11: Graha,
        val femaleCsl11: Graha,
        val punarpuMale: Boolean,
        val punarpuFemale: Boolean,
        val syncWindowsEn: List<String>,
        val syncWindowsTa: List<String>,
        val verdictEn: String,
        val verdictTa: String,
        /** Houses each deciding-cusp Sub Lord signifies (Devaraj effective
         *  links of that graha), 0.8.23 — empty when built by older code. */
        val maleCsl7Houses: List<Int> = emptyList(),
        val femaleCsl7Houses: List<Int> = emptyList(),
        val maleCsl5Houses: List<Int> = emptyList(),
        val femaleCsl5Houses: List<Int> = emptyList(),
        val maleCsl11Houses: List<Int> = emptyList(),
        val femaleCsl11Houses: List<Int> = emptyList(),
        /** Expanded plain-language Punarpu explanation, both languages. */
        val punarpuNoteEn: String = "",
        val punarpuNoteTa: String = ""
    ) {
        fun punarpuNote(tamil: Boolean): String = if (tamil) punarpuNoteTa else punarpuNoteEn
    }

    private fun cslOf(
        r: com.universalrp.rpastrology.engine.ChartResult, house: Int
    ): Graha = SubLordTable.subLordOf(r.cuspsSidereal[house - 1]).lord

    /**
     * Punarpu Dosham = the Moon-Saturn Punarphoo link, reusing the
     * exact Marriage-engine detector (owner 0.7.9) so KP Porutham
     * and the Marriage prediction/PDF always agree 100%.
     */
    private fun punarpu(r: com.universalrp.rpastrology.engine.ChartResult): Boolean =
        KpSignificatorEngine.hasPunarphoo(r)

    private fun marriageAlignedYears(
        r: com.universalrp.rpastrology.engine.ChartResult,
        settings: com.universalrp.rpastrology.engine.AstrologySettings,
        from: java.time.Instant
    ): Set<Int> {
        val sigByPlanet = HashMap<Graha, MutableSet<Int>>()
        for (hs in KpSignificatorEngine.houseSignificators(r)) {
            for (g in hs.levelA + hs.levelB + hs.levelC + hs.levelD) {
                sigByPlanet.getOrPut(g) { mutableSetOf() }.add(hs.house)
            }
        }
        val birth = r.input.localDateTime.atZone(r.input.zoneId).toInstant()
        val years = mutableSetOf<Int>()
        var cursor = from
        val end = from.plusSeconds((365L * 5 * 86400L))
        while (cursor.isBefore(end)) {
            val chain = Vimshottari.runningChain(
                birth, r.moon.siderealLon, cursor, levels = 3, yearDays = settings.yearDays
            )
            val sig = chain.flatMap { sigByPlanet[it.lord].orEmpty() }.toSet()
            if (sig.intersect(setOf(2, 7, 11)).size >= 2) {
                years += cursor.atZone(r.input.zoneId).year
            }
            cursor = cursor.plusSeconds(30L * 86400L)
        }
        return years
    }

    fun kpReport(
        male: com.universalrp.rpastrology.engine.ChartResult,
        female: com.universalrp.rpastrology.engine.ChartResult,
        settings: com.universalrp.rpastrology.engine.AstrologySettings =
            com.universalrp.rpastrology.engine.AstrologySettings.DEFAULT
    ): KpReport {
        val punMale = punarpu(male)
        val punFemale = punarpu(female)
        val now = java.time.Instant.now()
        val maleYears = marriageAlignedYears(male, settings, now)
        val femaleYears = marriageAlignedYears(female, settings, now)
        val bothYears = maleYears.intersect(femaleYears).sorted()
        val punTextEn = when {
            punMale && punFemale -> "Punarphoo dosha (Moon-Saturn) is present in BOTH charts."
            punMale -> "Punarphoo dosha (Moon-Saturn) is present in the male chart only."
            punFemale -> "Punarphoo dosha (Moon-Saturn) is present in the female chart only."
            else -> "No Punarphoo dosha (Moon-Saturn) in either chart."
        }
        val punTextTa = when {
            punMale && punFemale -> "புனர்பூ தோஷம் (சந்திரன்-சனி) இரு ஜாதகங்களிலும் உள்ளது."
            punMale -> "புனர்பூ தோஷம் (சந்திரன்-சனி) ஆண் ஜாதகத்தில் மட்டும் உள்ளது."
            punFemale -> "புனர்பூ தோஷம் (சந்திரன்-சனி) பெண் ஜாதகத்தில் மட்டும் உள்ளது."
            else -> "இரு ஜாதகங்களிலும் புனர்பூ தோஷம் (சந்திரன்-சனி) இல்லை."
        }
        val syncEn = if (bothYears.isEmpty())
            "No strongly synchronised marriage-dasha year in the next 5 years."
        else
            "Both dashas favour marriage in: " + bothYears.joinToString(", ")
        val syncTa = if (bothYears.isEmpty())
            "அடுத்த 5 ஆண்டுகளில் இரு தசைகளும் வலுவாகப் பொருந்தும் ஆண்டு இல்லை."
        else
            "இரு தசைகளும் திருமணத்திற்குச் சாதகமான ஆண்டுகள்: " + bothYears.joinToString(", ")
        fun housesOf(
            r: com.universalrp.rpastrology.engine.ChartResult, house: Int
        ): List<Int> {
            val graha = cslOf(r, house)
            return KpSignificatorEngine.planetLinks(r)
                .firstOrNull { it.planet == graha }
                ?.effectiveLinks.orEmpty()
        }
        val (punNoteEn, punNoteTa) = punarpuExplanation(punMale, punFemale, bothYears.isNotEmpty())
        return KpReport(
            maleCsl7 = cslOf(male, 7),
            femaleCsl7 = cslOf(female, 7),
            maleCsl5 = cslOf(male, 5),
            femaleCsl5 = cslOf(female, 5),
            maleCsl11 = cslOf(male, 11),
            femaleCsl11 = cslOf(female, 11),
            punarpuMale = punMale,
            punarpuFemale = punFemale,
            syncWindowsEn = bothYears.map { it.toString() },
            syncWindowsTa = bothYears.map { it.toString() },
            verdictEn = "$punTextEn $syncEn",
            verdictTa = "$punTextTa $syncTa",
            maleCsl7Houses = housesOf(male, 7),
            femaleCsl7Houses = housesOf(female, 7),
            maleCsl5Houses = housesOf(male, 5),
            femaleCsl5Houses = housesOf(female, 5),
            maleCsl11Houses = housesOf(male, 11),
            femaleCsl11Houses = housesOf(female, 11),
            punarpuNoteEn = punNoteEn,
            punarpuNoteTa = punNoteTa
        )
    }

    // ------------------------------------------------------------------
    // Plain-language bilingual explanations + Overall verdict (0.8.23).
    // Pure synthesis over the reports above — no calculation changes:
    // every number shown here already exists in match/stellar/kpReport.
    // ------------------------------------------------------------------

    /** Unambiguous Rajju header. Never a bare yes/no beside "Vedha". */
    fun rajjuLabel(rajjuMet: Boolean, tamil: Boolean): String =
        if (tamil) {
            if (rajjuMet) "ரஜ்ஜு பொருத்தம் உண்டு" else "ரஜ்ஜு தோஷம்"
        } else {
            if (rajjuMet) "Rajju OK" else "Same Rajju"
        }

    /** Unambiguous Vedha header: `vedhaMet == true` means NO vedha. */
    fun vedhaLabel(vedhaMet: Boolean, tamil: Boolean): String =
        if (tamil) {
            if (vedhaMet) "வேத தோஷம் இல்லை" else "வேத தோஷம் உள்ளது"
        } else {
            if (vedhaMet) "No Vedha" else "Vedha Present"
        }

    /** One-line gate summary used in cards and PDF (both languages). */
    fun gatesLine(report: Report, tamil: Boolean): String =
        "${rajjuLabel(report.rajjuMet, tamil)} · ${vedhaLabel(report.vedhaMet, tamil)}"

    /**
     * Practical note for the 10-porutham box: a missed non-critical
     * porutham is an adjustment point, not a rejection, when the two
     * critical gates (Rajju, Vedha) both pass.
     */
    fun tenPoruthamPracticalNote(report: Report, tamil: Boolean): String {
        val missed = report.rows.filter { it.status == Status.MISMATCH && !it.critical }
        return if (tamil) {
            if (!report.rajjuMet || !report.vedhaMet) {
                "ரஜ்ஜு/வேதம் என்ற முக்கிய வாயில்களில் ஒன்று தடைப்படுகிறது — பாரம்பரிய எச்சரிக்கை உண்டு; முடிவெடுக்கும் முன் அனுபவம் வாய்ந்த ஜோதிடருடன் கலந்தாலோசிக்கவும்."
            } else if (missed.isEmpty()) {
                "முக்கிய வாயில்களும் (ரஜ்ஜு, வேதம்) மற்ற பொருத்தங்களும் பொருந்துகின்றன — 10-பொருத்த அடிப்படை வலுவானது."
            } else {
                "ரஜ்ஜு, வேதம் இரண்டும் பொருந்திய நிலையில், ${
                    missed.joinToString(", ") { it.nameTa }
                } போன்ற பொருத்தங்கள் சரிசெய்ய வேண்டிய இடங்களே தவிர நிராகரிப்புக்குக் காரணம் அல்ல — புரிதலும் பொறுமையும் போதும்."
            }
        } else {
            if (!report.rajjuMet || !report.vedhaMet) {
                "One of the critical gates (Rajju / Vedha) is blocked — tradition urges caution; consult an experienced astrologer before deciding."
            } else if (missed.isEmpty()) {
                "The critical gates (Rajju, Vedha) and every other porutham match — the 10-porutham base is strong."
            } else {
                "With Rajju and Vedha both passing, misses such as ${
                    missed.joinToString(", ") { it.nameEn }
                } are adjustment points, not a rejection — understanding and patience cover them."
            }
        }
    }

    /** What a sign-to-sign house distance means in plain words. */
    fun houseDistanceMeaning(count: Int, tamil: Boolean): String {
        val c = count.coerceIn(1, 12)
        return if (tamil) {
            when (c) {
                1 -> "1-ஆம் இடம் (அதே ராசி): இருவரும் ஒரே அடிப்படை மனநிலையில் — நெருக்கம் அதிகம், ஆனால் தனித்தன்மையை மதிக்க வேண்டும்."
                3, 11 -> "$c-ஆம் இடம் (உபசயம்): வளர்ச்சி நிலை — முயற்சிக்கு ஆதரவும் முன்னேற்றமும் உண்டு."
                4, 10 -> "$c-ஆம் இடம் (கேந்திரம்): நடைமுறை நிலைத்தன்மை — வீடு, வேலை, பொறுப்புகளில் ஒத்துழைப்பு நன்றாக வேலை செய்யும்."
                5, 9 -> "$c-ஆம் இடம் (திரிகோணம்): அதிர்ஷ்ட இணக்கம் — அன்பு, நம்பிக்கை, பாக்கிய ஆதரவு இயல்பாக அமையும்."
                7 -> "7-ஆம் இடம் (எதிரெதிர்): நேருக்கு நேர் துணை நிலை — ஈர்ப்பு வலுவாக இருக்கும்; ஒருவருக்கொருவர் கண்ணாடி போல் பிரதிபலிப்பார்கள்."
                6, 8 -> "$c-ஆம் இடம் (ஷடாஷ்டகம்): சரிசெய்தல் தேவை — மனப்பான்மை, வேகம், எதிர்பார்ப்புகளில் உராய்வு வரலாம்; உரையாடல் அவசியம்."
                else -> "$c-ஆம் இடம்: சரிசெய்தல் தேவை — பழக்க வழக்கங்களையும் செலவு/இயல்பு வேகத்தையும் புரிந்துகொள்ள நேரம் எடுக்கும்."
            }
        } else {
            when (c) {
                1 -> "1st (same sign): both start from a similar mindset — close understanding, provided each respects the other's individuality."
                3, 11 -> "$c-th (upachaya): a growth position — effort gets support and progress comes steadily."
                4, 10 -> "$c-th (kendra): practical stability — cooperation works well around home, work and responsibilities."
                5, 9 -> "$c-th (trine/trikona): fortune harmony — affection, trust and luck flow naturally."
                7 -> "7th (opposite): face-to-face partnership — strong attraction; each mirrors the other, for better and worse."
                6, 8 -> "$c-th (shadashtaka): adjustment needed — friction can arise in temperament, pace and expectations; conversation is essential."
                else -> "$c-th: adjustment needed — habits and pace of spending/living take time to understand each other."
            }
        }
    }

    /** Element (tatwa) pair meaning, plain words. */
    fun elementPairMeaning(
        a: PanchangamEngine.Tatwa, b: PanchangamEngine.Tatwa, tamil: Boolean
    ): String {
        fun n(t: PanchangamEngine.Tatwa): String = t.name(tamil)
        if (a == b) {
            return if (tamil) {
                "இருவரும் ${n(a)} தத்துவம் — இயல்பும் வேகமும் ஒத்திருக்கும்; பரஸ்பரம் எளிதில் புரிந்துகொள்வார்கள்."
            } else {
                "Both ${n(a)} — similar temperament and pace; they tend to understand each other easily."
            }
        }
        return if (tamil) {
            when (setOf(a, b)) {
                setOf(PanchangamEngine.Tatwa.FIRE, PanchangamEngine.Tatwa.AIR) ->
                    "நெருப்பு/காற்று இணை — உற்சாகமும் பேச்சும் வேகமாகப் பற்றும்; காற்று நெருப்பை வளர்க்கும் போல் உற்சாகம் பெருகும்."
                setOf(PanchangamEngine.Tatwa.EARTH, PanchangamEngine.Tatwa.WATER) ->
                    "நிலம்/நீர் இணை — நீர் நிலத்தை வளப்படுத்துவது போல் அமைதியும் நிலைத்தன்மையும் ஒருவருக்கொருவர் ஆதரவாக அமையும்."
                setOf(PanchangamEngine.Tatwa.FIRE, PanchangamEngine.Tatwa.EARTH) ->
                    "நெருப்பு/நிலம் இணை — வேகமும் நிதானமும் சேரும்; ஒருவர் தூண்ட, மற்றவர் நடைமுறைப்படுத்துவது போல் சமநிலை வரும்."
                setOf(PanchangamEngine.Tatwa.AIR, PanchangamEngine.Tatwa.WATER) ->
                    "காற்று/நீர் இணை — எண்ணங்களும் உணர்வுகளும் கலந்து ஓடும்; பேச்சும் அன்பும் இணைந்து பயணிக்கும்."
                setOf(PanchangamEngine.Tatwa.FIRE, PanchangamEngine.Tatwa.WATER) ->
                    "நெருப்பு/நீர் இணை — தீவிரமான ஈர்ப்பு உண்டாகும்; ஆனால் நீராவி போல் உணர்வுகள் வேகமாக மாறவும் கூடும் — நிதானம் தேவை."
                else -> "காற்று/நிலம் இணை — எண்ண வேகமும் நடைமுறை நிதானமும் சேரும்; யோசனையைச் செயலாக்க உதவும்."
            }
        } else {
            when (setOf(a, b)) {
                setOf(PanchangamEngine.Tatwa.FIRE, PanchangamEngine.Tatwa.AIR) ->
                    "Fire/Air pair — enthusiasm and talk catch fire quickly; like air feeding flame, excitement grows on contact."
                setOf(PanchangamEngine.Tatwa.EARTH, PanchangamEngine.Tatwa.WATER) ->
                    "Earth/Water pair — as water enriches soil, calm and stability quietly support each other."
                setOf(PanchangamEngine.Tatwa.FIRE, PanchangamEngine.Tatwa.EARTH) ->
                    "Fire/Earth pair — speed meets steadiness; one sparks the idea, the other makes it practical."
                setOf(PanchangamEngine.Tatwa.AIR, PanchangamEngine.Tatwa.WATER) ->
                    "Air/Water pair — thoughts and feelings flow together; conversation and affection travel hand in hand."
                setOf(PanchangamEngine.Tatwa.FIRE, PanchangamEngine.Tatwa.WATER) ->
                    "Fire/Water pair — intense attraction, but feelings can shift like steam; steadiness matters."
                else -> "Air/Earth pair — quick thinking meets practical patience; ideas are helped into action."
            }
        }
    }

    data class StellarExplanation(
        val lagnaMaleToFemaleEn: String, val lagnaMaleToFemaleTa: String,
        val lagnaFemaleToMaleEn: String, val lagnaFemaleToMaleTa: String,
        val starMaleToFemaleEn: String, val starMaleToFemaleTa: String,
        val starFemaleToMaleEn: String, val starFemaleToMaleTa: String,
        val lagnaElementEn: String, val lagnaElementTa: String,
        val moonElementEn: String, val moonElementTa: String,
        val summaryEn: String, val summaryTa: String
    )

    fun stellarExplanation(st: StellarReport): StellarExplanation {
        val lagnaFavMF = countFavourable(st.lagnaCountMaleToFemale)
        val lagnaFavFM = countFavourable(st.lagnaCountFemaleToMale)
        val starFavMF = countFavourable(st.starCountMaleToFemale)
        val starFavFM = countFavourable(st.starCountFemaleToMale)
        val lagnaElements = elementPairMeaning(
            PanchangamEngine.tatwaOfSign(st.maleLagnaSign),
            PanchangamEngine.tatwaOfSign(st.femaleLagnaSign), false
        )
        val lagnaElementsTa = elementPairMeaning(
            PanchangamEngine.tatwaOfSign(st.maleLagnaSign),
            PanchangamEngine.tatwaOfSign(st.femaleLagnaSign), true
        )
        val moonElements = elementPairMeaning(
            PanchangamEngine.tatwaOfSign(st.maleMoonSign),
            PanchangamEngine.tatwaOfSign(st.femaleMoonSign), false
        )
        val moonElementsTa = elementPairMeaning(
            PanchangamEngine.tatwaOfSign(st.maleMoonSign),
            PanchangamEngine.tatwaOfSign(st.femaleMoonSign), true
        )
        val favCount = listOf(lagnaFavMF, lagnaFavFM, starFavMF, starFavFM).count { it }
        val summaryEn = buildString {
            append("Lagna distance ${st.lagnaCountMaleToFemale}/${st.lagnaCountFemaleToMale} and star (Moon) distance ${st.starCountMaleToFemale}/${st.starCountFemaleToMale}: $favCount of 4 counts are supportive. ")
            append(
                when {
                    starFavMF && starFavFM && !(lagnaFavMF && lagnaFavFM) ->
                        "The Moon-star harmony is the stronger thread here — emotional understanding can carry the pair even where Lagna temperament needs conscious adjustment."
                    lagnaFavMF && lagnaFavFM && starFavMF && starFavFM ->
                        "Both Lagna and star support each other in both directions — outer lifestyle and inner Moon temperament pull the same way."
                    !lagnaFavMF && !lagnaFavFM && !starFavMF && !starFavFM ->
                        "Both Lagna and star distances ask for adjustment — this is a 'work at it' pairing rather than an effortless one."
                    else ->
                        "Support is one-sided: whichever direction is favourable shows where the couple's natural ease lies, and the other direction is where patience must be practised."
                }
            )
        }
        val summaryTa = buildString {
            append("லக்ன இடைவெளி ${st.lagnaCountMaleToFemale}/${st.lagnaCountFemaleToMale}, நட்சத்திர (சந்திரன்) இடைவெளி ${st.starCountMaleToFemale}/${st.starCountFemaleToMale}: 4 எண்ணிக்கைகளில் $favCount ஆதரவானவை. ")
            append(
                when {
                    starFavMF && starFavFM && !(lagnaFavMF && lagnaFavFM) ->
                        "இங்கு சந்திர-நட்சத்திர இணக்கமே வலுவான இழை — லக்ன மனப்பான்மையில் சரிசெய்தல் தேவைப்பட்டாலும் உணர்வுப் புரிதல் இருவரையும் இணைக்கும்."
                    lagnaFavMF && lagnaFavFM && starFavMF && starFavFM ->
                        "லக்னமும் நட்சத்திரமும் இரு திசைகளிலும் ஆதரவாக உள்ளன — வெளிப்புற வாழ்க்கை முறையும் உள் மனநிலையும் ஒரே திசையில் இழுக்கின்றன."
                    !lagnaFavMF && !lagnaFavFM && !starFavMF && !starFavFM ->
                        "லக்னமும் நட்சத்திர இடைவெளியும் சரிசெய்தல் கேட்கின்றன — எளிதான இணை அல்ல, முயற்சி தேவைப்படும் இணை."
                    else ->
                        "ஆதரவு ஒருபக்கம்: சாதகமான திசை இயல்பான எளிமை எங்கே உள்ளது எனக்காட்டும்; மற்ற திசையில் பொறுமை பயிற்சி செய்ய வேண்டும்."
                }
            )
        }
        return StellarExplanation(
            lagnaMaleToFemaleEn = houseDistanceMeaning(st.lagnaCountMaleToFemale, false),
            lagnaMaleToFemaleTa = houseDistanceMeaning(st.lagnaCountMaleToFemale, true),
            lagnaFemaleToMaleEn = houseDistanceMeaning(st.lagnaCountFemaleToMale, false),
            lagnaFemaleToMaleTa = houseDistanceMeaning(st.lagnaCountFemaleToMale, true),
            starMaleToFemaleEn = houseDistanceMeaning(st.starCountMaleToFemale, false),
            starMaleToFemaleTa = houseDistanceMeaning(st.starCountMaleToFemale, true),
            starFemaleToMaleEn = houseDistanceMeaning(st.starCountFemaleToMale, false),
            starFemaleToMaleTa = houseDistanceMeaning(st.starCountFemaleToMale, true),
            lagnaElementEn = lagnaElements, lagnaElementTa = lagnaElementsTa,
            moonElementEn = moonElements, moonElementTa = moonElementsTa,
            summaryEn = summaryEn, summaryTa = summaryTa
        )
    }

    /** House numbers (1..12) mentioned in an effective-links string. */
    fun houseNumbersOf(text: String): List<Int> =
        Regex("\\d+").findAll(text).mapNotNull { it.value.toIntOrNull() }
            .filter { it in 1..12 }.toList()

    private fun houseBalance(houses: List<Int>): Pair<Int, Int> =
        houses.count { it in setOf(2, 5, 7, 11) } to houses.count { it in setOf(6, 8, 12) }

    fun blessingsTakeaway(st: StellarReport, tamil: Boolean): String {
        val maleHouses = st.blessings.flatMap { houseNumbersOf(it.maleHouses) }
        val femaleHouses = st.blessings.flatMap { houseNumbersOf(it.femaleHouses) }
        val (mSup, mStrain) = houseBalance(maleHouses)
        val (fSup, fStrain) = houseBalance(femaleHouses)
        fun side(sup: Int, strain: Int, whoEn: String, whoTa: String): String =
            if (tamil) {
                when {
                    sup > strain -> "$whoTa: ஆதரவு பாவங்கள் (2,5,7,11) $sup இடங்களில், அழுத்த பாவங்கள் (6,8,12) $strain இடங்களில் — பொதுவாகச் சாதகமான ஆதரவு."
                    strain > sup -> "$whoTa: அழுத்த பாவங்கள் (6,8,12) $strain இடங்களில், ஆதரவு பாவங்கள் $sup இடங்களில் — சரிசெய்தலும் பொறுமையும் தேவை."
                    sup == 0 && strain == 0 -> "$whoTa: குறிப்பிடத்தக்க ஆதரவு/அழுத்த இணைப்புகள் தெளிவாக இல்லை — நடுநிலை."
                    else -> "$whoTa: ஆதரவும் அழுத்தமும் ($sup / $strain) சமமாக — கலவையான பலன்."
                }
            } else {
                when {
                    sup > strain -> "$whoEn: supportive houses (2,5,7,11) appear $sup time(s) against strain houses (6,8,12) $strain — generally favourable support."
                    strain > sup -> "$whoEn: strain houses (6,8,12) appear $strain time(s) against supportive houses $sup — adjustment and patience are needed."
                    sup == 0 && strain == 0 -> "$whoEn: no clear supportive/strain links stand out — neutral."
                    else -> "$whoEn: support and strain are balanced ($sup / $strain) — mixed results."
                }
            }
        return side(mSup, mStrain, "Groom", "மணமகன்") + " " +
            side(fSup, fStrain, "Bride", "மணமகள்")
    }

    data class RelationshipExplanation(
        val mixedMale: List<Graha>,
        val mixedFemale: List<Graha>,
        val headerEn: String,
        val headerTa: String,
        val takeawayEn: String,
        val takeawayTa: String
    ) {
        fun header(tamil: Boolean): String = if (tamil) headerTa else headerEn
        fun takeaway(tamil: Boolean): String = if (tamil) takeawayTa else takeawayEn
    }

    fun relationshipExplanation(st: StellarReport): RelationshipExplanation {
        val mixedMale = st.rel579Male.intersect(st.rel6812Male.toSet()).toList()
        val mixedFemale = st.rel579Female.intersect(st.rel6812Female.toSet()).toList()
        fun names(list: List<Graha>, tamil: Boolean): String =
            list.joinToString(", ") { it.name(tamil) }.ifBlank { if (tamil) "இல்லை" else "none" }
        fun takeaway(tamil: Boolean): String {
            fun side(support: List<Graha>, strain: List<Graha>, whoEn: String, whoTa: String): String =
                if (tamil) {
                    when {
                        support.size > strain.size -> "$whoTa: 5-7-11 கிரகங்கள் (${support.size}) அதிகம் — அன்பும் திருமண உறுதியும் மேலோங்கும்."
                        strain.size > support.size -> "$whoTa: 6-8-12 கிரகங்கள் (${strain.size}) அதிகம் — கருத்து வேறுபாட்டைப் பேசித் தீர்க்க வேண்டியிருக்கும்."
                        support.isEmpty() && strain.isEmpty() -> "$whoTa: இரு தொகுதிகளிலும் கிரகங்கள் இல்லை — நடுநிலை."
                        else -> "$whoTa: 5-7-11-ம் 6-8-12-ம் சமமாக (${support.size}) — கலவையான போக்கு."
                    }
                } else {
                    when {
                        support.size > strain.size -> "$whoEn: more 5-7-11 grahas (${support.size}) — love and marriage stability lead."
                        strain.size > support.size -> "$whoEn: more 6-8-12 grahas (${strain.size}) — differences will need to be talked through."
                        support.isEmpty() && strain.isEmpty() -> "$whoEn: neither set is populated — neutral."
                        else -> "$whoEn: 5-7-11 and 6-8-12 are equal (${support.size}) — a mixed tendency."
                    }
                }
            val m = side(st.rel579Male, st.rel6812Male, "Groom", "மணமகன்")
            val f = side(st.rel579Female, st.rel6812Female, "Bride", "மணமகள்")
            val mixedNote = if (tamil) {
                val parts = mutableListOf<String>()
                if (mixedMale.isNotEmpty()) parts += "மணமகனில் ${names(mixedMale, true)} இரு தொகுதிகளிலும் வருகிறது"
                if (mixedFemale.isNotEmpty()) parts += "மணமகளில் ${names(mixedFemale, true)} இரு தொகுதிகளிலும் வருகிறது"
                if (parts.isEmpty()) "" else " கலவை: " + parts.joinToString("; ") + " — ஒரே கிரகம் ஆதரவும் அழுத்தமும் தரும்; பலன் கலவையாக இருக்கும்."
            } else {
                val parts = mutableListOf<String>()
                if (mixedMale.isNotEmpty()) parts += "Groom's ${names(mixedMale, false)} appear(s) in both sets"
                if (mixedFemale.isNotEmpty()) parts += "Bride's ${names(mixedFemale, false)} appear(s) in both sets"
                if (parts.isEmpty()) "" else " Mixed: " + parts.joinToString("; ") + " — the same graha gives both support and strain, so results are mixed."
            }
            return m + " " + f + mixedNote
        }
        return RelationshipExplanation(
            mixedMale = mixedMale,
            mixedFemale = mixedFemale,
            headerEn = "5-7-11 = love, marriage, fulfilment · 6-8-12 = differences, obstacles, separation pressure",
            headerTa = "5-7-11 = அன்பு, திருமணம், மனநிறைவு · 6-8-12 = கருத்து வேறுபாடு, தடை, பிரிவு அழுத்தம்",
            takeawayEn = takeaway(false),
            takeawayTa = takeaway(true)
        )
    }

    /** Role of a deciding-cusp Sub Lord in marriage matching. */
    fun cslRole(house: Int, tamil: Boolean): String =
        if (tamil) {
            when (house) {
                7 -> "7ஆம் பாவ உபநாதன் — திருமண உறுதி"
                5 -> "5ஆம் பாவ உபநாதன் — காதல் & குழந்தைகள்"
                11 -> "11ஆம் பாவ உபநாதன் — ஆசை நிறைவேற்றம்"
                else -> "உபநாதன்"
            }
        } else {
            when (house) {
                7 -> "7th CSL — marriage stability"
                5 -> "5th CSL — love & children"
                11 -> "11th CSL — fulfilment of desires"
                else -> "Cusp Sub Lord"
            }
        }

    /** Whether a CSL's signified houses support or challenge marriage. */
    fun cslAssessment(houses: List<Int>, tamil: Boolean): String {
        val (sup, strain) = houseBalance(houses)
        val listText = houses.joinToString(", ").ifBlank { if (tamil) "—" else "—" }
        return if (tamil) {
            when {
                houses.isEmpty() -> "குறிப்பிடும் பாவங்கள்: — (தெளிவான இணைப்பு இல்லை)"
                sup > 0 && strain == 0 -> "குறிப்பிடும் பாவங்கள்: $listText — திருமணத்தை ஆதரிக்கும் (2,5,7,11)."
                strain > 0 && sup == 0 -> "குறிப்பிடும் பாவங்கள்: $listText — சவால்களைக் கொண்டுவரும் (6,8,12)."
                sup > 0 && strain > 0 -> "குறிப்பிடும் பாவங்கள்: $listText — கலவை: ஆதரவும் ($sup) சவாலும் ($strain) உண்டு."
                else -> "குறிப்பிடும் பாவங்கள்: $listText — நடுநிலை."
            }
        } else {
            when {
                houses.isEmpty() -> "Signifies: — (no clear link)"
                sup > 0 && strain == 0 -> "Signifies $listText — supports marriage (2,5,7,11)."
                strain > 0 && sup == 0 -> "Signifies $listText — brings challenges (6,8,12)."
                sup > 0 && strain > 0 -> "Signifies $listText — mixed: support ($sup) and challenge ($strain)."
                else -> "Signifies $listText — neutral."
            }
        }
    }

    /** Expanded Moon–Saturn Punarphoo explanation, both languages. */
    fun punarpuExplanation(
        punarpuMale: Boolean, punarpuFemale: Boolean, hasSyncYears: Boolean
    ): Pair<String, String> {
        val en = buildString {
            append("Punarpu Dosham (Moon–Saturn Punarphoo): the Moon and Saturn are linked in the chart, which traditionally brings a pause — rethinking, delay or a second look before marriage rather than proceeding at first impulse. ")
            append(
                when {
                    punarpuMale && punarpuFemale ->
                        "It is present in BOTH charts (mutual Punarpu). Paradoxically this balances better than a one-sided link: both partners carry the same 'pause and reconsider' quality, so neither feels rushed by the other and the mismatch tends to cancel out."
                    punarpuMale || punarpuFemale ->
                        "It is present in ONE chart only (one-sided Punarpu). The partner with the link may hesitate, delay or rethink at decision time while the other is ready — this gap needs conscious handling, mainly patience and clear timing."
                    else ->
                        "It is absent in both charts — no Moon–Saturn hesitation delay is indicated."
                }
            )
            append(
                if (hasSyncYears) " The coming years also show dasha periods favouring marriage for both partners (see the favourable years above) — using such a window softens the delay."
                else " No strongly synchronised marriage-dasha year appears in the next 5 years — a wider timing check (Muhurtham) is advisable when the time comes."
            )
        }
        val ta = buildString {
            append("புனர்பூ தோஷம் (சந்திரன்–சனி புனர்பூ): ஜாதகத்தில் சந்திரனும் சனியும் இணைந்துள்ளன — பாரம்பரியமாக இது முதல் உந்துதலில் முடிவெடுக்காமல், மீண்டும் யோசித்தல், தாமதம், இரண்டாம் பார்வை போன்ற இடைவெளியைக் கொண்டுவரும். ")
            append(
                when {
                    punarpuMale && punarpuFemale ->
                        "இது இரு ஜாதகங்களிலும் உள்ளது (பரஸ்பர புனர்பூ). முரணாகத் தோன்றினாலும் இது ஒருபக்க இணைப்பை விடச் சமநிலையானது: இருவரிடமும் அதே 'யோசித்து முடிவெடுக்கும்' தன்மை உள்ளதால் ஒருவர் மற்றவரை அவசரப்படுத்த மாட்டார்; பொருந்தாமை பெரும்பாலும் சரிசெய்யப்படுகிறது."
                    punarpuMale || punarpuFemale ->
                        "இது ஒரு ஜாதகத்தில் மட்டும் உள்ளது (ஒருபக்க புனர்பூ). இணைப்புள்ளவர் முடிவு நேரத்தில் தயங்கவோ தாமதிக்கவோ கூடும், மற்றவர் தயாராக இருப்பார் — இந்த இடைவெளியைப் பொறுமையாலும் தெளிவான நேரத் திட்டத்தாலும் கையாள வேண்டும்."
                    else ->
                        "இரு ஜாதகங்களிலும் இது இல்லை — சந்திரன்–சனி தயக்கத் தாமதம் குறிக்கப்படவில்லை."
                }
            )
            append(
                if (hasSyncYears) " வரும் ஆண்டுகளில் இருவருக்கும் திருமணத்திற்குச் சாதகமான தசைக் காலங்களும் காணப்படுகின்றன (மேலே உள்ள சாதக ஆண்டுகள்) — அத்தகைய காலத்தைப் பயன்படுத்துவது தாமதத்தை மென்மையாக்கும்."
                else " அடுத்த 5 ஆண்டுகளில் இரு தசைகளும் வலுவாக ஒத்துப்போகும் ஆண்டு காணப்படவில்லை — நேரம் வரும்போது விரிவான முகூர்த்தச் சரிபார்ப்பு நல்லது."
            )
        }
        return en to ta
    }

    enum class OverallVerdictKind { STRONG, MODERATE, CAUTION }

    data class OverallSummary(
        val verdict: OverallVerdictKind,
        val verdictEn: String,
        val verdictTa: String,
        val score: Double,
        val rajjuMet: Boolean,
        val vedhaMet: Boolean,
        val stellarFavourableCount: Int,
        val punarpuMale: Boolean,
        val punarpuFemale: Boolean,
        val strengthsEn: List<String>,
        val strengthsTa: List<String>,
        val watchoutsEn: List<String>,
        val watchoutsTa: List<String>,
        val interpretationEn: String,
        val interpretationTa: String
    ) {
        fun verdict(tamil: Boolean): String = if (tamil) verdictTa else verdictEn
        /** Bilingual badge exactly as specified: `Tamil / English`. */
        val verdictBilingual: String get() = "$verdictTa / $verdictEn"
        fun strengths(tamil: Boolean): List<String> = if (tamil) strengthsTa else strengthsEn
        fun watchouts(tamil: Boolean): List<String> = if (tamil) watchoutsTa else watchoutsEn
        fun interpretation(tamil: Boolean): String =
            if (tamil) interpretationTa else interpretationEn
    }

    /**
     * One verdict synthesizing all five boxes. [stellar]/[kp] may be null
     * (PDF 10-porutham page) — the verdict then rests on the 10 poruthams
     * alone and says so in the interpretation.
     */
    fun overallSummary(
        ten: Report,
        stellar: StellarReport?,
        kp: KpReport?
    ): OverallSummary {
        val criticalFail = !ten.rajjuMet || !ten.vedhaMet
        val counts = stellar?.let {
            listOf(
                it.lagnaCountMaleToFemale, it.lagnaCountFemaleToMale,
                it.starCountMaleToFemale, it.starCountFemaleToMale
            )
        }.orEmpty()
        val favCount = counts.count { countFavourable(it) }
        val punMale = kp?.punarpuMale == true
        val punFemale = kp?.punarpuFemale == true
        val oneSidedPunarpu = punMale xor punFemale
        val missedNonCritical = ten.rows.filter { it.status == Status.MISMATCH && !it.critical }

        val verdict = when {
            criticalFail -> OverallVerdictKind.CAUTION
            ten.totalScore >= 8.0 && stellar != null && favCount >= 3 && !oneSidedPunarpu ->
                OverallVerdictKind.STRONG
            ten.totalScore >= 8.0 && stellar == null -> OverallVerdictKind.STRONG
            ten.totalScore < 5.0 -> OverallVerdictKind.CAUTION
            ten.totalScore < 6.0 && stellar != null && favCount <= 1 -> OverallVerdictKind.CAUTION
            else -> OverallVerdictKind.MODERATE
        }
        val (verdictEn, verdictTa) = when (verdict) {
            OverallVerdictKind.STRONG -> "Strong Match" to "சிறந்த பொருத்தம்"
            OverallVerdictKind.MODERATE ->
                "Moderate Match — Review Cautions" to "நடுத்தர பொருத்தம் (கவனிக்க வேண்டியவை உண்டு)"
            OverallVerdictKind.CAUTION -> "Caution Advised" to "பொருத்தம் குறைவு"
        }

        val strengthsEn = mutableListOf<String>()
        val strengthsTa = mutableListOf<String>()
        fun addPair(en: String, ta: String) { strengthsEn += en; strengthsTa += ta }
        val scoreText = if (ten.totalScore % 1.0 == 0.0) ten.totalScore.toInt().toString()
            else "%.1f".format(ten.totalScore)
        if (ten.totalScore >= 7.0) addPair(
            "10-Porutham score $scoreText/10 — the traditional base is ${if (ten.totalScore >= 8.0) "strong" else "above average"}",
            "10-பொருத்த மதிப்பெண் $scoreText/10 — பாரம்பரிய அடிப்படை ${if (ten.totalScore >= 8.0) "வலுவானது" else "சராசரிக்கு மேலானது"}"
        )
        if (ten.rajjuMet) addPair(
            "Rajju passes — the critical marital-longevity gate is clear",
            "ரஜ்ஜு பொருத்தம் உண்டு — முக்கியமான திருமண நீள வாயில் தெளிவாக உள்ளது"
        )
        if (ten.vedhaMet) addPair(
            "No Vedha — no hidden obstruction between the two stars",
            "வேத தோஷம் இல்லை — இரு நட்சத்திரங்களுக்கும் இடையே மறைவான தடை இல்லை"
        )
        if (stellar != null) {
            val favLabels = mutableListOf<Pair<String, String>>()
            if (countFavourable(stellar.lagnaCountMaleToFemale)) favLabels +=
                "Lagna distance ${stellar.lagnaCountMaleToFemale} (groom→bride)" to "லக்ன இடைவெளி ${stellar.lagnaCountMaleToFemale} (மணமகன்→மணமகள்)"
            if (countFavourable(stellar.lagnaCountFemaleToMale)) favLabels +=
                "Lagna distance ${stellar.lagnaCountFemaleToMale} (bride→groom)" to "லக்ன இடைவெளி ${stellar.lagnaCountFemaleToMale} (மணமகள்→மணமகன்)"
            if (countFavourable(stellar.starCountMaleToFemale)) favLabels +=
                "Star (Moon) distance ${stellar.starCountMaleToFemale} (groom→bride)" to "நட்சத்திர (சந்திர) இடைவெளி ${stellar.starCountMaleToFemale} (மணமகன்→மணமகள்)"
            if (countFavourable(stellar.starCountFemaleToMale)) favLabels +=
                "Star (Moon) distance ${stellar.starCountFemaleToMale} (bride→groom)" to "நட்சத்திர (சந்திர) இடைவெளி ${stellar.starCountFemaleToMale} (மணமகள்→மணமகன்)"
            favLabels.forEach { (en, ta) -> addPair(en, ta) }
        }
        if (kp != null && punMale && punFemale) addPair(
            "Mutual Punarpu — both charts carry the same Moon–Saturn pause, so the delay quality is shared and largely balances",
            "பரஸ்பர புனர்பூ — இரு ஜாதகங்களிலும் அதே சந்திரன்–சனி இடைவெளி உள்ளதால் தாமதத் தன்மை பகிரப்பட்டுப் பெரும்பாலும் சமநிலையாகிறது"
        )
        if (kp != null && kp.syncWindowsEn.isNotEmpty()) addPair(
            "Both dashas favour marriage together in: ${kp.syncWindowsEn.joinToString(", ")}",
            "இரு தசைகளும் சேர்ந்து திருமணத்திற்குச் சாதகமான ஆண்டுகள்: ${kp.syncWindowsTa.joinToString(", ")}"
        )
        if (strengthsEn.isEmpty()) addPair(
            "No single box is strongly supportive — the pairing rests on adjustment rather than natural ease",
            "எந்தப் பெட்டியும் வலுவாக ஆதரிக்கவில்லை — இந்த இணை இயல்பான எளிமையை விடச் சரிசெய்தலில் தங்கியுள்ளது"
        )

        val watchoutsEn = mutableListOf<String>()
        val watchoutsTa = mutableListOf<String>()
        fun addWatch(en: String, ta: String) { watchoutsEn += en; watchoutsTa += ta }
        if (!ten.rajjuMet) addWatch(
            "Same Rajju — the critical longevity gate fails; tradition advises caution and a remedial consultation before deciding",
            "ரஜ்ஜு தோஷம் — முக்கிய நீள வாயில் தடைப்படுகிறது; பாரம்பரியம் எச்சரிக்கையும் முடிவுக்கு முன் ஆலோசனையும் அறிவுறுத்துகிறது"
        )
        if (!ten.vedhaMet) addWatch(
            "Vedha present — the stars obstruct each other; expect hidden obstacles to surface and plan for them",
            "வேத தோஷம் உள்ளது — நட்சத்திரங்கள் ஒருவருக்கொருவர் தடையாகின்றன; மறைவான தடைகள் வெளிப்பட வாய்ப்புண்டு, அதற்குத் திட்டமிடவும்"
        )
        if (missedNonCritical.isNotEmpty() && ten.rajjuMet && ten.vedhaMet) addWatch(
            "Non-critical misses (${missedNonCritical.joinToString(", ") { it.nameEn }}) need adjustment, not rejection",
            "முக்கியமல்லாத பொருத்தங்கள் (${missedNonCritical.joinToString(", ") { it.nameTa }}) சரிசெய்தல் தேவைப்படும் இடங்கள், நிராகரிப்புக்குக் காரணம் அல்ல"
        )
        if (stellar != null) {
            fun unfav(count: Int, kindEn: String, kindTa: String, dirEn: String, dirTa: String) {
                if (!countFavourable(count)) addWatch(
                    "$kindEn distance $count ($dirEn) is ${if (count in setOf(6, 8)) "shadashtaka" else "2/12-type"} — temperament/pace friction to handle consciously",
                    "${kindTa} இடைவெளி $count ($dirTa) ${if (count in setOf(6, 8)) "ஷடாஷ்டகம்" else "2/12 வகை"} — மனப்பான்மை/வேக உராய்வை உணர்வுடன் கையாளவும்"
                )
            }
            unfav(stellar.lagnaCountMaleToFemale, "Lagna", "லக்ன", "groom→bride", "மணமகன்→மணமகள்")
            unfav(stellar.lagnaCountFemaleToMale, "Lagna", "லக்ன", "bride→groom", "மணமகள்→மணமகன்")
            unfav(stellar.starCountMaleToFemale, "Star (Moon)", "நட்சத்திர (சந்திர)", "groom→bride", "மணமகன்→மணமகள்")
            unfav(stellar.starCountFemaleToMale, "Star (Moon)", "நட்சத்திர (சந்திர)", "bride→groom", "மணமகள்→மணமகன்")
        }
        if (kp != null && oneSidedPunarpu) addWatch(
            "One-sided Punarpu Dosham — one partner may hesitate or delay while the other is ready; discuss timing openly",
            "ஒருபக்க புனர்பூ தோஷம் — ஒருவர் தயங்கவோ தாமதிக்கவோ கூடும், மற்றவர் தயாராக இருப்பார்; நேரத்தை வெளிப்படையாகப் பேசவும்"
        )
        if (kp != null && kp.syncWindowsEn.isEmpty()) addWatch(
            "No strongly synchronised marriage-dasha year in the next 5 years — timing may need a wider Muhurtham check",
            "அடுத்த 5 ஆண்டுகளில் இரு தசைகளும் வலுவாக ஒத்துப்போகும் ஆண்டு இல்லை — நேரத்திற்கு விரிவான முகூர்த்தச் சரிபார்ப்பு தேவைப்படலாம்"
        )
        if (watchoutsEn.isEmpty()) addWatch(
            "No major watch-outs from these five boxes — the usual care in communication and timing still applies",
            "இந்த ஐந்து பெட்டிகளிலும் பெரிய எச்சரிக்கைகள் இல்லை — வழக்கமான உரையாடல், நேரக் கவனம் தொடரட்டும்"
        )

        val interpretationEn = buildString {
            append("Traditionally this pair scores $scoreText/10 with ${rajjuLabel(ten.rajjuMet, false)} and ${vedhaLabel(ten.vedhaMet, false)}. ")
            if (stellar != null) {
                append("In the stellar (KP) view, $favCount of the 4 Lagna/star distances are supportive — ")
                append(
                    when {
                        favCount == 4 -> "outer lifestyle and inner Moon temperament harmonise in both directions."
                        favCount == 0 -> "neither direction is effortless, so daily adjustment carries the match."
                        countFavourable(stellar.starCountMaleToFemale) && countFavourable(stellar.starCountFemaleToMale) ->
                            "the Moon-star bond is the supportive thread even where Lagna temperament needs work."
                        else -> "support is one-sided, showing both the natural ease and the direction needing patience."
                    }
                )
                append(" ")
            } else {
                append("The full stellar/KP boxes are in the Porutham screen; this PDF verdict rests on the 10 poruthams alone. ")
            }
            if (kp != null) {
                append(
                    when {
                        punMale && punFemale -> "KP Punarpu is mutual, so its hesitation quality is shared and broadly balances; "
                        oneSidedPunarpu -> "KP Punarpu is one-sided, so decision timing needs explicit discussion; "
                        else -> "KP shows no Punarpu delay in either chart; "
                    }
                )
                append(
                    if (kp.syncWindowsEn.isNotEmpty()) "and both dashas favour marriage together in ${kp.syncWindowsEn.joinToString(", ")}."
                    else "and no strongly synchronised dasha year appears in the next 5 years."
                )
                append(" ")
            }
            append(
                when (verdict) {
                    OverallVerdictKind.STRONG ->
                        "Practical reading: proceed with confidence, keeping ordinary communication and a good Muhurtham."
                    OverallVerdictKind.MODERATE ->
                        "Practical reading: the match is workable — name the watch-outs above early, agree how differences will be handled, and choose a supportive dasha/Muhurtham window where possible."
                    OverallVerdictKind.CAUTION ->
                        "Practical reading: tradition urges a pause — review the critical gates and watch-outs with an experienced astrologer, and weigh real-life compatibility (character, family, health, plans) before deciding."
                }
            )
        }
        val interpretationTa = buildString {
            append("பாரம்பரியமாக இந்த இணை $scoreText/10 பெறுகிறது; ${rajjuLabel(ten.rajjuMet, true)}, ${vedhaLabel(ten.vedhaMet, true)}. ")
            if (stellar != null) {
                append("ஸ்டெல்லார் (KP) பார்வையில், 4 லக்ன/நட்சத்திர இடைவெளிகளில் $favCount ஆதரவானவை — ")
                append(
                    when {
                        favCount == 4 -> "வெளி வாழ்க்கை முறையும் உள் சந்திர மனநிலையும் இரு திசைகளிலும் இணங்குகின்றன."
                        favCount == 0 -> "எந்தத் திசையும் எளிதல்ல; அன்றாடச் சரிசெய்தலே இந்த இணையைத் தாங்கும்."
                        countFavourable(stellar.starCountMaleToFemale) && countFavourable(stellar.starCountFemaleToMale) ->
                            "லக்ன மனப்பான்மையில் வேலை தேவைப்பட்டாலும் சந்திர-நட்சத்திர பிணைப்பே ஆதரவான இழை."
                        else -> "ஆதரவு ஒருபக்கம்; இயல்பான எளிமையும் பொறுமை தேவைப்படும் திசையும் இரண்டும் தெரிகின்றன."
                    }
                )
                append(" ")
            } else {
                append("முழு ஸ்டெல்லார்/KP பெட்டிகள் பொருத்தம் திரையில் உள்ளன; இந்த PDF தீர்ப்பு 10-பொருத்தங்களை மட்டுமே அடிப்படையாகக் கொண்டது. ")
            }
            if (kp != null) {
                append(
                    when {
                        punMale && punFemale -> "KP புனர்பூ பரஸ்பரமானது, எனவே அதன் தயக்கத் தன்மை பகிரப்பட்டுப் பரவலாகச் சமநிலையாகிறது; "
                        oneSidedPunarpu -> "KP புனர்பூ ஒருபக்கமானது, எனவே முடிவு நேரத்தை வெளிப்படையாகப் பேச வேண்டும்; "
                        else -> "KP-வில் இரு ஜாதகங்களிலும் புனர்பூ தாமதம் இல்லை; "
                    }
                )
                append(
                    if (kp.syncWindowsEn.isNotEmpty()) "மேலும் இரு தசைகளும் ${kp.syncWindowsTa.joinToString(", ")} இல் சேர்ந்து திருமணத்திற்குச் சாதகமாகின்றன."
                    else "அடுத்த 5 ஆண்டுகளில் வலுவாக ஒத்துப்போகும் தசை ஆண்டு காணப்படவில்லை."
                )
                append(" ")
            }
            append(
                when (verdict) {
                    OverallVerdictKind.STRONG ->
                        "நடைமுறை விளக்கம்: நம்பிக்கையுடன் முன்னேறுங்கள்; வழக்கமான உரையாடலும் நல்ல முகூர்த்தமும் போதும்."
                    OverallVerdictKind.MODERATE ->
                        "நடைமுறை விளக்கம்: இணை வேலை செய்யக்கூடியது — மேலே உள்ள எச்சரிக்கைகளை முன்னதாகவே பேசி, வேறுபாடுகளை எப்படிக் கையாள்வது என ஒப்புக்கொண்டு, முடிந்தால் ஆதரவான தசை/முகூர்த்தக் காலத்தைத் தேர்ந்தெடுங்கள்."
                    OverallVerdictKind.CAUTION ->
                        "நடைமுறை விளக்கம்: பாரம்பரியம் இடைவெளி கேட்கிறது — முக்கிய வாயில்களையும் எச்சரிக்கைகளையும் அனுபவம் வாய்ந்த ஜோதிடருடன் மீளாய்வு செய்து, நிஜ வாழ்க்கைப் பொருத்தத்தையும் (குணம், குடும்பம், உடல்நலம், திட்டங்கள்) எடைபோட்ட பின் முடிவெடுங்கள்."
                }
            )
        }
        return OverallSummary(
            verdict = verdict,
            verdictEn = verdictEn, verdictTa = verdictTa,
            score = ten.totalScore,
            rajjuMet = ten.rajjuMet, vedhaMet = ten.vedhaMet,
            stellarFavourableCount = favCount,
            punarpuMale = punMale, punarpuFemale = punFemale,
            strengthsEn = strengthsEn, strengthsTa = strengthsTa,
            watchoutsEn = watchoutsEn, watchoutsTa = watchoutsTa,
            interpretationEn = interpretationEn,
            interpretationTa = interpretationTa
        )
    }

}
