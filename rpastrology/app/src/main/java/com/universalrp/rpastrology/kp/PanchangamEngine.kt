package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstroMath
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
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
        "Kimstughna", "Balava", "Kaulava", "Taitila", "Gara", "Vanija",
        "Vishti", "Bava", "Shakuni", "Chatushpada", "Naga"
    )
    val KARANA_TA = listOf(
        "கிம்ஸ்துக்னம்", "பாலவம்", "கௌலவம்", "தைதிலம்", "கரசை", "வணிகம்",
        "விஷ்டி", "பவம்", "சகுனி", "சதுஷ்பதம்", "நாகம்"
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

    fun karanaName(index: Int, tamil: Boolean): String {
        val k = karanaNameIndex(index)
        return if (tamil) KARANA_TA[k] else KARANA_EN[k]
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

    private val HORA_CYCLE = listOf(
        Graha.SUN, Graha.MOON, Graha.MARS, Graha.MERCURY,
        Graha.JUPITER, Graha.VENUS, Graha.SATURN
    )

    /**
     * Hora lord at [at]. Horas are twelfths of the day segment by day and
     * of the night segment by night; the first hora of the day belongs to
     * the weekday lord and the cycle Sun, Moon, Mars, Mercury, Jupiter,
     * Venus, Saturn repeats without break.
     */
    fun horaLordAt(sunrise: Instant, sunset: Instant, nextSunrise: Instant, at: Instant, weekdayAtSunrise: DayOfWeek): Graha {
        val startIdx = HORA_CYCLE.indexOf(weekdayLord(weekdayAtSunrise))
        val count: Int = if (!at.isBefore(sunset)) {
            val nightMs = (nextSunrise.toEpochMilli() - sunset.toEpochMilli()).coerceAtLeast(1L)
            val elapsed = (at.toEpochMilli() - sunset.toEpochMilli()).coerceAtLeast(0L)
            12 + floor(elapsed.toDouble() / nightMs * 12.0).toInt()
        } else {
            val dayMs = (sunset.toEpochMilli() - sunrise.toEpochMilli()).coerceAtLeast(1L)
            val elapsed = (at.toEpochMilli() - sunrise.toEpochMilli()).coerceAtLeast(0L)
            floor(elapsed.toDouble() / dayMs * 12.0).toInt()
        }
        return HORA_CYCLE[((startIdx + count) % 7 + 7) % 7]
    }

    // ---------- Rahu Kalam / Yamagandam / Gulikai ----------

    enum class KalamKind { RAHU_KALAM, YAMAGANDAM, GULIKAI }

    // Segment-of-day (1..8 of the daylight) tables, the universally
    // printed Tamil panchangam values; keyed by weekday at sunrise.
    private fun kalamSegment(kind: KalamKind, day: DayOfWeek): Int = when (kind) {
        KalamKind.RAHU_KALAM -> when (day) {
            DayOfWeek.MONDAY -> 8; DayOfWeek.TUESDAY -> 7; DayOfWeek.WEDNESDAY -> 5
            DayOfWeek.THURSDAY -> 6; DayOfWeek.FRIDAY -> 4; DayOfWeek.SATURDAY -> 3
            DayOfWeek.SUNDAY -> 8
        }
        KalamKind.YAMAGANDAM -> when (day) {
            DayOfWeek.SUNDAY -> 4; DayOfWeek.MONDAY -> 3; DayOfWeek.TUESDAY -> 2
            DayOfWeek.WEDNESDAY -> 1; DayOfWeek.THURSDAY -> 8; DayOfWeek.FRIDAY -> 7
            DayOfWeek.SATURDAY -> 5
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
     * lords cycling Sun, Moon, Mars, Mercury, Jupiter, Venus, Saturn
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

    private val TITHI_LORDS: List<Graha> = listOf(
        Graha.KETU, Graha.VENUS, Graha.SUN, Graha.MOON,
        Graha.SATURN, Graha.MERCURY, Graha.MARS
    )

    /** Tithi lord: Pratipada onwards Ketu, Venus, Sun, Moon, Saturn, Mercury, Mars, repeating. */
    fun tithiLord(tithiIndex: Int): Graha =
        TITHI_LORDS[((tithiIndex % 7) + 7) % 7]

    /** Yoga lord follows the Vimshottari sequence from Ketu. */
    fun yogaLord(yogaIndex: Int): Graha =
        VIMSHOTTARI_ORDER[((yogaIndex % 9) + 9) % 9]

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
}
