package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.ChartResult
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Promise classes of the KP Brain (Layer 1 verdict). */
enum class BrainPromise(val en: String, val ta: String) {
    STRONG("Strong Yoga", "வலுவான யோகம்"),
    MODERATE("Moderate / Delayed Yoga", "மிதமான / தாமத யோகம்"),
    MIXED("Mixed Results", "கலவையான பலன்"),
    WEAK("Blocked / Denied", "தடை / மறுப்பு")
}

/**
 * One structured life question: favorable/denying houses, the
 * deciding cusp, bilingual titles and keyword intents.
 */
data class BrainQuestion(
    val id: String,
    val category: Int,
    val titleEn: String,
    val titleTa: String,
    val favHouses: Set<Int>,
    val denHouses: Set<Int>,
    val primaryCusp: Int,
    val keywords: List<String>,
    /** "" generic, or a special handler id (punarpu/loveArranged/...). */
    val special: String = ""
)

/** One joint-significator D-B-A-S timing window (Layer 3). */
data class BrainWindow(
    val start: LocalDate,
    val end: LocalDate,
    val dasha: Graha,
    val bhukti: Graha,
    val antara: Graha,
    val sookshma: Graha,
    val score: Int
)

/** Structured bilingual answer card (Layer 5). */
data class BrainAnswer(
    val question: BrainQuestion,
    val promise: BrainPromise,
    val confidence: Int,
    val proofEn: List<String>,
    val proofTa: List<String>,
    val windows: List<BrainWindow>,
    val transitEn: String,
    val transitTa: String,
    val strengthEn: String,
    val strengthTa: String,
    val explanationEn: String,
    val explanationTa: String,
    val currentChain: List<Graha> = emptyList()
)

/**
 * Built-in KP Brain (owner 0.8.0): 100% offline deterministic KP
 * expert Q&A. Five layers — (1) CSL/Star/Sub/Sub-Sub promise check
 * (4-step), (2) significator strength (levels, untenanted, retro,
 * Shadbala, SAV/BAV), (3) next-10-years DBAS timing scanner,
 * (4) Swiss-Ephemeris transit confirmation via an injected sidereal
 * longitude provider, (5) structured bilingual answer. No network,
 * no external data, no hallucination: every sentence is computed
 * from the natal chart.
 */
object KpBrainEngine {

    /** Category index -> (English, Tamil). */
    val CATEGORIES: List<Pair<String, String>> = listOf(
        "Marriage" to "திருமணம்",
        "Career & Business" to "வேலை & தொழில்",
        "Wealth, Debt & Property" to "பணம் & சொத்து",
        "Foreign" to "வெளிநாடு",
        "Children & Education" to "குழந்தை & கல்வி",
        "Health & Legal" to "ஆரோக்கியம் & சட்டம்",
        "Current Period & Transit" to "தற்போதைய காலம்"
    )

    private fun q(
        id: String, cat: Int, en: String, ta: String,
        fav: Set<Int>, den: Set<Int>, cusp: Int,
        keywords: List<String>, special: String = ""
    ) = BrainQuestion(id, cat, en, ta, fav, den, cusp, keywords, special)

    val QUESTIONS: List<BrainQuestion> = listOf(
        // --- திருமணம் / Marriage ---
        q("marriage_promise", 0, "Marriage promise & timing", "திருமண வாக்குறுதி & நேரம்",
            setOf(2, 7, 11), setOf(1, 6, 10), 7,
            listOf("marriage", "wedding", "get married", "திருமணம்", "கல்யாணம்", "திருமண வாக்குறுதி")),
        q("love_arranged", 0, "Love or arranged marriage?", "காதல் திருமணமா? ஏற்பாடா?",
            setOf(2, 7, 11), setOf(1, 6, 10), 7,
            listOf("love marriage", "arranged", "love or arranged", "காதல்", "ஏற்பாடு திருமணம்"), "loveArranged"),
        q("marriage_delay", 0, "Marriage delay / Punarphoo dosham check", "திருமண தாமதம் / புனர்பூ தோஷச் சோதனை",
            setOf(2, 7, 11), setOf(1, 6, 10), 7,
            listOf("delay", "punarpu", "punarphoo", "late marriage", "தாமதம்", "புனர்பூ"), "punarpu"),
        q("marital_harmony", 0, "Marital harmony", "மணவாழ்க்கை இணக்கம்",
            setOf(2, 7, 11), setOf(6, 10, 12), 7,
            listOf("harmony", "spouse", "relationship", "partner nature", "இணக்கம்", "துணை", "வாழ்க்கைத் துணை")),
        q("second_marriage", 0, "Second marriage promise", "இரண்டாம் திருமண வாக்குறுதி",
            setOf(9, 11), setOf(6, 8, 12), 11,
            listOf("second marriage", "remarriage", "second married", "இரண்டாம் திருமணம்", "மறுமணம்")),
        // --- வேலை & தொழில் / Career & Business ---
        q("job_vs_business", 1, "Job or business?", "வேலையா? தொழிலா?",
            setOf(2, 6, 10, 11), setOf(1, 4, 12), 10,
            listOf("job or business", "business or job", "own business", "வேலையா தொழிலா", "தொழில் தொடங்க"), "jobVsBusiness"),
        q("job_change", 1, "Job change / transfer", "வேலை மாற்றம் / இடமாற்றம்",
            setOf(3, 9, 10), setOf(4, 12), 10,
            listOf("job change", "transfer", "change job", "shift job", "வேலை மாற்றம்", "இடமாற்றம்", "மாற்றம் வருமா")),
        q("promotion", 1, "Promotion & salary rise", "பதவி உயர்வு & சம்பள உயர்வு",
            setOf(2, 6, 10, 11), setOf(8, 12), 10,
            listOf("promotion", "salary rise", "pay rise", "increment", "பதவி உயர்வு", "சம்பளம்", "ஊதிய உயர்வு")),
        q("govt_job", 1, "Government job promise", "அரசு வேலை வாக்குறுதி",
            setOf(6, 10, 11), setOf(8, 12), 10,
            listOf("government job", "govt job", "sarkari", "அரசு வேலை", "அரசாங்க வேலை"), "govt"),
        q("career_fields", 1, "Best career fields", "சிறந்த தொழில் துறைகள்",
            setOf(2, 6, 10, 11), setOf(8, 12), 10,
            listOf("best career", "career fields", "which field", "which job", "தொழில் துறை", "எந்தத் தொழில்", "எந்த வேலை"), "fields"),
        q("job_promise", 1, "Job promise & stability", "வேலை நிலைத்தன்மை",
            setOf(2, 6, 10, 11), setOf(8, 12), 10,
            listOf("job promise", "stable job", "job stability", "get a job", "வேலை வாக்குறுதி", "நிலையான வேலை", "வேலை கிடைக்குமா")),
        // --- பணம் & சொத்து / Wealth, Debt & Property ---
        q("wealth_growth", 2, "Wealth growth", "செல்வ வளர்ச்சி",
            setOf(2, 6, 11), setOf(8, 12), 2,
            listOf("wealth", "money growth", "grow wealth", "rich", "செல்வம்", "பணம் வளர்ச்சி", "பணம் சேருமா")),
        q("debt_clearance", 2, "Debt clearance", "கடன் தீர்வு",
            setOf(2, 6, 11), setOf(8, 12), 6,
            listOf("debt", "loan", "borrow", "clear debt", "கடன்", "கடன் தீர்வு", "கடன் அடையுமா")),
        q("house_purchase", 2, "House / property purchase", "வீடு / சொத்து வாங்குதல்",
            setOf(4, 11, 12), setOf(8), 4,
            listOf("house", "property", "buy home", "own house", "வீடு", "சொத்து", "வீடு வாங்குவேனா")),
        q("vehicle_purchase", 2, "Vehicle purchase", "வாகனம் வாங்குதல்",
            setOf(4, 11), setOf(8, 12), 4,
            listOf("vehicle", "buy car", "new car", "வாகனம்", "கார் வாங்க")),
        q("speculation", 2, "Financial risk / speculation", "பங்கு / ஊக நிதி அபாயம்",
            setOf(2, 5, 11), setOf(8, 12), 5,
            listOf("speculation", "share market", "shares", "gambling", "risky investment", "பங்கு", "ஊகம்", "பந்தயம்")),
        q("savings", 2, "Savings & accumulation", "சேமிப்பு வளர்ச்சி",
            setOf(2, 11), setOf(8, 12), 2,
            listOf("savings", "save money", "accumulate", "சேமிப்பு", "சேமிக்க")),
        // --- வெளிநாடு / Foreign ---
        q("foreign_trip", 3, "Short foreign trip", "குறுகிய வெளிநாட்டுப் பயணம்",
            setOf(3, 9, 12), setOf(8), 12,
            listOf("foreign trip", "travel abroad", "overseas trip", "abroad travel", "வெளிநாட்டுப் பயணம்", "வெளிநாடு போவேனா")),
        q("foreign_job", 3, "Foreign job / PR / settlement", "வெளிநாட்டு வேலை / நிரந்தரக் குடியிருப்பு",
            setOf(2, 3, 6, 9, 11, 12), setOf(4, 8), 9,
            listOf("foreign job", "settle abroad", "pr abroad", "work abroad", "வெளிநாட்டு வேலை", "வெளிநாட்டில் குடியேற")),
        q("foreign_return", 3, "Return to homeland", "சொந்த ஊர் திரும்புதல்",
            setOf(4, 12), setOf(3, 9), 4,
            listOf("return home", "come back", "return to india", "திரும்பி வருவேனா", "சொந்த ஊர் திரும்ப")),
        q("foreign_education", 3, "Foreign education", "வெளிநாட்டுக் கல்வி",
            setOf(3, 9, 12), setOf(8), 9,
            listOf("foreign study", "study abroad", "overseas education", "வெளிநாட்டுக் கல்வி", "வெளிநாட்டில் படி")),
        // --- குழந்தை & கல்வி / Children & Education ---
        q("child_promise", 4, "Child birth promise", "குழந்தை வாக்குறுதி",
            setOf(2, 5, 11), setOf(1, 4, 10), 5,
            listOf("child", "baby", "children", "குழந்தை", "கர்ப்பம்")),
        q("child_timing", 4, "Child birth timing", "குழந்தை பிறப்பு நேரம்",
            setOf(2, 5, 11), setOf(1, 4, 10), 5,
            listOf("child birth timing", "when will child", "conceive", "குழந்தை பிறப்பு நேரம்", "குழந்தை எப்போது")),
        q("higher_education", 4, "Higher education / degree", "உயர்கல்வி / பட்டம்",
            setOf(4, 9, 11), setOf(8, 12), 9,
            listOf("higher education", "degree", "masters", "pg study", "உயர்கல்வி", "பட்டம்")),
        q("competitive_exams", 4, "Competitive examinations", "போட்டித் தேர்வுகள்",
            setOf(4, 6, 9, 11), setOf(8, 12), 9,
            listOf("competitive exam", "entrance exam", "exam success", "தேர்வு வெற்றி", "போட்டித் தேர்வு")),
        q("education_promise", 4, "Education promise", "கல்வி வாக்குறுதி",
            setOf(4, 9, 11), setOf(8, 12), 4,
            listOf("education", "study", "studies", "academic", "கல்வி", "படிப்பு")),
        // --- ஆரோக்கியம் & சட்டம் / Health & Legal ---
        q("health_vulnerability", 5, "Health vulnerability check", "உடல்நல பலவீனச் சோதனை",
            setOf(1, 10, 11), setOf(6, 8, 12), 1,
            listOf("health vulnerability", "health weakness", "health problem", "உடல்நலம்", "ஆரோக்கியம்", "உடம்பு பிரச்சினை")),
        q("surgery_windows", 5, "Surgery / hospitalization risk windows", "அறுவை சிகிச்சை / மருத்துவமனை அபாயக் காலங்கள்",
            setOf(6, 8, 12), setOf(1, 5, 11), 6,
            listOf("surgery", "hospitalization", "hospital", "operation", "அறுவை சிகிச்சை", "மருத்துவமனை")),
        q("legal_success", 5, "Legal / court success", "வழக்கு / நீதிமன்ற வெற்றி",
            setOf(6, 11), setOf(8, 12), 6,
            listOf("legal", "court", "case success", "lawsuit", "வழக்கு", "நீதிமன்றம்", "சட்டம்")),
        q("accident_risk", 5, "Accident / injury risk windows", "விபத்து / காய அபாயக் காலங்கள்",
            setOf(1, 11), setOf(6, 8, 12), 8,
            listOf("accident", "injury", "injured", "விபத்து", "காயம்")),
        q("recovery", 5, "Health recovery promise", "உடல்நல மீட்பு வாக்குறுதி",
            setOf(1, 10, 11), setOf(6, 8, 12), 1,
            listOf("recovery", "heal", "cure", "get well", "குணம்", "மீட்பு", "உடல்நலம் தேறுமா")),
        // --- தற்போதைய காலம் / Current Period & Transit ---
        q("current_dbas", 6, "Current Dasha–Bhukti–Antara–Sookshma", "தற்போதைய தசா–புக்தி–அந்தரம்–சூட்சுமம்",
            setOf(2, 6, 10, 11), setOf(8, 12), 10,
            listOf("current dasha", "running dasha", "now running", "தற்போதைய தசா", "ஓடும் தசை", "தசா நிலை"), "current"),
        q("next12", 6, "Next 12-month forecast", "அடுத்த 12 மாத முன்னறிவிப்பு",
            setOf(2, 6, 10, 11), setOf(8, 12), 10,
            listOf("next 12 months", "next year forecast", "coming year", "அடுத்த 12", "வரும் ஆண்டு", "அடுத்த ஆண்டு"), "next12"),
        q("transit_impact", 6, "Current transit & Chandrashtamam impact", "தற்போதைய கோச்சாரம் & சந்திராஷ்டமத் தாக்கம்",
            setOf(1, 10, 11), setOf(6, 8, 12), 1,
            listOf("transit impact", "chandrashtamam", "current transit", "கோச்சாரம்", "சந்திராஷ்டமம்"), "transit"),
        q("period_quality", 6, "Overall current period quality", "தற்போதைய காலத்தின் பொதுத் தன்மை",
            setOf(1, 2, 10, 11), setOf(6, 8, 12), 10,
            listOf("overall period", "current period", "how is this period", "தற்போதைய காலம்", "கால நிலை"))
    )

    private val FIELD_WORDS: Map<Graha, Pair<String, String>> = mapOf(
        Graha.SUN to ("government, authority, administration" to "அரசு, அதிகாரம், நிர்வாகம்"),
        Graha.MOON to ("public service, travel, liquid trade" to "பொதுச் சேவை, பயணம், திரவ வணிகம்"),
        Graha.MARS to ("engineering, technical work, defence, construction" to "பொறியியல், தொழில்நுட்பம், பாதுகாப்பு, கட்டுமானம்"),
        Graha.MERCURY to ("business, trade, communication, IT" to "வணிகம், வர்த்தகம், தொடர்பு, தகவல் தொழில்நுட்பம்"),
        Graha.JUPITER to ("teaching, finance, advisory, law" to "கற்பித்தல், நிதி, ஆலோசனை, சட்டம்"),
        Graha.VENUS to ("arts, media, luxury, hospitality" to "கலை, ஊடகம், ஆடம்பரம், விருந்தோம்பல்"),
        Graha.SATURN to ("industry, labour, mining, large organisations" to "தொழிற்சாலை, உழைப்பு, சுரங்கம், பெரிய நிறுவனங்கள்"),
        Graha.RAHU to ("foreign-linked work, technology, mass media" to "வெளிநாட்டுத் தொடர்பு வேலை, தொழில்நுட்பம், வெகுஜன ஊடகம்"),
        Graha.KETU to ("research, analysis, spiritual work" to "ஆராய்ச்சி, பகுப்பாய்வு, ஆன்மீகப் பணி")
    )

    private fun ordinalEn(n: Int): String = when (n) {
        1 -> "1st"; 2 -> "2nd"; 3 -> "3rd"; else -> "${n}th"
    }

    /** Bilingual keyword intent matching: best-scoring question or null. */
    fun matchQuestion(text: String): BrainQuestion? {
        val t = text.trim().lowercase(Locale.ROOT)
        if (t.isEmpty()) return null
        var best: BrainQuestion? = null
        var bestScore = 0
        for (question in QUESTIONS) {
            var score = 0
            for (kw in question.keywords) {
                val k = kw.lowercase(Locale.ROOT)
                if (t.contains(k)) score += k.length + 4
            }
            if (score > bestScore) {
                bestScore = score
                best = question
            }
        }
        return best
    }

    /** Level weight of [planet] in [house] (A=4,B=3,C=2,D=1, none=0). */
    private fun levelWeight(hs: KpSignificatorEngine.HouseSignificators, planet: Graha): Int =
        when (planet) {
            in hs.levelA -> 4
            in hs.levelB -> 3
            in hs.levelC -> 2
            in hs.levelD -> 1
            else -> 0
        }

    private fun weighted(
        all: List<KpSignificatorEngine.HouseSignificators>,
        planet: Graha,
        houses: Set<Int>
    ): Int = all.filter { it.house in houses }.sumOf { levelWeight(it, planet) }

    /** Houses a planet signifies, annotated with its best level letter. */
    private fun housesAnnotated(
        all: List<KpSignificatorEngine.HouseSignificators>,
        planet: Graha
    ): List<Pair<Int, Char>> = all.mapNotNull { hs ->
        val w = levelWeight(hs, planet)
        if (w == 0) null else hs.house to "ABCD"[w - 1]
    }

    private fun downgrade(p: BrainPromise): BrainPromise = when (p) {
        BrainPromise.STRONG -> BrainPromise.MODERATE
        BrainPromise.MODERATE, BrainPromise.MIXED -> BrainPromise.WEAK
        BrainPromise.WEAK -> BrainPromise.WEAK
    }

    /**
     * Layer 3 scanner: expands Vimshottari to Sookshma segments in
     * [from]..[to], scores each segment's four lords jointly against
     * [fav] vs [den] (level-weighted), merges adjacent qualifying
     * segments, and returns the top windows (returned chronologically).
     */
    fun scanWindows(
        chart: ChartResult,
        settings: AstrologySettings,
        fav: Set<Int>,
        den: Set<Int>,
        from: LocalDate,
        to: LocalDate,
        limit: Int = 5
    ): List<BrainWindow> {
        val zone = chart.input.zoneId
        val birth = chart.input.localDateTime.atZone(zone).toInstant()
        val fromI = from.atStartOfDay(zone).toInstant()
        val toI = to.plusDays(1).atStartOfDay(zone).toInstant()
        val all = KpSignificatorEngine.houseSignificators(chart)
        fun overlaps(p: Vimshottari.Period): Boolean =
            p.end.isAfter(fromI) && p.start.isBefore(toI)
        fun segmentScore(lords: List<Graha>): Pair<Int, Int> {
            var f = 0
            var hits = 0
            var d = 0
            for (lord in lords) {
                val fw = weighted(all, lord, fav)
                if (fw > 0) hits++
                f += fw
                d += weighted(all, lord, den)
            }
            return (if (hits >= 2) f - d else Int.MIN_VALUE / 2) to f
        }
        val qualified = ArrayList<BrainWindow>()
        for (md in Vimshottari.mahadashas(birth, chart.moon.siderealLon, count = 12, yearDays = settings.yearDays)) {
            if (!overlaps(md)) continue
            for (bd in Vimshottari.bhuktisOf(md, settings.yearDays)) {
                if (!overlaps(bd)) continue
                for (ad in Vimshottari.subPeriodsOf(bd, settings.yearDays)) {
                    if (!overlaps(ad)) continue
                    for (sd in Vimshottari.subPeriodsOf(ad, settings.yearDays)) {
                        if (!overlaps(sd)) continue
                        val lords = listOf(md.lord, bd.lord, ad.lord, sd.lord)
                        val (score, _) = segmentScore(lords)
                        if (score <= 0) continue
                        val start = maxOf(sd.start, fromI)
                        val end = minOf(sd.end, toI)
                        qualified += BrainWindow(
                            start = start.atZone(zone).toLocalDate(),
                            end = end.atZone(zone).toLocalDate().minusDays(1).let {
                                if (it.isBefore(start.atZone(zone).toLocalDate())) start.atZone(zone).toLocalDate() else it
                            },
                            dasha = md.lord, bhukti = bd.lord, antara = ad.lord, sookshma = sd.lord,
                            score = score
                        )
                    }
                }
            }
        }
        // Merge adjacent segments (keeping the strongest quartet).
        val merged = ArrayList<BrainWindow>()
        for (w in qualified.sortedBy { it.start }) {
            val prev = merged.lastOrNull()
            if (prev != null && !w.start.isAfter(prev.end.plusDays(2))) {
                val best = if (w.score > prev.score) w else prev
                merged[merged.lastIndex] = prev.copy(
                    end = w.end,
                    dasha = best.dasha, bhukti = best.bhukti,
                    antara = best.antara, sookshma = best.sookshma,
                    score = maxOf(prev.score, w.score)
                )
            } else {
                merged += w
            }
        }
        return merged.sortedWith(
            compareByDescending<BrainWindow> { it.score }.thenBy { it.start }
        ).take(limit).sortedBy { it.start }
    }

    /**
     * Builds the full 5-layer answer for [question].
     * [siderealLonAt] supplies transits (Swiss Ephemeris on device;
     * null = transit layer reports unavailable). [shadbalaTotals]
    * optionally supplies per-graha Shadbala totals for Layer 2.
     */
    fun answer(
        chart: ChartResult,
        question: BrainQuestion,
        settings: AstrologySettings,
        today: LocalDate,
        siderealLonAt: (Graha, Instant) -> Double? = { _, _ -> null },
        shadbalaTotals: Map<Graha, Double>? = null
    ): BrainAnswer {
        val zone = chart.input.zoneId
        val all = KpSignificatorEngine.houseSignificators(chart)
        val levels = RulingPlanets.levelsOf(chart.cuspsSidereal[question.primaryCusp - 1])
        val csl = levels.subLord
        val ssl = levels.subSubLord
        val starLord = levels.starLord
        val signLord = levels.signLord

        val birth = chart.input.localDateTime.atZone(zone).toInstant()
        val todayInstant = today.atTime(12, 0).atZone(zone).toInstant()
        val chainNow = Vimshottari.runningChain(
            birth, chart.moon.siderealLon, todayInstant, levels = 4, yearDays = settings.yearDays
        )
        val chainLords = chainNow.map { it.lord }

        // ---- Layer 1: promise ------------------------------------
        val favW = weighted(all, csl, question.favHouses) * 2 +
            weighted(all, ssl, question.favHouses) +
            weighted(all, starLord, question.favHouses)
        val denW = weighted(all, csl, question.denHouses) * 2 +
            weighted(all, ssl, question.denHouses) +
            weighted(all, starLord, question.denHouses)
        val net = favW - denW
        var promise = when {
            favW == 0 -> BrainPromise.WEAK
            net >= 10 -> BrainPromise.STRONG
            net >= 4 -> BrainPromise.MODERATE
            net > -4 -> BrainPromise.MIXED
            else -> BrainPromise.WEAK
        }

        // ---- Layer 2: strength notes ----------------------------
        fun strengthNote(planet: Graha): String {
            val pos = chart.planet(planet)
            val untenanted = chart.planets.none { it.graha != planet && it.starLord == planet }
            val bits = ArrayList<String>()
            if (untenanted) bits += "untenanted (boost)"
            if (pos.retrograde) bits += "retrograde"
            shadbalaTotals?.get(planet)?.let { bits += "Shadbala %.1f".format(it) }
            return if (bits.isEmpty()) "" else " [${bits.joinToString(", ")}]"
        }
        val lagnaSign = Nakshatra.signIndexOf(chart.ascendantSidereal)
        val sav = AshtakavargaEngine.sav(chart)
        val primarySign = (lagnaSign + question.primaryCusp - 1) % 12
        val savVal = sav[primarySign]
        val strengthEn = buildString {
            append("CSL ${csl.name(false)}${strengthNote(csl)}; Sub-Sub ${ssl.name(false)}${strengthNote(ssl)}; ")
            append("Star Lord ${starLord.name(false)}${strengthNote(starLord)}. ")
            append("${ordinalEn(question.primaryCusp)} house SAV = $savVal bindus")
            append(if (savVal >= 28) " (strong)" else if (savVal >= 24) " (moderate)" else " (weak)")
            append(".")
        }
        val strengthTa = buildString {
            append("${question.primaryCusp}ஆம் பாவ உபநாதன் ${csl.name(true)}${strengthNote(csl)}; உப-உபநாதன் ${ssl.name(true)}${strengthNote(ssl)}; நட்சத்திர நாதன் ${starLord.name(true)}${strengthNote(starLord)}. ")
            append("${question.primaryCusp}ஆம் பாவ SAV = $savVal")
            append(if (savVal >= 28) " (வலுவானது)" else if (savVal >= 24) " (மிதமானது)" else " (பலவீனமானது)")
            append(".")
        }

        // ---- Layer 4: transits ------------------------------------
        val bavMap = AshtakavargaEngine.allBav(chart)
        val natalMoonSign = chart.moon.signIndex
        fun transitLines(tamil: Boolean): Pair<String, Int> {
            val parts = ArrayList<String>()
            var support = 0
            for (g in listOf(Graha.JUPITER, Graha.SATURN, Graha.RAHU, Graha.SUN)) {
                val lon = siderealLonAt(g, todayInstant) ?: continue
                val sign = Nakshatra.signIndexOf(lon)
                val fromMoon = ((sign - natalMoonSign + 12) % 12) + 1
                val fromLagna = ((sign - lagnaSign + 12) % 12) + 1
                val supportive = fromMoon in setOf(2, 5, 9, 11) || fromLagna in setOf(1, 3, 6, 10, 11)
                if (supportive) support++
                val bav = bavMap[g]?.getOrNull(sign)
                parts += if (tamil) {
                    "${g.name(true)}: ${Names.sign(sign, true)} (${fromMoon}ஆம் இடம் சந்திரனில் இருந்து, ${fromLagna}ஆம் இடம் லக்னத்தில் இருந்து)" +
                        if (supportive) " — ஆதரவு" else " — ஆதரவின்மை" +
                        if (bav != null) " · BAV $bav" + if (bav >= 4) " (≥4 ✓)" else "" else ""
                } else {
                    "${g.name(false)} in ${Names.sign(sign, false)} (${ordinalEn(fromMoon)} from Moon, ${ordinalEn(fromLagna)} from Lagna)" +
                        if (supportive) " — supportive" else " — unsupportive" +
                        if (bav != null) " · BAV $bav" + if (bav >= 4) " (≥4 ✓)" else "" else ""
                }
            }
            val text = if (parts.isEmpty()) {
                if (tamil) "கோச்சாரச் சரிபார்ப்பு கிடைக்கவில்லை (எஃபெமரிஸ் இல்லை)."
                else "Transit check unavailable (ephemeris provider not supplied)."
            } else parts.joinToString("; ")
            return text to support
        }
        val (transitEn, transitSupport) = transitLines(false)
        val (transitTa, _) = transitLines(true)

        // ---- Special adjustments -----------------------------------
        val specialEn = StringBuilder()
        val specialTa = StringBuilder()
        when (question.special) {
            "punarpu" -> {
                val present = KpSignificatorEngine.hasPunarphoo(chart)
                if (present) {
                    promise = downgrade(promise)
                    specialEn.append("Punarphoo (Moon–Saturn) dosham is PRESENT in this chart — the promise is downgraded one grade. ")
                    specialTa.append("இந்த ஜாதகத்தில் புனர்பூ தோஷம் (சந்திரன்–சனி) உள்ளது — வாக்குறுதி ஒரு நிலை குறைக்கப்பட்டது. ")
                } else {
                    specialEn.append("No Punarphoo (Moon–Saturn) dosham in this chart. ")
                    specialTa.append("இந்த ஜாதகத்தில் புனர்பூ தோஷம் (சந்திரன்–சனி) இல்லை. ")
                }
            }
            "loveArranged" -> {
                val love = weighted(all, csl, setOf(5)) + weighted(all, ssl, setOf(5))
                val arranged = weighted(all, csl, setOf(2)) + weighted(all, ssl, setOf(2))
                when {
                    love > arranged -> {
                        specialEn.append("5th-house weight (love) ${love} exceeds 2nd-house weight (arranged) ${arranged} in the 7th CSL chain — love indication is stronger. ")
                        specialTa.append("7ஆம் பாவ உபநாதன் சங்கிலியில் 5ஆம் பாவ எடை ($love) 2ஆம் பாவ எடையை ($arranged) விட அதிகம் — காதல் திருமண அறிகுறி வலுவானது. ")
                    }
                    arranged > love -> {
                        specialEn.append("2nd-house weight (arranged/family) ${arranged} exceeds 5th-house weight (love) ${love} in the 7th CSL chain — arranged indication is stronger. ")
                        specialTa.append("2ஆம் பாவ எடை ($arranged) 5ஆம் பாவ எடையை ($love) விட அதிகம் — ஏற்பாட்டுத் திருமண அறிகுறி வலுவானது. ")
                    }
                    else -> {
                        specialEn.append("5th and 2nd house weights are equal (${love}) in the 7th CSL chain — both indications are balanced. ")
                        specialTa.append("5ஆம் மற்றும் 2ஆம் பாவ எடைகள் சமம் ($love) — இரு அறிகுறிகளும் சமநிலையில் உள்ளன. ")
                    }
                }
            }
            "govt" -> {
                val hits = listOf(Graha.SUN, Graha.MARS, Graha.JUPITER).filter {
                    weighted(all, it, setOf(6, 10, 11)) > 0
                }
                specialEn.append(
                    if (hits.isEmpty()) "Sun/Mars/Jupiter do not signify 6, 10 or 11 — government indication is weak. "
                    else "${hits.joinToString(", ") { it.name(false) }} signify 6/10/11 — government indication present. "
                )
                specialTa.append(
                    if (hits.isEmpty()) "சூரியன்/செவ்வாய்/குரு 6, 10, 11 ஆகியவற்றைக் குறிக்கவில்லை — அரசு அறிகுறி பலவீனம். "
                    else "${hits.joinToString(", ") { it.name(true) }} 6/10/11 ஆகியவற்றைக் குறிக்கின்றன — அரசு அறிகுறி உள்ளது. "
                )
                if (hits.size >= 2 && promise == BrainPromise.WEAK) promise = BrainPromise.MIXED
            }
            "jobVsBusiness" -> {
                val job = weighted(all, csl, setOf(6)) + weighted(all, ssl, setOf(6)) + weighted(all, starLord, setOf(6))
                val biz = weighted(all, csl, setOf(7)) + weighted(all, ssl, setOf(7)) + weighted(all, starLord, setOf(7))
                when {
                    job > biz -> {
                        specialEn.append("6th-house weight (employment) ${job} exceeds 7th-house weight (business) ${biz} — salaried job is indicated over business. ")
                        specialTa.append("6ஆம் பாவ எடை (வேலை) $job, 7ஆம் பாவ எடையை (தொழில்) $biz விட அதிகம் — தொழிலை விடச் சம்பள வேலைக்கு அறிகுறி வலுவானது. ")
                    }
                    biz > job -> {
                        specialEn.append("7th-house weight (business) ${biz} exceeds 6th-house weight (employment) ${job} — business is indicated over a salaried job. ")
                        specialTa.append("7ஆம் பாவ எடை (தொழில்) $biz, 6ஆம் பாவ எடையை (வேலை) $job விட அதிகம் — வேலையை விடத் தொழிலுக்கு அறிகுறி வலுவானது. ")
                    }
                    else -> {
                        specialEn.append("6th and 7th house weights are equal (${job}) — job and business indications balance. ")
                        specialTa.append("6ஆம் மற்றும் 7ஆம் பாவ எடைகள் சமம் ($job) — வேலை மற்றும் தொழில் அறிகுறிகள் சமநிலையில் உள்ளன. ")
                    }
                }
            }
            "fields" -> {
                val planetHouses = KpSignificatorEngine.planetHouses(chart)
                val ordered = LinkedHashSet<Graha>()
                for (h in listOf(10, 6, 2)) {
                    for (g in Names.GRAHAS_9) {
                        if (planetHouses[g] == h) ordered += g
                    }
                }
                ordered += csl; ordered += starLord; ordered += ssl
                val fieldsEn = ordered.mapNotNull { g ->
                    FIELD_WORDS[g]?.let { "${g.name(false)} (${it.first})" }
                }
                val fieldsTa = ordered.mapNotNull { g ->
                    FIELD_WORDS[g]?.let { "${g.name(true)} (${it.second})" }
                }
                specialEn.append("Career fields indicated by planets in the 10th/6th/2nd houses and the 10th CSL chain: ${fieldsEn.joinToString("; ")}. ")
                specialTa.append("10/6/2ஆம் பாவங்களிலுள்ள கிரகங்கள் மற்றும் 10ஆம் பாவ உபநாதன் சங்கிலி காட்டும் துறைகள்: ${fieldsTa.joinToString("; ")}. ")
            }
            "current" -> {
                if (chainNow.size == 4) {
                    fun fmt(p: Vimshottari.Period): String =
                        p.end.atZone(zone).toLocalDate()
                            .format(DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH))
                    specialEn.append(
                        "Running now: Dasha ${chainNow[0].lord.name(false)} (to ${fmt(chainNow[0])}) → " +
                            "Bhukti ${chainNow[1].lord.name(false)} (to ${fmt(chainNow[1])}) → " +
                            "Antara ${chainNow[2].lord.name(false)} (to ${fmt(chainNow[2])}) → " +
                            "Sookshma ${chainNow[3].lord.name(false)} (to ${fmt(chainNow[3])}). "
                    )
                    specialTa.append(
                        "தற்போது ஓடுவது: தசா ${chainNow[0].lord.name(true)} (${fmt(chainNow[0])} வரை) → " +
                            "புக்தி ${chainNow[1].lord.name(true)} (${fmt(chainNow[1])} வரை) → " +
                            "அந்தரம் ${chainNow[2].lord.name(true)} (${fmt(chainNow[2])} வரை) → " +
                            "சூட்சுமம் ${chainNow[3].lord.name(true)} (${fmt(chainNow[3])} வரை). "
                    )
                }
            }
            "transit" -> {
                val moonLon = siderealLonAt(Graha.MOON, todayInstant)
                if (moonLon == null) {
                    specialEn.append("Current Moon transit unavailable (ephemeris provider not supplied) — Chandrashtamam cannot be confirmed without it. ")
                    specialTa.append("தற்போதைய சந்திரக் கோச்சாரம் கிடைக்கவில்லை (எஃபெமரிஸ் இல்லை) — சந்திராஷ்டமத்தை உறுதிப்படுத்த முடியாது. ")
                } else {
                    val transitSign = Nakshatra.signIndexOf(moonLon)
                    val chandra = MuhurthamEngine.isChandrashtamam(natalMoonSign, transitSign)
                    if (chandra) {
                        promise = BrainPromise.WEAK
                        specialEn.append("Chandrashtamam is running NOW (transit Moon in ${Names.sign(transitSign, false)}, 8th sign from natal Moon) — keep a low profile and avoid major commitments. ")
                        specialTa.append("தற்போது சந்திராஷ்டமம் நடக்கிறது (கோச்சாரச் சந்திரன் ${Names.sign(transitSign, true)} இல், நேட்டல் சந்திரனில் இருந்து 8ஆம் இடம்) — பெரிய முடிவுகளைத் தவிர்க்கவும். ")
                    } else {
                        specialEn.append("No Chandrashtamam today (transit Moon in ${Names.sign(transitSign, false)}). ")
                        specialTa.append("இன்று சந்திராஷ்டமம் இல்லை (கோச்சாரச் சந்திரன் ${Names.sign(transitSign, true)} இல்). ")
                    }
                }
            }
        }

        // ---- Confidence ---------------------------------------------
        var confidence = when (promise) {
            BrainPromise.STRONG -> 76
            BrainPromise.MODERATE -> 62
            BrainPromise.MIXED -> 54
            BrainPromise.WEAK -> 58
        }
        confidence += minOf(12, favW) - minOf(10, denW)
        if (transitSupport > 0) confidence += 3
        confidence = confidence.coerceIn(35, 95)

        // ---- Layer 3 windows ---------------------------------------
        val windows = when (question.special) {
            "next12" -> scanWindows(
                chart, settings, question.favHouses, question.denHouses,
                from = today, to = today.plusMonths(12), limit = 3
            )
            else -> scanWindows(
                chart, settings, question.favHouses, question.denHouses,
                from = today, to = today.plusYears(10), limit = 5
            )
        }

        // ---- Layer 5: proof + explanation --------------------------
        val cslHouses = housesAnnotated(all, csl)
        val starHouses = housesAnnotated(all, starLord)
        val sslHouses = housesAnnotated(all, ssl)
        fun ann(list: List<Pair<Int, Char>>): String =
            if (list.isEmpty()) "—" else list.joinToString(", ") { "${it.first}(${it.second})" }
        fun plain(list: List<Pair<Int, Char>>): String =
            if (list.isEmpty()) "none" else list.joinToString(", ") { it.first.toString() }
        fun plainTa(list: List<Pair<Int, Char>>): String =
            if (list.isEmpty()) "எதுவுமில்லை" else list.joinToString(", ") { it.first.toString() }
        val ord = ordinalEn(question.primaryCusp)
        val favList = question.favHouses.sorted().joinToString(", ")
        val denList = question.denHouses.sorted().joinToString(", ")
        val proofEn = listOf(
            "$ord cusp chain: Sign Lord ${signLord.name(false)} → Star Lord ${starLord.name(false)} → Sub Lord (CSL) ${csl.name(false)} → Sub-Sub Lord ${ssl.name(false)}",
            "${ord} CSL ${csl.name(false)} signifies ${ann(cslHouses)}",
            "Star Lord ${starLord.name(false)} signifies ${ann(starHouses)} · Sub-Sub Lord ${ssl.name(false)} signifies ${ann(sslHouses)}",
            "Favorable houses: $favList · Denying houses: $denList"
        )
        val proofTa = listOf(
            "${question.primaryCusp}ஆம் பாவச் சங்கிலி: இராசி நாதன் ${signLord.name(true)} → நட்சத்திர நாதன் ${starLord.name(true)} → உபநாதன் ${csl.name(true)} → உப-உபநாதன் ${ssl.name(true)}",
            "${question.primaryCusp}ஆம் பாவ உபநாதன் ${csl.name(true)} குறிக்கும் பாவங்கள்: ${ann(cslHouses)}",
            "நட்சத்திர நாதன் ${starLord.name(true)}: ${ann(starHouses)} · உப-உபநாதன் ${ssl.name(true)}: ${ann(sslHouses)}",
            "சாதகமான பாவங்கள்: $favList · மறுக்கும் பாவங்கள்: $denList"
        )
        val explanationEn = buildString {
            append(specialEn)
            append(
                "The ${ord.lowercase(Locale.ROOT)}-house CSL ${csl.name(false)} signifies " +
                    "${plain(cslHouses)} against favorable houses $favList; denying houses $denList score lower " +
                    "(favorable weight $favW, denial weight $denW). Net KP promise: ${promise.en.lowercase(Locale.ROOT)}. " +
                    "Timing windows below are the strongest Dasha–Bhukti–Antara–Sookshma periods of the next " +
                    (if (question.special == "next12") "12 months" else "10 years") +
                    " whose lords jointly signify the favorable houses without strong denial."
            )
        }
        val explanationTa = buildString {
            append(specialTa)
            append(
                "${question.primaryCusp}ஆம் பாவ உபநாதன் ${csl.name(true)} குறிக்கும் பாவங்கள்: ${plainTa(cslHouses)}; " +
                    "சாதகமான பாவங்கள் $favList; மறுக்கும் பாவங்கள் $denList (சாதக எடை $favW, மறுப்பு எடை $denW). " +
                    "நிகர KP வாக்குறுதி: ${promise.ta}. கீழேயுள்ள காலங்கள் அடுத்த " +
                    (if (question.special == "next12") "12 மாதங்களில்" else "10 ஆண்டுகளில்") +
                    " சாதகமான பாவங்களைக் கூட்டாகக் குறித்து மறுப்பு இன்றி வலுவான தசா–புக்தி–அந்தரம்–சூட்சுமக் காலங்கள்."
            )
        }

        return BrainAnswer(
            question = question,
            promise = promise,
            confidence = confidence,
            proofEn = proofEn,
            proofTa = proofTa,
            windows = windows,
            transitEn = transitEn,
            transitTa = transitTa,
            strengthEn = strengthEn,
            strengthTa = strengthTa,
            explanationEn = explanationEn,
            explanationTa = explanationTa,
            currentChain = chainLords
        )
    }
}
