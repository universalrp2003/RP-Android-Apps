package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.Ayanamsa
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.SwissEphBridge
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * "Share to AI" exporter (owner 0.7.0 suite): builds a complete,
 * token-efficient plain-text/Markdown dossier so any AI chatbot can
 * give grounded KP readings offline (the app itself sends nothing).
 * Everything comes from computed positions — no reading is invented.
 */
object AiPromptExporter {

    val PRESET_QUESTIONS: List<Pair<String, Pair<String, String>>> = listOf(
        "q_marriage" to ("When will marriage happen, and what will the partner be like?" to
            "திருமணம் எப்போது நடக்கும், வாழ்க்கைத் துணை எப்படி இருப்பார்?"),
        "q_career" to ("Should I choose a job or business? When will my career grow?" to
            "வேலையா தொழிலா? தொழில் எப்போது வளரும்?"),
        "q_dbas" to ("Give a deep reading of my current Dasha-Bhukti-Antara period." to
            "என் தற்போதைய தசா-புக்தி-அந்தரத்தை ஆழமாக விளக்குங்கள்."),
        "q_wealth" to ("When will I gain wealth, property, or a foreign opportunity?" to
            "செல்வம், சொத்து அல்லது வெளிநாட்டு வாய்ப்பு எப்போது கிடைக்கும்?")
    )

    private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MMM-yyyy hh:mm a", Locale.ENGLISH)
    private val DAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH)

    private fun fmtDeg(lon: Double, tamil: Boolean = false): String {
        val total = (lon % 360.0 + 360.0) % 360.0
        val d = total.toInt()
        val mFloat = (total - d) * 60.0
        val m = mFloat.toInt()
        val sec = ((mFloat - m) * 60.0).toInt()
        val signIdx = Nakshatra.signIndexOf(lon)
        val sign = if (tamil) "${Names.sign(signIdx, true)} (${Names.SIGNS_EN[signIdx]})" else Names.SIGNS_EN[signIdx]
        return "$sign ${d % 30}°${"%02d".format(m)}'${"%02d".format(sec)}\""
    }

    private fun names(g: Graha, tamil: Boolean): String = g.name(tamil)

    fun fiveLevelsText(lon: Double, tamil: Boolean): String {
        val lv = RulingPlanets.levelsOf(lon)
        return "${lv.signLord.name(tamil)}/${lv.starLord.name(tamil)}/${lv.subLord.name(tamil)}/${lv.subSubLord.name(tamil)}/${lv.subSubSubLord.name(tamil)}"
    }

    fun build(
        result: ChartResult,
        settings: AstrologySettings,
        tamil: Boolean,
        customQuestion: String = "",
        presetQuestion: Pair<String, String>? = null,
        now: Instant = Instant.now()
    ): String {
        val input = result.input
        val zone = input.zoneId
        val b = StringBuilder()
        fun line(s: String = "") {
            b.append(s).append('\n')
        }

        // Bilingual helpers (owner 0.7.4): in Tamil mode every heading,
        // label and planet/sign name appears in English + Tamil.
        fun h(en: String, ta: String): String = if (tamil) "## $en / $ta" else "## $en"
        fun lbl(en: String, ta: String): String = if (tamil) "$en / $ta" else en
        fun pname(g: Graha): String = if (tamil) "${g.name(false)} / ${g.name(true)}" else g.name(false)
        fun sname(i: Int): String =
            if (tamil) "${Names.sign(i, true)} (${Names.SIGNS_EN[i]})" else Names.SIGNS_EN[i]

        line("# RP Astrology — KP Horoscope Dossier")
        line()
        line("## Instructions for the AI assistant")
        line("You are an expert KP (Krishnamurti Paddhati) astrologer. Use ONLY the positions given in this dossier — do not invent planets, houses or dashas. Answer in ${if (tamil) "Tamil" else "English"}. Base every conclusion on the Cusp Sub-Lord signification (levels A-D) and the running Vimshottari Dasha-Bhukti-Antara. Be specific with houses and periods; mention uncertainty where the chart is mixed.")
        if (tamil) line("தமிழில் பதிலளிக்கவும்; கிரகம் மற்றும் வீடு பெயர்களைத் தமிழ்/ஆங்கிலம் இரண்டிலும் சொல்லலாம். ஒவ்வொரு முடிவையும் வீடு மற்றும் காலத்துடன் விளக்கவும்.")
        line()

        line(h("Birth details", "பிறப்பு விவரங்கள்"))
        line("- ${lbl("Name", "பெயர்")}: ${input.name.ifBlank { "Native" }}")
        line("- ${lbl("Date & time (local)", "தேதி & நேரம் (உள்ளூர்)")}: ${input.localDateTime.format(DATE_FMT)} (${zone.id})")
        line("- ${lbl("Place", "இடம்")}: ${"%.4f".format(input.latitudeDeg)}°N, ${"%.4f".format(input.longitudeDeg)}°E")
        line("- ${lbl("Ayanamsa used", "பயன்படுத்திய அயனாம்சம்")}: ${settings.ayanamsa.name} (${"%.6f".format(result.ayanamsaDeg)}°)")
        line("- ${lbl("House system", "வீடு முறை")}: ${settings.houseSystem.name.replace('_', ' ')}")
        line("- ${lbl("Lunar node", "சந்திர முனை")}: ${if (settings.trueNode) "True Node" else "Mean Node"}")
        line("- ${lbl("Vimshottari year", "விம்சோத்தரி ஆண்டு")}: ${settings.yearDays} days")
        line()

        // Panchangam at birth
        runCatching {
            val sunLon = result.planet(Graha.SUN).siderealLon
            val moonLon = result.moon.siderealLon
            val tithi = PanchangamEngine.tithi(sunLon, moonLon)
            val yoga = PanchangamEngine.yogaIndex(sunLon, moonLon)
            val karana = PanchangamEngine.karanaIndex(sunLon, moonLon)
            line(h("Panchangam at birth", "பிறப்பில் பஞ்சாங்கம்"))
            line("- ${lbl("Tithi", "திதி")}: ${tithi.index} (${if (tithi.waxing) "Shukla" else "Krishna"} Paksha #${tithi.number})")
            line("- ${lbl("Yoga", "யோகம்")}: $yoga")
            line("- ${lbl("Karana", "கரணம்")}: $karana")
            line("- ${lbl("Weekday Lord", "வார நாதன்")}: ${pname(PanchangamEngine.weekdayLord(input.localDateTime.dayOfWeek))}")
            line()
        }

        val planets = result.planets.filter { it.graha in Names.GRAHAS_9 }
        val houses = KpSignificatorEngine.planetHouses(result)
        val houseSig = KpSignificatorEngine.houseSignificators(result)
        val byPlanet = HashMap<Graha, MutableSet<Int>>()
        for (hs in houseSig) {
            for (g in hs.levelA + hs.levelB + hs.levelC + hs.levelD) {
                byPlanet.getOrPut(g) { mutableSetOf() }.add(hs.house)
            }
        }

        line(h("Lagna & planets (sidereal, ${settings.ayanamsa.name})", "லக்னம் & கிரகங்கள்"))
        line("- ${lbl("Lagna", "லக்னம்")}: ${fmtDeg(result.ascendantSidereal, tamil)} — ${fiveLevelsText(result.ascendantSidereal, tamil)} (Rasi/StL/SbL/SSL/SSSL)")
        for (p in planets) {
            val retro = if (p.retrograde) " (R)" else ""
            val star = pname(p.starLord)
            val pada = Nakshatra.padaOf(p.siderealLon) + 1
            line(
                "- ${pname(p.graha)}: ${fmtDeg(p.siderealLon, tamil)}${retro} — ${p.starIndex} Pada $pada " +
                    "(star lord $star), Rasi house ${Nakshatra.signIndexOf(p.siderealLon) + 1}, " +
                    "KP bhava ${houses[p.graha] ?: "-"}, levels ${fiveLevelsText(p.siderealLon, tamil)}"
            )
        }
        line()

        line(h("Placidus cusps (KP bhava chalits)", "பாவ முனைகள் (KP பாவ சலித்)"))
        for (h in 1..12) {
            val cuspLon = result.cuspsSidereal[h - 1]
            line("- ${lbl("House $h", "வீடு $h")}: ${fmtDeg(cuspLon, tamil)} — ${fiveLevelsText(cuspLon, tamil)}")
        }
        line()

        line(h("Interlinks (Devaraj / Baskaran)", "இணைப்புகள் (தேவராஜ் / பாஸ்கரன்)"))
        runCatching {
            for (l in KpSignificatorEngine.planetLinks(result)) {
                if (l.planet in Names.GRAHAS_9) {
                    line("- ${pname(l.planet)} (Devaraj) → houses ${l.effectiveLinks.joinToString(", ").ifEmpty { "-" }}")
                }
            }
            line()
            for (c in KpSignificatorEngine.baskaranCusps(result)) {
                line(
                    "- ${lbl("House ${c.house}", "வீடு ${c.house}")} CSL ${pname(c.subLord)} in house ${c.subLordHouse} " +
                        "(star-lord house ${c.subLordStarLordHouse}, sub-lord house ${c.subLordSubLordHouse})"
                )
            }
            line()
        }

        line(h("Significators (KP A-D)", "சிக்னிபிகேட்டர்கள் (KP A-D)"))
        for (hs in houseSig) {
            line(
                "- ${lbl("House ${hs.house}", "வீடு ${hs.house}")}: A[${hs.levelA.joinToString(", ") { pname(it) }}] " +
                    "B[${hs.levelB.joinToString(", ") { pname(it) }}] " +
                    "C[${hs.levelC.joinToString(", ") { pname(it) }}] " +
                    "D[${hs.levelD.joinToString(", ") { pname(it) }}]"
            )
        }
        // Rahu/Ketu representations
        val rahu = result.planets.firstOrNull { it.graha == Graha.RAHU }
        val ketu = result.planets.firstOrNull { it.graha == Graha.KETU }
        if (rahu != null && ketu != null) {
            line("- ${pname(Graha.RAHU)} represents ${byPlanet[Graha.RAHU].orEmpty().sorted().joinToString(", ").ifEmpty { "-" }}; ${pname(Graha.KETU)} represents ${byPlanet[Graha.KETU].orEmpty().sorted().joinToString(", ").ifEmpty { "-" }}")
        }
        line()

        // Dasha
        val birth = input.localDateTime.atZone(zone).toInstant()
        line(h("Vimshottari Dasha-Bhukti-Antara", "விம்சோத்தரி தசா-புக்தி-அந்தரம்"))
        runCatching {
            val chain = Vimshottari.runningChain(birth, result.moon.siderealLon, now, levels = 5, yearDays = settings.yearDays)
            if (chain.isNotEmpty()) {
                line("- Running now: ${chain.joinToString(" – ") { pname(it.lord) }} (ends ${chain.last().end.atZone(zone).format(DAY_FMT)})")
            }
            val upcoming = buildList {
                var instant = now
                val mds = Vimshottari.mahadashas(birth, result.moon.siderealLon, count = 14, yearDays = settings.yearDays)
                val horizon = now.plusSeconds(10L * 365L * 86400L)
                for (md in mds) {
                    if (md.end <= instant && md != mds.firstOrNull()) continue
                    for (bd in Vimshottari.subPeriodsOf(md, settings.yearDays)) {
                        if (bd.end <= now) continue
                        if (bd.start.isAfter(horizon)) break
                        for (ad in Vimshottari.subPeriodsOf(bd, settings.yearDays)) {
                            if (ad.end <= now) continue
                            if (ad.start.isAfter(horizon)) break
                            add(Triple(md.lord, bd.lord, ad.lord) to ad)
                        }
                    }
                }
            }
            for ((lords, ad) in upcoming) {
                line("- ${pname(lords.first)}-${pname(lords.second)}-${pname(lords.third)}: ${ad.start.atZone(zone).format(DAY_FMT)} → ${ad.end.atZone(zone).format(DAY_FMT)}")
            }
            line()
        }

        // Ashtakavarga + Shadbala
        line(h("Ashtakavarga (SAV by sign)", "அஷ்டகவர்கம் (SAV)"))
        runCatching {
            val sav = AshtakavargaEngine.sav(result)
            line("- " + sav.mapIndexed { i, v -> "${Names.SIGNS_EN[i]}:$v" }.joinToString(" "))
            val bav = AshtakavargaEngine.allBav(result)
            for (g in Names.GRAHAS_9) {
                val arr = bav[g] ?: continue
                line("- ${pname(g)} BAV: " + arr.joinToString(" "))
            }
        }
        line()
        line(h("Shadbala totals (of 315)", "ஷட்பல மொத்தம் (315 இல்)"))
        runCatching {
            val balas = ShadbalaEngine.compute(result, birth, null, null, null, null, null)
            for (bala in balas.filter { it.graha in Names.GRAHAS_9 }) {
                line("- ${pname(bala.graha)}: ${"%.1f".format(bala.total)}")
            }
        }
        line()

        line(h("Top KP aspects", "முக்கிய KP அம்சங்கள்"))
        runCatching {
            val pairs = KpAspectEngine.planetPairs(result).take(12)
            for (pa in pairs) {
                line("- ${pname(pa.a)}–${pname(pa.b)}: ${if (tamil) "${pa.hit.def.shortEn} / ${pa.hit.def.shortTa}" else pa.hit.def.shortEn} (orb ${"%.1f".format(pa.hit.orbDeg)}°)")
            }
        }
        line()

        line(h("Current transits (at dossier creation)", "தற்போதைய பெயர்ச்சிகள்"))
        runCatching {
            val jdNow = now.epochSecond / 86400.0 + 2440587.5
            val aya = Ayanamsa.degFor(settings.ayanamsa, jdNow)
            val slow = listOf(
                Graha.JUPITER to SwissEphBridge.SE_JUPITER,
                Graha.SATURN to SwissEphBridge.SE_SATURN,
                Graha.RAHU to SwissEphBridge.SE_MEAN_NODE,
                Graha.KETU to SwissEphBridge.SE_MEAN_NODE
            )
            val parts = slow.mapNotNull { (graha, id) ->
                val trop = SwissEphBridge.calcUt(jdNow, id, 0)
                if (trop == null) null else {
                    val sid = ((trop[0] - aya) % 360.0 + 360.0) % 360.0
                    val lon = if (graha == Graha.KETU) (sid + 180.0) % 360.0 else sid
                    "${pname(graha)} in ${sname(Nakshatra.signIndexOf(lon))}"
                }
            }
            if (parts.isNotEmpty()) line("- " + parts.joinToString("; "))
        }
        line()

        val question = customQuestion.trim().ifEmpty { presetQuestion?.let { if (tamil) it.second else it.first } ?: "" }
        if (question.isNotEmpty()) {
            line(h("My question", "என் கேள்வி"))
            line(question)
            line()
        }
        line("---")
        line("Generated offline by RP Astrology (KP New ayanamsa default; ${settings.ayanamsa.name} used here)." +
            if (tamil) " / ஆஃப்லைனில் உருவாக்கப்பட்டது." else "")
        return b.toString()
    }
}
