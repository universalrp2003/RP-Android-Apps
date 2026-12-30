package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.PlanetPosition

/**
 * Gate 1 of the 5-Gate Convergence architecture (owner 0.8.15):
 * Sunil Gondhalekar's KP 4-Step Theory.
 *
 * For every graha the four steps of KP signifying agency are evaluated:
 *
 *  1. the planet itself — the house it occupies and the houses it owns,
 *  2. its Star Lord — occupied house and owned houses,
 *  3. its Sub-Lord — occupied house and owned houses,
 *  4. the Star Lord of that Sub-Lord — occupied house and owned houses.
 *
 * Each step's houses are then graded [PRIMARY] or [secondary] by the
 * classical rule:
 *
 *  * a planet is a **primary** significator of the house it occupies only
 *    when no other planet occupies its star (it is *untenanted*) or when
 *    it sits in its own star;
 *  * owned houses that are **empty** (no occupant) are always primary —
 *    the owner has nobody else to speak for that bhava;
 *  * Star Lords (steps 2 and 4) are **automatically** primary for their
 *    occupied house and for their empty owned houses.
 *
 * Agencies that colour a profile without promising it are folded into the
 * secondary set: any graha within [CONJUNCTION_ORB_DEG] (3.33°) of the
 * planet, and — for Rahu/Ketu — the houses of their
 * [KpSignificatorEngine.nodesRepresent] representation.
 *
 * Everything is deterministic and offline: no ephemeris, no network.
 */
object FourStepEngine {

    /** Conjunction agency orb (owner spec: exactly 3.33 degrees). */
    const val CONJUNCTION_ORB_DEG: Double = 3.33

    /**
     * One planet's 4-step profile. [stepBreakdown] always holds exactly
     * four entries (steps 1..4) of `step lord to houses signified`.
     */
    data class FourStepProfile(
        val planet: Graha,
        val primaryHouses: Set<Int>,
        val secondaryHouses: Set<Int>,
        val stepBreakdown: List<Pair<Graha, Set<Int>>>
    ) {
        /** All houses the profile touches. */
        val allHouses: Set<Int> get() = primaryHouses + secondaryHouses

        /** True when this planet promises [house] at primary grade. */
        fun promises(house: Int): Boolean = house in primaryHouses

        /** The 2nd-step Star Lord. */
        val starLord: Graha get() = stepBreakdown.getOrNull(1)?.first ?: planet

        /** The 3rd-step Sub-Lord. */
        val subLord: Graha get() = stepBreakdown.getOrNull(2)?.first ?: planet

        /** The 4th-step Star Lord of the Sub-Lord. */
        val starLordOfSubLord: Graha get() = stepBreakdown.getOrNull(3)?.first ?: planet
    }

    /** Occupied + owned houses of a graha in this chart (KP bhava). */
    fun significationHouses(result: ChartResult, planet: Graha): Set<Int> {
        val pos = result.planets.firstOrNull { it.graha == planet } ?: return emptySet()
        return setOf(KpSignificatorEngine.cuspHouseOf(result, pos.siderealLon)) + ownedHouses(result, planet)
    }

    /** Houses (1..12) whose cusp sign is owned by [planet]. */
    fun ownedHouses(result: ChartResult, planet: Graha): Set<Int> =
        (1..12).filterTo(LinkedHashSet()) { house ->
            Names.SIGN_LORDS[Nakshatra.signIndexOf(result.cuspsSidereal[house - 1])] == planet
        }

    /** The four step lords of [planet], in order. */
    fun stepLords(result: ChartResult, planet: Graha): List<Graha> {
        val positions = result.planets.associateBy { it.graha }
        val pos = positions[planet] ?: return listOf(planet)
        val subLordStarLord = positions[pos.subLord]?.starLord ?: pos.subLord
        return listOf(planet, pos.starLord, pos.subLord, subLordStarLord)
    }

    /** Profiles for all grahas present in the chart, in chart order. */
    fun profiles(result: ChartResult): List<FourStepProfile> {
        val facts = Facts(result)
        return result.planets.map { profileFor(facts, it.graha) }
    }

    /** One graha's profile (never null; an absent graha yields an empty profile). */
    fun profileOf(result: ChartResult, planet: Graha): FourStepProfile =
        profileFor(Facts(result), planet)

    /** Grahas that promise [house] at primary grade. */
    fun primarySignificatorsOf(result: ChartResult, house: Int): Set<Graha> =
        profiles(result).filter { it.promises(house) }.mapTo(LinkedHashSet()) { it.planet }

    /**
     * The cusp promise test used by Gate 1: does the 4-step reading of
     * this cusp's chain promise the favorable houses more strongly than
     * the denying houses?
     *
     * Weights: Sub-Lord (the deciding lord in KP) 3, its Star Lord 2,
     * Sub-Sub-Lord 2, secondary houses 1. A promise needs a positive
     * favorable score and a positive margin over the denial score.
     *
     * Deliberate reading, kept for this candidate: an exact tie between the
     * favorable and the denying significations counts as **no promise**. A
     * chain that signifies the wanted houses and the denying houses equally
     * strongly is ambiguous, which is exactly what the 5-gate engine should
     * flag instead of rounding up to "yes". The nodes own no house at all,
     * so a cusp whose Sub-Lord is Rahu or Ketu is judged on occupation alone
     * and usually reads as no promise for a house it does not occupy — the
     * gate detail names the chain so a reader can see why.
     */
    fun evaluateCuspPromise(
        result: ChartResult,
        cusp: Int,
        favHouses: Set<Int>,
        denHouses: Set<Int>
    ): Boolean {
        if (cusp !in 1..12) return false
        val facts = Facts(result)
        val levels = RulingPlanets.levelsOf(result.cuspsSidereal[cusp - 1])
        val csl = levels.subLord
        val starLord = levels.starLord
        val ssl = levels.subSubLord

        fun score(planet: Graha, weight: Int, houses: Set<Int>): Int {
            val profile = profileFor(facts, planet)
            var total = 0
            if (profile.primaryHouses.any { it in houses }) total += weight * 2
            if (profile.secondaryHouses.any { it in houses }) total += weight
            return total
        }

        val fav = score(csl, 3, favHouses) + score(starLord, 2, favHouses) + score(ssl, 2, favHouses)
        val den = score(csl, 3, denHouses) + score(starLord, 2, denHouses) + score(ssl, 2, denHouses)
        return fav > 0 && fav > den
    }

    /** Bilingual one-line summary of a profile (used by the UI / PDF). */
    fun summary(profile: FourStepProfile, tamil: Boolean): String {
        val name = profile.planet.name(tamil)
        val primary = profile.primaryHouses.sorted().joinToString(", ").ifEmpty {
            if (tamil) "எதுவுமில்லை" else "none"
        }
        val secondary = profile.secondaryHouses.sorted().joinToString(", ").ifEmpty {
            if (tamil) "எதுவுமில்லை" else "none"
        }
        return if (tamil) {
            "$name — வலுவான பாவங்கள்: $primary; துணை பாவங்கள்: $secondary"
        } else {
            "$name — primary houses: $primary; secondary houses: $secondary"
        }
    }

    // ---- internals -----------------------------------------------------

    /** Chart facts computed once per call instead of once per planet. */
    private class Facts(val result: ChartResult) {
        val positions: Map<Graha, PlanetPosition> = result.planets.associateBy { it.graha }

        val occupants: Map<Int, List<Graha>> = run {
            val map = LinkedHashMap<Int, MutableList<Graha>>()
            for (g in KpAspectEngine.GRAHAS) {
                val pos = positions[g] ?: continue
                val house = KpSignificatorEngine.cuspHouseOf(result, pos.siderealLon)
                map.getOrPut(house) { mutableListOf() }.add(g)
            }
            map
        }

        val owned: Map<Graha, Set<Int>> =
            KpAspectEngine.GRAHAS.associateWith { ownedHouses(result, it) }

        /** Grahas that own at least one star (i.e. are somebody's Star Lord). */
        val starTenants: Set<Graha> = positions.values.mapTo(HashSet()) { it.starLord }

        val nodes: Pair<KpSignificatorEngine.NodeRepresentation, KpSignificatorEngine.NodeRepresentation> by lazy {
            KpSignificatorEngine.nodesRepresent(result)
        }
    }

    private fun profileFor(facts: Facts, planet: Graha): FourStepProfile {
        val pos = facts.positions[planet]
            ?: return FourStepProfile(planet, emptySet(), emptySet(), emptyList())
        val lords = stepLords(facts.result, planet)
        val primary = LinkedHashSet<Int>()
        val secondary = LinkedHashSet<Int>()
        val breakdown = ArrayList<Pair<Graha, Set<Int>>>(4)

        for ((index, lord) in lords.withIndex()) {
            val step = index + 1
            val lordPos = facts.positions[lord]
            val houses = LinkedHashSet<Int>()
            if (lordPos != null) {
                houses += KpSignificatorEngine.cuspHouseOf(facts.result, lordPos.siderealLon)
            }
            houses += facts.owned[lord].orEmpty()
            breakdown += lord to houses
            if (lordPos == null) continue

            val occupied = KpSignificatorEngine.cuspHouseOf(facts.result, lordPos.siderealLon)
            val emptyOwned = facts.owned[lord].orEmpty().filter { house ->
                facts.occupants[house].isNullOrEmpty()
            }
            // Empty owned houses are primary for every step's lord.
            primary += emptyOwned
            // The occupied house needs the classical primary licence.
            val untenanted = lord !in facts.starTenants
            val inOwnStar = lordPos.starLord == lord
            val starLordStep = step == 2 || step == 4
            if (untenanted || inOwnStar || starLordStep) primary += occupied
            else secondary += occupied
            secondary += (houses - primary)
        }

        // Conjunction agency: 3.33° orb (owner spec).
        for (other in KpAspectEngine.GRAHAS) {
            if (other == planet) continue
            val otherPos = facts.positions[other] ?: continue
            if (AstroMath.angularDistance(otherPos.siderealLon, pos.siderealLon) > CONJUNCTION_ORB_DEG) {
                continue
            }
            secondary += KpSignificatorEngine.cuspHouseOf(facts.result, otherPos.siderealLon)
            secondary += facts.owned[other].orEmpty()
        }

        // Rahu/Ketu speak through their represented planets/houses.
        if (planet == Graha.RAHU || planet == Graha.KETU) {
            val rep = if (planet == Graha.RAHU) facts.nodes.first else facts.nodes.second
            secondary += rep.houses
        }

        secondary -= primary
        return FourStepProfile(
            planet = planet,
            primaryHouses = primary,
            secondaryHouses = secondary,
            stepBreakdown = breakdown
        )
    }
}
