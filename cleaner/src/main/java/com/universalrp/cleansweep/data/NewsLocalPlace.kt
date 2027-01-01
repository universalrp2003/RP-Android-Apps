package com.universalrp.cleansweep.data

import java.net.URLEncoder
import java.util.Locale

/**
 * The saved weather place, turned into a news query.
 *
 * v3.23 review: a Tamil Nadu owner who saved a place wanted the news about *that place* before the
 * news about anyone else, and before this build the only thing their saved place ever bought them was
 * a reorder of whatever the statewide feeds happened to fetch. If those feeds carried nothing about
 * Madurai today, the bulletin had nothing about Madurai to say, and no amount of reordering fixes an
 * empty bucket. So this object maps the saved place to its district and builds one extra Google News
 * search feed for it, which [TamilInfoStripRepo] fetches through the same path as every other feed —
 * same six-hour backoff, same clean-headline filter, same deadline.
 *
 * Locality is worth exactly one request. The saved place is the owner's own text, and a district is a
 * short list of words, so this stays a lookup rather than a geocoder: no network call, no third-party
 * boundary service, nothing stored.
 */
object NewsLocalPlace {

    /** Google News returns nothing useful past a couple of days for a place this small. */
    const val FRESHNESS_DAYS = 2

    /**
     * Approximate district-seat coordinates, in the order of [BalancedNewsPolicy.TN_DISTRICT_NAMES].
     *
     * Deliberately coarse: the point is "which district is this phone in", not "which taluk". A saved
     * place anywhere inside a district is within roughly 100 km of its seat, so [NEAREST_LIMIT_KM]
     * below decides the match and the number of decimal places does not matter. The pins are the
     * district headquarters towns.
     */
    val TN_DISTRICT_CENTRES: Map<String, Pair<Double, Double>> = linkedMapOf(
        "Ariyalur" to (11.1411 to 79.0543),
        "Chengalpattu" to (12.6924 to 79.9790),
        "Chennai" to (13.0827 to 80.2707),
        "Coimbatore" to (11.0168 to 76.9558),
        "Cuddalore" to (11.7480 to 79.7613),
        "Dharmapuri" to (12.1270 to 78.1584),
        "Dindigul" to (10.3673 to 77.9820),
        "Erode" to (11.3410 to 77.7172),
        "Kallakurichi" to (11.7386 to 78.9613),
        "Kancheepuram" to (12.8371 to 79.7036),
        "Kanyakumari" to (8.2376 to 77.5776),
        "Karur" to (10.9571 to 78.3766),
        "Krishnagiri" to (12.2166 to 78.2130),
        "Madurai" to (9.9252 to 78.1198),
        "Mayiladuthurai" to (11.1696 to 79.6569),
        "Nagapattinam" to (10.7795 to 79.8392),
        "Namakkal" to (11.2214 to 78.1695),
        "Nilgiris" to (11.4064 to 76.6932),
        "Perambalur" to (11.2331 to 78.9551),
        "Pudukkottai" to (10.3820 to 78.8210),
        "Ramanathapuram" to (9.2876 to 78.8243),
        "Ranipet" to (12.9369 to 79.3255),
        "Salem" to (11.6643 to 78.1460),
        "Sivaganga" to (10.2667 to 78.4800),
        "Tenkasi" to (8.7020 to 77.3600),
        "Thanjavur" to (10.7871 to 79.1380),
        "Theni" to (10.0173 to 77.4836),
        "Thoothukudi" to (8.7642 to 78.1348),
        "Tiruchirappalli" to (10.7905 to 78.7047),
        "Tirunelveli" to (8.7139 to 77.7567),
        "Tirupathur" to (12.7670 to 78.8740),
        "Tiruppur" to (11.1085 to 77.3411),
        "Tiruvallur" to (13.1143 to 79.9983),
        "Tiruvannamalai" to (12.2256 to 79.0749),
        "Tiruvarur" to (10.7745 to 79.6372),
        "Vellore" to (12.9264 to 79.1300),
        "Viluppuram" to (11.9386 to 79.4923),
        "Virudhunagar" to (9.5960 to 77.9590),
    )

    /** Beyond this the saved place is not in Tamil Nadu, and a district query would be wrong. */
    const val NEAREST_LIMIT_KM = 130.0

    /**
     * Tamil spellings of the 38 districts, taken from [BalancedNewsPolicy.TN_DISTRICT_TERMS] rather
     * than a second table that could drift away from the first. The flat term list is grouped, one
     * group per district, in the same alphabetical order as [BalancedNewsPolicy.TN_DISTRICT_NAMES],
     * and the Tamil spelling is the first non-ASCII term of each group. [groupedDistrictTerms] is
     * pinned by a test, so if the term list is ever re-sorted the drift fails there instead of
     * silently losing the Tamil query.
     */
    val TN_DISTRICT_TAMIL: Map<String, String> = groupedDistrictTerms()
        .mapNotNull { (english, terms) -> terms.firstOrNull { term -> term.any { it.code > 127 } }?.let { english to it } }
        .toMap()

    /** The term list split into one group per district. Empty when the list no longer lines up. */
    internal fun groupedDistrictTerms(): Map<String, List<String>> {
        val names = BalancedNewsPolicy.TN_DISTRICT_NAMES
        val flat = BalancedNewsPolicy.TN_DISTRICT_TERMS
        val groups = LinkedHashMap<String, MutableList<String>>()
        var index = -1
        var previous = -1
        for (term in flat) {
            // A group starts at the district's own English spelling, in table order.
            val next = index + 1
            val starts = next < names.size && term == names[next].lowercase(Locale.ROOT) && next > previous
            if (starts) {
                index = next
                previous = next
                groups[names[next]] = ArrayList()
            }
            if (index >= 0) groups.getValue(names[index]).add(term)
        }
        return if (groups.size == names.size) groups else emptyMap()
    }

    /**
     * Which Tamil Nadu district a saved place is in, or null when nothing here says Tamil Nadu.
     *
     * Coordinates first. The saved place came out of a geocoder, so its latitude and longitude are a
     * better answer than the label the owner typed or accepted — "Chennai" as a saved name on a
     * house whose coordinates are in Tiruvallur is a label, not a location. The name and the details
     * line are the fallback, which is what a place saved without usable coordinates has to offer.
     */
    fun districtFor(
        name: String,
        details: String = "",
        latitude: Double? = null,
        longitude: Double? = null,
    ): String? {
        nearestDistrict(latitude, longitude)?.let { return it }
        return namedDistrict("$name $details")
    }

    /** Nearest district seat, and only inside [NEAREST_LIMIT_KM]. */
    fun nearestDistrict(latitude: Double?, longitude: Double?): String? {
        val lat = latitude?.takeIf { it.isFinite() && it in -90.0..90.0 } ?: return null
        val lon = longitude?.takeIf { it.isFinite() && it in -180.0..180.0 } ?: return null
        var best: String? = null
        var bestKm = Double.MAX_VALUE
        TN_DISTRICT_CENTRES.forEach { (district, centre) ->
            val km = greatCircleKm(lat, lon, centre.first, centre.second)
            if (km < bestKm) {
                bestKm = km
                best = district
            }
        }
        return best.takeIf { bestKm <= NEAREST_LIMIT_KM }
    }

    /**
     * A district named in free text, in either script, including the alternate spellings the term
     * list already carries ("kovai", "tuticorin", "trichy", "நெல்லை"). Word-boundary matching for the
     * ASCII names so "Erode" cannot be found inside an unrelated word.
     */
    fun namedDistrict(text: String): String? {
        val haystack = text.lowercase(Locale.ROOT)
        if (haystack.isBlank()) return null
        groupedDistrictTerms().forEach { (district, terms) ->
            if (terms.any { term -> matches(haystack, term) }) return district
        }
        return null
    }

    private fun matches(haystack: String, term: String): Boolean =
        if (term.all { it.code < 128 }) {
            Regex("(?<![a-z])" + Regex.escape(term.lowercase(Locale.ROOT)) + "(?![a-z])").containsMatchIn(haystack)
        } else {
            haystack.contains(term.lowercase(Locale.ROOT))
        }

    /**
     * The search query for a saved place: the place and its district, in the language the bulletin is
     * read in. A place whose name *is* the district ("Madurai", "மதுரை") is not repeated.
     */
    fun searchQuery(place: String, district: String?, tamil: Boolean): String {
        val cleanPlace = place.trim().replace(Regex("\\s+"), " ")
        val cleanDistrict = district?.trim().orEmpty()
        val spokenDistrict = if (cleanDistrict.isEmpty()) "" else
            if (tamil) TN_DISTRICT_TAMIL[cleanDistrict] ?: cleanDistrict else cleanDistrict
        val parts = listOf(cleanPlace, spokenDistrict).filter { it.isNotBlank() }.distinctBy { it.lowercase(Locale.ROOT) }
        return parts.joinToString(" ").trim()
    }

    /** Convenience: the whole saved place in one call, empty string when there is nothing local. */
    fun queryFor(name: String, details: String, latitude: Double?, longitude: Double?, tamil: Boolean): String =
        searchQuery(name, districtFor(name, details, latitude, longitude), tamil)

    /**
     * The feed itself, as the `[category, publisher, url]` triple [TamilInfoStripRepo] consumes.
     * Null when there is no query to fetch, so the caller can simply not add a feed.
     *
     * `hl/gl/ceid` follow the bulletin language, not the app language: a Tamil read must search the
     * Tamil index or it fills the local bucket with English reports about the owner's street.
     */
    fun feed(query: String, tamil: Boolean): Triple<String, String, String>? {
        if (query.isBlank()) return null
        val locale = if (tamil) "ta" else "en-IN"
        val ceid = if (tamil) "IN:ta" else "IN:en"
        val search = "$query when:${FRESHNESS_DAYS}d"
        return Triple(
            // The category is Tamil Nadu's own label, not a new "local" one: BalancedNewsPolicy
            // classifies a feed by that string, and these stories have to land in the STATE quota,
            // which is the one that prioritises the saved place. A label of its own would have made
            // the most local stories in the pool the least likely to be heard.
            if (tamil) "தமிழ்நாடு" else "Tamil Nadu",
            // "Google News" first, always. NewsPolicy treats any publisher beginning with that name as
            // an aggregator and demands that the underlying `<source>` publisher is one it knows; the
            // local search has to be checked the same way the statewide Google News feeds are.
            "Google News " + (if (tamil) "உள்ளூர்" else "Local"),
            "https://news.google.com/rss/search?q=" + encode(search) + "&hl=$locale&gl=IN&ceid=$ceid",
        )
    }

    /**
     * Percent-encoding for the query. `android.net.Uri.encode` is what the runtime feeds use, but it
     * is a no-op in a JVM unit test, and the exact query string of the local feed — the district in
     * the right script, the space as %20, the `when:2d` window — is the part worth pinning.
     */
    internal fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20").replace("*", "%2A")

    /**
     * The feed for a saved place, or nothing at all when the place is not in Tamil Nadu.
     *
     * A district is required, not optional, because the feed is filed under Tamil Nadu's own category
     * label: a search for a place this table does not know would fill the STATE quota with stories from
     * some other state and call them local. A saved place whose district cannot be worked out simply
     * keeps ordering the statewide feeds through [queryFor], which is what it did before, and asks
     * Google News for nothing extra.
     */
    fun feedsFor(name: String, details: String, latitude: Double?, longitude: Double?, tamil: Boolean):
        List<Triple<String, String, String>> {
        val district = districtFor(name, details, latitude, longitude) ?: return emptyList()
        return listOfNotNull(feed(searchQuery(name, district, tamil), tamil))
    }

    private fun greatCircleKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val radius = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2)
        return radius * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
    }
}
