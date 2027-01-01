package com.universalrp.cleansweep.data

import java.time.ZoneId
import java.util.Locale

/** Source-grounded selection. Quotas are ceilings, never a reason to invent or recycle news. */
object BalancedNewsPolicy {
    enum class Category(val quota: Int) { STATE(3), INDIA(1), WORLD(1), SCIENCE(1), CYBER(1), ENVIRONMENT(1), AI(1), WEATHER(1), SPORTS(1), GOVERNMENT(1), JOBS(1), ENTERTAINMENT(1), HUMOUR(1) }
    val DEFAULT_CATEGORIES = setOf(Category.STATE, Category.INDIA, Category.WORLD, Category.SCIENCE, Category.CYBER, Category.ENVIRONMENT)
    private val junk = Regex(
        "today.?s? headlines|top \\d+ news|headlines?\\s*\\d*\\s*(?:am|pm)|" +
            "தலைப்புச்? செய்திகள்|தலைப்புச்செய்திகள்|செய்தித் தொகுப்பு|" +
            "photo gallery|video gallery|watch live|live updates|live blog|" +
            "புகைப்படத் தொகுப்பு|வீடியோ தொகுப்பு|நேரலை|ராசிபலன்|ஜோதிடம்|" +
            "sponsored|partner content|deal of the day|buy now|amazon sale|flipkart sale|" +
            "சிறப்பு தள்ளுபடி|வாங்கிடுங்க|வாங்குங்கள்|நம்ப முடியாத|you won't believe|click here",
        RegexOption.IGNORE_CASE,
    )
    private val science = listOf("science", "scientist", "research", "discovery", "invention", "isro", "nasa", "space", "satellite", "astronomers", "scientific", "innovation", "discovered", "கண்டறி", "ஆராய்ச்சியாளர்", "அறிவியல்", "விஞ்ஞான", "ஆராய்ச்சி", "ஆய்வு", "கண்டுபிடி", "விண்வெளி", "இஸ்ரோ", "நாசா", "செயற்கைக்கோள்")
    private val cyber = listOf("phishing", "malware", "ransomware", "cyber", "security update", "security flaw", "privacy", "data breach", "sms scam", "தனியுரிமை", "தரவு கசிவு", "வங்கி மோசடி", "otp", "சைபர்", "இணைய மோசடி", "ஆன்லைன் மோசடி", "யுபிஐ", "யு.பி.ஐ", "டிஜிட்டல் கைது", "digital arrest", "upi", "sms", "android security", "mobile scam", "online scam", "phone scam", "தீம்பொருள்", "பாதுகாப்பு புதுப்பிப்பு", "குறுஞ்செய்தி", "இணைய பாதுகாப்பு")
    private val environment = listOf("climate", "biodiversity", "wildlife", "conservation", "pollution", "environment", "forest", "flood", "water", "habitat", "ecology", "வனம்", "காடு", "காடுகள்", "நீர்", "cyclone", "காலநிலை", "சுற்றுச்சூழல்", "பல்லுயிர்", "வனவிலங்கு", "மாசு", "நீர்நிலை", "வெள்ளம்", "புயல்", "மழை")
    // The STATE term list now lives below TN_DISTRICT_TERMS as
    // `private val state = stateUmbrella + TN_DISTRICT_TERMS`, so every district name counts as
    // a Tamil Nadu story instead of only the four cities this list used to carry.
    private val india = listOf("india", "delhi", "supreme court", "parliament", "rbi", "இந்திய", "டெல்லி", "உச்சநீதிமன்ற", "உச்ச நீதிமன்ற", "நாடாளுமன்ற", "ரிசர்வ் வங்கி")
    private val world = listOf("united nations", "united states", "ukraine", "russia", "china", "japan", "sri lanka", "pakistan", "europe", "gaza", "israel", "அமெரிக்க", "ஐநா", "ஐ.நா", "உக்ரைன்", "ரஷ்ய", "சீனா", "ஜப்பான்", "இலங்கை", "பாகிஸ்தான்", "ஐரோப்ப", "காசா", "இஸ்ரேல்")

    /** The umbrella terms, kept separate so the district list below stays exactly what its name says. */
    private val stateUmbrella = listOf("tamil nadu", "tamilnadu", "தமிழக", "தமிழ்நாடு", "தமிழ்நா")

    /**
     * v3.23 — all 38 Tamil Nadu districts, in the English spellings used by the state government
     * plus the common alternatives and the Tamil spellings a Tamil-language headline actually uses.
     *
     * Only five cities were listed before, so a genuine district-level story — a Virudhunagar
     * factory fire, a Mayiladuthurai flood, a Kallakurichi road accident — had no state marker at
     * all and was dropped as "uncertain" instead of filling the STATE quota. Alternatives matter
     * too: headlines say "Trichy", "Coimbatore" or "Kovai", "Tuticorin" or "Thoothukudi",
     * "Ooty" or "Nilgiris", and the older romanisations (Kanchipuram, Villupuram, Tanjore) are
     * still what several publishers print.
     */
    val TN_DISTRICT_TERMS = listOf(
        "ariyalur", "அரியலூர்",
        "chengalpattu", "செங்கல்பட்டு",
        "chennai", "சென்னை",
        "coimbatore", "kovai", "கோயம்புத்தூர்", "கோவை",
        "cuddalore", "கடலூர்",
        "dharmapuri", "தருமபுரி", "தர்மபுரி",
        "dindigul", "திண்டுக்கல்",
        "erode", "ஈரோடு",
        "kallakurichi", "kallakurini", "கள்ளக்குறிச்சி",
        "kancheepuram", "kanchipuram", "காஞ்சிபுரம்",
        "kanyakumari", "kanjkumari", "nagercoil", "nagarcoil", "கன்னியாகுமரி", "நாகர்கோவில்",
        "karur", "கரூர்",
        "krishnagiri", "கிருஷ்ணகிரி",
        "madurai", "மதுரை",
        "mayiladuthurai", "mayuram", "மயிலாடுதுறை",
        "nagapattinam", "நாகப்பட்டினம்",
        "namakkal", "நாமக்கல்",
        "nilgiris", "ooty", "நீலகிரி", "ஊட்டி",
        "perambalur", "பெரம்பலூர்",
        "pudukkottai", "புதுக்கோட்டை",
        "ramanathapuram", "rameswaram", "இராமநாதபுரம்",
        "ranipet", "இராணிப்பேட்டை", "ராணிப்பேட்டை",
        "salem", "சேலம்",
        "sivaganga", "சிவகங்கை",
        "tenkasi", "தென்காசி", "தேன்காசி",
        "thanjavur", "tanjore", "தஞ்சாவூர்", "தஞ்சை",
        "theni", "தேனி",
        "thoothukudi", "tuticorin", "தூத்துக்குடி",
        "tiruchirappalli", "tiruchirapalli", "trichy", "tiruchi", "திருச்சிராப்பள்ளி", "திருச்சி",
        "tirunelveli", "nellai", "திருநெல்வேலி", "நெல்லை",
        "tirupathur", "tirupattur", "திருப்பத்தூர்",
        "tiruppur", "திருப்பூர்",
        "tiruvallur", "திருவள்ளூர்",
        "tiruvannamalai", "thiruvannamalai", "tiruvannamalai", "திருவண்ணாமலை",
        "tiruvarur", "திருவாரூர்",
        "vellore", "வேலூர்",
        "viluppuram", "villupuram", "விழுப்புரம்",
        "virudhunagar", "விருதுநகர்",
    )

    /** English spelling of each of the 38 districts, for the completeness test. */
    val TN_DISTRICT_NAMES = listOf(
        "Ariyalur", "Chengalpattu", "Chennai", "Coimbatore", "Cuddalore", "Dharmapuri", "Dindigul",
        "Erode", "Kallakurichi", "Kancheepuram", "Kanyakumari", "Karur", "Krishnagiri", "Madurai",
        "Mayiladuthurai", "Nagapattinam", "Namakkal", "Nilgiris", "Perambalur", "Pudukkottai",
        "Ramanathapuram", "Ranipet", "Salem", "Sivaganga", "Tenkasi", "Thanjavur", "Theni",
        "Thoothukudi", "Tiruchirappalli", "Tirunelveli", "Tirupathur", "Tiruppur", "Tiruvallur",
        "Tiruvannamalai", "Tiruvarur", "Vellore", "Viluppuram", "Virudhunagar",
    )

    private val state = stateUmbrella + TN_DISTRICT_TERMS
    private fun has(text: String, terms: List<String>) = terms.any { term ->
        if (term.all { it.code < 128 }) Regex("(?<![a-z])" + Regex.escape(term) + "(?![a-z])").containsMatchIn(text)
        else text.contains(term)
    }

    private val trustedAggregatedPublishers = setOf(
        "bbc", "bbc tamil", "bbc news", "bbc news தமிழ்", "bbc - homepage", "the hindu", "hindu tamil thisai",
        "hindutamil.in", "இந்து தமிழ் திசை", "தினமணி", "dinamani", "தினத்தந்தி", "dailythanthi", "daily thanthi",
        "தினமலர்", "dinamalar", "news18 tamil", "news18", "news18 தமிழ்", "tamil news18", "tamil.oneindia.com",
        "oneindia tamil", "oneindia", "tamil oneindia", "புதிய தலைமுறை", "puthiyathalaimurai", "puthiya thalaimurai",
        "vikatan", "விகடன்", "ndtv", "ndtv.com", "indian express", "the indian express", "the new indian express",
        "hindustan times", "india today", "times of india", "the times of india", "gizbot tamil", "tamil gizbot",
        "pib", "press information bureau", "down to earth", "mongabay india", "science daily", "sciencedaily",
    )
    fun trustedAggregatedPublisher(source: String): Boolean = source.trim().lowercase(Locale.ROOT) in trustedAggregatedPublishers

    fun isJunk(title: String): Boolean = Regex("(?i)\\b(jokes?|humou?r|comedy)\\b|நகைச்சுவை").containsMatchIn(title) || junk.containsMatchIn(title) ||
        title.count { it == '|' } >= 2 || title.contains("…") || title.contains("...") ||
        title.trim().endsWith("?")

    /** Mixed feeds are never assigned WORLD/INDIA just because of their publisher. */
    fun category(item: NewsHeadline): Category? {
        val text = (item.title + " " + item.description).lowercase(Locale.ROOT)
        val feed = item.category.lowercase(Locale.ROOT)
        // A specialist feed is still checked for actual topic evidence; gadget ads aren't discoveries.
        if (has(text, cyber)) return Category.CYBER
        if (has(text, listOf("job notification", "recruitment", "vacancies", "வேலைவாய்ப்பு", "பணியிடங்கள்", "ஆட்சேர்ப்பு"))) return Category.JOBS
        if (has(text, listOf("government announcement", "gazette", "government order", "அரசாணை", "அரசு அறிவிப்பு"))) return Category.GOVERNMENT
        if (has(text, listOf("artificial intelligence", "machine learning", "செயற்கை நுண்ணறிவு"))) return Category.AI
        if (has(text, listOf("cricket", "football", "olympic", "sports", "கிரிக்கெட்", "விளையாட்டு", "கால்பந்து"))) return Category.SPORTS
        if (has(text, listOf("joke", "humour", "comedy", "நகைச்சுவை"))) return null
        if (has(text, listOf("cinema", "film release", "திரைப்படம்", "சினிமா"))) return Category.ENTERTAINMENT
        if (has(text, listOf("weather", "rain forecast", "meteorological", "வானிலை", "மழை முன்னறிவிப்பு"))) return Category.WEATHER
        if (has(text, environment)) return Category.ENVIRONMENT
        if (has(text, science)) return Category.SCIENCE
        if (feed in setOf("science", "cyber", "environment")) return null
        if (has(text, state) || feed in setOf("தமிழ்நாடு", "tamil nadu")) return Category.STATE
        if (has(text, india) || feed in setOf("இந்தியா", "india")) return Category.INDIA
        if (has(text, world) || feed in setOf("சர்வதேசம்", "world")) return Category.WORLD
        return null // uncertain is better than confidently mislabelled
    }

    /** Stable event-level approximation, including across publishers; no numeric facts are discarded. */
    fun sameEvent(a: String, b: String): Boolean {
        if (NewsPolicy.titleKey(a) == NewsPolicy.titleKey(b)) return true
        fun tokens(s: String) = s.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{M}\\p{N}]+"))
            .filter { it.length > 2 && it !in setOf("the", "and", "for", "with", "from", "after", "news", "today") }.toSet()
        val x = tokens(a); val y = tokens(b)
        if (minOf(x.size, y.size) < 4) return false
        // Different numbers can be a material update; do not merge those automatically.
        fun numbers(s: String) = Regex("\\d+").findAll(s).map { it.value }.toSet()
        if (numbers(a) != numbers(b)) return false
        return x.intersect(y).size.toDouble() / x.union(y).size.coerceAtLeast(1) >= 0.65
    }

    /** Rotate preferences inside specialist categories, not the mandatory geographic mix. */
    fun subtopicScore(item: NewsHeadline, rotation: Int): Int {
        val groups = when (category(item)) {
            Category.SCIENCE -> listOf(listOf("space", "isro", "nasa", "விண்வெளி", "இஸ்ரோ"), listOf("invention", "கண்டுபிடி"), listOf("research", "ஆய்வு", "ஆராய்ச்சி"))
            Category.CYBER -> listOf(listOf("sms", "phishing", "குறுஞ்செய்தி"), listOf("android", "malware", "ஆண்ட்ராய்டு", "தீம்பொருள்"), listOf("upi", "otp", "யுபிஐ", "ஓடிபி"), listOf("privacy", "தனியுரிமை"))
            Category.ENVIRONMENT -> listOf(listOf("water", "நீர்"), listOf("wildlife", "biodiversity", "பல்லுயிர்", "வனவிலங்கு"), listOf("climate", "காலநிலை"), listOf("pollution", "மாசு"))
            else -> return 0
        }
        return if (has(item.title.lowercase(Locale.ROOT), groups[Math.floorMod(rotation, groups.size)])) 1 else 0
    }

    fun reserveCategories(items: List<NewsHeadline>, limit: Int): List<NewsHeadline> {
        val categories=Category.values().toList()
        val perCategory=(limit/categories.size).coerceAtLeast(1).coerceAtMost(10)
        val reserved = categories.flatMap { c -> items.filter { category(it) == c }.take(perCategory) }
        return (reserved + items).distinctBy { it.key }.take(limit)
    }

    fun select(
        items: List<NewsHeadline>, announced: Set<String>, recentTitles: List<String>, tamil: Boolean,
        nowMs: Long, zone: ZoneId, rotation: Int, perCategoryMultiplier: Int = 1,
        enabled: Set<Category> = DEFAULT_CATEGORIES,
        homePlace: String = "",
    ): List<NewsHeadline> {
        require(perCategoryMultiplier in 1..3)
        val valid = items.map { it.copy(title = NewsSpeechSanitizer.cleanHeadline(it.title, it.source)) }
            .filter { NewsPolicy.isToday(it.publishedAtMs, nowMs, zone) &&
                NewsPolicy.canonicalLink(it.link) != null &&
                NewsSpeechSanitizer.isCompleteSpeakableHeadline(if (it.translated) it.spokenText else it.title, tamil) &&
                (!it.translated || tamil) &&
                it.key !in announced && recentTitles.none { old -> sameEvent(old, it.title) } }
        val picked = ArrayList<NewsHeadline>(8)
        val publishers = mutableMapOf<String, Int>()
        val active = enabled.ifEmpty { DEFAULT_CATEGORIES }
        val buckets = Category.values().filter { it in active }
        val orderedBuckets = if (active == DEFAULT_CATEGORIES) buckets else
            buckets.drop(Math.floorMod(rotation, buckets.size)) + buckets.take(Math.floorMod(rotation, buckets.size))
        for (bucket in orderedBuckets) {
            val candidates = valid.filter { category(it) == bucket }
            // v3.23: inside the STATE quota only, the user's saved Home Place wins the ordering —
            // a story about their own district is read first. Quotas stay ceilings and no story is
            // invented or promoted across categories, so a home match never takes a WORLD or SCIENCE
            // slot; it only decides which STATE stories occupy the three STATE slots and in what order.
            // Then rotation, then source diversity, then freshness within today's pool.
            val localFirst = bucket == Category.STATE && homePlace.isNotBlank()
            val ordered = candidates.sortedWith(
                compareByDescending<NewsHeadline> { localFirst && isHomePlaceStory(it, homePlace) }
                    .thenByDescending { subtopicScore(it, rotation) }
                    .thenBy { publishers[it.source] ?: 0 }
                    .thenByDescending { it.publishedAtMs })
            for (item in ordered) {
                if (picked.count { category(it) == bucket } >= (if (active == DEFAULT_CATEGORIES) bucket.quota else maxOf(1, 8 / active.size)) * perCategoryMultiplier) break
                if (picked.any { sameEvent(it.title, item.title) ||
                    (it.spokenText.isNotBlank() && item.spokenText.isNotBlank() && sameEvent(it.spokenText, item.spokenText)) || NewsPolicy.canonicalLink(it.link) == NewsPolicy.canonicalLink(item.link) }) continue
                picked.add(item)
                publishers[item.source] = (publishers[item.source] ?: 0) + 1
            }
        }
        return picked.take(8 * perCategoryMultiplier)
    }

    /** Words of a saved place that can identify a local headline. */
    private val placeNoise = setOf("taluk", "taluka", "tehsil", "district", "dist", "dt", "city", "town",
        "village", "pin", "code", "india", "தமிழ்நாடு", "தமிழக", "மாவட்டம்", "வட்டம்", "நகரம்", "கிராமம்",
        // "Tamil Nadu" arrives as two words once the place string is split, and a saved place of
        // `"Madurai, Tamil Nadu 625001"` must boost Madurai — not every story in the state, which is
        // what a `tamil` / `nadu` term would have matched.
        "tamil", "nadu", "tamilnadu", "bharat")

    /**
     * Locality words from the user's saved Home Place, e.g. `"Madurai, Tamil Nadu 625001"` →
     * `["madurai"]`. Numbers (PIN codes) are never used: a five-digit match inside a phone number
     * or a year is not evidence that a story is about the user's town.
     */
    fun homePlaceTerms(homePlace: String): List<String> = homePlace
        .lowercase(Locale.ROOT)
        .split(Regex("[^\\p{L}\\p{M}\\p{N}]+"))
        .filter { it.length >= 3 && it !in placeNoise && it.any(Char::isLetter) }
        .distinct().take(4)

    /** True when the story names the user's saved place. Empty place is never a match. */
    fun isHomePlaceStory(item: NewsHeadline, homePlace: String): Boolean =
        isHomePlaceStory(item, homePlaceTerms(homePlace))

    /** Same check against pre-computed terms, so a selection pass decodes the place once. */
    fun isHomePlaceStory(item: NewsHeadline, terms: List<String>): Boolean {
        if (terms.isEmpty()) return false
        return has((item.title + " " + item.description).lowercase(Locale.ROOT), terms)
    }

    /** AI can choose an exact source sentence, never supply arbitrary generated facts. */
    fun evidenceOptions(item: NewsHeadline, tamil: Boolean): List<String> {
        val options = listOf(item.title) + item.description.split(Regex("(?<=[.!?])\\s+"))
        val titleTokens = item.title.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{M}\\p{N}]+"))
            .filter { it.length > 3 }.toSet()
        return options.map { NewsSpeechSanitizer.cleanHeadline(it, item.source) }
            .filter { NewsSpeechSanitizer.isCompleteSpeakableHeadline(it, tamil) }
            .filter { candidate -> candidate == item.title || titleTokens.count { candidate.lowercase(Locale.ROOT).contains(it) } >= 2 }
            .distinct().take(4)
    }
}
