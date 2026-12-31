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
    val special: String = "",
    /** Risk/caution framing (owner 0.8.1): never branded "Strong Yoga";
     *  verdicts read Low Risk / Moderate Caution / High Caution and
     *  windows are caution periods activating 6, 8, 12. */
    val isRiskQuestion: Boolean = false,
    /** Natal-nature question (owner 0.8.16): "love or arranged marriage?",
     *  "marital harmony", "lifelong traits" style questions are about the
     *  chart itself, so Gate 2 accepts support found anywhere in the chart's
     *  Vimshottari Dasha–Bhukti sequence instead of demanding that today's
     *  running sub-period happens to hit the same houses. */
    val timeless: Boolean = false
)

/** One joint-significator Dasha–Bhukti–Antara window (Layer 3).
 *  Always inside its own Antara period — never a merged multi-year span. */
data class BrainWindow(
    val start: LocalDate,
    val end: LocalDate,
    val dasha: Graha,
    val bhukti: Graha,
    val antara: Graha,
    val score: Int,
    /** "near" = within next 24 months, "peak" = best in next 10 years, "" = unclassified. */
    val kind: String = ""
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
    /** Plain-language verdict pill (owner 0.8.1 hero card). */
    val clearVerdictEn: String,
    val clearVerdictTa: String,
    /** 0 = green (favorable/safe), 1 = amber (moderate/mixed), 2 = red (weak/high risk). */
    val clearLevel: Int,
    /** 2–3 jargon-free sentences answering in everyday language. */
    val plainEn: String,
    val plainTa: String,
    val currentChain: List<Graha> = emptyList(),
    /** Dynamic narrator lines (owner 0.8.4): ruling planets, current
     *  Dasha–Bhukti support, specialist bullets, guidance. */
    val narratorEn: List<String> = emptyList(),
    val narratorTa: List<String> = emptyList(),
    /** Next-12-months segmented forecast lines (special "next12"). */
    val forecastEn: List<String> = emptyList(),
    val forecastTa: List<String> = emptyList(),
    /** 5-Gate Convergence (owner 0.8.15): how many of the five systems
     *  agree (0..5). Defaulted so older callers stay binary-compatible. */
    val convergenceGatesPassed: Int = 0,
    /** One-line gate breakdown, e.g. "①KP 4-step ✓ · ②… ✗". */
    val convergenceSummaryEn: String = "",
    val convergenceSummaryTa: String = "",
    /** Birth-time boundary warnings (Gate 5); empty = nothing to flag. */
    val boundaryWarningsEn: List<String> = emptyList(),
    val boundaryWarningsTa: List<String> = emptyList(),
    /** Why the headline % was discounted (owner 0.8.16); "" = no change. */
    val confidenceNoteEn: String = "",
    val confidenceNoteTa: String = ""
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
        "Marriage & Family" to "திருமணம் & குடும்பம்",
        "Career & Business" to "வேலை & தொழில்",
        "Wealth, Debt & Property" to "பணம் & சொத்து",
        "Children & Education" to "குழந்தை & கல்வி",
        "Travel & Foreign" to "பயணம் & வெளிநாடு",
        "Health & Recovery" to "ஆரோக்கியம்",
        "Legal, Disputes & Competition" to "சட்டம் & வழக்கு",
        "Spirituality & Life Path" to "ஆன்மீகம் & வாழ்க்கை",
        "Current Period & Transits" to "தற்போதைய காலம்",
        "Timing & Practical Guidance" to "சாதக காலம் & வழிகாட்டி"
    )

    private fun q(
        id: String, cat: Int, en: String, ta: String,
        fav: Set<Int>, den: Set<Int>, cusp: Int,
        keywords: List<String>, special: String = "", isRisk: Boolean = false,
        timeless: Boolean = false
    ) = BrainQuestion(id, cat, en, ta, fav, den, cusp, keywords, special, isRisk, timeless)

    val QUESTIONS: List<BrainQuestion> = listOf(
        // --- இன்றைய முழு பலன் / Today's full prediction (owner 0.8.8, first) ---
        q("today_forecast", 8, "Today's Full Prediction", "இன்றைய முழு பலன்",
            setOf(1, 3, 6, 10, 11), setOf(8, 12), 1,
            listOf("today's forecast", "today forecast", "daily forecast", "today's prediction",
                "இன்றைய முழு பலன்", "இன்றைய பலன்", "தினசரி பலன்"), "todayForecast"),
        // --- திருமணம் / Marriage ---
        q("marriage_promise", 0, "Marriage promise & timing", "திருமண வாக்குறுதி & நேரம்",
            setOf(2, 7, 11), setOf(1, 6, 10), 7,
            listOf("marriage", "wedding", "get married", "திருமணம்", "கல்யாணம்", "திருமண வாக்குறுதி")),
        q("love_arranged", 0, "Love or arranged marriage?", "காதல் திருமணமா? ஏற்பாடா?",
            setOf(2, 7, 11), setOf(1, 6, 10), 7,
            listOf("love marriage", "arranged", "love or arranged", "காதல்", "ஏற்பாடு திருமணம்"), "loveArranged", timeless = true),
        q("marriage_delay", 0, "Marriage delay / Punarphoo dosham check", "திருமண தாமதம் / புனர்பூ தோஷச் சோதனை",
            setOf(2, 7, 11), setOf(1, 6, 10), 7,
            listOf("delay", "punarpu", "punarphoo", "late marriage", "தாமதம்", "புனர்பூ"), "punarpu", timeless = true),
        q("marital_harmony", 0, "Marital harmony", "மணவாழ்க்கை இணக்கம்",
            setOf(2, 7, 11), setOf(6, 10, 12), 7,
            listOf("harmony", "spouse", "relationship", "partner nature", "இணக்கம்", "துணை", "வாழ்க்கைத் துணை"), timeless = true),
        q("second_marriage", 0, "Second marriage promise", "இரண்டாம் திருமண வாக்குறுதி",
            setOf(9, 11), setOf(6, 8, 12), 11,
            listOf("second marriage", "remarriage", "second married", "இரண்டாம் திருமணம்", "மறுமணம்"), "second", timeless = true),
        // --- வேலை & தொழில் / Career & Business ---
        q("job_vs_business", 1, "Job or business?", "வேலையா? தொழிலா?",
            setOf(2, 6, 10, 11), setOf(1, 4, 12), 10,
            listOf("job or business", "business or job", "own business", "வேலையா தொழிலா", "தொழில் தொடங்க"), "jobVsBusiness", timeless = true),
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
            listOf("best career", "career fields", "which field", "which job", "தொழில் துறை", "எந்தத் தொழில்", "எந்த வேலை"), "fields", timeless = true),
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
            listOf("speculation", "share market", "shares", "gambling", "risky investment", "பங்கு", "ஊகம்", "பந்தயம்"), isRisk = true),
        q("savings", 2, "Savings & accumulation", "சேமிப்பு வளர்ச்சி",
            setOf(2, 11), setOf(8, 12), 2,
            listOf("savings", "save money", "accumulate", "சேமிப்பு", "சேமிக்க")),
        // --- வெளிநாடு / Foreign ---
        q("foreign_trip", 4, "Short foreign trip", "குறுகிய வெளிநாட்டுப் பயணம்",
            setOf(3, 9, 12), setOf(8), 12,
            listOf("foreign trip", "travel abroad", "overseas trip", "abroad travel", "வெளிநாட்டுப் பயணம்", "வெளிநாடு போவேனா")),
        q("foreign_job", 4, "Foreign job / PR / settlement", "வெளிநாட்டு வேலை / நிரந்தரக் குடியிருப்பு",
            setOf(2, 3, 6, 9, 11, 12), setOf(4, 8), 9,
            listOf("foreign job", "settle abroad", "pr abroad", "work abroad", "வெளிநாட்டு வேலை", "வெளிநாட்டில் குடியேற")),
        q("foreign_return", 4, "Return to homeland", "சொந்த ஊர் திரும்புதல்",
            setOf(4, 12), setOf(3, 9), 4,
            listOf("return home", "come back", "return to india", "திரும்பி வருவேனா", "சொந்த ஊர் திரும்ப")),
        q("foreign_education", 3, "Foreign education", "வெளிநாட்டுக் கல்வி",
            setOf(3, 9, 12), setOf(8), 9,
            listOf("foreign study", "study abroad", "overseas education", "வெளிநாட்டுக் கல்வி", "வெளிநாட்டில் படி")),
        // --- குழந்தை & கல்வி / Children & Education ---
        q("child_promise", 3, "Child birth promise", "குழந்தை வாக்குறுதி",
            setOf(2, 5, 11), setOf(1, 4, 10), 5,
            listOf("child", "baby", "children", "குழந்தை", "கர்ப்பம்")),
        q("child_timing", 3, "Child birth timing", "குழந்தை பிறப்பு நேரம்",
            setOf(2, 5, 11), setOf(1, 4, 10), 5,
            listOf("child birth timing", "when will child", "conceive", "குழந்தை பிறப்பு நேரம்", "குழந்தை எப்போது")),
        q("higher_education", 3, "Higher education / degree", "உயர்கல்வி / பட்டம்",
            setOf(4, 9, 11), setOf(8, 12), 9,
            listOf("higher education", "degree", "masters", "pg study", "உயர்கல்வி", "பட்டம்")),
        q("competitive_exams", 3, "Competitive examinations", "போட்டித் தேர்வுகள்",
            setOf(4, 6, 9, 11), setOf(8, 12), 9,
            listOf("competitive exam", "entrance exam", "exam success", "தேர்வு வெற்றி", "போட்டித் தேர்வு")),
        q("education_promise", 3, "Education promise", "கல்வி வாக்குறுதி",
            setOf(4, 9, 11), setOf(8, 12), 4,
            listOf("education", "study", "studies", "academic", "கல்வி", "படிப்பு")),
        // --- ஆரோக்கியம் & சட்டம் / Health & Legal ---
        q("health_vulnerability", 5, "Health vulnerability check", "உடல்நல பலவீனச் சோதனை",
            setOf(1, 10, 11), setOf(6, 8, 12), 1,
            listOf("health vulnerability", "health weakness", "health problem", "உடல்நலம்", "ஆரோக்கியம்", "உடம்பு பிரச்சினை"), isRisk = true),
        q("surgery_windows", 5, "Surgery / hospitalization risk windows", "அறுவை சிகிச்சை / மருத்துவமனை அபாயக் காலங்கள்",
            setOf(6, 8, 12), setOf(1, 5, 11), 6,
            listOf("surgery", "hospitalization", "hospital", "operation", "அறுவை சிகிச்சை", "மருத்துவமனை"), isRisk = true),
        q("legal_success", 6, "Legal / court success", "வழக்கு / நீதிமன்ற வெற்றி",
            setOf(6, 11), setOf(8, 12), 6,
            listOf("legal", "court", "case success", "lawsuit", "வழக்கு", "நீதிமன்றம்", "சட்டம்")),
        q("accident_risk", 5, "Accident / injury risk windows", "விபத்து / காய அபாயக் காலங்கள்",
            setOf(1, 11), setOf(6, 8, 12), 8,
            listOf("accident", "injury", "injured", "விபத்து", "காயம்"), isRisk = true),
        q("recovery", 5, "Health recovery promise", "உடல்நல மீட்பு வாக்குறுதி",
            setOf(1, 10, 11), setOf(6, 8, 12), 1,
            listOf("recovery", "heal", "cure", "get well", "குணம்", "மீட்பு", "உடல்நலம் தேறுமா")),
        // --- தற்போதைய காலம் / Current Period & Transit ---
        q("current_dbas", 8, "Current Dasha–Bhukti–Antara–Sookshma", "தற்போதைய தசா–புக்தி–அந்தரம்–சூட்சுமம்",
            setOf(2, 6, 10, 11), setOf(8, 12), 10,
            listOf("current dasha", "running dasha", "now running", "தற்போதைய தசா", "ஓடும் தசை", "தசா நிலை"), "current"),
        q("next12", 8, "Next 12-month forecast", "அடுத்த 12 மாத முன்னறிவிப்பு",
            setOf(2, 6, 10, 11), setOf(8, 12), 10,
            listOf("next 12 months", "next year forecast", "coming year", "அடுத்த 12", "வரும் ஆண்டு", "அடுத்த ஆண்டு"), "next12"),
        q("transit_impact", 8, "Current transit & Chandrashtamam impact", "தற்போதைய கோச்சாரம் & சந்திராஷ்டமத் தாக்கம்",
            setOf(1, 10, 11), setOf(6, 8, 12), 1,
            listOf("transit impact", "chandrashtamam", "current transit", "கோச்சாரம்", "சந்திராஷ்டமம்"), "transit"),
        q("period_quality", 8, "Overall current period quality", "தற்போதைய காலத்தின் பொதுத் தன்மை",
            setOf(1, 2, 10, 11), setOf(6, 8, 12), 10,
            listOf("overall period", "current period", "how is this period", "தற்போதைய காலம்", "கால நிலை")),
        // --- 0.8.19 expansion: 21 more predictable life questions ---
        q("spouse_nature", 0, "Spouse nature & background", "வாழ்க்கைத் துணையின் இயல்பு & பின்னணி",
            setOf(7, 9, 11), setOf(6, 8, 12), 7,
            listOf("spouse nature", "husband nature", "wife nature", "spouse background", "partner background",
                "கணவர் இயல்பு", "மனைவி இயல்பு", "துணை இயல்பு", "வாழ்க்கைத் துணை பின்னணி"), timeless = true),
        q("family_peace", 0, "Family peace & in-laws", "குடும்ப அமைதி & மாமியார்-மருமகள் உறவு",
            setOf(2, 4, 11), setOf(6, 8, 12), 4,
            listOf("family peace", "in-laws", "in laws", "mother in law", "family harmony",
                "குடும்ப அமைதி", "மாமியார்", "மாமனார்", "குடும்பம்")),
        q("business_partnership", 1, "Business partnership success", "கூட்டுத் தொழில் வெற்றி",
            setOf(7, 10, 11), setOf(6, 8, 12), 7,
            listOf("partnership", "business partner", "partner business", "joint business",
                "கூட்டுத் தொழில்", "பார்ட்னர்", "கூட்டாளி")),
        q("career_breakthrough", 1, "Career breakthrough / retirement", "தொழில் திருப்புமுனை / ஓய்வு",
            setOf(2, 10, 11), setOf(8, 12), 10,
            listOf("breakthrough", "career turning", "retire", "retirement",
                "திருப்புமுனை", "ஓய்வு", "ஓய்வு பெறுவது")),
        q("ancestral_property", 2, "Ancestral property / inheritance", "பூர்விக சொத்து / வாரிசு உரிமை",
            setOf(4, 8, 11), setOf(6, 12), 4,
            listOf("inheritance", "inherit", "ancestral", "father property", "family property",
                "பூர்விக சொத்து", "பாரம்பரிய சொத்து", "வாரிசு", "சொத்துரிமை")),
        q("loan_approval", 2, "Loan approval", "கடன் அனுமதி",
            setOf(6, 11), setOf(8, 12), 6,
            listOf("loan approval", "loan sanction", "loan approved", "get a loan",
                "கடன் அனுமதி", "லோன் அனுமதி", "லோன் கிடைக்குமா")),
        q("child_wellbeing", 3, "Child's wellbeing & progress", "குழந்தையின் நலம் & முன்னேற்றம்",
            setOf(5, 9, 11), setOf(6, 8, 12), 5,
            listOf("child progress", "child health", "child wellbeing", "children wellbeing",
                "குழந்தையின் நலம்", "குழந்தை முன்னேற்றம்", "குழந்தை ஆரோக்கியம்")),
        q("scholarship", 3, "Scholarship & study support", "உதவித்தொகை & படிப்பு ஆதரவு",
            setOf(4, 9, 12), setOf(8), 9,
            listOf("scholarship", "stipend", "study grant", "education loan",
                "உதவித்தொகை", "கல்வி உதவி", "கல்வி கடன்")),
        q("relocation", 4, "Relocation / house shift", "இடமாற்றம் / வீடு மாற்றம்",
            setOf(3, 4, 12), setOf(8), 4,
            listOf("relocat", "shift house", "move house", "house shift", "change city",
                "இடமாற்றம்", "வீடு மாற்ற", "குடி பெயர")),
        q("short_travel", 4, "Short & frequent travel", "குறுகிய & அடிக்கடி பயணம்",
            setOf(3, 9), setOf(8, 12), 3,
            listOf("short travel", "frequent travel", "local travel", "travelling often",
                "அடிக்கடி பயணம்", "குறுகிய பயணம்", "சிறு பயணம்")),
        q("permanent_settlement", 4, "Permanent foreign settlement / residency", "நிரந்தர வெளிநாட்டு குடியுரிமை",
            setOf(3, 9, 12), setOf(4, 8), 12,
            listOf("permanent residen", "green card", "citizenship", "settle abroad permanently",
                "நிரந்தர குடியுரிமை", "குடியுரிமை", "நிரந்தரமாக வெளிநாடு")),
        q("mental_peace", 5, "Mental peace, stress & sleep", "மன அமைதி, மன அழுத்தம் & தூக்கம்",
            setOf(4, 12), setOf(1, 6, 8), 12,
            listOf("stress", "mental peace", "sleep", "anxiety", "depression", "insomnia",
                "மன அமைதி", "மன அழுத்தம்", "தூக்கம்", "கவலை")),
        q("govt_penalty", 6, "Government, tax & penalty caution", "அரசு, வரி & அபராத எச்சரிக்கை",
            setOf(8, 12), setOf(2, 11), 8,
            listOf("tax", "penalty", "fine", "government notice", "income tax", "audit",
                "வரி", "அபராதம்", "அரசு நோட்டீஸ்", "வருமான வரி"), isRisk = true),
        q("rivals", 6, "Overcoming rivals & competition", "எதிரிகள் & போட்டியை வெல்லுதல்",
            setOf(6, 11), setOf(8, 12), 6,
            listOf("rival", "competitor", "enemy", "opponent", "overcome enemies",
                "எதிரி", "போட்டியாளர்", "எதிர்ப்பு")),
        q("spiritual_pilgrimage", 7, "Spiritual growth & pilgrimage", "ஆன்மீக வளர்ச்சி & யாத்திரை",
            setOf(5, 9, 12), setOf(6, 8), 9,
            listOf("spiritual", "pilgrimage", "temple visit", "worship", "religious journey",
                "ஆன்மீக", "ஆன்மிக", "யாத்திரை", "கோவில்")),
        q("life_purpose", 7, "Core life purpose & strengths", "வாழ்க்கை நோக்கம் & பலம்",
            setOf(1, 5, 9, 10), setOf(6, 8, 12), 1,
            listOf("life purpose", "life path", "strengths", "my mission", "purpose of life",
                "வாழ்க்கை நோக்கம்", "நோக்கம்", "பலம்"), timeless = true),
        q("intuition_occult", 7, "Intuition, research & occult aptitude", "உள்ளுணர்வு, ஆராய்ச்சி & மறைஞானம்",
            setOf(5, 8, 12), setOf(2, 11), 5,
            listOf("intuition", "research", "occult", "psychic", "astrology study",
                "உள்ளுணர்வு", "ஆராய்ச்சி", "மறைஞானம்", "ஜோதிட ஆய்வு"), timeless = true),
        q("saturn_jupiter_transit", 8, "Saturn (Sade Sati / Ashtama) & Jupiter transit impact", "சனி (ஏழரை / அஷ்டமம்) & குரு பெயர்ச்சி தாக்கம்",
            setOf(1, 10, 11), setOf(6, 8, 12), 1,
            listOf("sade sati", "saturn transit", "ashtama", "jupiter transit", "guru peyarchi",
                "ஏழரை", "அஷ்டம", "சனி பெயர்ச்சி", "குரு பெயர்ச்சி"), isRisk = true),
        q("windfall", 9, "Sudden windfall / unexpected gain", "திடீர் லாபம் / எதிர்பாராத ஆதாயம்",
            setOf(2, 5, 8, 11), setOf(6, 12), 11,
            listOf("windfall", "sudden gain", "lottery", "unexpected gain", "sudden money",
                "திடீர் லாபம்", "எதிர்பாராத", "லாட்டரி", "திடீர் பணம்")),
        q("best_windows", 9, "Best upcoming windows for big decisions", "முக்கிய முடிவுகளுக்கான சிறந்த காலங்கள்",
            setOf(1, 5, 9, 10, 11), setOf(6, 8, 12), 1,
            listOf("best window", "best time for", "big decision", "good time to", "auspicious time",
                "சிறந்த காலம்", "முக்கிய முடிவு", "நல்ல காலம்", "சிறந்த நேரம்")),
        q("practical_guidance", 9, "Most supportive planets & practical guidance", "ஆதரவான கிரகங்கள் & நடைமுறை வழிகாட்டி",
            setOf(1, 9, 10, 11), setOf(6, 8, 12), 1,
            listOf("guidance", "practical advice", "what should i do", "supportive planet", "remedy",
                "வழிகாட்டி", "ஆலோசனை", "பரிகாரம்", "என்ன செய்ய"))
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

    /**
     * Quick search for the question list (owner 0.8.19): case-insensitive
     * substring over the English and Tamil titles and keywords, optionally
     * narrowed to one category (-1 = all). An empty query matches all.
     */
    fun searchQuestions(query: String, category: Int = -1): List<BrainQuestion> {
        val q = query.trim().lowercase(Locale.ROOT)
        return QUESTIONS.filter { question ->
            (category == -1 || question.category == category) &&
                (q.isEmpty() || (listOf(question.titleEn, question.titleTa) + question.keywords)
                    .any { it.lowercase(Locale.ROOT).contains(q) })
        }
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
        fun segmentScore(lords: List<Graha>, minHits: Int): Int {
            var f = 0
            var d = 0
            var hits = 0
            for (lord in lords) {
                val fw = weighted(all, lord, fav)
                if (fw > 0) hits++
                f += fw
                d += weighted(all, lord, den)
            }
            return if (hits >= minHits) f - d else Int.MIN_VALUE / 2
        }
        fun collect(minHits: Int): List<BrainWindow> {
            val out = ArrayList<BrainWindow>()
            for (md in Vimshottari.mahadashas(birth, chart.moon.siderealLon, count = 12, yearDays = settings.yearDays)) {
                if (!overlaps(md)) continue
                for (bd in Vimshottari.bhuktisOf(md, settings.yearDays)) {
                    if (!overlaps(bd)) continue
                    for (ad in Vimshottari.subPeriodsOf(bd, settings.yearDays)) {
                        if (!overlaps(ad)) continue
                        val lords = listOf(md.lord, bd.lord, ad.lord)
                        val score = segmentScore(lords, minHits)
                        if (score <= 0) continue
                        val start = maxOf(ad.start, fromI).atZone(zone).toLocalDate()
                        val end = minOf(ad.end, toI).atZone(zone).toLocalDate()
                        if (end.isBefore(start)) continue
                        out += BrainWindow(
                            start = start, end = end,
                            dasha = md.lord, bhukti = bd.lord, antara = ad.lord,
                            score = score
                        )
                    }
                }
            }
            return out
        }
        var windows = collect(2)
        if (windows.isEmpty()) windows = collect(1)
        return windows.sortedWith(
            compareByDescending<BrainWindow> { it.score }.thenBy { it.start }
        ).take(limit).sortedBy { it.start }
    }

    /** Today's full prediction answer (owner 0.8.8) from
     *  [TodayForecastEngine]; hero verdict + plain summary + proof. */
    private fun todayForecastAnswer(
        chart: ChartResult,
        question: BrainQuestion,
        settings: AstrologySettings,
        today: LocalDate,
        siderealLonAt: (Graha, Instant) -> Double?
    ): BrainAnswer {
        val zone = chart.input.zoneId
        val f = TodayForecastEngine.compute(chart, settings, today, siderealLonAt)
        val promise = when (f.mood) {
            CalendarMood.GREEN -> BrainPromise.STRONG
            CalendarMood.AMBER -> BrainPromise.MODERATE
            CalendarMood.RED -> BrainPromise.WEAK
        }
        fun chainText(tamil: Boolean): String =
            f.chain.joinToString("–") { it.name(tamil) }
        fun bestText(tamil: Boolean): String =
            if (f.bestWindows.isEmpty()) {
                if (tamil) "சிறந்த ஹோரை நேரம் இல்லை — ${f.gowriSlotTa} (கௌரி) நேரத்தைப் பயன்படுத்தவும்."
                else "No strong Hora window — use the ${f.gowriSlotEn} (Gowri) time."
            } else {
                f.bestWindows.joinToString("; ") { w ->
                    "${if (tamil) w.labelTa else w.labelEn} ${f.windowRangeText(w, zone, tamil)}"
                }
            }
        fun avoidText(tamil: Boolean): String =
            if (f.avoidWindows.isEmpty()) {
                if (tamil) "ராகு/எமகண்ட நேரங்கள் சூரிய உதயக் கணக்கில் கிடைக்கவில்லை."
                else "Rahu/Yamagandam windows unavailable (ephemeris)."
            } else {
                f.avoidWindows.joinToString("; ") { w ->
                    "${if (tamil) w.labelTa else w.labelEn} ${f.windowRangeText(w, zone, tamil)}"
                }
            }
        val proofEn = listOf(
            "Day verdict: ${f.verdictEn} — Tara Balam ${f.tara?.name(false) ?: "?"} " +
                "(transit Moon in ${Names.sign(f.transitMoonSign, false)}, " +
                "${Names.star(f.transitMoonStar, false)}; natal Moon in " +
                "${Names.sign(chart.moon.signIndex, false)}, ${Names.star(chart.moon.starIndex, false)}).",
            if (f.chandrashtamam)
                "Chandrashtamam is active today (transit Moon in the 8th sign from the natal Moon) — keep a low profile."
            else
                "No Chandrashtamam today.",
            "Active Dasha–Bhukti–Antara: ${chainText(false)}; Antara lord significates houses " +
                f.antaraHouses.joinToString(", ") + ".",
            "Gowri Panchangam slot today: ${f.gowriSlotEn} " + (if (f.gowriGood) "(good)" else "(avoid starting new work)") + ".",
            "Best windows today: ${bestText(false)}.",
            "Avoid today: ${avoidText(false)}."
        )
        val proofTa = listOf(
            "நாள் தீர்ப்பு: ${f.verdictTa} — தாராபலம் ${f.tara?.name(true) ?: "?"} " +
                "(கோச்சாரச் சந்திரன் ${Names.sign(f.transitMoonSign, true)}, ${Names.star(f.transitMoonStar, true)}; " +
                "பிறப்புச் சந்திரன் ${Names.sign(chart.moon.signIndex, true)}, ${Names.star(chart.moon.starIndex, true)}).",
            if (f.chandrashtamam)
                "இன்று சந்திராஷ்டமம் உள்ளது (பிறப்புச் சந்திரனிலிருந்து 8ஆம் ராசியில் கோச்சாரச் சந்திரன்) — அமைதியாக இருக்கவும்."
            else
                "இன்று சந்திராஷ்டமம் இல்லை.",
            "தற்போதைய தசா–புக்தி–அந்தரம்: ${chainText(true)}; அந்தர நாதன் ${f.antaraHouses.joinToString(", ")} ஆகிய பாவங்களைக் குறிக்கிறது.",
            "இன்றைய கௌரி பஞ்சாங்க நிலை: ${f.gowriSlotTa} " + (if (f.gowriGood) "(நல்லது)" else "(புதிய முயற்சி தவிர்க்கவும்)") + ".",
            "இன்றைய சிறந்த நேரங்கள்: ${bestText(true)}.",
            "இன்று தவிர்க்கவும்: ${avoidText(true)}."
        )
        return BrainAnswer(
            question = question,
            promise = promise,
            confidence = f.confidence,
            proofEn = proofEn,
            proofTa = proofTa,
            windows = emptyList(),
            transitEn = f.transitEn,
            transitTa = f.transitTa,
            strengthEn = "Dasha–Bhukti–Antara ${chainText(false)} (Antara lord houses " +
                "${f.antaraHouses.joinToString(", ")}); Tara Balam ${f.tara?.name(false) ?: "?"}; " +
                if (f.chandrashtamam) "Chandrashtamam active." else "No Chandrashtamam.",
            strengthTa = "தசா–புக்தி–அந்தரம் ${chainText(true)} (அந்தர நாதன் பாவங்கள் " +
                "${f.antaraHouses.joinToString(", ")}); தாராபலம் ${f.tara?.name(true) ?: "?"}; " +
                if (f.chandrashtamam) "சந்திராஷ்டமம் உள்ளது." else "சந்திராஷ்டமம் இல்லை.",
            explanationEn = (f.summaryEn + listOf("Best: ${bestText(false)}.", "Avoid: ${avoidText(false)}.")).joinToString(" "),
            explanationTa = (f.summaryTa + listOf("சிறந்தவை: ${bestText(true)}.", "தவிர்க்கவும்: ${avoidText(true)}.")).joinToString(" "),
            clearVerdictEn = f.verdictEn,
            clearVerdictTa = f.verdictTa,
            clearLevel = f.clearLevel,
            plainEn = f.summaryEn.joinToString(" "),
            plainTa = f.summaryTa.joinToString(" "),
            currentChain = f.chain,
            narratorEn = f.summaryEn + listOf("Best today: ${bestText(false)}.", "Avoid today: ${avoidText(false)}."),
            narratorTa = f.summaryTa + listOf("இன்றைய சிறந்தவை: ${bestText(true)}.", "இன்று தவிர்க்கவும்: ${avoidText(true)}.")
        )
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
        shadbalaTotals: Map<Graha, Double>? = null,
        /** Year extracted from free-text questions (owner 0.8.4). */
        requestedYear: Int? = null,
        /** Single instant for Gate 3 transits (owner 0.8.21). */
        now: Instant = today.atTime(12, 0).atZone(chart.input.zoneId).toInstant()
    ): BrainAnswer {
        val base = answerCore(chart, question, settings, today, siderealLonAt, shadbalaTotals, requestedYear)
        return withConvergenceGates(chart, base, settings, today, siderealLonAt, now)
    }

    /**
     * 5-Gate Convergence layer (owner 0.8.15, fused in 0.8.16): scores the
     * answer with [ConvergenceEngine] and attaches the badge counts, the
     * bilingual breakdown and any birth-time boundary warnings.
     *
     * 0.8.16 also folds the gate ratio and the Gate-5 boundary penalty into
     * the headline `confidence`, so a high percentage can never sit above a
     * red "2/5 systems agree" badge. The number is only ever lowered
     * (capped by [ConvergenceEngine.confidenceCap], minus the boundary
     * points), never raised, and the reason is printed as a bilingual
     * [BrainAnswer.confidenceNoteEn]/[confidenceNoteTa].
     */
    private fun withConvergenceGates(
        chart: ChartResult,
        answer: BrainAnswer,
        settings: AstrologySettings,
        today: LocalDate,
        siderealLonAt: (Graha, Instant) -> Double?,
        now: Instant
    ): BrainAnswer {
        val transit = ConvergenceEngine.transitSnapshot(chart, now, siderealLonAt)
        val report = runCatching {
            ConvergenceEngine.evaluate(
                natal = chart,
                question = answer.question,
                settings = settings,
                today = today,
                transitChart = transit,
                transitPlanets = transit?.planets.orEmpty(),
                activeDashaLord = answer.currentChain.firstOrNull()
            )
        }.getOrNull() ?: return answer
        val fused = ConvergenceEngine.fuseConfidence(answer.confidence, report)
        val noteEn = ConvergenceEngine.confidenceNote(
            answer.confidence, report.passedCount, report.boundary.penaltyPoints, tamil = false
        )
        val noteTa = ConvergenceEngine.confidenceNote(
            answer.confidence, report.passedCount, report.boundary.penaltyPoints, tamil = true
        )
        // Risk cards: keep the coloured pill in step with the fused %.
        val riskFraming = if (answer.question.isRiskQuestion && fused != answer.confidence) {
            KpBrainNarrator.riskFramingForPct(fused)
        } else null
        return answer.copy(
            confidence = fused,
            convergenceGatesPassed = report.passedCount,
            convergenceSummaryEn = report.summaryEn,
            convergenceSummaryTa = report.summaryTa,
            boundaryWarningsEn = report.boundaryWarningsEn,
            boundaryWarningsTa = report.boundaryWarningsTa,
            confidenceNoteEn = noteEn,
            confidenceNoteTa = noteTa,
            clearLevel = riskFraming?.level ?: answer.clearLevel,
            clearVerdictEn = riskFraming?.verdictEn ?: answer.clearVerdictEn,
            clearVerdictTa = riskFraming?.verdictTa ?: answer.clearVerdictTa,
            plainEn = riskFraming?.plainEn ?: answer.plainEn,
            plainTa = riskFraming?.plainTa ?: answer.plainTa
        )
    }

    /** The five KP layers plus special handlers, before the Gate layer. */
    private fun answerCore(
        chart: ChartResult,
        question: BrainQuestion,
        settings: AstrologySettings,
        today: LocalDate,
        siderealLonAt: (Graha, Instant) -> Double?,
        shadbalaTotals: Map<Graha, Double>?,
        requestedYear: Int?
    ): BrainAnswer {
        // Today's full prediction (owner 0.8.8): dedicated daily
        // engine — day verdict, DBAS, Hora/Gowri windows, avoid times.
        if (question.special == "todayForecast") {
            return todayForecastAnswer(chart, question, settings, today, siderealLonAt)
        }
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
        fun strengthNote(planet: Graha, tamil: Boolean): String {
            val pos = chart.planet(planet)
            val untenanted = chart.planets.none { it.graha != planet && it.starLord == planet }
            val bits = ArrayList<String>()
            if (untenanted) bits += if (tamil) "தனித்து வலுவானவர்" else "untenanted (boost)"
            if (pos.retrograde) bits += if (tamil) "வக்ரம்" else "retrograde"
            shadbalaTotals?.get(planet)?.let {
                bits += if (tamil) "ஷட்பலம் %.1f".format(it) else "Shadbala %.1f".format(it)
            }
            return if (bits.isEmpty()) "" else " [${bits.joinToString(", ")}]"
        }
        val lagnaSign = Nakshatra.signIndexOf(chart.ascendantSidereal)
        val sav = AshtakavargaEngine.sav(chart)
        val primarySign = (lagnaSign + question.primaryCusp - 1) % 12
        val savVal = sav[primarySign]
        val strengthEn = buildString {
            append("CSL ${csl.name(false)}${strengthNote(csl, false)}; Sub-Sub ${ssl.name(false)}${strengthNote(ssl, false)}; ")
            append("Star Lord ${starLord.name(false)}${strengthNote(starLord, false)}. ")
            append("${ordinalEn(question.primaryCusp)} house SAV = $savVal bindus")
            append(if (savVal >= 28) " (strong)" else if (savVal >= 24) " (moderate)" else " (weak)")
            append(".")
        }
        val strengthTa = buildString {
            append("${question.primaryCusp}ஆம் பாவ உபநாதன் ${csl.name(true)}${strengthNote(csl, true)}; உப-உபநாதன் ${ssl.name(true)}${strengthNote(ssl, true)}; நட்சத்திர நாதன் ${starLord.name(true)}${strengthNote(starLord, true)}. ")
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
        // Direct A-vs-B verdicts (owner 0.8.2): set by the love/arranged
        // and job/business comparison handlers below.
        var choiceKind: String? = null
        // Specialist clear-card overrides (owner 0.8.4 analyzers).
        var specialVerdictEn: String? = null
        var specialVerdictTa: String? = null
        var specialPlainEn: String? = null
        var specialPlainTa: String? = null
        var specialLevel: Int? = null
        var forecastEnList: List<String> = emptyList()
        var forecastTaList: List<String> = emptyList()
        var transitTodayData: KpBrainNarrator.TransitToday? = null
        when (question.special) {
            "punarpu" -> {
                // Exact owner algorithm (0.8.4) OR'd with the app's
                // pinned Marriage detector so both screens agree.
                val reasons = KpBrainNarrator.punarphooReasons(chart)
                val present = KpSignificatorEngine.hasPunarphoo(chart) || reasons.isNotEmpty()
                val levels7 = RulingPlanets.levelsOf(chart.cuspsSidereal[6])
                val satLinkEn = KpBrainNarrator.saturnSeventhLink(all, levels7.subLord, levels7.starLord, levels7.subSubLord, false)
                val satLinkTa = KpBrainNarrator.saturnSeventhLink(all, levels7.subLord, levels7.starLord, levels7.subSubLord, true)
                if (present) {
                    promise = downgrade(promise)
                    specialEn.append("Punarphoo (Moon–Saturn) dosham is PRESENT in this chart")
                    if (reasons.isNotEmpty()) {
                        specialEn.append(" — ${reasons.joinToString("; ") { it.first }}")
                    }
                    specialEn.append(". $satLinkEn This causes delay or repeated negotiations before marriage — delay, NOT denial. The promise is downgraded one grade. ")
                    specialTa.append("இந்த ஜாதகத்தில் புனர்பூ தோஷம் (சந்திரன்–சனி) உள்ளது")
                    if (reasons.isNotEmpty()) {
                        specialTa.append(" — ${reasons.joinToString("; ") { it.second }}")
                    }
                    specialTa.append(". $satLinkTa இது திருமணத்திற்கு முன் தாமதத்தையோ மீண்டும் மீண்டும் பேச்சுவார்த்தையையோ ஏற்படுத்தும் — தாமதம் தான், மறுப்பு அல்ல. வாக்குறுதி ஒரு நிலை குறைக்கப்பட்டது. ")
                    specialVerdictEn = "Punarpu Dosham Present (Delay / Extra Steps)"
                    specialVerdictTa = "புனர்பூ தோஷம் உள்ளது (தாமதம் / கூடுதல் முயற்சி)"
                    specialPlainEn = "Punarphoo dosham is present in this chart. It usually brings delay or repeated negotiations before marriage — it does NOT deny marriage. With patience and clear talks, marriage still happens well."
                    specialPlainTa = "இந்த ஜாதகத்தில் புனர்பூ தோஷம் உள்ளது. இது பொதுவாக திருமணத்திற்கு முன் தாமதத்தையோ மீண்டும் மீண்டும் பேச்சுவார்த்தையையோ கொண்டுவரும் — திருமணத்தை மறுக்காது. பொறுமையும் தெளிவான உரையாடலும் இருந்தால் திருமணம் நல்லபடியாக நடக்கும்."
                    specialLevel = 1
                } else {
                    specialEn.append("No Punarphoo (Moon–Saturn) dosham in this chart. ")
                    specialTa.append("இந்த ஜாதகத்தில் புனர்பூ தோஷம் (சந்திரன்–சனி) இல்லை. ")
                    specialVerdictEn = "No Punarpu Dosham"
                    specialVerdictTa = "புனர்பூ தோஷம் இல்லை"
                    specialPlainEn = "No Punarphoo dosham is present in this chart. The Moon–Saturn delay combination is absent, so marriage timing follows the normal promise without this specific delay factor."
                    specialPlainTa = "இந்த ஜாதகத்தில் புனர்பூ தோஷம் இல்லை. சந்திரன்–சனி தாமதக் கலவை இல்லாததால், திருமண நேரம் இந்தக் குறிப்பிட்ட தாமதக் காரணி இன்றி இயல்பான வாக்குறுதியைப் பின்பற்றும்."
                    specialLevel = 0
                }
            }
            "loveArranged" -> {
                val love = weighted(all, csl, setOf(5)) + weighted(all, ssl, setOf(5))
                val arranged = weighted(all, csl, setOf(2)) + weighted(all, ssl, setOf(2))
                when {
                    love > arranged -> {
                        choiceKind = "love"
                        specialEn.append("5th-house weight (love) ${love} exceeds 2nd-house weight (arranged) ${arranged} in the 7th CSL chain — love indication is stronger. ")
                        specialTa.append("7ஆம் பாவ உபநாதன் சங்கிலியில் 5ஆம் பாவ எடை ($love) 2ஆம் பாவ எடையை ($arranged) விட அதிகம் — காதல் திருமண அறிகுறி வலுவானது. ")
                    }
                    arranged > love -> {
                        choiceKind = "arranged"
                        specialEn.append("2nd-house weight (arranged/family) ${arranged} exceeds 5th-house weight (love) ${love} in the 7th CSL chain — arranged indication is stronger. ")
                        specialTa.append("2ஆம் பாவ எடை ($arranged) 5ஆம் பாவ எடையை ($love) விட அதிகம் — ஏற்பாட்டுத் திருமண அறிகுறி வலுவானது. ")
                    }
                    else -> {
                        choiceKind = "loveArrangedEqual"
                        specialEn.append("5th and 2nd house weights are equal (${love}) in the 7th CSL chain — both indications are balanced. ")
                        specialTa.append("5ஆம் மற்றும் 2ஆம் பாவ எடைகள் சமம் ($love) — இரு அறிகுறிகளும் சமநிலையில் உள்ளன. ")
                    }
                }
            }
            "govt" -> {
                // Strict KP govt rule (owner 0.8.4): Sun/Mars/Jupiter
                // directly connected to the 10th or 6th CSL chain
                // (or occupying 10th/6th) AND signifying 6, 10, 11.
                val levels6 = RulingPlanets.levelsOf(chart.cuspsSidereal[5])
                val planetHouses = KpSignificatorEngine.planetHouses(chart)
                val hits = KpBrainNarrator.govtAuthorityHits(
                    all, planetHouses,
                    csl, starLord, ssl,
                    levels6.subLord, levels6.starLord, levels6.subSubLord
                )
                specialEn.append(
                    if (hits.isEmpty())
                        "Strict KP check: no authority planet (Sun/Mars/Jupiter) is directly linked to the 10th or 6th CSL while signifying 6, 10, 11 — government indication is weak. "
                    else
                        "Strict KP check: ${hits.joinToString(", ") { it.name(false) }} link directly to the 10th/6th CSL chain and signify 6, 10, 11 (${hits.size} authority planet${if (hits.size == 1) "" else "s"}) — government indication present. "
                )
                specialTa.append(
                    if (hits.isEmpty())
                        "கண்டிப்பான KP சோதனை: அதிகாரக் கிரகம் (சூரியன்/செவ்வாய்/குரு) எதுவும் 10ஆம்/6ஆம் பாவ உபநாதனுடன் நேரடியாக இணைந்து 6, 10, 11 ஆகியவற்றைக் குறிக்கவில்லை — அரசு அறிகுறி பலவீனம். "
                    else
                        "கண்டிப்பான KP சோதனை: ${hits.joinToString(", ") { it.name(true) }} 10ஆம்/6ஆம் பாவ உபநாதன் சங்கிலியுடன் நேரடியாக இணைந்து 6, 10, 11 ஆகியவற்றைக் குறிக்கின்றன (${hits.size} அதிகாரக் கிரகம்${if (hits.size == 1) "" else "கள்"}) — அரசு அறிகுறி உள்ளது. "
                )
                if (hits.size >= 2 && promise == BrainPromise.WEAK) promise = BrainPromise.MIXED
                specialVerdictEn = when (hits.size) {
                    0 -> "Govt Indication Weak"
                    1 -> "Moderate Govt Indication"
                    else -> "Strong Govt Indication"
                }
                specialVerdictTa = when (hits.size) {
                    0 -> "அரசு அறிகுறி பலவீனம்"
                    1 -> "மிதமான அரசு அறிகுறி"
                    else -> "அரசு அறிகுறி வலுவானது"
                }
                specialPlainEn = when (hits.size) {
                    0 -> "By the strict KP government rule, the authority planets are not directly linked to your 10th/6th CSL chain with 6-10-11 signification — government job indication is weak right now. Private or business paths may suit better; competitive exams can still be tried with full preparation."
                    1 -> "By the strict KP government rule, one authority planet (${hits[0].name(false)}) links to your 10th/6th CSL chain and signifies 6, 10, 11 — a moderate government indication. Steady exam preparation can convert this."
                    else -> "By the strict KP government rule, ${hits.joinToString(", ") { it.name(false) }} link directly to your 10th/6th CSL chain and signify 6, 10, 11 — a strong government indication. Competitive exams and government applications deserve focused effort."
                }
                specialPlainTa = when (hits.size) {
                    0 -> "கண்டிப்பான KP அரசு விதியின்படி, அதிகாரக் கிரகங்கள் உங்கள் 10ஆம்/6ஆம் பாவ உபநாதன் சங்கிலியுடன் 6-10-11 குறிப்புடன் நேரடியாக இணையவில்லை — அரசு வேலை அறிகுறி தற்போது பலவீனம். தனியார் அல்லது தொழில் பாதை சிறப்பாகப் பொருந்தலாம்; முழுத் தயாரிப்புடன் போட்டித் தேர்வுகளையும் முயற்சிக்கலாம்."
                    1 -> "கண்டிப்பான KP அரசு விதியின்படி, ஒரு அதிகாரக் கிரகம் (${hits[0].name(true)}) உங்கள் 10ஆம்/6ஆம் பாவ உபநாதன் சங்கிலியுடன் இணைந்து 6, 10, 11 ஆகியவற்றைக் குறிக்கிறது — மிதமான அரசு அறிகுறி. நிலையான தேர்வுத் தயாரிப்பு இதை வெற்றியாக மாற்றும்."
                    else -> "கண்டிப்பான KP அரசு விதியின்படி, ${hits.joinToString(", ") { it.name(true) }} உங்கள் 10ஆம்/6ஆம் பாவ உபநாதன் சங்கிலியுடன் நேரடியாக இணைந்து 6, 10, 11 ஆகியவற்றைக் குறிக்கின்றன — வலுவான அரசு அறிகுறி. போட்டித் தேர்வுகளிலும் அரசு விண்ணப்பங்களிலும் கவனமான முயற்சி தகும்."
                }
                specialLevel = when (hits.size) {
                    0 -> 2
                    1 -> 1
                    else -> 0
                }
            }
            "jobVsBusiness" -> {
                val job = weighted(all, csl, setOf(6)) + weighted(all, ssl, setOf(6)) + weighted(all, starLord, setOf(6))
                val biz = weighted(all, csl, setOf(7)) + weighted(all, ssl, setOf(7)) + weighted(all, starLord, setOf(7))
                when {
                    job > biz -> {
                        choiceKind = "job"
                        specialEn.append("6th-house weight (employment) ${job} exceeds 7th-house weight (business) ${biz} — salaried job is indicated over business. ")
                        specialTa.append("6ஆம் பாவ எடை (வேலை) $job, 7ஆம் பாவ எடையை (தொழில்) $biz விட அதிகம் — தொழிலை விடச் சம்பள வேலைக்கு அறிகுறி வலுவானது. ")
                    }
                    biz > job -> {
                        choiceKind = "business"
                        specialEn.append("7th-house weight (business) ${biz} exceeds 6th-house weight (employment) ${job} — business is indicated over a salaried job. ")
                        specialTa.append("7ஆம் பாவ எடை (தொழில்) $biz, 6ஆம் பாவ எடையை (வேலை) $job விட அதிகம் — வேலையை விடத் தொழிலுக்கு அறிகுறி வலுவானது. ")
                    }
                    else -> {
                        choiceKind = "balanced"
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
                // Top-card concrete fields + work style (owner 0.8.4):
                // 10th CSL, its Star Lord, Sub-Sub Lord, then occupants
                // of the 10th, 6th and 2nd houses.
                val occupants = LinkedHashSet<Graha>()
                for (h in listOf(10, 6, 2)) {
                    for (g in Names.GRAHAS_9) {
                        if (planetHouses[g] == h) occupants += g
                    }
                }
                val best = KpBrainNarrator.bestCareerFields(
                    listOf(csl, starLord, ssl) + occupants.toList()
                )
                specialVerdictEn = "Best Fields Identified"
                specialVerdictTa = "சிறந்த துறைகள் கண்டறியப்பட்டன"
                specialPlainEn = "The strongest career fields for this chart are: ${best.fieldsEn.joinToString(", ")}. Best work style: ${best.styleEn}."
                specialPlainTa = "இந்த ஜாதகத்திற்கு மிகவும் சாதகமான துறைகள்: ${best.fieldsTa.joinToString(", ")}. சிறந்த பணிமுறை: ${best.styleTa}."
                specialLevel = if (best.fieldsEn.size >= 4) 0 else 1
            }
            "current" -> {
                if (chainNow.size == 4) {
                    fun fmt(p: Vimshottari.Period, tamil: Boolean): String =
                        p.end.atZone(zone).toLocalDate()
                            .format(
                                DateTimeFormatter.ofPattern(
                                    "dd-MMM-yyyy",
                                    if (tamil) Locale("ta") else Locale.ENGLISH
                                )
                            )
                    fun fmtRange(p: Vimshottari.Period, tamil: Boolean): String {
                        val f = DateTimeFormatter.ofPattern(
                            "dd-MMM-yyyy", if (tamil) Locale("ta") else Locale.ENGLISH
                        )
                        return "${p.start.atZone(zone).toLocalDate().format(f)} → ${p.end.atZone(zone).toLocalDate().format(f)}"
                    }
                    specialEn.append(
                        "Running now: Dasha ${chainNow[0].lord.name(false)} (${fmtRange(chainNow[0], false)}) → " +
                            "Bhukti ${chainNow[1].lord.name(false)} (${fmtRange(chainNow[1], false)}) → " +
                            "Antara ${chainNow[2].lord.name(false)} (${fmtRange(chainNow[2], false)}) → " +
                            "Sookshma ${chainNow[3].lord.name(false)} (${fmtRange(chainNow[3], false)}). "
                    )
                    specialTa.append(
                        "தற்போது ஓடுவது: தசா ${chainNow[0].lord.name(true)} (${fmtRange(chainNow[0], true)}) → " +
                            "புக்தி ${chainNow[1].lord.name(true)} (${fmtRange(chainNow[1], true)}) → " +
                            "அந்தரம் ${chainNow[2].lord.name(true)} (${fmtRange(chainNow[2], true)}) → " +
                            "சூட்சுமம் ${chainNow[3].lord.name(true)} (${fmtRange(chainNow[3], true)}). "
                    )
                    // Top-card verdict + activated areas (owner 0.8.4).
                    specialVerdictEn = "Running: ${chainNow[0].lord.name(false)}–${chainNow[1].lord.name(false)}–${chainNow[2].lord.name(false)}"
                    specialVerdictTa = "தற்போது ஓடுவது: ${chainNow[0].lord.name(true)}–${chainNow[1].lord.name(true)}–${chainNow[2].lord.name(true)}"
                    val areasEn = KpBrainNarrator.activatedAreas(all, chainNow[0].lord, chainNow[1].lord, false)
                    val areasTa = KpBrainNarrator.activatedAreas(all, chainNow[0].lord, chainNow[1].lord, true)
                    specialPlainEn = "Activated strongly now: ${areasEn.joinToString(", ")}. The running Dasha–Bhukti lords activate these life areas in this period — plans aligned with them move smoothly."
                    specialPlainTa = "தற்போது வலுவாகத் தூண்டப்படுவது: ${areasTa.joinToString(", ")}. ஓடும் தசா–புக்தி நாதர்கள் இந்தக் காலத்தில் இந்த வாழ்க்கைத் துறைகளைச் செயல்படுத்துகின்றனர் — இவற்றுடன் இணைந்த திட்டங்கள் சுமூகமாக நகரும்." 
                }
            }
            "transit" -> {
                // Live TODAY analysis (owner 0.8.4): Chandrashtamam +
                // Tara alert, Saturn phase, Jupiter, Rahu/Ketu axis
                // and next transit shifts — no far-future dates.
                val tt = KpBrainNarrator.transitToday(chart, todayInstant, siderealLonAt)
                transitTodayData = tt
                if (tt == null) {
                    specialEn.append("Current Moon transit unavailable (ephemeris provider not supplied) — Chandrashtamam cannot be confirmed without it. ")
                    specialTa.append("தற்போதைய சந்திரக் கோச்சாரம் கிடைக்கவில்லை (எஃபெமரிஸ் இல்லை) — சந்திராஷ்டமத்தை உறுதிப்படுத்த முடியாது. ")
                } else {
                    val transitSign = Nakshatra.signIndexOf(
                        siderealLonAt(Graha.MOON, todayInstant) ?: 0.0
                    )
                    if (tt.chandrashtamam) {
                        promise = BrainPromise.WEAK
                        specialEn.append("Chandrashtamam is running NOW (transit Moon in ${Names.sign(transitSign, false)}, 8th sign from natal Moon) — keep a low profile and avoid major commitments. ")
                        specialTa.append("தற்போது சந்திராஷ்டமம் நடக்கிறது (கோச்சாரச் சந்திரன்: ${Names.sign(transitSign, true)}, நேட்டல் சந்திரனில் இருந்து 8ஆம் இடம்) — பெரிய முடிவுகளைத் தவிர்க்கவும். ")
                    } else {
                        specialEn.append("No Chandrashtamam today (transit Moon in ${Names.sign(transitSign, false)}). ")
                        specialTa.append("இன்று சந்திராஷ்டமம் இல்லை (கோச்சாரச் சந்திரன்: ${Names.sign(transitSign, true)}). ")
                    }
                    if (tt.badTara != null) {
                        specialEn.append("Today's Tara is ${tt.badTara.en} — traditionally unfavorable for important beginnings. ")
                        specialTa.append("இன்றைய தாரம் ${tt.badTara.ta} — முக்கியத் தொடக்கங்களுக்குப் பாரம்பரியமாகச் சாதகமற்றது. ")
                        if (!tt.chandrashtamam && promise == BrainPromise.STRONG) {
                            promise = BrainPromise.MIXED
                        }
                    }
                    specialEn.append(tt.linesEn.joinToString(" ") + " ")
                    specialTa.append(tt.linesTa.joinToString(" ") + " ")
                    specialPlainEn = tt.moonEn
                    specialPlainTa = tt.moonTa
                    when {
                        tt.chandrashtamam && tt.badTara != null -> {
                            specialVerdictEn = "Chandrashtamam Today (${tt.badTara.en} Tara) — Avoid Major Decisions"
                            specialVerdictTa = "இன்று சந்திராஷ்டமம் (${tt.badTara.ta} தாரம்) — முக்கிய முடிவுகளைத் தவிர்க்கவும்"
                            specialLevel = 2
                        }
                        tt.chandrashtamam -> {
                            specialVerdictEn = "Chandrashtamam Today — Avoid Major Decisions"
                            specialVerdictTa = "இன்று சந்திராஷ்டமம் — முக்கிய முடிவுகளைத் தவிர்க்கவும்"
                            specialLevel = 2
                        }
                        tt.badTara != null -> {
                            specialVerdictEn = "${tt.badTara.en} Tara Today — Be Careful with Major Decisions"
                            specialVerdictTa = "இன்று ${tt.badTara.ta} தாரம் — முக்கிய முடிவுகளில் கவனம் தேவை"
                            specialLevel = 1
                        }
                        tt.level == 1 -> {
                            specialVerdictEn = "Mixed Transit Today"
                            specialVerdictTa = "இன்று கலவையான கோச்சாரம்"
                            specialLevel = 1
                        }
                        else -> {
                            specialVerdictEn = "Transit Supportive Today"
                            specialVerdictTa = "இன்று கோச்சாரம் சாதகம்"
                            specialLevel = 0
                        }
                    }
                }
            }
            "second" -> {
                // Strict KP second-marriage rule (owner 0.8.4).
                val levels7 = RulingPlanets.levelsOf(chart.cuspsSidereal[6])
                val hs7 = all.firstOrNull { it.house == 7 }
                    ?: KpSignificatorEngine.HouseSignificators(7, emptyList(), emptyList(), emptyList(), emptyList(), levels7.subLord)
                val check = KpBrainNarrator.secondMarriageCheck(
                    hs7,
                    listOf(levels7.subLord, levels7.starLord, levels7.subSubLord),
                    Nakshatra.signIndexOf(chart.cuspsSidereal[6]),
                    all
                )
                specialEn.append(check.detailEn + " ")
                specialTa.append(check.detailTa + " ")
                if (check.indicated) {
                    specialVerdictEn = "Second Marriage Indicated"
                    specialVerdictTa = "இரண்டாம் திருமண அறிகுறி உள்ளது"
                    specialPlainEn = "The strict KP rule is met: the 7th CSL strongly signifies separation houses and a remarriage promise also exists, so a second marriage is indicated. This is an indication, not a certainty — proper matching and guidance help greatly."
                    specialPlainTa = "கண்டிப்பான KP விதி நிறைவேறியுள்ளது: 7ஆம் பாவ உபநாதன் பிரிவு பாவங்களை வலுவாகக் குறித்து மறுமண வாக்குறுதியும் உள்ளது — எனவே இரண்டாம் திருமண அறிகுறி உள்ளது. இது அறிகுறி மட்டுமே, உறுதி அல்ல — சரியான பொருத்தமும் வழிகாட்டுதலும் பெரிதும் உதவும்."
                    specialLevel = 1
                } else {
                    specialVerdictEn = "No — First Marriage Stability Indicated"
                    specialVerdictTa = "இல்லை — முதல் திருமணமே நிலைக்கும்"
                    specialPlainEn = "By the strict KP rule, the 7th CSL does not strongly signify separation, so a second marriage is NOT indicated. The chart favours stability of the first marriage itself."
                    specialPlainTa = "கண்டிப்பான KP விதியின்படி, 7ஆம் பாவ உபநாதன் பிரிவை வலுவாகக் குறிக்கவில்லை — எனவே இரண்டாம் திருமணம் குறிக்கப்படவில்லை. முதல் திருமணத்தின் நிலைத்தன்மையே ஜாதகம் ஆதரிக்கிறது."
                    specialLevel = 0
                }
            }
            "next12" -> {
                // Segmented next-12-months forecast (owner 0.8.4).
                val segments = KpBrainNarrator.forecastSegments(chart, settings, today)
                forecastEnList = KpBrainNarrator.forecastLines(segments, false)
                forecastTaList = KpBrainNarrator.forecastLines(segments, true)
                specialEn.append("The next 12 months split into ${segments.size} real sub-periods (shown on the answer card), each following the running Dasha–Bhukti–Antara themes. ")
                specialTa.append("அடுத்த 12 மாதங்கள் ${segments.size} உண்மையான துணைக் காலங்களாகப் பிரிக்கப்பட்டுள்ளன (பதில் அட்டையில் காட்டப்பட்டுள்ளன), ஒவ்வொன்றும் ஓடும் தசா–புக்தி–அந்தரத் தன்மையைப் பின்பற்றுகிறது. ")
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

        // ---- Clear-answer framing (owner 0.8.1) ---------------------
        val isSurgery = question.id == "surgery_windows"
        var clearLevel: Int
        var clearVerdictEn: String
        var clearVerdictTa: String
        var plainEn: String
        var plainTa: String
        if (question.isRiskQuestion) {
            // Calibrated safety % (owner 0.8.4): >=75% Green,
            // 45-74% Amber, <45% Red (fixes 55% showing Green).
            val safetyPct = KpBrainNarrator.riskSafetyPct(
                promise, favW, denW, transitSupport, isSurgery
            )
            confidence = safetyPct
            // Pill + plain text come from one shared framing helper so the
            // 5-Gate fusion below can re-word them consistently (0.8.16).
            val framing = KpBrainNarrator.riskFramingForPct(safetyPct)
            clearLevel = framing.level
            clearVerdictEn = framing.verdictEn
            clearVerdictTa = framing.verdictTa
            plainEn = framing.plainEn
            plainTa = framing.plainTa
        } else {
            clearLevel = when (promise) {
                BrainPromise.STRONG -> 0
                BrainPromise.MODERATE, BrainPromise.MIXED -> 1
                BrainPromise.WEAK -> 2
            }
            clearVerdictEn = when (promise) {
                BrainPromise.STRONG -> "Yes — Strong Promise"
                BrainPromise.MODERATE -> "Yes — Promise with Delay"
                BrainPromise.MIXED -> "Partial / Mixed Indication"
                BrainPromise.WEAK -> "Not Indicated at Present"
            }
            clearVerdictTa = when (promise) {
                BrainPromise.STRONG -> "ஆம் — வலுவான யோகம்"
                BrainPromise.MODERATE -> "ஆம் — தாமதத்துடன் வாக்குறுதி"
                BrainPromise.MIXED -> "பகுதி / கலவையான அறிகுறி"
                BrainPromise.WEAK -> "தற்போது அறிகுறி இல்லை"
            }
            plainEn = when (promise) {
                BrainPromise.STRONG -> "Yes. The basic promise for this is present in your chart, and overall it is a favorable indication. The best periods below are the most supportive times for this matter."
                BrainPromise.MODERATE -> "Yes, but the indication is moderate — it may take some extra time or effort. The best periods below are the most supportive times."
                BrainPromise.MIXED -> "The picture for this is mixed — some supportive signs and some delays. Results may come in stages; the periods below are relatively better."
                BrainPromise.WEAK -> "At present, the chart does not show a strong indication for this. The periods below are only relatively better windows, if at all."
            }
            plainTa = when (promise) {
                BrainPromise.STRONG -> "ஆம். இதற்கான அடிப்படை வாக்குறுதி உங்கள் ஜாதகத்தில் உள்ளது — மொத்தத்தில் சாதகமான அறிகுறி. கீழே உள்ள சிறந்த காலங்கள் இந்த விஷயத்திற்கு மிகவும் ஆதரவான நேரங்கள்."
                BrainPromise.MODERATE -> "ஆம், ஆனால் அறிகுறி மிதமானது — சிறிது கூடுதல் நேரமோ முயற்சியோ தேவைப்படலாம். கீழே உள்ள காலங்கள் மிகவும் ஆதரவானவை."
                BrainPromise.MIXED -> "இதில் நிலை கலவையானது — சில ஆதரவான அறிகுறிகளும் சில தாமதங்களும் உள்ளன. பலன்கள் படிப்படியாக வரலாம்; கீழே உள்ள காலங்கள் ஒப்பீட்டளவில் சிறந்தவை."
                BrainPromise.WEAK -> "தற்போது இதற்கான வலுவான அறிகுறி உங்கள் ஜாதகத்தில் தெரியவில்லை. கீழே உள்ள காலங்கள் ஒப்பீட்டளவில் சிறந்த சாளரங்கள் மட்டுமே."
            }
        }
        // Direct A-vs-B verdicts replace the generic promise pill and
        // plain summary on choice questions (owner 0.8.2).
        if (choiceKind != null) {
            clearVerdictEn = when (choiceKind) {
                "job" -> "Job Favored"
                "business" -> "Business Favored"
                "balanced" -> "Both Job & Business Balanced"
                "love" -> "Love Marriage Favored"
                "arranged" -> "Arranged Marriage Favored"
                else -> "Love-cum-Arranged"
            }
            clearVerdictTa = when (choiceKind) {
                "job" -> "வேலை சிறந்தது"
                "business" -> "தொழில் சிறந்தது"
                "balanced" -> "வேலை & தொழில் இரண்டும் சமம்"
                "love" -> "காதல் திருமண யோகம்"
                "arranged" -> "ஏற்பாட்டுத் திருமண யோகம்"
                else -> "காதல்-ஏற்பாடு கலப்பு"
            }
            plainEn = when (choiceKind) {
                "job" -> "Job indications are stronger than business indications in your chart. A salaried job looks more supportive now; business can still be considered carefully."
                "business" -> "Business indications are stronger than job indications in your chart. Independent work or business looks more supportive now; a job can still be considered carefully."
                "balanced" -> "Job and business indications are equally balanced in your chart. Either path can work with steady effort and right timing."
                "love" -> "Love-marriage indications are stronger in your chart. A marriage that begins as love looks more supported."
                "arranged" -> "Arranged-marriage indications are stronger in your chart. A family-arranged marriage looks more supported."
                else -> "Both love and arranged indications are balanced — the marriage may involve both love and family arrangement."
            }
            plainTa = when (choiceKind) {
                "job" -> "ஜாதகத்தில் வேலை அறிகுறிகள் தொழில் அறிகுறிகளை விட வலுவாக உள்ளன. தற்போது சம்பள வேலை மிகவும் ஆதரவாகத் தெரிகிறது; தொழிலையும் கவனமாகப் பரிசீலிக்கலாம்."
                "business" -> "ஜாதகத்தில் தொழில் அறிகுறிகள் வேலை அறிகுறிகளை விட வலுவாக உள்ளன. தற்போது சுயதொழில் மிகவும் ஆதரவாகத் தெரிகிறது; வேலையையும் கவனமாகப் பரிசீலிக்கலாம்."
                "balanced" -> "ஜாதகத்தில் வேலை மற்றும் தொழில் அறிகுறிகள் சமமாகச் சமநிலையில் உள்ளன. சரியான நேரம் மற்றும் நிலையான முயற்சியுடன் எந்தப் பாதையும் வெற்றி பெறலாம்."
                "love" -> "ஜாதகத்தில் காதல் திருமண அறிகுறிகள் வலுவாக உள்ளன. காதலாகத் தொடங்கும் திருமணம் மிகவும் ஆதரவாகத் தெரிகிறது."
                "arranged" -> "ஜாதகத்தில் ஏற்பாட்டுத் திருமண அறிகுறிகள் வலுவாக உள்ளன. குடும்பம் ஏற்பாடு செய்யும் திருமணம் மிகவும் ஆதரவாகத் தெரிகிறது."
                else -> "காதல் மற்றும் ஏற்பாடு இரண்டு அறிகுறிகளும் சமநிலையில் உள்ளன — திருமணத்தில் காதலும் குடும்ப ஏற்பாடும் கலந்திருக்கலாம்."
            }
        }
        // Specialist analyzers override the generic framing (0.8.4).
        if (specialVerdictEn != null) {
            clearVerdictEn = specialVerdictEn!!
            clearVerdictTa = specialVerdictTa!!
            if (specialPlainEn != null) plainEn = specialPlainEn!!
            if (specialPlainTa != null) plainTa = specialPlainTa!!
        }
        if (specialLevel != null) clearLevel = specialLevel!!
        // Age-aware life-stage framing (owner 0.8.4): natives over
        // 38 are not assumed unmarried/students/first-job seekers.
        if (choiceKind == null && specialPlainEn == null) {
            val age = KpBrainNarrator.ageYears(chart, today)
            KpBrainNarrator.ageFrameLine(question, age, false)?.let { plainEn = it }
            KpBrainNarrator.ageFrameLine(question, age, true)?.let { plainTa = it }
        }
        val plainExtraEn = when (question.id) {
            "accident_risk" -> " Pay extra attention while travelling and driving in those periods."
            "speculation" -> " Avoid hurried financial decisions in those periods."
            else -> ""
        }
        val plainExtraTa = when (question.id) {
            "accident_risk" -> " அக்காலங்களில் பயணத்திலும் வாகனம் ஓட்டுவதிலும் கூடுதல் கவனம் தேவை."
            "speculation" -> " அக்காலங்களில் அவசர நிதி முடிவுகளைத் தவிர்க்கவும்."
            else -> ""
        }

        // ---- Layer 3 windows ---------------------------------------
        // Risk questions scan CAUTION windows (6/8/12 activation);
        // surgery's favorable set already is the event houses.
        val scanFav: Set<Int>
        val scanDen: Set<Int>
        when {
            question.id == "surgery_windows" -> {
                scanFav = question.favHouses; scanDen = question.denHouses
            }
            question.id == "speculation" -> {
                scanFav = setOf(8, 12); scanDen = question.favHouses
            }
            question.isRiskQuestion -> {
                scanFav = question.denHouses; scanDen = question.favHouses
            }
            else -> {
                scanFav = question.favHouses; scanDen = question.denHouses
            }
        }
        // Smarter timing (owner 0.8.4): up to 2 near-term windows
        // within 24 months + up to 3 peak windows within 10 years.
        // The transit question shows today's status only (no far
        // dates); next12 keeps its 12-month near windows.
        fun overlapsWin(a: BrainWindow, b: BrainWindow): Boolean =
            !a.start.isAfter(b.end) && !b.start.isAfter(a.end)
        val windows = when (question.special) {
            "transit" -> emptyList()
            "next12" -> scanWindows(
                chart, settings, scanFav, scanDen,
                from = today, to = today.plusMonths(12), limit = 3
            ).map { it.copy(kind = "near") }
            else -> {
                val near = scanWindows(
                    chart, settings, scanFav, scanDen,
                    from = today, to = today.plusMonths(24), limit = 2
                ).map { it.copy(kind = "near") }
                val peak = scanWindows(
                    chart, settings, scanFav, scanDen,
                    from = today, to = today.plusYears(10), limit = 8
                ).filter { cand -> near.none { overlapsWin(cand, it) } }
                    .take(3)
                    .map { it.copy(kind = "peak") }
                (near + peak).sortedBy { it.start }
            }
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

        // ---- Dynamic narrator lines (owner 0.8.4) ------------------
        val narrEn = ArrayList<String>()
        val narrTa = ArrayList<String>()
        narrEn += KpBrainNarrator.rulingLine(question, csl, starLord, ssl, false)
        narrTa += KpBrainNarrator.rulingLine(question, csl, starLord, ssl, true)
        if (question.id != "current_dbas" && question.id != "transit_impact") {
            KpBrainNarrator.currentSupportLine(chainLords, all, question, false)?.let { narrEn += it }
            KpBrainNarrator.currentSupportLine(chainLords, all, question, true)?.let { narrTa += it }
        }
        when (question.special) {
            "current" -> {
                if (chainNow.size >= 2) {
                    val prioEn = KpBrainNarrator.priorityAvoidLines(all, chainNow[0].lord, chainNow[1].lord, false)
                    val prioTa = KpBrainNarrator.priorityAvoidLines(all, chainNow[0].lord, chainNow[1].lord, true)
                    narrEn += prioEn.first
                    narrTa += prioTa.first
                    narrEn += prioEn.second
                    narrTa += prioTa.second
                }
            }
            "transit" -> {
                transitTodayData?.let { tt ->
                    narrEn += tt.linesEn
                    narrTa += tt.linesTa
                }
            }
        }
        if (requestedYear != null) {
            KpBrainNarrator.yearLine(
                chart, settings, question, all, requestedYear, siderealLonAt, false
            )?.let { narrEn += it }
            KpBrainNarrator.yearLine(
                chart, settings, question, all, requestedYear, siderealLonAt, true
            )?.let { narrTa += it }
        }
        narrEn += KpBrainNarrator.guidanceLine(question, false)
        narrTa += KpBrainNarrator.guidanceLine(question, true)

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
            clearVerdictEn = clearVerdictEn,
            clearVerdictTa = clearVerdictTa,
            clearLevel = clearLevel,
            plainEn = plainEn + plainExtraEn,
            plainTa = plainTa + plainExtraTa,
            currentChain = chainLords,
            narratorEn = narrEn,
            narratorTa = narrTa,
            forecastEn = forecastEnList,
            forecastTa = forecastTaList
        )
    }
}
