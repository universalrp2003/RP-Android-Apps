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
        val score: Double
    ) {
        fun name(tamil: Boolean): String = if (tamil) nameTa else nameEn
        fun detail(tamil: Boolean): String = if (tamil) detailTa else detailEn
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
            dEn: String, dTa: String
        ) {
            val score = when (status) {
                Status.MATCH -> 1.0
                Status.PARTIAL -> 0.5
                Status.MISMATCH -> 0.0
            }
            rows += PoruthamRow(key, en, ta, status, dEn, dTa, score)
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
            "நட்சத்திர எண்ணிக்கை $cBG / $cGB; 3, 5, 7 கெடுதலான தாரங்கள்"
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
            "${ganaG.ta} / ${ganaB.ta}"
        )

        // 3. Mahendra
        val mahendraCounts = setOf(4, 7, 10, 13, 16, 19, 22, 25)
        row(
            "mahendra", "Mahendra", "மகேந்திரம்",
            if (cBG in mahendraCounts) Status.MATCH else Status.MISMATCH,
            "Bride->groom star count $cBG" + if (cBG in mahendraCounts) " is a Mahendra count" else " is not a Mahendra count",
            "மணமகள்->மணமகன் நட்சத்திர எண்ணிக்கை $cBG" + if (cBG in mahendraCounts) " மகேந்திர எண்ணிக்கை" else " மகேந்திர எண்ணிக்கை அல்ல"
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
            "மணமகள்->மணமகன் நட்சத்திர எண்ணிக்கை $cBG (13க்கு மேல் முழு, 8-13 பகுதி)"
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
            else "${yoniG.ta} / ${yoniB.ta} — பகை யோனி அல்ல"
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
            }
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
            "ராசி அதிபதிகள் ${lordG.ta} / ${lordB.ta}"
        )

        // 8. Vashya
        val vashya = gs != bs && setOf(gs, bs) in VASHYA_PAIRS
        row(
            "vashya", "Vashya", "வசியம்",
            if (vashya) Status.MATCH else Status.MISMATCH,
            "${Names.sign(gs, false)} / ${Names.sign(bs, false)}" +
                if (vashya) " form a vasya pair" else " do not form a vasya pair",
            "${Names.sign(gs, true)} / ${Names.sign(bs, true)}" +
                if (vashya) " வசிய ஜோடி" else " வசிய ஜோடி அல்ல"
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
            else "இருவரும் ${rajjuG.ta} பிரிவில்"
        )

        // 10. Vedha
        val vedha = isVedha(g, b)
        row(
            "vedha", "Vedha", "வேதம்",
            if (vedha) Status.MISMATCH else Status.MATCH,
            if (vedha) "The two stars obstruct each other (vedha pair)"
            else "The two stars are not a vedha pair",
            if (vedha) "இரு நட்சத்திரங்களும் வேத ஜோடி"
            else "இரு நட்சத்திரங்களும் வேத ஜோடி அல்ல"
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
        val femaleHouses: String
    )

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

        val blessings = listOf(
            BlessingRow("7th Bhava", "7-ஆம் பாவம்", effCusp(male, 7), effCusp(female, 7)),
            BlessingRow("Venus / Mars", "சுக்கிரன் / செவ்வாய்", effPlanet(male, Graha.VENUS), effPlanet(female, Graha.MARS)),
            BlessingRow("Lagna", "லக்னம்", effCusp(male, 1), effCusp(female, 1)),
            BlessingRow(
                "5th Bhava / Jupiter", "5-ஆம் பாவம் / குரு",
                effCusp(male, 5) + " / " + effPlanet(male, Graha.JUPITER),
                effCusp(female, 5) + " / " + effPlanet(female, Graha.JUPITER)
            ),
            BlessingRow("9th Bhava", "9-ஆம் பாவம்", effCusp(male, 9), effCusp(female, 9)),
            BlessingRow("11th Bhava", "11-ஆம் பாவம்", effCusp(male, 11), effCusp(female, 11)),
            BlessingRow("Present Dasha", "தற்போதைய தசை", effPlanet(male, maleMd), effPlanet(female, femaleMd)),
            BlessingRow("Present Bhukti", "தற்போதைய புக்தி", effPlanet(male, maleBd), effPlanet(female, femaleBd))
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
        val verdictTa: String
    )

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
            verdictTa = "$punTextTa $syncTa"
        )
    }
}
