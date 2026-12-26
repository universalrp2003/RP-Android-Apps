package com.universalrp.rpastrology.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalrp.rpastrology.R
import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartProfile
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.ProfileStore
import com.universalrp.rpastrology.engine.SwissEphBridge
import com.universalrp.rpastrology.kp.AshtakavargaEngine
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.PanchangamEngine
import com.universalrp.rpastrology.kp.PoruthamEngine
import com.universalrp.rpastrology.kp.ShadbalaEngine
import com.universalrp.rpastrology.kp.Tarabala
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Phase-6 reference sections (requested 2026-12-26): Tarabalam,
 * Hora Chart, Ashtakavarga (SAV + BAV), Shadbala + Bhava Bala bars,
 * and the ten-porutham marriage match. All calculations reuse the
 * pure engines in the kp package.
 */

// ---------------------------------------------------------------------
// Shared helpers
// ---------------------------------------------------------------------

internal data class SunTimes3(
    val prevSunset: Instant?,
    val sunrise: Instant?,
    val sunset: Instant?,
    val nextSunrise: Instant?
)

/** Sunrise/sunset/next-sunrise around local midnight of [date] (IO thread). */
internal fun sunTimesForDay(
    context: Context,
    date: LocalDate,
    zone: ZoneId,
    lat: Double,
    lon: Double
): SunTimes3 {
    SwissEphBridge.ensureEphemerisFiles(context.applicationContext)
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
        jdToInstant(SwissEphBridge.riseTrans(instantToJd(sunset) + 0.02, lon, lat, SwissEphBridge.SE_CALC_RISE))
    } else null
    return SunTimes3(prevSunset, sunrise, sunset, nextSunrise)
}

@Composable
private fun P6LabelValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            label,
            Modifier.weight(1f),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
        Text(
            value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun P6Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .clip(shape)
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surface
            )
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

private val SIGN_SHORT_EN = listOf(
    "Ari", "Tau", "Gem", "Can", "Leo", "Vir", "Lib", "Sco", "Sag", "Cap", "Aqu", "Pis"
)
private val SIGN_SHORT_TA = listOf(
    "மேஷ", "ரிஷ", "மிது", "கட", "சிம்", "கன்", "து", "விரி", "தனு", "மக", "கும்", "மீன"
)

private fun signShort(index: Int, tamil: Boolean): String =
    (if (tamil) SIGN_SHORT_TA else SIGN_SHORT_EN)[index.coerceIn(0, 11)]

// ---------------------------------------------------------------------
// Tarabalam
// ---------------------------------------------------------------------

@Composable
fun TarabalamSection(result: ChartResult, tamil: Boolean) {
    val context = LocalContext.current
    val zone = result.input.zoneId
    var transitMoonStar by remember(result) { mutableStateOf<Int?>(null) }
    var transitPada by remember(result) { mutableStateOf(0) }
    var transitAt by remember(result) { mutableStateOf<LocalDateTime?>(null) }

    LaunchedEffect(result) {
        val now = LocalDateTime.now(zone)
        val moon = withContext(Dispatchers.IO) {
            ChartEngine.calculate(context, result.input.copy(localDateTime = now)).moon
        }
        transitMoonStar = moon.starIndex
        transitPada = moon.pada
        transitAt = now
    }

    val birthStar = result.moon.starIndex
    val timeFmt = remember { DateTimeFormatter.ofPattern("dd-MM-yyyy hh:mm:ss a") }
    val tStar = transitMoonStar

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (tStar == null) {
            CircularProgressIndicator()
        } else {
            val tara = Tarabala.of(birthStar, tStar)
            P6LabelValue(
                stringResource(R.string.tara_transit_for),
                transitAt?.format(timeFmt) ?: "–"
            )
            P6LabelValue(
                stringResource(R.string.star),
                "${Names.star(birthStar, tamil)}-${result.moon.pada}"
            )
            P6LabelValue(
                stringResource(R.string.tab_tarabalam) + " · " + tara.name(tamil),
                "${Names.star(tStar, tamil)}-$transitPada"
            )
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.tab_tarabalam),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "${Names.star(tStar, tamil)}: ${tara.name(tamil)} — ${tara.quality(tamil)}",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        tara.meaning(tamil),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            // Nine-tara reference list from the birth star.
            Tarabala.all().forEach { t ->
                val starIdx = (birthStar + t.count - 1) % 27
                val isCurrent = t == tara
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (isCurrent) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface
                        )
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        "${t.count}. ${Names.star(starIdx, tamil)}",
                        Modifier.weight(1f),
                        fontSize = 13.sp,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        "${t.name(tamil)} · ${t.quality(tamil)}",
                        fontSize = 13.sp,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------
// Hora Chart
// ---------------------------------------------------------------------

@Composable
fun HoraSection(result: ChartResult, tamil: Boolean) {
    val context = LocalContext.current
    val input = result.input
    val zone = input.zoneId
    val today = remember { LocalDate.now(zone) }
    var times by remember(today) { mutableStateOf<SunTimes3?>(null) }

    LaunchedEffect(today) {
        times = withContext(Dispatchers.IO) {
            sunTimesForDay(context, today, zone, input.latitudeDeg, input.longitudeDeg)
        }
    }

    val timeFmt = remember { DateTimeFormatter.ofPattern("hh:mm a") }
    val dateFmt = remember { DateTimeFormatter.ofPattern("dd-MM-yyyy") }
    fun fmt(i: Instant?): String = i?.atZone(zone)?.format(timeFmt) ?: "–"

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val t = times
        if (t == null || t.sunrise == null || t.sunset == null || t.nextSunrise == null) {
            CircularProgressIndicator()
        } else {
            val sunrise = t.sunrise
            val sunset = t.sunset
            val nextSunrise = t.nextSunrise
            val weekdayAtSunrise = sunrise.atZone(zone).dayOfWeek
            P6LabelValue(
                stringResource(R.string.weekday),
                weekdayAtSunrise.getDisplayName(
                    TextStyle.FULL, Locale(if (tamil) "ta" else "en")
                ) + " · " + today.format(dateFmt)
            )
            P6LabelValue(stringResource(R.string.sunrise), fmt(sunrise))
            P6LabelValue(stringResource(R.string.sunset), fmt(sunset))
            val slots = remember(sunrise, sunset, nextSunrise) {
                PanchangamEngine.horas(sunrise, sunset, nextSunrise, weekdayAtSunrise)
            }
            val now = Instant.now()
            slots.forEach { slot ->
                val isCurrent = !now.isBefore(slot.start) && now.isBefore(slot.end)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (isCurrent) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface
                        )
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${slot.index + 1}",
                        Modifier.width(30.dp),
                        fontSize = 13.sp,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                    )
                    Text(
                        slot.lord.name(tamil) + if (isCurrent) "  ●" else "",
                        Modifier.weight(1f),
                        fontSize = 13.sp,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        "${fmt(slot.start)} – ${fmt(slot.end)}",
                        fontSize = 13.sp,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------
// Ashtakavarga
// ---------------------------------------------------------------------

private val SAV_CELLS: List<Int?> = listOf(
    11, 0, 1, 2,
    10, null, null, 3,
    9, null, null, 4,
    8, 7, 6, 5
)

@Composable
fun AshtakavargaSection(result: ChartResult, tamil: Boolean) {
    val bavs = remember(result) { AshtakavargaEngine.allBav(result) }
    val sav = remember(bavs) { AshtakavargaEngine.sav(bavs) }
    val lineColor = MaterialTheme.colorScheme.outline

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.ashtaka_sav),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Column(Modifier.fillMaxWidth()) {
            for (r in 0 until 4) {
                Row(Modifier.fillMaxWidth()) {
                    for (c in 0 until 4) {
                        val sign = SAV_CELLS[r * 4 + c]
                        if (sign == null) {
                            Box(Modifier.weight(1f).aspectRatio(0.85f))
                        } else {
                            Column(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(0.85f)
                                    .border(1.dp, lineColor)
                                    .padding(2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    signShort(sign, tamil),
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    sav[sign].toString(),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
        Text(
            stringResource(R.string.ashtaka_bav),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Row {
                Box(Modifier.width(92.dp).padding(4.dp)) {
                    Text(
                        stringResource(R.string.planet),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                for (s in 0..11) {
                    Box(Modifier.width(36.dp).padding(4.dp), contentAlignment = Alignment.Center) {
                        Text(
                            signShort(s, tamil),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                Box(Modifier.width(44.dp).padding(4.dp), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.total_q),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )
                }
            }
            AshtakavargaEngine.OWNERS.forEachIndexed { rowIdx, graha ->
                val arr = bavs.getValue(graha)
                Row(
                    Modifier.background(
                        if (rowIdx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant
                        else MaterialTheme.colorScheme.surface
                    )
                ) {
                    Box(Modifier.width(92.dp).padding(4.dp)) {
                        Text(
                            graha.name(tamil),
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    for (s in 0..11) {
                        Box(
                            Modifier
                                .width(36.dp)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (arr[s] >= 4) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surface
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                arr[s].toString(),
                                fontSize = 12.sp,
                                fontWeight = if (arr[s] >= 4) FontWeight.Bold else FontWeight.Normal,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    Box(Modifier.width(44.dp).padding(4.dp), contentAlignment = Alignment.Center) {
                        Text(
                            arr.sum().toString(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------
// Shadbala + Bhava Bala
// ---------------------------------------------------------------------

@Composable
fun ShadbalaSection(result: ChartResult, tamil: Boolean) {
    val zone = result.input.zoneId
    val birth = remember(result) { result.input.localDateTime.atZone(zone).toInstant() }
    val times = rememberSunTimes(result)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (times == null) {
            CircularProgressIndicator()
        } else {
            val weekdayAtSunrise = times.sunrise?.atZone(zone)?.dayOfWeek
                ?: result.input.localDateTime.dayOfWeek
            val balas = remember(result, times) {
                ShadbalaEngine.compute(
                    result, birth,
                    times.prevSunset, times.sunrise, times.sunset, times.nextSunrise,
                    weekdayAtSunrise
                )
            }
            balas.filter { it.graha in Names.GRAHAS_9 }.forEach { bala ->
                val pct = (bala.total / ShadbalaEngine.MAX_TOTAL * 100).toInt()
                Card(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(Modifier.fillMaxWidth()) {
                            Text(
                                bala.graha.name(tamil),
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                "%.1f · %d%%".format(bala.total, pct),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (bala.total / ShadbalaEngine.MAX_TOTAL).toFloat() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        Text(
                            "Uchcha %.1f · Saptavarga %.1f · Kendradi %.1f · Drekkana %.1f · " +
                                "Oja-Yugma %.1f · Dig %.1f · Kala %.1f · Cheshta %.1f".format(
                                bala.uchcha, bala.saptavarga, bala.kendradi, bala.drekkana,
                                bala.ojaYugma, bala.dig, bala.kala, bala.cheshta
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            val bhavaBala = remember(balas) { ShadbalaEngine.bhavaBala(result, balas) }
            val maxBhava = bhavaBala.maxOrNull() ?: 1.0
            Text(
                stringResource(R.string.bhava_bala),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Card(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    bhavaBala.forEachIndexed { idx, value ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "${idx + 1}",
                                Modifier.width(30.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                            LinearProgressIndicator(
                                progress = { (value / maxBhava).toFloat() },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp)),
                                color = MaterialTheme.colorScheme.tertiary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                            Text(
                                "%.0f".format(value),
                                Modifier.width(52.dp),
                                fontSize = 12.sp,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
            Text(
                stringResource(R.string.shadbala_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ---------------------------------------------------------------------
// Porutham (ten-porutham match)
// ---------------------------------------------------------------------

@Composable
fun PoruthamSection(
    result: ChartResult,
    tamil: Boolean,
    onPartnerSelected: (starIndex: Int, signIndex: Int) -> Unit
) {
    val context = LocalContext.current
    val nativeStar = result.moon.starIndex
    val nativeSign = result.moon.signIndex

    var mode by remember { mutableStateOf(0) } // 0 manual, 1 saved profile
    var partnerStar by remember { mutableStateOf(nativeStar) }
    var partnerSign by remember { mutableStateOf(nativeSign) }
    var profiles by remember { mutableStateOf<List<ChartProfile>>(emptyList()) }
    var selectedProfileId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(Unit) {
        profiles = withContext(Dispatchers.IO) {
            ProfileStore(context.applicationContext).load()
        }
    }
    LaunchedEffect(selectedProfileId, profiles) {
        val p = profiles.firstOrNull { it.id == selectedProfileId }
        if (p != null) {
            val moon = withContext(Dispatchers.IO) {
                ChartEngine.calculate(
                    context,
                    BirthInput(
                        name = p.name,
                        localDateTime = LocalDateTime.of(
                            LocalDate.parse(p.dateIso), LocalTime.parse(p.timeHms)
                        ),
                        zoneId = ZoneId.of(p.zoneId),
                        latitudeDeg = p.lat,
                        longitudeDeg = p.lon
                    )
                ).moon
            }
            partnerStar = moon.starIndex
            partnerSign = moon.signIndex
        }
    }
    LaunchedEffect(partnerStar, partnerSign) {
        onPartnerSelected(partnerStar, partnerSign)
    }

    val report = remember(nativeStar, nativeSign, partnerStar, partnerSign) {
        PoruthamEngine.match(nativeStar, nativeSign, partnerStar, partnerSign)
    }
    val scheme = MaterialTheme.colorScheme

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.porutham_roles),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            P6Chip(stringResource(R.string.porutham_manual), mode == 0) { mode = 0 }
            P6Chip(stringResource(R.string.porutham_saved), mode == 1) { mode = 1 }
        }
        if (mode == 1) {
            if (profiles.isEmpty()) {
                Text(
                    stringResource(R.string.no_profiles),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    profiles.forEach { p ->
                        P6Chip(p.name.ifBlank { "–" }, selectedProfileId == p.id) {
                            selectedProfileId = p.id
                        }
                    }
                }
            }
        } else {
            Text(
                stringResource(R.string.porutham_partner_star),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (s in 0..26) {
                    P6Chip(Names.star(s, tamil), partnerStar == s) { partnerStar = s }
                }
            }
            Text(
                stringResource(R.string.porutham_partner_sign),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (s in 0..11) {
                    P6Chip(Names.sign(s, tamil), partnerSign == s) { partnerSign = s }
                }
            }
        }

        val scoreText = if (report.totalScore % 1.0 == 0.0) {
            report.totalScore.toInt().toString()
        } else {
            "%.1f".format(report.totalScore)
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.porutham_score, scoreText),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.primary
                )
                Text(
                    stringResource(
                        R.string.porutham_gates,
                        if (report.rajjuMet) "✓" else "✗",
                        if (report.vedhaMet) "✓" else "✗"
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (report.rajjuMet && report.vedhaMet) scheme.onSurface
                    else scheme.error
                )
                Text(
                    "${stringResource(R.string.porutham_partner_ready)}: " +
                        "${Names.star(partnerStar, tamil)} · ${Names.sign(partnerSign, tamil)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }

        report.rows.forEach { porutham ->
            val statusColor = when (porutham.status) {
                PoruthamEngine.Status.MATCH -> scheme.primary
                PoruthamEngine.Status.PARTIAL -> scheme.tertiary
                PoruthamEngine.Status.MISMATCH -> scheme.error
            }
            val statusIcon = when (porutham.status) {
                PoruthamEngine.Status.MATCH -> "✓"
                PoruthamEngine.Status.PARTIAL -> "◐"
                PoruthamEngine.Status.MISMATCH -> "✗"
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            porutham.name(tamil),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            "$statusIcon ${porutham.status.label(tamil)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        porutham.detail(tamil),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
