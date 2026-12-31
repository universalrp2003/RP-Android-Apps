package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.ChartResult

/**
 * Bhrigu Nandi Nadi (BNN) — Gate 4's Lagna-independent cross-check
 * (owner 0.8.15).
 *
 * BNN reads only **planet-to-planet** positions in the Rasi chart, so it
 * keeps working when the birth time (and therefore the Lagna) is doubtful.
 * Each significator Karaka is examined from its own sign:
 *
 *  * **directional trines (1-5-9)** — the classic support: another graha
 *    standing in the 1st, 5th or 9th sign from the Karaka confirms it;
 *  * **forward / backward support (2-12)** — the 2nd supports forward,
 *    the 12th supports backward (the BNN "carry" pair);
 *  * **opposite / activation (3-7-11)** — the 7th opposes (obstruction),
 *    the 3rd and 11th activate the matter without promising it.
 *
 * On top of the natal reading the two slow "active" transits are checked:
 * Jupiter (the 12-year cycle) and Saturn (the 30-year cycle) standing in a
 * 1-5-9 trine to a natal Karaka.
 */
object BnnEngine {

    /** A significator Karaka and its bilingual life-theme. */
    data class Karaka(val graha: Graha, val en: String, val ta: String)

    val KARAKAS: Map<Graha, Karaka> = linkedMapOf(
        Graha.JUPITER to Karaka(Graha.JUPITER, "Jeeva / growth", "ஜீவன் / வளர்ச்சி"),
        Graha.SATURN to Karaka(Graha.SATURN, "Karma / career", "கர்மா / தொழில்"),
        Graha.VENUS to Karaka(Graha.VENUS, "Marriage / wealth", "திருமணம் / செல்வம்"),
        Graha.MARS to Karaka(Graha.MARS, "Property / courage", "சொத்து / தைரியம்"),
        Graha.MERCURY to Karaka(Graha.MERCURY, "Education / business", "கல்வி / வணிகம்"),
        Graha.SUN to Karaka(Graha.SUN, "Health / authority", "ஆரோக்கியம் / அதிகாரம்"),
        Graha.MOON to Karaka(Graha.MOON, "Mind / mother", "மனம் / தாய்"),
        Graha.RAHU to Karaka(Graha.RAHU, "Foreign / unconventional", "வெளிநாடு / வழக்கத்திற்கு மாறான"),
        Graha.KETU to Karaka(Graha.KETU, "Research / spirituality", "ஆராய்ச்சி / ஆன்மீகம்")
    )

    /** BNN relation of a house counted from a Karaka. */
    enum class Relation(val en: String, val ta: String, val weight: Int) {
        TRINE("directional trine", "திரிகோண ஆதரவு", 2),
        SUPPORT("forward/backward support", "முன்/பின் ஆதரவு", 1),
        ACTIVATION("activation", "தூண்டுதல்", 1),
        OPPOSITION("opposition", "எதிர் நிலை", -1),
        OTHER("neutral", "நடுநிலை", 0)
    }

    data class BnnLink(
        val from: Graha,
        val to: Graha,
        val house: Int,
        val relation: Relation
    )

    /** 1-based house of [targetSign] counted from [originSign]. */
    fun houseFrom(originSign: Int, targetSign: Int): Int =
        ((targetSign - originSign) % 12 + 12) % 12 + 1

    fun relationOf(house: Int): Relation = when (house) {
        1, 5, 9 -> Relation.TRINE
        2, 12 -> Relation.SUPPORT
        3, 11 -> Relation.ACTIVATION
        7 -> Relation.OPPOSITION
        else -> Relation.OTHER
    }

    /** BNN Karaka for a Brain question id (keyword first, then category). */
    fun karakaFor(questionId: String, category: Int = -1): Graha {
        val id = questionId.lowercase()
        val byKeyword = listOf(
            "marriage" to Graha.VENUS,
            "love" to Graha.VENUS,
            "harmony" to Graha.VENUS,
            "wealth" to Graha.VENUS,
            "property" to Graha.MARS,
            "land" to Graha.MARS,
            "courage" to Graha.MARS,
            "career" to Graha.SATURN,
            "job" to Graha.SATURN,
            "govt" to Graha.SATURN,
            "promotion" to Graha.SATURN,
            "child" to Graha.JUPITER,
            "education" to Graha.MERCURY,
            "study" to Graha.MERCURY,
            "business" to Graha.MERCURY,
            "foreign" to Graha.RAHU,
            "health" to Graha.SUN,
            "surgery" to Graha.SUN,
            "accident" to Graha.SUN,
            "debt" to Graha.SATURN,
            "spiritual" to Graha.KETU
        )
        for ((keyword, graha) in byKeyword) {
            if (id.contains(keyword)) return graha
        }
        // 10-category layout (owner 0.8.19): 0 family, 1 career, 2 wealth,
        // 3 children & education, 4 travel & foreign, 5 health, 6 legal,
        // 7 spirituality, 8 current period, 9 timing & guidance.
        return when (category) {
            0 -> Graha.VENUS
            1 -> Graha.SATURN
            2 -> Graha.VENUS
            3 -> Graha.JUPITER
            4 -> Graha.RAHU
            5 -> Graha.SUN
            6 -> Graha.SATURN
            7 -> Graha.KETU
            else -> Graha.JUPITER
        }
    }

    /** Every natal planet-to-Karaka link, in BNN relation terms. */
    fun linksFrom(natal: ChartResult, origin: Graha): List<BnnLink> {
        val originPos = natal.planets.firstOrNull { it.graha == origin } ?: return emptyList()
        return KpAspectEngine.GRAHAS.filter { it != origin }.mapNotNull { other ->
            val pos = natal.planets.firstOrNull { it.graha == other } ?: return@mapNotNull null
            val house = houseFrom(originPos.signIndex, pos.signIndex)
            BnnLink(origin, other, house, relationOf(house))
        }
    }

    /**
     * BNN score of a Karaka: trines +2, support/activation +1, the
     * opposition −1. The Karaka itself is never counted.
     */
    fun score(natal: ChartResult, karaka: Graha): Int =
        linksFrom(natal, karaka).sumOf { it.relation.weight }

    /**
     * Slow "active" transits: Jupiter (12-year cycle) and Saturn
     * (30-year cycle) standing in a 1-5-9 trine to a natal Karaka.
     */
    fun activeSlowTransitTrines(natal: ChartResult, transit: ChartResult, karaka: Graha): List<Graha> {
        val natalPos = natal.planets.firstOrNull { it.graha == karaka } ?: return emptyList()
        return listOf(Graha.JUPITER, Graha.SATURN).filter { slow ->
            val pos = transit.planets.firstOrNull { it.graha == slow } ?: return@filter false
            relationOf(houseFrom(natalPos.signIndex, pos.signIndex)) == Relation.TRINE
        }
    }

    /**
     * Confirm a topic from Rasi positions alone (natal trines + slow
     * transits). Returns `(confirmed, English detail)`; the Tamil detail is
     * composed by [ConvergenceEngine] from the same facts.
     */
    fun confirmTopic(
        natal: ChartResult,
        transit: ChartResult,
        questionId: String,
        category: Int = -1
    ): Pair<Boolean, String> {
        val karaka = karakaFor(questionId, category)
        val theme = KARAKAS.getValue(karaka)
        val links = linksFrom(natal, karaka)
        val trines = links.filter { it.relation == Relation.TRINE }
        val supports = links.filter { it.relation == Relation.SUPPORT }
        val activations = links.filter { it.relation == Relation.ACTIVATION }
        val oppositions = links.filter { it.relation == Relation.OPPOSITION }
        val slow = activeSlowTransitTrines(natal, transit, karaka)
        val total = links.sumOf { it.relation.weight } + slow.size * 2
        val confirmed = (trines.isNotEmpty() || slow.isNotEmpty()) && total >= 2

        fun names(list: List<BnnLink>): String =
            list.joinToString(", ") { "${it.to.en} (${it.house})" }.ifEmpty { "none" }

        val detail = buildString {
            append("BNN karaka ${karaka.en} (${theme.en}): trines ${names(trines)}")
            append(" · support ${names(supports)}")
            append(" · activation ${names(activations)}")
            append(" · opposition ${names(oppositions)}")
            append(" · slow transits ")
            append(slow.joinToString(", ") { it.en }.ifEmpty { "none" })
            append(" · score $total")
        }
        return confirmed to detail
    }
}
