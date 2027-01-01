package com.universalrp.rpastrology.ui

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDatePickerState
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalrp.rpastrology.R
import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.Ayanamsa
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.AppPrefs
import com.universalrp.rpastrology.engine.ChartProfile
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.CoordinateParser
import com.universalrp.rpastrology.engine.ProfileStore
import com.universalrp.rpastrology.engine.SwissEphBridge
import com.universalrp.rpastrology.kp.CoupleMuhurthamEngine
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.Nakshatra
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.PanchangamEngine
import com.universalrp.rpastrology.kp.Place
import com.universalrp.rpastrology.kp.PlaceAtlas
import com.universalrp.rpastrology.kp.PoruthamEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

// ---------------------------------------------------------------------
// Home tools (requested 2026-12-26): a standalone daily Panchangam and
// a separate Porutham match window, both reachable from the home page
// without calculating a chart first.
// ---------------------------------------------------------------------

@Composable
private fun ToolTitle(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text("←") }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun PanchLine(label: String, value: String, valueColor: Color? = null) {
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
            color = valueColor ?: MaterialTheme.colorScheme.onSurface
        )
    }
}

/** Date + time (with seconds) for panchangam rows; formatInstant is date-only. */
internal fun formatDateTime(instant: Instant, zone: ZoneId, tamil: Boolean): String {
    val df = DateTimeFormatter.ofPattern(
        "dd-MMM-yyyy hh:mm:ss a", Locale(if (tamil) "ta" else "en")
    )
    return df.format(instant.atZone(zone))
}

/** Clock time only (hh:mm:ss AM/PM) for compact hora rows. */
internal fun formatTimeOnly(instant: Instant, zone: ZoneId, tamil: Boolean): String {
    val df = DateTimeFormatter.ofPattern(
        "hh:mm:ss a", Locale(if (tamil) "ta" else "en")
    )
    return df.format(instant.atZone(zone))
}

/**
 * Window range in 12-hour form (owner 0.7.4): "3:30 – 4:30 PM" when
 * both ends share a meridiem, otherwise "11:53 AM – 12:39 PM".
 */
internal fun fmt12hRange(start: Instant, end: Instant, zone: ZoneId): String {
    val sf = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    val startText = sf.format(start.atZone(zone))
    val endText = sf.format(end.atZone(zone))
    val startMeridiem = startText.substringAfterLast(' ')
    val endMeridiem = endText.substringAfterLast(' ')
    return if (startMeridiem == endMeridiem) {
        "${startText.substringBeforeLast(' ')} – $endText"
    } else {
        "$startText – $endText"
    }
}

@Composable
private fun PlaceSearchField(
    query: String,
    onQuery: (String) -> Unit,
    tamil: Boolean,
    extendedTick: Int,
    onPick: (Place) -> Unit
) {
    val context = LocalContext.current
    var freqTick by remember { mutableStateOf(0) }
    val frequent = remember(freqTick) { AppPrefs.frequentPlaces(context) }
    if (query.isBlank() && frequent.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            frequent.forEach { place ->
                FilterChip(
                    selected = false,
                    onClick = {
                        AppPrefs.recordFrequent(context, place)
                        freqTick++
                        onPick(place)
                    },
                    label = { Text(place.name(tamil)) }
                )
            }
        }
    }
    TextField(
        value = query,
        onValueChange = onQuery,
        label = { Text(stringResource(R.string.search_place)) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )
    if (query.isNotBlank()) {
        remember(query, extendedTick) { PlaceAtlas.search(query, limit = 8) }.forEach { place ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .clickable {
                        AppPrefs.recordFrequent(context, place)
                        freqTick++
                        onPick(place)
                    }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    place.name(tamil),
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "${CoordinateParser.format(place.lat)}, ${CoordinateParser.format(place.lon)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun LatLonFields(
    lat: String,
    onLat: (String) -> Unit,
    lon: String,
    onLon: (String) -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TextField(
            value = lat,
            onValueChange = onLat,
            label = { Text(stringResource(R.string.latitude)) },
            modifier = Modifier.weight(1f),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        )
        TextField(
            value = lon,
            onValueChange = onLon,
            label = { Text(stringResource(R.string.longitude)) },
            modifier = Modifier.weight(1f),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        )
    }
}

private fun weekdayDisplayName(day: DayOfWeek, tamil: Boolean): String {
    if (!tamil) return day.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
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

internal fun formatDegMinSec(deg: Double): String {
    val d = deg.toInt()
    val mFloat = (deg - d) * 60.0
    val m = mFloat.toInt()
    val s = ((mFloat - m) * 60.0).toInt()
    return "%d°%02d'%02d\"".format(d, m, s)
}

// ---------- Daily panchangam ----------

internal data class PanchDay(
    val zone: ZoneId,
    val sunrise: Instant?,
    val sunset: Instant?,
    val nextSunrise: Instant?,
    val tithi: PanchangamEngine.Tithi,
    val yoga: Int,
    val karana: Int,
    val moonStar: Int,
    val moonPada: Int,
    val moonSign: Int,
    val tithiEnd: Instant,
    val yogaEnd: Instant,
    val karanaEnd: Instant,
    val starEnd: Instant,
    val nextTithiEnd: Instant,
    val nextYogaEnd: Instant,
    val nextKaranaEnd: Instant,
    val nextStarEnd: Instant,
    val horaLord: Graha,
    val rahu: Pair<Instant, Instant>?,
    val yama: Pair<Instant, Instant>?,
    val guligai: Pair<Instant, Instant>?,
    val brahma: Pair<Instant, Instant>?,
    val sunSignAtSunrise: Int,
    val pakshiActivity: PanchangamEngine.PakshiActivity,
    val lunarMonthIdx: Int,
    val ayanamsaDeg: Double,
    val udhayathi: Double
)

internal fun computePanchDay(
    context: Context,
    date: LocalDate,
    lat: Double,
    lon: Double
): PanchDay {
    SwissEphBridge.ensureEphemerisFiles(context.applicationContext)
    val zone = PlaceAtlas.inferZoneId(lat, lon)
    val jdMidnight = AstroMath.juldayUt(date.atStartOfDay(), zone)
    val sunriseJd = SwissEphBridge.riseTrans(jdMidnight - 0.25, lon, lat, SwissEphBridge.SE_CALC_RISE)
    val sunrise = jdToInstant(sunriseJd)
    val sunset = if (sunriseJd > 0.0) {
        jdToInstant(SwissEphBridge.riseTrans(sunriseJd + 0.02, lon, lat, SwissEphBridge.SE_CALC_SET))
    } else null
    val nextSunrise = if (sunset != null) {
        jdToInstant(SwissEphBridge.riseTrans(instantToJd(sunset) + 0.02, lon, lat, SwissEphBridge.SE_CALC_RISE))
    } else null
    val prevSunset = jdToInstant(
        SwissEphBridge.riseTrans(jdMidnight - 1.1, lon, lat, SwissEphBridge.SE_CALC_SET)
    )
    val ref = sunrise ?: date.atStartOfDay(zone).toInstant()
    val (sunSid, moonSid) = PanchangamEngine.sunMoonSidereal(ref)
    val tithi = PanchangamEngine.tithi(sunSid, moonSid)
    val yoga = PanchangamEngine.yogaIndex(sunSid, moonSid)
    val karana = PanchangamEngine.karanaIndex(sunSid, moonSid)
    val weekdayAtSunrise = ref.atZone(zone).dayOfWeek

    val tithiEnd = PanchangamEngine.limbEndTime(ref, PanchangamEngine.Limb.TITHI)
    val yogaEnd = PanchangamEngine.limbEndTime(ref, PanchangamEngine.Limb.YOGA)
    val karanaEnd = PanchangamEngine.limbEndTime(ref, PanchangamEngine.Limb.KARANA)
    val starEnd = PanchangamEngine.limbEndTime(ref, PanchangamEngine.Limb.NAKSHATRA)
    val nextTithiEnd = PanchangamEngine.limbEndTime(tithiEnd.plusSeconds(60), PanchangamEngine.Limb.TITHI)
    val nextYogaEnd = PanchangamEngine.limbEndTime(yogaEnd.plusSeconds(60), PanchangamEngine.Limb.YOGA)
    val nextKaranaEnd = PanchangamEngine.limbEndTime(karanaEnd.plusSeconds(60), PanchangamEngine.Limb.KARANA)
    val nextStarEnd = PanchangamEngine.limbEndTime(starEnd.plusSeconds(60), PanchangamEngine.Limb.NAKSHATRA)

    val isToday = date == LocalDate.now(zone)
    val horaRef = if (isToday) Instant.now() else ref
    val horaLord = PanchangamEngine.horaLordAt(
        sunrise = ref,
        sunset = sunset ?: ref.plusSeconds(12 * 3600),
        nextSunrise = nextSunrise ?: ref.plusSeconds(24 * 3600),
        at = horaRef,
        weekdayAtSunrise = weekdayAtSunrise
    )

    val rahu = if (sunrise != null && sunset != null) {
        PanchangamEngine.kalamWindow(PanchangamEngine.KalamKind.RAHU_KALAM, weekdayAtSunrise, sunrise, sunset)
    } else null
    val yama = if (sunrise != null && sunset != null) {
        PanchangamEngine.kalamWindow(PanchangamEngine.KalamKind.YAMAGANDAM, weekdayAtSunrise, sunrise, sunset)
    } else null
    val guligai = if (sunrise != null && sunset != null) {
        PanchangamEngine.kalamWindow(PanchangamEngine.KalamKind.GULIKAI, weekdayAtSunrise, sunrise, sunset)
    } else null

    val brahma = if (prevSunset != null && sunrise != null) {
        val nightMs = sunrise.toEpochMilli() - prevSunset.toEpochMilli()
        val naz = nightMs / 15.0
        Instant.ofEpochMilli(sunrise.toEpochMilli() - Math.round(2 * naz)) to
            Instant.ofEpochMilli(sunrise.toEpochMilli() - Math.round(naz))
    } else null

    val udhayathi = if (prevSunset != null && sunrise != null) {
        val nightMs = (sunrise.toEpochMilli() - prevSunset.toEpochMilli()).coerceAtLeast(1L)
        val naz = nightMs / 15.0
        val elapsed = (sunrise.toEpochMilli() - prevSunset.toEpochMilli()).toDouble()
        val ratio = elapsed / naz
        ratio - kotlin.math.floor(ratio)
    } else 0.0

    val pakshiRef = if (isToday) Instant.now() else ref
    val birdNow = PanchangamEngine.birdOfStar(Nakshatra.starIndexOf(moonSid))
    val (pakshiIsDay, pakshiFrac) = when {
        sunrise != null && sunset != null && !pakshiRef.isBefore(sunrise) && pakshiRef.isBefore(sunset) ->
            true to (pakshiRef.toEpochMilli() - sunrise.toEpochMilli()).toDouble() /
                (sunset.toEpochMilli() - sunrise.toEpochMilli()).coerceAtLeast(1L)
        sunset != null && nextSunrise != null && !pakshiRef.isBefore(sunset) ->
            false to (pakshiRef.toEpochMilli() - sunset.toEpochMilli()).toDouble() /
                (nextSunrise.toEpochMilli() - sunset.toEpochMilli()).coerceAtLeast(1L)
        prevSunset != null && sunrise != null && pakshiRef.isBefore(sunrise) ->
            false to (pakshiRef.toEpochMilli() - prevSunset.toEpochMilli()).toDouble() /
                (sunrise.toEpochMilli() - prevSunset.toEpochMilli()).coerceAtLeast(1L)
        else -> true to 0.0
    }
    val pakshiActivity = PanchangamEngine.pakshiState(
        birdNow, weekdayAtSunrise, tithi.waxing, pakshiIsDay, pakshiFrac
    ).activeActivityNow

    return PanchDay(
        zone = zone,
        sunrise = sunrise,
        sunset = sunset,
        nextSunrise = nextSunrise,
        tithi = tithi,
        yoga = yoga,
        karana = karana,
        moonStar = Nakshatra.starIndexOf(moonSid),
        moonPada = Nakshatra.padaOf(moonSid),
        moonSign = Nakshatra.signIndexOf(moonSid),
        tithiEnd = tithiEnd,
        yogaEnd = yogaEnd,
        karanaEnd = karanaEnd,
        starEnd = starEnd,
        nextTithiEnd = nextTithiEnd,
        nextYogaEnd = nextYogaEnd,
        nextKaranaEnd = nextKaranaEnd,
        nextStarEnd = nextStarEnd,
        horaLord = horaLord,
        rahu = rahu,
        yama = yama,
        guligai = guligai,
        brahma = brahma,
        sunSignAtSunrise = Nakshatra.signIndexOf(sunSid),
        pakshiActivity = pakshiActivity,
        lunarMonthIdx = PanchangamEngine.lunarMonthIndexAt(ref),
        ayanamsaDeg = Ayanamsa.kpNewDeg(instantToJd(ref)),
        udhayathi = udhayathi
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PanchangamScreen(tamil: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    var date by remember { mutableStateOf(LocalDate.now()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var latText by remember { mutableStateOf("10.716667") }
    var lonText by remember { mutableStateOf("77.883333") }
    var placeName by remember {
        mutableStateOf(if (tamil) "பள்ளப்பட்டி" else "Pallapatti")
    }
    var query by remember { mutableStateOf("") }
    var extendedTick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { PlaceAtlas.loadExtended(context.applicationContext) }
        extendedTick++
    }

    val lat = latText.toDoubleOrNull()
    val lon = lonText.toDoubleOrNull()
    var day by remember { mutableStateOf<PanchDay?>(null) }
    LaunchedEffect(date, lat, lon) {
        day = if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
            withContext(Dispatchers.IO) {
                runCatching { computePanchDay(context, date, lat, lon) }.getOrNull()
            }
        } else null

    }

    val loc = Locale(if (tamil) "ta" else "en")
    val dateLabel = "${date.dayOfMonth} " +
        date.month.getDisplayName(TextStyle.SHORT, loc) + " ${date.year}"

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ToolTitle(stringResource(R.string.home_panchangam), onBack)

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = { date = date.minusDays(1) }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.prev_day))
            }
            OutlinedButton(onClick = { date = date.plusDays(1) }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.next_day))
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier.weight(1.4f)
            ) {
                Text(dateLabel, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(onClick = { date = LocalDate.now() }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.today_label))
            }
        }

        PlaceSearchField(
            query = query,
            onQuery = { query = it },
            tamil = tamil,
            extendedTick = extendedTick,
            onPick = { place ->
                latText = CoordinateParser.format(place.lat)
                lonText = CoordinateParser.format(place.lon)
                placeName = place.name(tamil)
                query = ""
            }
        )
        LatLonFields(latText, { latText = it }, lonText, { lonText = it })
        Text(
            "${if (tamil) "இடம்" else "Location"}: $placeName",
            color = MaterialTheme.colorScheme.secondary,
            style = MaterialTheme.typography.labelMedium
        )

        val d = day
        if (d == null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator()
                Text(stringResource(R.string.calculating))
            }
        } else {
            val zone = d.zone
            val weekdayAtSunrise = (d.sunrise ?: date.atStartOfDay(zone).toInstant())
                .atZone(zone).dayOfWeek
            val endsSuffix = stringResource(R.string.limb_ends)
            fun ends(at: Instant): String = "$endsSuffix ${formatDateTime(at, zone, tamil)}"
            val nextTithiIdx = (d.tithi.index + 1) % 30
            val nextTithi = PanchangamEngine.Tithi(
                index = nextTithiIdx,
                waxing = nextTithiIdx < 15,
                number = (nextTithiIdx % 15) + 1
            )
            val nextKaranaIdx = (d.karana + 1) % 60
            val bird = PanchangamEngine.birdOfStar(d.moonStar)
            val (sunyaA, sunyaB) = PanchangamEngine.thithiSunyaRasis(d.sunSignAtSunrise, d.tithi.number)
            val tatwa = PanchangamEngine.weekdayTatwa(weekdayAtSunrise)

            SectionHeader(stringResource(R.string.panchangam_limbs_title))
            PanchLine(
                stringResource(R.string.nakshatra_label),
                "${Names.star(d.moonStar, tamil)}-${d.moonPada} · ${ends(d.starEnd)}"
            )
            PanchLine(
                "${stringResource(R.string.next_limb)} ${stringResource(R.string.nakshatra_label)}",
                "${Names.star((d.moonStar + 1) % 27, tamil)} · ${ends(d.nextStarEnd)}"
            )
            PanchLine(
                stringResource(R.string.tithi),
                "${PanchangamEngine.tithiName(d.tithi, tamil)} · ${ends(d.tithiEnd)}"
            )
            PanchLine(
                "${stringResource(R.string.next_limb)} ${stringResource(R.string.tithi)}",
                "${PanchangamEngine.tithiName(nextTithi, tamil)} · ${ends(d.nextTithiEnd)}"
            )
            PanchLine(
                stringResource(R.string.yoga_s),
                "${PanchangamEngine.yogaName(d.yoga, tamil)} · ${ends(d.yogaEnd)}"
            )
            PanchLine(
                "${stringResource(R.string.next_limb)} ${stringResource(R.string.yoga_s)}",
                "${PanchangamEngine.yogaName((d.yoga + 1) % 27, tamil)} · ${ends(d.nextYogaEnd)}"
            )
            PanchLine(
                stringResource(R.string.karana),
                "${PanchangamEngine.karanaName(d.karana, tamil)} · ${ends(d.karanaEnd)}"
            )
            PanchLine(
                "${stringResource(R.string.next_limb)} ${stringResource(R.string.karana)}",
                "${PanchangamEngine.karanaName(nextKaranaIdx, tamil)} · ${ends(d.nextKaranaEnd)}"
            )
            PanchLine(stringResource(R.string.weekday), weekdayDisplayName(weekdayAtSunrise, tamil))
            PanchLine(
                stringResource(R.string.paksha_label),
                if (d.tithi.waxing) stringResource(R.string.paksha_waxing)
                else stringResource(R.string.paksha_waning)
            )
            PanchLine(
                stringResource(R.string.guna_label),
                PanchangamEngine.gunaName(d.tithi.waxing, tamil)
            )
            PanchLine(stringResource(R.string.pancha_tatwa_label), tatwa.name(tamil))
            PanchLine(stringResource(R.string.upa_pancha_tatwa_label), tatwa.name(tamil))
            PanchLine(
                stringResource(R.string.star_letters_label),
                PanchangamEngine.nakshatraSyllables(d.moonStar, tamil)
            )
            PanchLine(stringResource(R.string.pakshi), bird.name(tamil))
            PanchLine(stringResource(R.string.seyalpaadu_label), d.pakshiActivity.name(tamil))
            PanchLine(
                stringResource(R.string.padupakshi),
                stringResource(
                    if (PanchangamEngine.isPadupakshi(bird, weekdayAtSunrise, d.tithi.waxing)) {
                        R.string.match_yes
                    } else {
                        R.string.match_no
                    }
                )
            )

            SectionHeader(stringResource(R.string.panchangam_lords_title))
            PanchLine(
                stringResource(R.string.star_lord),
                Nakshatra.lordOfStar(d.moonStar).name(tamil)
            )
            PanchLine(
                stringResource(R.string.nakshatra_devata),
                PanchangamEngine.nakshatraDevataName(d.moonStar, tamil)
            )
            PanchLine(
                stringResource(R.string.tithi_lord),
                PanchangamEngine.tithiLord(d.tithi.index).name(tamil)
            )
            PanchLine(
                stringResource(R.string.tithi_devata_label),
                PanchangamEngine.tithiDevataName(d.tithi, tamil)
            )
            PanchLine(
                stringResource(R.string.yoga_lord),
                PanchangamEngine.yogaLord(d.yoga).name(tamil)
            )
            PanchLine(
                stringResource(R.string.karana_lord_label),
                PanchangamEngine.karanaLord(d.karana).name(tamil)
            )
            PanchLine(
                stringResource(R.string.karana_devata_label),
                PanchangamEngine.karanaDevataName(d.karana, tamil)
            )
            PanchLine(
                stringResource(R.string.thithi_sunya_label),
                "${Names.sign(sunyaA, tamil)} + ${Names.sign(sunyaB, tamil)}"
            )
            PanchLine(stringResource(R.string.tamil_year), PanchangamEngine.tamilYearName(date, tamil))
            PanchLine(
                stringResource(R.string.solar_month_label),
                PanchangamEngine.tamilMonthName(d.sunSignAtSunrise, tamil)
            )
            PanchLine(
                stringResource(R.string.lunar_month_label),
                (if (tamil) PanchangamEngine.LUNAR_MONTH_TA else PanchangamEngine.LUNAR_MONTH_EN)[d.lunarMonthIdx]
            )
            PanchLine(
                stringResource(R.string.season),
                PanchangamEngine.seasonName(d.sunSignAtSunrise, tamil)
            )
            PanchLine(stringResource(R.string.hora_lord_now), d.horaLord.name(tamil))

            SectionHeader(stringResource(R.string.sun_times_title))
            if (d.sunrise != null) {
                PanchLine(stringResource(R.string.sunrise), formatDateTime(d.sunrise, zone, tamil))
            }
            if (d.sunset != null) {
                PanchLine(stringResource(R.string.sunset), formatDateTime(d.sunset, zone, tamil))
            }
            if (d.nextSunrise != null) {
                PanchLine(stringResource(R.string.next_sunrise), formatDateTime(d.nextSunrise, zone, tamil))
            }
            PanchLine(
                stringResource(R.string.udhayathi_nazhigai),
                "%.2f".format(Locale.ENGLISH, d.udhayathi)
            )
            PanchLine(stringResource(R.string.ayanamsa), formatDegMinSec(d.ayanamsaDeg))
            if (d.brahma != null) {
                PanchLine(
                    stringResource(R.string.brahma_muhurtham),
                    "${formatDateTime(d.brahma.first, zone, tamil)} – ${formatDateTime(d.brahma.second, zone, tamil)}"
                )
            }
            if (d.rahu != null) {
                PanchLine(
                    stringResource(R.string.rahu_kalam),
                    "${formatDateTime(d.rahu.first, zone, tamil)} – ${formatDateTime(d.rahu.second, zone, tamil)}"
                )
            }
            if (d.yama != null) {
                PanchLine(
                    stringResource(R.string.yamagandam),
                    "${formatDateTime(d.yama.first, zone, tamil)} – ${formatDateTime(d.yama.second, zone, tamil)}"
                )
            }
            if (d.guligai != null) {
                PanchLine(
                    stringResource(R.string.gulikai),
                    "${formatDateTime(d.guligai.first, zone, tamil)} – ${formatDateTime(d.guligai.second, zone, tamil)}"
                )
            }
        }

        Text(
            stringResource(R.string.panchangam_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    
        SectionHeader(stringResource(R.string.monthly_good_days))
        MonthlyGoodDaysSection(
            tamil = tamil,
            settings = com.universalrp.rpastrology.engine.AstrologySettings.load(context),
            place = Place(
                nameEn = placeName,
                nameTa = placeName,
                lat = latText.toDoubleOrNull() ?: 10.716667,
                lon = lonText.toDoubleOrNull() ?: 77.883333,
                zoneId = "Asia/Kolkata"
            ),
            native = null
        )
    // Compose Material3 date picker (owner 0.8.3): replaces the
    // legacy android.app dialog (MIUI BadTokenException crash).
    // Labels from the app-language flag (Dialog locale unreliable).
    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = com.universalrp.rpastrology.kp.SlashDate.pickerSafe(date)
                .atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = com.universalrp.rpastrology.kp.SlashDate.PICKER_YEARS
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        date = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text(if (tamil) "சரி" else "OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(if (tamil) "ரத்து" else "Cancel")
                }
            }
        ) { DatePicker(state = state) }
    }
}
}


// ---------- Hora chart (home tool) ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HoraScreen(tamil: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    var date by remember { mutableStateOf(LocalDate.now()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var latText by remember { mutableStateOf("10.716667") }
    var lonText by remember { mutableStateOf("77.883333") }
    var placeName by remember {
        mutableStateOf(if (tamil) "பள்ளப்பட்டி" else "Pallapatti")
    }
    var query by remember { mutableStateOf("") }
    var extendedTick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { PlaceAtlas.loadExtended(context.applicationContext) }
        extendedTick++
    }

    val lat = latText.toDoubleOrNull()
    val lon = lonText.toDoubleOrNull()
    var day by remember { mutableStateOf<PanchDay?>(null) }
    LaunchedEffect(date, lat, lon) {
        day = if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
            withContext(Dispatchers.IO) {
                runCatching { computePanchDay(context, date, lat, lon) }.getOrNull()
            }
        } else null
    }

    val loc = Locale(if (tamil) "ta" else "en")
    val dateLabel = "${date.dayOfMonth} " +
        date.month.getDisplayName(TextStyle.SHORT, loc) + " ${date.year}"

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ToolTitle(stringResource(R.string.tab_hora), onBack)

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = { date = date.minusDays(1) }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.prev_day))
            }
            OutlinedButton(onClick = { date = date.plusDays(1) }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.next_day))
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier.weight(1.4f)
            ) {
                Text(dateLabel, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(onClick = { date = LocalDate.now() }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.today_label))
            }
        }

        PlaceSearchField(
            query = query,
            onQuery = { query = it },
            tamil = tamil,
            extendedTick = extendedTick,
            onPick = { place ->
                latText = CoordinateParser.format(place.lat)
                lonText = CoordinateParser.format(place.lon)
                placeName = place.name(tamil)
                query = ""
            }
        )
        LatLonFields(latText, { latText = it }, lonText, { lonText = it })
        Text(
            "${stringResource(R.string.place)}: $placeName",
            color = MaterialTheme.colorScheme.secondary,
            style = MaterialTheme.typography.labelMedium
        )

        val d = day
        val sunrise = d?.sunrise
        val sunset = d?.sunset
        val nextSunrise = d?.nextSunrise
        if (d == null || sunrise == null || sunset == null || nextSunrise == null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator()
                Text(stringResource(R.string.calculating))
            }
        } else {
            val weekdayAtSunrise = sunrise.atZone(d.zone).dayOfWeek
            val slots = PanchangamEngine.horas(sunrise, sunset, nextSunrise, weekdayAtSunrise)
            val now = Instant.now()
            val isToday = date == LocalDate.now(d.zone)
            SectionHeader(stringResource(R.string.tab_hora))
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(
                    stringResource(R.string.weekday) + ": " +
                        "${weekdayAtSunrise.getDisplayName(TextStyle.FULL, loc)} · " +
                        "${date.dayOfMonth}-${date.monthValue}-${date.year}",
                    Modifier.weight(1f),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(
                    stringResource(R.string.sunrise) + ": ",
                    Modifier.weight(1f),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    formatTimeOnly(sunrise, d.zone, tamil),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(
                    stringResource(R.string.sunset) + ": ",
                    Modifier.weight(1f),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    formatTimeOnly(sunset, d.zone, tamil),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            slots.forEach { slot ->
                val isNow = isToday && !now.isBefore(slot.start) && now.isBefore(slot.end)
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isNow) Color(0xFFFFE0B2)
                        else MaterialTheme.colorScheme.surface
                    )
                ) {
                    Row(
                        Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${slot.index + 1}.",
                            Modifier.width(30.dp),
                            fontSize = 13.sp,
                            color = if (isNow) Color(0xFFFF5722)
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (isNow) FontWeight.Bold else FontWeight.Normal
                        )
                        Text(
                            slot.lord.name(tamil),
                            Modifier.weight(1f),
                            fontSize = 14.sp,
                            maxLines = 1,
                            softWrap = false,
                            fontWeight = if (isNow) FontWeight.Bold else FontWeight.Medium,
                            color = if (isNow) Color(0xFFFF5722)
                            else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "${formatTimeOnly(slot.start, d.zone, tamil)} – ${formatTimeOnly(slot.end, d.zone, tamil)}",
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            color = if (isNow) Color(0xFFFF5722)
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (isNow) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    }

    // Compose Material3 date picker (owner 0.8.3): replaces the
    // legacy android.app dialog (MIUI BadTokenException crash).
    // Labels from the app-language flag (Dialog locale unreliable).
    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = com.universalrp.rpastrology.kp.SlashDate.pickerSafe(date)
                .atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = com.universalrp.rpastrology.kp.SlashDate.PICKER_YEARS
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        date = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text(if (tamil) "சரி" else "OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(if (tamil) "ரத்து" else "Cancel")
                }
            }
        ) { DatePicker(state = state) }
    }
}

// ---------- Porutham match window ----------

private class PersonForm(
    initName: String,
    initDate: LocalDate,
    initTime: LocalTime,
    initLat: String,
    initLon: String,
    initPlace: String
) {
    var name by mutableStateOf(initName)
    var date by mutableStateOf(initDate)
    var time by mutableStateOf(initTime)
    var latText by mutableStateOf(initLat)
    var lonText by mutableStateOf(initLon)
    var placeLabel by mutableStateOf(initPlace)
    var query by mutableStateOf("")

    fun snapshot(): AppPrefs.PoruthamPerson = AppPrefs.PoruthamPerson(
        name = name,
        dateIso = date.toString(),
        timeHms = "%02d:%02d:%02d".format(time.hour, time.minute, time.second),
        latText = latText,
        lonText = lonText,
        placeLabel = placeLabel
    )

    fun toInput(): BirthInput? {
        val lat = latText.toDoubleOrNull() ?: return null
        val lon = lonText.toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return BirthInput(
            name = name.trim(),
            localDateTime = LocalDateTime.of(date, time),
            zoneId = PlaceAtlas.inferZoneId(lat, lon),
            latitudeDeg = lat,
            longitudeDeg = lon
        )
    }
}

@Composable
private fun PersonFields(
    title: String,
    form: PersonForm,
    tamil: Boolean,
    extendedTick: Int,
    profiles: List<ChartProfile>
) {
    SectionHeader(title)
    if (profiles.isNotEmpty()) {
        Text(
            stringResource(R.string.porutham_load_saved),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            profiles.forEach { p ->
                FilterChip(
                    selected = form.name == p.name && form.date.toString() == p.dateIso,
                    onClick = {
                        form.name = p.name
                        runCatching { form.date = LocalDate.parse(p.dateIso) }
                        runCatching { form.time = LocalTime.parse(p.timeHms) }
                        form.latText = CoordinateParser.format(p.lat)
                        form.lonText = CoordinateParser.format(p.lon)
                        form.placeLabel = p.placeLabel
                        form.query = ""
                    },
                    label = { Text(p.name.ifBlank { "${p.dateIso} ${p.timeHms}" }) }
                )
            }
        }
    }
    TextField(
        value = form.name,
        onValueChange = { form.name = it },
        label = { Text(stringResource(R.string.your_name)) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )
    DateTimeButtons(
        date = form.date,
        time = form.time,
        tamil = tamil,
        onDate = { form.date = it },
        onTime = { form.time = it }
    )
    PlaceSearchField(
        query = form.query,
        onQuery = { form.query = it },
        tamil = tamil,
        extendedTick = extendedTick,
        onPick = { place ->
            form.latText = CoordinateParser.format(place.lat)
            form.lonText = CoordinateParser.format(place.lon)
            form.placeLabel = place.name(tamil)
            form.query = ""
        }
    )
    LatLonFields(form.latText, { form.latText = it }, form.lonText, { form.lonText = it })
    Text(
        "${stringResource(R.string.place)}: ${form.placeLabel}",
        color = MaterialTheme.colorScheme.secondary,
        style = MaterialTheme.typography.labelMedium
    )
}

@Composable
private fun StellarCountRow(
    label: String,
    count: Int,
    favourable: Boolean,
    tamil: Boolean
) {
    val flag = stringResource(if (favourable) R.string.match_yes else R.string.match_no)
    PanchLine(
        label,
        "$count · $flag",
        valueColor = if (favourable) MaterialTheme.colorScheme.tertiary
        else MaterialTheme.colorScheme.error
    )

}

@Composable
private fun StatusPill(
    text: String,
    bg: Color,
    fontSizeSp: Float = 11f,
    singleLine: Boolean = false
) {
    Text(
        text,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        color = Color.White,
        fontSize = fontSizeSp.sp,
        fontWeight = FontWeight.Bold,
        maxLines = if (singleLine) 1 else Int.MAX_VALUE,
        softWrap = !singleLine
    )
}

@Composable
private fun ScoreChip(text: String) {
    Text(
        text,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        softWrap = false
    )
}

@Composable
private fun ExplainText(text: String, topPadding: Int = 2) {
    if (text.isBlank()) return
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = topPadding.dp)
    )
}

/** Solid verdict/status colours (0.8.23): white text clears contrast on all. */
private val PILL_GREEN = Color(0xFF1B5E20)
private val PILL_AMBER = Color(0xFF9A5200)
private val PILL_RED = Color(0xFF8C1D18)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PoruthamScreen(tamil: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Blank until details are entered (owner feedback: prefilled
    // reference names read as a bug). The last matched pair is restored
    // from prefs, and either partner can be loaded from saved profiles.
    val customPlace = stringResource(R.string.custom_place)
    fun formFrom(p: AppPrefs.PoruthamPerson?): PersonForm {
        if (p == null) {
            return PersonForm("", LocalDate.now(), LocalTime.of(12, 0), "", "", customPlace)
        }
        return PersonForm(
            initName = p.name,
            initDate = runCatching { LocalDate.parse(p.dateIso) }.getOrDefault(LocalDate.now()),
            initTime = runCatching { LocalTime.parse(p.timeHms) }.getOrDefault(LocalTime.of(12, 0)),
            initLat = p.latText,
            initLon = p.lonText,
            initPlace = p.placeLabel.ifBlank { customPlace }
        )
    }
    val male = remember { formFrom(AppPrefs.poruthamMale(context.applicationContext)) }
    val female = remember { formFrom(AppPrefs.poruthamFemale(context.applicationContext)) }
    val savedProfiles = remember { ProfileStore(context.applicationContext).load() }
    var extendedTick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { PlaceAtlas.loadExtended(context.applicationContext) }
        extendedTick++
    }

    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var maleChart by remember { mutableStateOf<ChartResult?>(null) }
    var femaleChart by remember { mutableStateOf<ChartResult?>(null) }
    var tenReport by remember { mutableStateOf<PoruthamEngine.Report?>(null) }
    var stellar by remember { mutableStateOf<PoruthamEngine.StellarReport?>(null) }
    var kpReport by remember { mutableStateOf<PoruthamEngine.KpReport?>(null) }

    fun runMatch() {
        val mIn = male.toInput()
        val fIn = female.toInput()
        if (mIn == null || fIn == null) {
            error = context.getString(R.string.error_check_input)
            return
        }
        error = null
        busy = true
        scope.launch {
            try {
                val (mc, fc) = withContext(Dispatchers.IO) {
                    ChartEngine.calculate(context, mIn) to ChartEngine.calculate(context, fIn)
                }
                maleChart = mc
                femaleChart = fc
                tenReport = PoruthamEngine.match(
                    groomStar = mc.moon.starIndex,
                    groomSign = mc.moon.signIndex,
                    brideStar = fc.moon.starIndex,
                    brideSign = fc.moon.signIndex
                )
                stellar = PoruthamEngine.stellar(mc, fc)
                kpReport = PoruthamEngine.kpReport(
                    mc, fc,
                    com.universalrp.rpastrology.engine.AstrologySettings.load(context.applicationContext)
                )
                AppPrefs.savePoruthamPair(context, male.snapshot(), female.snapshot())
            } catch (e: UnsatisfiedLinkError) {
                error = context.getString(R.string.error_native)
            } catch (e: Exception) {
                error = context.getString(R.string.error_check_input)
            }
            busy = false
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ToolTitle(stringResource(R.string.home_porutham), onBack)
        Text(
            stringResource(R.string.porutham_enter_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )

        PersonFields(stringResource(R.string.porutham_male), male, tamil, extendedTick, savedProfiles)
        PersonFields(stringResource(R.string.porutham_female), female, tamil, extendedTick, savedProfiles)

        OutlinedButton(onClick = { runMatch() }, modifier = Modifier.fillMaxWidth(), enabled = !busy) {
            if (busy) {
                CircularProgressIndicator(Modifier.padding(end = 8.dp))
                Text(stringResource(R.string.calculating))
            } else {
                Text(stringResource(R.string.porutham_match_btn))
            }
        }
        if (error != null) {
            Text(error!!, color = MaterialTheme.colorScheme.error)
        }

        val mc = maleChart
        val fc = femaleChart
        val st = stellar
        if (mc != null && fc != null && st != null) {
            val maleLagnaSign = Nakshatra.signIndexOf(mc.ascendantSidereal)
            val femaleLagnaSign = Nakshatra.signIndexOf(fc.ascendantSidereal)
            val overall = tenReport?.let { PoruthamEngine.overallSummary(it, st, kpReport) }
            val stellarExp = PoruthamEngine.stellarExplanation(st)
            val relExp = PoruthamEngine.relationshipExplanation(st)
            if (overall != null) {
                val verdictBg = when (overall.verdict) {
                    PoruthamEngine.OverallVerdictKind.STRONG -> PILL_GREEN
                    PoruthamEngine.OverallVerdictKind.MODERATE -> PILL_AMBER
                    PoruthamEngine.OverallVerdictKind.CAUTION -> PILL_RED
                }
                val verdictTint = when (overall.verdict) {
                    PoruthamEngine.OverallVerdictKind.STRONG -> Color(0xFF2E7D32)
                    PoruthamEngine.OverallVerdictKind.MODERATE -> Color(0xFFEF6C00)
                    PoruthamEngine.OverallVerdictKind.CAUTION -> Color(0xFFC62828)
                }
                SectionHeader(
                    if (tamil) "ஒட்டுமொத்த பொருத்தம்" else "Overall Porutham"
                )
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = verdictTint.copy(alpha = 0.13f)
                    )
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(overall.verdict(tamil), verdictBg)
                        // At-a-glance scorecard chips (0.8.23).
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ScoreChip(
                                (if (tamil) "10-பொருத்தம்" else "10-Porutham") +
                                    " (" + "%.1f".format(Locale.ENGLISH, overall.score) + " / 10)"
                            )
                            ScoreChip(PoruthamEngine.rajjuLabel(overall.rajjuMet, tamil))
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ScoreChip(PoruthamEngine.vedhaLabel(overall.vedhaMet, tamil))
                            ScoreChip(
                                if (tamil) {
                                    "புனர்பூ: " + when {
                                        overall.punarpuMale && overall.punarpuFemale -> "பரஸ்பரம் உண்டு"
                                        overall.punarpuMale || overall.punarpuFemale -> "ஒருபக்கம் உண்டு"
                                        else -> "இல்லை"
                                    }
                                } else {
                                    "Punarpu: " + when {
                                        overall.punarpuMale && overall.punarpuFemale -> "Mutual"
                                        overall.punarpuMale || overall.punarpuFemale -> "One-sided"
                                        else -> "Absent"
                                    }
                                }
                            )
                        }
                        Text(
                            if (tamil) {
                                "KP லக்னம் & நட்சத்திரம்: ${overall.stellarFavourableCount}/4 சாதகம்"
                            } else {
                                "KP Lagna & Star: ${overall.stellarFavourableCount}/4 favourable"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            if (tamil) "சாதகமான அம்சங்கள்" else "Strengths",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = warnGreen()
                        )
                        overall.strengths(tamil).forEach { line ->
                            Text(
                                "✓ $line",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            if (tamil) "கவனிக்க வேண்டியவை" else "Watch-outs",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = warnAmber()
                        )
                        overall.watchouts(tamil).forEach { line ->
                            Text(
                                "• $line",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            if (tamil) {
                                "ஒட்டுமொத்த விளக்கம்"
                            } else {
                                "Overall Practical Interpretation"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            overall.interpretation(tamil),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            SectionHeader(stringResource(R.string.stellar_title))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        stringResource(R.string.lagna_matching_title),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    ExplainText(
                        if (tamil) {
                            "1/5/9 திரிகோணம் · 4/10 கேந்திரம் · 3/11 உபசயம் = ஆதரவு; " +
                                "6/8 ஷடாஷ்டகம் · 2/12 = சரிசெய்தல் தேவை (மனப்பான்மை உராய்வு)."
                        } else {
                            "1/5/9 trine · 4/10 kendra · 3/11 upachaya = supportive; " +
                                "6/8 shadashtaka · 2/12 = adjustment friction (temperament)."
                        }
                    )
                    PanchLine(
                        "${stringResource(R.string.porutham_male)} ${stringResource(R.string.lagna)}",
                        "${Names.sign(st.maleLagnaSign, tamil)} · " +
                            PanchangamEngine.tatwaOfSign(st.maleLagnaSign).name(tamil)
                    )
                    PanchLine(
                        "${stringResource(R.string.porutham_female)} ${stringResource(R.string.lagna)}",
                        "${Names.sign(st.femaleLagnaSign, tamil)} · " +
                            PanchangamEngine.tatwaOfSign(st.femaleLagnaSign).name(tamil)
                    )
                    StellarCountRow(
                        stringResource(R.string.male_to_female),
                        st.lagnaCountMaleToFemale,
                        PoruthamEngine.countFavourable(st.lagnaCountMaleToFemale),
                        tamil
                    )
                    StellarCountRow(
                        stringResource(R.string.female_to_male),
                        st.lagnaCountFemaleToMale,
                        PoruthamEngine.countFavourable(st.lagnaCountFemaleToMale),
                        tamil
                    )
                    PanchLine(
                        stringResource(R.string.for_male),
                        stringResource(
                            if (PoruthamEngine.countFavourable(st.lagnaCountMaleToFemale)) {
                                R.string.match_yes
                            } else {
                                R.string.match_no
                            }
                        ),
                        valueColor = if (PoruthamEngine.countFavourable(st.lagnaCountMaleToFemale)) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                    PanchLine(
                        stringResource(R.string.for_female),
                        stringResource(
                            if (PoruthamEngine.countFavourable(st.lagnaCountFemaleToMale)) {
                                R.string.match_yes
                            } else {
                                R.string.match_no
                            }
                        ),
                        valueColor = if (PoruthamEngine.countFavourable(st.lagnaCountFemaleToMale)) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                    ExplainText(
                        (if (tamil) "மணமகன்→மணமகள் லக்னம்: " else "Groom→Bride Lagna: ") +
                            if (tamil) stellarExp.lagnaMaleToFemaleTa else stellarExp.lagnaMaleToFemaleEn
                    )
                    ExplainText(
                        (if (tamil) "மணமகள்→மணமகன் லக்னம்: " else "Bride→Groom Lagna: ") +
                            if (tamil) stellarExp.lagnaFemaleToMaleTa else stellarExp.lagnaFemaleToMaleEn
                    )
                    ExplainText(
                        (if (tamil) "லக்ன தத்துவம்: " else "Lagna element: ") +
                            "${PanchangamEngine.tatwaOfSign(st.maleLagnaSign).name(tamil)} / " +
                            "${PanchangamEngine.tatwaOfSign(st.femaleLagnaSign).name(tamil)} — " +
                            if (tamil) stellarExp.lagnaElementTa else stellarExp.lagnaElementEn
                    )
                    Text(
                        stringResource(R.string.star_matching_title),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                    PanchLine(
                        "${stringResource(R.string.porutham_male)} ${stringResource(R.string.nakshatra_label)}",
                        "${Names.star(mc.moon.starIndex, tamil)}-${mc.moon.pada} · " +
                            "${Names.sign(st.maleMoonSign, tamil)} · " +
                            PanchangamEngine.tatwaOfSign(st.maleMoonSign).name(tamil)
                    )
                    PanchLine(
                        "${stringResource(R.string.porutham_female)} ${stringResource(R.string.nakshatra_label)}",
                        "${Names.star(fc.moon.starIndex, tamil)}-${fc.moon.pada} · " +
                            "${Names.sign(st.femaleMoonSign, tamil)} · " +
                            PanchangamEngine.tatwaOfSign(st.femaleMoonSign).name(tamil)
                    )
                    StellarCountRow(
                        stringResource(R.string.male_to_female),
                        st.starCountMaleToFemale,
                        PoruthamEngine.countFavourable(st.starCountMaleToFemale),
                        tamil
                    )
                    StellarCountRow(
                        stringResource(R.string.female_to_male),
                        st.starCountFemaleToMale,
                        PoruthamEngine.countFavourable(st.starCountFemaleToMale),
                        tamil
                    )
                    PanchLine(
                        stringResource(R.string.for_male),
                        stringResource(
                            if (PoruthamEngine.countFavourable(st.starCountMaleToFemale)) {
                                R.string.match_yes
                            } else {
                                R.string.match_no
                            }
                        ),
                        valueColor = if (PoruthamEngine.countFavourable(st.starCountMaleToFemale)) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                    PanchLine(
                        stringResource(R.string.for_female),
                        stringResource(
                            if (PoruthamEngine.countFavourable(st.starCountFemaleToMale)) {
                                R.string.match_yes
                            } else {
                                R.string.match_no
                            }
                        ),
                        valueColor = if (PoruthamEngine.countFavourable(st.starCountFemaleToMale)) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                    ExplainText(
                        (if (tamil) "மணமகன்→மணமகள் நட்சத்திரம்: " else "Groom→Bride Star: ") +
                            if (tamil) stellarExp.starMaleToFemaleTa else stellarExp.starMaleToFemaleEn
                    )
                    ExplainText(
                        (if (tamil) "மணமகள்→மணமகன் நட்சத்திரம்: " else "Bride→Groom Star: ") +
                            if (tamil) stellarExp.starFemaleToMaleTa else stellarExp.starFemaleToMaleEn
                    )
                    ExplainText(
                        (if (tamil) "சந்திர தத்துவம்: " else "Moon element: ") +
                            "${PanchangamEngine.tatwaOfSign(st.maleMoonSign).name(tamil)} / " +
                            "${PanchangamEngine.tatwaOfSign(st.femaleMoonSign).name(tamil)} — " +
                            if (tamil) stellarExp.moonElementTa else stellarExp.moonElementEn
                    )
                    Text(
                        if (tamil) stellarExp.summaryTa else stellarExp.summaryEn,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }

            SectionHeader(stringResource(R.string.blessings_title))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                        Text(
                            stringResource(R.string.tab_details),
                            Modifier.weight(0.34f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            stringResource(R.string.porutham_male),
                            Modifier.weight(0.33f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            stringResource(R.string.porutham_female),
                            Modifier.weight(0.33f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    st.blessings.forEach { row ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Row(Modifier.fillMaxWidth()) {
                                Text(
                                    if (tamil) row.nameTa else row.nameEn,
                                    Modifier.weight(0.34f),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    row.maleHouses,
                                    Modifier.weight(0.33f),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    row.femaleHouses,
                                    Modifier.weight(0.33f),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (row.meaning(tamil).isNotBlank()) {
                                Text(
                                    row.meaning(tamil),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 2.dp, top = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        PoruthamEngine.blessingsTakeaway(st, tamil),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }

            SectionHeader(stringResource(R.string.relationships_title))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        relExp.header(tamil),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    PanchLine(
                        "${stringResource(R.string.rel_579_label)} (${stringResource(R.string.porutham_male)})",
                        st.rel579Male.joinToString(", ") { it.name(tamil) }.ifBlank { "–" }
                    )
                    PanchLine(
                        "${stringResource(R.string.rel_579_label)} (${stringResource(R.string.porutham_female)})",
                        st.rel579Female.joinToString(", ") { it.name(tamil) }.ifBlank { "–" }
                    )
                    PanchLine(
                        "${stringResource(R.string.rel_6812_label)} (${stringResource(R.string.porutham_male)})",
                        st.rel6812Male.joinToString(", ") { it.name(tamil) }.ifBlank { "–" }
                    )
                    PanchLine(
                        "${stringResource(R.string.rel_6812_label)} (${stringResource(R.string.porutham_female)})",
                        st.rel6812Female.joinToString(", ") { it.name(tamil) }.ifBlank { "–" }
                    )
                    if (relExp.mixedMale.isNotEmpty() || relExp.mixedFemale.isNotEmpty()) {
                        val mixedText = buildString {
                            if (relExp.mixedMale.isNotEmpty()) {
                                append(
                                    (if (tamil) "மணமகன்" else "Groom") + ": " +
                                        relExp.mixedMale.joinToString(", ") { it.name(tamil) }
                                )
                            }
                            if (relExp.mixedMale.isNotEmpty() && relExp.mixedFemale.isNotEmpty()) append(" · ")
                            if (relExp.mixedFemale.isNotEmpty()) {
                                append(
                                    (if (tamil) "மணமகள்" else "Bride") + ": " +
                                        relExp.mixedFemale.joinToString(", ") { it.name(tamil) }
                                )
                            }
                        }
                        Text(
                            "⚠ " + (if (tamil) "கலவை (இரு தொகுதிகளிலும்): " else "Mixed (in both sets): ") + mixedText +
                                if (tamil) " — பலன் கலவையாக இருக்கும்." else " — results will be mixed.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = warnAmber(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        relExp.takeaway(tamil),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }

        val kpr = kpReport
        if (mc != null && fc != null && kpr != null) {
            SectionHeader(stringResource(R.string.kp_porutham_title))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PanchLine(
                        "${stringResource(R.string.porutham_male)} ${if (tamil) "7ஆம் பாவ உபநாதன்" else "7th CSL"}",
                        kpr.maleCsl7.name(tamil)
                    )
                    PanchLine(
                        "${stringResource(R.string.porutham_female)} ${if (tamil) "7ஆம் பாவ உபநாதன்" else "7th CSL"}",
                        kpr.femaleCsl7.name(tamil)
                    )
                    PanchLine(
                        "${stringResource(R.string.porutham_male)} ${if (tamil) "5ஆம் பாவ உபநாதன்" else "5th CSL"}",
                        kpr.maleCsl5.name(tamil)
                    )
                    PanchLine(
                        "${stringResource(R.string.porutham_female)} ${if (tamil) "5ஆம் பாவ உபநாதன்" else "5th CSL"}",
                        kpr.femaleCsl5.name(tamil)
                    )
                    PanchLine(
                        "${stringResource(R.string.porutham_male)} ${if (tamil) "11ஆம் பாவ உபநாதன்" else "11th CSL"}",
                        kpr.maleCsl11.name(tamil)
                    )
                    PanchLine(
                        "${stringResource(R.string.porutham_female)} ${if (tamil) "11ஆம் பாவ உபநாதன்" else "11th CSL"}",
                        kpr.femaleCsl11.name(tamil)
                    )
                    // CSL roles + signified-houses assessment (0.8.23).
                    ExplainText(
                        (if (tamil) "மணமகன் " else "Groom ") +
                            "${PoruthamEngine.cslRole(7, tamil)}: ${kpr.maleCsl7.name(tamil)} — " +
                            PoruthamEngine.cslAssessment(kpr.maleCsl7Houses, tamil)
                    )
                    ExplainText(
                        (if (tamil) "மணமகள் " else "Bride ") +
                            "${PoruthamEngine.cslRole(7, tamil)}: ${kpr.femaleCsl7.name(tamil)} — " +
                            PoruthamEngine.cslAssessment(kpr.femaleCsl7Houses, tamil)
                    )
                    ExplainText(
                        (if (tamil) "மணமகன் " else "Groom ") +
                            "${PoruthamEngine.cslRole(5, tamil)}: ${kpr.maleCsl5.name(tamil)} — " +
                            PoruthamEngine.cslAssessment(kpr.maleCsl5Houses, tamil)
                    )
                    ExplainText(
                        (if (tamil) "மணமகள் " else "Bride ") +
                            "${PoruthamEngine.cslRole(5, tamil)}: ${kpr.femaleCsl5.name(tamil)} — " +
                            PoruthamEngine.cslAssessment(kpr.femaleCsl5Houses, tamil)
                    )
                    ExplainText(
                        (if (tamil) "மணமகன் " else "Groom ") +
                            "${PoruthamEngine.cslRole(11, tamil)}: ${kpr.maleCsl11.name(tamil)} — " +
                            PoruthamEngine.cslAssessment(kpr.maleCsl11Houses, tamil)
                    )
                    ExplainText(
                        (if (tamil) "மணமகள் " else "Bride ") +
                            "${PoruthamEngine.cslRole(11, tamil)}: ${kpr.femaleCsl11.name(tamil)} — " +
                            PoruthamEngine.cslAssessment(kpr.femaleCsl11Houses, tamil)
                    )
                    PanchLine(
                        if (tamil) "புனர்பூ தோஷம் (ஆண்)" else "Punarpu Dosha (Male)",
                        if (kpr.punarpuMale) (if (tamil) "உள்ளது" else "Present") else (if (tamil) "இல்லை" else "Absent")
                    )
                    PanchLine(
                        if (tamil) "புனர்பூ தோஷம் (பெண்)" else "Punarpu Dosha (Female)",
                        if (kpr.punarpuFemale) (if (tamil) "உள்ளது" else "Present") else (if (tamil) "இல்லை" else "Absent")
                    )
                    Text(
                        if (kpr.punarpuNote(tamil).isNotBlank()) {
                            kpr.punarpuNote(tamil)
                        } else {
                            PoruthamEngine.punarpuExplanation(
                                kpr.punarpuMale, kpr.punarpuFemale, kpr.syncWindowsEn.isNotEmpty()
                            ).let { if (tamil) it.second else it.first }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Text(
                        if (tamil) kpr.verdictTa else kpr.verdictEn,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        val rep = tenReport
        if (rep != null) {
            SectionHeader(stringResource(R.string.tab_porutham))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        stringResource(
                            R.string.porutham_score,
                            "%.1f".format(Locale.ENGLISH, rep.totalScore)
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    // Unambiguous critical-gate labels (0.8.23): never a
                    // bare yes/no beside "Vedha".
                    FlowRow(
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill(
                            PoruthamEngine.rajjuLabel(rep.rajjuMet, tamil),
                            if (rep.rajjuMet) PILL_GREEN else PILL_RED,
                            fontSizeSp = 12f, singleLine = true
                        )
                        StatusPill(
                            PoruthamEngine.vedhaLabel(rep.vedhaMet, tamil),
                            if (rep.vedhaMet) PILL_GREEN else PILL_RED,
                            fontSizeSp = 12f, singleLine = true
                        )
                    }
                    rep.rows.forEachIndexed { index, row ->
                        if (index > 0) {
                            HorizontalDivider(
                                Modifier.padding(vertical = 6.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            )
                        }
                        // Stacked block per porutham (0.8.23): name + pill,
                        // full-width technical detail, plain explanation.
                        Column(Modifier.fillMaxWidth()) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    row.name(tamil),
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                StatusPill(
                                    row.status.label(tamil),
                                    when (row.status) {
                                        PoruthamEngine.Status.MATCH -> PILL_GREEN
                                        PoruthamEngine.Status.PARTIAL -> PILL_AMBER
                                        PoruthamEngine.Status.MISMATCH -> PILL_RED
                                    }
                                )
                            }
                            Text(
                                row.detail(tamil),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (row.explanation(tamil).isNotBlank()) {
                                Text(
                                    row.explanation(tamil),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Text(
                        PoruthamEngine.tenPoruthamPracticalNote(rep, tamil),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
            val mc = maleChart
            val fc = femaleChart
            if (CoupleMuhurthamEngine.grade(rep) != null && mc != null && fc != null) {
                CoupleMuhurthamFinder(
                    tamil = tamil,
                    groom = CoupleMuhurthamEngine.Partner(mc.moon.starIndex, mc.moon.signIndex),
                    bride = CoupleMuhurthamEngine.Partner(fc.moon.starIndex, fc.moon.signIndex),
                    defaultPlace = Place(
                        nameEn = male.placeLabel,
                        nameTa = male.placeLabel,
                        lat = mc.input.latitudeDeg,
                        lon = mc.input.longitudeDeg,
                        zoneId = mc.input.zoneId.id
                    )
                )
            }
        }
    }
}
