package com.universalrp.rpastrology.kp

import android.content.Context
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartResult
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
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
 * Life-event verification (owner 0.8.0 redesign — the Mode A UI tab
 * is removed; the Mode A engine core above stays for regression
 * tests): 14 event kinds, positive anchors scored CSL +3 / SSL +2 /
 * DBAS +5, negative ("did-not-happen") anchors +5 when the event
 * does not trigger, a past-event auto-predictor over the DBAS
 * history, and a two-stage (15s coarse / 2s fine) solver.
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
        val houses: Set<Int>,
        /** True for a "No" anchor: the event did NOT happen then. */
        val negative: Boolean = false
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
        lifeEventsFromRows(rows.map { Triple(it.first, it.second, false) })

    /**
     * Rows of (kindKey, dateText, negative): positive anchors for
     * events that happened, negative anchors for "No" predictions
     * (event absent in that window). Blank/invalid rows skipped.
     */
    @JvmName("lifeEventsFromRowsWithNegative")
    fun lifeEventsFromRows(rows: List<Triple<String, String, Boolean>>): List<LifeEvent> =
        rows.mapNotNull { (kindKey, dateText, negative) ->
            // Accepts dd/MM/yyyy (0.8.3 UI) and legacy yyyy-MM-dd rows.
            val date = SlashDate.parse(dateText) ?: return@mapNotNull null
            val pair = EVENT_KINDS.firstOrNull { it.first == kindKey }?.second
                ?: return@mapNotNull null
            LifeEvent(
                kindKey = kindKey,
                date = date,
                titleEn = pair.first,
                titleTa = pair.second,
                houses = housesFor(kindKey),
                negative = negative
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
        "child" to ("Child Birth" to "குழந்தை பிறப்பு"),
        "firstjob" to ("First Job" to "முதல் வேலை"),
        "promotion" to ("Promotion / Job Change" to "பதவி உயர்வு / வேலை மாற்றம்"),
        "business" to ("Business Start" to "தொழில் தொடக்கம்"),
        "house" to ("House / Property Purchase" to "வீடு / சொத்து வாங்க"),
        "vehicle" to ("Vehicle Purchase" to "வாகனம் வாங்க"),
        "degree" to ("Degree / Higher Education" to "பட்டம் / உயர்கல்வி"),
        "foreign" to ("Foreign Travel / Relocation" to "வெளிநாட்டுப் பயணம்"),
        "surgery" to ("Surgery / Hospitalization" to "அறுவை சிகிச்சை / மருத்துவமனை"),
        "accident" to ("Major Accident / Injury" to "விபத்து / காயம்"),
        "gain" to ("Major Financial Gain" to "பெரிய நிதி ஆதாயம்"),
        "legal" to ("Legal Case / Dispute" to "வழக்கு / சட்ட சிக்கல்"),
        "loss" to ("Parental / Family Loss" to "பெற்றோர் / குடும்ப இழப்பு")
    )

    fun housesFor(kindKey: String): Set<Int> = when (kindKey) {
        "marriage" -> setOf(2, 7, 11)
        "child" -> setOf(2, 5, 11)
        "firstjob", "job" -> setOf(2, 6, 10, 11)
        "promotion" -> setOf(2, 3, 6, 9, 10, 11)
        "business" -> setOf(2, 7, 10, 11)
        "house" -> setOf(4, 11, 12)
        "vehicle" -> setOf(4, 11)
        "degree" -> setOf(4, 9, 11)
        "foreign", "travel" -> setOf(3, 9, 12)
        "surgery", "accident", "legal" -> setOf(6, 8, 12)
        "gain" -> setOf(2, 6, 11)
        "loss" -> setOf(2, 7, 8, 12)
        else -> setOf(11)
    }

    fun decidingHouseFor(kindKey: String): Int = when (kindKey) {
        "marriage" -> 7
        "child" -> 5
        "firstjob", "job", "promotion" -> 10
        "business" -> 7
        "house", "vehicle", "degree", "loss" -> 4
        "foreign" -> 9
        "travel" -> 12
        "surgery", "legal" -> 6
        "accident" -> 8
        "gain" -> 11
        else -> 11
    }

    /**
     * KP promise houses per event kind (owner 0.7.6): primary house(s),
     * supporting houses, and negating houses (12th from primary etc.).
     */
    fun promiseSetsFor(kindKey: String): Triple<Set<Int>, Set<Int>, Set<Int>> = when (kindKey) {
        "marriage" -> Triple(setOf(7), setOf(2, 11), setOf(1, 6, 10))
        "child" -> Triple(setOf(5), setOf(2, 11), setOf(1, 4, 10))
        "firstjob", "job" -> Triple(setOf(10), setOf(2, 6, 11), setOf(9, 12))
        "promotion" -> Triple(setOf(10), setOf(2, 6, 11, 3, 9), setOf(12))
        "business" -> Triple(setOf(7, 10), setOf(2, 11), setOf(6, 12))
        "house" -> Triple(setOf(4), setOf(11, 12), setOf(8))
        "vehicle" -> Triple(setOf(4), setOf(11), setOf(8, 12))
        "degree" -> Triple(setOf(4, 9), setOf(11), setOf(8, 12))
        "foreign" -> Triple(setOf(9, 12), setOf(3), setOf(8))
        "travel" -> Triple(setOf(9, 12), setOf(3), setOf(8, 11))
        "surgery" -> Triple(setOf(6, 8), setOf(12), setOf(5, 7, 11))
        "accident" -> Triple(setOf(8), setOf(6, 12), setOf(5, 7, 11))
        "gain" -> Triple(setOf(2, 11), setOf(6), setOf(8, 12))
        "legal" -> Triple(setOf(6), setOf(8, 12), setOf(5, 7, 11))
        "loss" -> Triple(setOf(2, 7, 8, 12), emptySet(), setOf(1, 6, 10))
        else -> Triple(setOf(11), emptySet(), setOf(10))
    }

    /**
     * Per-event score 0..10 (owner 0.8.0 spec): CSL promise (CSL
     * signifies the event's primary/supporting houses) +3, SSL
     * confirmation +2, D-B-A-S alignment +5. [ssl]/[chainLords] are
     * kept in the signature for call-site compatibility.
     */
    fun eventScore(
        kindKey: String,
        cslSig: Set<Int>,
        sslSig: Set<Int>,
        dbasSig: Set<Int>,
        ssl: Graha,
        chainLords: List<Graha>
    ): Int {
        val (primary, supporting, _) = promiseSetsFor(kindKey)
        val focus = primary + supporting
        var score = 0
        if (cslSig.any { it in focus }) score += 3
        if (sslSig.any { it in focus }) score += 2
        if (dbasSig.any { it in focus }) score += 5
        return score.coerceIn(0, 10)
    }

    /** Maximum attainable total: positives 10 each, negatives 5 each. */
    fun maxScoreFor(events: List<LifeEvent>): Int =
        events.sumOf { if (it.negative) 5 else 10 }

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
            val triggered = promise && aligned
            val scored = if (event.negative) {
                if (triggered) 0 else 5
            } else {
                eventScore(event.kindKey, cslSig, sslSig, dbasSig, ssl, chainLords)
            }
            EventMatch(
                event = event,
                matches = if (event.negative) !triggered else triggered,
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
                    append(
                        when {
                            event.negative && triggered -> " triggers this event (negative anchor fails)"
                            event.negative -> " does not trigger this event (negative anchor holds)"
                            aligned -> " aligns"
                            else -> " does not align"
                        }
                    )
                },
                noteTa = buildString {
                    append(decidingHouseFor(event.kindKey)).append("ஆம் பாவ உபநாதன் ${csl.name(true)} / உப-உபநாதன் ${ssl.name(true)} ")
                    append(if (promise) "${focusHouses.sorted().joinToString(", ")}ஐக் குறிக்கிறது" else "இந்தப் பாவங்களைக் குறிக்கவில்லை")
                    append("; DBAS ")
                    append(chain.joinToString("-") { it.lord.name(true) })
                    append(
                        when {
                            event.negative && triggered -> " இந்த நிகழ்வைத் தூண்டுகிறது (எதிர்மறை நிபந்தனை தோல்வி)"
                            event.negative -> " இந்த நிகழ்வைத் தூண்டவில்லை (எதிர்மறை நிபந்தனை நிறைவு)"
                            aligned -> " பொருந்துகிறது"
                            else -> " பொருந்தவில்லை"
                        }
                    )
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

    // ------------------------------------------------------------------
    // Past-event auto-predictor (owner 0.8.0)
    // ------------------------------------------------------------------

    data class PredictedEvent(
        val kindKey: String,
        val titleEn: String,
        val titleTa: String,
        /** Display window, always inside [antaraStart]..[antaraEnd]. */
        val start: LocalDate,
        val end: LocalDate,
        val peakDate: LocalDate,
        val chainLords: List<Graha>,
        /** Level-weighted strength score (not a flat /10). */
        val score: Int,
        val antaraStart: LocalDate = start,
        val antaraEnd: LocalDate = end
    )

    /**
     * Realistic age window (inclusive years) per event kind
     * (owner 0.8.1). Surgery/accident/gain/legal/loss: 15 to
     * current age (samples only run to today, so no upper bound).
     */
    fun ageRangeFor(kindKey: String): IntRange = when (kindKey) {
        "degree" -> 18..28
        "firstjob", "job" -> 19..30
        "marriage" -> 20..38
        "child" -> 21..40
        "promotion" -> 24..60
        "business" -> 22..55
        "house" -> 25..65
        "vehicle" -> 22..65
        "foreign", "travel" -> 20..65
        else -> 15..130
    }

    /**
     * Scans the chart's past DBAS periods from age 15 to [untilDate]
     * (15-day sampling) and lists 6–8 diverse predicted milestones:
     * at most 2 per event type, realistic age windows enforced,
     * runs bounded to a single Dasha–Bhukti–Antara (never merged
     * across Antara/Sookshma boundaries into multi-year spans),
     * level-weighted scores, returned oldest → newest.
     */
    fun predictPastEvents(
        chart: ChartResult,
        settings: AstrologySettings,
        untilDate: LocalDate
    ): List<PredictedEvent> {
        val zone = chart.input.zoneId
        val birthDate = chart.input.localDateTime.toLocalDate()
        val birth = chart.input.localDateTime.atZone(zone).toInstant()
        val fromDate = chart.input.localDateTime.plusYears(15).toLocalDate()
        if (!untilDate.isAfter(fromDate)) return emptyList()
        val sigByPlanet = HashMap<Graha, MutableSet<Int>>()
        val weightByPlanet = HashMap<Graha, HashMap<Int, Int>>()
        for (hs in KpSignificatorEngine.houseSignificators(chart)) {
            for (g in hs.levelA + hs.levelB + hs.levelC + hs.levelD) {
                sigByPlanet.getOrPut(g) { mutableSetOf() }.add(hs.house)
            }
            val levels = listOf(hs.levelA to 4, hs.levelB to 3, hs.levelC to 2, hs.levelD to 1)
            for ((planets, w) in levels) {
                for (g in planets) {
                    val m = weightByPlanet.getOrPut(g) { HashMap() }
                    if ((m[hs.house] ?: 0) < w) m[hs.house] = w
                }
            }
        }
        fun bestW(planet: Graha, houses: Set<Int>): Int =
            houses.maxOfOrNull { weightByPlanet[planet]?.get(it) ?: 0 } ?: 0
        data class CuspInfo(
            val csl: Graha, val star: Graha, val ssl: Graha,
            val cslSig: Set<Int>, val sslSig: Set<Int>
        )
        val cuspByKind = EVENT_KINDS.map { (kindKey, _) ->
            val levels = RulingPlanets.levelsOf(
                chart.cuspsSidereal[decidingHouseFor(kindKey) - 1]
            )
            kindKey to CuspInfo(
                levels.subLord, levels.starLord, levels.subSubLord,
                sigByPlanet[levels.subLord].orEmpty(),
                sigByPlanet[levels.subSubLord].orEmpty()
            )
        }.toMap()
        data class Sample(
            val date: LocalDate,
            val eventScores: Map<String, Int>,
            val weightedScores: Map<String, Int>,
            val chainLords: List<Graha>,
            val dbasPrimaryKinds: Set<String>,
            val antaraStart: LocalDate,
            val antaraEnd: LocalDate,
            val ageYears: Int
        )
        val samples = ArrayList<Sample>()
        var cursor = chart.input.localDateTime.plusYears(15).atZone(zone).toInstant()
        val until = untilDate.atStartOfDay(zone).toInstant()
        while (!cursor.isAfter(until)) {
            val chain = Vimshottari.runningChain(
                birth, chart.moon.siderealLon, cursor,
                levels = 4, yearDays = settings.yearDays
            )
            if (chain.size >= 3) {
                val lords = chain.map { it.lord }
                val dbasSig = lords.flatMap { sigByPlanet[it].orEmpty() }.toSet()
                val sampleDate = LocalDateTime.ofInstant(cursor, zone).toLocalDate()
                val eventScores = HashMap<String, Int>()
                val weightedScores = HashMap<String, Int>()
                for ((kindKey, _) in EVENT_KINDS) {
                    val info = cuspByKind.getValue(kindKey)
                    eventScores[kindKey] = eventScore(
                        kindKey, info.cslSig, info.sslSig, dbasSig, info.ssl, lords
                    )
                    val (primary, supporting, negating) = promiseSetsFor(kindKey)
                    val focus = primary + supporting
                    var ws = bestW(info.csl, focus) * 3 +
                        bestW(info.star, focus) * 2 +
                        bestW(info.ssl, focus) * 2
                    ws += lords.sumOf { bestW(it, primary) }.coerceAtMost(12)
                    ws -= bestW(info.csl, negating) * 2
                    ws -= lords.sumOf { bestW(it, negating) }.coerceAtMost(8)
                    weightedScores[kindKey] = ws.coerceAtLeast(0)
                }
                val dbasPrimaryKinds = EVENT_KINDS
                    .filter { (kindKey, _) ->
                        promiseSetsFor(kindKey).first.any { it in dbasSig }
                    }
                    .map { it.first }
                    .toSet()
                samples += Sample(
                    date = sampleDate,
                    eventScores = eventScores,
                    weightedScores = weightedScores,
                    chainLords = lords,
                    dbasPrimaryKinds = dbasPrimaryKinds,
                    antaraStart = chain[2].start.atZone(zone).toLocalDate(),
                    antaraEnd = chain[2].end.atZone(zone).toLocalDate(),
                    ageYears = Period.between(birthDate, sampleDate).years
                )
            }
            cursor = cursor.plusSeconds(15L * 24L * 3600L)
        }
        fun runsFor(kindKey: String, threshold: Int): List<PredictedEvent> {
            val titles = EVENT_KINDS.first { it.first == kindKey }.second
            val ageRange = ageRangeFor(kindKey)
            val out = ArrayList<PredictedEvent>()
            var runStart: LocalDate? = null
            var runEnd: LocalDate? = null
            var runKey: List<Graha>? = null
            var runAntaraStart: LocalDate? = null
            var runAntaraEnd: LocalDate? = null
            var peakScore = -1
            var peakDate: LocalDate? = null
            var peakLords: List<Graha> = emptyList()
            fun flush() {
                val st = runStart
                val en = runEnd
                val pd = peakDate
                val aStart = runAntaraStart
                val aEnd = runAntaraEnd
                if (st != null && en != null && pd != null && aStart != null && aEnd != null) {
                    // Window clamped inside the run's own Antara period.
                    var wStart = st.minusDays(7)
                    if (wStart.isBefore(aStart)) wStart = aStart
                    if (wStart.isAfter(pd)) wStart = pd
                    var wEnd = en.plusDays(7)
                    if (wEnd.isAfter(aEnd)) wEnd = aEnd
                    if (wEnd.isBefore(pd)) wEnd = pd
                    out += PredictedEvent(
                        kindKey, titles.first, titles.second,
                        wStart, wEnd, pd, peakLords, peakScore, aStart, aEnd
                    )
                }
                runStart = null; runEnd = null; runKey = null
                runAntaraStart = null; runAntaraEnd = null
                peakScore = -1; peakDate = null; peakLords = emptyList()
            }
            for (sm in samples) {
                val qualifies = (sm.eventScores[kindKey] ?: 0) >= threshold &&
                    kindKey in sm.dbasPrimaryKinds &&
                    sm.ageYears in ageRange
                if (!qualifies) {
                    flush()
                    continue
                }
                val key = sm.chainLords.take(3)
                val gapTooBig = runEnd != null && sm.date.isAfter(runEnd!!.plusDays(20))
                if (runStart == null || runKey != key || gapTooBig) flush()
                if (runStart == null) {
                    runStart = sm.date
                    runKey = key
                    runAntaraStart = sm.antaraStart
                    runAntaraEnd = sm.antaraEnd
                }
                runEnd = sm.date
                val ws = sm.weightedScores[kindKey] ?: 0
                if (ws > peakScore) {
                    peakScore = ws
                    peakDate = sm.date
                    peakLords = sm.chainLords
                }
            }
            flush()
            return out
        }
        fun pick(threshold: Int, picked: MutableList<PredictedEvent>, limit: Int) {
            // At most 2 windows per event type, then strongest first.
            val perKindTop = EVENT_KINDS.flatMap { (kindKey, _) ->
                runsFor(kindKey, threshold)
                    .sortedByDescending { it.score }
                    .take(2)
            }
            val candidates = perKindTop.sortedWith(
                compareByDescending<PredictedEvent> { it.score }
                    .thenByDescending { it.peakDate }
            )
            for (cand in candidates) {
                if (picked.size >= limit) return
                val clash = picked.any {
                    kotlin.math.abs(it.peakDate.toEpochDay() - cand.peakDate.toEpochDay()) < 45 ||
                        it.kindKey == cand.kindKey &&
                        kotlin.math.abs(it.peakDate.toEpochDay() - cand.peakDate.toEpochDay()) < 365
                }
                if (!clash) picked += cand
            }
        }
        val picked = ArrayList<PredictedEvent>()
        pick(5, picked, 8)
        if (picked.size < 6) pick(3, picked, 8)
        return picked.sortedBy { it.peakDate }
    }

    // ------------------------------------------------------------------
    // Two-stage solver (owner 0.8.0): coarse 15s scan, fine 2s refine
    // ------------------------------------------------------------------

    /**
     * Stage 1 scans the full ±[windowMinutes] window at 15-second
     * steps; stage 2 refines the top candidate clusters at 2-second
     * steps. Contiguous samples with identical CSL/SSL + DBAS
     * evaluation group into clean windows (midpoint recommended).
     * Returns Top 5. Synchronous native work — call on Default.
     */
    fun scanEventsTwoStage(
        settings: AstrologySettings,
        recorded: Instant,
        zone: ZoneId,
        place: Place,
        events: List<LifeEvent>,
        chartAt: (Instant) -> ChartResult?,
        windowMinutes: Int
    ): List<EventCandidate> {
        fun evaluateAt(t: Instant): EventCandidate? {
            val chart = chartAt(t) ?: return null
            val eval = evaluateEventCandidate(chart, events, settings)
            return EventCandidate(
                birthInstant = t,
                lagnaLevels = RulingPlanets.lagnaLevels(chart),
                matches = eval.count,
                perEvent = eval.matches,
                totalScore = eval.matches.sumOf { it.score }
            )
        }
        fun signature(c: EventCandidate): String = c.perEvent.joinToString("|") { m ->
            "${m.csl}/${m.ssl}/${m.dbasLords.joinToString(",")}/${m.matches}/${m.score}"
        }
        fun group(scanned: List<EventCandidate>, gapSec: Long): List<EventCandidate> {
            val windows = ArrayList<EventCandidate>()
            var groupNow = ArrayList<EventCandidate>()
            fun flushGroup() {
                if (groupNow.isEmpty()) return
                val first = groupNow.first()
                val last = groupNow.last()
                val mid = Instant.ofEpochSecond(
                    (first.birthInstant.epochSecond + last.birthInstant.epochSecond) / 2
                )
                val representative = groupNow[groupNow.size / 2]
                windows += representative.copy(
                    birthInstant = mid,
                    windowStart = first.birthInstant,
                    windowEnd = last.birthInstant,
                    midpoint = mid
                )
                groupNow = ArrayList()
            }
            var prev: EventCandidate? = null
            for (cand in scanned) {
                val p = prev
                val same = p != null &&
                    signature(cand) == signature(p) &&
                    !cand.birthInstant.isAfter(p.birthInstant.plusSeconds(gapSec))
                if (!same) flushGroup()
                groupNow += cand
                prev = cand
            }
            flushGroup()
            return windows
        }
        val half = windowMinutes.coerceIn(1, 60) * 60L
        val stage1 = ArrayList<EventCandidate>()
        var t = recorded.minusSeconds(half)
        val end = recorded.plusSeconds(half)
        while (!t.isAfter(end)) {
            evaluateAt(t)?.let { stage1 += it }
            t = t.plusSeconds(15)
        }
        val windows1 = group(stage1, 20)
        val topClusters = windows1.sortedWith(
            compareByDescending<EventCandidate> { it.totalScore }
                .thenByDescending { it.matches }
        ).take(3)
        val refined = ArrayList<EventCandidate>()
        for (cluster in topClusters) {
            val scanned2 = ArrayList<EventCandidate>()
            var rt = cluster.windowStart.minusSeconds(15)
            val rend = cluster.windowEnd.plusSeconds(15)
            while (!rt.isAfter(rend)) {
                evaluateAt(rt)?.let { scanned2 += it }
                rt = rt.plusSeconds(2)
            }
            refined += group(scanned2, 5)
        }
        val merged = (refined + windows1)
            .distinctBy { Triple(it.windowStart, it.windowEnd, it.totalScore) }
            .filter { it.matches > 0 || it.totalScore > 0 }
        return merged.sortedWith(
            compareByDescending<EventCandidate> { it.totalScore }
                .thenByDescending { it.matches }
                .thenBy { absDurationSeconds(it.midpoint, recorded) }
        ).take(5)
    }
}
