package com.universalrp.tamilnadufm.data

import org.json.JSONObject

/**
 * One playable station. [url] is the stream itself; everything else is for display
 * and filtering. Stations come from three places: the seed list shipped in the app,
 * the live open directory (search), or the user's own "add station" entry.
 */
data class RadioStation(
    val id: String,
    val name: String,
    val url: String,
    val favicon: String = "",
    val homepage: String = "",
    val tags: String = "",
    val country: String = "",
    val countryCode: String = "",
    val state: String = "",
    val language: String = "",
    val codec: String = "",
    val bitrate: Int = 0,
    val votes: Int = 0,
    val category: String = Category.TAMIL,
    val isCustom: Boolean = false,
    /** Directory entries carry a health check; curated ones are probed by CI. */
    val verified: Boolean = true,
    /** A provisional owner-reference label; not a verified identity or station alias. */
    val referenceName: String = "",
) {
    /** "128 kbps MP3" or "MP3" or "" — shown under the station name. */
    val qualityLabel: String
        get() = buildList {
            if (bitrate > 0) add("$bitrate kbps")
            if (codec.isNotBlank()) add(codec.uppercase())
        }.joinToString(" ")

    val place: String
        get() = when {
            state.isNotBlank() && country.isNotBlank() -> "$state, $country"
            country.isNotBlank() -> country
            else -> ""
        }

    /** What the row shows under the name: votes (when available), quality and place. */
    val subtitle: String
        get() = buildList {
            if (votes > 0) add("$votes votes")
            if (qualityLabel.isNotBlank()) add(qualityLabel)
            if (place.isNotBlank()) add(place)
        }.joinToString(" • ")

    val monogram: String
        get() = name.trim().split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "FM" }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("url", url)
        put("favicon", favicon)
        put("homepage", homepage)
        put("tags", tags)
        put("country", country)
        put("countryCode", countryCode)
        put("state", state)
        put("language", language)
        put("codec", codec)
        put("bitrate", bitrate)
        put("votes", votes)
        put("category", category)
        put("isCustom", isCustom)
        put("verified", verified)
        put("referenceName", referenceName)
    }

    companion object {
        fun fromJson(json: JSONObject, custom: Boolean = false): RadioStation = RadioStation(
            id = json.optString("id").ifBlank { json.optString("url") },
            name = json.optString("name", "Unknown station"),
            url = json.optString("url_resolved").ifBlank { json.optString("url") },
            favicon = json.optString("favicon"),
            homepage = json.optString("homepage"),
            tags = json.optString("tags"),
            country = json.optString("country"),
            countryCode = json.optString("countryCode", json.optString("countrycode")),
            state = json.optString("state"),
            language = json.optString("language"),
            codec = json.optString("codec"),
            bitrate = json.optInt("bitrate", 0),
            votes = json.optInt("votes", 0),
            category = json.optString("category", Category.TAMIL),
            isCustom = custom || json.optBoolean("isCustom", false),
            referenceName = json.optString("referenceName"),
            verified = json.optBoolean("verified", true) && !RadioStreamPolicy.heldForReview(json.optString("url_resolved").ifBlank { json.optString("url") }),
        )
    }
}

/** Station groups the app shows as chips. */
object Category {
    const val TAMIL = "tamil"
    const val TAMIL_ILAYARAJA = "tamil_ilayaraja"
    const val TAMIL_MSV = "tamil_msv"
    const val TAMIL_AR_RAHMAN = "tamil_ar_rahman"
    const val TAMIL_80S_90S = "tamil_80s_90s"
    const val TAMIL_DEVOTIONAL = "tamil_devotional"
    const val TAMIL_NEWS = "tamil_news"
    const val TOWNS = "towns"
    const val ALL = "all"
    const val FAVOURITES = "favourites"
    const val RECENT = "recent"
    const val TAMIL_FM = "tamil_fm"
    const val WORLD_NEWS = "world_news"
    const val INDIA_NEWS = "india_news"
    const val ENGLISH = "english"
    /** A station without evidence for one of the more specific groups. */
    const val OTHER = "other"
    const val CUSTOM = "custom"

    /** UI-only filter: every news bucket at once. */
    const val ALL_NEWS = "all_news"
    const val LOCAL = "local"

    fun isIlayaraja(station: RadioStation): Boolean {
        val text = (station.name + " " + station.tags + " " + station.state).lowercase()
        return text.contains("ilayaraja") || text.contains("ilaiyaraaja") ||
            text.contains("raja hits") || text.contains("radio maestro")
    }

    fun isMsv(station: RadioStation): Boolean {
        val text = (station.name + " " + station.tags).lowercase()
        return text.contains("viswanathan") || text.contains("msv")
    }

    fun isArRahman(station: RadioStation): Boolean {
        val text = (station.name + " " + station.tags).lowercase()
        return text.contains("rahman") || text.contains("arr radio")
    }

    fun is80s90s(station: RadioStation): Boolean {
        // Foreign FM frequencies such as 92.9 are not evidence of Tamil oldies.
        if (station.category == OTHER && !station.language.contains("tamil", ignoreCase = true)) return false
        val text = (station.name + " " + station.tags).lowercase()
        return text.contains("80") || text.contains("90") || text.contains("classic") ||
            text.contains("old hits") || text.contains("gold") || text.contains("evergreen") ||
            text.contains("retro") || text.contains("tms") || text.contains("kannadasan") ||
            text.contains("mellisai")
    }

    fun isDevotional(station: RadioStation): Boolean {
        val text = (station.name + " " + station.tags).lowercase()
        return station.category == TAMIL_DEVOTIONAL || text.contains("bakthi") ||
            text.contains("devotional") || text.contains("jesus") || text.contains("shaiva") ||
            text.contains("hindu") || text.contains("amuthu-bakthi") || text.contains("alaikal")
    }

    /** Town / city names used by the [TOWNS] filter and by search suggestions. */
    val TOWN_WORDS = listOf(
        "kovai", "coimbatore", "madurai", "trichy", "tiruchirappalli", "salem", "erode",
        "vellore", "dharmapuri", "puducherry", "pondicherry", "pondy", "ooty",
        "udhagamandalam", "kodaikanal", "nagercoil", "kanyakumari", "tirunelveli",
        "tuticorin", "thoothukudi", "thanjavur", "dindigul", "karur", "pollachi",
        "tirupur", "tiruppur", "hosur", "cuddalore", "namakkal", "villupuram", "chennai",
        "chengalpattu", "kanchipuram", "ranipet", "ramanathapuram", "theni", "tenkasi",
        "virudhunagar", "krishnagiri", "ariyalur", "perambalur", "nagapattinam",
        "mayiladuthurai", "tiruvannamalai", "tiruvarur", "kallakurichi", "pudukkottai",
        "pudukottai", "sivaganga", "nilgiris", "palani", "tiruvallur", "tambaram",
    )

    /**
     * True when a station is a Tamil station that names a Tamil Nadu town or city, so
     * the towns chip shows local FM (AIR Madurai, Puducherry, Kodaikanal, Pollachi …)
     * instead of foreign stations that happen to share a name.
     */
    fun isTamilTown(station: RadioStation): Boolean {
        val tamil = station.language.lowercase().contains("tamil") ||
            station.category == TAMIL || station.category == TAMIL_FM ||
            station.category == TAMIL_NEWS || station.category == TAMIL_DEVOTIONAL
        if (!tamil) return false
        val text = listOf(station.name, station.tags, station.state, station.homepage)
            .joinToString(" ").lowercase()
        return TOWN_WORDS.any { text.contains(it) }
    }

    fun isNews(id: String): Boolean =
        id == TAMIL_NEWS || id == WORLD_NEWS || id == INDIA_NEWS

    fun label(id: String, tamil: Boolean = true): String = if (!tamil) when (id) {
        ALL -> "All stations"
        ALL_NEWS -> "All news"
        FAVOURITES -> "Favourites"
        CUSTOM -> "My stations"
        RECENT -> "Recent"
        TOWNS -> "Towns & FM"
        TAMIL -> "Tamil FM"
        TAMIL_ILAYARAJA -> "Ilaiyaraaja"
        TAMIL_MSV -> "M. S. Viswanathan"
        TAMIL_AR_RAHMAN -> "A. R. Rahman"
        TAMIL_80S_90S -> "80s & 90s hits"
        TAMIL_DEVOTIONAL -> "Devotional"
        TAMIL_NEWS -> "Tamil news"
        TAMIL_FM -> "World Tamil"
        WORLD_NEWS -> "World news"
        INDIA_NEWS -> "Indian news"
        ENGLISH -> "English"
        OTHER -> "Other stations"
        else -> id.replaceFirstChar { it.uppercase() }
    } else when (id) {
        ALL -> "அனைத்தும்"
        ALL_NEWS -> "செய்திகள்"
        FAVOURITES -> "விருப்பமானவை"
        CUSTOM -> "எனது வானொலி"
        RECENT -> "சமீபத்தியவை"
        TOWNS -> "நகரங்கள் & FM"
        TAMIL -> "தமிழ் FM"
        TAMIL_ILAYARAJA -> "இளையராஜா"
        TAMIL_MSV -> "எம்.எஸ். விஸ்வநாதன்"
        TAMIL_AR_RAHMAN -> "ஏ.ஆர். ரஹ்மான்"
        TAMIL_80S_90S -> "80's & 90's ஹிட்ஸ்"
        TAMIL_DEVOTIONAL -> "பக்தி பாடல்கள்"
        TAMIL_NEWS -> "தமிழ் செய்திகள்"
        TAMIL_FM -> "உலகத் தமிழ்"
        WORLD_NEWS -> "உலகச் செய்திகள்"
        INDIA_NEWS -> "இந்திய செய்திகள்"
        ENGLISH -> "ஆங்கிலம்"
        OTHER -> "பிற வானொலிகள்"
        else -> id.replaceFirstChar { it.uppercase() }
    }
}
