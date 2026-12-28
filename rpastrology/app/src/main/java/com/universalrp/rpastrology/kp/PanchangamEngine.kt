package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.Ayanamsa
import com.universalrp.rpastrology.engine.SwissEphBridge
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.floor

/**
 * Panchangam (daily almanac) elements computed from sidereal Sun/Moon
 * longitudes and, where needed, the day's sunrise/sunset instants:
 * tithi, yoga, karana, weekday lord, hora, Rahu Kalam / Yamagandam /
 * Gulikai windows, the Panchapakshi bird system and the Avkahada basics
 * (varna, tatwa, nadi, gana) of a birth Moon.
 *
 * Sunrise/sunset themselves come from Swiss Ephemeris in the UI layer
 * (SwissEphBridge.riseTrans); this engine stays pure and testable.
 *
 * Panchapakshi follows the common Tamil tradition (table data per the
 * 1986 Tamil book Ninaitha Kaariyam Nichaya Vetri via iTrustDesk, bird
 * sequences and sub-period splits per the standard shastra exposition):
 * the day or night segment is split into five yamas, each yama into five
 * sub-periods weighted Eat 30 / Walk 36 / Rule 48 / Sleep 18 / Die 12 by
 * the segment's activity order, birds rotating in the segment sequence
 * that starts from the segment's ruling bird for the weekday.
 */
object PanchangamEngine {

    // ---------- Tithi / Yoga / Karana ----------

    data class Tithi(
        val index: Int, // 0..29 from the new moon
        val waxing: Boolean,
        val number: Int // 1..15 inside the paksha; 15 waning = Amavasya
    ) {
        val isAmavasya: Boolean get() = index == 29
        val isPurnima: Boolean get() = index == 14
    }

    fun tithi(sunSiderealLon: Double, moonSiderealLon: Double): Tithi {
        val elongation = AstroMath.normalize360(moonSiderealLon - sunSiderealLon)
        val idx = floor(elongation / 12.0).toInt().coerceIn(0, 29)
        return Tithi(index = idx, waxing = idx < 15, number = idx % 15 + 1)
    }

    /** Yoga index 0..26 from (Sun + Moon) / (360/27). */
    fun yogaIndex(sunSiderealLon: Double, moonSiderealLon: Double): Int {
        val sum = AstroMath.normalize360(sunSiderealLon + moonSiderealLon)
        return floor(sum / (360.0 / 27.0)).toInt().coerceIn(0, 26)
    }

    /**
     * Karana index 0..59 from elongation / 6. Index 0 is Kimstughna,
     * 1..56 the seven movable karanas cycling, 57 Shakuni, 58 Chatushpada,
     * 59 Naga.
     */
    fun karanaIndex(sunSiderealLon: Double, moonSiderealLon: Double): Int {
        val elongation = AstroMath.normalize360(moonSiderealLon - sunSiderealLon)
        return floor(elongation / 6.0).toInt().coerceIn(0, 59)
    }

    val YOGA_EN = listOf(
        "Vishkumbha", "Preeti", "Ayushman", "Saubhagya", "Shobhana", "Atiganda",
        "Sukarma", "Dhriti", "Shula", "Ganda", "Vriddhi", "Dhruva", "Vyaghata",
        "Harshana", "Vajra", "Siddhi", "Vyatipata", "Variyan", "Parigha", "Shiva",
        "Siddha", "Sadhya", "Shubha", "Shukla", "Brahma", "Indra", "Vaidhriti"
    )
    val YOGA_TA = listOf(
        "விஷ்கும்பம்", "ப்ரீதி", "ஆயுஷ்மான்", "சௌபாக்யம்", "சோபனம்", "அதிகண்டம்",
        "சுகர்மம்", "திருதி", "சூலம்", "கண்டம்", "விருத்தி", "துருவம்", "வியாகாதம்",
        "ஹர்ஷணம்", "வஜ்ரம்", "சித்தி", "வியதீபாதம்", "வரியன்", "பரிகம்", "சிவம்",
        "சித்தம்", "சாத்தியம்", "சுபம்", "சுக்லம்", "பிரம்மம்", "இந்திரம்", "வைதிருதி"
    )

    val KARANA_EN = listOf(
        "Kimstughna", "Bava", "Balava", "Kaulava", "Taitila", "Gara",
        "Vanija", "Vishti", "Shakuni", "Chatushpada", "Naga"
    )
    val KARANA_TA = listOf(
        "கிம்ஸ்துக்னம்", "பவம்", "பாலவம்", "கௌலவம்", "தைதிலம்", "கரஜை",
        "வணிகம்", "விஷ்டி", "சகுனி", "சதுஷ்பதம்", "நாகம்"
    )

    /** Name key into KARANA_EN/TA for a karana index 0..59. */
    fun karanaNameIndex(index: Int): Int = when {
        index == 0 -> 0
        index == 57 -> 8
        index == 58 -> 9
        index == 59 -> 10
        else -> 1 + ((index - 1) % 7)
    }

    val TITHI_EN = listOf(
        "Pratipada", "Dwitiya", "Tritiya", "Chaturthi", "Panchami", "Shashthi",
        "Saptami", "Ashtami", "Navami", "Dashami", "Ekadashi", "Dwadashi",
        "Trayodashi", "Chaturdashi", "Purnima"
    )
    val TITHI_TA = listOf(
        "பிரதமை", "துவிதியை", "திருதியை", "சதுர்த்தி", "பஞ்சமி", "சஷ்டி",
        "சப்தமி", "அஷ்டமி", "நவமி", "தசமி", "ஏகாதசி", "துவாதசி",
        "திரயோதசி", "சதுர்த்தசி", "பூர்ணிமை"
    )

    val AMAVASYA_EN = "Amavasya"
    val AMAVASYA_TA = "அமாவாசை"

    fun tithiName(t: Tithi, tamil: Boolean): String {
        if (tamil) {
            return if (t.isAmavasya) AMAVASYA_TA else TITHI_TA[t.number - 1]
        }
        return if (t.isAmavasya) AMAVASYA_EN else TITHI_EN[t.number - 1]
    }

    fun yogaName(index: Int, tamil: Boolean): String = if (tamil) YOGA_TA[index] else YOGA_EN[index]

    /**
     * Full localized tithi name from a 0-based tithi index
     * (owner 0.8.1): e.g. idx 17 -> "Krishna Tritiya" / "தேய் திருதியை",
     * idx 14 -> "Purnima", idx 29 -> Amavasya. Never a raw number.
     */
    fun tithiFullLabel(tithiIndex: Int, tamil: Boolean): String {
        val idx = ((tithiIndex % 30) + 30) % 30
        val waxing = idx < 15
        val number = idx % 15 + 1
        return when {
            idx == 29 -> if (tamil) AMAVASYA_TA else AMAVASYA_EN
            idx == 14 -> if (tamil) TITHI_TA[14] else TITHI_EN[14]
            tamil -> (if (waxing) "வளர் " else "தேய் ") + TITHI_TA[number - 1]
            else -> (if (waxing) "Shukla " else "Krishna ") + TITHI_EN[number - 1]
        }
    }

    fun karanaName(index: Int, tamil: Boolean): String {
        val k = karanaNameIndex(index)
        return if (tamil) KARANA_TA[k] else KARANA_EN[k]
    }

    /**
     * Short tithi label for result cards: "Panchami (K)" /
     * "பஞ்சமி (தேய்)" — name from [tithiName] plus a paksha marker
     * (S = Shukla, K = Krishna). [tithiIndex] is 0-based (0..29).
     */
    fun tithiShortLabel(tithiIndex: Int, tamil: Boolean): String {
        val idx = ((tithiIndex % 30) + 30) % 30
        val t = Tithi(index = idx, waxing = idx < 15, number = idx % 15 + 1)
        val marker = if (tamil) {
            if (t.waxing) "(வளர்)" else "(தேய்)"
        } else {
            if (t.waxing) "(S)" else "(K)"
        }
        return "${tithiName(t, tamil)} $marker"
    }

    // ---------- Sunrise/sunset around a local date (Shadbala Kala Bala) ----------

    /** Sunrise/sunset instants around local midnight of a date. */
    data class DaySunTimes(
        val prevSunset: Instant?,
        val sunrise: Instant?,
        val sunset: Instant?,
        val nextSunrise: Instant?
    )

    private fun jdToInstant(jd: Double): Instant? =
        if (jd > 0.0) Instant.ofEpochMilli(Math.round((jd - 2440587.5) * 86_400_000.0)) else null

    /**
     * Sunrise/sunset/next-sunrise around local midnight of [date] via
     * Swiss Ephemeris — the single source used by the on-screen
     * Shadbala, the Details PDF and the AI dossier, so their Kala
     * Bala (and therefore the totals) always match identically.
     */
    fun sunTimesForDay(date: LocalDate, zone: ZoneId, lat: Double, lon: Double): DaySunTimes {
        val jdMidnight = AstroMath.juldayUt(date.atStartOfDay(), zone)
        val prevSunset = jdToInstant(
            SwissEphBridge.riseTrans(jdMidnight - 1.1, lon, lat, SwissEphBridge.SE_CALC_SET)
        )
        val sunriseJd = SwissEphBridge.riseTrans(jdMidnight - 0.25, lon, lat, SwissEphBridge.SE_CALC_RISE)
        val sunrise = jdToInstant(sunriseJd)
        val sunset = if (sunriseJd > 0.0) {
            jdToInstant(SwissEphBridge.riseTrans(sunriseJd + 0.02, lon, lat, SwissEphBridge.SE_CALC_SET))
        } else null
        val nextSunrise = if (sunset != null) {
            val sunsetJd = sunset.toEpochMilli() / 86_400_000.0 + 2440587.5
            jdToInstant(SwissEphBridge.riseTrans(sunsetJd + 0.02, lon, lat, SwissEphBridge.SE_CALC_RISE))
        } else null
        return DaySunTimes(prevSunset, sunrise, sunset, nextSunrise)
    }

    // ---------- Weekday lord and Hora ----------

    fun weekdayLord(day: DayOfWeek): Graha = when (day) {
        DayOfWeek.MONDAY -> Graha.MOON
        DayOfWeek.TUESDAY -> Graha.MARS
        DayOfWeek.WEDNESDAY -> Graha.MERCURY
        DayOfWeek.THURSDAY -> Graha.JUPITER
        DayOfWeek.FRIDAY -> Graha.VENUS
        DayOfWeek.SATURDAY -> Graha.SATURN
        DayOfWeek.SUNDAY -> Graha.SUN
    }

    // Chaldean hora order (owner 0.8.12): Sun, Venus, Mercury, Moon,
    // Saturn, Jupiter, Mars — NOT weekday order.
    private val HORA_CYCLE = listOf(
        Graha.SUN, Graha.VENUS, Graha.MERCURY, Graha.MOON,
        Graha.SATURN, Graha.JUPITER, Graha.MARS
    )

    /**
     * Hora lord at [at]. Horas are twelfths of the day segment by day and
     * of the night segment by night; the first hora of the day belongs to
     * the weekday lord and the Chaldean cycle Sun, Venus, Mercury, Moon,
     * Saturn, Jupiter, Mars repeats without break. An [at] before
     * sunrise belongs to the PREVIOUS Vedic weekday's night segment
     * (owner 0.8.13).
     */
    fun horaLordAt(sunrise: Instant, sunset: Instant, nextSunrise: Instant, at: Instant, weekdayAtSunrise: DayOfWeek): Graha {
        // Pre-sunrise (owner 0.8.13): [at] still belongs to the PREVIOUS
        // Vedic day's night segment [prevSunset, sunrise), approximated
        // as today's sunset shifted back 24 h; night horas 13+ are
        // counted from the previous weekday's lord.
        val (startWeekday, count) = when {
            at.isBefore(sunrise) -> {
                val prevSunset = sunset.minusSeconds(86400L)
                val nightMs = (sunrise.toEpochMilli() - prevSunset.toEpochMilli()).coerceAtLeast(1L)
                val elapsed = (at.toEpochMilli() - prevSunset.toEpochMilli()).coerceAtLeast(0L)
                weekdayAtSunrise.minus(1) to
                    (12 + floor(elapsed.toDouble() / nightMs * 12.0).toInt().coerceIn(0, 11))
            }
            !at.isBefore(sunset) -> {
                val nightMs = (nextSunrise.toEpochMilli() - sunset.toEpochMilli()).coerceAtLeast(1L)
                val elapsed = (at.toEpochMilli() - sunset.toEpochMilli()).coerceAtLeast(0L)
                weekdayAtSunrise to 12 + floor(elapsed.toDouble() / nightMs * 12.0).toInt()
            }
            else -> {
                val dayMs = (sunset.toEpochMilli() - sunrise.toEpochMilli()).coerceAtLeast(1L)
                val elapsed = (at.toEpochMilli() - sunrise.toEpochMilli()).coerceAtLeast(0L)
                weekdayAtSunrise to floor(elapsed.toDouble() / dayMs * 12.0).toInt()
            }
        }
        val startIdx = HORA_CYCLE.indexOf(weekdayLord(startWeekday))
        return HORA_CYCLE[((startIdx + count) % 7 + 7) % 7]
    }

    // ---------- Rahu Kalam / Yamagandam / Gulikai ----------

    enum class KalamKind { RAHU_KALAM, YAMAGANDAM, GULIKAI }

    // Segment-of-day (1..8 of the daylight) tables, the universally
    // printed Tamil panchangam values; keyed by weekday at sunrise.
    private fun kalamSegment(kind: KalamKind, day: DayOfWeek): Int = when (kind) {
        KalamKind.RAHU_KALAM -> when (day) {
            DayOfWeek.MONDAY -> 2; DayOfWeek.TUESDAY -> 7; DayOfWeek.WEDNESDAY -> 5
            DayOfWeek.THURSDAY -> 6; DayOfWeek.FRIDAY -> 4; DayOfWeek.SATURDAY -> 3
            DayOfWeek.SUNDAY -> 8
        }
        KalamKind.YAMAGANDAM -> when (day) {
            DayOfWeek.SUNDAY -> 5; DayOfWeek.MONDAY -> 4; DayOfWeek.TUESDAY -> 3
            DayOfWeek.WEDNESDAY -> 2; DayOfWeek.THURSDAY -> 1; DayOfWeek.FRIDAY -> 7
            DayOfWeek.SATURDAY -> 6
        }
        KalamKind.GULIKAI -> when (day) {
            DayOfWeek.SUNDAY -> 7; DayOfWeek.MONDAY -> 6; DayOfWeek.TUESDAY -> 5
            DayOfWeek.WEDNESDAY -> 4; DayOfWeek.THURSDAY -> 3; DayOfWeek.FRIDAY -> 2
            DayOfWeek.SATURDAY -> 1
        }
    }

    /** [start, end) window of a kalam inside the daylight segment. */
    fun kalamWindow(kind: KalamKind, weekdayAtSunrise: DayOfWeek, sunrise: Instant, sunset: Instant): Pair<Instant, Instant> {
        val seg = kalamSegment(kind, weekdayAtSunrise)
        val dayMs = (sunset.toEpochMilli() - sunrise.toEpochMilli()).coerceAtLeast(1L)
        val segMs = dayMs / 8.0
        val startMs = sunrise.toEpochMilli() + Math.round((seg - 1) * segMs)
        val endMs = sunrise.toEpochMilli() + Math.round(seg * segMs)
        return Instant.ofEpochMilli(startMs) to Instant.ofEpochMilli(endMs)
    }

    // ---------- Panchapakshi ----------

    enum class PakshiBird(val en: String, val ta: String) {
        VULTURE("Vulture", "வல்லூறு"),
        OWL("Owl", "ஆந்தை"),
        CROW("Crow", "காகம்"),
        COCK("Cock", "சேவல்"),
        PEACOCK("Peacock", "மயில்");

        fun name(tamil: Boolean): String = if (tamil) ta else en
    }

    enum class PakshiActivity(val en: String, val ta: String, val minutes: Int) {
        EAT("Eat", "ஊண் (உண்ணுதல்)", 30),
        WALK("Walk", "நடை", 36),
        RULE("Rule", "அரசு", 48),
        SLEEP("Sleep", "துயில்", 18),
        DIE("Die", "சாவு", 12);

        fun name(tamil: Boolean): String = if (tamil) ta else en
    }

    /** Bird of the birth star (starIndex 0..26), Tamil book table. */
    fun birdOfStar(starIndex: Int): PakshiBird = when (starIndex.coerceIn(0, 26)) {
        in 0..4 -> PakshiBird.VULTURE
        in 5..10 -> PakshiBird.OWL
        in 11..15 -> PakshiBird.CROW
        in 16..20 -> PakshiBird.COCK
        else -> PakshiBird.PEACOCK
    }

    /** Padupakshi (resting) weekdays of a bird, by the current paksha. */
    fun isPadupakshi(bird: PakshiBird, weekday: DayOfWeek, waxing: Boolean): Boolean {
        val days = when (bird) {
            PakshiBird.VULTURE -> if (waxing) setOf(DayOfWeek.THURSDAY, DayOfWeek.SATURDAY) else setOf(DayOfWeek.TUESDAY)
            PakshiBird.OWL -> if (waxing) setOf(DayOfWeek.SUNDAY, DayOfWeek.FRIDAY) else setOf(DayOfWeek.MONDAY)
            PakshiBird.CROW -> if (waxing) setOf(DayOfWeek.MONDAY) else setOf(DayOfWeek.SUNDAY)
            PakshiBird.COCK -> if (waxing) setOf(DayOfWeek.TUESDAY) else setOf(DayOfWeek.THURSDAY, DayOfWeek.SATURDAY)
            PakshiBird.PEACOCK -> if (waxing) setOf(DayOfWeek.WEDNESDAY) else setOf(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        }
        return weekday in days
    }

    /** Segment ruling bird by weekday; returns [waxDay, waxNight, wanDay, wanNight] selector index. */
    fun segmentRulingBird(weekday: DayOfWeek, waxing: Boolean, isDay: Boolean): PakshiBird {
        val row = when (weekday) {
            DayOfWeek.SUNDAY -> arrayOf(PakshiBird.VULTURE, PakshiBird.CROW, PakshiBird.COCK, PakshiBird.CROW)
            DayOfWeek.MONDAY -> arrayOf(PakshiBird.OWL, PakshiBird.COCK, PakshiBird.OWL, PakshiBird.VULTURE)
            DayOfWeek.TUESDAY -> arrayOf(PakshiBird.VULTURE, PakshiBird.CROW, PakshiBird.COCK, PakshiBird.CROW)
            DayOfWeek.WEDNESDAY -> arrayOf(PakshiBird.OWL, PakshiBird.COCK, PakshiBird.OWL, PakshiBird.VULTURE)
            DayOfWeek.THURSDAY -> arrayOf(PakshiBird.CROW, PakshiBird.PEACOCK, PakshiBird.PEACOCK, PakshiBird.COCK)
            DayOfWeek.FRIDAY -> arrayOf(PakshiBird.COCK, PakshiBird.VULTURE, PakshiBird.CROW, PakshiBird.OWL)
            DayOfWeek.SATURDAY -> arrayOf(PakshiBird.PEACOCK, PakshiBird.OWL, PakshiBird.VULTURE, PakshiBird.PEACOCK)
        }
        val idx = when {
            waxing && isDay -> 0
            waxing && !isDay -> 1
            !waxing && isDay -> 2
            else -> 3
        }
        return row[idx]
    }

    /** Cyclic bird sequence of a segment (starts at Vulture by convention). */
    fun birdSequence(waxing: Boolean, isDay: Boolean): List<PakshiBird> = when {
        waxing && isDay -> listOf(PakshiBird.VULTURE, PakshiBird.OWL, PakshiBird.CROW, PakshiBird.COCK, PakshiBird.PEACOCK)
        waxing && !isDay -> listOf(PakshiBird.VULTURE, PakshiBird.PEACOCK, PakshiBird.COCK, PakshiBird.CROW, PakshiBird.OWL)
        !waxing && isDay -> listOf(PakshiBird.VULTURE, PakshiBird.CROW, PakshiBird.PEACOCK, PakshiBird.OWL, PakshiBird.COCK)
        else -> listOf(PakshiBird.VULTURE, PakshiBird.COCK, PakshiBird.OWL, PakshiBird.PEACOCK, PakshiBird.CROW)
    }

    /** Activity order of the five sub-slots inside a yama, by segment. */
    fun activityOrder(waxing: Boolean, isDay: Boolean): List<PakshiActivity> = when {
        waxing && isDay -> listOf(PakshiActivity.EAT, PakshiActivity.WALK, PakshiActivity.RULE, PakshiActivity.SLEEP, PakshiActivity.DIE)
        waxing && !isDay -> listOf(PakshiActivity.EAT, PakshiActivity.RULE, PakshiActivity.DIE, PakshiActivity.WALK, PakshiActivity.SLEEP)
        !waxing && isDay -> listOf(PakshiActivity.EAT, PakshiActivity.DIE, PakshiActivity.SLEEP, PakshiActivity.RULE, PakshiActivity.WALK)
        else -> listOf(PakshiActivity.EAT, PakshiActivity.SLEEP, PakshiActivity.WALK, PakshiActivity.DIE, PakshiActivity.RULE)
    }

    data class PakshiState(
        val bird: PakshiBird,
        val activity: PakshiActivity,
        val isPadupakshi: Boolean,
        val yamaIndex: Int,
        val rulingBirdOfYama: PakshiBird,
        val activeBirdNow: PakshiBird,
        val activeActivityNow: PakshiActivity,
        val nativeActiveNow: Boolean
    )

    /**
     * The native bird's state inside the current day/night segment.
     * [segmentFraction] is 0..1 through the segment (sunrise-to-sunset by
     * day, sunset-to-next-sunrise by night). The segment splits into five
     * yamas; inside a yama the five sub-periods (weights 30/36/48/18/12
     * minutes in the segment's activity order) rotate through the birds
     * starting from the yama's ruling bird. [PakshiState.activity] is the
     * activity the native bird performs in its sub-period of this yama;
     * [PakshiState.activeActivityNow] is what the currently active bird
     * is doing right now.
     */
    fun pakshiState(bird: PakshiBird, weekday: DayOfWeek, waxing: Boolean, isDay: Boolean, segmentFraction: Double): PakshiState {
        val frac = segmentFraction.coerceIn(0.0, 0.999999)
        val seq = birdSequence(waxing, isDay)
        val order = activityOrder(waxing, isDay)
        val ruling = segmentRulingBird(weekday, waxing, isDay)
        val idxR = seq.indexOf(ruling)
        val idxN = seq.indexOf(bird)
        val yama = floor(frac * 5.0).toInt().coerceIn(0, 4)
        val yamaFrac = frac * 5.0 - yama
        var acc = 0.0
        var slot = 4
        for (s in 0..4) {
            acc += order[s].minutes / 144.0
            if (yamaFrac < acc) {
                slot = s
                break
            }
        }
        val sNative = ((idxN - idxR - yama) % 5 + 5) % 5
        return PakshiState(
            bird = bird,
            activity = order[sNative],
            isPadupakshi = isPadupakshi(bird, weekday, waxing),
            yamaIndex = yama,
            rulingBirdOfYama = seq[(idxR + yama) % 5],
            activeBirdNow = seq[(idxR + yama + slot) % 5],
            activeActivityNow = order[slot],
            nativeActiveNow = slot == sNative
        )
    }

    // ---------- Avkahada basics ----------

    enum class Varna(val en: String, val ta: String) {
        KSHATRIYA("Kshatriya", "க்ஷத்திரியர்"),
        VAISHYA("Vaishya", "வைசியர்"),
        SHUDRA("Shudra", "சூத்திரர்"),
        BRAHMIN("Brahmin", "பிராமணர்");

        fun name(tamil: Boolean): String = if (tamil) ta else en
    }

    enum class Tatwa(val en: String, val ta: String) {
        FIRE("Fire", "நெருப்பு"),
        EARTH("Earth", "நிலம்"),
        AIR("Air", "காற்று"),
        WATER("Water", "நீர்");

        fun name(tamil: Boolean): String = if (tamil) ta else en
    }

    enum class NadiType(val en: String, val ta: String) {
        ADI("Adi", "ஆதி"),
        MADHYA("Madhya", "மத்தியம்"),
        ANTYA("Antya", "அந்தியம்");

        fun name(tamil: Boolean): String = if (tamil) ta else en
    }

    enum class GanaType(val en: String, val ta: String) {
        DEVA("Deva", "தேவ கணம்"),
        MANUSHYA("Manushya", "மானுட கணம்"),
        RAKSHASA("Rakshasa", "அரக்க கணம்");

        fun name(tamil: Boolean): String = if (tamil) ta else en
    }

    private fun elementOfSign(signIndex: Int): Tatwa = when (((signIndex % 4) + 4) % 4) {
        0 -> Tatwa.FIRE
        1 -> Tatwa.EARTH
        2 -> Tatwa.AIR
        else -> Tatwa.WATER
    }

    fun varnaOfSign(signIndex: Int): Varna = when (elementOfSign(signIndex)) {
        Tatwa.FIRE -> Varna.KSHATRIYA
        Tatwa.EARTH -> Varna.VAISHYA
        Tatwa.AIR -> Varna.SHUDRA
        Tatwa.WATER -> Varna.BRAHMIN
    }

    fun tatwaOfSign(signIndex: Int): Tatwa = elementOfSign(signIndex)

    /** Nadi by sign quality: movable Adi, fixed Madhya, dual Antya. */
    fun nadiOfSign(signIndex: Int): NadiType = when (((signIndex % 3) + 3) % 3) {
        0 -> NadiType.ADI
        1 -> NadiType.MADHYA
        else -> NadiType.ANTYA
    }

    // Standard star-gana table (porutham): indices 0..26.
    private val GANA_BY_STAR: List<GanaType> = listOf(
        GanaType.DEVA, // Ashwini
        GanaType.MANUSHYA, // Bharani
        GanaType.RAKSHASA, // Krittika
        GanaType.MANUSHYA, // Rohini
        GanaType.DEVA, // Mrigashira
        GanaType.MANUSHYA, // Ardra
        GanaType.DEVA, // Punarvasu
        GanaType.DEVA, // Pushya
        GanaType.RAKSHASA, // Ashlesha
        GanaType.RAKSHASA, // Magha
        GanaType.MANUSHYA, // Purva Phalguni
        GanaType.MANUSHYA, // Uttara Phalguni
        GanaType.DEVA, // Hasta
        GanaType.RAKSHASA, // Chitra
        GanaType.DEVA, // Swati
        GanaType.DEVA, // Vishakha
        GanaType.MANUSHYA, // Anuradha
        GanaType.RAKSHASA, // Jyeshtha
        GanaType.RAKSHASA, // Mula
        GanaType.MANUSHYA, // Purva Ashadha
        GanaType.MANUSHYA, // Uttara Ashadha
        GanaType.DEVA, // Shravana
        GanaType.RAKSHASA, // Dhanishta
        GanaType.RAKSHASA, // Shatabhisha
        GanaType.MANUSHYA, // Purva Bhadrapada
        GanaType.MANUSHYA, // Uttara Bhadrapada
        GanaType.DEVA // Revati
    )

    fun ganaOfStar(starIndex: Int): GanaType = GANA_BY_STAR[starIndex.coerceIn(0, 26)]

    data class Avkahada(val varna: Varna, val tatwa: Tatwa, val nadi: NadiType, val gana: GanaType)

    /** Avkahada basics from the birth Moon's sign and star. */
    fun avkahada(moonSignIndex: Int, moonStarIndex: Int): Avkahada = Avkahada(
        varna = varnaOfSign(moonSignIndex),
        tatwa = tatwaOfSign(moonSignIndex),
        nadi = nadiOfSign(moonSignIndex),
        gana = ganaOfStar(moonStarIndex)
    )

    // ---------- Full hora list, tithi/yoga lords, devatas, Tamil year ----------

    data class HoraSlot(val index: Int, val lord: Graha, val start: Instant, val end: Instant)

    /**
     * The 24 hora slots of one sunrise-to-sunrise cycle: 12 day horas
     * (twelfths of daylight) then 12 night horas (twelfths of the night),
     * lords cycling in Chaldean order Sun, Venus, Mercury, Moon, Saturn, Jupiter, Mars
     * starting from the weekday lord at sunrise.
     */
    fun horas(
        sunrise: Instant, sunset: Instant, nextSunrise: Instant,
        weekdayAtSunrise: DayOfWeek
    ): List<HoraSlot> {
        val startIdx = HORA_CYCLE.indexOf(weekdayLord(weekdayAtSunrise))
        val dayMs = (sunset.toEpochMilli() - sunrise.toEpochMilli()).coerceAtLeast(1L)
        val nightMs = (nextSunrise.toEpochMilli() - sunset.toEpochMilli()).coerceAtLeast(1L)
        val out = ArrayList<HoraSlot>(24)
        for (i in 0 until 24) {
            val lord = HORA_CYCLE[(startIdx + i) % 7]
            val (sMs, eMs) = if (i < 12) {
                val segMs = dayMs / 12.0
                val base = sunrise.toEpochMilli()
                (Math.round(base + i * segMs)) to (Math.round(base + (i + 1) * segMs))
            } else {
                val segMs = nightMs / 12.0
                val base = sunset.toEpochMilli()
                val j = i - 12
                (Math.round(base + j * segMs)) to (Math.round(base + (j + 1) * segMs))
            }
            out += HoraSlot(i, lord, Instant.ofEpochMilli(sMs), Instant.ofEpochMilli(eMs))
        }
        return out
    }

    // 8-planet tithi-lord cycle (owner 0.8.12): Sun, Moon, Mars,
    // Mercury, Jupiter, Venus, Saturn, Rahu.
    private val TITHI_LORDS: List<Graha> = listOf(
        Graha.SUN, Graha.MOON, Graha.MARS, Graha.MERCURY,
        Graha.JUPITER, Graha.VENUS, Graha.SATURN, Graha.RAHU
    )

    /**
     * Tithi lord: 15-tithi paksha cycle over the 8 planets above;
     * index 29 (Amavasya) is Rahu's own.
     */
    fun tithiLord(tithiIndex: Int): Graha {
        val idx = ((tithiIndex % 30) + 30) % 30
        if (idx == 29) return Graha.RAHU
        return TITHI_LORDS[(idx % 15) % 8]
    }

    /** Yoga lord follows the Saturn-first Vimshottari sequence (owner 0.8.12). */
    fun yogaLord(yogaIndex: Int): Graha =
        listOf(
            Graha.SATURN, Graha.MERCURY, Graha.KETU, Graha.VENUS, Graha.SUN,
            Graha.MOON, Graha.MARS, Graha.RAHU, Graha.JUPITER
        )[((yogaIndex % 9) + 9) % 9]

    val NAKSHATRA_DEVATA_EN: List<String> = listOf(
        "Ashwini Kumaras", "Yama", "Agni", "Brahma", "Soma", "Rudra",
        "Aditi", "Brihaspati", "Sarpas", "Pitris", "Bhaga", "Aryaman",
        "Savita", "Tvashtha", "Vayu", "Indra–Agni", "Mitra", "Indra",
        "Nirriti", "Varuna", "Vishvadevas", "Vishnu", "Vasus", "Varuna",
        "Ajaikapada", "Ahirbudhnya", "Pushan"
    )
    val NAKSHATRA_DEVATA_TA: List<String> = listOf(
        "அசுவினி குமாரர்கள்", "யமன்", "அக்னி", "பிரம்மன்", "சோமன்", "உருத்திரன்",
        "அதிதி", "பிரகஸ்பதி", "சர்ப்பங்கள்", "பித்ருக்கள்", "பகன்", "அரியமன்",
        "சவிதா", "துவஷ்டா", "வாயு", "இந்திரன்-அக்னி", "மித்திரன்", "இந்திரன்",
        "நிருதி", "வருணன்", "விசுவ தேவர்கள்", "விஷ்ணு", "வசுக்கள்", "வருணன்",
        "ஆஜகபாதன்", "அகிபுத்னியன்", "பூஷன்"
    )

    fun nakshatraDevataName(starIndex: Int, tamil: Boolean): String =
        (if (tamil) NAKSHATRA_DEVATA_TA else NAKSHATRA_DEVATA_EN)[starIndex.coerceIn(0, 26)]

    // 60-year Jovian cycle; index 0 = Prabhava (Tamil year from Apr 1987).
    val TAMIL_YEAR_EN: List<String> = listOf(
        "Prabhava", "Vibhava", "Shukla", "Pramoduta", "Prajotpatti", "Angirasa",
        "Srimukha", "Bhava", "Yuva", "Dhatu", "Ishvara", "Bahudhanya",
        "Pramathi", "Vikrama", "Vishu", "Chitrabhanu", "Subhanu", "Tarana",
        "Parthiva", "Vyaya", "Sarvajit", "Sarvadhari", "Virodhi", "Vikriti",
        "Kara", "Nandana", "Vijaya", "Jaya", "Manmatha", "Durmukhi",
        "Hevilambi", "Vilambi", "Vikari", "Sarvari", "Plava", "Subhakrit",
        "Sobhakrit", "Krodhi", "Vishvavasu", "Parabhava", "Plavanga", "Kilaka",
        "Saumya", "Sadharana", "Virodhikrit", "Paridhavi", "Pramadhicha",
        "Ananda", "Rakshasa", "Nala", "Pingala", "Kalayukti", "Siddharthi",
        "Raudri", "Durmati", "Dundubhi", "Rudhirodgari", "Raktakshi",
        "Krodhana", "Akshaya"
    )
    val TAMIL_YEAR_TA: List<String> = listOf(
        "பிரபவ", "விபவ", "சுக்ல", "பிரமோதூத", "பிரஜோத்பத்தி", "அங்கீரச",
        "ஸ்ரீமுக", "பவ", "யுவ", "தாது", "ஈசுவர", "பகுதானிய",
        "பிரமாதி", "விக்கிரம", "விஷு", "சித்திரபானு", "சுபானு", "தாரண",
        "பார்த்திவ", "வியய", "சர்வஜித்", "சர்வதாரி", "விரோதி", "விக்ருதி",
        "கர", "நந்தன", "விஜய", "ஜய", "மன்மத", "துர்முகி",
        "ஹேவிளம்பி", "விளம்பி", "விகாரி", "சார்வரி", "பிலவ", "சுபகிருது",
        "சோபகிருது", "குரோதி", "விசுவாவசு", "பராபவ", "பிலவங்க", "கீலக",
        "சௌமிய", "சாதாரண", "விரோதிகிருது", "பரிதாவி", "பிரமாதீச",
        "ஆனந்த", "ராட்சச", "நள", "பிங்கள", "காளயுக்தி", "சித்தார்த்தி",
        "ரௌத்திரி", "துர்மதி", "துந்துபி", "ருத்திரோத்காரி", "ரத்தாட்சி",
        "குரோதன", "அட்சய"
    )

    /**
     * Tamil year name for [date]: the year runs from mid-April (Sun's
     * sidereal Aries entry, approximated as Apr 14) to the next April.
     */
    fun tamilYearName(date: LocalDate, tamil: Boolean): String {
        val startYear = if (date.monthValue > 4 || (date.monthValue == 4 && date.dayOfMonth >= 14)) {
            date.year
        } else {
            date.year - 1
        }
        val idx = (((startYear - 1987) % 60) + 60) % 60
        return (if (tamil) TAMIL_YEAR_TA else TAMIL_YEAR_EN)[idx]
    }

    /** Tamil solar months by the Sun's sidereal sign (0 = Chithirai). */
    val TAMIL_MONTH_EN: List<String> = listOf(
        "Chithirai", "Vaikasi", "Aani", "Aadi", "Aavani", "Purattasi",
        "Ippasi", "Karthigai", "Margazhi", "Thai", "Maasi", "Panguni"
    )
    val TAMIL_MONTH_TA: List<String> = listOf(
        "சித்திரை", "வைகாசி", "ஆனி", "ஆடி", "ஆவணி", "புரட்டாசி",
        "ஐப்பசி", "கார்த்திகை", "மார்கழி", "தை", "மாசி", "பங்குனி"
    )

    fun tamilMonthName(sunSignIndex: Int, tamil: Boolean): String =
        (if (tamil) TAMIL_MONTH_TA else TAMIL_MONTH_EN)[sunSignIndex.coerceIn(0, 11)]

    /** Tamil season (peruthu) by Sun-sign month: month pairs. */
    fun seasonName(sunSignIndex: Int, tamil: Boolean): String {
        val seasonIdx = sunSignIndex.coerceIn(0, 11) / 2
        return if (tamil) {
            listOf("இளவேனில்", "முதுவேனில்", "கார்", "கூதிர்", "முன்பனி", "பின்பனி")[seasonIdx]
        } else {
            listOf("Ilavenil", "Muthuvenil", "Kar", "Koothir", "Munpani", "Pinpani")[seasonIdx]
        }
    }

    /** Gunam (element) of the Tamil solar month the Sun is in. */
    fun monthTatwa(sunSignIndex: Int): Tatwa = elementOfSign(sunSignIndex.coerceIn(0, 11))

    // ---------- Devathas, karana lord, guna, weekday tattva, star letters ----------

    // Tithi devatha by tithi number 1..14 (same both pakshas; 15 = Purnima/Amavasya).
    private val TITHI_DEVATA_EN = listOf(
        "Agni", "Brahma", "Gauri", "Ganapati", "Naga", "Kartikeya", "Surya",
        "Shiva", "Durga", "Yama", "Vishnu", "Kamadeva", "Kamadeva", "Chandra"
    )
    private val TITHI_DEVATA_TA = listOf(
        "அக்னி", "பிரம்மன்", "கௌரி", "கணபதி", "நாகம்", "கார்த்திகேயன்", "சூரியன்",
        "சிவன்", "துர்க்கை", "யமன்", "விஷ்ணு", "காமதேவன்", "காமதேவன்", "சந்திரன்"
    )

    fun tithiDevataName(tithi: Tithi, tamil: Boolean): String {
        if (tithi.number >= 15) {
            return if (tamil) {
                if (tithi.waxing) "சந்திரன்" else "பித்ருக்கள்"
            } else {
                if (tithi.waxing) "Chandra" else "Pitris"
            }
        }
        return (if (tamil) TITHI_DEVATA_TA else TITHI_DEVATA_EN)[tithi.number - 1]
    }

    // Karana devatha / lord by karanaNameIndex (0 Kimstughna .. 10 Naga).
    private val KARANA_DEVATA_EN = listOf(
        "Kubera", "Indra", "Brahma", "Mitra", "Aryaman", "Prithvi",
        "Nandi", "Yama", "Garuda", "Vrishabha", "Naga"
    )
    private val KARANA_DEVATA_TA = listOf(
        "குபேரன்", "இந்திரன்", "பிரம்மன்", "மித்திரன்", "அரியமன்", "பிருத்வி",
        "நந்தி", "யமன்", "கருடன்", "விருஷபம்", "நாகம்"
    )
    // Indexed by karanaNameIndex: Kimstughna, Bava, Balava, Kaulava,
    // Taitila, Gara, Vanija, Vishti, Shakuni, Chatushpada, Naga (Bava at
    // slot 1 per owner 0.8.12). Vanija's lord is Suriyan (Sun) per the
    // Tamil almanac reference (26-Dec-2026).
    private val KARANA_LORDS: List<Graha> = listOf(
        Graha.SATURN, Graha.SUN, Graha.MOON, Graha.MARS, Graha.MERCURY,
        Graha.JUPITER, Graha.SUN, Graha.SATURN, Graha.MERCURY, Graha.JUPITER, Graha.VENUS
    )

    fun karanaDevataName(karanaIndex: Int, tamil: Boolean): String =
        (if (tamil) KARANA_DEVATA_TA else KARANA_DEVATA_EN)[karanaNameIndex(karanaIndex)]

    fun karanaLord(karanaIndex: Int): Graha = KARANA_LORDS[karanaNameIndex(karanaIndex)]

    /** Guna of the paksha: waxing Sattvam, waning Tamasam. */
    fun gunaName(waxing: Boolean, tamil: Boolean): String = when {
        waxing && tamil -> "சாத்வீகம்"
        waxing -> "Sattvam"
        tamil -> "தாமசம்"
        else -> "Tamasam"
    }

    /** Pancha-tattvam of the weekday (Tamil almanac scheme). */
    fun weekdayTatwa(day: DayOfWeek): Tatwa = when (day) {
        DayOfWeek.SUNDAY, DayOfWeek.TUESDAY -> Tatwa.FIRE
        DayOfWeek.MONDAY, DayOfWeek.FRIDAY -> Tatwa.WATER
        DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY -> Tatwa.EARTH
        DayOfWeek.SATURDAY -> Tatwa.AIR
    }

    // Nakshatra name syllables (4 padas each), English and Tamil spellings.
    val NAKSHATRA_SYLLABLES_EN: List<String> = listOf(
        "Chu, Che, Cho, La", "Li, Lu, Le, Lo", "A, Ee, Uu, E", "O, Va, Vi, Vu",
        "Ve, Vo, Ka, Ki", "Ku, Gha, Nga, Chha", "Ke, Ko, Ha, Hi", "Hu, He, Ho, Da",
        "Dee, Du, De, Do", "Ma, Mi, Mu, Me", "Mo, Ta, Ti, Tu", "Te, Tu, Ta, To",
        "Pu, Sha, Na, Tha", "Pe, Po, Ra, Ri", "Ru, Re, Ro, Ta", "Ti, Tu, Te, To",
        "Na, Ni, Nu, Ne", "No, Ya, Yi, Yu", "Ye, Yo, Bha, Bhi", "Bhu, Dha, Pha, Dha",
        "Bhe, Bho, Ja, Ji", "Ji, Khi, Khu, Khe", "Ga, Gi, Gu, Ge", "Go, Sa, Si, Su",
        "Se, So, Da, Di", "Du, Tha, Jha, Na", "De, Do, Cha, Chi"
    )
    val NAKSHATRA_SYLLABLES_TA: List<String> = listOf(
        "சூ, சே, சோ, லா", "லி, லு, லே, லோ", "அ, ஈ, உ, ஏ", "ஓ, வா, வீ, வு",
        "வே, வோ, கா, கீ", "கு, ஘, ங, சா", "கே, கோ, ஹா, ஹீ", "ஹு, ஹே, ஹோ, ட",
        "டீ, டு, டே, டோ", "மா, மி, மு, மே", "மோ, டா, டி, டு", "டே, டு, டா, டோ",
        "பு, ஷ, ண, த", "பே, போ, ரா, ரீ", "ரு, ரே, ரோ, டா", "டி, டு, டே, டோ",
        "நா, நீ, நு, நே", "நோ, யா, யீ, யு", "யே, யோ, பா, பீ", "பூ, தா, பா, தா",
        "பே, போ, ஜா, ஜீ", "ஜி, கி, கு, கே", "கா, கீ, கு, கே", "கோ, ச, சி, சு",
        "ஸே, ஸோ, டா, டி", "டு, தா, ஜா, ஞா", "டே, டோ, சா, சீ"
    )

    fun nakshatraSyllables(starIndex: Int, tamil: Boolean): String =
        (if (tamil) NAKSHATRA_SYLLABLES_TA else NAKSHATRA_SYLLABLES_EN)[starIndex.coerceIn(0, 26)]

    // ---------- Live limb values and end times (daily panchangam) ----------

    /** Tropical Sun/Moon longitudes at [instant] converted to KP sidereal. */
    fun sunMoonSidereal(instant: Instant): Pair<Double, Double> {
        val jd = instant.toEpochMilli() / 86_400_000.0 + 2440587.5
        val aya = Ayanamsa.kpNewDeg(jd)
        val sun = AstroMath.normalize360(
            SwissEphBridge.calcUt(jd, SwissEphBridge.SE_SUN, SwissEphBridge.FLAGS_TRUEPOS_SPEED)[0] - aya
        )
        val moon = AstroMath.normalize360(
            SwissEphBridge.calcUt(jd, SwissEphBridge.SE_MOON, SwissEphBridge.FLAGS_TRUEPOS_SPEED)[0] - aya
        )
        return sun to moon
    }

    enum class Limb { TITHI, YOGA, KARANA, NAKSHATRA }

    fun limbModulus(limb: Limb): Int = when (limb) {
        Limb.TITHI -> 30
        Limb.YOGA -> 27
        Limb.KARANA -> 60
        Limb.NAKSHATRA -> 27
    }

    /** Cyclic limb index at [instant]: tithi 0..29, yoga 0..26, karana 0..59, star 0..26. */
    fun limbIndexAt(instant: Instant, limb: Limb): Int {
        val (sun, moon) = sunMoonSidereal(instant)
        return when (limb) {
            Limb.TITHI -> tithi(sun, moon).index
            Limb.YOGA -> yogaIndex(sun, moon)
            Limb.KARANA -> karanaIndex(sun, moon)
            Limb.NAKSHATRA -> Nakshatra.starIndexOf(moon)
        }
    }

    /**
     * First instant after [from] at which the limb index differs from the
     * index at [from] (binary search; limbs advance monotonically).
     */
    fun limbEndTime(from: Instant, limb: Limb): Instant {
        val startIdx = limbIndexAt(from, limb)
        val mod = limbModulus(limb)
        fun advanced(ms: Long): Boolean {
            val idx = limbIndexAt(Instant.ofEpochMilli(ms), limb)
            return (((idx - startIdx) % mod) + mod) % mod != 0
        }
        val stepMs = 10 * 60 * 1000L
        val limit = from.toEpochMilli() + 48L * 3600_000
        var lo = from.toEpochMilli()
        var hi = lo + stepMs
        while (hi <= limit && !advanced(hi)) {
            lo = hi
            hi += stepMs
        }
        var a = lo
        var b = hi.coerceAtMost(limit)
        while (b - a > 1000L) {
            val m = (a + b) / 2
            if (advanced(m)) b = m else a = m
        }
        return Instant.ofEpochMilli(b)
    }

    /** Instant at which the tithi index changes into [target], forward or backward from [from]. */
    fun findTithiInstant(from: Instant, target: Int, forward: Boolean): Instant {
        fun isTarget(ms: Long): Boolean = limbIndexAt(Instant.ofEpochMilli(ms), Limb.TITHI) == target
        val stepMs = 30 * 60 * 1000L
        val dir = if (forward) 1L else -1L
        var prev = from.toEpochMilli()
        var cur = prev + dir * stepMs
        val limitMs = 21L * 24 * 3600_000
        var travelled = 0L
        while (travelled < limitMs) {
            if (isTarget(cur)) {
                var a = minOf(prev, cur)
                var b = maxOf(prev, cur)
                // refine to first target instant when moving forward,
                // last target instant when moving backward
                while (b - a > 60_000L) {
                    val m = (a + b) / 2
                    val mIsTarget = isTarget(m)
                    if (forward) {
                        if (mIsTarget) b = m else a = m
                    } else {
                        if (mIsTarget) a = m else b = m
                    }
                }
                return Instant.ofEpochMilli(if (forward) b else a)
            }
            prev = cur
            cur += dir * stepMs
            travelled += stepMs
        }
        return from
    }

    // ---------- Lunar (Chandra) month by the Purnima-star rule ----------

    val LUNAR_MONTH_EN = listOf(
        "Chaitra", "Vaishakha", "Jyeshtha", "Ashadha", "Shravana", "Bhadrapada",
        "Ashwina", "Kartika", "Margashirsha", "Pausha", "Magha", "Phalguna"
    )
    val LUNAR_MONTH_TA = listOf(
        "சைத்ரம்", "வைசாகம்", "ஜ்யேஷ்டம்", "ஆஷாடம்", "ஸ்ராவணம்", "பாத்ரபதம்",
        "அஸ்வினம்", "கார்த்திகை", "மார்கழி", "பௌஷம்", "மாகம்", "பால்குணம்"
    )

    // Anchor Purnima stars (Ashwini=0 … Revati=26) for months Chaitra..Phalguna.
    private val LUNAR_PURNIMA_ANCHORS = intArrayOf(13, 15, 17, 19, 21, 24, 26, 1, 4, 7, 9, 10)

    fun lunarMonthIndexForPurnimaStar(starIndex: Int): Int {
        var best = 0
        var bestDist = Int.MAX_VALUE
        for (m in LUNAR_PURNIMA_ANCHORS.indices) {
            val anchor = LUNAR_PURNIMA_ANCHORS[m]
            val fwd = (((starIndex - anchor) % 27) + 27) % 27
            val bwd = (((anchor - starIndex) % 27) + 27) % 27
            val d = minOf(fwd, bwd)
            if (d < bestDist) {
                bestDist = d
                best = m
            }
        }
        return best
    }

    /**
     * Amanta lunar month index (0 = Chaitra) at [instant]: named by the
     * Moon's star at the Purnima of the current lunar month (the next
     * Purnima in Shukla paksha, the last Purnima in Krishna paksha).
     */
    fun lunarMonthIndexAt(instant: Instant): Int {
        val (sun, moon) = sunMoonSidereal(instant)
        val waxing = tithi(sun, moon).waxing
        val purnima = findTithiInstant(instant, 14, forward = waxing)
        val purnimaMoon = sunMoonSidereal(purnima).second
        return lunarMonthIndexForPurnimaStar(Nakshatra.starIndexOf(purnimaMoon))
    }

    fun lunarMonthNameAt(instant: Instant, tamil: Boolean): String {
        val idx = lunarMonthIndexAt(instant)
        return (if (tamil) LUNAR_MONTH_TA else LUNAR_MONTH_EN)[idx]
    }

    // ---------- Thithi sunya rasi ----------

    /**
     * The two "sunnyam" (void) signs for a tithi: counted from the Sun's
     * sidereal sign at sunrise. Form validated against a printed Tamil
     * almanac (26-Dec-2026: Sun in Dhanusu, Krishna Trithiya ->
     * Simmam and Magaram).
     */
    fun thithiSunyaRasis(sunSignAtSunrise: Int, tithiNumber: Int): Pair<Int, Int> {
        val s = ((sunSignAtSunrise % 12) + 12) % 12
        val n = tithiNumber.coerceIn(1, 15)
        val a = (((s - n - 1) % 12) + 12) % 12
        val b = (((s + n - 2) % 12) + 12) % 12
        return a to b
    }
}
