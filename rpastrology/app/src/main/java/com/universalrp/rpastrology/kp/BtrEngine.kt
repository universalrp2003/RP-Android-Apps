package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.RpContext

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
 * tests): 14 event kinds, strict owner-0.8.9 scoring (CSL promise
 * via Star Lord 2.5 + SSL precision 2.0 + level-weighted D-B-A-S 3.5
 * + event-date transit confirmation 2.0 = 10/event; ✓ only at
 * >= 6.5 with Bhukti/Antara on the primary house), negative
 * ("did-not-happen") anchors +5 when the event does not trigger, a
 * past-event auto-predictor over the DBAS history, and a two-stage
 * (15s coarse / 2s fine) solver.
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
        /** Strict 0..10 score (owner 0.8.9); negatives score 0 or 5. */
        val score: Double = 0.0,
        /** Component breakdown: CSL 2.5 + SSL 2.0 + DBAS 3.5 + Transit 2.0. */
        val cslPoints: Double = 0.0,
        val sslPoints: Double = 0.0,
        val dbasPoints: Double = 0.0,
        val transitPoints: Double = 0.0,
        /** Neither Bhukti nor Antara signifies the primary house (A/B). */
        val mismatch: Boolean = false,
        /** Exact failure reason for ✗ events (empty when matched). */
        val reasonEn: String = "",
        val reasonTa: String = "",
        val noteEn: String,
        val noteTa: String
    )

    data class EventCandidate(
        val birthInstant: Instant,
        val lagnaLevels: FiveLevels,
        val matches: Int,
        val perEvent: List<EventMatch>,
        val totalScore: Double = 0.0,
        /** Identical-evaluation window this candidate was grouped from. */
        val windowStart: Instant = birthInstant,
        val windowEnd: Instant = birthInstant,
        val midpoint: Instant = birthInstant
    ) {
        /**
         * Life events this candidate actually satisfies (owner 0.8.16): a
         * positive anchor passed, or a negative anchor correctly absent.
         * This — never the raw score sum — is the primary ranking key, so a
         * candidate that passes 5 of 6 events can never be outranked by one
         * that passes only 3 of 6 with a slightly higher raw sum.
         */
        val passedCount: Int get() = perEvent.count { it.matches }

        /** Events fed into the scan (denominator of [passedCount]). */
        val eventCount: Int get() = perEvent.size

        /** Pass ratio 0..1 used for the "% of events" readout. */
        val passRatio: Double get() = if (eventCount == 0) 0.0 else passedCount.toDouble() / eventCount

        /** Primary ranking: most events passed first (owner 0.8.16). */
        fun outranks(other: EventCandidate, recorded: Instant): Boolean {
            if (passedCount != other.passedCount) return passedCount > other.passedCount
            if (totalScore != other.totalScore) return totalScore > other.totalScore
            return absDurationSeconds(midpoint, recorded) < absDurationSeconds(other.midpoint, recorded)
        }
    }

    /**
     * Ranking key (owner 0.8.16): passed-event count descending → total
     * numeric score descending → closeness to the entered birth time.
     * Shared by [scanModeB] and [scanEventsTwoStage] so both lists order
     * identically.
     */
    fun candidateRanking(recorded: Instant): Comparator<EventCandidate> =
        compareByDescending<EventCandidate> { it.passedCount }
            .thenByDescending { it.totalScore }
            .thenBy { absDurationSeconds(it.midpoint, recorded) }


    /** Evaluation signature: per event CSL/SSL/DBAS chain + match + score. */
    fun evaluationSignature(c: EventCandidate): String =
        c.perEvent.joinToString("|") { m ->
            "${m.csl}/${m.ssl}/${m.dbasLords.joinToString(",")}/${m.matches}/${m.score}"
        }

    /**
     * Merges windows that share an identical evaluation signature AND
     * overlap in time (or sit within 15 s of each other) into their
     * widest span [min(windowStart), max(windowEnd)] with its midpoint
     * (owner 0.8.14), so each unique birth-time window appears exactly
     * once in ranked candidate lists. Different signatures, or the
     * same signature more than 15 s apart, are kept separate.
     */
    fun mergeDuplicateWindows(windows: List<EventCandidate>): List<EventCandidate> {
        if (windows.size < 2) return windows
        val bySignature = LinkedHashMap<String, MutableList<EventCandidate>>()
        for (w in windows) {
            bySignature.getOrPut(evaluationSignature(w)) { mutableListOf() }.add(w)
        }
        val out = ArrayList<EventCandidate>()
        for (groupMembers in bySignature.values) {
            var current: EventCandidate? = null
            for (w in groupMembers.sortedBy { it.windowStart }) {
                val cur = current
                if (cur == null) {
                    current = w
                    continue
                }
                if (!w.windowStart.isAfter(cur.windowEnd.plusSeconds(15))) {
                    val start = minOf(cur.windowStart, w.windowStart)
                    val end = maxOf(cur.windowEnd, w.windowEnd)
                    val mid = Instant.ofEpochSecond((start.epochSecond + end.epochSecond) / 2)
                    val curSpan = cur.windowEnd.epochSecond - cur.windowStart.epochSecond
                    val wSpan = w.windowEnd.epochSecond - w.windowStart.epochSecond
                    val widest = if (wSpan > curSpan) w else cur
                    current = widest.copy(
                        birthInstant = mid,
                        windowStart = start,
                        windowEnd = end,
                        midpoint = mid
                    )
                } else {
                    out += cur
                    current = w
                }
            }
            current?.let { out += it }
        }
        return out
    }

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
        context: RpContext,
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
        "loss" to ("Parental / Family Loss" to "பெற்றோர் / குடும்ப இழப்பு"),
        "place_change" to ("Residence / Place Change" to "இடமாற்றம்"),
        "family_home" to ("Family Home / Father's Property" to "குடும்ப வீடு / தந்தை சொத்து")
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
        "house", "vehicle", "degree" -> 4
        "loss" -> 8
        "foreign" -> 9
        "travel" -> 12
        "surgery" -> 8
        "legal" -> 6
        "accident" -> 8
        "gain" -> 11
        "place_change" -> 3
        "family_home" -> 4
        else -> 11
    }

    /**
     * KP promise houses per event kind (owner 0.7.6): primary house(s),
     * supporting houses, and negating houses (12th from primary etc.).
     */
    fun promiseSetsFor(kindKey: String): Triple<Set<Int>, Set<Int>, Set<Int>> = when (kindKey) {
        // Owner 0.8.9 strict definitions: primary / supporting / denying.
        "marriage" -> Triple(setOf(7), setOf(2, 11), setOf(1, 6, 10))
        "child" -> Triple(setOf(5), setOf(2, 11), setOf(1, 4, 10))
        "firstjob", "job" -> Triple(setOf(6, 10), setOf(2, 11), setOf(5, 9, 12))
        "promotion" -> Triple(setOf(6, 10), setOf(2, 11), setOf(5, 9, 12))
        "business" -> Triple(setOf(7, 10), setOf(2, 11), setOf(5, 8, 12))
        "house" -> Triple(setOf(4), setOf(11, 12), setOf(3, 8))
        "vehicle" -> Triple(setOf(4), setOf(11), setOf(3, 8, 12))
        "degree" -> Triple(setOf(4, 9), setOf(11), setOf(3, 8))
        "foreign" -> Triple(setOf(9, 12), setOf(3), setOf(2, 4, 11))
        "travel" -> Triple(setOf(9, 12), setOf(3), setOf(2, 4, 11))
        "surgery" -> Triple(setOf(8, 12), setOf(6), setOf(1, 11))
        "accident" -> Triple(setOf(8, 12), setOf(6), setOf(1, 11))
        "gain" -> Triple(setOf(2, 11), setOf(6), setOf(8, 12))
        "legal" -> Triple(setOf(6), setOf(8, 11, 12), emptySet())
        "loss" -> Triple(setOf(8, 12), setOf(2, 7), emptySet())
        "place_change" -> Triple(setOf(3, 12), setOf(4, 9), setOf(2, 11))
        "family_home" -> Triple(setOf(4, 12), setOf(9, 11), setOf(3, 5, 8))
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

    /** Maximum attainable total: positives 10 each, negatives 2 each (owner 0.8.12). */
    fun maxScoreFor(events: List<LifeEvent>): Int =
        events.sumOf { if (it.negative) 2 else 10 }

    // ------------------------------------------------------------------
    // Strict verification scoring (owner 0.8.9). Replaces the loose
    // 0.8.0 any-level/any-focus check (where a Level-D 11th-house
    // significator alone could score a fake date 10/10): per positive
    // event, CSL promise via its Star Lord (2.5) + SSL precision (2.0)
    // + level-weighted D-B-A-S (3.5) + transit confirmation (2.0), all
    // gated on the PRIMARY house. ✓ requires >= 6.5 AND the relaxed
    // mismatch gate (owner 0.8.12): some D/B/A lord signifies primary
    // at any level A-D and Bhukti or Antara signifies
    // primary+supporting at any level. The loose
    // eventScore above remains only for the past-event predictor.
    // ------------------------------------------------------------------

    /** Minimum strict score for a ✓ (of 10). */
    const val MATCH_THRESHOLD = 6.5

    data class EventScoreBreakdown(
        val cslPoints: Double,
        val sslPoints: Double,
        val dbasPoints: Double,
        val transitPoints: Double,
        val total: Double,
        val mismatch: Boolean,
        val reasonEn: String,
        val reasonTa: String
    )

    /** Points display: integral values without decimals ("8", "2.5"). */
    fun ptsText(v: Double): String =
        if (v == kotlin.math.floor(v)) v.toInt().toString()
        else String.format(java.util.Locale.US, "%.1f", v)

    private fun ordinalEn(n: Int): String = when (n % 100) {
        11, 12, 13 -> "${n}th"
        else -> when (n % 10) {
            1 -> "${n}st"; 2 -> "${n}nd"; 3 -> "${n}rd"; else -> "${n}th"
        }
    }

    /**
     * CSL promise -1.0..2.5 (owner 0.8.13 ladder): full 2.5 only when
     * the CSL's Star Lord signifies a PRIMARY house at Level A/B with
     * no strong (A/B) denial. The CSL planet's own significations
     * ([cslSigAll], plus its Sub Lord's in [cslSubLordSigAll])
     * also count toward the primary house (2.0 with supporting,
     * else 1.5), so a denying indication on the Star Lord alone no
     * longer wipes out a CSL that itself promises the house. The
     * -1.0 denial is reached only when no primary or supporting
     * house is signified at all; the floor tier is 0.5.
     */
    fun cslPromisePoints(
        primary: Set<Int>, supporting: Set<Int>, denying: Set<Int>,
        starLordSigAB: Set<Int>, starLordSigCD: Set<Int>,
        cslSigAll: Set<Int>, cslSubLordSigAll: Set<Int>
    ): Double {
        val primarySL = starLordSigAB.any { it in primary }
        val denialSL = starLordSigAB.any { it in denying }
        val suppSL = starLordSigAB.any { it in supporting } ||
            starLordSigCD.any { it in supporting }
        val primaryCsl = cslSigAll.any { it in primary } ||
            cslSubLordSigAll.any { it in primary }
        return when {
            primarySL && !denialSL -> 2.5
            primarySL -> 1.75
            primaryCsl && suppSL -> 2.0
            primaryCsl || (starLordSigAB.any { it in supporting } && !denialSL) -> 1.5
            suppSL || starLordSigCD.any { it in primary } -> 1.25
            denialSL -> -1.0
            else -> 0.5
        }
    }

    /**
     * SSL precision 0..2.0: full 2.0 only when the SSL signifies a
     * PRIMARY house at Level A/B; supporting (A/B) or primary/supporting
     * at C/D earns 0.5; denying at A/B earns 0.0. This is what makes
     * candidate seconds (SSL changes every ~15–45 s) score differently.
     */
    fun sslPrecisionPoints(
        primary: Set<Int>, supporting: Set<Int>, denying: Set<Int>,
        sslSigAB: Set<Int>, sslSigCD: Set<Int>
    ): Double {
        if (sslSigAB.any { it in primary }) return 2.0
        if (sslSigAB.any { it in denying }) return 0.0
        if (sslSigAB.any { it in supporting } ||
            sslSigCD.any { it in primary } ||
            sslSigCD.any { it in supporting }
        ) return 0.5
        return 0.0
    }

    /**
     * Level-weighted D-B-A-S 0..3.5 (Dasha 0.5, Bhukti/Antara/Sookshma
     * 1.0 each; owner 0.8.13 weights): per level, PRIMARY at A/B earns
     * the full value, supporting at A/B 0.65x, primary at C/D 0.4x,
     * supporting at C/D 0.25x — never full credit for Level C/D alone.
     * Bhukti/Antara earn a -0.5 penalty only when they signify a
     * denying house at A/B with no primary/supporting credit at A/B
     * and no primary at C/D; the component is floored at 0.
     * [lordSigAB]/[lordSigCD] are aligned with
     * [Dasha, Bhukti, Antara, Sookshma] (missing = empty).
     */
    fun dbasPoints(
        primary: Set<Int>, supporting: Set<Int>, denying: Set<Int>,
        lordSigAB: List<Set<Int>>, lordSigCD: List<Set<Int>>
    ): Double {
        val values = doubleArrayOf(0.5, 1.0, 1.0, 1.0)
        var sum = 0.0
        for (i in 0..3) {
            val ab = lordSigAB.getOrElse(i) { emptySet() }
            val cd = lordSigCD.getOrElse(i) { emptySet() }
            val v = values[i]
            val primaryAB = ab.any { it in primary }
            val supportingAB = ab.any { it in supporting }
            val primaryCD = cd.any { it in primary }
            sum += when {
                primaryAB -> v
                supportingAB -> v * 0.65
                primaryCD -> v * 0.4
                cd.any { it in supporting } -> v * 0.25
                else -> 0.0
            }
            if ((i == 1 || i == 2) && !primaryAB && !supportingAB && !primaryCD &&
                ab.any { it in denying }
            ) {
                sum -= 0.5
            }
        }
        return sum.coerceAtLeast(0.0)
    }

    /**
     * Full strict score for one positive event. Transit Sun/Moon are
     * the sidereal longitudes on the exact event date (noon, chart
     * zone); either body earns +1.0 when its Star Lord or Sub Lord
     * equals the candidate's primary CSL / CSL Star Lord / SSL, or the
     * running Bhukti-Antara (Sun) / Antara-Sookshma (Moon) lords.
     */
    fun strictEventScore(
        kindKey: String,
        cslStarLordSigAB: Set<Int>,
        cslStarLordSigCD: Set<Int>,
        sslSigAB: Set<Int>,
        sslSigCD: Set<Int>,
        chainLords: List<Graha>,
        lordSigAB: Map<Graha, Set<Int>>,
        lordSigCD: Map<Graha, Set<Int>>,
        transitSunLon: Double?,
        transitMoonLon: Double?,
        csl: Graha,
        cslStarLord: Graha,
        cslSubLord: Graha,
        ssl: Graha
    ): EventScoreBreakdown {
        val (primary, supporting, denying) = promiseSetsFor(kindKey)
        val cslPts = cslPromisePoints(
            primary, supporting, denying, cslStarLordSigAB, cslStarLordSigCD,
            cslSigAll = lordSigAB[csl].orEmpty() + lordSigCD[csl].orEmpty(),
            cslSubLordSigAll = lordSigAB[cslSubLord].orEmpty() + lordSigCD[cslSubLord].orEmpty()
        )
        val sslPts = sslPrecisionPoints(primary, supporting, denying, sslSigAB, sslSigCD)
        val abList = chainLords.map { lordSigAB[it].orEmpty() }
        val cdList = chainLords.map { lordSigCD[it].orEmpty() }
        val dbasPts = dbasPoints(primary, supporting, denying, abList, cdList)
        // Relaxed mismatch gate (owner 0.8.12): fail only when no
        // Dasha/Bhukti/Antara lord signifies the primary house at ANY
        // level (A-D), or when neither Bhukti nor Antara signifies
        // primary+supporting at any level (A-D).
        fun allLevels(i: Int): Set<Int> =
            abList.getOrElse(i) { emptySet() } + cdList.getOrElse(i) { emptySet() }
        val primarySupport = primary + supporting
        val mismatch =
            (0..2).none { i -> allLevels(i).any { it in primary } } ||
                listOf(1, 2).none { i -> allLevels(i).any { it in primarySupport } }

        var transitPts = 0.0
        val sunTargets = HashSet<Graha>().apply {
            add(csl); add(cslStarLord); add(ssl)
            chainLords.getOrNull(1)?.let { add(it) }
            chainLords.getOrNull(2)?.let { add(it) }
        }
        val moonTargets = HashSet<Graha>().apply {
            add(csl); add(cslStarLord); add(ssl)
            chainLords.getOrNull(2)?.let { add(it) }
            chainLords.getOrNull(3)?.let { add(it) }
        }
        if (transitSunLon != null) {
            val starLord = Nakshatra.lordOfStar(Nakshatra.starIndexOf(transitSunLon))
            val subLord = SubLordTable.subLordOf(transitSunLon).lord
            if (starLord in sunTargets || subLord in sunTargets) transitPts += 1.0
        }
        if (transitMoonLon != null) {
            val starLord = Nakshatra.lordOfStar(Nakshatra.starIndexOf(transitMoonLon))
            val subLord = SubLordTable.subLordOf(transitMoonLon).lord
            if (starLord in moonTargets || subLord in moonTargets) transitPts += 1.0
        }

        val total = (cslPts + sslPts + dbasPts + transitPts).coerceIn(0.0, 10.0)
        val deciding = decidingHouseFor(kindKey)
        val ord = ordinalEn(deciding)
        val reasonEn: String
        val reasonTa: String
        when {
            mismatch -> {
                reasonEn = "Bhukti/Antara do not signify the $ord house"
                reasonTa = "புக்தி/அந்தரம் ${deciding}ஆம் பாவத்தைக் குறிக்கவில்லை"
            }
            cslPts < 2.5 -> {
                reasonEn = "CSL star lord does not promise the $ord house"
                reasonTa = "CSL நட்சத்திர நாதன் ${deciding}ஆம் பாவத்தை உறுதி செய்யவில்லை"
            }
            sslPts < 2.0 -> {
                reasonEn = "SSL does not signify the $ord house at this exact second"
                reasonTa = "சரியான வினாடியில் SSL ${deciding}ஆம் பாவத்தைக் குறிக்கவில்லை"
            }
            transitPts < 2.0 -> {
                reasonEn = "Weak transit confirmation on the event date"
                reasonTa = "நிகழ்வு தேதியில் கோச்சார உறுதி பலவீனம்"
            }
            else -> {
                reasonEn = ""
                reasonTa = ""
            }
        }
        return EventScoreBreakdown(cslPts, sslPts, dbasPts, transitPts, total, mismatch, reasonEn, reasonTa)
    }

    /**
     * Scores one candidate birth instant for Mode B with the strict
     * owner-0.8.9 components (see [strictEventScore]). [siderealLonAt]
     * supplies event-date transit longitudes (Swiss Ephemeris on
     * device; synthetic in tests; null = no transit points).
     */
    fun evaluateEventCandidate(
        chart: ChartResult,
        events: List<LifeEvent>,
        settings: AstrologySettings,
        siderealLonAt: (Graha, Instant) -> Double? = { _, _ -> null }
    ): EventMatchList = run {
        // Level-aware signification maps: A/B (strong) vs C/D (weak).
        // Owner 0.8.13: a house with no A/B significators (empty house,
        // no occupants) promotes its C/D significators to strong level;
        // Rahu/Ketu also carry their natal Star Lord's significations
        // (node-agent rule).
        val sigAB = HashMap<Graha, MutableSet<Int>>()
        val sigCD = HashMap<Graha, MutableSet<Int>>()
        for (hs in KpSignificatorEngine.houseSignificators(chart)) {
            if (hs.levelA.isNotEmpty() || hs.levelB.isNotEmpty()) {
                for (g in hs.levelA + hs.levelB) {
                    sigAB.getOrPut(g) { mutableSetOf() }.add(hs.house)
                }
                for (g in hs.levelC + hs.levelD) {
                    sigCD.getOrPut(g) { mutableSetOf() }.add(hs.house)
                }
            } else {
                for (g in hs.levelC + hs.levelD) {
                    sigAB.getOrPut(g) { mutableSetOf() }.add(hs.house)
                }
            }
        }
        val nodeAgents = listOf(Graha.RAHU, Graha.KETU)
            .associateWith { chart.planet(it).starLord }
        val nodeSigAB = nodeAgents.mapValues { (_, agent) -> sigAB[agent].orEmpty().toSet() }
        val nodeSigCD = nodeAgents.mapValues { (_, agent) -> sigCD[agent].orEmpty().toSet() }
        for ((node, houses) in nodeSigAB) sigAB.getOrPut(node) { mutableSetOf() }.addAll(houses)
        for ((node, houses) in nodeSigCD) sigCD.getOrPut(node) { mutableSetOf() }.addAll(houses)
        val birth = chart.input.localDateTime.atZone(chart.input.zoneId).toInstant()
        val matches = events.map { event ->
            val deciding = decidingHouseFor(event.kindKey)
            val cuspLevels = RulingPlanets.levelsOf(
                chart.cuspsSidereal[deciding - 1]
            )
            val csl = cuspLevels.subLord
            // CSL promise evaluates the CSL planet's OWN natal Star
            // Lord (owner 0.8.12), not the cusp's Star Lord.
            val cslStarLord = chart.planet(csl).starLord
            val ssl = cuspLevels.subSubLord
            val eventInstant = event.date.atStartOfDay(chart.input.zoneId).toInstant()
            // 4 levels: Dasha-Bhukti-Antara-Sookshma.
            val chain = Vimshottari.runningChain(
                birth, chart.moon.siderealLon, eventInstant,
                levels = 4, yearDays = settings.yearDays
            )
            val chainLords = chain.map { it.lord }
            // Transit confirmation at noon of the exact event date.
            val transitInstant = event.date.atTime(12, 0).atZone(chart.input.zoneId).toInstant()
            val breakdown = strictEventScore(
                kindKey = event.kindKey,
                cslStarLordSigAB = sigAB[cslStarLord].orEmpty(),
                cslStarLordSigCD = sigCD[cslStarLord].orEmpty(),
                sslSigAB = sigAB[ssl].orEmpty(),
                sslSigCD = sigCD[ssl].orEmpty(),
                chainLords = chainLords,
                lordSigAB = sigAB,
                lordSigCD = sigCD,
                transitSunLon = siderealLonAt(Graha.SUN, transitInstant),
                transitMoonLon = siderealLonAt(Graha.MOON, transitInstant),
                csl = csl,
                cslStarLord = cslStarLord,
                cslSubLord = chart.planet(csl).subLord,
                ssl = ssl
            )
            val triggered = breakdown.total >= MATCH_THRESHOLD && !breakdown.mismatch
            val scored: Double
            val matched: Boolean
            if (event.negative) {
                scored = if (triggered) 0.0 else 2.0
                matched = !triggered
            } else {
                scored = breakdown.total
                matched = triggered
            }
            val chainTextEn = chain.joinToString("-") { it.lord.name(false) }
            val chainTextTa = chain.joinToString("-") { it.lord.name(true) }
            EventMatch(
                event = event,
                matches = matched,
                dbasLords = chainLords,
                cslSignifies = (sigAB[csl].orEmpty() + sigCD[csl].orEmpty()),
                csl = csl,
                ssl = ssl,
                score = scored,
                cslPoints = breakdown.cslPoints,
                sslPoints = breakdown.sslPoints,
                dbasPoints = breakdown.dbasPoints,
                transitPoints = breakdown.transitPoints,
                mismatch = breakdown.mismatch,
                reasonEn = breakdown.reasonEn,
                reasonTa = breakdown.reasonTa,
                noteEn = "Cusp $deciding CSL ${csl.name(false)} via ${cslStarLord.name(false)} " +
                    "${ptsText(breakdown.cslPoints)}/2.5 · SSL ${ssl.name(false)} " +
                    "${ptsText(breakdown.sslPoints)}/2 · DBAS $chainTextEn " +
                    "${ptsText(breakdown.dbasPoints)}/3.5 · Transit " +
                    "${ptsText(breakdown.transitPoints)}/2 = ${ptsText(breakdown.total)}/10" +
                    if (event.negative) {
                        if (triggered) " — triggers (negative anchor fails)" else " — absent (negative anchor holds)"
                    } else if (matched) {
                        " — ✓"
                    } else {
                        " — ✗"
                    },
                noteTa = "பாவம் $deciding CSL ${csl.name(true)} (நட்சத்திர நாதன் ${cslStarLord.name(true)}) " +
                    "${ptsText(breakdown.cslPoints)}/2.5 · SSL ${ssl.name(true)} " +
                    "${ptsText(breakdown.sslPoints)}/2 · DBAS $chainTextTa " +
                    "${ptsText(breakdown.dbasPoints)}/3.5 · கோச்சாரம் " +
                    "${ptsText(breakdown.transitPoints)}/2 = ${ptsText(breakdown.total)}/10" +
                    if (event.negative) {
                        if (triggered) " — தூண்டுகிறது (எதிர்மறை தோல்வி)" else " — இல்லை (எதிர்மறை நிறைவு)"
                    } else if (matched) {
                        " — ✓"
                    } else {
                        " — ✗"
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
        siderealLonAt: (Graha, Instant) -> Double? = { _, _ -> null },
        chartAt: (Instant) -> ChartResult?
    ): List<EventCandidate> {
        val scanned = ArrayList<EventCandidate>()
        var t = recorded.minusSeconds(15 * 60L)
        val end = recorded.plusSeconds(15 * 60L)
        while (!t.isAfter(end)) {
            val chart = chartAt(t)
            if (chart != null) {
                val eval = evaluateEventCandidate(chart, events, settings, siderealLonAt)
                // Negative anchors contribute at most 25% of the
                // positive-events maximum (owner 0.8.12).
                val posMatches = eval.matches.filter { !it.event.negative }
                val negScoreSum = eval.matches.filter { it.event.negative }.sumOf { it.score }
                val cappedTotal = posMatches.sumOf { it.score } +
                    if (posMatches.isEmpty()) negScoreSum
                    else minOf(negScoreSum, 0.25 * 10.0 * posMatches.size)
                scanned += EventCandidate(
                    birthInstant = t,
                    lagnaLevels = RulingPlanets.lagnaLevels(chart),
                    matches = eval.count,
                    perEvent = eval.matches,
                    totalScore = cappedTotal
                )
            }
            t = t.plusSeconds(5)
        }
        // Group consecutive samples with identical CSL/SSL + DBAS
        // evaluation into distinct windows (owner 0.7.5).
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
                evaluationSignature(cand) == evaluationSignature(p) &&
                !cand.birthInstant.isAfter(p.birthInstant.plusSeconds(10))
            if (!same) flushGroup()
            group += cand
            prev = cand
        }
        flushGroup()
        // Owner 0.8.14: merge same-signature windows that overlap or
        // nearly touch so each unique birth-time window appears once.
        val merged = mergeDuplicateWindows(windows)
        // Ranking (owner 0.8.16): how many of the entered life events the
        // candidate actually passes comes first, then the numeric score,
        // then closeness to the entered birth time. A 3/6 window can never
        // outrank a 5/6 window merely because its raw sum is higher.
        return merged
            .filter { it.totalScore > 0.0 || it.passedCount > 0 }
            .sortedWith(candidateRanking(recorded))
            .take(8)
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
        windowMinutes: Int,
        siderealLonAt: (Graha, Instant) -> Double? = { _, _ -> null }
    ): List<EventCandidate> {
        fun evaluateAt(t: Instant): EventCandidate? {
            val chart = chartAt(t) ?: return null
            val eval = evaluateEventCandidate(chart, events, settings, siderealLonAt)
            return EventCandidate(
                birthInstant = t,
                lagnaLevels = RulingPlanets.lagnaLevels(chart),
                matches = eval.count,
                perEvent = eval.matches,
                totalScore = eval.matches.sumOf { it.score }
            )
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
                    evaluationSignature(cand) == evaluationSignature(p) &&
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
        // Stage-1 cluster selection uses the same passed-events-first
        // order as the final ranking (owner 0.8.16), so a window with a
        // higher raw sum but fewer satisfied events is never refined at
        // another window's expense.
        val topClusters = windows1.sortedWith(candidateRanking(recorded)).take(3)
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
        // Owner 0.8.14: collapse same-signature overlapping windows
        // (refined and stage-1 windows of one cluster often coincide).
        val merged = mergeDuplicateWindows(
            (refined + windows1)
                .distinctBy { Triple(it.windowStart, it.windowEnd, it.totalScore) }
                .filter { it.totalScore > 0.0 }
        )
        // Final order (owner 0.8.16): passed events first, then the total
        // score, then closeness to the entered time.
        return merged.sortedWith(candidateRanking(recorded)).take(5)
    }
}

/** Whole seconds between two instants (file-private: used by the ranking). */
private fun absDurationSeconds(a: Instant, b: Instant): Long =
    kotlin.math.abs(a.epochSecond - b.epochSecond)
