package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.Ayanamsa
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.PlanetPosition
import com.universalrp.rpastrology.engine.SwissEphBridge
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * The 5-Gate Multi-System Convergence architecture (owner 0.8.15).
 *
 * One KP verdict is only as good as the systems that agree with it, so
 * every [BrainAnswer] is now scored by five independent gates:
 *
 *  1. **KP 4-Step + SSL natal promise** — [FourStepEngine] on the
 *     question's deciding cusp (Primary vs Secondary significators).
 *  2. **Moon Vimshottari DBA** — the Dasha–Bhukti–Antara running today,
 *     via [Vimshottari] and the same windows [KpBrainEngine] prints.
 *  3. **KP transit + Ashtakavarga Kakshya** — [AshtakavargaEngine]
 *     `kakshyaHasBindu` on today's transits (day-level filter).
 *  4. **Independent cross-check** — a majority vote of
 *     [TajakaVarshaphalaEngine] (annual return / Muntha / Mudda),
 *     [BnnEngine] (Bhrigu Nandi Nadi rasi trines) and
 *     [WesternTimingEngine] (annual profection + 90° midpoints).
 *  5. **Boundary & birth-time penalty** — [BoundarySensitivityEngine].
 *
 * The result is reported, never asserted: a 5/5 reading still means "the
 * systems agree", not "this will happen". Gates that need the ephemeris
 * degrade to "not confirmed" with a stated reason instead of guessing.
 */
object ConvergenceEngine {

    /** Number of gates scored. */
    const val GATE_COUNT: Int = 5

    /** Shown next to the badge so the badge can never read as certainty. */
    const val CERTAINTY_NOTE_EN: String =
        "Systems agreeing is a strength signal, not a guarantee — astrology guides, it does not decree."
    const val CERTAINTY_NOTE_TA: String =
        "கணிப்புகள் ஒத்துப்போவது வலிமையின் அறிகுறி மட்டுமே, உறுதி அல்ல — ஜோதிடம் வழிகாட்டும், தீர்ப்பு அளிக்காது."

    /** Largest birth-time boundary deduction applied to a headline %%. */
    const val MAX_BOUNDARY_PENALTY: Int = 8

    /** Lowest confidence any answer can be discounted to (the long-standing
     *  35–95 band every answer card and test already relies on). */
    const val MIN_CONFIDENCE: Int = 35

    /** Highest confidence any answer can carry (never 100). */
    const val MAX_CONFIDENCE: Int = 95

    /**
     * Confidence ceiling implied by a gate count (owner 0.8.16).
     *
     * The badge is the headline honesty signal, so the % can never sit
     * above it: 2/5 agreeing systems cap the answer at 52%, 3/5 at 70%,
     * 4/5 at 86% and only a full 5/5 allows 95%. A high percentage next
     * to a red low badge was exactly the contradiction this removes.
     */
    fun confidenceCap(passedCount: Int): Int = when {
        passedCount >= GATE_COUNT -> MAX_CONFIDENCE
        passedCount == 4 -> 86
        passedCount == 3 -> 70
        passedCount == 2 -> 52
        else -> 40
    }

    /**
     * Headline confidence after the 5-Gate ratio and the Gate-5 boundary
     * penalty (owner 0.8.16): `min(base, cap) − boundaryPoints`, clamped
     * to [MIN_CONFIDENCE], [MAX_CONFIDENCE].
     *
     * Two invariants: the fusion never *raises* a number, and it never
     * lifts an already-low base back up to [MIN_CONFIDENCE] — a surgery
     * card that scores 20% safety stays at 20%, it does not become 35%.
     * For every ordinary answer (base ≥ 35%) the result stays inside the
     * long-standing 35–95 band the cards and tests assume.
     */
    fun fuseConfidence(
        baseConfidence: Int,
        passedCount: Int,
        boundaryPenaltyPoints: Int
    ): Int {
        val cap = confidenceCap(passedCount)
        val penalty = boundaryPenaltyPoints.coerceIn(0, MAX_BOUNDARY_PENALTY)
        val floor = minOf(MIN_CONFIDENCE, baseConfidence)
        return (minOf(baseConfidence, cap) - penalty)
            .coerceIn(floor, MAX_CONFIDENCE)
    }

    /** [fuseConfidence] for an already-scored [Report]. */
    fun fuseConfidence(baseConfidence: Int, report: Report): Int =
        fuseConfidence(baseConfidence, report.passedCount, report.boundary.penaltyPoints)

    /**
     * Bilingual one-line explanation of a discounted confidence, or ""
     * when the gates did not change the number. Printed under the % on
     * the answer card so a lower figure is never mysterious.
     */
    fun confidenceNote(
        baseConfidence: Int,
        passedCount: Int,
        boundaryPenaltyPoints: Int,
        tamil: Boolean
    ): String {
        val fused = fuseConfidence(baseConfidence, passedCount, boundaryPenaltyPoints)
        if (fused >= baseConfidence) return ""
        val capped = baseConfidence > confidenceCap(passedCount)
        val penalty = boundaryPenaltyPoints.coerceIn(0, MAX_BOUNDARY_PENALTY)
        val gateTextEn = "$passedCount/$GATE_COUNT systems agree, so the confidence is capped at " +
            "${confidenceCap(passedCount)}%"
        val gateTextTa = "${GATE_COUNT}இல் $passedCount கணிப்புகள் மட்டுமே ஒத்துப்போகின்றன — " +
            "நம்பகத்தன்மை ${confidenceCap(passedCount)}% ஆக வரம்பிடப்பட்டது"
        val boundaryTextEn = "$penalty points deducted for birth-time boundary sensitivity"
        val boundaryTextTa = "பிறப்பு நேர எல்லை உணர்திறனுக்காக $penalty புள்ளிகள் கழிக்கப்பட்டன"
        val partsEn = listOfNotNull(
            if (capped) gateTextEn else null,
            if (penalty > 0) boundaryTextEn else null
        )
        val partsTa = listOfNotNull(
            if (capped) gateTextTa else null,
            if (penalty > 0) boundaryTextTa else null
        )
        val en = partsEn.joinToString("; ").ifBlank { gateTextEn }
        val ta = partsTa.joinToString("; ").ifBlank { gateTextTa }
        return if (tamil) "$ta — $fused%" else "$en — $fused%"
    }

    data class GateResult(
        val index: Int,
        val titleEn: String,
        val titleTa: String,
        val passed: Boolean,
        val detailEn: String,
        val detailTa: String
    ) {
        /** "✓" / "✗" for compact badges and PDF rows. */
        val mark: String get() = if (passed) "✓" else "✗"
    }

    data class Report(
        val gates: List<GateResult>,
        val boundary: BoundarySensitivityEngine.BoundaryReport
    ) {
        /** 0..[GATE_COUNT]; clamped so a badge can never print 6/5. */
        val passedCount: Int get() = gates.count { it.passed }.coerceIn(0, GATE_COUNT)

        /** "4/5 Systems Agree" / "4/5 கணிப்புகள் ஒத்துப்போகின்றன". */
        fun badge(tamil: Boolean): String = if (tamil) {
            "$passedCount/$GATE_COUNT கணிப்புகள் ஒத்துப்போகின்றன"
        } else {
            "$passedCount/$GATE_COUNT Systems Agree"
        }

        /** "①KP 4-step ✓ · ②Vimshottari DBA ✓ · …" */
        val summaryEn: String get() = summary(false)
        val summaryTa: String get() = summary(true)

        val boundaryWarningsEn: List<String> get() = boundary.warningsEn
        val boundaryWarningsTa: List<String> get() = boundary.warningsTa

        fun summary(tamil: Boolean): String = gates
            .sortedBy { it.index }
            .joinToString(" · ") { gate ->
                val marks = "①②③④⑤"
                "${marks.getOrElse(gate.index - 1) { '·' }}" +
                    (if (tamil) gate.titleTa else gate.titleEn) + " " + gate.mark
            }

        fun gate(index: Int): GateResult? = gates.firstOrNull { it.index == index }
    }

    /**
     * Scores all five gates for [question] at [today]. [transitChart] is
     * the ephemeris snapshot of the day (see [transitSnapshot]); when it
     * is null the transit-dependent gates report "not confirmed" with the
     * reason instead of inventing an answer.
     */
    fun evaluate(
        natal: ChartResult,
        question: BrainQuestion,
        settings: AstrologySettings = AstrologySettings.DEFAULT,
        today: LocalDate,
        transitChart: ChartResult? = null,
        transitPlanets: List<PlanetPosition> = emptyList(),
        activeDashaLord: Graha? = null
    ): Report {
        val boundary = BoundarySensitivityEngine.analyse(natal)
        val gates = listOf(
            gateFourStep(natal, question),
            gateDasha(natal, question, settings, today),
            gateKakshya(natal, transitPlanets),
            gateCrossCheck(natal, question, settings, today, transitChart, activeDashaLord),
            gateBoundary(boundary)
        )
        return Report(gates = gates, boundary = boundary)
    }

    // ---- Gate 1: KP 4-Step + SSL natal promise --------------------------

    private fun gateFourStep(natal: ChartResult, question: BrainQuestion): GateResult {
        val cusp = question.primaryCusp
        val levels = RulingPlanets.levelsOf(natal.cuspLonSafe(cusp))
        val promised = FourStepEngine.evaluateCuspPromise(
            natal, cusp, question.favHouses, question.denHouses
        )
        val sslProfile = FourStepEngine.profileOf(natal, levels.subSubLord)
        val sslHits = sslProfile.primaryHouses.filter { it in question.favHouses }.sorted()
        val cslPrimary = FourStepEngine.profileOf(natal, levels.subLord)
            .primaryHouses.sorted()
        return GateResult(
            index = 1,
            titleEn = "KP 4-Step",
            titleTa = "KP 4-படி",
            passed = promised,
            detailEn = "Cusp $cusp → Star ${levels.starLord.en}, Sub (CSL) ${levels.subLord.en} " +
                "(primary houses ${cslPrimary.joinToString(", ").ifEmpty { "none" }}), " +
                "Sub-Sub ${levels.subSubLord.en} (primary houses " +
                "${sslHits.joinToString(", ").ifEmpty { "none" }}): 4-step promise " +
                (if (promised) "holds" else "does not hold"),
            detailTa = "${cusp}ஆம் பாவம் → நட்சத்திர நாதன் ${levels.starLord.ta}, " +
                "உபநாதன் ${levels.subLord.ta}, உப-உபநாதன் ${levels.subSubLord.ta} " +
                "(சாதக பாவங்கள் ${sslHits.joinToString(", ").ifEmpty { "எதுவுமில்லை" }}): " +
                "4-படி வாக்குறுதி " + (if (promised) "உள்ளது" else "இல்லை")
        )
    }

    // ---- Gate 2: Moon Vimshottari Dasha–Bhukti–Antara --------------------

    private fun gateDasha(
        natal: ChartResult,
        question: BrainQuestion,
        settings: AstrologySettings,
        today: LocalDate
    ): GateResult {
        // Natal-nature questions (owner 0.8.16): "love or arranged?",
        // "marital harmony", "lifelong traits" are not about today's
        // running sub-period, so Gate 2 looks for support anywhere in the
        // chart's Dasha–Bhukti sequence instead of failing on today alone.
        if (question.timeless) {
            return gateDashaTimeless(natal, question, settings, today)
        }
        val zone = natal.input.zoneId
        val birth = natal.input.localDateTime.atZone(zone).toInstant()
        val at = today.atTime(12, 0).atZone(zone).toInstant()
        val chain = Vimshottari.runningChain(
            birth, natal.moon.siderealLon, at, levels = 3, yearDays = settings.yearDays
        )
        val lords = chain.map { it.lord }
        val hitting = lords.filter { lord ->
            FourStepEngine.profileOf(natal, lord).primaryHouses.any { it in question.favHouses }
        }
        val passed = lords.size >= 2 && hitting.size >= 2
        val chainEn = lords.joinToString("–") { it.en }.ifEmpty { "—" }
        val chainTa = lords.joinToString("–") { it.ta }.ifEmpty { "—" }
        return GateResult(
            index = 2,
            titleEn = "Vimshottari DBA",
            titleTa = "விம்சோத்தரி தசா",
            passed = passed,
            detailEn = "Running Dasha–Bhukti–Antara $chainEn at $today: " +
                "${hitting.size} of ${lords.size} lords promise the favorable houses " +
                question.favHouses.sorted().joinToString(", "),
            detailTa = "$today அன்று ஓடும் தசா–புக்தி–அந்தரம் $chainTa: " +
                "${lords.size} நாதர்களில் ${hitting.size} பேர் சாதக பாவங்களை " +
                "(${question.favHouses.sorted().joinToString(", ")}) குறிக்கின்றனர்"
        )
    }

    /**
     * Gate 2 for natal-nature questions (owner 0.8.16): scores the whole
     * life-long Mahadasha × Bhukti grid (12 dashas × 9 bhuktis) and passes
     * when at least one Dasha–Bhukti pair carries the question's favourable
     * houses — chart-level support, independent of today's running Antara.
     * A chart with no supporting pair still fails, so the gate never turns
     * into a free pass.
     */
    private fun gateDashaTimeless(
        natal: ChartResult,
        question: BrainQuestion,
        settings: AstrologySettings,
        today: LocalDate
    ): GateResult {
        val zone = natal.input.zoneId
        val birth = natal.input.localDateTime.atZone(zone).toInstant()
        val dashas = Vimshottari.mahadashas(
            birth, natal.moon.siderealLon, count = 12, yearDays = settings.yearDays
        )
        fun promises(lord: Graha): Boolean =
            FourStepEngine.profileOf(natal, lord).primaryHouses.any { it in question.favHouses }
        val supporting = ArrayList<Pair<Graha, Graha>>()
        var pairs = 0
        for (md in dashas) {
            for (bd in Vimshottari.bhuktisOf(md, settings.yearDays)) {
                pairs++
                if (promises(md.lord) && promises(bd.lord)) supporting += md.lord to bd.lord
            }
        }
        val houses = question.favHouses.sorted().joinToString(", ")
        val examplesEn = supporting.take(3)
            .joinToString(", ") { (d, b) -> d.en + "–" + b.en }
            .ifEmpty { "—" }
        val examplesTa = supporting.take(3)
            .joinToString(", ") { (d, b) -> d.ta + "–" + b.ta }
            .ifEmpty { "—" }
        return GateResult(
            index = 2,
            titleEn = "Vimshottari DBA",
            titleTa = "விம்சோத்தரி தசா",
            passed = supporting.isNotEmpty(),
            detailEn = "Natal question at $today: ${supporting.size} of $pairs Dasha–Bhukti " +
                "pairs across the whole chart promise the favourable houses $houses " +
                "(e.g. $examplesEn) — chart-level support, not today's running sub-period.",
            detailTa = "$today அன்று நிலைத்தன்மைக் கேள்வி: முழு ஜாதகத்தின் $pairs தசா–புக்தி " +
                "இணைகளில் ${supporting.size} இணைகள் சாதக பாவங்களை ($houses) குறிக்கின்றன " +
                "(எ.கா. $examplesTa) — இது ஜாதக அளவிலான ஆதரவு; இன்று ஓடும் துணைக் காலத்தைச் சார்ந்தது அல்ல."
        )
    }

    // ---- Gate 3: KP transit + Ashtakavarga Kakshya -----------------------

    private fun gateKakshya(
        natal: ChartResult,
        transitPlanets: List<PlanetPosition>
    ): GateResult {
        if (transitPlanets.isEmpty()) {
            return GateResult(
                index = 3,
                titleEn = "Transit Kakshya",
                titleTa = "கோச்சார கட்சியா",
                passed = false,
                detailEn = "Transit positions unavailable (ephemeris not supplied) — Kakshya filter not applied.",
                detailTa = "கோச்சார நிலைகள் கிடைக்கவில்லை (எஃபெமரிஸ் இல்லை) — கட்சியா வடிகட்டி பயன்படுத்தப்படவில்லை."
            )
        }
        val scores = AshtakavargaEngine.transitKakshyaScore(natal, transitPlanets)
        val watched = listOf(Graha.JUPITER, Graha.SATURN, Graha.MOON, Graha.SUN).filter { it in scores }
        val supportive = watched.filter { graha ->
            val (sav, bindu) = scores.getValue(graha)
            bindu && sav >= 25
        }
        fun line(graha: Graha, tamil: Boolean): String {
            val (sav, bindu) = scores.getValue(graha)
            val pos = transitPlanets.first { it.graha == graha }
            val kakshya = AshtakavargaEngine.kakshyaLord(pos.siderealLon)
            val kakshyaName = if (kakshya == null) {
                if (tamil) "லக்னம்" else "Lagna"
            } else {
                kakshya.name(tamil)
            }
            return if (tamil) {
                "${graha.ta} (${Names.sign(pos.signIndex, true)}): SAV $sav, கட்சியா $kakshyaName " +
                    if (bindu) "— பிந்து உள்ளது" else "— பிந்து இல்லை"
            } else {
                "${graha.en} in ${Names.sign(pos.signIndex, false)}: SAV $sav, Kakshya $kakshyaName " +
                    if (bindu) "— bindu present" else "— no bindu"
            }
        }
        val passed = supportive.isNotEmpty()
        return GateResult(
            index = 3,
            titleEn = "Transit Kakshya",
            titleTa = "கோச்சார கட்சியா",
            passed = passed,
            detailEn = watched.joinToString("; ") { line(it, false) } +
                (if (passed) " — day-level support present" else " — no day-level support"),
            detailTa = watched.joinToString("; ") { line(it, true) } +
                (if (passed) " — நாள் அளவில் ஆதரவு உள்ளது" else " — நாள் அளவில் ஆதரவு இல்லை")
        )
    }

    // ---- Gate 4: independent cross-check (majority vote) -----------------

    private fun gateCrossCheck(
        natal: ChartResult,
        question: BrainQuestion,
        settings: AstrologySettings,
        today: LocalDate,
        transitChart: ChartResult?,
        activeDashaLord: Graha?
    ): GateResult {
        val tajaka = runCatching {
            TajakaVarshaphalaEngine.supportsHousesInYear(natal, today, question.favHouses, settings)
        }.getOrElse { false to "Annual (Tajaka) chart unavailable." }

        val bnn = if (transitChart == null) {
            false to "BNN needs a transit snapshot (ephemeris unavailable)."
        } else {
            BnnEngine.confirmTopic(natal, transitChart, question.id, question.category)
        }

        val western = if (transitChart == null) {
            false to "Western timing needs a transit snapshot (ephemeris unavailable)."
        } else {
            WesternTimingEngine.evaluate(natal, transitChart, today, question.favHouses, activeDashaLord)
        }

        val votes = listOf(tajaka.first, bnn.first, western.first).count { it }
        val passed = votes >= 2
        val karaka = BnnEngine.karakaFor(question.id, question.category)
        val profection = WesternTimingEngine.annualProfection(natal, today)
        val detailEn = "Tajaka annual: ${if (tajaka.first) "supports" else "does not support"} " +
            "(${tajaka.second}) · BNN ${karaka.en}: ${if (bnn.first) "confirms" else "does not confirm"} " +
            "(${bnn.second}) · Profection house ${profection.house} " +
            "Time Lord ${profection.timeLord.en}: ${if (western.first) "activates" else "does not activate"} " +
            "(${western.second}) · $votes/3 systems agree"
        val detailTa = "தஜக ஆண்டு: ${if (tajaka.first) "ஆதரவு" else "ஆதரவு இல்லை"} · " +
            "பிருஹு நந்தி நாடி ${karaka.name(true)}: ${if (bnn.first) "உறுதி" else "உறுதியில்லை"} · " +
            "மேற்கத்திய புரோஃபெக்ஷன் ${profection.house}ஆம் பாவம் " +
            "(ஆண்டு அதிபதி ${profection.timeLord.ta}): " +
            "${if (western.first) "தூண்டுகிறது" else "தூண்டவில்லை"} · " +
            "3 கணிப்புகளில் $votes ஒத்துப்போகின்றன"
        return GateResult(
            index = 4,
            titleEn = "Cross-check",
            titleTa = "சுயாதீன சரிபார்ப்பு",
            passed = passed,
            detailEn = detailEn,
            detailTa = detailTa
        )
    }

    // ---- Gate 5: boundary & birth-time penalty ---------------------------

    private fun gateBoundary(boundary: BoundarySensitivityEngine.BoundaryReport): GateResult {
        val passed = !boundary.isBoundarySensitive
        val detailEn = buildString {
            append("Lagna Sub-Lord margin ${formatMargin(boundary.lagnaSubLord.marginDeg)}° ")
            append("(≈${boundary.lagnaSubLord.secondsToFlip.toInt()} s), ")
            append("Sub-Sub margin ${formatMargin(boundary.lagnaSubSubLord.marginDeg)}° ")
            append("(≈${boundary.lagnaSubSubLord.secondsToFlip.toInt()} s), ")
            append("Moon star margin ${formatMargin(boundary.moonStar.marginDeg)}°, ")
            append("sensitive cusps ${boundary.sensitiveCusps.sorted().joinToString(", ").ifEmpty { "none" }}, ")
            append("penalty ${boundary.penaltyPoints} points")
        }
        val detailTa = buildString {
            append("லக்ன உபநாதன் எல்லை ${formatMargin(boundary.lagnaSubLord.marginDeg)}° ")
            append("(≈${boundary.lagnaSubLord.secondsToFlip.toInt()} வினாடி), ")
            append("உப-உப எல்லை ${formatMargin(boundary.lagnaSubSubLord.marginDeg)}°, ")
            append("சந்திர நட்சத்திர எல்லை ${formatMargin(boundary.moonStar.marginDeg)}°, ")
            append("உணர்திறன் பாவங்கள் ")
            append(boundary.sensitiveCusps.sorted().joinToString(", ").ifEmpty { "எதுவுமில்லை" })
            append(", அபாயப் புள்ளிகள் ${boundary.penaltyPoints}")
        }
        return GateResult(
            index = 5,
            titleEn = "Boundary",
            titleTa = "எல்லை ஆய்வு",
            passed = passed,
            detailEn = detailEn,
            detailTa = detailTa
        )
    }

    private fun formatMargin(value: Double): String = "%.3f".format(java.util.Locale.ENGLISH, value)

    private fun ChartResult.cuspLonSafe(cusp: Int): Double =
        cuspsSidereal[(cusp - 1).coerceIn(0, 11)]

    // ---- ephemeris helpers ----------------------------------------------

    /**
     * A transit [ChartResult] snapshot for [instant] built from an
     * injected sidereal provider: same birth data and cusps as [natal],
     * planets moved to [instant]. Null when fewer than five grahas are
     * available (nothing to cross-check).
     */
    fun transitSnapshot(
        natal: ChartResult,
        instant: Instant,
        siderealLonAt: (Graha, Instant) -> Double?
    ): ChartResult? {
        val positions = ArrayList<PlanetPosition>(9)
        for (graha in Names.GRAHAS_9) {
            val lon = runCatching { siderealLonAt(graha, instant) }.getOrNull() ?: continue
            positions += ChartEngine.positionOf(graha, lon)
        }
        // The nodes are always exactly opposite: derive the missing one
        // instead of reporting half an axis.
        val rahu = positions.firstOrNull { it.graha == Graha.RAHU }
        val ketu = positions.firstOrNull { it.graha == Graha.KETU }
        if (rahu != null && ketu == null) {
            positions += ChartEngine.positionOf(Graha.KETU, rahu.siderealLon + 180.0)
        }
        if (ketu != null && rahu == null) {
            positions += ChartEngine.positionOf(Graha.RAHU, ketu.siderealLon + 180.0)
        }
        if (positions.size < 5) return null
        positions.sortBy { KpSignificatorEngine.GRAHA_ORDER.indexOf(it.graha) }
        return natal.copy(planets = positions)
    }

    /**
     * Sidereal transit provider backed by the bundled Swiss Ephemeris,
     * shaped for [transitSnapshot] and the Brain's transit layer.
     */
    fun swissTransitProvider(settings: AstrologySettings): (Graha, Instant) -> Double? =
        { graha, instant ->
            runCatching {
                val jd = AstroMath.juldayUt(
                    LocalDateTime.ofInstant(instant, ZoneOffset.UTC), ZoneOffset.UTC
                )
                val ayanamsa = Ayanamsa.degFor(settings.ayanamsa, jd)
                val planetId = when (graha) {
                    Graha.SUN -> SwissEphBridge.SE_SUN
                    Graha.MOON -> SwissEphBridge.SE_MOON
                    Graha.MARS -> SwissEphBridge.SE_MARS
                    Graha.MERCURY -> SwissEphBridge.SE_MERCURY
                    Graha.JUPITER -> SwissEphBridge.SE_JUPITER
                    Graha.VENUS -> SwissEphBridge.SE_VENUS
                    Graha.SATURN -> SwissEphBridge.SE_SATURN
                    Graha.RAHU -> if (settings.trueNode) {
                        SwissEphBridge.SE_TRUE_NODE
                    } else {
                        SwissEphBridge.SE_MEAN_NODE
                    }
                    Graha.KETU -> SwissEphBridge.SE_MEAN_NODE
                    else -> return@runCatching null
                }
                val tropical = SwissEphBridge.calcUt(jd, planetId, SwissEphBridge.FLAGS_TRUEPOS_SPEED)[0]
                val sidereal = AstroMath.normalize360(tropical - ayanamsa)
                if (graha == Graha.KETU) AstroMath.normalize360(sidereal + 180.0) else sidereal
            }.getOrNull()
        }
}
