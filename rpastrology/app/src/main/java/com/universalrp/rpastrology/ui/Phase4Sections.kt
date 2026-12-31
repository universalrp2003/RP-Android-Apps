package com.universalrp.rpastrology.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalrp.rpastrology.R
import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.kp.FiveLevels
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.KpSignificatorEngine
import com.universalrp.rpastrology.kp.Nakshatra
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.RulingPlanets
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Gold-on-band section heading (Phase 3/4 colour scheme): section titles
 * use the primary gold on the lighter surface-variant band with a gold
 * accent bar, so headings, labels (pale blue / sky) and values (near
 * white) stay visually distinct everywhere.
 */
@Composable
fun SectionHeader(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(4.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primary)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium
        )
    }
}

/** Date + time picker buttons with the standard dialogs (shared by all screens). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimeButtons(
    date: LocalDate,
    time: LocalTime,
    tamil: Boolean,
    onDate: (LocalDate) -> Unit,
    onTime: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
    /** Compact single-row mode (owner 0.8.8, Transit): Date | center | Time at 36dp. */
    centerAction: (@Composable () -> Unit)? = null
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    if (centerAction == null) {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { showDatePicker = true }, Modifier.weight(1f)) {
                Text("${stringResource(R.string.date)}: ${dateFormatter(tamil).format(date)}")
            }
            Button(onClick = { showTimePicker = true }, Modifier.weight(1f)) {
                val tf = DateTimeFormatter.ofPattern(
                    "hh:mm:ss a", if (tamil) Locale("ta") else Locale.ENGLISH
                )
                Text("${stringResource(R.string.time)}: ${tf.format(time)}")
            }
        }
    } else {
        Row(
            modifier,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { showDatePicker = true },
                modifier = Modifier.weight(1f).height(36.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 0.dp)
            ) {
                Text(
                    "${stringResource(R.string.date)}: ${dateFormatter(tamil).format(date)}",
                    fontSize = 12.sp, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            centerAction()
            Button(
                onClick = { showTimePicker = true },
                modifier = Modifier.weight(1f).height(36.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 0.dp)
            ) {
                val tf = DateTimeFormatter.ofPattern(
                    "hh:mm a", if (tamil) Locale("ta") else Locale.ENGLISH
                )
                Text(
                    "${stringResource(R.string.time)}: ${tf.format(time)}",
                    fontSize = 12.sp, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        }
    }

    if (showDatePicker) {
        val millis = com.universalrp.rpastrology.kp.SlashDate.pickerSafe(date)
            .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = millis,
            yearRange = com.universalrp.rpastrology.kp.SlashDate.PICKER_YEARS
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        onDate(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    showDatePicker = false
                }) { Text(if (tamil) "சரி" else "OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(if (tamil) "ரத்து" else "Cancel")
                }
            }
        ) {
            DatePicker(state = state)
        }
    }

    if (showTimePicker) {
        val state = rememberTimePickerState(
            initialHour = time.hour,
            initialMinute = time.minute,
            is24Hour = false
        )
        var pickerSec by remember { mutableStateOf(time.second) }
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    onTime(LocalTime.of(state.hour, state.minute, pickerSec))
                    showTimePicker = false
                }) { Text(if (tamil) "சரி" else "OK") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(if (tamil) "ரத்து" else "Cancel")
                }
            },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TimePicker(state = state)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.seconds_label), fontSize = 13.sp)
                        IconButton(onClick = { pickerSec = (pickerSec - 1 + 60) % 60 }) { Text("−") }
                        Text(
                            "%02d".format(pickerSec),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        IconButton(onClick = { pickerSec = (pickerSec + 1) % 60 }) { Text("+") }
                        Slider(
                            value = pickerSec.toFloat(),
                            onValueChange = { pickerSec = it.toInt().coerceIn(0, 59) },
                            valueRange = 0f..59f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        )
    }
}

// ---------- Ruling planets ----------

private val RULING_WIDTHS = listOf(76.dp, 88.dp, 96.dp, 84.dp, 96.dp, 108.dp)

@Composable
private fun RulingRow(subject: String, levels: FiveLevels, alt: Boolean, tamil: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .background(if (alt) Color.Transparent else scheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(vertical = 5.dp)
    ) {
        Box(Modifier.width(RULING_WIDTHS[0]).padding(horizontal = 6.dp)) {
            Text(
                subject,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = scheme.secondary,
                maxLines = 1,
                softWrap = false
            )
        }
        val values = listOf(
            levels.signLord, levels.starLord, levels.subLord,
            levels.subSubLord, levels.subSubSubLord
        )
        values.forEachIndexed { i, graha ->
            Box(Modifier.width(RULING_WIDTHS[i + 1]).padding(horizontal = 4.dp)) {
                Text(graha.short(tamil), fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
        }
    }
}

/**
 * Ruling-planets table (spec §4.1): Lagna and Moon rows across
 * Rashi L | StL | SbL | SSL | SSSL, plus the Day Lord line.
 */
@Composable
fun RulingPlanetsTable(ascLon: Double, moonLon: Double, dayLord: Graha, tamil: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val headers = listOf(
        "",
        stringResource(R.string.sign_lord),
        stringResource(R.string.star_lord),
        stringResource(R.string.sub_lord),
        stringResource(R.string.sub_sub_lord),
        stringResource(R.string.sub_sub_sub_lord)
    )
    Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        Row(
            Modifier
                .background(scheme.surfaceVariant)
                .padding(vertical = 5.dp)
        ) {
            headers.forEachIndexed { i, h ->
                Box(Modifier.width(RULING_WIDTHS[i]).padding(horizontal = 4.dp)) {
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
        RulingRow(stringResource(R.string.lagna), RulingPlanets.levelsOf(ascLon), alt = false, tamil = tamil)
        RulingRow(Graha.MOON.name(tamil), RulingPlanets.levelsOf(moonLon), alt = true, tamil = tamil)
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text(
            stringResource(R.string.day_lord),
            color = scheme.onSurfaceVariant,
            fontSize = 13.sp
        )
        Spacer(Modifier.weight(1f))
        Text(
            dayLord.name(tamil),
            color = scheme.primary,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
    }
}

@Composable
private fun SpecialPointRow(label: String, siderealLon: Double, tamil: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val levels = RulingPlanets.levelsOf(siderealLon)
    val signText = "${Names.sign(Nakshatra.signIndexOf(siderealLon), tamil)} " +
        "${AstroMath.formatInSign(siderealLon)} · " +
        "${Names.star(Nakshatra.starIndexOf(siderealLon), tamil)}-${Nakshatra.padaOf(siderealLon)}"
    Row(Modifier.fillMaxWidth()) {
        Text(
            label,
            Modifier.weight(1f),
            color = scheme.secondary,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            maxLines = 1,
            softWrap = false
        )
        Text(signText, fontSize = 13.sp, maxLines = 1, softWrap = false)
    }
    Text(
        "${levels.signLord.short(tamil)} / ${levels.starLord.short(tamil)} / " +
            "${levels.subLord.short(tamil)} / ${levels.subSubLord.short(tamil)} / " +
            levels.subSubSubLord.short(tamil),
        color = scheme.onSurfaceVariant,
        fontSize = 12.sp,
        maxLines = 1,
        softWrap = false
    )
}

/**
 * Birth-chart ruling planets + special points (spec §4.3 tab 3):
 * Fortuna (Asc + Moon − Sun) and the secondary-progressed Lagna/Moon
 * (1 day of ephemeris time = 1 year of life), computed at the current age.
 */
@Composable
fun BirthRulingSection(result: ChartResult, tamil: Boolean) {
    val context = LocalContext.current
    val zone = result.input.zoneId
    val birthInstant = result.input.localDateTime.atZone(zone).toInstant()

    var progressed by remember(result) { mutableStateOf<Pair<Double, Double>?>(null) }
    LaunchedEffect(result) {
        progressed = withContext(Dispatchers.IO) {
            try {
                val ageDays = ChronoUnit.DAYS.between(birthInstant, Instant.now())
                val progLocal = result.input.localDateTime.plusDays(ageDays)
                val progResult = ChartEngine.calculate(
                    context,
                    result.input.copy(localDateTime = progLocal)
                )
                progResult.ascendantSidereal to progResult.moon.siderealLon
            } catch (e: Exception) {
                null
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(stringResource(R.string.ruling_planets))
        RulingPlanetsTable(
            ascLon = result.ascendantSidereal,
            moonLon = result.moon.siderealLon,
            dayLord = RulingPlanets.dayLordAt(birthInstant, zone),
            tamil = tamil
        )
        LagnaLine(result, tamil)

        SectionHeader(stringResource(R.string.special_points))
        SpecialPointRow(stringResource(R.string.fortuna), RulingPlanets.fortunaLon(result), tamil)
        progressed?.let { (progAsc, progMoon) ->
            SpecialPointRow(stringResource(R.string.lagna_progress), progAsc, tamil)
            SpecialPointRow(stringResource(R.string.moon_progress), progMoon, tamil)
            Text(
                stringResource(R.string.progressed_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Live Ruling Planets (Now) card (spec §4.1): editable date/time defaulting
 * to the current moment at the entered place, with a Now button; the
 * ruling table recomputes as the place or moment changes.
 */
@Composable
fun LiveRulingCard(tamil: Boolean, lat: Double?, lon: Double?, zone: ZoneId) {
    val context = LocalContext.current
    var date by remember { mutableStateOf(LocalDate.now(zone)) }
    var time by remember { mutableStateOf(LocalTime.now(zone).withSecond(0).withNano(0)) }
    var calc by remember { mutableStateOf<ChartResult?>(null) }
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(date, time, lat, lon, zone) {
        if (lat == null || lon == null) {
            calc = null
            failed = false
            return@LaunchedEffect
        }
        delay(500)
        try {
            val ldt = LocalDateTime.of(date, time)
            val r = withContext(Dispatchers.IO) {
                ChartEngine.calculate(context, BirthInput("", ldt, zone, lat, lon))
            }
            calc = r
            failed = false
        } catch (e: Exception) {
            failed = true
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Header row (owner 0.8.5): title + Now button top-right,
            // no orphan button row under the date/time fields.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Title may wrap; the Now button never does (owner
                // 0.8.6 fix: இப்போது must stay on one line).
                Text(
                    stringResource(R.string.ruling_now),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f, fill = false)
                )
                FilledTonalButton(
                    onClick = {
                        val now = LocalDateTime.now(zone)
                        date = now.toLocalDate()
                        time = now.toLocalTime().withSecond(0).withNano(0)
                    },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        stringResource(R.string.now_button),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            DateTimeButtons(date, time, tamil, onDate = { date = it }, onTime = { time = it })
            val current = calc
            when {
                lat == null || lon == null -> Text(
                    stringResource(R.string.error_check_input),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                failed -> Text(
                    stringResource(R.string.error_native),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
                current != null -> {
                    val instant = LocalDateTime.of(date, time).atZone(zone).toInstant()
                    RulingPlanetsTable(
                        ascLon = current.ascendantSidereal,
                        moonLon = current.moon.siderealLon,
                        dayLord = RulingPlanets.dayLordAt(instant, zone),
                        tamil = tamil
                    )
                    LagnaLine(current, tamil)
                }
                else -> CircularProgressIndicator()
            }
        }
    }
}

// ---------- Transit cuspal links (tab 6) ----------

/**
 * Transit cuspal links (spec §4.3 tab 6): live/custom transit planets
 * mapped against the natal cusps — Planet | Natal Bhava | Star Lord |
 * Sub Lord | Effective Links (Devaraj, computed in the transit chart).
 */
@Composable
fun TransitSection(birth: ChartResult, tamil: Boolean) {
    val context = LocalContext.current
    val zone = birth.input.zoneId
    var date by remember { mutableStateOf(LocalDate.now(zone)) }
    var time by remember { mutableStateOf(LocalTime.now(zone).withSecond(0).withNano(0)) }
    var transit by remember { mutableStateOf<ChartResult?>(null) }
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(date, time, birth) {
        delay(400)
        try {
            val ldt = LocalDateTime.of(date, time)
            val r = withContext(Dispatchers.IO) {
                ChartEngine.calculate(
                    context,
                    birth.input.copy(localDateTime = ldt)
                )
            }
            transit = r
            failed = false
        } catch (e: Exception) {
            failed = true
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Single compact row (owner 0.8.8): Date | Now (centered) | Time.
        DateTimeButtons(
            date, time, tamil,
            onDate = { date = it },
            onTime = { time = it },
            centerAction = {
                FilledTonalButton(
                    onClick = {
                        val now = LocalDateTime.now(zone)
                        date = now.toLocalDate()
                        time = now.toLocalTime().withSecond(0).withNano(0)
                    },
                    modifier = Modifier.height(36.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                ) {
                    Text(
                        stringResource(R.string.now_button),
                        fontSize = 12.sp, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
        )
        val current = transit
        when {
            failed -> Text(
                stringResource(R.string.error_native),
                color = MaterialTheme.colorScheme.error
            )
            current == null -> CircularProgressIndicator()
            else -> {
                val links = remember(current) { KpSignificatorEngine.planetLinks(current) }
                val scheme = MaterialTheme.colorScheme
                val widths: List<Dp> = listOf(104.dp, 92.dp, 92.dp, 92.dp, 160.dp)
                val headers = listOf(
                    stringResource(R.string.planet),
                    stringResource(R.string.natal_bhava),
                    stringResource(R.string.star_lord),
                    stringResource(R.string.sub_lord),
                    stringResource(R.string.effective_links)
                )
                Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    Row(
                        Modifier
                            .background(scheme.surfaceVariant)
                            .padding(vertical = 5.dp)
                    ) {
                        headers.forEachIndexed { idx, h ->
                            Box(Modifier.width(widths[idx]).padding(horizontal = 4.dp)) {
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
                    links.filter { it.planet in Names.GRAHAS_9 }.forEachIndexed { rowIdx, link ->
                        val pos = current.planet(link.planet)
                        val natalHouse = KpSignificatorEngine.cuspHouseOf(birth, pos.siderealLon)
                        Row(
                            Modifier
                                .background(
                                    if (rowIdx % 2 == 0) Color.Transparent
                                    else scheme.surfaceVariant.copy(alpha = 0.35f)
                                )
                                .padding(vertical = 4.dp)
                        ) {
                            Box(Modifier.width(widths[0]).padding(horizontal = 4.dp)) {
                                Text(
                                    link.planet.short(tamil),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.secondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Box(Modifier.width(widths[1]).padding(horizontal = 4.dp)) {
                                Text("$natalHouse", fontSize = 12.sp, maxLines = 1, softWrap = false)
                            }
                            Box(Modifier.width(widths[2]).padding(horizontal = 4.dp)) {
                                Text(link.starLord.short(tamil), fontSize = 12.sp, maxLines = 1, softWrap = false)
                            }
                            Box(Modifier.width(widths[3]).padding(horizontal = 4.dp)) {
                                Text(link.subLord.short(tamil), fontSize = 12.sp, maxLines = 1, softWrap = false)
                            }
                            Box(Modifier.width(widths[4]).padding(horizontal = 4.dp)) {
                                Text(
                                    link.effectiveLinks.joinToString(",").ifEmpty { "–" },
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
