package com.universalrp.rpastrology.kp

import android.content.Context
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartResult
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Birth Time Rectification (owner 0.7.0 suite).
 *
 * Mode A (RP auto-rectifier): the Ruling Planets at the consultation
 * moment — five levels (Rasi/StL/SbL/SSL/SSSL) for its Lagna and its
 * Moon plus the Day Lord — are matched against the five levels of
 * the birth Lagna across a window around the recorded time; the
 * birth-time Lagna carries the stronger weight (the consultation
 * Moon is secondary). Verified vector (18-MAR-2002 Pollachi 18:58,
 * RP Moon 20-DEC-2024 10:23 Lalgudi = Sun/Ket/Moo/Mer/Moo): the
 * unique top match is 18:56:30.
 *
 * Mode B (life-event verification): candidate birth times are kept
 * when the relevant Cusp Sub-Lord promises the event at K.P. level A
 * AND the Dasha-Bhukti-Antara running on the real event date
 * signifies the same houses.
 */
object BtrEngine {

    data class RpSnapshot(
        val lagnaLevels: FiveLevels,
        val moonLevels: FiveLevels,
        val dayLord: Graha
    )

    data class Candidate(
        val birthInstant: Instant,
        val lagnaLon: Double,
        val lagnaLevels: FiveLevels,
        val moonLevels: FiveLevels,
        val score: Int,
        val moonMatchPoints: Int,
        val lagnaMatchPoints: Int,
        val detailEn: String,
        val detailTa: String,
        /** Identical-chain window this candidate was grouped from. */
        val windowStart: Instant = birthInstant,
        val windowEnd: Instant = birthInstant,
        val midpoint: Instant = birthInstant
    )

    data class LifeEvent(
        val kindKey: String,
        val date: LocalDate,
        val titleEn: String,
        val titleTa: String,
        val houses: Set<Int>
    )

    data class EventMatch(
        val event: LifeEvent,
        val matches: Boolean,
        val dbasLords: List<Graha>,
        val cslSignifies: Set<Int>,
        val csl: Graha? = null,
        val ssl: Graha? = null,
        val score: Int = 0,
        val noteEn: String,
        val noteTa: String
    )

    data class EventCandidate(
        val birthInstant: Instant,
        val lagnaLevels: FiveLevels,
        val matches: Int,
        val perEvent: List<EventMatch>,
        val totalScore: Int = 0,
        /** Identical-evaluation window this candidate was grouped from. */
        val windowStart: Instant = birthInstant,
        val windowEnd: Instant = birthInstant,
        val midpoint: Instant = birthInstant
    )

    private fun absDurationSeconds(a: Instant, b: Instant): Long =
        kotlin.math.abs(a.epochSecond - b.epochSecond)

    /** RP moment default: the current moment (owner 0.7.5). */
    fun defaultRpLocalDateTime(now: LocalDateTime): LocalDateTime =
        now.withSecond(0).withNano(0)

    /**
     * Builds life events from (kindKey, dateText) rows: every row with
     * a valid date is evaluated individually — including repeated
     * kinds on different dates; blank/invalid rows are skipped.
     */
    fun lifeEventsFromRows(rows: List<Pair<String, String>>): List<LifeEvent> =
        rows.mapNotNull { (kindKey, dateText) ->
            val date = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
                ?: return@mapNotNull null
            val pair = EVENT_KINDS.firstOrNull { it.first == kindKey }?.second
                ?: return@mapNotNull null
            LifeEvent(
                kindKey = kindKey,
                date = date,
                titleEn = pair.first,
                titleTa = pair.second,
                houses = housesFor(kindKey)
            )
        }

    fun levelMatchPoints(birth: FiveLevels, rp: FiveLevels): Int {
        var score = 0
        if (birth.signLord == rp.signLord) score += 5
        if (birth.starLord == rp.starLord) score += 4
        if (birth.subLord == rp.subLord) score += 3
        if (birth.subSubLord == rp.subSubLord) score += 2
        if (birth.subSubSubLord == rp.subSubSubLord) score += 1
        return score
    }

    /** Mode A weighted score: Moon levels count triple, Lagna single. */
    fun modeAScore(birthMoon: FiveLevels, birthLagna: FiveLevels, rp: RpSnapshot): Int =
        3 * levelMatchPoints(birthMoon, rp.moonLevels) +
            levelMatchPoints(birthLagna, rp.lagnaLevels)

    /**
     * Ruling Planets at a consultation moment. [fiveLevelsAt] is
     * injected so the scoring core stays unit-testable.
     */
    fun snapshotAt(
        context: Context,
        settings: AstrologySettings,
        whenLocal: LocalDateTime,
        zone: ZoneId,
        place: Place,
        fiveLevelsAt: (Instant) -> Pair<FiveLevels, FiveLevels>? = { instant ->
            val result = runCatching {
                ChartEngine.calculate(
                    context,
                    BirthInput("", LocalDateTime.ofInstant(instant, zone), zone, place.lat, place.lon),
                    settings
                )
            }.getOrNull()
            if (result == null) null else RulingPlanets.lagnaLevels(result) to RulingPlanets.moonLevels(result)
        }
    ): RpSnapshot? {
        val instant = whenLocal.atZone(zone).toInstant()
        val (lagnaLv, moonLv) = fiveLevelsAt(instant) ?: return null
        val dayLord = RulingPlanets.dayLordAt(instant, zone)
        return RpSnapshot(lagnaLv, moonLv, dayLord)
    }

    /**
     * Coarse-to-fine scan: [windowMinutes] around [recorded], 5-second
     * steps, refined at 1-second steps within ±30 s of the best few.
     * Synchronous native work — call on Dispatchers.Default.
     */
    fun scanModeA(
        settings: AstrologySettings,
        recorded: Instant,
        zone: ZoneId,
        place: Place,
        rp: RpSnapshot,
        windowMinutes: Int,
        fiveLevelsAt: (Instant) -> Pair<FiveLevels, FiveLevels>?
    ): List<Candidate> {
        fun evaluate(instant: Instant): Candidate? {
            val (lagnaLv, moonLv) = fiveLevelsAt(instant) ?: return null
            val moonPts = levelMatchPoints(moonLv, rp.moonLevels)
            val lagnaPts = levelMatchPoints(lagnaLv, rp.lagnaLevels)
            val score = 3 * moonPts + lagnaPts
            // Lagna longitude for display (recomputed coarsely by the
            // caller through the chart if needed); here approximated
            // from the instant via the injected chain's chart is not
            // available, so the scorer keeps levels only.
            return Candidate(
                birthInstant = instant,
                lagnaLon = Double.NaN,
                lagnaLevels = lagnaLv,
                moonLevels = moonLv,
                score = score,
                moonMatchPoints = moonPts,
                lagnaMatchPoints = lagnaPts,
                detailEn = "Moon ${moonPts}/15 · Lagna ${lagnaPts}/15",
                detailTa = "சந்திரன் ${moonPts}/15 · லக்னம் ${lagnaPts}/15"
            )
        }

        val half = windowMinutes.coerceIn(1, 60) * 60L
        val coarse = ArrayList<Candidate>()
        var t = recorded.minusSeconds(half)
        val end = recorded.plusSeconds(half)
        while (!t.isAfter(end)) {
            evaluate(t)?.let { coarse += it }
            t = t.plusSeconds(5)
        }
        val refined = ArrayList<Candidate>()
        coarse.sortedByDescending { it.score }.take(3).forEach { best ->
            var rt = best.birthInstant.minusSeconds(30)
            val rend = best.birthInstant.plusSeconds(30)
            while (!rt.isAfter(rend)) {
                evaluate(rt)?.let { refined += it }
                rt = rt.plusSeconds(1)
            }
        }
        val combined = (coarse + refined).distinctBy { it.birthInstant }
            .sortedBy { it.birthInstant }
        // Group consecutive instants with identical Lagna+Moon chains
        // and score into distinct windows (owner 0.7.5) instead of
        // emitting one card per second; midpoint = recommended time.
        val windows = ArrayList<Candidate>()
        var group = ArrayList<Candidate>()
        fun flushGroup() {
            if (group.isEmpty()) return
            val first = group.first()
            val last = group.last()
            val mid = Instant.ofEpochSecond(
                (first.birthInstant.epochSecond + last.birthInstant.epochSecond) / 2
            )
            windows += first.copy(
                birthInstant = mid,
                windowStart = first.birthInstant,
                windowEnd = last.birthInstant,
                midpoint = mid
            )
            group = ArrayList()
        }
        var prev: Candidate? = null
        for (cand in combined) {
            val p = prev
            val sameChain = p != null &&
                cand.lagnaLevels == p.lagnaLevels &&
                cand.moonLevels == p.moonLevels &&
                cand.score == p.score &&
                !cand.birthInstant.isAfter(p.birthInstant.plusSeconds(6))
            if (!sameChain) flushGroup()
            group += cand
            prev = cand
        }
        flushGroup()
        return windows.sortedWith(
            compareByDescending<Candidate> { it.score }
                .thenBy { absDurationSeconds(it.midpoint, recorded) }
        ).take(8)
    }

    /** Live fine-tune: one candidate instant with instant level readout. */
    fun fineTune(
        settings: AstrologySettings,
        instant: Instant,
        zone: ZoneId,
        place: Place,
        fiveLevelsAt: (Instant) -> Pair<FiveLevels, FiveLevels>?
    ): Candidate? {
        val (lagnaLv, moonLv) = fiveLevelsAt(instant) ?: return null
        return Candidate(
            birthInstant = instant,
            lagnaLon = Double.NaN,
            lagnaLevels = lagnaLv,
            moonLevels = moonLv,
            score = 0,
            moonMatchPoints = 0,
            lagnaMatchPoints = 0,
            detailEn = "",
            detailTa = ""
        )
    }

    // ------------------------------------------------------------------
    // Mode B — life-event verification
    // ------------------------------------------------------------------

    val EVENT_KINDS: List<Pair<String, Pair<String, String>>> = listOf(
        "marriage" to ("Marriage" to "திருமணம்"),
        "job" to ("First Job / Promotion" to "முதல் வேலை / பதவி உயர்வு"),
        "child" to ("Child Birth" to "குழந்தை பிறப்பு"),
        "house" to ("House / Vehicle Purchase" to "வீடு / வாகனம் வாங்க"),
        "travel" to ("Foreign Travel" to "வெளிநாட்டுப் பயணம்"),
        "surgery" to ("Surgery / Hospital" to "அறுவை சிகிச்சை / மருத்துவமனை")
    )

    fun housesFor(kindKey: String): Set<Int> = when (kindKey) {
        "marriage" -> setOf(2, 7, 11)
        "job" -> setOf(2, 6, 10, 11)
        "child" -> setOf(2, 5, 11)
        "house" -> setOf(4, 11)
        "travel" -> setOf(3, 9, 12)
        "surgery" -> setOf(6, 8, 12)
        else -> setOf(11)
    }

    fun decidingHouseFor(kindKey: String): Int = when (kindKey) {
        "marriage" -> 7
        "job" -> 10
        "child" -> 5
        "house" -> 4
        "travel" -> 12
        "surgery" -> 6
        else -> 11
    }

    /**
     * KP promise houses per event kind (owner 0.7.6): primary house(s),
     * supporting houses, and negating houses (12th from primary etc.).
     */
    fun promiseSetsFor(kindKey: String): Triple<Set<Int>, Set<Int>, Set<Int>> = when (kindKey) {
        "marriage" -> Triple(setOf(7), setOf(2, 11), setOf(1, 6, 10))
        "child" -> Triple(setOf(5), setOf(2, 11), setOf(1, 4, 10))
        "house" -> Triple(setOf(4), setOf(11), setOf(3, 8, 12))
        "job" -> Triple(setOf(10), setOf(2, 6, 11), setOf(9))
        "travel" -> Triple(setOf(9, 12), setOf(3), setOf(8, 11))
        "surgery" -> Triple(setOf(6, 8, 12), emptySet(), setOf(5, 7, 11))
        else -> Triple(setOf(11), emptySet(), setOf(10))
    }

    /**
     * Nuanced per-event score 0..10 (owner 0.7.6): CSL primary +3,
     * CSL supporting +2, SSL confirmation +3 (+1 if the SSL is one
     * of the running DBAS-Sookshma lords), DBAS alignment +2, and a
     * -3 negation penalty when CSL/SSL strongly signify negating
     * houses. Replaces the old binary pass/fail so windows separate.
     */
    fun eventScore(
        kindKey: String,
        cslSig: Set<Int>,
        sslSig: Set<Int>,
        dbasSig: Set<Int>,
        ssl: Graha,
        chainLords: List<Graha>
    ): Int {
        val (primary, supporting, negating) = promiseSetsFor(kindKey)
        val focus = primary + supporting
        var score = 0
        if (cslSig.any { it in primary }) score += 3
        if (cslSig.any { it in supporting }) score += 2
        if (sslSig.any { it in focus }) score += 3
        if (ssl in chainLords) score += 1
        if (dbasSig.any { it in focus }) score += 2
        if (cslSig.any { it in negating } || sslSig.any { it in negating }) score -= 3
        return score.coerceIn(0, 10)
    }

    /**
     * Scores one candidate birth instant for Mode B. [chartAt] builds
     * the natal chart for the candidate; [significatorsOf] returns
     * per-planet signified houses.
     */
    fun evaluateEventCandidate(
        chart: ChartResult,
        events: List<LifeEvent>,
        settings: AstrologySettings
    ): EventMatchList = run {
        val sigByPlanet = HashMap<Graha, MutableSet<Int>>()
        for (hs in KpSignificatorEngine.houseSignificators(chart)) {
            for (g in hs.levelA + hs.levelB + hs.levelC + hs.levelD) {
                sigByPlanet.getOrPut(g) { mutableSetOf() }.add(hs.house)
            }
        }
        val birth = chart.input.localDateTime.atZone(chart.input.zoneId).toInstant()
        val matches = events.map { event ->
            val cuspLevels = RulingPlanets.levelsOf(
                chart.cuspsSidereal[decidingHouseFor(event.kindKey) - 1]
            )
            val csl = cuspLevels.subLord
            val ssl = cuspLevels.subSubLord
            val cslSig = sigByPlanet[csl].orEmpty()
            val sslSig = sigByPlanet[ssl].orEmpty()
            val (primaryHouses, supportingHouses, _) = promiseSetsFor(event.kindKey)
            val focusHouses = primaryHouses + supportingHouses
            val cslHit = cslSig.intersect(focusHouses).isNotEmpty()
            val sslHit = sslSig.intersect(focusHouses).isNotEmpty()
            val promise = cslHit || sslHit
            val eventInstant = event.date.atStartOfDay(chart.input.zoneId).toInstant()
            // 4 levels: Dasha-Bhukti-Antara-Sookshma (owner 0.7.6).
            val chain = Vimshottari.runningChain(
                birth, chart.moon.siderealLon, eventInstant,
                levels = 4, yearDays = settings.yearDays
            )
            val chainLords = chain.map { it.lord }
            val dbasSig = chainLords.flatMap { sigByPlanet[it].orEmpty() }.toSet()
            val aligned = dbasSig.intersect(focusHouses).isNotEmpty()
            val scored = eventScore(event.kindKey, cslSig, sslSig, dbasSig, ssl, chainLords)
            EventMatch(
                event = event,
                matches = promise && aligned,
                dbasLords = chainLords,
                cslSignifies = cslSig,
                csl = csl,
                ssl = ssl,
                score = scored,
                noteEn = buildString {
                    append("Cusp ${decidingHouseFor(event.kindKey)} Sub Lord ${csl.name(false)} / Sub-Sub ${ssl.name(false)} ")
                    append(if (promise) "signifies ${focusHouses.sorted().joinToString(", ")}" else "does not signify these houses")
                    append("; DBAS ")
                    append(chain.joinToString("-") { it.lord.name(false) })
                    append(if (aligned) " aligns" else " does not align")
                },
                noteTa = buildString {
                    append(decidingHouseFor(event.kindKey)).append("ஆம் பாவ உபநாதன் ${csl.name(true)} / உப-உபநாதன் ${ssl.name(true)} ")
                    append(if (promise) "${focusHouses.sorted().joinToString(", ")}ஐக் குறிக்கிறது" else "இந்தப் பாவங்களைக் குறிக்கவில்லை")
                    append("; DBAS ")
                    append(chain.joinToString("-") { it.lord.name(true) })
                    append(if (aligned) " பொருந்துகிறது" else " பொருந்தவில்லை")
                }
            )
        }
        EventMatchList(matches)
    }

    @JvmInline
    value class EventMatchList(val matches: List<EventMatch>) {
        val count: Int get() = matches.count { it.matches }
    }

    /**
     * Scans ±15 minutes at 5-second steps; returns the candidates
     * satisfying the most life events. Synchronous native work.
     */
    fun scanModeB(
        settings: AstrologySettings,
        recorded: Instant,
        zone: ZoneId,
        place: Place,
        events: List<LifeEvent>,
        chartAt: (Instant) -> ChartResult?
    ): List<EventCandidate> {
        val scanned = ArrayList<EventCandidate>()
        var t = recorded.minusSeconds(15 * 60L)
        val end = recorded.plusSeconds(15 * 60L)
        while (!t.isAfter(end)) {
            val chart = chartAt(t)
            if (chart != null) {
                val eval = evaluateEventCandidate(chart, events, settings)
                scanned += EventCandidate(
                    birthInstant = t,
                    lagnaLevels = RulingPlanets.lagnaLevels(chart),
                    matches = eval.count,
                    perEvent = eval.matches,
                    totalScore = eval.matches.sumOf { it.score }
                )
            }
            t = t.plusSeconds(5)
        }
        // Group consecutive samples with identical CSL/SSL + DBAS
        // evaluation into distinct windows (owner 0.7.5).
        fun signature(c: EventCandidate): String = c.perEvent.joinToString("|") { m ->
            "${m.csl}/${m.ssl}/${m.dbasLords.joinToString(",")}/${m.matches}/${m.score}"
        }
        val windows = ArrayList<EventCandidate>()
        var group = ArrayList<EventCandidate>()
        fun flushGroup() {
            if (group.isEmpty()) return
            val first = group.first()
            val last = group.last()
            val mid = Instant.ofEpochSecond(
                (first.birthInstant.epochSecond + last.birthInstant.epochSecond) / 2
            )
            val representative = group[group.size / 2]
            windows += representative.copy(
                birthInstant = mid,
                windowStart = first.birthInstant,
                windowEnd = last.birthInstant,
                midpoint = mid
            )
            group = ArrayList()
        }
        var prev: EventCandidate? = null
        for (cand in scanned) {
            val p = prev
            val same = p != null &&
                signature(cand) == signature(p) &&
                !cand.birthInstant.isAfter(p.birthInstant.plusSeconds(10))
            if (!same) flushGroup()
            group += cand
            prev = cand
        }
        flushGroup()
        return windows.filter { it.matches > 0 }.sortedWith(
            compareByDescending<EventCandidate> { it.totalScore }
                .thenByDescending { it.matches }
                .thenBy { absDurationSeconds(it.midpoint, recorded) }
        ).take(8)
    }
}
