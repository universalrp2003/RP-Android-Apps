package com.universalrp.rpastrology.ui

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalrp.rpastrology.engine.AppPrefs
import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.ChartProfile
import com.universalrp.rpastrology.engine.ProfileStore
import com.universalrp.rpastrology.engine.SkyLiveProvider
import com.universalrp.rpastrology.engine.SkyProjectionEngine
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.Nakshatra
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.Place
import com.universalrp.rpastrology.kp.PlaceAtlas
import com.universalrp.rpastrology.kp.SubLordTable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Live 3D sky opening screen (0.5.0): the observer stands at the centre
 * of a circular horizon disc under the real sky — only the 9 Navagrahas,
 * placed by live Swiss Ephemeris positions projected to horizontal
 * coordinates for the selected place (default Tiruchirappalli). Pure
 * Compose Canvas with a small yaw/pitch/zoom perspective camera; no
 * Earth globe, no outer planets, fully offline.
 */

private val CARD_BG = Color(0xFF0B1633)
private val GOLD = Color(0xFFF5C542)
private val SSKY = Color(0xFF8FD8FF)

private fun grahaColor(graha: Graha): Color = when (graha) {
    Graha.SUN -> Color(0xFFFFC93C)
    Graha.MOON -> Color(0xFFE8EDF7)
    Graha.MARS -> Color(0xFFFF6B4A)
    Graha.MERCURY -> Color(0xFFB8C4CE)
    Graha.JUPITER -> Color(0xFFE8C07A)
    Graha.VENUS -> Color(0xFFFFE9A8)
    Graha.SATURN -> Color(0xFFC9A86A)
    Graha.RAHU -> Color(0xFFB79CED)
    Graha.KETU -> Color(0xFF8FA3C4)
    Graha.URANUS, Graha.NEPTUNE, Graha.PLUTO -> Color(0xFF888888)
}

private fun grahaOrbDp(graha: Graha): Float = when (graha) {
    Graha.SUN -> 10f
    Graha.MOON -> 8f
    Graha.JUPITER -> 7.5f
    Graha.SATURN -> 7f
    Graha.VENUS -> 6.5f
    Graha.MARS, Graha.RAHU, Graha.KETU -> 6f
    Graha.MERCURY -> 5.5f
    Graha.URANUS, Graha.NEPTUNE, Graha.PLUTO -> 5f
}

private val SIGN_SHORT_EN = listOf(
    "Ari", "Tau", "Gem", "Can", "Leo", "Vir", "Lib", "Sco", "Sag", "Cap", "Aqu", "Pis"
)
private val SIGN_SHORT_TA = listOf(
    "மேஷ", "ரிஷ", "மிது", "கடக", "சிம்", "கன்", "துலா", "விரு", "தனு", "மக", "கும்", "மீன"
)

/** Perspective projector: dome unit vector → screen (x, y, depth toward viewer). */
private class SkyProjector(
    private val cx: Float,
    private val cy: Float,
    private val scale: Float,
    yaw: Float,
    pitch: Float
) {
    private val cosYaw = cos(yaw)
    private val sinYaw = sin(yaw)
    private val cosPitch = cos(pitch)
    private val sinPitch = sin(pitch)

    fun project(v: SkyProjectionEngine.Vec3): Triple<Float, Float, Float> {
        val x = v.x.toFloat()
        val y = v.y.toFloat()
        val z = v.z.toFloat()
        val x1 = x * cosYaw + z * sinYaw
        val z1 = -x * sinYaw + z * cosYaw
        val y2 = y * cosPitch - z1 * sinPitch
        val z2 = y * sinPitch + z1 * cosPitch
        val camDist = 3.4f
        val persp = camDist / (camDist - z2).coerceAtLeast(0.45f)
        return Triple(cx + x1 * persp * scale, cy - y2 * persp * scale, z2)
    }
}

private data class StarRaDec(val raDeg: Double, val decDeg: Double, val phase: Float, val size: Float)

private fun dirEq(raDeg: Double, decDeg: Double): Triple<Double, Double, Double> {
    val ra = Math.toRadians(raDeg)
    val dec = Math.toRadians(decDeg)
    val c = cos(dec)
    return Triple(c * cos(ra), c * sin(ra), sin(dec))
}

@Composable
fun LiveSkyScreen(
    tamil: Boolean,
    onOpenHoroscope: () -> Unit,
    onOpenPanchangam: () -> Unit,
    onOpenPorutham: () -> Unit,
    onOpenProfiles: () -> Unit
) {
    val context = LocalContext.current
    var place by remember {
        mutableStateOf(
            PlaceAtlas.byNameEn("Tiruchirappalli")
                ?: Place("Tiruchirappalli", "திருச்சிராப்பள்ளி", 10.7905, 78.7047, "Asia/Kolkata")
        )
    }
    val zone = remember(place) {
        runCatching { ZoneId.of(place.zoneId) }.getOrDefault(ZoneId.of("Asia/Kolkata"))
    }
    var snapshot by remember { mutableStateOf<SkyProjectionEngine.SkySnapshot?>(null) }
    var displayInstant by remember { mutableStateOf(Instant.now()) }
    // null = following the real clock; otherwise a frozen/playing virtual instant.
    var virtualEpochSec by remember { mutableStateOf<Double?>(null) }
    var playing by remember { mutableStateOf(false) }
    var speedHoursPerSec by remember { mutableStateOf(1.0) }
    var selected by remember { mutableStateOf<Graha?>(Graha.SUN) }
    var showPlacePicker by remember { mutableStateOf(false) }
    var yaw by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(0.05f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var autoOrbit by remember { mutableStateOf(false) }
    val screenPos = remember { mutableMapOf<Graha, Offset>() }

    LaunchedEffect(place) {
        while (true) {
            val tickStart = System.currentTimeMillis()
            if (playing) {
                val nowSec = Instant.now().epochSecond.toDouble()
                val cur = virtualEpochSec ?: nowSec
                virtualEpochSec = cur + speedHoursPerSec * 3600.0 * 0.25
            }
            if (autoOrbit) yaw += 0.0035f
            val display = virtualEpochSec?.let { Instant.ofEpochSecond(it.toLong()) }
                ?: Instant.now()
            displayInstant = display
            val jd = AstroMath.juldayUt(LocalDateTime.ofInstant(display, zone), zone)
            val snap = withContext(Dispatchers.IO) {
                runCatching {
                    SkyLiveProvider.snapshot(
                        context.applicationContext, jd, place.lat, place.lon
                    )
                }.getOrNull()
            }
            if (snap != null) snapshot = snap
            val elapsed = System.currentTimeMillis() - tickStart
            delay((250L - elapsed).coerceAtLeast(16L))
        }
    }

    val snap = snapshot
    val isLive = virtualEpochSec == null
    val locale = if (tamil) Locale("ta") else Locale.ENGLISH
    val dateFmt = remember(locale) {
        DateTimeFormatter.ofPattern("dd-MMM-yyyy HH:mm:ss", locale)
    }
    val zoneLabel = remember(place, locale) {
        if (place.zoneId == "Asia/Kolkata") "IST"
        else zone.getDisplayName(TextStyle.SHORT, locale)
    }

    Column(
        Modifier.fillMaxSize().background(Color(0xFF040814)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // ---- Top HUD ----
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(CARD_BG.copy(alpha = 0.82f)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        (if (tamil) "நேரலை வானம்" else "Live Sky") +
                            "  •  " + dateFmt.format(displayInstant.atZone(zone)) + " " + zoneLabel,
                        color = Color(0xFFF4F7FF), fontSize = 15.sp, fontWeight = FontWeight.Bold
                    )
                    if (!isLive) {
                        Text(
                            if (tamil) "⏩ நேர-தாமதம் காட்சி (Time-lapse)" else "⏩ Time-lapse view",
                            color = GOLD, fontSize = 11.sp, fontWeight = FontWeight.Bold
                        )
                    }
                }
                val stateLabel = when (snap?.state) {
                    SkyProjectionEngine.SkyState.DAY -> if (tamil) "பகல்" else "Day"
                    SkyProjectionEngine.SkyState.CIVIL_TWILIGHT,
                    SkyProjectionEngine.SkyState.NAUTICAL_TWILIGHT ->
                        if (tamil) "அந்தி" else "Twilight"
                    SkyProjectionEngine.SkyState.NIGHT -> if (tamil) "இரவு" else "Night"
                    null -> "…"
                }
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(GOLD.copy(alpha = 0.9f))
                        .clickable { /* badge only */ }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(stateLabel, color = Color(0xFF1B2A4A), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(Color(0xFF1B2745)).clickable { showPlacePicker = true }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        "📍 " + place.name(tamil) + " • " +
                            String.format(Locale.US, "%.2f°%s, %.2f°%s",
                                abs(place.lat), if (place.lat >= 0) "N" else "S",
                                abs(place.lon), if (place.lon >= 0) "E" else "W"),
                        color = SSKY, fontSize = 12.sp, fontWeight = FontWeight.Bold
                    )
                }
                if (snap != null) {
                    val ascSign = Nakshatra.signIndexOf(snap.ascendantSiderealDeg)
                    val ascStar = Nakshatra.starIndexOf(snap.ascendantSiderealDeg)
                    val ascPada = Nakshatra.padaOf(snap.ascendantSiderealDeg)
                    Text(
                        (if (tamil) "லக்னம்" else "Lagna") + " • " + Names.sign(ascSign, tamil) +
                            " " + AstroMath.formatShortInSign(snap.ascendantSiderealDeg) +
                            " • " + Names.star(ascStar, tamil) + "-" + ascPada,
                        color = GOLD, fontSize = 12.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // ---- Camera presets + auto-orbit ----
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SkyChip(if (tamil) "அடிவானம்" else "Horizon", pitch in -0.05f..0.2f && !autoOrbit) {
                yaw = 0f; pitch = 0.05f; zoom = 1f; autoOrbit = false
            }
            SkyChip(if (tamil) "வானக்குவிமாடம்" else "Sky Dome", pitch < -0.6f && pitch > -1.1f) {
                pitch = -0.85f; zoom = 1f; autoOrbit = false
            }
            SkyChip(if (tamil) "மேலிருந்து" else "Top-Down", pitch <= -1.1f) {
                pitch = -1.35f; zoom = 0.9f; autoOrbit = false
            }
            SkyChip("⟳ " + if (tamil) "சுழற்சி" else "Orbit", autoOrbit) { autoOrbit = !autoOrbit }
        }

        // ---- The 3D sky canvas ----
        SkyCanvas(
            tamil = tamil,
            snap = snap,
            yaw = yaw,
            pitch = pitch,
            zoom = zoom,
            selected = selected,
            screenPos = screenPos,
            onTapPlanet = { selected = it },
            onTransform = { panX, panY, zoomChange ->
                yaw += panX * 0.005f
                pitch = (pitch + panY * 0.005f).coerceIn(-1.45f, 1.45f)
                zoom = (zoom * zoomChange).coerceIn(0.6f, 2.6f)
            },
            modifier = Modifier.fillMaxWidth().weight(1f)
        )

        // ---- Time-lapse controls ----
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SkyChip(if (isLive) "● " + (if (tamil) "நேரலை (Live)" else "Live (Now)")
                    else if (tamil) "நேரலை" else "Live", isLive) {
                virtualEpochSec = null; playing = false
            }
            SkyChip(if (playing) "❚❚ " + (if (tamil) "நிறுத்து" else "Pause")
                    else "▶ " + (if (tamil) "இயக்கு" else "Play"), playing) {
                if (virtualEpochSec == null) {
                    virtualEpochSec = Instant.now().epochSecond.toDouble()
                }
                playing = !playing
            }
            SkyChip("1hr/s", speedHoursPerSec == 1.0) { speedHoursPerSec = 1.0 }
            SkyChip("1day/s", speedHoursPerSec == 24.0) { speedHoursPerSec = 24.0 }
            Text(
                if (tamil) "விரலை நகர்த்தி சுழற்றுங்கள்" else "Drag to rotate • Pinch to zoom",
                color = SSKY.copy(alpha = 0.75f), fontSize = 11.sp
            )
        }

        // ---- Compact 9-planet strip ----
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(Names.GRAHAS_9) { graha ->
                val p = snap?.planets?.firstOrNull { it.graha == graha }
                val label = graha.short(tamil) +
                    (if (p != null) " " + AstroMath.formatShortInSign(p.siderealLonDeg) else "")
                SkyChip(label, selected == graha) { selected = graha }
                Spacer(Modifier.width(2.dp))
            }
        }

        // ---- Planet inspector card ----
        val selGraha = selected
        val selPlanet = if (selGraha != null) {
            snap?.planets?.firstOrNull { it.graha == selGraha }
        } else null
        if (selGraha != null && selPlanet != null) {
            PlanetInspector(tamil = tamil, planet = selPlanet,
                phaseDeg = snap?.moonPhaseDeg ?: 0.0,
                onClose = { selected = null })
        }

        // ---- Bottom navigation dock ----
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DockButton("☉", "ஜாதகம்", "Horoscope", tamil, Modifier.weight(1f)) { onOpenHoroscope() }
            DockButton("☾", "பஞ்சாங்கம்", "Panchangam", tamil, Modifier.weight(1f)) { onOpenPanchangam() }
            DockButton("♡", "பொருத்தம்", "Porutham", tamil, Modifier.weight(1f)) { onOpenPorutham() }
            DockButton("★", "சேமிப்பு", "Saved", tamil, Modifier.weight(1f)) { onOpenProfiles() }
        }
    }

    if (showPlacePicker) {
        SkyPlacePicker(
            tamil = tamil,
            onDismiss = { showPlacePicker = false },
            onPick = { picked ->
                place = picked
                snapshot = null
                AppPrefs.recordFrequent(context, picked)
                showPlacePicker = false
            }
        )
    }
}

@Composable
private fun SkyChip(text: String, isSelected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (isSelected) GOLD else Color(0xFF1B2745).copy(alpha = 0.9f))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text,
            color = if (isSelected) Color(0xFF1B2A4A) else Color(0xFFF4F7FF),
            fontSize = 12.sp, fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun DockButton(
    glyph: String,
    ta: String,
    en: String,
    tamil: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF1B2745).copy(alpha = 0.92f))
            .clickable { onClick() }
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(glyph, color = GOLD, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(if (tamil) ta else en, color = Color(0xFFF4F7FF), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(if (tamil) en else ta, color = SSKY.copy(alpha = 0.65f), fontSize = 9.sp)
    }
}

@Composable
private fun PlanetInspector(
    tamil: Boolean,
    planet: SkyProjectionEngine.SkyPlanet,
    phaseDeg: Double,
    onClose: () -> Unit
) {
    val graha = planet.graha
    val signIdx = Nakshatra.signIndexOf(planet.siderealLonDeg)
    val starIdx = Nakshatra.starIndexOf(planet.siderealLonDeg)
    val pada = Nakshatra.padaOf(planet.siderealLonDeg)
    val starLord = Nakshatra.lordOfStar(starIdx)
    val subLord = SubLordTable.subLordOf(planet.siderealLonDeg).lord
    val subSubLord = SubLordTable.subSubLordOf(planet.siderealLonDeg).lord
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(CARD_BG.copy(alpha = 0.88f)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                graha.name(tamil) + " • " + graha.name(!tamil),
                Modifier.weight(1f), color = grahaColor(graha),
                fontSize = 16.sp, fontWeight = FontWeight.Bold
            )
            when {
                planet.retrograde -> Text(
                    if (tamil) "பின்னோக்கு • R" else "Retrograde",
                    color = Color(0xFFFFB74D), fontSize = 11.sp, fontWeight = FontWeight.Bold
                )
                planet.combust -> Text(
                    if (tamil) "அஸ்தமனம்" else "Combust",
                    color = Color(0xFFFF8A65), fontSize = 11.sp, fontWeight = FontWeight.Bold
                )
                else -> Text(
                    if (tamil) "நேர்க்கதி" else "Direct",
                    color = Color(0xFF7BE0B8), fontSize = 11.sp, fontWeight = FontWeight.Bold
                )
            }
            Text(
                " ✕", color = SSKY, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onClose() }.padding(horizontal = 6.dp)
            )
        }
        InfoRow(
            if (tamil) "ராசி" else "Rasi",
            Names.sign(signIdx, tamil) + " (" + Names.sign(signIdx, !tamil) + ") " +
                AstroMath.formatInSign(planet.siderealLonDeg)
        )
        InfoRow(
            if (tamil) "நட்சத்திரம் & பாதம்" else "Nakshatra & Pada",
            Names.star(starIdx, tamil) + " (" + Names.star(starIdx, !tamil) + ") • " +
                (if (tamil) "பாதம் " else "Pada ") + pada
        )
        InfoRow(
            "KP",
            "StL " + starLord.short(tamil) + " • SbL " + subLord.short(tamil) +
                " • SSL " + subSubLord.short(tamil)
        )
        InfoRow(
            if (tamil) "வான நிலை" else "Sky Position",
            String.format(Locale.US, "Alt %.1f° • Az %.1f°", planet.altitudeDeg, planet.azimuthDeg) +
                " • " + if (planet.aboveHorizon) {
                    if (tamil) "அடிவானத்திற்கு மேல்" else "Above horizon"
                } else {
                    if (tamil) "அடிவானத்திற்கு கீழ்" else "Below horizon"
                }
        )
        if (graha == Graha.MOON) {
            InfoRow(
                if (tamil) "சந்திர கலை" else "Moon Phase",
                String.format(Locale.US, "%.0f°", phaseDeg) + " • " +
                    String.format(Locale.US, "%.0f%%", SkyProjectionEngine.moonIllumination(phaseDeg) * 100.0)
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), color = SSKY, fontSize = 12.sp)
        Text(value, color = Color(0xFFF4F7FF), fontSize = 12.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End)
    }
}

@Composable
private fun SkyPlacePicker(tamil: Boolean, onDismiss: () -> Unit, onPick: (Place) -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var profiles by remember { mutableStateOf<List<ChartProfile>>(emptyList()) }
    LaunchedEffect(Unit) {
        profiles = withContext(Dispatchers.IO) {
            runCatching { ProfileStore(context).load() }.getOrDefault(emptyList())
        }
    }
    LaunchedEffect(query) {
        val q = query.trim()
        results = if (q.isEmpty()) emptyList()
        else withContext(Dispatchers.IO) { PlaceAtlas.search(q, 12) }
    }
    val freq = remember { AppPrefs.frequentPlaces(context) }
    val trichy = remember {
        PlaceAtlas.byNameEn("Tiruchirappalli")
            ?: Place("Tiruchirappalli", "திருச்சிராப்பள்ளி", 10.7905, 78.7047, "Asia/Kolkata")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (tamil) "வானத்திற்கு இடம் தேர்வு" else "Sky observer place",
                fontWeight = FontWeight.Bold)
        },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(if (tamil) "இடத்தைத் தேடுங்கள்" else "Search place") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Column(
                    Modifier.fillMaxWidth().height(300.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (query.isBlank()) {
                        PickerRow(if (tamil) "திருச்சி (இயல்புநிலை)" else "Trichy (default)", trichy) { onPick(it) }
                        Text(if (tamil) "அடிக்கடி பயன்படுத்தியவை" else "Frequent places",
                            color = GOLD, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        freq.forEach { p -> PickerRowPlace(p, tamil) { onPick(it) } }
                        val profilePlaces = profiles.map {
                            Place(it.placeLabel.ifBlank { it.name }, it.placeLabel.ifBlank { it.name },
                                it.lat, it.lon, it.zoneId)
                        }.distinctBy { Triple(it.lat, it.lon, it.nameEn) }
                        if (profilePlaces.isNotEmpty()) {
                            Text(if (tamil) "சேமித்த சுயவிவர இடங்கள்" else "Saved profile places",
                                color = GOLD, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            profilePlaces.forEach { p -> PickerRowPlace(p, tamil) { onPick(it) } }
                        }
                    } else {
                        results.forEach { p -> PickerRowPlace(p, tamil) { onPick(it) } }
                        if (results.isEmpty()) {
                            Text(if (tamil) "எதுவும் கிடைக்கவில்லை" else "No places found",
                                fontSize = 13.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(if (tamil) "மூடு" else "Close") }
        }
    )
}

@Composable
private fun PickerRow(label: String, place: Place, onPick: (Place) -> Unit) {
    Text(
        label + "  •  " + String.format(Locale.US, "%.4f, %.4f", place.lat, place.lon),
        Modifier.fillMaxWidth().clickable { onPick(place) }.padding(vertical = 8.dp),
        fontSize = 14.sp, fontWeight = FontWeight.Bold
    )
}

@Composable
private fun PickerRowPlace(place: Place, tamil: Boolean, onPick: (Place) -> Unit) {
    PickerRow(place.name(tamil), place, onPick)
}

// ---------------------------------------------------------------------
// SkyCanvas: pure Compose drawing of the observer-centric 3D dome.
// ---------------------------------------------------------------------

private data class SkyDrawItem(
    val planet: SkyProjectionEngine.SkyPlanet,
    val pos: Offset,
    val depth: Float,
    val radiusPx: Float
)

@Composable
private fun SkyCanvas(
    tamil: Boolean,
    snap: SkyProjectionEngine.SkySnapshot?,
    yaw: Float,
    pitch: Float,
    zoom: Float,
    selected: Graha?,
    screenPos: MutableMap<Graha, Offset>,
    onTapPlanet: (Graha) -> Unit,
    onTransform: (Float, Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val stars = remember {
        val rnd = Random(20261226)
        List(260) {
            StarRaDec(
                raDeg = rnd.nextDouble(0.0, 360.0),
                decDeg = Math.toDegrees(asin(rnd.nextDouble(-0.12, 1.0))),
                phase = rnd.nextFloat() * 6.283f,
                size = rnd.nextFloat()
            )
        }
    }
    val mwStars = remember {
        val rnd = Random(42)
        // Galactic plane: pole RA 192.86° Dec +27.13°, centre RA 266.40° Dec −28.94°.
        val pole = dirEq(192.8595, 27.1284)
        val centre = dirEq(266.405, -28.936)
        val cxv = pole.second * centre.third - pole.third * centre.second
        val cyv = pole.third * centre.first - pole.first * centre.third
        val czv = pole.first * centre.second - pole.second * centre.first
        val len = sqrt(cxv * cxv + cyv * cyv + czv * czv)
        val e2 = Triple(cxv / len, cyv / len, czv / len)
        List(170) { i ->
            val th = i / 170.0 * 2.0 * Math.PI + rnd.nextDouble(-0.03, 0.03)
            val off = rnd.nextDouble(-0.05, 0.05)
            var px = centre.first * cos(th) + e2.first * sin(th) + pole.first * off
            var py = centre.second * cos(th) + e2.second * sin(th) + pole.second * off
            var pz = centre.third * cos(th) + e2.third * sin(th) + pole.third * off
            val n = sqrt(px * px + py * py + pz * pz)
            px /= n; py /= n; pz /= n
            StarRaDec(
                raDeg = AstroMath.normalize360(Math.toDegrees(atan2(py, px))),
                decDeg = Math.toDegrees(asin(pz.coerceIn(-1.0, 1.0))),
                phase = 0f,
                size = rnd.nextFloat()
            )
        }
    }
    val labelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val shadowPaint = remember { Paint().apply { isAntiAlias = true } }

    Canvas(
        modifier
            .pointerInput(Unit) {
                detectTapGestures { off ->
                    var best: Graha? = null
                    var bestDist = Float.MAX_VALUE
                    for ((graha, pos) in screenPos) {
                        val d = (off - pos).getDistance()
                        if (d < bestDist) {
                            bestDist = d
                            best = graha
                        }
                    }
                    if (best != null && bestDist <= 34.dp.toPx()) onTapPlanet(best)
                }
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    onTransform(pan.x, pan.y, zoomChange)
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h * 0.52f
        val scale = minOf(w, h) * 0.36f * zoom
        val proj = SkyProjector(cx, cy, scale, yaw, pitch)

        val state = snap?.state ?: SkyProjectionEngine.SkyState.NIGHT
        val palette = when (state) {
            SkyProjectionEngine.SkyState.DAY -> listOf(
                Color(0xFF1B4F9C), Color(0xFF5FA8E8), Color(0xFFCDEBF7)
            )
            SkyProjectionEngine.SkyState.CIVIL_TWILIGHT -> listOf(
                Color(0xFF141B4D), Color(0xFF5B3A72), Color(0xFFE88A5A)
            )
            SkyProjectionEngine.SkyState.NAUTICAL_TWILIGHT -> listOf(
                Color(0xFF0A1230), Color(0xFF1D2A5C), Color(0xFF3E4A7A)
            )
            SkyProjectionEngine.SkyState.NIGHT -> listOf(
                Color(0xFF040814), Color(0xFF0B1633), Color(0xFF12224A)
            )
        }
        drawRect(Brush.verticalGradient(palette), size = size)

        val snapshot = snap
        if (snapshot == null) return@Canvas
        val jd = snapshot.jdUt
        val lat = snapshot.latitudeDeg
        val lon = snapshot.longitudeDeg
        val ayan = snapshot.ayanamsaDeg

        // Sun glow (day / twilight).
        val sunPlanet = snapshot.planets.firstOrNull { it.graha == Graha.SUN }
        if (sunPlanet != null && state != SkyProjectionEngine.SkyState.NIGHT) {
            val (sx, sy, _) = proj.project(sunPlanet.dome)
            val glowColor = when (state) {
                SkyProjectionEngine.SkyState.DAY -> Color(0xFFFFF3C4)
                else -> Color(0xFFFF9E57)
            }
            val gr = minOf(w, h) * 0.55f
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(glowColor.copy(alpha = 0.5f), Color.Transparent),
                    center = Offset(sx, sy), radius = gr
                ),
                radius = gr, center = Offset(sx, sy)
            )
        }

        // Stars + Milky Way (twilight / night), fixed in RA/Dec so they
        // drift correctly during time-lapse.
        if (state != SkyProjectionEngine.SkyState.DAY) {
            val factor = when (state) {
                SkyProjectionEngine.SkyState.CIVIL_TWILIGHT -> 0.35f
                SkyProjectionEngine.SkyState.NAUTICAL_TWILIGHT -> 0.65f
                else -> 1f
            }
            val tw = (jd * 3600.0 % 628.0).toFloat()
            for (m in mwStars) {
                val (alt, az) = SkyProjectionEngine.equatorialToHorizontal(
                    m.raDeg, m.decDeg, jd, lat, lon
                )
                if (alt < -2.0) continue
                val (x, y, _) = proj.project(SkyProjectionEngine.domeUnit(alt, az))
                if (x < -6f || x > w + 6f || y < -6f || y > h + 6f) continue
                drawCircle(
                    Color(0xFFB9CCF5).copy(alpha = 0.10f * factor),
                    radius = 2.6.dp.toPx(), center = Offset(x, y)
                )
            }
            for (s in stars) {
                val (alt, az) = SkyProjectionEngine.equatorialToHorizontal(
                    s.raDeg, s.decDeg, jd, lat, lon
                )
                if (alt < -2.0) continue
                val (x, y, _) = proj.project(SkyProjectionEngine.domeUnit(alt, az))
                if (x < -6f || x > w + 6f || y < -6f || y > h + 6f) continue
                val a = factor * (0.65f + 0.35f * sin(tw + s.phase)) * (0.45f + 0.55f * s.size)
                drawCircle(
                    Color(0xFFFFFFFF).copy(alpha = a.coerceIn(0f, 1f)),
                    radius = (0.8f + s.size * 1.3f).dp.toPx(), center = Offset(x, y)
                )
            }
        }

        // Ecliptic belt: 12 rasi arcs + nakshatra ticks + sign labels.
        val ringPts = ArrayList<Triple<Offset, Double, Double>>(73)
        for (k in 0..72) {
            val lamT = (k * 5.0) % 360.0
            val (alt, az) = SkyProjectionEngine.eclipticToHorizontal(lamT, 0.0, jd, lat, lon)
            val (x, y, _) = proj.project(SkyProjectionEngine.domeUnit(alt, az))
            ringPts.add(Triple(Offset(x, y), alt, lamT))
        }
        for (i in 0 until ringPts.size - 1) {
            val a = ringPts[i]
            val b = ringPts[i + 1]
            val midSid = AstroMath.normalize360(a.third + 2.5 - ayan)
            val signIdx = Nakshatra.signIndexOf(midSid)
            val baseAlpha = if (signIdx % 2 == 0) 0.55f else 0.36f
            val alpha = baseAlpha * if (a.second >= 0.0 && b.second >= 0.0) 1f else 0.3f
            drawLine(
                GOLD.copy(alpha = alpha), a.first, b.first,
                strokeWidth = 1.4.dp.toPx()
            )
        }
        for (starIdx in 0 until 27) {
            val lamT = Nakshatra.starStartDeg(starIdx) + ayan
            val (alt0, az0) = SkyProjectionEngine.eclipticToHorizontal(lamT, 0.0, jd, lat, lon)
            val (alt1, az1) = SkyProjectionEngine.eclipticToHorizontal(lamT, 3.5, jd, lat, lon)
            val (x0, y0, _) = proj.project(SkyProjectionEngine.domeUnit(alt0, az0))
            val (x1, y1, _) = proj.project(SkyProjectionEngine.domeUnit(alt1, az1))
            drawLine(
                Color(0xFFFFFFFF).copy(alpha = 0.5f), Offset(x0, y0), Offset(x1, y1),
                strokeWidth = 1.2.dp.toPx()
            )
        }
        labelPaint.textSize = 9.5.sp.toPx()
        labelPaint.color = GOLD.copy(alpha = 0.85f).toArgb()
        val signShorts = if (tamil) SIGN_SHORT_TA else SIGN_SHORT_EN
        for (signIdx in 0 until 12) {
            val lamT = signIdx * 30.0 + 15.0 + ayan
            val (alt, az) = SkyProjectionEngine.eclipticToHorizontal(lamT, 6.0, jd, lat, lon)
            val (x, y, depth) = proj.project(SkyProjectionEngine.domeUnit(alt, az))
            if (depth > 2.2f || x < 0f || x > w || y < 0f || y > h) continue
            drawContext.canvas.nativeCanvas.drawText(signShorts[signIdx], x, y, labelPaint)
        }

        // Horizon ground disc + rim + degree ticks + compass points.
        val discPts = (0 until 60).map { k ->
            val (x, y, _) = proj.project(SkyProjectionEngine.domeUnit(0.0, k * 6.0))
            Offset(x, y)
        }
        val discPath = androidx.compose.ui.graphics.Path().apply {
            moveTo(discPts[0].x, discPts[0].y)
            for (i in 1 until discPts.size) lineTo(discPts[i].x, discPts[i].y)
            close()
        }
        val discFill = when (state) {
            SkyProjectionEngine.SkyState.DAY -> Color(0xFF2E5A8C).copy(alpha = 0.38f)
            SkyProjectionEngine.SkyState.CIVIL_TWILIGHT -> Color(0xFF3A2B52).copy(alpha = 0.42f)
            SkyProjectionEngine.SkyState.NAUTICAL_TWILIGHT -> Color(0xFF16264E).copy(alpha = 0.5f)
            SkyProjectionEngine.SkyState.NIGHT -> Color(0xFF0B1633).copy(alpha = 0.55f)
        }
        drawPath(discPath, discFill)
        drawPath(discPath, SSKY.copy(alpha = 0.55f), style = Stroke(1.5.dp.toPx()))
        for (k in 0 until 24) {
            val az = k * 15.0
            val (x0, y0, _) = proj.project(SkyProjectionEngine.domeUnit(0.0, az))
            val inner = SkyProjectionEngine.domeUnit(0.0, az)
            val (x1, y1, _) = proj.project(
                SkyProjectionEngine.Vec3(inner.x * 1.05, inner.y * 1.05, inner.z * 1.05)
            )
            drawLine(
                SSKY.copy(alpha = 0.6f), Offset(x0, y0), Offset(x1, y1),
                strokeWidth = 1.2.dp.toPx()
            )
        }
        labelPaint.textSize = 12.sp.toPx()
        labelPaint.color = Color(0xFFF4F7FF).copy(alpha = 0.9f).toArgb()
        for ((az, en, ta) in listOf(
            Triple(0.0, "N", "வ"), Triple(90.0, "E", "கி"),
            Triple(180.0, "S", "தெ"), Triple(270.0, "W", "மே")
        )) {
            val d = SkyProjectionEngine.domeUnit(0.0, az)
            val (x, y, _) = proj.project(SkyProjectionEngine.Vec3(d.x * 1.12, d.y * 1.12, d.z * 1.12))
            if (x < 0f || x > w || y < 0f || y > h) continue
            drawContext.canvas.nativeCanvas.drawText("$en · $ta", x, y, labelPaint)
        }

        // Standing observer at the exact centre (0,0,0).
        val (ox, oy, _) = proj.project(SkyProjectionEngine.Vec3(0.0, 0.0, 0.0))
        drawOval(
            Color.Black.copy(alpha = 0.35f),
            topLeft = Offset(ox - 17.dp.toPx(), oy - 2.dp.toPx()),
            size = Size(34.dp.toPx(), 7.dp.toPx())
        )
        val silhouette = Color(0xFF05080F)
        val rim = SSKY.copy(alpha = 0.55f)
        fun limb(a: Offset, b: Offset) {
            drawLine(rim, a, b, strokeWidth = 4.2.dp.toPx())
            drawLine(silhouette, a, b, strokeWidth = 2.6.dp.toPx())
        }
        val hip = Offset(ox, oy - 15.dp.toPx())
        limb(hip, Offset(ox - 4.5.dp.toPx(), oy))
        limb(hip, Offset(ox + 4.5.dp.toPx(), oy))
        limb(Offset(ox, oy - 25.dp.toPx()), hip)
        limb(Offset(ox, oy - 23.dp.toPx()), Offset(ox - 9.5.dp.toPx(), oy - 18.dp.toPx()))
        limb(Offset(ox, oy - 23.dp.toPx()), Offset(ox + 9.5.dp.toPx(), oy - 18.dp.toPx()))
        val headC = Offset(ox, oy - 30.dp.toPx())
        drawCircle(rim, radius = 5.6.dp.toPx(), center = headC)
        drawCircle(silhouette, radius = 4.6.dp.toPx(), center = headC)

        // Project all 9 grahas; store screen positions for tap hit-testing.
        val items = snapshot.planets.map { p ->
            val (x, y, depth) = proj.project(p.dome)
            SkyDrawItem(p, Offset(x, y), depth, grahaOrbDp(p.graha).dp.toPx())
        }
        screenPos.clear()
        items.forEach { screenPos[it.planet.graha] = it.pos }

        // Dashed drop-lines for below-horizon grahas.
        val dash = PathEffect.dashPathEffect(floatArrayOf(7f, 6f))
        for (it in items) {
            if (!it.planet.aboveHorizon) {
                val (hx, hy, _) = proj.project(
                    SkyProjectionEngine.domeUnit(0.0, it.planet.azimuthDeg)
                )
                drawLine(
                    SSKY.copy(alpha = 0.55f), it.pos, Offset(hx, hy),
                    strokeWidth = 1.2.dp.toPx(), pathEffect = dash
                )
            }
        }

        // Depth-sorted orbs (far → near).
        val twT = (jd * 86400.0 % 628.0).toFloat()
        for (it in items.sortedBy { item -> item.depth }) {
            val p = it.planet
            val pos = it.pos
            val r = it.radiusPx
            val col = grahaColor(p.graha)
            val alpha = if (p.aboveHorizon) 1f else 0.45f
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(col.copy(alpha = 0.4f * alpha), Color.Transparent),
                    center = pos, radius = r * 3f
                ),
                radius = r * 3f, center = pos
            )
            if (p.graha == Graha.SUN && state != SkyProjectionEngine.SkyState.NIGHT) {
                for (k in 0 until 8) {
                    val ang = twT * 0.12f + k * (Math.PI / 4.0).toFloat()
                    val r1 = r * 1.35f
                    val r2 = r * 2.05f
                    drawLine(
                        col.copy(alpha = 0.8f * alpha),
                        Offset(pos.x + cos(ang) * r1, pos.y + sin(ang) * r1),
                        Offset(pos.x + cos(ang) * r2, pos.y + sin(ang) * r2),
                        strokeWidth = 1.6.dp.toPx()
                    )
                }
            }
            drawCircle(col.copy(alpha = alpha), radius = r, center = pos)
            if (p.graha == Graha.MOON) {
                val illum = SkyProjectionEngine.moonIllumination(snapshot.moonPhaseDeg).toFloat()
                if (illum < 0.985f) {
                    val shadowDx = r * (1f - 2f * illum)
                    shadowPaint.color = Color(0xFF33415E).copy(alpha = 0.85f * alpha).toArgb()
                    val clip = AndroidPath().apply {
                        addCircle(pos.x, pos.y, r, AndroidPath.Direction.CW)
                    }
                    val nc = drawContext.canvas.nativeCanvas
                    nc.save()
                    nc.clipPath(clip)
                    nc.drawCircle(pos.x + shadowDx, pos.y, r, shadowPaint)
                    nc.restore()
                }
            }
            if (p.graha == selected) {
                drawCircle(
                    GOLD, radius = r + 5.dp.toPx(), center = pos,
                    style = Stroke(2.dp.toPx())
                )
                drawCircle(
                    GOLD.copy(alpha = 0.5f), radius = r + 9.dp.toPx(), center = pos,
                    style = Stroke(1.2.dp.toPx())
                )
            }
        }

        // Planet labels with simple clutter avoidance.
        labelPaint.textSize = 11.sp.toPx()
        val placed = mutableListOf<Offset>()
        for (it in items.sortedByDescending { item -> item.planet.altitudeDeg }) {
            val p = it.planet
            if (it.pos.x < -20f || it.pos.x > w + 20f || it.pos.y < -20f || it.pos.y > h + 20f) continue
            val starIdx = Nakshatra.starIndexOf(p.siderealLonDeg)
            val text = p.graha.short(tamil) + " " +
                AstroMath.formatShortInSign(p.siderealLonDeg) + " • " +
                Names.star(starIdx, tamil) + "-" + Nakshatra.padaOf(p.siderealLonDeg) +
                if (p.retrograde) " R" else ""
            val tw2 = labelPaint.measureText(text)
            val lx = it.pos.x.coerceIn(
                tw2 / 2f + 2f, (w - tw2 / 2f).coerceAtLeast(tw2 / 2f + 2f)
            )
            val ly = it.pos.y - it.radiusPx - 7.dp.toPx()
            val crowded = placed.any { off ->
                abs(off.x - lx) < 66.dp.toPx() && abs(off.y - ly) < 15.dp.toPx()
            }
            if (crowded && p.graha != selected && p.graha != Graha.SUN && p.graha != Graha.MOON) {
                continue
            }
            labelPaint.color = Color(0xFF040814).copy(alpha = 0.7f).toArgb()
            drawContext.canvas.nativeCanvas.drawText(text, lx, ly + 1.5f, labelPaint)
            val fgAlpha = if (p.aboveHorizon) 0.92f else 0.55f
            labelPaint.color = Color(0xFFF4F7FF).copy(alpha = fgAlpha).toArgb()
            drawContext.canvas.nativeCanvas.drawText(text, lx, ly, labelPaint)
            placed.add(Offset(lx, ly))
        }

        // Glowing lagna marker on the eastern horizon.
        val ascDome = SkyProjectionEngine.domeUnit(
            snapshot.ascendantAltitudeDeg, snapshot.ascendantAzimuthDeg
        )
        val (ax, ay, _) = proj.project(ascDome)
        if (ax in -10f..(w + 10f) && ay in -10f..(h + 10f)) {
            val sr = 9.dp.toPx()
            val starPath = androidx.compose.ui.graphics.Path().apply {
                for (k in 0 until 8) {
                    val ang = k * (Math.PI / 4.0) - Math.PI / 2.0
                    val rr = if (k % 2 == 0) sr else sr * 0.38f
                    val px = ax + (cos(ang) * rr).toFloat()
                    val py = ay + (sin(ang) * rr).toFloat()
                    if (k == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            drawPath(starPath, GOLD)
            val ascText = "★ " + if (tamil) "லக்னம்" else "Lagna"
            labelPaint.color = Color(0xFF040814).copy(alpha = 0.7f).toArgb()
            drawContext.canvas.nativeCanvas.drawText(
                ascText, ax, ay - 13.dp.toPx() + 1.5f, labelPaint
            )
            labelPaint.color = GOLD.copy(alpha = 0.95f).toArgb()
            drawContext.canvas.nativeCanvas.drawText(ascText, ax, ay - 13.dp.toPx(), labelPaint)
        }
    }
}

