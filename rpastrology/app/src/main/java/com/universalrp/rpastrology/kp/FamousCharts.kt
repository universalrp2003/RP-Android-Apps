package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.RpContext

import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Ten public reference charts (owner 0.8.22). Read-only: they can be loaded
 * to look at, but never edited, saved or deleted. Birth data and the
 * reliability badge come from the owner's spec; milestones are public
 * biographical dates. Nothing here is fetched from the network.
 */
object FamousCharts {

    data class Milestone(val date: LocalDate, val en: String, val ta: String)

    data class FamousChart(
        val id: String,
        val nameEn: String,
        val nameTa: String,
        val birth: LocalDateTime,
        val zoneId: String,
        val placeEn: String,
        val placeTa: String,
        val lat: Double,
        val lon: Double,
        /** Reliability badge (e.g. "Rodden AA"); shown on the card. */
        val sourceEn: String,
        val sourceTa: String,
        val milestones: List<Milestone>
    ) {
        val zone: ZoneId get() = ZoneId.of(zoneId)

        /** Always false: famous charts are read-only. */
        val readOnly: Boolean get() = true

        fun birthInput(): BirthInput =
            BirthInput(name = nameEn, localDateTime = birth, zoneId = zone, latitudeDeg = lat, longitudeDeg = lon)
    }

    private fun ms(y: Int, m: Int, d: Int, en: String, ta: String) =
        Milestone(LocalDate.of(y, m, d), en, ta)

    private const val RODDEN_AA = "Rodden AA"
    private const val RODDEN_AA_TA = "ரோடன் AA"

    val ALL: List<FamousChart> = listOf(
        FamousChart(
            id = "einstein", nameEn = "Albert Einstein", nameTa = "ஆல்பர்ட் ஐன்ஸ்டீன்",
            birth = LocalDateTime.of(1879, 3, 14, 11, 30, 0), zoneId = "Europe/Berlin",
            placeEn = "Ulm, Germany", placeTa = "உல்ம், ஜெர்மனி",
            lat = 48.4011, lon = 9.9876,
            sourceEn = RODDEN_AA, sourceTa = RODDEN_AA_TA,
            milestones = listOf(
                ms(1905, 6, 30, "Annus Mirabilis / Special Relativity", "அதிசய ஆண்டு / சிறப்பு சார்பியல் கோட்பாடு"),
                ms(1921, 11, 9, "Nobel Prize in Physics", "இயற்பியலுக்கான நோபல் பரிசு"),
                ms(1933, 10, 17, "Settled in USA (Princeton)", "அமெரிக்காவில் குடியேற்றம் (பிரின்ஸ்டன்)")
            )
        ),
        FamousChart(
            id = "obama", nameEn = "Barack Obama", nameTa = "பராக் ஒபாமா",
            birth = LocalDateTime.of(1961, 8, 4, 19, 24, 0), zoneId = "Pacific/Honolulu",
            placeEn = "Honolulu, USA", placeTa = "ஹொனலுலு, அமெரிக்கா",
            lat = 21.3069, lon = -157.8583,
            sourceEn = RODDEN_AA, sourceTa = RODDEN_AA_TA,
            milestones = listOf(
                ms(1992, 10, 3, "Married Michelle Robinson", "மிஷேல் ராபின்சனை மணம்"),
                ms(2004, 11, 2, "Elected US Senator", "அமெரிக்க செனட்டராகத் தேர்வு"),
                ms(2008, 11, 4, "Elected US President", "அமெரிக்க அதிபராகத் தேர்வு")
            )
        ),
        FamousChart(
            id = "jobs", nameEn = "Steve Jobs", nameTa = "ஸ்டீவ் ஜாப்ஸ்",
            birth = LocalDateTime.of(1955, 2, 24, 19, 15, 0), zoneId = "America/Los_Angeles",
            placeEn = "San Francisco, USA", placeTa = "சான் பிரான்சிஸ்கோ, அமெரிக்கா",
            lat = 37.7749, lon = -122.4194,
            sourceEn = RODDEN_AA, sourceTa = RODDEN_AA_TA,
            milestones = listOf(
                ms(1976, 4, 1, "Co-founded Apple", "ஆப்பிள் நிறுவனத்தை இணைந்து தொடங்கினார்"),
                ms(1997, 9, 16, "Returned as Apple CEO", "ஆப்பிள் தலைமை நிர்வாகியாகத் திரும்பினார்"),
                ms(2007, 1, 9, "Launched iPhone", "ஐபோன் அறிமுகம்")
            )
        ),
        FamousChart(
            id = "elizabeth2", nameEn = "Queen Elizabeth II", nameTa = "இரண்டாம் எலிசபெத் ராணி",
            birth = LocalDateTime.of(1926, 4, 21, 2, 40, 0), zoneId = "Europe/London",
            placeEn = "London, UK", placeTa = "லண்டன், இங்கிலாந்து",
            lat = 51.5074, lon = -0.1278,
            sourceEn = RODDEN_AA, sourceTa = RODDEN_AA_TA,
            milestones = listOf(
                ms(1947, 11, 20, "Married Prince Philip", "இளவரசர் பிலிப்பை மணம்"),
                ms(1952, 2, 6, "Ascended to the Throne", "அரியணையில் ஏறினார்"),
                ms(1953, 6, 2, "Coronation", "முடிசூட்டு விழா")
            )
        ),
        FamousChart(
            id = "diana", nameEn = "Princess Diana", nameTa = "இளவரசி டயானா",
            birth = LocalDateTime.of(1961, 7, 1, 19, 45, 0), zoneId = "Europe/London",
            placeEn = "Sandringham, UK", placeTa = "சாண்ட்ரிங்காம், இங்கிலாந்து",
            lat = 52.8297, lon = 0.5144,
            sourceEn = RODDEN_AA, sourceTa = RODDEN_AA_TA,
            milestones = listOf(
                ms(1981, 7, 29, "Royal Wedding", "அரச திருமணம்"),
                ms(1982, 6, 21, "Birth of Prince William", "இளவரசர் வில்லியம் பிறப்பு"),
                ms(1996, 8, 28, "Divorce Finalized", "விவாகரத்து இறுதியானது")
            )
        ),
        FamousChart(
            id = "ali", nameEn = "Muhammad Ali", nameTa = "முகம்மது அலி",
            birth = LocalDateTime.of(1942, 1, 17, 18, 35, 0), zoneId = "America/Kentucky/Louisville",
            placeEn = "Louisville, USA", placeTa = "லூயிஸ்வில், அமெரிக்கா",
            lat = 38.2527, lon = -85.7585,
            sourceEn = RODDEN_AA, sourceTa = RODDEN_AA_TA,
            milestones = listOf(
                ms(1960, 9, 5, "Olympic Gold Medal", "ஒலிம்பிக் தங்கப் பதக்கம்"),
                ms(1964, 2, 25, "First World Heavyweight Title", "முதல் உலக ஹெவிவெயிட் பட்டம்"),
                ms(1974, 10, 30, "Rumble in the Jungle Title", "ரம்பிள் இன் தி ஜங்கிள் பட்டம்")
            )
        ),
        FamousChart(
            id = "gates", nameEn = "Bill Gates", nameTa = "பில் கேட்ஸ்",
            birth = LocalDateTime.of(1955, 10, 28, 22, 0, 0), zoneId = "America/Los_Angeles",
            placeEn = "Seattle, USA", placeTa = "சியாட்டில், அமெரிக்கா",
            lat = 47.6062, lon = -122.3321,
            sourceEn = "Rodden A", sourceTa = "ரோடன் A",
            milestones = listOf(
                ms(1975, 4, 4, "Co-founded Microsoft", "மைக்ரோசாஃப்ட்டை இணைந்து தொடங்கினார்"),
                ms(1986, 3, 13, "Microsoft IPO", "மைக்ரோசாஃப்ட் பங்கு வெளியீடு (IPO)"),
                ms(1994, 1, 1, "Marriage", "திருமணம்")
            )
        ),
        FamousChart(
            id = "indira", nameEn = "Indira Gandhi", nameTa = "இந்திரா காந்தி",
            birth = LocalDateTime.of(1917, 11, 19, 23, 11, 0), zoneId = "Asia/Kolkata",
            placeEn = "Prayagraj, India", placeTa = "பிரயாகராஜ், இந்தியா",
            lat = 25.4358, lon = 81.8463,
            sourceEn = "Recorded family time", sourceTa = "குடும்பப் பதிவு நேரம்",
            milestones = listOf(
                ms(1942, 3, 26, "Marriage", "திருமணம்"),
                ms(1966, 1, 24, "Became Prime Minister of India", "இந்தியப் பிரதமரானார்"),
                ms(1971, 12, 16, "1971 War Victory", "1971 போர் வெற்றி")
            )
        ),
        FamousChart(
            id = "vivekananda", nameEn = "Swami Vivekananda", nameTa = "சுவாமி விவேகானந்தர்",
            birth = LocalDateTime.of(1863, 1, 12, 6, 33, 0), zoneId = "Asia/Kolkata",
            placeEn = "Kolkata, India", placeTa = "கொல்கத்தா, இந்தியா",
            lat = 22.5726, lon = 88.3639,
            sourceEn = "Classical reference", sourceTa = "மரபு ஆதாரம்",
            milestones = listOf(
                ms(1881, 11, 1, "Met Sri Ramakrishna", "ஸ்ரீ ராமகிருஷ்ணரைச் சந்தித்தார்"),
                ms(1893, 9, 11, "Chicago Parliament of Religions Speech", "சிகாகோ சர்வமத மாநாட்டில் உரை"),
                ms(1897, 5, 1, "Founded Ramakrishna Mission", "ராமகிருஷ்ண மிஷனை நிறுவினார்")
            )
        ),
        FamousChart(
            id = "gandhi", nameEn = "Mahatma Gandhi", nameTa = "மகாத்மா காந்தி",
            birth = LocalDateTime.of(1869, 10, 2, 7, 11, 0), zoneId = "Asia/Kolkata",
            placeEn = "Porbandar, India", placeTa = "போர்பந்தர், இந்தியா",
            lat = 21.6417, lon = 69.6293,
            sourceEn = "Classical reference", sourceTa = "மரபு ஆதாரம்",
            milestones = listOf(
                ms(1888, 9, 4, "Sailed to London for Law", "சட்டம் படிக்க லண்டன் பயணம்"),
                ms(1930, 3, 12, "Dandi Salt March", "தண்டி உப்பு சத்தியாக்கிரகம்"),
                ms(1947, 8, 15, "Indian Independence", "இந்திய சுதந்திரம்")
            )
        )
    )

    /** Write guard: famous charts are read-only, so every write is refused. */
    fun mayWrite(chart: FamousChart): Boolean = !chart.readOnly

    /** Throws for any attempt to edit, save or delete a famous chart. */
    fun requireWritable(chart: FamousChart) {
        check(mayWrite(chart)) { "Famous chart '${chart.id}' is read-only" }
    }

    /** One milestone checked against the chart's running periods and KP houses. */
    data class MilestoneCheck(
        val milestone: Milestone,
        val mahadasha: Graha?,
        val bhukti: Graha?,
        val antara: Graha?,
        /** Houses (1..12) signified by any of the three running lords. */
        val houses: List<Int>
    )

    /**
     * Verifies each milestone: the Vimshottari Dasha-Bhukti-Antara running on
     * the milestone date (noon, chart zone), and the KP signified houses of
     * those lords in the chart. Needs the native ephemeris, so it runs on a
     * background thread from the UI and is not unit-tested.
     */
    fun verify(context: RpContext, chart: FamousChart, settings: AstrologySettings): List<MilestoneCheck> {
        val result = ChartEngine.calculate(context, chart.birthInput(), settings)
        val significators = KpSignificatorEngine.houseSignificators(result)
        val birthInstant = chart.birth.atZone(chart.zone).toInstant()
        return chart.milestones.map { m ->
            val at = m.date.atTime(12, 0).atZone(chart.zone).toInstant()
            val chain = Vimshottari.runningChain(birthInstant, result.moon.siderealLon, at, levels = 3)
            val lords = chain.map { it.lord }.toSet()
            val houses = significators
                .filter { h -> (h.levelA + h.levelB + h.levelC + h.levelD).any { it in lords } }
                .map { it.house }
                .sorted()
            MilestoneCheck(
                milestone = m,
                mahadasha = chain.getOrNull(0)?.lord,
                bhukti = chain.getOrNull(1)?.lord,
                antara = chain.getOrNull(2)?.lord,
                houses = houses
            )
        }
    }
}
