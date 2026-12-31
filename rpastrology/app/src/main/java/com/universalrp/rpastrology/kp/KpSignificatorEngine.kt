package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.PlanetPosition

/**
 * The multi-school KP link tables, computed from a [ChartResult]:
 * classic ABCD significators, A. Devaraj planet/cusp links with effective
 * links, K. Baskaran cusp/planet tables, the Nodes-Represent table and
 * the 3-level Nadi significations.
 *
 * Houses are Placidus bhavas 1..12: a longitude belongs to the house whose
 * cusp it has most recently passed travelling forward through the zodiac.
 *
 * Classic significators of a house follow the spec's reference engine:
 * the house owner is the lord of the sign on the cusp;
 *  A = planets in the star of an occupant planet (100%),
 *  B = occupant planets themselves (75%),
 *  C = planets in the owner's star (50%),
 *  D = the owner (25%),
 *  E = the cuspal sub-lord (very weak, WebJyotishi-style fifth grade).
 *
 * Devaraj effective links of a planet P: the houses whose cuspal sub-lord
 * is P's star lord, plus those whose cuspal sub-lord is P's sub lord, plus
 * — when P is untenanted (no planet stands in P's star or sub) — the
 * houses whose cuspal sub-lord is P itself. A graha owning no cusp as
 * Sub Lord (`#` case) falls back to the cusps where it is Sub-Sub Lord.
 */
object KpSignificatorEngine {

    /** Canonical display order for graha lists in every table. */
    val GRAHA_ORDER: List<Graha> = listOf(
        Graha.SUN, Graha.MOON, Graha.MARS, Graha.MERCURY, Graha.JUPITER,
        Graha.VENUS, Graha.SATURN, Graha.RAHU, Graha.KETU,
        Graha.URANUS, Graha.NEPTUNE, Graha.PLUTO
    )

    private fun order(g: Graha): Int = GRAHA_ORDER.indexOf(g)

    fun cuspHouseOf(result: ChartResult, siderealLon: Double): Int {
        var bestHouse = 1
        var bestDist = Double.MAX_VALUE
        for (h in 1..12) {
            val d = AstroMath.normalize360(siderealLon - result.cuspsSidereal[h - 1])
            if (d < bestDist) {
                bestDist = d
                bestHouse = h
            }
        }
        return bestHouse
    }

    fun planetHouses(result: ChartResult): Map<Graha, Int> =
        result.planets.associateBy({ it.graha }, { cuspHouseOf(result, it.siderealLon) })

    data class HouseSignificators(
        val house: Int,
        val levelA: List<Graha>,
        val levelB: List<Graha>,
        val levelC: List<Graha>,
        val levelD: List<Graha>,
        val levelE: Graha
    )

    fun houseSignificators(result: ChartResult): List<HouseSignificators> {
        val houses = planetHouses(result)
        return (1..12).map { h ->
            val cuspLon = result.cuspsSidereal[h - 1]
            val owner = Names.SIGN_LORDS[Nakshatra.signIndexOf(cuspLon)]
            val occupants = result.planets.filter { houses.getValue(it.graha) == h }.map { it.graha }
            val inOccupantsStar = result.planets
                .filter { it.starLord in occupants }
                .map { it.graha }
                .sortedBy { order(it) }
            val inOwnersStar = result.planets
                .filter { it.starLord == owner }
                .map { it.graha }
                .sortedBy { order(it) }
            HouseSignificators(
                house = h,
                levelA = inOccupantsStar,
                levelB = occupants.sortedBy { order(it) },
                levelC = inOwnersStar,
                levelD = listOf(owner),
                levelE = SubLordTable.subLordOf(cuspLon).lord
            )
        }
    }

    /** Houses (1..12) in which [planet] appears at any classic grade A-D. */
    fun significatorHousesOf(result: ChartResult, planet: Graha): List<Int> =
        houseSignificators(result)
            .filter { planet in it.levelA || planet in it.levelB || planet in it.levelC || planet in it.levelD }
            .map { it.house }

    /** Cuspal sub-lord ownership: graha -> houses whose cusp sub-lord it is. */
    fun subLordMap(result: ChartResult): Map<Graha, List<Int>> {
        val out = LinkedHashMap<Graha, MutableList<Int>>()
        for (g in GRAHA_ORDER) out[g] = mutableListOf()
        for (h in 1..12) {
            val lord = SubLordTable.subLordOf(result.cuspsSidereal[h - 1]).lord
            out.getValue(lord).add(h)
        }
        return out
    }

    /** Cuspal sub-sub-lord ownership: graha -> houses whose cusp sub-sub-lord it is. */
    fun subSubLordMap(result: ChartResult): Map<Graha, List<Int>> {
        val out = LinkedHashMap<Graha, MutableList<Int>>()
        for (g in GRAHA_ORDER) out[g] = mutableListOf()
        for (h in 1..12) {
            val lord = SubLordTable.subSubLordOf(result.cuspsSidereal[h - 1]).lord
            out.getValue(lord).add(h)
        }
        return out
    }

    data class PlanetLink(
        val planet: Graha,
        val ownCusps: List<Int>,
        val starLord: Graha,
        val subLord: Graha,
        val untenanted: Boolean,
        val inOwnStarOrSub: Boolean,
        val isSubSubLordOfCusp: Boolean,
        val isCurrentDashaBhukti: Boolean,
        val effectiveLinks: List<Int>
    )

    fun planetLinks(result: ChartResult, activeDashaBhukti: Set<Graha> = emptySet()): List<PlanetLink> {
        val subMap = subLordMap(result)
        val sslMap = subSubLordMap(result)
        val starSubTenants = result.planets.flatMap { listOf(it.starLord, it.subLord) }.toSet()
        val sslTenants = (1..12).map { SubLordTable.subSubLordOf(result.cuspsSidereal[it - 1]).lord }.toSet()
        return result.planets.map { pos ->
            val p = pos.graha
            val untenanted = p !in starSubTenants
            // `#` fallback (owner 0.8.12): a graha that owns no cusp as
            // Sub Lord links the cusps where it is Sub-Sub Lord instead
            // (e.g. Saturn in Ramesh), so its interlinks are not lost.
            fun effectiveCusps(g: Graha): List<Int> =
                subMap[g].orEmpty().ifEmpty { sslMap[g].orEmpty() }
            val effective = buildSet {
                addAll(effectiveCusps(pos.starLord))
                addAll(effectiveCusps(pos.subLord))
                if (untenanted) addAll(effectiveCusps(p))
            }.sorted()
            PlanetLink(
                planet = p,
                ownCusps = subMap[p].orEmpty(),
                starLord = pos.starLord,
                subLord = pos.subLord,
                untenanted = untenanted,
                inOwnStarOrSub = pos.starLord == p || pos.subLord == p,
                isSubSubLordOfCusp = p in sslTenants,
                isCurrentDashaBhukti = p in activeDashaBhukti,
                effectiveLinks = effective
            )
        }
    }

    data class CuspLink(
        val house: Int,
        val subLordA: Graha,
        val aStarLord: Graha,
        val aSubLord: Graha,
        val aPlacedInThisHouse: Boolean,
        val effectiveLinks: List<Int>
    )

    fun cuspLinks(result: ChartResult, activeDashaBhukti: Set<Graha> = emptySet()): List<CuspLink> {
        val houses = planetHouses(result)
        val links = planetLinks(result, activeDashaBhukti).associateBy { it.planet }
        return (1..12).map { h ->
            val a = SubLordTable.subLordOf(result.cuspsSidereal[h - 1]).lord
            val posA = result.planet(a)
            CuspLink(
                house = h,
                subLordA = a,
                aStarLord = posA.starLord,
                aSubLord = posA.subLord,
                aPlacedInThisHouse = houses[a] == h,
                effectiveLinks = links.getValue(a).effectiveLinks
            )
        }
    }

    data class BaskaranCusp(
        val house: Int,
        val subLord: Graha,
        val subLordHouse: Int,
        val subLordStarLordHouse: Int,
        val subLordSubLordHouse: Int
    )

    fun baskaranCusps(result: ChartResult): List<BaskaranCusp> {
        val houses = planetHouses(result)
        return (1..12).map { h ->
            val a = SubLordTable.subLordOf(result.cuspsSidereal[h - 1]).lord
            val posA = result.planet(a)
            BaskaranCusp(
                house = h,
                subLord = a,
                subLordHouse = houses.getValue(a),
                subLordStarLordHouse = houses.getValue(posA.starLord),
                subLordSubLordHouse = houses.getValue(posA.subLord)
            )
        }
    }

    fun baskaranPlanets(result: ChartResult): List<BaskaranPlanet> {
        val subMap = subLordMap(result)
        val sig = houseSignificators(result)
        return result.planets.map { pos ->
            val p = pos.graha
            val houses = sig
                .filter { p in it.levelA || p in it.levelB || p in it.levelC || p in it.levelD }
                .map { it.house }
            BaskaranPlanet(planet = p, significatorHouses = houses, cusps = subMap[p].orEmpty())
        }
    }

    data class BaskaranPlanet(val planet: Graha, val significatorHouses: List<Int>, val cusps: List<Int>)

    enum class NodeMethod { CONJUNCTION, ASPECT, STAR_LORD, SIGN_LORD }

    data class NodeRepresentation(
        val node: Graha,
        val method: NodeMethod,
        val houses: List<Int>,
        val planets: List<Graha>
    )

    /**
     * Rahu and Ketu represented houses/planets, by the spec's priority:
     * conjunction (within the 15° conjunction orb) first, then any KP
     * aspect, then the nodal star lord, then the nodal sign lord. The
     * opposite node is never counted as a representing planet (it is
     * always in opposition, which would mask every lower tier).
     */
    /** Node-conjunction orb for the nodes (owner 0.8.21). */
    private const val NODE_CONJUNCTION_ORB_DEG = 8.0

    fun nodesRepresent(result: ChartResult): Pair<NodeRepresentation, NodeRepresentation> =
        representNode(result, Graha.RAHU) to representNode(result, Graha.KETU)

    private fun representNode(result: ChartResult, node: Graha): NodeRepresentation {
        val houses = planetHouses(result)
        val nodeLon = result.planet(node).siderealLon
        val other = if (node == Graha.RAHU) Graha.KETU else Graha.RAHU
        val candidates = KpAspectEngine.GRAHAS.filter { it != node && it != other }

        fun rep(planetSet: List<Graha>, method: NodeMethod): NodeRepresentation =
            NodeRepresentation(
                node = node,
                method = method,
                houses = planetSet.map { houses.getValue(it) }.distinct().sorted(),
                planets = planetSet.sortedBy { order(it) }
            )

        // Owner 0.8.21: the nodal Star Lord and Sign Lord always join the set,
        // whatever tier produced it; neither node ever represents itself or the other.
        fun withLords(planetSet: List<Graha>, lordsFor: Graha = node): List<Graha> =
            (planetSet + representLordSet(result, lordsFor))
                .filter { it != node && it != other }
                .distinct()

        // Owner 0.8.21: node conjunctions use an 8° orb (the aspect weight
        // formula for CONJUNCTION itself is unchanged, at 15°).
        val conjunction = candidates.filter {
            val d = kotlin.math.abs(AstroMath.angularDiffDeg(result.planet(it).siderealLon, nodeLon))
            d <= NODE_CONJUNCTION_ORB_DEG
        }
        if (conjunction.isNotEmpty()) return rep(withLords(conjunction), NodeMethod.CONJUNCTION)

        val aspected = candidates.filter {
            KpAspectEngine.between(result.planet(it).siderealLon, nodeLon) != null
        }
        if (aspected.isNotEmpty()) return rep(withLords(aspected), NodeMethod.ASPECT)

        // Star lord and sign lord are always included (owner 0.8.21), and the
        // planets sharing the nodal star lord are added on top of them.
        val nodePos = result.planet(node)
        val starSet = listOf(nodePos.starLord) +
            candidates.filter { result.planet(it).starLord == nodePos.starLord }
        if (starSet.isNotEmpty()) return rep(withLords(starSet, node), NodeMethod.STAR_LORD)

        val signLord = Names.SIGN_LORDS[nodePos.signIndex]
        val signSet = listOf(signLord) + candidates.filter { result.planet(it).starLord == signLord }
        return rep(withLords(signSet, node), NodeMethod.SIGN_LORD)
    }

    /** Planets of the node's own nodal star lord and sign lord (owner 0.8.21). */
    private fun representLordSet(result: ChartResult, node: Graha): List<Graha> {
        val nodePos = result.planet(node)
        return listOf(nodePos.starLord, Names.SIGN_LORDS[nodePos.signIndex])
    }

    data class NadiRow(
        val planet: Graha,
        val ownHouses: List<Int>,
        val starLordHouses: List<Int>,
        val subLordHouses: List<Int>
    )

    /**
     * Nadi significations, three levels deep: a graha signifies the bhavas
     * whose cusp sign it owns, plus the bhava it occupies; the rows for a
     * planet's star lord and sub lord use the same rule.
     */
    fun nadi(result: ChartResult): List<NadiRow> {
        val houses = planetHouses(result)
        fun sigHouses(p: Graha): List<Int> {
            val owned = (1..12).filter { h ->
                Names.SIGN_LORDS[Nakshatra.signIndexOf(result.cuspsSidereal[h - 1])] == p
            }
            return (owned + houses.getValue(p)).distinct().sorted()
        }
        return result.planets.map { pos ->
            NadiRow(
                planet = pos.graha,
                ownHouses = sigHouses(pos.graha),
                starLordHouses = sigHouses(pos.starLord),
                subLordHouses = sigHouses(pos.subLord)
            )
        }
    }

    /** Punarphoo link between Saturn and the Moon (spec formula). */
    fun hasPunarphoo(result: ChartResult): Boolean {
        val moon = result.planet(Graha.MOON)
        val saturn = result.planet(Graha.SATURN)
        return moon.starLord == Graha.SATURN ||
            moon.subLord == Graha.SATURN ||
            saturn.starLord == Graha.MOON ||
            saturn.subLord == Graha.MOON ||
            moon.signIndex == saturn.signIndex ||
            ((saturn.signIndex + 2) % 12) == moon.signIndex
    }

    /** A direct planet in the star of a retrograde planet: obstruction. */
    fun obstructedByRetrogradeStarLord(result: ChartResult, pos: PlanetPosition): Boolean {
        if (pos.retrograde) return false
        val starLordPos = result.planets.firstOrNull { it.graha == pos.starLord } ?: return false
        return starLordPos.retrograde
    }
}
