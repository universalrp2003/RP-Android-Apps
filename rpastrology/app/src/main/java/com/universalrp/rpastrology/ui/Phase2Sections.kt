package com.universalrp.rpastrology.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalrp.rpastrology.R
import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.SwissEphBridge
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.KpAspectEngine
import com.universalrp.rpastrology.kp.KpSignificatorEngine
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.PanchangamEngine
import com.universalrp.rpastrology.kp.Vargas
import com.universalrp.rpastrology.kp.Vimshottari
import java.time.Instant
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ---------- shared bits ----------

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            label,
            fontSize = 13.sp,
            maxLines = 1,
            softWrap = false,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun ScrollTable(header: List<String>, widths: List<Dp>, rows: List<List<String>>) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        Row(Modifier.background(scheme.surfaceVariant).padding(vertical = 4.dp)) {
            header.forEachIndexed { i, h ->
                Box(Modifier.width(widths[i]).padding(horizontal = 4.dp, vertical = 2.dp)) {
                    Text(
                        h,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = scheme.primary,
                        maxLines = 2
                    )
                }
            }
        }
        rows.forEachIndexed { rowIdx, row ->
            Row(
                Modifier.background(
                    if (rowIdx % 2 == 0) androidx.compose.ui.graphics.Color.Transparent
                    else scheme.surfaceVariant.copy(alpha = 0.35f)
                )
            ) {
                row.forEachIndexed { i, cell ->
                    Box(Modifier.width(widths.getOrElse(i) { 90.dp }).padding(horizontal = 4.dp, vertical = 2.dp)) {
                        Text(cell, fontSize = 12.sp, maxLines = 2)
                    }
                }
            }
        }
    }
}

private fun grahaListShort(list: List<Graha>, tamil: Boolean): String =
    list.joinToString(", ") { it.short(tamil) }.ifEmpty { "–" }

private fun houseListShort(list: List<Int>): String =
    list.joinToString(",").ifEmpty { "–" }

// ---------- Significators & multi-school links ----------

private enum class School { CLASSIC, DEVARAJ, BASKARAN, NADI, NODES }

@Composable
fun SignificatorsSection(result: ChartResult, tamil: Boolean) {
    var school by remember { mutableStateOf(School.CLASSIC) }

    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)
    ) {
        Chip(stringResource(R.string.school_classic), school == School.CLASSIC) { school = School.CLASSIC }
        Chip(stringResource(R.string.school_nadi), school == School.NADI) { school = School.NADI }
        Chip(stringResource(R.string.school_nodes), school == School.NODES) { school = School.NODES }
    }

    if (KpSignificatorEngine.hasPunarphoo(result)) {
        Text(
            stringResource(R.string.punarphoo_present),
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.error
        )
    }

    when (school) {
        School.CLASSIC -> ClassicTables(result, tamil)
        School.NADI -> NadiTable(result, tamil)
        School.NODES -> NodesTable(result, tamil)
        else -> ClassicTables(result, tamil)
    }
}

/** Cuspal-links tab (spec section 4.3 tab 4): Devaraj and Baskaran school tables. */
@Composable
fun CuspalLinksSection(result: ChartResult, tamil: Boolean) {
    var school by remember { mutableStateOf(School.DEVARAJ) }
    val birthInstant = result.input.localDateTime.atZone(result.input.zoneId).toInstant()
    val active = remember(result) {
        Vimshottari.runningChain(birthInstant, result.moon.siderealLon, Instant.now(), levels = 2)
            .map { it.lord }.toSet()
    }

    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)
    ) {
        Chip(stringResource(R.string.school_devaraj), school == School.DEVARAJ) { school = School.DEVARAJ }
        Chip(stringResource(R.string.school_baskaran), school == School.BASKARAN) { school = School.BASKARAN }
    }

    when (school) {
        School.BASKARAN -> BaskaranTables(result, tamil)
        else -> DevarajTables(result, tamil, active)
    }
}

@Composable
private fun ClassicTables(result: ChartResult, tamil: Boolean) {
    val sig = remember(result) { KpSignificatorEngine.houseSignificators(result) }
    val subMap = remember(result) { KpSignificatorEngine.subLordMap(result) }
    // House-wise: Bhava | A | B | C | D | E (cuspal sub-lord)
    val rows = sig.map { s ->
        listOf(
            s.house.toString(),
            grahaListShort(s.levelA.filter { it in Names.GRAHAS_9 }, tamil),
            grahaListShort(s.levelB.filter { it in Names.GRAHAS_9 }, tamil),
            grahaListShort(s.levelC.filter { it in Names.GRAHAS_9 }, tamil),
            grahaListShort(s.levelD.filter { it in Names.GRAHAS_9 }, tamil),
            if (s.levelE in Names.GRAHAS_9) s.levelE.short(tamil) else "–"
        )
    }
    ScrollTable(
        header = listOf(stringResource(R.string.bhava), "A (100%)", "B (75%)", "C (50%)", "D (25%)", "E"),
        widths = listOf(44.dp, 150.dp, 150.dp, 150.dp, 110.dp, 60.dp),
        rows = rows
    )
    // Planet-wise: Planet | A | B | C | D | Sub-Lord Of
    val planetRows = result.planets.filter { it.graha in Names.GRAHAS_9 }.map { pos ->
        val p = pos.graha
        fun housesWhere(sel: (KpSignificatorEngine.HouseSignificators) -> List<Graha>): String =
            houseListShort(sig.filter { p in sel(it) }.map { it.house })
        listOf(
            p.short(tamil),
            housesWhere { it.levelA },
            housesWhere { it.levelB },
            housesWhere { it.levelC },
            housesWhere { it.levelD },
            houseListShort(subMap[p].orEmpty())
        )
    }
    ScrollTable(
        header = listOf(stringResource(R.string.planet), "A", "B", "C", "D", stringResource(R.string.cuspal_sub)),
        widths = listOf(64.dp, 110.dp, 110.dp, 110.dp, 110.dp, 120.dp),
        rows = planetRows
    )
}

@Composable
private fun DevarajTables(result: ChartResult, tamil: Boolean, active: Set<Graha>) {
    val links = remember(result, active) { KpSignificatorEngine.planetLinks(result, active) }
    val planetRows = links.filter { it.planet in Names.GRAHAS_9 }.mapIndexed { idx, l ->
        val markers = buildString {
            if (l.untenanted) append("+")
            if (l.inOwnStarOrSub) append("^")
            if (l.isSubSubLordOfCusp) append("#")
            if (l.isCurrentDashaBhukti) append("*")
        }
        listOf(
            (idx + 1).toString(),
            if (markers.isEmpty()) l.planet.short(tamil) else "${l.planet.short(tamil)}$markers",
            l.starLord.short(tamil),
            l.subLord.short(tamil),
            houseListShort(l.effectiveLinks)
        )
    }
    ScrollTable(
        header = listOf("SN", stringResource(R.string.planet), stringResource(R.string.star_lord), stringResource(R.string.sub_lord), stringResource(R.string.effective_links)),
        widths = listOf(30.dp, 88.dp, 76.dp, 76.dp, 140.dp),
        rows = planetRows
    )
    val cuspLinks = remember(result, active) { KpSignificatorEngine.cuspLinks(result, active) }
    val cuspRows = cuspLinks.map { c ->
        val markers = buildString {
            if (c.aPlacedInThisHouse) append("$")
            if (c.subLordA in active) append("*")
        }
        listOf(
            c.house.toString(),
            if (markers.isEmpty()) c.subLordA.short(tamil) else "${c.subLordA.short(tamil)}$markers",
            c.aStarLord.short(tamil),
            c.aSubLord.short(tamil),
            houseListShort(c.effectiveLinks)
        )
    }
    ScrollTable(
        header = listOf("CUS", stringResource(R.string.cuspal_sub), stringResource(R.string.star_lord), stringResource(R.string.sub_lord), stringResource(R.string.effective_links)),
        widths = listOf(38.dp, 88.dp, 86.dp, 86.dp, 112.dp),
        rows = cuspRows
    )
    Text(
        stringResource(R.string.legend_devaraj),
        modifier = Modifier.padding(top = 6.dp),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun BaskaranTables(result: ChartResult, tamil: Boolean) {
    val cusps = remember(result) { KpSignificatorEngine.baskaranCusps(result) }
    val cuspRows = cusps.map { c ->
        listOf(
            c.house.toString(),
            c.subLord.short(tamil),
            c.subLordHouse.toString(),
            c.subLordStarLordHouse.toString(),
            c.subLordSubLordHouse.toString()
        )
    }
    ScrollTable(
        header = listOf("CUS", stringResource(R.string.cuspal_sub), stringResource(R.string.bhava), stringResource(R.string.star_lord), stringResource(R.string.sub_lord)),
        widths = listOf(40.dp, 90.dp, 60.dp, 90.dp, 90.dp),
        rows = cuspRows
    )
    val planets = remember(result) { KpSignificatorEngine.baskaranPlanets(result) }
    val planetRows = planets.filter { it.planet in Names.GRAHAS_9 }.map { p ->
        listOf(
            p.planet.short(tamil),
            houseListShort(p.significatorHouses),
            houseListShort(p.cusps)
        )
    }
    ScrollTable(
        header = listOf(stringResource(R.string.planet), stringResource(R.string.significator_houses), stringResource(R.string.cusps_col)),
        widths = listOf(64.dp, 190.dp, 120.dp),
        rows = planetRows
    )
}

@Composable
private fun NadiTable(result: ChartResult, tamil: Boolean) {
    val rowsData = remember(result) { KpSignificatorEngine.nadi(result) }
    val rows = rowsData.filter { it.planet in Names.GRAHAS_9 }.map { r ->
        listOf(
            r.planet.short(tamil),
            houseListShort(r.ownHouses),
            houseListShort(r.starLordHouses),
            houseListShort(r.subLordHouses)
        )
    }
    ScrollTable(
        header = listOf(
            stringResource(R.string.planet),
            stringResource(R.string.nadi_own_houses),
            stringResource(R.string.star_lord),
            stringResource(R.string.sub_lord)
        ),
        widths = listOf(70.dp, 150.dp, 150.dp, 150.dp),
        rows = rows
    )
}

@Composable
private fun NodesTable(result: ChartResult, tamil: Boolean) {
    val (rahu, ketu) = remember(result) { KpSignificatorEngine.nodesRepresent(result) }
    listOf(rahu, ketu).forEach { rep ->
        val method = when (rep.method) {
            KpSignificatorEngine.NodeMethod.CONJUNCTION -> stringResource(R.string.node_method_conj)
            KpSignificatorEngine.NodeMethod.ASPECT -> stringResource(R.string.node_method_aspect)
            KpSignificatorEngine.NodeMethod.STAR_LORD -> stringResource(R.string.node_method_star)
            KpSignificatorEngine.NodeMethod.SIGN_LORD -> stringResource(R.string.node_method_sign)
        }
        Column(Modifier.padding(top = 8.dp)) {
            Text(
                "${rep.node.name(tamil)} — $method",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold
            )
            Row(Modifier.padding(top = 2.dp)) {
                Text(stringResource(R.string.represented_houses) + ": ", fontSize = 13.sp)
                Text(houseListShort(rep.houses), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            Row {
                Text(stringResource(R.string.represented_planets) + ": ", fontSize = 13.sp)
                Text(grahaListShort(rep.planets.filter { it in Names.GRAHAS_9 }, tamil), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

// ---------- Aspects ----------

@Composable
fun AspectsSection(result: ChartResult, tamil: Boolean) {
    val pairs = remember(result) {
        KpAspectEngine.planetPairs(result).filter { it.a in Names.GRAHAS_9 && it.b in Names.GRAHAS_9 }
    }
    val cusps = remember(result) {
        KpAspectEngine.planetCusps(result).filter { it.planet in Names.GRAHAS_9 }
    }
    fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)

    Text(
        stringResource(R.string.planet) + " ↔ " + stringResource(R.string.planet) + " (${pairs.size})",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp)
    )
    // Column header (Aspect | Orb | Weight) shared by both lists
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 6.dp, vertical = 5.dp)
    ) {
        Text("", Modifier.weight(0.95f), fontSize = 12.sp)
        Text(stringResource(R.string.aspect_col), Modifier.weight(1.15f), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.orb_col), Modifier.width(60.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End)
        Text(stringResource(R.string.weight_col), Modifier.width(60.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End)
    }
    pairs.forEach { pa ->
        Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
            Text(
                "${pa.a.short(tamil)} – ${pa.b.short(tamil)}",
                Modifier.weight(0.95f),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                softWrap = false
            )
            Text(
                pa.hit.def.short(tamil),
                Modifier.weight(1.15f),
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false
            )
            Text(
                "${fmt2(pa.hit.orbDeg)}°",
                Modifier.width(60.dp),
                fontSize = 13.sp,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.End
            )
            Text(
                fmt2(pa.hit.weight),
                Modifier.width(60.dp),
                color = MaterialTheme.colorScheme.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false
            )
        }
    }

    Text(
        stringResource(R.string.planet) + " → " + stringResource(R.string.bhava) + " (${cusps.size})",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 10.dp)
    )
    cusps.forEach { ca ->
        Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
            Text(
                "${ca.planet.short(tamil)} → ${ca.house}",
                Modifier.weight(0.95f),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                softWrap = false
            )
            Text(
                ca.hit.def.short(tamil),
                Modifier.weight(1.15f),
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false
            )
            Text(
                "${fmt2(ca.hit.orbDeg)}°",
                Modifier.width(60.dp),
                fontSize = 13.sp,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.End
            )
            Text(
                fmt2(ca.hit.weight),
                Modifier.width(60.dp),
                color = MaterialTheme.colorScheme.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

// ---------- Panchangam at birth ----------

internal data class DaySunTimes(
    val prevSunset: Instant?,
    val sunrise: Instant?,
    val sunset: Instant?,
    val nextSunrise: Instant?
)

internal fun jdToInstant(jd: Double): Instant? =
    if (jd > 0.0) Instant.ofEpochMilli(Math.round((jd - 2440587.5) * 86_400_000.0)) else null

internal fun instantToJd(instant: Instant): Double = instant.toEpochMilli() / 86_400_000.0 + 2440587.5

@Composable
internal fun rememberSunTimes(result: ChartResult): DaySunTimes? {
    val context = LocalContext.current
    var times by remember(result) { mutableStateOf<DaySunTimes?>(null) }
    LaunchedEffect(result) {
        withContext(Dispatchers.IO) {
            val input = result.input
            SwissEphBridge.ensureEphemerisFiles(context.applicationContext)
            val localDate = input.localDateTime.toLocalDate()
            val jdMidnight = AstroMath.juldayUt(localDate.atStartOfDay(), input.zoneId)
            val lon = input.longitudeDeg
            val lat = input.latitudeDeg
            val prevSunset = jdToInstant(SwissEphBridge.riseTrans(jdMidnight - 1.1, lon, lat, SwissEphBridge.SE_CALC_SET))
            val sunriseJd = SwissEphBridge.riseTrans(jdMidnight - 0.25, lon, lat, SwissEphBridge.SE_CALC_RISE)
            val sunrise = jdToInstant(sunriseJd)
            val sunset = if (sunriseJd > 0.0) {
                jdToInstant(SwissEphBridge.riseTrans(sunriseJd + 0.02, lon, lat, SwissEphBridge.SE_CALC_SET))
            } else null
            val nextSunrise = if (sunset != null) {
                jdToInstant(SwissEphBridge.riseTrans(instantToJd(sunset) + 0.02, lon, lat, SwissEphBridge.SE_CALC_RISE))
            } else null
            times = DaySunTimes(prevSunset, sunrise, sunset, nextSunrise)
        }
    }
    return times
}

private fun weekdayName(day: DayOfWeek, tamil: Boolean): String {
    if (!tamil) return day.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH)
    return when (day) {
        DayOfWeek.MONDAY -> "திங்கட்கிழமை"
        DayOfWeek.TUESDAY -> "செவ்வாய்க்கிழமை"
        DayOfWeek.WEDNESDAY -> "புதன்கிழமை"
        DayOfWeek.THURSDAY -> "வியாழக்கிழமை"
        DayOfWeek.FRIDAY -> "வெள்ளிக்கிழமை"
        DayOfWeek.SATURDAY -> "சனிக்கிழமை"
        DayOfWeek.SUNDAY -> "ஞாயிற்றுக்கிழமை"
    }
}

@Composable
private fun PanchRow(label: String, value: String) {
    val tamil = LocalContext.current.resources.configuration.locales.get(0)?.language == "ta"
    val size = if (tamil) 14.5.sp else 13.sp
    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Text(
            label,
            Modifier.weight(0.92f),
            fontSize = size,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            Modifier.weight(1.08f),
            fontSize = size,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun PanchangamSection(result: ChartResult, tamil: Boolean) {
    val input = result.input
    val zone = input.zoneId
    val birth = input.localDateTime.atZone(zone).toInstant()
    val sunLon = result.planet(Graha.SUN).siderealLon
    val moon = result.moon
    val tithi = remember(result) { PanchangamEngine.tithi(sunLon, moon.siderealLon) }
    val yoga = remember(result) { PanchangamEngine.yogaIndex(sunLon, moon.siderealLon) }
    val karana = remember(result) { PanchangamEngine.karanaIndex(sunLon, moon.siderealLon) }
    val localDate = input.localDateTime.toLocalDate()
    val times = rememberSunTimes(result)
    val timeFmt = remember { DateTimeFormatter.ofPattern("hh:mm a") }

    fun fmtTime(i: Instant?): String = i?.atZone(zone)?.format(timeFmt) ?: "–"

    Column {
        PanchRow(stringResource(R.string.weekday), weekdayName(localDate.dayOfWeek, tamil))
        val paksha = if (tithi.waxing) stringResource(R.string.paksha_waxing) else stringResource(R.string.paksha_waning)
        PanchRow(stringResource(R.string.tithi), "${PanchangamEngine.tithiName(tithi, tamil)} · $paksha")
        PanchRow(stringResource(R.string.tithi_lord), PanchangamEngine.tithiLord(tithi.index).name(tamil))
        PanchRow(
            stringResource(R.string.yoga_s),
            PanchangamEngine.yogaName(yoga, tamil) + " · " + PanchangamEngine.yogaLord(yoga).name(tamil)
        )
        PanchRow(stringResource(R.string.karana), PanchangamEngine.karanaName(karana, tamil))
        PanchRow(
            stringResource(R.string.star),
            "${Names.star(moon.starIndex, tamil)}-${moon.pada}"
        )
        PanchRow(stringResource(R.string.star_lord), moon.starLord.name(tamil))
        PanchRow(
            stringResource(R.string.nakshatra_devata),
            PanchangamEngine.nakshatraDevataName(moon.starIndex, tamil)
        )
        PanchRow(
            stringResource(R.string.tamil_year),
            PanchangamEngine.tamilYearName(localDate, tamil)
        )
        val sunSign = result.planet(Graha.SUN).signIndex
        PanchRow(
            stringResource(R.string.tamil_month),
            PanchangamEngine.tamilMonthName(sunSign, tamil) + " · " +
                stringResource(R.string.season) + ": " + PanchangamEngine.seasonName(sunSign, tamil)
        )

        val sr = times?.sunrise
        val ss = times?.sunset
        val nsr = times?.nextSunrise
        if (times != null) {
            PanchRow(stringResource(R.string.sunrise), fmtTime(sr))
            PanchRow(stringResource(R.string.sunset), fmtTime(ss))
            if (sr != null && ss != null && !birth.isBefore(sr)) {
                PanchRow(
                    stringResource(R.string.brahma_muhurtham),
                    "${fmtTime(sr.minusSeconds(96 * 60))}–${fmtTime(sr.minusSeconds(48 * 60))}"
                )
                if (!birth.isAfter(ss)) {
                    val nazhigai = (birth.toEpochMilli() - sr.toEpochMilli()) / 1_440_000.0
                    PanchRow(
                        stringResource(R.string.udhayathi_nazhigai),
                        "%.2f".format(nazhigai)
                    )
                }
            }
            if (sr != null && ss != null && nsr != null && !birth.isBefore(sr)) {
                val hora = PanchangamEngine.horaLordAt(sr, ss, nsr, birth, localDate.dayOfWeek)
                PanchRow(stringResource(R.string.hora_lord), hora.name(tamil))
            }
            if (sr != null && ss != null) {
                val rk = PanchangamEngine.kalamWindow(PanchangamEngine.KalamKind.RAHU_KALAM, localDate.dayOfWeek, sr, ss)
                val yg = PanchangamEngine.kalamWindow(PanchangamEngine.KalamKind.YAMAGANDAM, localDate.dayOfWeek, sr, ss)
                val gl = PanchangamEngine.kalamWindow(PanchangamEngine.KalamKind.GULIKAI, localDate.dayOfWeek, sr, ss)
                PanchRow(stringResource(R.string.rahu_kalam), "${fmtTime(rk.first)}–${fmtTime(rk.second)}")
                PanchRow(stringResource(R.string.yamagandam), "${fmtTime(yg.first)}–${fmtTime(yg.second)}")
                PanchRow(stringResource(R.string.gulikai), "${fmtTime(gl.first)}–${fmtTime(gl.second)}")
            }
            // Panchapakshi state at the birth instant
            val ps = times.prevSunset
            val bird = PanchangamEngine.birdOfStar(moon.starIndex)
            val seg: Triple<DayOfWeek, Boolean, Double>? = when {
                sr != null && ss != null && !birth.isBefore(sr) && birth.isBefore(ss) ->
                    Triple(localDate.dayOfWeek, true, (birth.toEpochMilli() - sr.toEpochMilli()).toDouble() / (ss.toEpochMilli() - sr.toEpochMilli()).coerceAtLeast(1L))
                ss != null && nsr != null && !birth.isBefore(ss) && birth.isBefore(nsr) ->
                    Triple(localDate.dayOfWeek, false, (birth.toEpochMilli() - ss.toEpochMilli()).toDouble() / (nsr.toEpochMilli() - ss.toEpochMilli()).coerceAtLeast(1L))
                ps != null && sr != null && !birth.isBefore(ps) && birth.isBefore(sr) ->
                    Triple(localDate.minusDays(1).dayOfWeek, false, (birth.toEpochMilli() - ps.toEpochMilli()).toDouble() / (sr.toEpochMilli() - ps.toEpochMilli()).coerceAtLeast(1L))
                else -> null
            }
            if (seg != null) {
                val state = PanchangamEngine.pakshiState(bird, seg.first, tithi.waxing, seg.second, seg.third)
                PanchRow(stringResource(R.string.pakshi), bird.name(tamil))
                PanchRow(stringResource(R.string.pakshi_activity), state.activity.name(tamil))
                if (state.isPadupakshi) {
                    PanchRow(stringResource(R.string.padupakshi), bird.name(tamil))
                }
            } else {
                PanchRow(stringResource(R.string.pakshi), bird.name(tamil))
            }
        }

        val avk = PanchangamEngine.avkahada(moon.signIndex, moon.starIndex)
        PanchRow(stringResource(R.string.varna), avk.varna.name(tamil))
        PanchRow(stringResource(R.string.tatwa), avk.tatwa.name(tamil))
        PanchRow(stringResource(R.string.nadi_type), avk.nadi.name(tamil))
        PanchRow(stringResource(R.string.gana), avk.gana.name(tamil))
    }
}

// ---------- Vargas ----------

@Composable
fun VargaSection(result: ChartResult, tamil: Boolean) {
    var varga by remember { mutableStateOf(1) }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)
    ) {
        Vargas.SUPPORTED.forEach { v ->
            Chip("D$v", varga == v) { varga = v }
        }
    }
    val synthetic = remember(result, varga) {
        fun vLon(lon: Double): Double =
            Vargas.signOf(lon, varga) * 30.0 + Vargas.degreeInVargaSign(lon, varga)
        result.copy(
            ascendantSidereal = vLon(result.ascendantSidereal),
            planets = result.planets.map { p ->
                p.copy(
                    signIndex = Vargas.signOf(p.siderealLon, varga),
                    siderealLon = vLon(p.siderealLon)
                )
            }
        )
    }
    SouthIndianChart(synthetic, tamil, Names.vargaCenter(varga, tamil))
}
