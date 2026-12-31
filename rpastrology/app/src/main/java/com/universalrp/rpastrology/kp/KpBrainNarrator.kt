package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.ChartResult
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Dynamic chart-specific narrator + specialist analyzers for the
 * KP Brain (owner 0.8.4): every Clear Answer card dynamically
 * names the ruling planets and their real-world meaning, states
 * whether the running Dasha–Bhukti supports the topic right now,
 * and adds one practical guidance line. Specialist helpers power
 * the dedicated analyzers: today's exact D-B-A-Sookshma with
 * activated life areas, live transit + Chandrashtamam/Tara +
 * Sade-Sati analysis, concrete career fields, the strict
 * government-job rule, the exact Punarpu Dosham algorithm, the
 * strict second-marriage rule, the next-12-months segmented
 * forecast, age-aware life-stage framing, calibrated risk
 * safety percentages, and the free-text year evaluator.
 * 100% offline; all computations come from the natal chart plus
 * the injected sidereal transit provider.
 */
object KpBrainNarrator {

    // ---------- shared significator helpers ----------

    /** Level weight of [planet] in [hs] (A=4, B=3, C=2, D=1, none=0). */
    fun levelWeight(hs: KpSignificatorEngine.HouseSignificators, planet: Graha): Int =
        when (planet) {
            in hs.levelA -> 4
            in hs.levelB -> 3
            in hs.levelC -> 2
            in hs.levelD -> 1
            else -> 0
        }

    fun weighted(
        all: List<KpSignificatorEngine.HouseSignificators>,
        planet: Graha,
        houses: Set<Int>
    ): Int = all.filter { it.house in houses }.sumOf { levelWeight(it, planet) }

    fun ordinalEn(n: Int): String = when (n) {
        1 -> "1st"; 2 -> "2nd"; 3 -> "3rd"; else -> "${n}th"
    }

    private fun fmtDate(d: LocalDate, tamil: Boolean): String =
        d.format(DateTimeFormatter.ofPattern("dd-MMM-yyyy", if (tamil) Locale("ta") else Locale.ENGLISH))

    // ---------- risk safety calibration (owner 0.8.4) ----------

    /**
     * Safety percentage for risk questions: promise-based base
     * adjusted by favorable/denying weights. For surgery the
     * favorable set IS the event houses, so a strong event
     * promise means LOW safety (inverted).
     */
    fun riskSafetyPct(
        promise: BrainPromise,
        favW: Int,
        denW: Int,
        transitSupport: Int,
        isSurgery: Boolean
    ): Int {
        var pct = when (promise) {
            BrainPromise.STRONG -> 82
            BrainPromise.MODERATE -> 60
            BrainPromise.MIXED -> 52
            BrainPromise.WEAK -> 35
        }
        pct += minOf(12, favW) - minOf(10, denW)
        if (transitSupport > 0) pct += 3
        pct = pct.coerceIn(5, 95)
        return if (isSurgery) 100 - pct else pct
    }

    /** >=75% Green (0), 45–74% Amber (1), <45% Red (2). */
    fun riskLevelForPct(pct: Int): Int = when {
        pct >= 75 -> 0
        pct >= 45 -> 1
        else -> 2
    }

    /** Bilingual pill + plain-language text for one risk level (0/1/2). */
    data class RiskFraming(
        val level: Int,
        val verdictEn: String,
        val verdictTa: String,
        val plainEn: String,
        val plainTa: String
    )

    /**
     * Single source of the risk wording (owner 0.8.16): the answer card
     * and the 5-Gate confidence fusion both read their pill/plain lines
     * from here, so a discounted safety % can never sit under a green
     * "Low Risk" pill.
     */
    fun riskFraming(level: Int): RiskFraming {
        val lvl = level.coerceIn(0, 2)
        return when (lvl) {
            0 -> RiskFraming(
                level = 0,
                verdictEn = "Low Risk (Safe)",
                verdictTa = "குறைந்த அபாயம் (பாதுகாப்பானது)",
                plainEn = "The chart shows protection on this matter — overall, risk looks low. " +
                    "Stay normally careful, and be extra attentive during the caution periods below.",
                plainTa = "இந்த விஷயத்தில் உங்கள் ஜாதகத்தில் பாதுகாப்பு அறிகுறி உள்ளது — மொத்தத்தில் " +
                    "அபாயம் குறைவாக உள்ளது. வழக்கமான கவனத்துடன் இருங்கள்; கீழே உள்ள எச்சரிக்கைக் " +
                    "காலங்களில் கூடுதல் கவனம் தேவை."
            )
            1 -> RiskFraming(
                level = 1,
                verdictEn = "Moderate Caution",
                verdictTa = "மிதமான கவனம் தேவை",
                plainEn = "The picture is mixed — there is some protection and some risk signals. " +
                    "Please be extra careful during the caution periods below.",
                plainTa = "நிலை கலவையானது — சிறிது பாதுகாப்பும் சிறிது எச்சரிக்கை அறிகுறிகளும் உள்ளன. " +
                    "கீழே உள்ள எச்சரிக்கைக் காலங்களில் கூடுதல் கவனம் தேவை."
            )
            else -> RiskFraming(
                level = 2,
                verdictEn = "High Caution",
                verdictTa = "அதிக எச்சரிக்கை தேவை",
                plainEn = "The chart shows elevated risk on this matter. Please be extra careful " +
                    "during the caution periods below and avoid unnecessary risks.",
                plainTa = "இந்த விஷயத்தில் உங்கள் ஜாதகத்தில் அதிக அபாய அறிகுறி உள்ளது. கீழே உள்ள " +
                    "எச்சரிக்கைக் காலங்களில் மிகுந்த கவனம் தேவை; தேவையற்ற அபாயங்களைத் தவிர்க்கவும்."
            )
        }
    }

    /** [riskFraming] straight from an already-computed safety percentage. */
    fun riskFramingForPct(pct: Int): RiskFraming = riskFraming(riskLevelForPct(pct))

    // ---------- free-text year detection ----------

    // ASCII lookarounds instead of \b: on Android \b is Unicode-aware
    // and a following Tamil letter would block the match ("2027ல்").
    private val YEAR_REGEX = Regex("(?<![0-9A-Za-z])(19\\d{2}|20\\d{2})(?![0-9A-Za-z])")

    /** First plausible year (1950–2100) mentioned in free text. */
    fun extractYear(text: String): Int? =
        YEAR_REGEX.find(text)?.groupValues?.get(1)?.toIntOrNull()
            ?.takeIf { it in 1950..2100 }

    // ---------- age awareness ----------

    fun ageYears(chart: ChartResult, today: LocalDate): Int {
        val birth = chart.input.localDateTime.toLocalDate()
        var age = today.year - birth.year
        if (today.monthValue < birth.monthValue ||
            (today.monthValue == birth.monthValue && today.dayOfMonth < birth.dayOfMonth)
        ) age--
        return age.coerceAtLeast(0)
    }

    private val LIFE_STAGE_IDS = setOf(
        "marriage_promise", "child_promise", "child_timing",
        "higher_education", "education_promise", "job_promise"
    )

    /**
     * Life-stage re-framing for natives older than 38: the topic
     * is read as ongoing quality/harmony/benefit instead of an
     * upcoming first event. Null when not applicable.
     */
    fun ageFrameLine(question: BrainQuestion, age: Int, tamil: Boolean): String? {
        if (age <= 38 || question.id !in LIFE_STAGE_IDS) return null
        return when (question.id) {
            "marriage_promise" -> if (tamil)
                "இந்த வயதில், இது முதல் திருமண நிகழ்வை விட மணவாழ்க்கையின் தரம், நிலைத்தன்மை மற்றும் இணக்கத்தைக் காட்டுகிறது."
            else
                "At your life stage, this mainly reflects the quality, stability and ongoing harmony of married life rather than a first-marriage event."
            "child_promise", "child_timing" -> if (tamil)
                "இந்த வயதில், இது குழந்தைகள் மற்றும் குடும்ப வாழ்க்கையுடன் தொடர்புடைய இணக்கம், நன்மைகள் மற்றும் பொறுப்புகளைக் காட்டுகிறது."
            else
                "At your life stage, this mainly reflects family harmony and the ongoing benefits and responsibilities connected with children and family life."
            "higher_education", "education_promise" -> if (tamil)
                "இந்த வயதில், இது முறையான படிப்பைத் தொடங்குவதை விட கற்றல், அறிவு வளர்ச்சி, திறன் மேம்பாடு மற்றும் வழிகாட்டுதலைக் காட்டுகிறது."
            else
                "At your life stage, this mainly reflects learning, knowledge gains, skill-building and mentoring rather than starting formal studies."
            "job_promise" -> if (tamil)
                "இந்த வயதில், இது முதல் வேலை தொடங்குவதை விட தொழில் நிலைத்தன்மை, வளர்ச்சி மற்றும் அங்கீகாரத்தைக் காட்டுகிறது."
            else
                "At your life stage, this mainly reflects career stability, growth and recognition rather than a first job starting."
            else -> null
        }
    }

    // ---------- dynamic hero lines ----------

    private val PLANET_MEANING: Map<Graha, Pair<String, String>> = mapOf(
        Graha.SUN to ("authority and responsibility" to "அதிகாரம் மற்றும் பொறுப்பு"),
        Graha.MOON to ("mind, people and adaptability" to "மனம், மக்கள் மற்றும் மாற்றியமையும் தன்மை"),
        Graha.MARS to ("drive and initiative" to "உந்துதல் மற்றும் முன்முயற்சி"),
        Graha.MERCURY to ("skill, business and communication" to "திறன், வணிகம் மற்றும் தொடர்பு"),
        Graha.JUPITER to ("growth, wisdom and guidance" to "வளர்ச்சி, அறிவு மற்றும் வழிகாட்டுதல்"),
        Graha.VENUS to ("comfort, arts and relationships" to "வசதி, கலை மற்றும் உறவுகள்"),
        Graha.SATURN to ("discipline, labour and steady effort" to "கட்டுப்பாடு, உழைப்பு மற்றும் நிலையான முயற்சி"),
        Graha.RAHU to ("ambition and new paths" to "லட்சியம் மற்றும் புதிய வழிகள்"),
        Graha.KETU to ("detachment and research" to "பற்றின்மை மற்றும் ஆராய்ச்சி")
    )

    /**
     * Names the specific ruling planet(s) of the question's cusp
     * with their real-world meaning, e.g. "Jupiter and Mercury
     * rule the 10th house — growth, wisdom and guidance; skill,
     * business and communication."
     */
    fun rulingLine(
        question: BrainQuestion,
        csl: Graha,
        starLord: Graha,
        ssl: Graha,
        tamil: Boolean
    ): String {
        val rulers = listOf(csl, starLord, ssl).distinct()
        val meanings = rulers.mapNotNull { PLANET_MEANING[it]?.let { p -> if (tamil) p.second else p.first } }
        val meaningText = meanings.joinToString("; ")
        return if (tamil) {
            val names = rulers.map { it.name(true) }
            val joined = when (names.size) {
                1 -> names[0]
                // Space required (owner 0.8.18): without it the two names
                // fused into "...கேதுமற்றும்..." on the KP Brain card.
                2 -> "${names[0]} மற்றும் ${names[1]}"
                else -> "${names.dropLast(1).joinToString(", ")} மற்றும் ${names.last()}"
            }
            "${question.primaryCusp}ஆம் பாவத்தை $joined வழிநடத்துகிறது — $meaningText."
        } else {
            val names = rulers.map { it.name(false) }
            val joined = when (names.size) {
                1 -> names[0]
                2 -> "${names[0]} and ${names[1]}"
                else -> "${names.dropLast(1).joinToString(", ")} and ${names.last()}"
            }
            val verb = if (names.size == 1) "rules" else "rule"
            "$joined $verb the ${ordinalEn(question.primaryCusp)} house — $meaningText."
        }
    }

    /**
     * Whether the currently running Dasha–Bhukti supports this
     * topic right now (support / neutral / against), in plain words.
     */
    fun currentSupportLine(
        chainLords: List<Graha>,
        all: List<KpSignificatorEngine.HouseSignificators>,
        question: BrainQuestion,
        tamil: Boolean
    ): String? {
        if (chainLords.size < 2) return null
        val d = chainLords[0]
        val b = chainLords[1]
        val favW = weighted(all, d, question.favHouses) + weighted(all, b, question.favHouses)
        val denW = weighted(all, d, question.denHouses) + weighted(all, b, question.denHouses)
        return when {
            favW > denW && favW > 0 -> if (tamil)
                "தற்போது நடக்கும் ${d.name(true)}–${b.name(true)} காலம் இதற்கு ஆதரவாக உள்ளது."
            else
                "The currently running ${d.name(false)}–${b.name(false)} period supports this matter right now."
            denW > favW && denW > 0 -> if (tamil)
                "தற்போது நடக்கும் ${d.name(true)}–${b.name(true)} காலம் இதற்கு ஆதரவாக இல்லை — பொறுமையும் தயாரிப்பும் உதவும்."
            else
                "The currently running ${d.name(false)}–${b.name(false)} period is not especially supportive for this right now — patience and preparation help."
            else -> if (tamil)
                "தற்போது நடக்கும் ${d.name(true)}–${b.name(true)} காலம் இதற்கு நடுநிலையாக உள்ளது — நேரத்தை விட நிலையான முயற்சி முக்கியம்."
            else
                "The currently running ${d.name(false)}–${b.name(false)} period is broadly neutral for this matter — steady effort matters more than timing."
        }
    }

    /** One practical, question-specific guidance line (no superstition). */
    fun guidanceLine(question: BrainQuestion, tamil: Boolean): String {
        val specific: Pair<String, String>? = when (question.id) {
            "govt_job" -> (
                "Prepare well for competitive exams and keep documents ready — government selection rewards preparation and patience." to
                    "போட்டித் தேர்வுகளுக்கு நன்றாகத் தயாராகுங்கள், ஆவணங்களைத் தயாராக வையுங்கள் — அரசுத் தேர்வில் தயாரிப்பும் பொறுமையும் வெல்லும்.")
            "second_marriage" -> (
                "Marriage decisions deserve calm discussion and proper matching, whatever the chart says." to
                    "ஜாதகம் எதுவாக இருந்தாலும், திருமண முடிவுகளில் அமைதியான உரையாடலும் சரியான பொருத்தமும் முக்கியம்.")
            "marriage_delay" -> (
                "Many marriages happen after some delay or extra negotiation — patience and clarity in talks help a lot." to
                    "பல திருமணங்கள் சிறிது தாமதத்திற்குப் பிறகே நடக்கும் — பேச்சுவார்த்தையில் பொறுமையும் தெளிவும் உதவும்.")
            "career_fields" -> (
                "Pick a field that matches your skills and interest, then build depth in it steadily." to
                    "உங்கள் திறனுக்கும் ஆர்வத்திற்கும் பொருந்தும் துறையைத் தேர்ந்து, அதில் நிலையாக ஆழம் கட்டுங்கள்.")
            "job_vs_business" -> (
                "Choose the path where you can commit fully for at least a few years, with a safety buffer." to
                    "குறைந்தது சில ஆண்டுகள் முழுமையாக ஈடுபடக்கூடிய பாதையையும், பாதுகாப்பு இருப்பையும் வைத்துத் தேர்ந்தெடுங்கள்.")
            "love_arranged" -> (
                "Open, honest family communication usually makes either path smoother." to
                    "திறந்த, நேர்மையான குடும்ப உரையாடல் எந்தப் பாதையையும் எளிதாக்கும்.")
            "transit_impact" -> (
                "On difficult transit days, simply postpone big decisions by a day or two when possible." to
                    "கடினமான கோச்சார நாட்களில், முடிந்தால் பெரிய முடிவுகளை ஒருநாள் தள்ளிவைப்பது நல்லது.")
            "current_dbas" -> (
                "Use this period for the areas it activates; finish old pending work first." to
                    "இந்தக் காலம் தூண்டும் துறைகளில் கவனம் செலுத்துங்கள்; பழைய நிலுவைப் பணிகளை முதலில் முடியுங்கள்.")
            "next12" -> (
                "Plan big steps in the supportive sub-periods and keep a buffer in the caution ones." to
                    "பெரிய முடிவுகளைச் சாதகமான துணைக் காலங்களில் திட்டமிடுங்கள்; எச்சரிக்கைக் காலங்களில் இருப்பை வைத்திருங்கள்.")
            "speculation" -> (
                "Never invest money you cannot afford to lose; diversification beats prediction." to
                    "இழக்க முடியாத பணத்தை ஒருபோதும் முதலீடு செய்யாதீர்கள்; பல்வேறு வகைகளில் பிரிப்பது சிறந்தது.")
            "accident_risk" -> (
                "Safe driving, helmets/seatbelts and avoiding night fatigue prevent most accidents." to
                    "பாதுகாப்பான வாகனம் ஓட்டுதல், ஹெல்மெட்/சீட் பெல்ட் மற்றும் சோர்வில் இரவுப் பயணத்தைத் தவிர்ப்பது பெரும்பாலான விபத்துகளைத் தடுக்கும்.")
            "surgery_windows" -> (
                "If surgery is advised, choose the date calmly with your doctor — do not rush elective procedures in caution periods." to
                    "அறுவை சிகிச்சை தேவை என்றால், மருத்துவருடன் அமைதியாகத் தேதியைத் தேர்ந்தெடுங்கள் — அவசரமில்லாத சிகிச்சைகளை எச்சரிக்கைக் காலங்களில் அவசரப்படுத்தாதீர்கள்.")
            "health_vulnerability" -> (
                "Regular check-ups, sleep and exercise protect health more than any worry." to
                    "வழக்கமான மருத்துவப் பரிசோதனை, உறக்கம் மற்றும் உடற்பயிற்சி கவலையை விட உடல்நலத்தைக் காக்கும்.")
            "debt_clearance" -> (
                "A written repayment plan with fixed monthly amounts clears debt faster than worry." to
                    "நிலையான மாதத் தொகையுடன் எழுத்து வடிவில் திருப்பிச் செலுத்தும் திட்டம் கடனை வேகமாகத் தீர்க்கும்.")
            "foreign_job" -> (
                "Language skills, verified documents and patience with process make foreign moves succeed." to
                    "மொழித் திறன், சரிபார்க்கப்பட்ட ஆவணங்கள் மற்றும் செயல்முறையில் பொறுமை வெளிநாட்டு முயற்சியை வெற்றியாக்கும்.")
            "child_promise", "child_timing" -> (
                "Good health habits of both partners matter most; consult a doctor for medical guidance." to
                    "இருவரின் உடல்நலப் பழக்கங்களே முக்கியம்; மருத்துவ ஆலோசனைக்கு மருத்துவரை அணுகவும்.")
            "competitive_exams" -> (
                "Consistent daily practice and mock tests beat last-minute cramming." to
                    "தினசரி நிலையான பயிற்சியும் மாதிரித் தேர்வுகளும் கடைசி நேரப் படிப்பை விடச் சிறந்தவை.")
            else -> null
        }
        if (specific != null) return if (tamil) specific.second else specific.first
        val byCategory = when (question.category) {
            0 -> ("Clear communication and mutual respect strengthen married life more than anything." to
                "தெளிவான உரையாடலும் பரஸ்பர மரியாதையும் மணவாழ்க்கையை வலுப்படுத்தும்.")
            1 -> ("Skill, consistency and timing together create career growth." to
                "திறன், நிலைத்தன்மை மற்றும் சரியான நேரம் மூன்றும் சேர்ந்து தொழில் வளர்ச்சியை உருவாக்கும்.")
            2 -> ("Save first, spend later — a simple budget habit beats speculation." to
                "முதலில் சேமியுங்கள், பின் செலவிடுங்கள் — எளிய வரவு-செலவுத் திட்டம் ஊகத்தை விடச் சிறந்தது.")
            4 -> ("Prepare documents and skills early; foreign opportunities favour the ready." to
                "ஆவணங்களையும் திறன்களையும் முன்கூட்டியே தயார் செய்யுங்கள்; வெளிநாட்டு வாய்ப்புகள் தயாரானவர்களுக்கே சாதகம்.")
            3 -> ("Steady daily effort and good guidance bring results in learning and family life." to
                "தினசரி நிலையான முயற்சியும் நல்ல வழிகாட்டுதலும் கல்வியிலும் குடும்பத்திலும் பலன் தரும்.")
            5, 6 -> ("Act early, keep records, and take professional advice for health and legal matters." to
                "முன்கூட்டியே நடவடிக்கை எடுங்கள், பதிவுகளை வையுங்கள், உடல்நலம் மற்றும் சட்ட விஷயங்களில் நிபுணர் ஆலோசனை பெறுங்கள்.")
            else -> ("Align your plans with the running period instead of fighting it." to
                "ஓடும் காலத்திற்கு ஏற்ப உங்கள் திட்டங்களை அமைத்துக் கொள்ளுங்கள்.")
        }
        return if (tamil) byCategory.second else byCategory.first
    }

    // ---------- current period: activated areas ----------

    /** Plain-language life areas per house (1..12). */
    val HOUSE_AREAS: Map<Int, Pair<String, String>> = mapOf(
        1 to ("Self & health" to "சுயம் & உடல்நலம்"),
        2 to ("Wealth & family" to "செல்வம் & குடும்பம்"),
        3 to ("Efforts & short travel" to "முயற்சி & குறுப்பயணம்"),
        4 to ("Home & property" to "வீடு & சொத்து"),
        5 to ("Creativity, children & learning" to "படைப்பாற்றல், குழந்தைகள் & கல்வி"),
        6 to ("Work routine & health care" to "வேலை & உடல்நலக் கவனம்"),
        7 to ("Marriage & partnerships" to "திருமணம் & கூட்டாண்மை"),
        8 to ("Longevity & sudden changes" to "ஆயுள் & திடீர் மாற்றங்கள்"),
        9 to ("Fortune & higher learning" to "அதிர்ஷ்டம் & உயர்கல்வி"),
        10 to ("Career & status" to "தொழில் & நிலை"),
        11 to ("Income & gains" to "வருமானம் & லாபம்"),
        12 to ("Expenses, foreign & rest" to "செலவு, வெளிநாடு & ஓய்வு")
    )

    private fun activatedHouseScores(
        all: List<KpSignificatorEngine.HouseSignificators>,
        dashaLord: Graha,
        bhuktiLord: Graha
    ): List<Pair<Int, Int>> =
        (1..12).map { h ->
            h to (weighted(all, dashaLord, setOf(h)) + weighted(all, bhuktiLord, setOf(h)))
        }.filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<Int, Int>> { it.second }.thenBy { it.first })

    /** Top life areas currently activated by Dasha+Bhukti lords. */
    fun activatedAreas(
        all: List<KpSignificatorEngine.HouseSignificators>,
        dashaLord: Graha,
        bhuktiLord: Graha,
        tamil: Boolean
    ): List<String> =
        activatedHouseScores(all, dashaLord, bhuktiLord).take(4).mapNotNull { (h, _) ->
            HOUSE_AREAS[h]?.let { if (tamil) it.second else it.first }
        }

    /** (priority line, avoid line) for this month from activated houses. */
    fun priorityAvoidLines(
        all: List<KpSignificatorEngine.HouseSignificators>,
        dashaLord: Graha,
        bhuktiLord: Graha,
        tamil: Boolean
    ): Pair<String, String> {
        val active = activatedHouseScores(all, dashaLord, bhuktiLord).map { it.first }.toSet()
        val prioEn = ArrayList<String>()
        val prioTa = ArrayList<String>()
        if (10 in active) { prioEn += "career advancement"; prioTa += "தொழில் முன்னேற்றம்" }
        if (11 in active) { prioEn += "income and gains"; prioTa += "வருமானமும் லாபமும்" }
        if (2 in active) { prioEn += "saving and family finance"; prioTa += "சேமிப்பும் குடும்ப நிதியும்" }
        if (4 in active) { prioEn += "home-related work"; prioTa += "வீடு சார்ந்த பணிகள்" }
        if (9 in active) { prioEn += "learning and travel plans"; prioTa += "கற்றலும் பயணத் திட்டங்களும்" }
        val avoidEn = ArrayList<String>()
        val avoidTa = ArrayList<String>()
        if (8 in active) { avoidEn += "sudden-risk situations and hasty decisions"; avoidTa += "திடீர் அபாயங்களும் அவசர முடிவுகளும்" }
        if (12 in active) { avoidEn += "unnecessary spending and loans"; avoidTa += "தேவையற்ற செலவும் கடனும்" }
        if (6 in active) { avoidEn += "overwork without rest"; avoidTa += "ஓய்வின்றி அதிக வேலையும்" }
        val priority = if (tamil) {
            if (prioTa.isEmpty()) "இந்த மாதம் முன்னுரிமை: நிலையான வழக்கமான பணிகளும் நிலுவைப் பணிகளை முடிப்பதும்."
            else "இந்த மாதம் முன்னுரிமை: ${prioTa.joinToString(", ")}."
        } else {
            if (prioEn.isEmpty()) "Prioritize this month: steady routine work and finishing pending tasks."
            else "Prioritize this month: ${prioEn.joinToString(", ")}."
        }
        val avoid = if (tamil) {
            if (avoidTa.isEmpty()) "தவிர்க்கவும்: தேவையற்ற அபாயமும் அளவுக்கதிகமான பொறுப்புகளும்."
            else "தவிர்க்கவும்: ${avoidTa.joinToString(", ")}."
        } else {
            if (avoidEn.isEmpty()) "Avoid this month: unnecessary risk and over-commitment."
            else "Avoid this month: ${avoidEn.joinToString(", ")}."
        }
        return priority to avoid
    }

    // ---------- Punarpu Dosham: exact KP algorithm ----------

    private val MOON_STARS = setOf(3, 12, 21)    // Rohini, Hasta, Shravana
    private val SATURN_STARS = setOf(7, 16, 25)  // Pushya, Anuradha, Uttara Bhadrapada

    /**
     * Owner-specified Punarpu conditions (Moon–Saturn): same-sign
     * conjunction, mutual aspect (opposite signs), sign exchange,
     * Saturn in a Moon star, or Moon in a Saturn star. Returns
     * bilingual (English, Tamil) descriptions of matched links.
     */
    fun punarphooReasons(chart: ChartResult): List<Pair<String, String>> {
        val moon = chart.planet(Graha.MOON)
        val saturn = chart.planet(Graha.SATURN)
        val out = ArrayList<Pair<String, String>>()
        if (moon.signIndex == saturn.signIndex) {
            out += ("Moon and Saturn share the same sign (${Names.sign(moon.signIndex, false)})" to
                "சந்திரனும் சனியும் ஒரே இராசியில் உள்ளனர் (${Names.sign(moon.signIndex, true)})")
        }
        if ((saturn.signIndex + 6) % 12 == moon.signIndex) {
            out += ("Moon and Saturn are in opposite signs — mutual aspect" to
                "சந்திரனும் சனியும் எதிர் இராசிகளில் உள்ளனர் — பரஸ்பரப் பார்வை")
        }
        if (moon.signIndex in setOf(9, 10) && saturn.signIndex == 3) {
            out += ("Moon–Saturn sign exchange (Moon in a Saturn sign, Saturn in Cancer)" to
                "சந்திரன்–சனி இராசி மாற்றம் (சந்திரன் சனி இராசியிலும், சனி கடகத்திலும்)")
        }
        if (saturn.starIndex in MOON_STARS) {
            out += ("Saturn sits in Moon's star ${Names.star(saturn.starIndex, false)}" to
                "சனி சந்திரனின் நட்சத்திரமான ${Names.star(saturn.starIndex, true)} இல் உள்ளார்")
        }
        if (moon.starIndex in SATURN_STARS) {
            out += ("Moon sits in Saturn's star ${Names.star(moon.starIndex, false)}" to
                "சந்திரன் சனியின் நட்சத்திரமான ${Names.star(moon.starIndex, true)} இல் உள்ளார்")
        }
        return out
    }

    /** Saturn's link to the 7th CSL chain, in plain words. */
    fun saturnSeventhLink(
        all: List<KpSignificatorEngine.HouseSignificators>,
        csl7: Graha,
        star7: Graha,
        ssl7: Graha,
        tamil: Boolean
    ): String {
        val hs7 = all.firstOrNull { it.house == 7 }
        val lvl = hs7?.let { levelWeight(it, Graha.SATURN) } ?: 0
        val satName = Graha.SATURN.name(tamil)
        return when {
            Graha.SATURN == csl7 -> if (tamil)
                "சனியே 7ஆம் பாவ உபநாதன் — தாமதத் தன்மை ஆழமானது."
            else
                "Saturn itself is the 7th CSL — the delay theme runs deep."
            Graha.SATURN == star7 || Graha.SATURN == ssl7 -> if (tamil)
                "$satName 7ஆம் பாவ உபநாதன் சங்கிலியில் உள்ளார் — தாமத அறிகுறி வலுவானது."
            else
                "Saturn is in the 7th CSL chain — the delay indication is strong."
            lvl > 0 -> if (tamil)
                "சனி 7ஆம் பாவத்தைக் குறிக்கிறார் (நிலை ${"ABCD"[lvl - 1]}) — தாமத இணைப்பு உள்ளது."
            else
                "Saturn also signifies the 7th house (level ${"ABCD"[lvl - 1]}) — a delay link is present."
            else -> if (tamil)
                "சனிக்கு 7ஆம் பாவ உபநாதனுடன் நேரடித் தொடர்பு இல்லை — சந்திரன்–சனி இணைப்பு மட்டுமே தாமதத்தைக் காட்டுகிறது."
            else
                "Saturn has no direct link to the 7th CSL — the Moon–Saturn link alone shows the delay."
        }
    }

    // ---------- Government job: strict KP rule ----------

    /**
     * Strict govt-job authority hits: Sun/Mars/Jupiter directly
     * connected to the 10th or 6th CSL (as CSL, Star Lord, Sub-Sub
     * Lord, or occupant of the 10th/6th house) AND signifying
     * 6, 10 or 11.
     */
    fun govtAuthorityHits(
        all: List<KpSignificatorEngine.HouseSignificators>,
        planetHouses: Map<Graha, Int>,
        csl10: Graha, star10: Graha, ssl10: Graha,
        csl6: Graha, star6: Graha, ssl6: Graha
    ): List<Graha> {
        val connected = setOf(csl10, star10, ssl10, csl6, star6, ssl6)
        return listOf(Graha.SUN, Graha.MARS, Graha.JUPITER).filter { p ->
            val linked = p in connected || planetHouses[p] in setOf(10, 6)
            linked && weighted(all, p, setOf(6, 10, 11)) > 0
        }
    }

    // ---------- Second marriage: strict KP rule ----------

    data class SecondMarriageResult(
        val indicated: Boolean,
        val detailEn: String,
        val detailTa: String
    )

    /**
     * Strict second-marriage rule: indicated ONLY when the 7th CSL
     * strongly signifies separation houses (at least two of 6/10/12
     * at level A/B) AND a remarriage promise exists (7th chain
     * signifies 2/9/11, or the 7th cusp is in a dual sign, or
     * Mercury links to the 7th chain/house).
     */
    fun secondMarriageCheck(
        csl7: KpSignificatorEngine.HouseSignificators,
        chain7: List<Graha>,
        cusp7Sign: Int,
        all: List<KpSignificatorEngine.HouseSignificators>
    ): SecondMarriageResult {
        // "7th CSL strongly signifies X" = the CSL planet appears in
        // house X's significators at level A/B (weight >= 3).
        val sepHouses = setOf(6, 10, 12)
        val cslPlanet = chain7.firstOrNull()
        fun houseOf(h: Int) = all.firstOrNull { it.house == h }
        val sepStrongHouses = sepHouses.filter { h ->
            cslPlanet != null && (houseOf(h)?.let { levelWeight(it, cslPlanet) >= 3 } == true)
        }
        val sepStrong = sepStrongHouses.size >= 2
        val dualSign = cusp7Sign in setOf(2, 5, 11)
        val mercuryLink = Graha.MERCURY in chain7 ||
            all.firstOrNull { it.house == 7 }?.let { levelWeight(it, Graha.MERCURY) > 0 } == true
        val remarriageHouses = setOf(2, 9, 11).any { h ->
            (houseOf(h)?.let { hs -> chain7.any { levelWeight(hs, it) > 0 } } == true)
        }
        val remarriage = remarriageHouses || dualSign || mercuryLink
        val indicated = sepStrong && remarriage
        val sepList = sepStrongHouses.sorted().toSet()
        val detailEn = buildString {
            append("7th CSL strongly signifies separation houses (6, 10, 12): ")
            append(if (sepStrong) "${sepList.sorted().joinToString(", ")} at A/B level — strong separation indication"
            else "not strong (needs at least two of 6/10/12 at A/B level)")
            append("; remarriage promise (2/9/11, dual-sign 7th cusp, or Mercury link): ")
            append(if (remarriage) "present" else "absent")
            append(".")
        }
        val detailTa = buildString {
            append("7ஆம் பாவ உபநாதன் பிரிவு பாவங்களை (6, 10, 12) வலுவாகக் குறிக்கிறதா: ")
            append(if (sepStrong) "${sepList.sorted().joinToString(", ")} A/B நிலையில் — வலுவான பிரிவு அறிகுறி"
            else "இல்லை (6/10/12 இல் குறைந்தது இரண்டு A/B நிலையில் வேண்டும்)")
            append("; மறுமண வாக்குறுதி (2/9/11, இரட்டை இராசி 7ஆம் பாவம், அல்லது புதன் இணைப்பு): ")
            append(if (remarriage) "உள்ளது" else "இல்லை")
            append(".")
        }
        return SecondMarriageResult(indicated, detailEn, detailTa)
    }

    // ---------- Best career fields ----------

    data class CareerFields(
        val fieldsEn: List<String>,
        val fieldsTa: List<String>,
        val styleEn: String,
        val styleTa: String
    )

    private val PLANET_FIELDS: Map<Graha, Pair<List<String>, List<String>>> = mapOf(
        Graha.SUN to (listOf("Government & Administration", "Leadership & Management", "Public Sector") to
            listOf("அரசு & நிர்வாகம்", "தலைமை & மேலாண்மை", "பொதுத்துறை")),
        Graha.MOON to (listOf("Public Service", "Travel & Transport", "Food & Liquid Trade") to
            listOf("பொதுச் சேவை", "பயணம் & போக்குவரத்து", "உணவு & திரவ வணிகம்")),
        Graha.MARS to (listOf("Engineering & Technical Work", "Real Estate & Construction", "Defence & Security") to
            listOf("பொறியியல் & தொழில்நுட்பப் பணி", "ரியல் எஸ்டேட் & கட்டுமானம்", "பாதுகாப்புத் துறை")),
        Graha.MERCURY to (listOf("IT & Software", "Commerce & Trade", "Communication & Media") to
            listOf("தகவல் தொழில்நுட்பம் & மென்பொருள்", "வணிகம் & வர்த்தகம்", "தொடர்பு & ஊடகம்")),
        Graha.JUPITER to (listOf("Finance & Banking", "Teaching & Education", "Consulting & Law") to
            listOf("நிதி & வங்கி", "கல்வி & கற்பித்தல்", "ஆலோசனை & சட்டம்")),
        Graha.VENUS to (listOf("Design & Creative Arts", "Media & Entertainment", "Hospitality & Luxury") to
            listOf("வடிவமைப்பு & படைப்புக் கலைகள்", "ஊடகம் & பொழுதுபோக்கு", "விருந்தோம்பல் & ஆடம்பரம்")),
        Graha.SATURN to (listOf("Engineering & Manufacturing", "Operations & Logistics", "Large Organisations") to
            listOf("பொறியியல் & உற்பத்தி", "செயல்பாடுகள் & தளவாடங்கள்", "பெரிய நிறுவனங்கள்")),
        Graha.RAHU to (listOf("Foreign-linked Work", "AI & Technology", "Online & Digital Business") to
            listOf("வெளிநாட்டுத் தொடர்பு வேலை", "AI & தொழில்நுட்பம்", "இணைய & டிஜிட்டல் வணிகம்")),
        Graha.KETU to (listOf("Research & Analysis", "Technical Support", "Specialist / Experimental Work") to
            listOf("ஆராய்ச்சி & பகுப்பாய்வு", "தொழில்நுட்ப ஆதரவு", "சிறப்பு / பரிசோதனைப் பணி"))
    )

    private val PLANET_STYLE: Map<Graha, Pair<String, String>> = mapOf(
        Graha.SUN to ("Corporate / Leadership roles" to "பெருநிறுவன / தலைமைப் பணிகள்"),
        Graha.MOON to ("Corporate / public-facing roles" to "பெருநிறுவன / பொதுமக்கள் சார்ந்த பணிகள்"),
        Graha.MARS to ("Technical / field operations" to "தொழில்நுட்ப / களச் செயல்பாடுகள்"),
        Graha.MERCURY to ("Consulting / commercial roles" to "ஆலோசனை / வணிகப் பணிகள்"),
        Graha.JUPITER to ("Consulting / advisory roles" to "ஆலோசனை / வழிகாட்டுதல் பணிகள்"),
        Graha.VENUS to ("Independent / creative work" to "சுயாதீன / படைப்புப் பணிகள்"),
        Graha.SATURN to ("Technical / operations roles" to "தொழில்நுட்ப / செயல்பாட்டுப் பணிகள்"),
        Graha.RAHU to ("Independent / online work" to "சுயாதீன / இணையப் பணிகள்"),
        Graha.KETU to ("Independent / research work" to "சுயாதீன / ஆராய்ச்சிப் பணிகள்")
    )

    /**
     * Top concrete career fields from the ordered source planets
     * (10th CSL → its Star Lord → Sub-Sub Lord → occupants of
     * 10th, 6th, 2nd), plus the best work style from the lead planet.
     */
    fun bestCareerFields(orderedSourcePlanets: List<Graha>): CareerFields {
        val fieldsEn = ArrayList<String>()
        val fieldsTa = ArrayList<String>()
        for (g in orderedSourcePlanets) {
            val pair = PLANET_FIELDS[g] ?: continue
            for (i in pair.first.indices) {
                if (pair.first[i] !in fieldsEn) {
                    fieldsEn += pair.first[i]
                    fieldsTa += pair.second[i]
                }
            }
            if (fieldsEn.size >= 6) break
        }
        val lead = orderedSourcePlanets.firstOrNull() ?: Graha.MERCURY
        val style = PLANET_STYLE[lead] ?: PLANET_STYLE.getValue(Graha.MERCURY)
        return CareerFields(fieldsEn.take(6), fieldsTa.take(6), style.first, style.second)
    }

    // ---------- Today's transits: Moon/Tara, Saturn, Jupiter, Rahu/Ketu ----------

    data class TransitToday(
        val chandrashtamam: Boolean,
        val badTara: Tarabala?,
        val tara: Tarabala,
        val moonEn: String,
        val moonTa: String,
        val linesEn: List<String>,
        val linesTa: List<String>,
        /** 0 favorable today, 1 caution, 2 avoid (Chandrashtamam). */
        val level: Int
    )

    /**
     * Finds the first instant after [from] when [graha] changes
     * sign, stepping coarsely then binary-refining. Null when the
     * provider runs out or no change within the step budget.
     */
    fun nextSignChange(
        graha: Graha,
        from: Instant,
        siderealLonAt: (Graha, Instant) -> Double?,
        step: Duration,
        maxSteps: Int
    ): Instant? {
        val startLon = runCatching { siderealLonAt(graha, from) }.getOrNull() ?: return null
        val startSign = Nakshatra.signIndexOf(startLon)
        var prev = from
        var t = from
        repeat(maxSteps) {
            t = t.plus(step)
            val lon = runCatching { siderealLonAt(graha, t) }.getOrNull() ?: return null
            if (Nakshatra.signIndexOf(lon) != startSign) {
                var lo = prev
                var hi = t
                repeat(22) {
                    val mid = lo.plus(Duration.between(lo, hi).dividedBy(2))
                    val ml = runCatching { siderealLonAt(graha, mid) }.getOrNull() ?: return hi
                    if (Nakshatra.signIndexOf(ml) == startSign) lo = mid else hi = mid
                }
                return hi
            }
            prev = t
        }
        return null
    }

    /**
     * Live transit status for TODAY against the natal Moon:
     * Chandrashtamam + Tara alert, Saturn phase (Sade Sati /
     * Ashtama Shani / Ardhashtama / favorable), Jupiter favorable
     * vs testing, Rahu/Ketu axis — plus the next transit shift
     * for Moon, Saturn and Jupiter when computable.
     */
    fun transitToday(
        chart: ChartResult,
        todayInstant: Instant,
        siderealLonAt: (Graha, Instant) -> Double?
    ): TransitToday? {
        val moonLon = runCatching { siderealLonAt(Graha.MOON, todayInstant) }.getOrNull()
            ?: return null
        val zone = chart.input.zoneId
        val natalMoonSign = chart.moon.signIndex
        val transitSign = Nakshatra.signIndexOf(moonLon)
        val chandra = MuhurthamEngine.isChandrashtamam(natalMoonSign, transitSign)
        val tara = Tarabala.of(chart.moon.starIndex, Nakshatra.starIndexOf(moonLon))
        val badTara = if (tara in MuhurthamEngine.BAD_TARAS) tara else null

        val moonEn: String
        val moonTa: String
        when {
            chandra && badTara != null -> {
                moonEn = "Chandrashtamam today — transit Moon in ${Names.sign(transitSign, false)}, ${badTara.en} Tara. Keep a low profile and avoid major decisions today."
                moonTa = "இன்று சந்திராஷ்டமம் — சந்திரன்: ${Names.sign(transitSign, true)}, ${badTara.ta} தாரம். இன்று அமைதி காத்து முக்கிய முடிவுகளைத் தவிர்க்கவும்."
            }
            chandra -> {
                moonEn = "Chandrashtamam today — transit Moon in ${Names.sign(transitSign, false)} (8th sign from natal Moon). Avoid major commitments today."
                moonTa = "இன்று சந்திராஷ்டமம் — சந்திரன்: ${Names.sign(transitSign, true)} (நேட்டல் சந்திரனில் இருந்து 8ஆம் இடம்). இன்று பெரிய முடிவுகளைத் தவிர்க்கவும்."
            }
            badTara != null -> {
                moonEn = "${badTara.en} Tara today — traditionally unfavorable; be careful with major decisions and travel today."
                moonTa = "${badTara.ta} தாரம் இன்று — பாரம்பரியமாகச் சாதகமற்றது; இன்று முக்கிய முடிவுகளிலும் பயணத்திலும் கவனம் தேவை."
            }
            else -> {
                moonEn = "Transit Moon in ${Names.sign(transitSign, false)} — ${tara.en} Tara; no Chandrashtamam today."
                moonTa = "சந்திரன்: ${Names.sign(transitSign, true)} — ${tara.ta} தாரம்; இன்று சந்திராஷ்டமம் இல்லை."
            }
        }

        val linesEn = ArrayList<String>()
        val linesTa = ArrayList<String>()
        var saturnTesting = false

        // Saturn phase from natal Moon
        val satLon = runCatching { siderealLonAt(Graha.SATURN, todayInstant) }.getOrNull()
        if (satLon != null) {
            val sSign = Nakshatra.signIndexOf(satLon)
            val h = ((sSign - natalMoonSign + 12) % 12) + 1
            when (h) {
                12 -> {
                    saturnTesting = true
                    linesEn += "Saturn in 12th from Moon — Sade Sati (rising phase): expenses and effort rise; plan carefully."
                    linesTa += "சந்திரனில் இருந்து 12ஆம் இடத்தில் சனி — ஏறும் சதே சனி: செலவும் முயற்சியும் அதிகரிக்கும்; கவனமாகத் திட்டமிடவும்."
                }
                1 -> {
                    saturnTesting = true
                    linesEn += "Saturn over the natal Moon (1st) — Sade Sati peak: mind and health need extra care."
                    linesTa += "நேட்டல் சந்திரனின் மீதே சனி (1ஆம் இடம்) — சதே சனி உச்ச நிலை: மனமும் உடல்நலமும் கூடுதல் கவனம் தேவை."
                }
                2 -> {
                    saturnTesting = true
                    linesEn += "Saturn in 2nd from Moon — Sade Sati (setting phase): speech and finances need care."
                    linesTa += "சந்திரனில் இருந்து 2ஆம் இடத்தில் சனி — இறங்கும் சதே சனி: பேச்சும் நிதியும் கவனம் தேவை."
                }
                8 -> {
                    saturnTesting = true
                    linesEn += "Ashtama Shani (Saturn 8th from Moon): sudden changes likely — avoid risks and protect health."
                    linesTa += "அஷ்டம சனி (சந்திரனில் இருந்து 8ஆம் இடத்தில் சனி): திடீர் மாற்றங்கள் வரலாம் — அபாயங்களைத் தவிர்த்து உடல்நலத்தைக் காக்கவும்."
                }
                4 -> {
                    saturnTesting = true
                    linesEn += "Ardhashtama Shani (Saturn 4th from Moon): home and peace of mind need attention."
                    linesTa += "அர்த்தாஷ்டம சனி (சந்திரனில் இருந்து 4ஆம் இடத்தில் சனி): வீடும் மன அமைதியும் கவனம் தேவை."
                }
                3, 6, 11 -> {
                    linesEn += "Saturn in ${ordinalEn(h)} from Moon — favorable Saturn phase for effort and gains."
                    linesTa += "சந்திரனில் இருந்து ${h}ஆம் இடத்தில் சனி — முயற்சிக்கும் லாபத்திற்கும் சாதகமான காலம்."
                }
                else -> {
                    linesEn += "Saturn in ${ordinalEn(h)} from Moon — broadly neutral phase."
                    linesTa += "சந்திரனில் இருந்து ${h}ஆம் இடத்தில் சனி — பொதுவாக நடுநிலைக் காலம்."
                }
            }
        }

        // Jupiter from natal Moon
        val jupLon = runCatching { siderealLonAt(Graha.JUPITER, todayInstant) }.getOrNull()
        if (jupLon != null) {
            val jSign = Nakshatra.signIndexOf(jupLon)
            val h = ((jSign - natalMoonSign + 12) % 12) + 1
            if (h in setOf(2, 5, 7, 9, 11)) {
                linesEn += "Jupiter in ${ordinalEn(h)} from Moon — favorable: growth, guidance and good decisions are supported."
                linesTa += "சந்திரனில் இருந்து ${h}ஆம் இடத்தில் குரு — சாதகம்: வளர்ச்சி, வழிகாட்டுதல் மற்றும் நல்ல முடிவுகளுக்கு ஆதரவு உள்ளது."
            } else {
                linesEn += "Jupiter in ${ordinalEn(h)} from Moon — testing phase: verify advice carefully and avoid overconfidence."
                linesTa += "சந்திரனில் இருந்து ${h}ஆம் இடத்தில் குரு — சோதனைக் காலம்: ஆலோசனைகளைச் சரிபார்த்து, அதிக நம்பிக்கையைத் தவிர்க்கவும்."
            }
        }

        // Rahu/Ketu axis from natal Moon
        val rahuLon = runCatching { siderealLonAt(Graha.RAHU, todayInstant) }.getOrNull()
        if (rahuLon != null) {
            val rSign = Nakshatra.signIndexOf(rahuLon)
            val rh = ((rSign - natalMoonSign + 12) % 12) + 1
            // Ketu is always 180 deg opposite Rahu: compute from
            // Ketu's own sign the same way (owner 0.8.5 off-by-1 fix:
            // Rahu 2nd -> Ketu 8th, not 7th).
            val ketuSign = (rSign + 6) % 12
            val kh = ((ketuSign - natalMoonSign + 12) % 12) + 1
            val (flavorEn, flavorTa) = when (rh) {
                8, 12 -> ("restlessness and sudden twists possible — stay grounded" to
                    "மன அலைச்சலும் திடீர் திருப்பங்களும் வரலாம் — நிதானம் தேவை")
                3, 6, 10, 11 -> ("active, ambitious axis — good for bold initiatives" to
                    "சுறுசுறுப்பான, லட்சிய அச்சு — துணிச்சலான முயற்சிகளுக்கு நல்லது")
                else -> ("generally neutral axis effect" to "பொதுவாக நடுநிலை அச்சுத் தாக்கம்")
            }
            linesEn += "Rahu in ${ordinalEn(rh)} from Moon, Ketu in ${ordinalEn(kh)} — $flavorEn."
            linesTa += "சந்திரனில் இருந்து ராகு ${rh}ஆம் இடம், கேது ${kh}ஆம் இடம் — $flavorTa."
        }

        // Next transit shifts
        nextSignChange(Graha.MOON, todayInstant, siderealLonAt, Duration.ofHours(6), 80)?.let { at ->
            val d = at.atZone(zone).toLocalDate()
            linesEn += "Next shift: Moon changes sign on ${fmtDate(d, false)}."
            linesTa += "அடுத்த மாற்றம்: சந்திரன் ${fmtDate(d, true)} அன்று இராசி மாறுகிறார்."
        }
        nextSignChange(Graha.SATURN, todayInstant, siderealLonAt, Duration.ofDays(7), 200)?.let { at ->
            val d = at.atZone(zone).toLocalDate()
            linesEn += "Next shift: Saturn changes sign around ${fmtDate(d, false)}."
            linesTa += "அடுத்த மாற்றம்: சனி ${fmtDate(d, true)} அளவில் இராசி மாறுவார்."
        }
        nextSignChange(Graha.JUPITER, todayInstant, siderealLonAt, Duration.ofDays(7), 200)?.let { at ->
            val d = at.atZone(zone).toLocalDate()
            linesEn += "Next shift: Jupiter changes sign around ${fmtDate(d, false)}."
            linesTa += "அடுத்த மாற்றம்: குரு ${fmtDate(d, true)} அளவில் இராசி மாறுவார்."
        }

        val level = when {
            chandra -> 2
            badTara != null || saturnTesting -> 1
            else -> 0
        }
        return TransitToday(chandra, badTara, tara, moonEn, moonTa, linesEn, linesTa, level)
    }

    // ---------- Next-12-months segmented forecast ----------

    data class ForecastSegment(
        val start: LocalDate,
        val end: LocalDate,
        val dasha: Graha,
        val bhukti: Graha,
        val antara: Graha,
        val themeEn: String,
        val themeTa: String
    )

    private val HOUSE_THEMES: Map<Int, Pair<String, String>> = mapOf(
        1 to ("Personal reset & health focus" to "சுய மற்றும் உடல்நலக் கவனம்"),
        2 to ("Money & family focus" to "பணம் & குடும்பக் கவனம்"),
        3 to ("Short travel & initiative" to "குறுப்பயணம் & முன்முயற்சி"),
        4 to ("Home & property matters" to "வீடு & சொத்து விவகாரங்கள்"),
        5 to ("Learning, creativity & children" to "கல்வி, படைப்பாற்றல் & குழந்தைகள்"),
        6 to ("Routine, work & health care" to "வழக்கம், வேலை & உடல்நலம்"),
        7 to ("Partnerships & agreements" to "கூட்டாண்மை & ஒப்பந்தங்கள்"),
        8 to ("Caution — avoid hasty decisions" to "எச்சரிக்கை — அவசர முடிவுகளைத் தவிர்க்கவும்"),
        9 to ("Fortune, mentors & higher learning" to "அதிர்ஷ்டம், வழிகாட்டிகள் & உயர்கல்வி"),
        10 to ("Career growth" to "தொழில் வளர்ச்சி"),
        11 to ("Income & gains increase" to "வருமானம் & லாபம் பெருக்கம்"),
        12 to ("Expenses — plan carefully" to "செலவுகள் — கவனமாகத் திட்டமிடவும்")
    )

    private fun themeFor(
        all: List<KpSignificatorEngine.HouseSignificators>,
        dasha: Graha,
        bhukti: Graha,
        antara: Graha
    ): Pair<String, String> {
        var bestHouse = 10
        var bestScore = Int.MIN_VALUE
        for (h in 1..12) {
            val s = 2 * weighted(all, bhukti, setOf(h)) +
                weighted(all, antara, setOf(h)) +
                weighted(all, dasha, setOf(h))
            if (s > bestScore) {
                bestScore = s
                bestHouse = h
            }
        }
        return HOUSE_THEMES.getValue(bestHouse)
    }

    /**
     * Breaks the next 365 days into 3–4 real sequential
     * sub-periods at actual Antara/Sookshma boundaries, each
     * tagged with the theme its lords activate.
     */
    fun forecastSegments(
        chart: ChartResult,
        settings: AstrologySettings,
        today: LocalDate
    ): List<ForecastSegment> {
        val zone = chart.input.zoneId
        val birth = chart.input.localDateTime.atZone(zone).toInstant()
        val startInstant = today.atTime(12, 0).atZone(zone).toInstant()
        val horizon = startInstant.plus(Duration.ofDays(365))
        val all = KpSignificatorEngine.houseSignificators(chart)

        data class RawSeg(
            val dasha: Graha, val bhukti: Graha, val antara: Graha,
            val startI: Instant, val endI: Instant
        )

        // Walk Sookshma segments across the year (real boundaries).
        val raw = ArrayList<RawSeg>()
        var cursor = startInstant
        var guard = 0
        while (cursor.isBefore(horizon) && guard < 90) {
            guard++
            val chain = Vimshottari.runningChain(
                birth, chart.moon.siderealLon, cursor, levels = 4, yearDays = settings.yearDays
            )
            if (chain.size < 4) break
            val segEnd = minOf(chain[3].end, horizon)
            if (!segEnd.isAfter(cursor)) break
            raw += RawSeg(chain[0].lord, chain[1].lord, chain[2].lord, cursor, segEnd)
            cursor = segEnd
        }
        if (raw.isEmpty()) return emptyList()

        fun toSegment(segs: List<RawSeg>): ForecastSegment {
            val first = segs.first()
            val last = segs.last()
            val theme = themeFor(all, first.dasha, first.bhukti, first.antara)
            return ForecastSegment(
                start = first.startI.atZone(zone).toLocalDate(),
                end = last.endI.minusSeconds(1).atZone(zone).toLocalDate(),
                dasha = first.dasha, bhukti = first.bhukti, antara = first.antara,
                themeEn = theme.first, themeTa = theme.second
            )
        }

        // Group consecutive Sookshma segments by Dasha–Bhukti–Antara.
        val groups = ArrayList<MutableList<RawSeg>>()
        for (seg in raw) {
            val lastGroup = groups.lastOrNull()
            if (lastGroup != null) {
                val f = lastGroup.first()
                if (f.dasha == seg.dasha && f.bhukti == seg.bhukti && f.antara == seg.antara) {
                    lastGroup += seg
                    continue
                }
            }
            groups += mutableListOf(seg)
        }

        fun groupDays(g: List<RawSeg>): Long =
            Duration.between(g.first().startI, g.last().endI).toDays()

        // Merge smallest groups into their predecessor until <= 4.
        while (groups.size > 4) {
            var minIdx = 1
            for (i in 2 until groups.size) {
                if (groupDays(groups[i]) < groupDays(groups[minIdx])) minIdx = i
            }
            groups[minIdx - 1] += groups[minIdx]
            groups.removeAt(minIdx)
        }
        // Split the longest group at a real Sookshma boundary until >= 3.
        while (groups.size < 3) {
            var longIdx = -1
            var longDays = 40L
            for (i in groups.indices) {
                if (groups[i].size > 1 && groupDays(groups[i]) > longDays) {
                    longDays = groupDays(groups[i])
                    longIdx = i
                }
            }
            if (longIdx < 0) break
            val g = groups[longIdx]
            val mid = g.first().startI.plus(Duration.between(g.first().startI, g.last().endI).dividedBy(2))
            var splitAt = 1
            var bestDiff = Long.MAX_VALUE
            for (i in 1 until g.size) {
                val diff = kotlin.math.abs(Duration.between(mid, g[i].startI).toDays())
                if (diff < bestDiff) {
                    bestDiff = diff
                    splitAt = i
                }
            }
            val second = g.drop(splitAt).toMutableList()
            val firstPart = g.take(splitAt).toMutableList()
            groups[longIdx] = firstPart
            groups.add(longIdx + 1, second)
        }

        return groups.map { toSegment(it) }
            .filter { !it.end.isBefore(it.start) }
    }

    /** "Jan–Mar 2027: Career growth" style lines, bilingual by flag. */
    fun forecastLines(segments: List<ForecastSegment>, tamil: Boolean): List<String> {
        val loc = if (tamil) Locale("ta") else Locale.ENGLISH
        val mf = DateTimeFormatter.ofPattern("MMM", loc)
        return segments.map { s ->
            val range = if (s.start.year == s.end.year) {
                "${mf.format(s.start)}–${mf.format(s.end)} ${s.end.year}"
            } else {
                "${mf.format(s.start)} ${s.start.year} – ${mf.format(s.end)} ${s.end.year}"
            }
            "$range: ${if (tamil) s.themeTa else s.themeEn}"
        }
    }

    // ---------- requested-year evaluation ----------

    /**
     * Evaluates Dasha–Bhukti–Antara mid-[year] plus Saturn/Jupiter
     * transit houses from the natal Moon for that year, relative
     * to this question's favorable/denying houses.
     */
    fun yearLine(
        chart: ChartResult,
        settings: AstrologySettings,
        question: BrainQuestion,
        all: List<KpSignificatorEngine.HouseSignificators>,
        year: Int,
        siderealLonAt: (Graha, Instant) -> Double?,
        tamil: Boolean
    ): String? {
        val zone = chart.input.zoneId
        val birth = chart.input.localDateTime.atZone(zone).toInstant()
        val mid = LocalDate.of(year, 7, 15).atTime(12, 0).atZone(zone).toInstant()
        val chain = Vimshottari.runningChain(
            birth, chart.moon.siderealLon, mid, levels = 3, yearDays = settings.yearDays
        )
        if (chain.size < 3) return null
        val d = chain[0].lord
        val b = chain[1].lord
        val a = chain[2].lord
        val favW = weighted(all, d, question.favHouses) +
            weighted(all, b, question.favHouses) + weighted(all, a, question.favHouses)
        val denW = weighted(all, d, question.denHouses) +
            weighted(all, b, question.denHouses) + weighted(all, a, question.denHouses)
        val natalMoonSign = chart.moon.signIndex
        fun houseWord(g: Graha): Pair<Int, Boolean>? {
            val lon = runCatching { siderealLonAt(g, mid) }.getOrNull() ?: return null
            val sign = Nakshatra.signIndexOf(lon)
            val h = ((sign - natalMoonSign + 12) % 12) + 1
            val fav = if (g == Graha.SATURN) h in setOf(3, 6, 11) else h in setOf(2, 5, 7, 9, 11)
            return h to fav
        }
        val sat = houseWord(Graha.SATURN)
        val jup = houseWord(Graha.JUPITER)
        return if (tamil) {
            val support = when {
                favW > denW && favW > 0 -> "ஆதரவாக உள்ளது"
                denW > favW && denW > 0 -> "ஆதரவாக இல்லை — பொறுமை தேவை"
                else -> "நடுநிலையாக உள்ளது"
            }
            buildString {
                append("$year ஆண்டின் நடுவில் ${d.name(true)}–${b.name(true)}–${a.name(true)} ஓடும் — இந்த விஷயத்திற்கு $support.")
                if (sat != null) append(" சந்திரனில் இருந்து சனி ${sat.first}ஆம் இடத்தில் (${if (sat.second) "சாதகம்" else "சோதனை"}).")
                if (jup != null) append(" குரு ${jup.first}ஆம் இடத்தில் (${if (jup.second) "சாதகம்" else "சோதனை"}).")
            }
        } else {
            val support = when {
                favW > denW && favW > 0 -> "supportive"
                denW > favW && denW > 0 -> "not especially supportive — patience helps"
                else -> "broadly neutral"
            }
            buildString {
                append("Mid-$year runs ${d.name(false)}–${b.name(false)}–${a.name(false)} — $support for this matter.")
                if (sat != null) append(" Saturn is ${ordinalEn(sat.first)} from Moon (${if (sat.second) "favourable" else "testing"}).")
                if (jup != null) append(" Jupiter ${ordinalEn(jup.first)} (${if (jup.second) "favourable" else "testing"}).")
            }
        }
    }
}
