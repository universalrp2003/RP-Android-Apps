package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.ChartResult
import java.time.Instant

/**
 * Phase-5 பலன் (Prediction) engine — Drive spec §5 / §7.5.
 *
 * Deterministic, auditable KP rules. Every domain score uses the
 * 60% Cusp Sub-Lord / 25% Sub-Sub-Lord / 15% Star-Lord weighting over
 * the planet-effective (classic A–D) signified houses:
 *   ratio = favHits / (favHits + negHits)   (0.5 when neither hits)
 *   natural-benefic Sub/Star/SSL with negHits > favHits gets +0.20
 *   (capped at 1.0), then weighted and summed to 0..100.
 *
 * Points explain the reasoning: Source–Matter–Decider chain, the 4
 * Akam star/sub outcomes, negation intensity of the Sub-Lord relative
 * to the Star-Lord's house, 9 Bhava Thodarbu readings, 3/11 protection,
 * Vipareeta neutralisation, retrograde-Star-Lord obstruction, the
 * destiny-override count and same-team SSL amplification. Timing uses
 * the running Dasha–Bhukti–Antara chain (DBAS): an event needs all
 * three levels to signify the domain houses.
 */
data class PredictionPoint(val en: String, val ta: String)

data class DomainPrediction(
    val domainKey: String,
    val titleEn: String,
    val titleTa: String,
    val scorePercent: Int,
    val verdictEn: String,
    val verdictTa: String,
    val points: List<PredictionPoint>,
    val warnings: List<PredictionPoint>
)

data class DbasTiming(
    val mdLord: Graha,
    val bdLord: Graha,
    val adLord: Graha,
    val adEnd: Instant,
    /** domainKey -> how many of D/B/A signify the domain's houses (0..3). */
    val activeLevels: Map<String, Int>,
    /** domainKey -> end of the next Antara where all 3 levels align. */
    val nextAlignedEnd: Map<String, Instant?>
)

data class PredictionReport(
    val domains: List<DomainPrediction>,
    val timing: DbasTiming?
)

object KpPredictionEngine {

    // ------------------------------------------------------------------
    // Small shared helpers (public for tests / UI reuse)
    // ------------------------------------------------------------------

    /** Natural benefics per spec §5.1.7 (Sun counts 75% benefic). */
    fun isNaturalBenefic(graha: Graha, waxingMoon: Boolean): Boolean = when (graha) {
        Graha.JUPITER, Graha.VENUS, Graha.MERCURY, Graha.SUN -> true
        Graha.MOON -> waxingMoon
        else -> false
    }

    fun isNaturalMalefic(graha: Graha, waxingMoon: Boolean): Boolean = when (graha) {
        Graha.SATURN, Graha.MARS, Graha.RAHU, Graha.KETU -> true
        Graha.MOON -> !waxingMoon
        else -> false
    }

    /** Treatment method from the 5th cusp Sub-Lord (spec §5.2 / §7.5). */
    fun treatmentModality(fifthCsl: Graha): PredictionPoint = when (fifthCsl) {
        Graha.SUN -> PredictionPoint(
            en = "Major surgery",
            ta = "அறுவை சிகிச்சை (பெரியது)"
        )
        Graha.MARS -> PredictionPoint(
            en = "Emergency surgery",
            ta = "அவசர அறுவை சிகிச்சை"
        )
        Graha.MOON -> PredictionPoint(
            en = "Injections & liquid medicines",
            ta = "ஊசி மற்றும் திரவ மருந்துகள்"
        )
        Graha.MERCURY -> PredictionPoint(
            en = "Laparoscopy / minimal surgery / Homeopathy",
            ta = "நுண்ணிய சிகிச்சை / ஹோமியோபதி"
        )
        Graha.JUPITER -> PredictionPoint(
            en = "Allopathy / traditional medicine / pills",
            ta = "பாரம்பரிய மருந்து / மாத்திரைகள் (அலோபதி)"
        )
        Graha.VENUS -> PredictionPoint(
            en = "Cosmetic procedures / lifestyle changes",
            ta = "அழகு சிகிச்சை / வாழ்க்கை முறை மாற்றம்"
        )
        Graha.SATURN -> PredictionPoint(
            en = "Long-term treatment / orthopedic care",
            ta = "நீண்ட கால சிகிச்சை / எலும்பு சிகிச்சை"
        )
        Graha.RAHU -> PredictionPoint(
            en = "Modern / experimental / imported treatments",
            ta = "நவீன / சோதனை / வெளிநாட்டு முறைகள்"
        )
        Graha.KETU -> PredictionPoint(
            en = "Ayurveda / herbal / spiritual healing",
            ta = "ஆயுர்வேதம் / மூலிகை / ஆன்மிக சிகிச்சை"
        )
        else -> PredictionPoint(
            en = "Supportive modern care",
            ta = "ஆதரவு நவீன சிகிச்சை"
        )
    }

    fun verdictFor(scorePercent: Int): PredictionPoint = when {
        scorePercent >= 80 -> PredictionPoint("Excellent", "சிறந்தது")
        scorePercent >= 65 -> PredictionPoint("Good", "நல்லது")
        scorePercent >= 50 -> PredictionPoint("Mixed", "கலவையானது")
        scorePercent >= 35 -> PredictionPoint("Weak", "பலவீனமானது")
        else -> PredictionPoint("Very weak", "மிகவும் பலவீனமானது")
    }

    // ------------------------------------------------------------------
    // Chart context (computed once per prediction)
    // ------------------------------------------------------------------

    private class Ctx(val result: ChartResult) {
        /** Graha -> houses signified at classic grades A–D. */
        val sigByPlanet: Map<Graha, Set<Int>> = run {
            val acc = KpSignificatorEngine.GRAHA_ORDER.associateWith { mutableSetOf<Int>() }
            for (hs in KpSignificatorEngine.houseSignificators(result)) {
                (hs.levelA + hs.levelB + hs.levelC + hs.levelD).forEach { g ->
                    acc.getValue(g).add(hs.house)
                }
            }
            acc
        }
        val placementHouse: Map<Graha, Int> = KpSignificatorEngine.planetHouses(result)
        val positionByGraha = result.planets.associateBy { it.graha }
        val waxingMoon: Boolean =
            AstroMath.normalize360(result.moon.siderealLon - result.planet(Graha.SUN).siderealLon) < 180.0
    }

    private data class CuspLords(
        val sub: Graha,
        val subSub: Graha,
        val star: Graha,
        val owner: Graha
    )

    private fun cuspLords(result: ChartResult, house: Int): CuspLords {
        val lon = result.cuspsSidereal[house - 1]
        return CuspLords(
            sub = SubLordTable.subLordOf(lon).lord,
            subSub = SubLordTable.subSubLordOf(lon).lord,
            star = Nakshatra.lordOfStar(Nakshatra.starIndexOf(lon)),
            owner = Nakshatra.signLordOf(lon)
        )
    }

    /** Spec §7.5 ratio for one planet against fav/denial house sets. */
    private fun planetRatio(
        planet: Graha,
        ctx: Ctx,
        favorable: Set<Int>,
        denial: Set<Int>
    ): Double {
        val houses = ctx.sigByPlanet[planet].orEmpty()
        val favHits = houses.count { it in favorable }
        val negHits = houses.count { it in denial }
        var ratio = if (favHits == 0 && negHits == 0) {
            0.5
        } else {
            favHits.toDouble() / (favHits + negHits).toDouble()
        }
        if (negHits > favHits && isNaturalBenefic(planet, ctx.waxingMoon)) {
            ratio = (ratio + 0.20).coerceAtMost(1.0)
        }
        return ratio
    }

    private fun planetFavours(
        planet: Graha,
        ctx: Ctx,
        favorable: Set<Int>,
        denial: Set<Int>
    ): Boolean {
        val houses = ctx.sigByPlanet[planet].orEmpty()
        val favHits = houses.count { it in favorable }
        val negHits = houses.count { it in denial }
        return favHits > 0 && favHits >= negHits
    }

    /** 60/25/15 promise score (0..100) for one cusp. */
    fun scoreCusp(
        result: ChartResult,
        house: Int,
        favorable: Set<Int>,
        denial: Set<Int>
    ): Int {
        val ctx = Ctx(result)
        val lords = cuspLords(result, house)
        val total = planetRatio(lords.sub, ctx, favorable, denial) * 60.0 +
            planetRatio(lords.subSub, ctx, favorable, denial) * 25.0 +
            planetRatio(lords.star, ctx, favorable, denial) * 15.0
        return total.toInt().coerceIn(0, 100)
    }

    private fun scoreCusp(ctx: Ctx, house: Int, favorable: Set<Int>, denial: Set<Int>): Int {
        val lords = cuspLords(ctx.result, house)
        val total = planetRatio(lords.sub, ctx, favorable, denial) * 60.0 +
            planetRatio(lords.subSub, ctx, favorable, denial) * 25.0 +
            planetRatio(lords.star, ctx, favorable, denial) * 15.0
        return total.toInt().coerceIn(0, 100)
    }

    /** House number (1..12) of [to] counted from [from] (from itself = 1). */
    private fun relHouse(from: Int, to: Int): Int = ((to - from + 12) % 12) + 1

    private fun housesText(houses: Set<Int>): String =
        houses.sorted().joinToString(", ")

    // ------------------------------------------------------------------
    // Per-cusp analysis points (spec §5.1 rules)
    // ------------------------------------------------------------------

    private fun karakaFlavour(graha: Graha, waxingMoon: Boolean): PredictionPoint = when (graha) {
        Graha.JUPITER -> PredictionPoint("lump-sum / effortless gains", "மொத்தமாக / எளிதாக வருவாய்")
        Graha.VENUS -> PredictionPoint("smooth comforts and gains", "மென்மையான வசதிகளும் ஆதாயமும்")
        Graha.MERCURY -> PredictionPoint("gains through skill and communication", "திறமை மற்றும் தொடர்பால் ஆதாயம்")
        Graha.SUN -> PredictionPoint("authority and recognition", "அதிகாரமும் மதிப்பும்")
        Graha.MOON -> if (waxingMoon) {
            PredictionPoint("nurturing, steady growth", "வளர்க்கும், நிலையான வளர்ச்சி")
        } else {
            PredictionPoint("diminishing returns; needs care", "குறையும் பலன்; கவனம் தேவை")
        }
        Graha.SATURN -> PredictionPoint("steady hard work, small increments", "நிலையான உழைப்பு, சிறிய அதிகரிப்புகள்")
        Graha.MARS -> PredictionPoint("sharp, abrupt delivery", "கூர்மையான, திடீர் விளைவு")
        Graha.RAHU -> PredictionPoint("amplified, foreign, modern flavour", "பெருக்கப்பட்ட, வெளிநாட்டு, நவீன தன்மை")
        Graha.KETU -> PredictionPoint("contracted, detached, spiritual flavour", "சுருங்கிய, பற்றற்ற, ஆன்மிக தன்மை")
        else -> PredictionPoint("unconventional delivery", "வழக்கத்திற்கு மாறான விளைவு")
    }

    private val thodarbuPhrases: Map<Int, PredictionPoint> = mapOf(
        1 to PredictionPoint("in its own house — full, unmodified result", "தனது பாவத்திலேயே — முழுமையான, மாற்றமில்லாத பலன்"),
        2 to PredictionPoint("above-average growth, then stabilises within a boundary", "சராசரிக்கு மேல் வளர்ச்சி, பின் எல்லைக்குள் நிலைப்பாடு"),
        3 to PredictionPoint("multiplies the result — next-dimension growth", "பலனைப் பெருக்கும் — அடுத்த தள வளர்ச்சி"),
        4 to PredictionPoint("weakened — stops halfway (~30% output)", "பலவீனம் — பாதியில் நிற்கும் (~30% வெளிப்பாடு)"),
        5 to PredictionPoint("effortless, natural execution", "முயற்சியின்றி, இயற்கையான செயல்பாடு"),
        6 to PredictionPoint("achieved through competition / overcoming rivals", "போட்டியை வென்று கிடைக்கும்"),
        7 to PredictionPoint("balanced, controlled output", "சமநிலையான, கட்டுப்படுத்தப்பட்ட வெளிப்பாடு"),
        8 to PredictionPoint("reversal / unexpected setback", "தலைகீழ் மாற்றம் / எதிர்பாராத இடையூறு"),
        9 to PredictionPoint("effortless fortune (grace)", "முயற்சியின்றி பாக்கியம் (அருள்)")
    )

    private class CuspAnalysis(
        val points: MutableList<PredictionPoint> = mutableListOf(),
        val warnings: MutableList<PredictionPoint> = mutableListOf()
    )

    private fun analyseCusp(
        ctx: Ctx,
        house: Int,
        favorable: Set<Int>,
        denial: Set<Int>
    ): CuspAnalysis {
        val out = CuspAnalysis()
        val result = ctx.result
        val lords = cuspLords(result, house)
        val sub = lords.sub
        val ssl = lords.subSub
        val star = lords.star

        out.points += PredictionPoint(
            en = "${house}${ordinalSuffix(house)} cusp chain — Sub-Lord ${sub.name(false)} " +
                "(60%), Sub-Sub ${ssl.name(false)} (25%), Star-Lord ${star.name(false)} (15%) " +
                "decide this matter.",
            ta = "${house}ஆம் பாவ உபநாதன் ${sub.name(true)} (60%), உபஉபநாதன் ${ssl.name(true)} " +
                "(25%), நட்சத்திர அதிபதி ${star.name(true)} (15%) இந்த விஷயத்தைத் தீர்மானிக்கிறது."
        )

        // 4 Akam outcomes: Star favourable? x Sub favourable?
        val starFav = planetFavours(star, ctx, favorable, denial)
        val subFav = planetFavours(sub, ctx, favorable, denial)
        out.points += when {
            starFav && subFav -> PredictionPoint(
                en = "Star and Sub both favourable — full, uninterrupted, lasting success.",
                ta = "நட்சத்திரமும் உபநாதனும் சாதகம் — முழுமையான, தடையற்ற, நீடித்த வெற்றி."
            )
            starFav && !subFav -> PredictionPoint(
                en = "Star favourable, Sub unfavourable — good start, but cannot sustain; ends early.",
                ta = "நட்சத்திரம் சாதகம், உபநாதன் பாதகம் — நல்ல தொடக்கம், ஆனால் நீடிக்காது; முன்கூடியே முடியும்."
            )
            !starFav && subFav -> PredictionPoint(
                en = "Star unfavourable, Sub favourable — initial obstacles, then lasting success.",
                ta = "நட்சத்திரம் பாதகம், உபநாதன் சாதகம் — ஆரம்ப இடையூறுகளுக்குப் பின் நீடித்த வெற்றி."
            )
            else -> PredictionPoint(
                en = "Star and Sub both unfavourable — persistent struggle without progress.",
                ta = "இரண்டும் பாதகம் — முன்னேற்றமின்றி தொடர்ந்த போராட்டம்."
            )
        }

        // Negation intensity: Sub-Lord's house relative to Star-Lord's house.
        val starHouse = ctx.placementHouse[star] ?: house
        val subHouse = ctx.placementHouse[sub] ?: house
        val rel = relHouse(starHouse, subHouse)
        when (rel) {
            8, 12 -> out.warnings += PredictionPoint(
                en = "Sub-Lord ${sub.name(false)} sits ${rel}th from Star-Lord ${star.name(false)} — " +
                    "immediate stop / cancellation risk for this matter.",
                ta = "உபநாதன் ${sub.name(true)}, நட்சத்திர அதிபதி ${star.name(true)} இடமிருந்து ${rel}ஆம் இடத்தில் — உடனடி நிறுத்தம் / ரத்து அபாயம்."
            )
            4 -> out.warnings += PredictionPoint(
                en = "Sub-Lord ${sub.name(false)} sits 4th from Star-Lord ${star.name(false)} — " +
                    "~70% blockage / reduction expected.",
                ta = "உபநாதன் ${sub.name(true)}, நட்சத்திர அதிபதி ${star.name(true)} இடமிருந்து 4ஆம் இடத்தில் — ~70% தடை / குறைவு எதிர்பார்க்கலாம்."
            )
            10 -> out.points += PredictionPoint(
                en = "Sub-Lord works temporarily (10th from Star-Lord) — gains, then gradual decline.",
                ta = "உபநாதன் தற்காலிகமாகச் செயல்படும் (நட்சத்திர அதிபதியிலிருந்து 10ஆம் இடம்) — ஆதாயம், பின் படிப்படியான குறைவு."
            )
            2, 6 -> out.points += PredictionPoint(
                en = "Sub-Lord ${sub.name(false)} is ${rel}th from Star-Lord ${star.name(false)} — " +
                    "continues with moderate struggle.",
                ta = "உபநாதன் ${sub.name(true)}, நட்சத்திர அதிபதி ${star.name(true)} இடமிருந்து ${rel}ஆம் இடத்தில் — மிதமான போராட்டத்துடன் தொடரும்."
            )
            1 -> out.points += PredictionPoint(
                en = "Sub-Lord and Star-Lord share a house — unobstructed execution.",
                ta = "உபநாதனும் நட்சத்திர அதிபதியும் ஒரே பாவத்தில் — தடையற்ற செயல்பாடு."
            )
        }

        // 9 Bhava Thodarbu from the base house, via Sub-Lord significations.
        for (h in ctx.sigByPlanet[sub].orEmpty().sorted()) {
            val thodarbuRel = relHouse(house, h)
            val phrase = thodarbuPhrases[thodarbuRel] ?: continue
            val point = PredictionPoint(
                en = "Sub-Lord ${sub.name(false)} signifies house $h (${thodarbuRel}th from house $house): ${phrase.en}.",
                ta = "உபநாதன் ${sub.name(true)} ${h}ஆம் பாவத்தைக் குறிக்கிறது (${house}இடமிருந்து ${thodarbuRel}ஆம் இடம்): ${phrase.ta}."
            )
            if (thodarbuRel == 4 || thodarbuRel == 8) out.warnings += point else out.points += point
        }

        // 3 & 11 protection: Sub signifies 3rd or 11th from this house.
        val sigSub = ctx.sigByPlanet[sub].orEmpty()
        val thirdFrom = relHouseFrom(house, 3)
        val eleventhFrom = relHouseFrom(house, 11)
        if (thirdFrom in sigSub || eleventhFrom in sigSub) {
            out.points += PredictionPoint(
                en = "Sub-Lord connects the 3rd/11th from house $house — stronger protection " +
                    "(3 and 11 negate 8 and 12).",
                ta = "உபநாதன் ${house}இடமிருந்து 3/11ஆம் பாவங்களை இணைக்கிறது — வலுவான பாதுகாப்பு (3, 11 ஆகியவை 8, 12ஐ நீக்கும்)."
            )
        }

        // Vipareeta: 6/8/12 cusp Sub-Lord connecting odd houses 1,5,9 neutralises.
        if (house == 6 || house == 8 || house == 12) {
            val oddHits = sigSub.intersect(setOf(1, 5, 9))
            if (oddHits.isNotEmpty()) {
                out.points += PredictionPoint(
                    en = "Vipareeta protection: Sub-Lord ${sub.name(false)} of house $house connects " +
                        "odd houses ${housesText(oddHits)} — negative effects are neutralised.",
                    ta = "விபரீத பாதுகாப்பு: ${house}ஆம் பாவ உபநாதன் ${sub.name(true)} ஒற்றைப் பாவங்கள் ${housesText(oddHits)}ஐ இணைக்கிறது — எதிர்மறை விளைவுகள் நீக்கப்படும்."
                )
            }
        }

        // Retrograde Sub-Lord: delivers its Star Lord's results with obstruction.
        val subPos = ctx.positionByGraha[sub]
        if (subPos != null && subPos.retrograde) {
            out.points += PredictionPoint(
                en = "Sub-Lord ${sub.name(false)} is retrograde — it still gives its Star Lord " +
                    "${star.name(false)}'s results, but with delay / disappointment.",
                ta = "உபநாதன் ${sub.name(true)} வக்கிரம் — தனது நட்சத்திர அதிபதி ${star.name(true)}இன் பலனைத் தரும், ஆனால் தாமதம் / ஏமாற்றத்துடன்."
            )
        }

        // Destiny override: many planets in the cusp owner's star.
        val inOwnerStar = result.planets.count { it.starLord == lords.owner }
        if (inOwnerStar >= 5) {
            out.points += PredictionPoint(
                en = "Destiny override: $inOwnerStar planets sit in house-$house owner " +
                    "${lords.owner.name(false)}'s star — related dashas deliver this house strongly.",
                ta = "விதி மீதி வெற்றி: ${house}ஆம் பாவ அதிபதி ${lords.owner.name(true)}இன் நட்சத்திரத்தில் $inOwnerStar கிரகங்கள் — தொடர்புடைய தசாக்கள் இப்பாவத்தை வலுவாகத் தரும்."
            )
        }

        // Same-team SSL amplification (Viswaroopam case #2).
        val teams = listOf(star, sub, ssl).map { (ctx.placementHouse[it] ?: house) % 2 }
        if (teams.all { it == teams[0] }) {
            val teamName = if (teams[0] == 1) "odd (Akam)" else "even (Puram)"
            out.points += PredictionPoint(
                en = "SSL amplifier: Star-Lord, Sub-Lord and Sub-Sub-Lord all belong to the same " +
                    "$teamName team — the Sub-Sub Lord acts at full strength from the start.",
                ta = "SSL பெருக்கம்: நட்சத்திர அதிபதி, உபநாதன், உபஉபநாதன் அனைவரும் ஒரே (${if (teams[0] == 1) "ஒற்றை (அகம்)" else "இரட்டை (புறம்)"}) அணியில் — உபஉபநாதன் தொடக்கத்திலிருந்தே முழு வலிமையுடன் செயல்படும்."
            )
        }

        // Karaka flavour of the decider (Sub-Lord).
        val flavour = karakaFlavour(sub, ctx.waxingMoon)
        val kind = if (isNaturalBenefic(sub, ctx.waxingMoon)) {
            "natural benefic" to "இயற்கை சுபகிரகம்"
        } else if (isNaturalMalefic(sub, ctx.waxingMoon)) {
            "natural malefic" to "இயற்கை பாபகிரகம்"
        } else {
            "neutral" to "நடுநிலை"
        }
        out.points += PredictionPoint(
            en = "Delivery style: Sub-Lord ${sub.name(false)} (${kind.first}) — ${flavour.en}.",
            ta = "விளைவு பாணி: உபநாதன் ${sub.name(true)} (${kind.second}) — ${flavour.ta}."
        )

        return out
    }

    /** House that is [steps]-th counted from [house] (house itself = 1st). */
    private fun relHouseFrom(house: Int, steps: Int): Int = ((house + steps - 2) % 12) + 1

    private fun ordinalSuffix(n: Int): String = when (n) {
        1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th"
    }

    // ------------------------------------------------------------------
    // Domain assembly
    // ------------------------------------------------------------------

    private data class CuspSpec(
        val house: Int,
        val favorable: Set<Int>,
        val denial: Set<Int>,
        val weight: Double
    )

    private fun cuspSummaryPoint(ctx: Ctx, spec: CuspSpec): PredictionPoint {
        val score = scoreCusp(ctx, spec.house, spec.favorable, spec.denial)
        val lords = cuspLords(ctx.result, spec.house)
        return PredictionPoint(
            en = "${spec.house}${ordinalSuffix(spec.house)} cusp promise ${score}% " +
                "(Sub-Lord ${lords.sub.name(false)}, Star-Lord ${lords.star.name(false)}).",
            ta = "${spec.house}ஆம் பாவ வாக்குறுதி $score% (உபநாதன் ${lords.sub.name(true)}, நட்சத்திர அதிபதி ${lords.star.name(true)})."
        )
    }

    private fun buildDomain(
        ctx: Ctx,
        key: String,
        titleEn: String,
        titleTa: String,
        specs: List<CuspSpec>,
        extraPoints: List<PredictionPoint> = emptyList(),
        extraWarnings: List<PredictionPoint> = emptyList()
    ): DomainPrediction {
        val primary = specs.first()
        val analysis = analyseCusp(ctx, primary.house, primary.favorable, primary.denial)
        val score = specs.sumOf { spec ->
            scoreCusp(ctx, spec.house, spec.favorable, spec.denial) * spec.weight
        }.toInt().coerceIn(0, 100)
        val verdict = verdictFor(score)
        val secondarySummaries = specs.drop(1).map { cuspSummaryPoint(ctx, it) }
        return DomainPrediction(
            domainKey = key,
            titleEn = titleEn,
            titleTa = titleTa,
            scorePercent = score,
            verdictEn = verdict.en,
            verdictTa = verdict.ta,
            points = (analysis.points + secondarySummaries + extraPoints).distinctBy { it.en },
            warnings = (analysis.warnings + extraWarnings).distinctBy { it.en }
        )
    }

    private val marriageReadings: Map<Int, PredictionPoint> = mapOf(
        1 to PredictionPoint("ideal couple bond", "இணையான தம்பதி பிணைப்பு"),
        2 to PredictionPoint("wealth / gains through spouse", "வாழ்க்கைத் துணையால் செல்வம் / ஆதாயம்"),
        3 to PredictionPoint("separate home / independence after marriage", "திருமணத்திற்குப் பின் தனி இல்லம் / சுதந்திரம்"),
        4 to PredictionPoint("property focus; lower mutual attraction", "சொத்தில் கவனம்; குறைந்த பரஸ்பர ஈர்ப்பு"),
        5 to PredictionPoint("deep love and children", "ஆழ்ந்த அன்பும் குழந்தைகளும்"),
        6 to PredictionPoint("conflict / legal friction", "மோதல் / சட்டச் சிக்கல்"),
        7 to PredictionPoint("mutual respect and status", "பரஸ்பர மரியாதையும் அந்தஸ்தும்"),
        8 to PredictionPoint("distress / danger in married life", "திருமண வாழ்வில் துன்பம் / ஆபத்து"),
        9 to PredictionPoint("second-marriage / separation indication", "இரண்டாம் திருமணம் / பிரிவு அறிகுறி"),
        10 to PredictionPoint("spouse as business partner; low satisfaction", "வாழ்க்கைத் துணை வணிக நோக்கில்; குறைந்த திருப்தி"),
        11 to PredictionPoint("high happiness after marriage", "திருமணத்திற்குப் பின் உயர்ந்த மகிழ்ச்சி"),
        12 to PredictionPoint("incompatibility / separation risk", "பொருந்தாமை / பிரிவு அபாயம்")
    )

    /** Houses whose significations drive DBAS timing for a domain. */
    private val domainTargetHouses: Map<String, Set<Int>> = mapOf(
        "MARRIAGE" to setOf(2, 7, 11),
        "CAREER" to setOf(2, 6, 7, 10, 11),
        "EDUCATION" to setOf(4, 9, 11),
        "HEALTH" to setOf(1, 3, 5, 7, 9, 11),
        "CHILDREN" to setOf(2, 5, 11),
        "PROPERTY" to setOf(4, 11, 12),
        "FOREIGN" to setOf(3, 9, 12),
        "WEALTH" to setOf(2, 5, 9, 11),
        "LEGAL" to setOf(3, 6, 10, 11)
    )

    fun predict(result: ChartResult, now: Instant = Instant.now()): PredictionReport {
        val ctx = Ctx(result)
        val domains = mutableListOf<DomainPrediction>()

        // ---- Marriage (7th cusp) ----
        run {
            val sub7 = cuspLords(result, 7).sub
            val matrix = ctx.sigByPlanet[sub7].orEmpty().sorted().map { h ->
                val reading = marriageReadings.getValue(h)
                PredictionPoint(
                    en = "7th Sub-Lord ${sub7.name(false)} connects house $h — ${reading.en}.",
                    ta = "7ஆம் பாவ உபநாதன் ${sub7.name(true)} ${h}ஆம் பாவத்தை இணைக்கிறது — ${reading.ta}."
                )
            }
            val punarphooWarnings = if (KpSignificatorEngine.hasPunarphoo(result)) {
                listOf(
                    PredictionPoint(
                        en = "Punarphoo Dosha present (Moon–Saturn linked) — marriage delay / " +
                            "postponements are indicated until Saturn enters the ruling planets.",
                        ta = "புனர்பூ தோஷம் உள்ளது (சந்திரன்–சனி இணைப்பு) — சனி ருலிங் பிளானெட்களில் வரும் வரை திருமண தாமதம் / ஒத்திவைப்பு குறிக்கப்படுகிறது."
                    )
                )
            } else {
                emptyList()
            }
            domains += buildDomain(
                ctx, "MARRIAGE", "Marriage", "திருமணம்",
                specs = listOf(
                    CuspSpec(7, setOf(2, 7, 11), setOf(1, 6, 10), 1.0)
                ),
                extraPoints = matrix,
                extraWarnings = punarphooWarnings
            )
        }

        // ---- Career (10th primary 70% + 7th business 30%) ----
        run {
            val sub10 = cuspLords(result, 10).sub
            val sig10 = ctx.sigByPlanet[sub10].orEmpty()
            val extras = mutableListOf<PredictionPoint>()
            val trikona = listOf(2, 6, 10).filter { it in sig10 }
            if (trikona.isNotEmpty()) {
                extras += PredictionPoint(
                    en = "Karma Trikona (2 < 6 < 10): 10th Sub-Lord ${sub10.name(false)} connects " +
                        "${housesText(trikona.toSet())} — foundation, effort and result linked.",
                    ta = "கர்ம திரிகோணம் (2 < 6 < 10): 10ஆம் பாவ உபநாதன் ${sub10.name(true)} ${housesText(trikona.toSet())}ஐ இணைக்கிறது — அடித்தளம், முயற்சி, பலன் இணைந்துள்ளன."
                )
            }
            val warnings = mutableListOf<PredictionPoint>()
            if (9 in sig10) {
                warnings += PredictionPoint(
                    en = "9th house (12th from 10th) linked by 10th Sub-Lord ${sub10.name(false)} — " +
                        "excess leisure / detachment can harm career progress.",
                    ta = "9ஆம் பாவம் (10இடமிருந்து 12ஆம் இடம்) 10ஆம் பாவ உபநாதன் ${sub10.name(true)}ஆல் இணைக்கப்பட்டது — அதிக ஓய்வு / பற்றின்மை தொழில் முன்னேற்றத்தைப் பாதிக்கலாம்."
                )
            }
            extras += PredictionPoint(
                en = "Career promise blends the 10th cusp (70% execution) with the 7th business link (30%).",
                ta = "தொழில் வாக்குறுதி 10ஆம் பாவத்தையும் (70%) 7ஆம் பாவ வணிக இணைப்பையும் (30%) கலந்தது."
            )
            domains += buildDomain(
                ctx, "CAREER", "Career & Business", "தொழில் & வேலை",
                specs = listOf(
                    CuspSpec(10, setOf(2, 6, 10, 11), setOf(5, 9, 12), 0.7),
                    CuspSpec(7, setOf(2, 7, 10, 11), setOf(5, 9, 12), 0.3)
                ),
                extraPoints = extras,
                extraWarnings = warnings
            )
        }

        // ---- Education (9th higher + 4th formal, 50/50) ----
        run {
            domains += buildDomain(
                ctx, "EDUCATION", "Education", "கல்வி",
                specs = listOf(
                    CuspSpec(9, setOf(4, 9, 11), setOf(3, 5, 8, 12), 0.5),
                    CuspSpec(4, setOf(4, 9, 11), setOf(3, 5, 8, 12), 0.5)
                ),
                extraPoints = listOf(
                    PredictionPoint(
                        en = "4th house = formal / structured learning; 9th = research and intuition " +
                            "(4th is 8th to the 9th, so the 9th drives higher studies).",
                        ta = "4ஆம் பாவம் = முறையான / கட்டமைக்கப்பட்ட கல்வி; 9ஆம் பாவம் = ஆராய்ச்சி மற்றும் உள்ளுணர்வு (4ஆம் பாவம் 9இடமிருந்து 8ஆம் இடம், எனவே உயர்கல்வியை 9ஆம் பாவம் இயக்கும்)."
                    )
                )
            )
        }

        // ---- Health (6th primary + 5th recovery; treatment by 5th CSL) ----
        run {
            val fifthCsl = cuspLords(result, 5).sub
            val treatment = treatmentModality(fifthCsl)
            val warnings = mutableListOf<PredictionPoint>()
            val failHits = (ctx.sigByPlanet[fifthCsl].orEmpty() +
                ctx.sigByPlanet[cuspLords(result, 6).sub].orEmpty())
                .intersect(setOf(4, 10, 12))
            if (failHits.isNotEmpty()) {
                warnings += PredictionPoint(
                    en = "Treatment-failure houses (${housesText(failHits)}) are linked by the " +
                        "5th/6th Sub-Lords — expect slower or repeated treatment.",
                    ta = "சிகிச்சை தோல்வி பாவங்கள் (${housesText(failHits)}) 5/6ஆம் பாவ உபநாதன்களால் இணைக்கப்பட்டுள்ளன — மெதுவான அல்லது மீண்டும் மீண்டும் சிகிச்சை எதிர்பார்க்கலாம்."
                )
            }
            domains += buildDomain(
                ctx, "HEALTH", "Health & Treatment", "ஆரோக்கியம் & சிகிச்சை",
                specs = listOf(
                    CuspSpec(6, setOf(1, 3, 5, 7, 9, 11), setOf(6, 8, 12), 0.6),
                    CuspSpec(5, setOf(1, 3, 5, 7, 9, 11), setOf(6, 8, 12), 0.4)
                ),
                extraPoints = listOf(
                    PredictionPoint(
                        en = "Treatment method (from 5th Sub-Lord ${fifthCsl.name(false)}): ${treatment.en}.",
                        ta = "சிகிச்சை முறை (5ஆம் பாவ உபநாதன் ${fifthCsl.name(true)} இடமிருந்து): ${treatment.ta}."
                    )
                ),
                extraWarnings = warnings
            )
        }

        // ---- Children (5th; Jupiter karaka flavour) ----
        run {
            val jupiterHouses = ctx.sigByPlanet[Graha.JUPITER].orEmpty()
            val jupiterLinks = jupiterHouses.intersect(setOf(2, 5, 11))
            domains += buildDomain(
                ctx, "CHILDREN", "Children", "குழந்தை",
                specs = listOf(
                    CuspSpec(5, setOf(2, 5, 11), setOf(1, 4, 10), 1.0)
                ),
                extraPoints = listOf(
                    if (jupiterLinks.isNotEmpty()) {
                        PredictionPoint(
                            en = "Jupiter (children karaka) signifies ${housesText(jupiterLinks)} — " +
                                "supportive for progeny matters.",
                            ta = "குரு (குழந்தை காரகன்) ${housesText(jupiterLinks)}ஐக் குறிக்கிறது — குழந்தை விஷயங்களுக்கு ஆதரவானது."
                        )
                    } else {
                        PredictionPoint(
                            en = "Jupiter (children karaka) does not signify 2, 5 or 11 — " +
                                "children matters need extra care and timing support.",
                            ta = "குரு (குழந்தை காரகன்) 2, 5, 11 பாவங்களைக் குறிக்கவில்லை — குழந்தை விஷயங்களில் கூடுதல் கவனமும் தசா ஆதரவும் தேவை."
                        )
                    }
                )
            )
        }

        // ---- Property (4th; source influence + sale/loss cautions) ----
        run {
            val sub4 = cuspLords(result, 4).sub
            val sig4 = ctx.sigByPlanet[sub4].orEmpty()
            val extras = mutableListOf<PredictionPoint>()
            if (2 in sig4) {
                extras += PredictionPoint(
                    en = "Source rule: 2nd linked to 4th — property may come through own money/savings.",
                    ta = "மூல விதி: 2ஆம் பாவம் 4ஆம் பாவத்துடன் இணைந்தது — சொத்து சொந்தப் பணத்தால் வரலாம்."
                )
            }
            if (6 in sig4) {
                extras += PredictionPoint(
                    en = "Source rule: 6th linked to 4th — property may come via loan/debt.",
                    ta = "மூல விதி: 6ஆம் பாவம் 4ஆம் பாவத்துடன் இணைந்தது — சொத்து கடன் மூலம் வரலாம்."
                )
            }
            val warnings = mutableListOf<PredictionPoint>()
            val saleHits = sig4.intersect(setOf(3, 5, 10))
            if (saleHits.isNotEmpty()) {
                warnings += PredictionPoint(
                    en = "Sale-linked houses (${housesText(saleHits)}) connected — property may be " +
                        "sold or expenses on property are indicated.",
                    ta = "விற்பனை தொடர்பு பாவங்கள் (${housesText(saleHits)}) இணைந்துள்ளன — சொத்து விற்பனை அல்லது சொத்துச் செலவுகள் குறிக்கப்படுகின்றன."
                )
            }
            val lossHits = sig4.intersect(setOf(6, 8))
            if (lossHits.isNotEmpty()) {
                warnings += PredictionPoint(
                    en = "Loss-linked houses (${housesText(lossHits)}) connected — risk of loss/damage " +
                        "to property; insure and verify documents carefully.",
                    ta = "இழப்பு தொடர்பு பாவங்கள் (${housesText(lossHits)}) இணைந்துள்ளன — சொத்து இழப்பு/சேத அபாயம்; காப்பீடு செய்து ஆவணங்களைக் கவனமாகச் சரிபார்க்கவும்."
                )
            }
            domains += buildDomain(
                ctx, "PROPERTY", "Property & Vehicle", "வீடு & வாகனம்",
                specs = listOf(
                    CuspSpec(4, setOf(4, 11, 12), setOf(6, 8), 1.0)
                ),
                extraPoints = extras,
                extraWarnings = warnings
            )
        }

        // ---- Foreign (12th primary + 9th; Rahu cross-check) ----
        run {
            val rahuHouses = ctx.sigByPlanet[Graha.RAHU].orEmpty()
            val rahuLinks = rahuHouses.intersect(setOf(9, 12))
            domains += buildDomain(
                ctx, "FOREIGN", "Foreign Travel & Settlement", "வெளிநாடு பயணம் & குடியேற்றம்",
                specs = listOf(
                    CuspSpec(12, setOf(3, 9, 12), setOf(2, 4, 11), 0.5),
                    CuspSpec(9, setOf(3, 9, 12), setOf(2, 4, 11), 0.5)
                ),
                extraPoints = listOf(
                    if (rahuLinks.isNotEmpty()) {
                        PredictionPoint(
                            en = "Rahu signifies ${housesText(rahuLinks)} — strong foreign connection " +
                                "(amplified / cross-border flavour).",
                            ta = "ராகு ${housesText(rahuLinks)}ஐக் குறிக்கிறது — வலுவான வெளிநாட்டு இணைப்பு (பெருக்கப்பட்ட / எல்லை தாண்டிய தன்மை)."
                        )
                    } else {
                        PredictionPoint(
                            en = "Rahu does not signify 9 or 12 — foreign results depend mainly on " +
                                "the 9th/12th Sub-Lords and timing.",
                            ta = "ராகு 9 அல்லது 12ஆம் பாவத்தைக் குறிக்கவில்லை — வெளிநாட்டுப் பலன் முக்கியமாக 9/12 உபநாதன்களையும் தசா காலத்தையும் சார்ந்தது."
                        )
                    }
                )
            )
        }

        // ---- Wealth (11th primary + 2nd) ----
        domains += buildDomain(
            ctx, "WEALTH", "Wealth & Gains", "செல்வம் & ஆதாயம்",
            specs = listOf(
                CuspSpec(11, setOf(2, 5, 9, 11), setOf(6, 8, 12), 0.6),
                CuspSpec(2, setOf(2, 5, 9, 11), setOf(6, 8, 12), 0.4)
            )
        )

        // ---- Legal (6th: win vs loss houses) ----
        domains += buildDomain(
            ctx, "LEGAL", "Litigation", "வழக்கு",
            specs = listOf(
                CuspSpec(6, setOf(3, 6, 10, 11), setOf(5, 8, 12), 1.0)
            ),
            extraPoints = listOf(
                PredictionPoint(
                    en = "Win indicated by 3, 6, 10, 11; loss/delay by 5, 8, 12 — read with the 6th Sub-Lord above.",
                    ta = "வெற்றி 3, 6, 10, 11ஆல்; தோல்வி/தாமதம் 5, 8, 12ஆல் குறிக்கப்படும் — மேலே உள்ள 6ஆம் பாவ உபநாதனுடன் சேர்த்துப் படிக்கவும்."
                )
            )
        )

        return PredictionReport(domains = domains, timing = buildTiming(ctx, now))
    }

    // ------------------------------------------------------------------
    // DBAS timing
    // ------------------------------------------------------------------

    private fun buildTiming(ctx: Ctx, now: Instant): DbasTiming? {
        val result = ctx.result
        val birth = result.input.localDateTime.atZone(result.input.zoneId).toInstant()
        val chain = Vimshottari.runningChain(birth, result.moon.siderealLon, now, levels = 3)
        if (chain.size < 3) return null
        val (md, bd, ad) = chain
        val lords = listOf(md.lord, bd.lord, ad.lord)

        fun aligns(graha: Graha, target: Set<Int>): Boolean =
            ctx.sigByPlanet[graha].orEmpty().intersect(target).isNotEmpty()

        val activeLevels = domainTargetHouses.mapValues { (_, target) ->
            lords.count { aligns(it, target) }
        }

        // Next Antara (within the current Mahadasha) where MD+BD+AD all align.
        val nextAligned = HashMap<String, Instant?>()
        for ((key, target) in domainTargetHouses) {
            var found: Instant? = null
            if (aligns(md.lord, target)) {
                outer@ for (candBd in Vimshottari.subPeriodsOf(md)) {
                    if (candBd.end <= now || !aligns(candBd.lord, target)) continue
                    for (candAd in Vimshottari.subPeriodsOf(candBd)) {
                        if (candAd.end <= now) continue
                        if (aligns(candAd.lord, target)) {
                            found = candAd.end
                            break@outer
                        }
                    }
                }
            }
            nextAligned[key] = found
        }

        return DbasTiming(
            mdLord = md.lord,
            bdLord = bd.lord,
            adLord = ad.lord,
            adEnd = ad.end,
            activeLevels = activeLevels,
            nextAlignedEnd = nextAligned
        )
    }
}
