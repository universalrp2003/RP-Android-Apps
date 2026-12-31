package com.universalrp.rpastrology.ui

import android.content.Context
import android.graphics.Paint
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.WindowManager
import android.widget.Toast
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalrp.rpastrology.R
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
import com.universalrp.rpastrology.kp.SlashClock
import com.universalrp.rpastrology.kp.SlashDate
import com.universalrp.rpastrology.kp.SubLordTable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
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

/** Camera basis: screen-right, screen-up and forward in dome coordinates. */
private typealias SkyBasis = Triple<
    SkyProjectionEngine.Vec3,
    SkyProjectionEngine.Vec3,
    SkyProjectionEngine.Vec3
    >

// Internal (not private) since 0.8.18: the shared field/row readability
// helpers in DarkSurfaceColors.kt use the same three tokens, so the sheet has
// exactly one palette instead of drifting copies.
internal val CARD_BG = Color(0xFF0B1633)
internal val GOLD = Color(0xFFF5C542)
internal val SSKY = Color(0xFF8FD8FF)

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

/**
 * The four camera presets behind the single mini-bar pill (owner 0.8.17):
 * one tap cycles Dome → Horizon → Top → Orbit instead of four pill rows that
 * used to eat a third of the sky. Labels are short enough to never ellipsize
 * in either language.
 */
private enum class SkyCameraMode(val labelEn: String, val labelTa: String) {
    DOME("Dome", "குவிமாடம்"),
    HORIZON("Horizon", "அடிவானம்"),
    TOP("Top", "மேல்"),
    ORBIT("Orbit", "சுழற்சி");

    fun label(tamil: Boolean): String = if (tamil) labelTa else labelEn

    fun next(): SkyCameraMode = entries[(ordinal + 1) % entries.size]
}

/** Perspective projector: dome unit vector → screen (x, y, depth toward viewer). */
/** Last place chosen in the sky picker, persisted so the sky always
 *  opens where the user last looked (owner 0.7.1: frequent/last-used
 *  place as the default instead of always Trichy). */
private fun loadLastSkyPlace(context: Context): Place? = runCatching {
    val raw = context.getSharedPreferences("rp_prefs", Context.MODE_PRIVATE)
        .getString("sky_place_v1", null) ?: return@runCatching null
    val parts = raw.split("|")
    if (parts.size < 5) null
    else Place(parts[0], parts[1], parts[2].toDouble(), parts[3].toDouble(), parts[4])
}.getOrNull()

private fun saveLastSkyPlace(context: Context, place: Place) {
    runCatching {
        context.getSharedPreferences("rp_prefs", Context.MODE_PRIVATE).edit()
            .putString(
                "sky_place_v1",
                listOf(place.nameEn, place.nameTa, place.lat.toString(), place.lon.toString(), place.zoneId)
                    .joinToString("|")
            )
            .apply()
    }
}

/**
 * Perspective projector onto a camera basis (right, up, forward) in
 * dome coordinates. Manual mode derives the basis from yaw/pitch;
 * compass mode uses the device axes directly, so azimuth runs
 * clockwise N->E->S->W in every pose (owner 0.7.7).
 */
private class SkyProjector(
    private val cx: Float,
    private val cy: Float,
    private val scale: Float,
    basis: Triple<SkyProjectionEngine.Vec3, SkyProjectionEngine.Vec3, SkyProjectionEngine.Vec3>
) {
    private val rx = basis.first.x.toFloat()
    private val ry = basis.first.y.toFloat()
    private val rz = basis.first.z.toFloat()
    private val ux = basis.second.x.toFloat()
    private val uy = basis.second.y.toFloat()
    private val uz = basis.second.z.toFloat()
    private val fx = basis.third.x.toFloat()
    private val fy = basis.third.y.toFloat()
    private val fz = basis.third.z.toFloat()

    fun project(v: SkyProjectionEngine.Vec3): Triple<Float, Float, Float> {
        val x = v.x.toFloat()
        val y = v.y.toFloat()
        val z = v.z.toFloat()
        val sx = x * rx + y * ry + z * rz
        val sy = x * ux + y * uy + z * uz
        val sz = x * fx + y * fy + z * fz
        val camDist = 3.4f
        val persp = camDist / (camDist - sz).coerceAtLeast(0.45f)
        return Triple(cx + sx * persp * scale, cy - sy * persp * scale, sz)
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
    dark: Boolean,
    onToggleDark: () -> Unit,
    onSetTamil: (Boolean) -> Unit,
    onOpenHoroscope: () -> Unit,
    onOpenPanchangam: () -> Unit,
    onOpenPorutham: () -> Unit,
    onOpenProfiles: () -> Unit
) {
    val context = LocalContext.current
    var place by remember {
        var initialPlace = loadLastSkyPlace(context)
        if (initialPlace == null &&
            context.getSharedPreferences("rp_prefs", Context.MODE_PRIVATE)
                .contains("frequent_places")) {
            initialPlace = AppPrefs.frequentPlaces(context).firstOrNull()
        }
        mutableStateOf(
            initialPlace
                ?: PlaceAtlas.byNameEn("Tiruchirappalli")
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
    // Detail card stays hidden until a planet orb is tapped (full-sky view).
    var selected by remember { mutableStateOf<Graha?>(null) }
    // ONE Compose sheet for Date + Time + Place (owner 0.8.17): the legacy
    // platform DatePickerDialog/TimePickerDialog pair crashed with
    // WindowManager$BadTokenException when LocalContext was a ContextWrapper
    // without an Activity window token, so no platform dialog is used here.
    var sheetOpen by remember { mutableStateOf(false) }
    // Bumped on every quick-chip action so the sheet's fields re-seed from
    // the instant the sky is actually showing.
    var sheetSeed by remember { mutableIntStateOf(0) }
    // Active camera preset behind the single cycling mini-bar pill.
    var cameraMode by remember { mutableStateOf(SkyCameraMode.HORIZON) }
    // Measured heights of the slim header and the bottom dock/floating bars:
    // the dome is centred in the band they leave free, never in the raw
    // screen height (owner 0.8.17).
    var headerHeightPx by remember { mutableIntStateOf(0) }
    var footerHeightPx by remember { mutableIntStateOf(0) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var profiles by remember { mutableStateOf<List<ChartProfile>>(emptyList()) }
    LaunchedEffect(Unit) {
        profiles = withContext(Dispatchers.IO) {
            runCatching { ProfileStore(context).load() }.getOrDefault(emptyList())
        }
    }
    var yaw by remember { mutableFloatStateOf(0f) }
    // Slightly negative: puts the North rim label above centre in the
    // first (Horizon/Orbit) view instead of below it (owner 0.7.1).
    var pitch by remember { mutableFloatStateOf(-0.05f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var autoOrbit by remember { mutableStateOf(false) }
    // Procedural cloud layer (owner 0.8.16): generated once, drifted by the
    // same instant the ephemeris uses, toggled with one tap.
    var cloudsOn by remember { mutableStateOf(true) }
    val cloudField = remember { SkyProjectionEngine.SkyCloudField.generate() }
    // Compass mode (owner 0.8.16): the rotation-vector sensor (UI rate)
    // drives a full 3D camera basis — screen right/up/forward resolved in
    // East-North-Up world coordinates via getRotationMatrixFromVector +
    // remapCoordinateSystem (display rotation) — then low-passed and
    // re-orthonormalised by SkyProjectionEngine.BasisSmoother. No Euler
    // yaw/pitch is filtered anywhere, so the zenith, the nadir, a full
    // 360° turn and any roll stay smooth: no gimbal lock, no 180° flip,
    // no jitter. Dragging pauses the sensor; the 🧭 chip resumes it.
    var compassOn by remember { mutableStateOf(true) }
    var sensorBasis by remember { mutableStateOf<SkyBasis?>(null) }
    var displayedHeadingDeg by remember { mutableIntStateOf(-1) }
    DisposableEffect(compassOn) {
        if (!compassOn) {
            onDispose { }
        } else {
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val rotSensor = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            val mag = sm?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
            val smoother = SkyProjectionEngine.BasisSmoother(0.28)
            val accelV = FloatArray(3)
            val magV = FloatArray(3)
            var hasAccel = false
            var hasMag = false
            fun norm3(x: Double, y: Double, z: Double): SkyProjectionEngine.Vec3? {
                val l = sqrt(x * x + y * y + z * z)
                if (l < 1e-6) return null
                return SkyProjectionEngine.Vec3(x / l, y / l, z / l)
            }
            fun upNorthFromSensors(): Pair<SkyProjectionEngine.Vec3, SkyProjectionEngine.Vec3>? {
                val aLen = sqrt(accelV[0] * accelV[0] + accelV[1] * accelV[1] + accelV[2] * accelV[2])
                if (aLen < 0.1f) return null
                val upD = SkyProjectionEngine.Vec3(
                    (accelV[0] / aLen).toDouble(),
                    (accelV[1] / aLen).toDouble(),
                    (accelV[2] / aLen).toDouble()
                )
                val dotMU = magV[0] * upD.x.toFloat() + magV[1] * upD.y.toFloat() +
                    magV[2] * upD.z.toFloat()
                val northD = norm3(
                    (magV[0] - dotMU * upD.x.toFloat()).toDouble(),
                    (magV[1] - dotMU * upD.y.toFloat()).toDouble(),
                    (magV[2] - dotMU * upD.z.toFloat()).toDouble()
                ) ?: return null
                return upD to northD
            }
            @Suppress("DEPRECATION")
            fun displayRotation(): Int {
                val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                return wm?.defaultDisplay?.rotation ?: Surface.ROTATION_0
            }
            fun publish(basis: SkyBasis) {
                sensorBasis = basis
                // HUD heading: forward while looking near the horizon, the
                // screen-up axis when pointing (nearly) at the zenith.
                val f = basis.third
                val headingVec = if (abs(f.y) < 0.97) f else basis.second
                val deg = ((Math.toDegrees(atan2(headingVec.x, headingVec.z))) % 360.0 + 360.0) % 360.0
                if (displayedHeadingDeg < 0 ||
                    abs(
                        SkyProjectionEngine.shortestDeltaDeg(
                            deg, displayedHeadingDeg.toDouble()
                        )
                    ) >= 1.5
                ) {
                    displayedHeadingDeg = ((Math.round(deg).toInt() % 360) + 360) % 360
                }
            }
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                        if (event.values.size < 3) return
                        val r = FloatArray(9)
                        SensorManager.getRotationMatrixFromVector(r, event.values)
                        // Remap to the current display orientation so the
                        // screen's right/up axes (not the raw device axes)
                        // define the camera frame in landscape too.
                        val remapped = FloatArray(9)
                        when (displayRotation()) {
                            Surface.ROTATION_90 -> SensorManager.remapCoordinateSystem(
                                r, SensorManager.AXIS_Y, SensorManager.AXIS_MINUS_X, remapped
                            )
                            Surface.ROTATION_180 -> SensorManager.remapCoordinateSystem(
                                r, SensorManager.AXIS_MINUS_X, SensorManager.AXIS_MINUS_Y, remapped
                            )
                            Surface.ROTATION_270 -> SensorManager.remapCoordinateSystem(
                                r, SensorManager.AXIS_MINUS_Y, SensorManager.AXIS_X, remapped
                            )
                            else -> System.arraycopy(r, 0, remapped, 0, 9)
                        }
                        // Android world axes are X = East, Y = North, Z = Up;
                        // this app's dome axes are x = East, y = Zenith,
                        // z = North. Columns of the rotation matrix are the
                        // world directions of the remapped axes.
                        val screenRight = SkyProjectionEngine.Vec3(
                            remapped[0].toDouble(), remapped[6].toDouble(), remapped[3].toDouble()
                        )
                        val screenUp = SkyProjectionEngine.Vec3(
                            remapped[1].toDouble(), remapped[7].toDouble(), remapped[4].toDouble()
                        )
                        val outOfScreen = SkyProjectionEngine.Vec3(
                            remapped[2].toDouble(), remapped[8].toDouble(), remapped[5].toDouble()
                        )
                        publish(
                            smoother.updateFromDeviceAxes(screenRight, screenUp, outOfScreen)
                        )
                        return
                    }
                    // Fallback for devices without a rotation vector:
                    // device-frame up + magnetic north from accelerometer +
                    // magnetometer, resolved into the same 3D basis.
                    val pair: Pair<SkyProjectionEngine.Vec3, SkyProjectionEngine.Vec3>? =
                        when (event.sensor.type) {
                            Sensor.TYPE_ACCELEROMETER -> {
                                System.arraycopy(event.values, 0, accelV, 0, 3); hasAccel = true
                                if (hasMag) upNorthFromSensors() else null
                            }
                            Sensor.TYPE_MAGNETIC_FIELD -> {
                                System.arraycopy(event.values, 0, magV, 0, 3); hasMag = true
                                if (hasAccel) upNorthFromSensors() else null
                            }
                            else -> null
                        }
                    val (upD, northD) = pair ?: return
                    val raw = SkyProjectionEngine.basisFromDeviceVectors(upD, northD)
                    publish(smoother.update(raw.first, raw.second, raw.third))
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
            var registered = false
            if (rotSensor != null) {
                registered = sm?.registerListener(listener, rotSensor, SensorManager.SENSOR_DELAY_UI) == true
            } else if (accel != null && mag != null) {
                val a = sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
                val m = sm.registerListener(listener, mag, SensorManager.SENSOR_DELAY_UI)
                registered = a || m
            }
            if (!registered) {
                Toast.makeText(
                    context,
                    if (tamil) "இந்த சாதனத்தில் திசை சென்சார் இல்லை" else "No compass sensor on this device",
                    Toast.LENGTH_LONG
                ).show()
                compassOn = false
            }
            onDispose { if (registered) sm?.unregisterListener(listener) }
        }
    }
    // Effective camera basis: the live sensor basis in compass mode,
    // otherwise the touch yaw/pitch preset camera.
    val liveBasis = sensorBasis
    val camBasis: SkyBasis = if (compassOn && liveBasis != null) liveBasis
    else SkyProjectionEngine.yawPitchBasis(yaw.toDouble(), pitch.toDouble())

    /** Hands the current sensor pose to the touch camera with no jump. */
    fun syncFromSensor() {
        val b = sensorBasis ?: return
        val f = b.third
        pitch = Math.asin(f.y.coerceIn(-1.0, 1.0)).toFloat().coerceIn(-1.45f, 1.45f)
        yaw = atan2(-f.x, f.z).toFloat()
    }

    // ---- Date / time / place actions (owner 0.8.16) -------------------

    /** Freezes the sky on [instant] and repaints at once. */
    fun applyInstant(instant: Instant) {
        virtualEpochSec = instant.epochSecond.toDouble()
        // Paint the header pill and the sheet from the new instant at once,
        // never from the previous 250 ms tick (owner 0.8.17).
        displayInstant = instant
        playing = false
        refreshTick += 1
    }

    /** ±1h / ±1d scrub: starts from the live clock when still on Now. */
    fun scrubBy(seconds: Double) {
        val base = virtualEpochSec ?: Instant.now().epochSecond.toDouble()
        val target = (base + seconds).toLong().coerceAtLeast(0L)
        applyInstant(Instant.ofEpochSecond(target))
    }

    /**
     * Any past/future date + time, from the sheet's own dd/MM/yyyy and
     * hh:mm:ss fields. Both values arrive already validated by
     * [SlashDate]/[SlashClock], so a half-typed entry can never reach the
     * ephemeris or throw.
     */
    fun applyLocalDateTime(date: LocalDate, time: LocalTime) {
        applyInstant(LocalDateTime.of(date, time).atZone(zone).toInstant())
    }

    /** Applies one camera preset and hands the camera back to touch. */
    fun applyCameraMode(mode: SkyCameraMode) {
        cameraMode = mode
        compassOn = false
        zoom = 1f
        when (mode) {
            SkyCameraMode.DOME -> {
                pitch = -0.85f
                autoOrbit = false
            }
            SkyCameraMode.HORIZON -> {
                yaw = 0f
                pitch = -0.05f
                autoOrbit = false
            }
            SkyCameraMode.TOP -> {
                pitch = -1.35f
                zoom = 0.9f
                autoOrbit = false
            }
            SkyCameraMode.ORBIT -> autoOrbit = true
        }
    }

    /** Birth Chart chip: jumps to the saved profile's own birth moment. */
    fun applyBirthChart(profile: ChartProfile) {
        val pz = runCatching { ZoneId.of(profile.zoneId) }.getOrDefault(zone)
        val date = runCatching { LocalDate.parse(profile.dateIso) }.getOrNull() ?: return
        val time = runCatching { LocalTime.parse(profile.timeHms) }.getOrNull() ?: LocalTime.NOON
        val label = profile.placeLabel.ifBlank { profile.name }
        place = Place(label, label, profile.lat, profile.lon, pz.id)
        applyInstant(LocalDateTime.of(date, time).atZone(pz).toInstant())
    }

    val screenPos = remember { mutableMapOf<Graha, Offset>() }

    /** One ephemeris frame for [display] at the current place. */
    suspend fun computeSnapshot(display: Instant): SkyProjectionEngine.SkySnapshot? {
        val jd = AstroMath.juldayUt(LocalDateTime.ofInstant(display, zone), zone)
        return withContext(Dispatchers.IO) {
            runCatching {
                SkyLiveProvider.snapshot(
                    context.applicationContext, jd, place.lat, place.lon
                )
            }.getOrNull()
        }
    }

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
            computeSnapshot(display)?.let { snapshot = it }
            val elapsed = System.currentTimeMillis() - tickStart
            delay((250L - elapsed).coerceAtLeast(16L))
        }
    }

    // A date/time/location change repaints immediately — never waits for
    // the 250 ms tick (owner 0.8.16).
    LaunchedEffect(refreshTick, place) {
        if (refreshTick > 0) {
            val display = virtualEpochSec?.let { Instant.ofEpochSecond(it.toLong()) }
                ?: Instant.now()
            displayInstant = display
            computeSnapshot(display)?.let { snapshot = it }
        }
    }

    val snap = snapshot
    val isLive = virtualEpochSec == null
    // Zone-correct local reading of the instant the sky shows (the sheet and
    // the header pill both print it as dd/MM/yyyy + hh:mm:ss AM/PM).
    val shownZoned = displayInstant.atZone(zone)
    val shownDate = shownZoned.toLocalDate()
    val shownTime = shownZoned.toLocalTime()

    BackHandler(enabled = selected != null) { selected = null }

    val lagnaStrip = if (snap != null) {
        val ascDeg = snap.ascendantSiderealDeg
        "★ " + (if (tamil) "லக்னம்: " else "Lagna: ") +
            Names.sign(Nakshatra.signIndexOf(ascDeg), tamil) + " " +
            AstroMath.formatShortInSign(ascDeg) + " • " +
            Names.star(Nakshatra.starIndexOf(ascDeg), tamil) + "-" + Nakshatra.padaOf(ascDeg)
    } else ""

    Box(Modifier.fillMaxSize().background(Color(0xFF040814))) {
        // Base layer: the canvas owns the whole screen. The dome is centred in
        // the band the measured header and bottom bars leave free, so nothing
        // near the zenith hides behind the header (owner 0.8.17).
        SkyCanvas(
            tamil = tamil,
            snap = snap,
            basis = camBasis,
            zoom = zoom,
            selected = selected,
            cloudsOn = cloudsOn,
            cloudField = cloudField,
            screenPos = screenPos,
            topInsetPx = headerHeightPx.toFloat(),
            bottomInsetPx = footerHeightPx.toFloat(),
            onTapPlanet = { selected = it },
            onTapEmpty = { selected = null },
            onTransform = { panX, panY, zoomChange ->
                // Any drag pauses the sensor and continues from the exact
                // sensor pose (no jump); the compass pill is the one-tap
                // "Live Compass" resume (owner 0.8.16).
                if (compassOn) {
                    syncFromSensor()
                    compassOn = false
                }
                yaw += panX * 0.005f
                pitch = (pitch + panY * 0.005f).coerceIn(-1.45f, 1.45f)
                zoom = (zoom * zoomChange).coerceIn(0.6f, 2.6f)
            },
            modifier = Modifier.fillMaxSize().clipToBounds()
        )

        // Live device heading for the compass toggle.
        val headingVec = if (Math.abs(camBasis.third.y) < 0.9) camBasis.third else camBasis.second
        val headingDeg = ((Math.toDegrees(atan2(headingVec.x, headingVec.z))) % 360.0 + 360.0) % 360.0
        val compassLabel = if (compassOn) {
            "🧭 " + (if (displayedHeadingDeg >= 0) displayedHeadingDeg else headingDeg.toInt()) + "°"
        } else if (tamil) "🧭 நேரலை" else "🧭 Live"

        // ---- Slim glass top header: two compact lines (owner 0.8.17) ----
        // Row 1: title + the four icon toggles. Row 2: ONE pill carrying the
        // date, the time and the place; a tap opens the single Compose
        // Date/Time/Place sheet. Place and coordinates never repeat below.
        Column(
            Modifier.align(Alignment.TopCenter).fillMaxWidth()
                .onSizeChanged { headerHeightPx = it.height }
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(CARD_BG.copy(alpha = 0.72f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.app_name),
                    color = Color(0xFFF4F7FF), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                SkyIconToggle(compassLabel, compassOn) {
                    if (compassOn) {
                        syncFromSensor()
                        compassOn = false
                    } else {
                        compassOn = true
                        autoOrbit = false
                    }
                }
                SkyIconToggle("☁", cloudsOn) { cloudsOn = !cloudsOn }
                SkyIconToggle(if (dark) "☀" else "☾", false) { onToggleDark() }
                // Single compact language toggle: EN in Tamil mode, த in
                // English (same as the main top bar, owner 0.8.5).
                SkyIconToggle(if (tamil) "EN" else "த", true) { onSetTamil(!tamil) }
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                    .background(Color(0xFF16223F).copy(alpha = 0.92f))
                    .clickable {
                        sheetSeed += 1
                        sheetOpen = true
                    }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "🕒 " + SlashClock.stampText(shownDate, shownTime),
                    Modifier.weight(1f),
                    color = if (isLive) SSKY else GOLD,
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    " • 📍 " + place.name(tamil) + " ▾",
                    color = GOLD, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }

        // ---- Floating bottom HUD (owner 0.8.17): detail card on tap, the
        // one-line Lagna pill, ONE 3-pill mini-bar, and the 4-button dock.
        // Nothing here duplicates a control that already exists above.
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .onSizeChanged { footerHeightPx = it.height }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val selGraha = selected
            val selPlanet = if (selGraha != null) {
                snap?.planets?.firstOrNull { it.graha == selGraha }
            } else null
            if (selGraha != null && selPlanet != null) {
                PlanetInspector(
                    tamil = tamil, planet = selPlanet,
                    phaseDeg = snap?.moonPhaseDeg ?: 0.0,
                    onClose = { selected = null }
                )
            }
            if (lagnaStrip.isNotBlank()) {
                // Subtle translucent floating pill just above the controls:
                // sign, exact degree and nakshatra-pada on one line.
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.clip(RoundedCornerShape(50))
                            .background(CARD_BG.copy(alpha = 0.62f))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            lagnaStrip, color = Color(0xFFEAF2FF), fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            // ONE mini-bar, three short pills, never truncated.
            SkyMiniBar(
                tamil = tamil,
                cameraLabel = cameraMode.label(tamil),
                cameraActive = !compassOn,
                playing = playing,
                isLive = isLive,
                onCycleCamera = { applyCameraMode(cameraMode.next()) },
                onTogglePlay = {
                    if (virtualEpochSec == null) {
                        virtualEpochSec = Instant.now().epochSecond.toDouble()
                        refreshTick += 1
                    }
                    playing = !playing
                },
                onNow = {
                    virtualEpochSec = null
                    playing = false
                    displayInstant = Instant.now()
                    refreshTick += 1
                }
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DockButton("☉", if (tamil) "ஜாதகம்" else "Horoscope", Modifier.weight(1f)) {
                    onOpenHoroscope()
                }
                DockButton("☾", if (tamil) "பஞ்சாங்கம்" else "Panchangam", Modifier.weight(1f)) {
                    onOpenPanchangam()
                }
                DockButton("♡", if (tamil) "பொருத்தம்" else "Porutham", Modifier.weight(1f)) {
                    onOpenPorutham()
                }
                DockButton("★", if (tamil) "சேமிப்பு" else "Saved", Modifier.weight(1f)) {
                    onOpenProfiles()
                }
            }
        }
    }

    if (sheetOpen) {
        SkyDateTimePlaceSheet(
            tamil = tamil,
            seed = sheetSeed,
            initialDate = shownDate,
            initialTime = shownTime,
            currentPlace = place,
            profiles = profiles,
            isLive = isLive,
            speedHoursPerSec = speedHoursPerSec,
            onDismiss = { sheetOpen = false },
            onApply = { date, time, picked ->
                applyLocalDateTime(date, time)
                if (picked != null) {
                    place = picked
                    snapshot = null
                    AppPrefs.recordFrequent(context, picked)
                    saveLastSkyPlace(context, picked)
                }
                sheetOpen = false
            },
            onNow = {
                virtualEpochSec = null
                playing = false
                displayInstant = Instant.now()
                refreshTick += 1
                sheetSeed += 1
            },
            onBirthChart = { profile ->
                applyBirthChart(profile)
                sheetSeed += 1
            },
            onScrub = { seconds ->
                scrubBy(seconds)
                sheetSeed += 1
            },
            onSpeed = { hoursPerSecond -> speedHoursPerSec = hoursPerSecond }
        )
    }
}

/**
 * The ONE Date / Time / Place sheet (owner 0.8.17).
 *
 * Replaces the legacy platform DatePickerDialog and TimePickerDialog, which
 * threw `WindowManager$BadTokenException` whenever `LocalContext` was a
 * `ContextWrapper` without an Activity window token (and on some MIUI/Android
 * 16 builds always). Everything here is pure Jetpack Compose inside a
 * [ModalBottomSheet], so it owns its own window and can never touch a dead
 * token:
 *
 *  - editable `dd/MM/yyyy` and `hh:mm:ss` fields ([AutoSlashDateField],
 *    [ClockTimeField]) with an AM / PM segmented toggle and strict
 *    validation — an invalid entry only disables Apply, it cannot crash;
 *  - the place selector (offline [PlaceAtlas] search, saved profile places,
 *    frequent places and optional custom lat/lon) in the SAME sheet;
 *  - quick chips: Now, Birth Chart (when a saved profile exists),
 *    −1d / −1h / +1h / +1d and the 1h/s · 1d/s play speeds.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SkyDateTimePlaceSheet(
    tamil: Boolean,
    seed: Int,
    initialDate: LocalDate,
    initialTime: LocalTime,
    currentPlace: Place,
    profiles: List<ChartProfile>,
    isLive: Boolean,
    speedHoursPerSec: Double,
    onDismiss: () -> Unit,
    onApply: (LocalDate, LocalTime, Place?) -> Unit,
    onNow: () -> Unit,
    onBirthChart: (ChartProfile) -> Unit,
    onScrub: (Double) -> Unit,
    onSpeed: (Double) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // Fields re-seed whenever a quick chip moves the clock (seed bumps), so
    // the text always shows the instant the sky is actually rendering.
    var dateText by remember(seed) { mutableStateOf(SlashDate.format(initialDate)) }
    var timeText by remember(seed) { mutableStateOf(SlashClock.clockText(initialTime)) }
    var pm by remember(seed) { mutableStateOf(SlashClock.isPm(initialTime)) }
    var pickedPlace by remember(seed) { mutableStateOf<Place?>(null) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var latText by remember(seed) {
        mutableStateOf(String.format(Locale.US, "%.4f", currentPlace.lat))
    }
    var lonText by remember(seed) {
        mutableStateOf(String.format(Locale.US, "%.4f", currentPlace.lon))
    }
    val frequent = remember { AppPrefs.frequentPlaces(context) }
    val savedPlaces = remember(profiles) {
        profiles.map { profile ->
            val label = profile.placeLabel.ifBlank { profile.name }
            Place(label, label, profile.lat, profile.lon, profile.zoneId)
        }.distinctBy { Triple(it.lat, it.lon, it.nameEn) }
    }
    // Warm the GeoNames asset as soon as the sheet opens (owner 0.8.18): a
    // small Tamil Nadu town such as Alangudi only exists in the extended list,
    // so the first keystroke of "Alan" must not race the 18k-row load.
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { PlaceAtlas.loadExtended(context) }
    }
    LaunchedEffect(query) {
        val q = query.trim()
        results = if (q.isEmpty()) emptyList()
        else withContext(Dispatchers.IO) { PlaceAtlas.searchIncludingExtended(context, q, 12) }
    }
    val parsedDate = SlashDate.parse(dateText)
    val parsedTime = SlashClock.parse(timeText, pm)
    val valid = parsedDate != null && parsedTime != null
    val customPoint = run {
        val la = latText.trim().toDoubleOrNull()
        val lo = lonText.trim().toDoubleOrNull()
        if (la != null && lo != null && la in -90.0..90.0 && lo in -180.0..180.0) {
            Place("Custom point", "தனிப்புள்ளி", la, lo, currentPlace.zoneId)
        } else null
    }
    val chosenPlace = pickedPlace ?: currentPlace

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CARD_BG
    ) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (tamil) "நாள் · நேரம் · இடம்" else "Date · Time · Place",
                    Modifier.weight(1f), color = Color(0xFFF4F7FF),
                    fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    "✕",
                    Modifier.clickable { onDismiss() }.padding(6.dp),
                    color = SSKY, fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
            }
            // Quick chips: Now / Birth Chart, then ±1h ±1d, then play speed.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SkyChip(
                    if (tamil) "இப்போது" else "Now",
                    isLive, Modifier.weight(1f), compact = true, allowEllipsis = false
                ) { onNow() }
                val birth = profiles.firstOrNull()
                if (birth != null) {
                    SkyChip(
                        if (tamil) "பிறந்த ஜாதகம்" else "Birth Chart",
                        !isLive, Modifier.weight(1f), compact = true
                    ) { onBirthChart(birth) }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SkyChip("−1d", false, Modifier.weight(1f), compact = true, allowEllipsis = false) {
                    onScrub(-86400.0)
                }
                SkyChip("−1h", false, Modifier.weight(1f), compact = true, allowEllipsis = false) {
                    onScrub(-3600.0)
                }
                SkyChip("+1h", false, Modifier.weight(1f), compact = true, allowEllipsis = false) {
                    onScrub(3600.0)
                }
                SkyChip("+1d", false, Modifier.weight(1f), compact = true, allowEllipsis = false) {
                    onScrub(86400.0)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SkyChip(
                    if (tamil) "1ம/வி" else "1h/s", speedHoursPerSec == 1.0,
                    Modifier.weight(1f), compact = true, allowEllipsis = false
                ) { onSpeed(1.0) }
                SkyChip(
                    if (tamil) "1நா/வி" else "1d/s", speedHoursPerSec == 24.0,
                    Modifier.weight(1f), compact = true, allowEllipsis = false
                ) { onSpeed(24.0) }
            }
            AutoSlashDateField(
                value = dateText,
                onValueChange = { dateText = it },
                label = if (tamil) "நாள் (dd/MM/yyyy)" else "Date (dd/MM/yyyy)",
                tamil = tamil,
                modifier = Modifier.fillMaxWidth(),
                // Never inherit the light theme's navy onSurface (0.8.18).
                colors = skyFieldColors()
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                ClockTimeField(
                    value = timeText,
                    onValueChange = { timeText = it },
                    label = if (tamil) "நேரம் (hh:mm:ss)" else "Time (hh:mm:ss)",
                    tamil = tamil,
                    modifier = Modifier.weight(1f),
                    colors = skyFieldColors()
                )
                Column(Modifier.width(70.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SkyChip("AM", !pm, Modifier.fillMaxWidth(), compact = true, allowEllipsis = false) {
                        pm = false
                    }
                    SkyChip("PM", pm, Modifier.fillMaxWidth(), compact = true, allowEllipsis = false) {
                        pm = true
                    }
                }
            }
            if (!valid) {
                Text(
                    if (tamil) "சரியான நாளையும் நேரத்தையும் உள்ளிடவும்"
                    else "Enter a valid date and time (dd/MM/yyyy, hh:mm:ss)",
                    color = WARN_CORAL, fontSize = 11.5.sp
                )
            }
            Text(
                if (tamil) "இடம்" else "Place",
                color = GOLD, fontSize = 12.sp, fontWeight = FontWeight.Bold
            )
            // Search above its own results (owner 0.8.18): typing "Alan"
            // filters the whole offline atlas — curated Tamil-named places
            // plus the GeoNames asset, English AND Tamil, case-insensitive —
            // and the matches render directly under this box. Frequent
            // cities must never sit above them.
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(if (tamil) "இடத்தைத் தேடுங்கள்" else "Search place") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                colors = skyFieldColors()
            )
            if (query.isNotBlank()) {
                if (results.isEmpty()) {
                    Text(
                        if (tamil) "எதுவும் கிடைக்கவில்லை" else "No places found",
                        fontSize = 12.sp, color = ON_DARK_LABEL
                    )
                }
                results.forEach { p ->
                    PickerRowPlace(p, tamil, selected = false) { pickedPlace = it }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = latText,
                    onValueChange = { latText = it },
                    label = { Text(if (tamil) "அட்சரேகை" else "Latitude") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    colors = skyFieldColors()
                )
                OutlinedTextField(
                    value = lonText,
                    onValueChange = { lonText = it },
                    label = { Text(if (tamil) "தீர்க்கரேகை" else "Longitude") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    colors = skyFieldColors()
                )
            }
            TextButton(
                onClick = { customPoint?.let { pickedPlace = it } },
                enabled = customPoint != null,
                colors = skyTextButtonColors()
            ) {
                Text(
                    if (tamil) "இந்த ஆயத்தொலைகளைப் பயன்படுத்து"
                    else "Use these coordinates"
                )
            }
            Text(
                "✓ " + chosenPlace.name(tamil) + "  •  " +
                    String.format(Locale.US, "%.4f, %.4f", chosenPlace.lat, chosenPlace.lon),
                color = SSKY, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (query.isBlank()) {
                // One row per place (owner 0.8.18). The current place, the
                // places saved in profiles and the frequent cities used to be
                // concatenated blindly, so பள்ளப்பட்டி / திண்டுக்கல் showed up
                // two or three times. Rows are now keyed on the normalised
                // name plus coordinates rounded to 3 decimals (~110 m), and
                // the header names ONLY the frequent list — it is suppressed
                // entirely while a search query is active.
                val seen = mutableSetOf<String>()
                val chosenPoint = PlaceAtlas.pointKey(chosenPlace.lat, chosenPlace.lon)
                PlaceAtlas.dedupeRows(listOf(currentPlace) + savedPlaces, seen).forEach { place ->
                    PickerRowPlace(
                        place,
                        tamil,
                        selected = PlaceAtlas.pointKey(place.lat, place.lon) == chosenPoint
                    ) { pickedPlace = it }
                }
                val frequentRows = PlaceAtlas.dedupeRows(frequent, seen)
                if (frequentRows.isNotEmpty()) {
                    Text(
                        if (tamil) "அடிக்கடி பயன்படுத்தியவை" else "Frequently used",
                        color = GOLD, fontSize = 12.sp, fontWeight = FontWeight.Bold
                    )
                    frequentRows.forEach { place ->
                        PickerRowPlace(
                            place,
                            tamil,
                            selected = PlaceAtlas.pointKey(place.lat, place.lon) == chosenPoint
                        ) { pickedPlace = it }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    colors = skyTextButtonColors()
                ) {
                    Text(if (tamil) "ரத்து" else "Cancel")
                }
                TextButton(
                    onClick = {
                        val date = parsedDate
                        val time = parsedTime
                        if (date != null && time != null) onApply(date, time, pickedPlace)
                    },
                    enabled = valid,
                    modifier = Modifier.weight(1f),
                    colors = skyTextButtonColors()
                ) {
                    Text(if (tamil) "பயன்படுத்து" else "Apply")
                }
            }
        }
    }
}

@Composable
private fun SkyChip(
    text: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    // The three mini-bar pills must never truncate (owner 0.8.17): they clip
    // at the pill edge only if the user picks an extreme system font scale.
    allowEllipsis: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.clip(RoundedCornerShape(50))
            .background(if (isSelected) GOLD else Color(0xFF1B2745).copy(alpha = 0.9f))
            .clickable { onClick() }
            .padding(
                horizontal = if (compact) 8.dp else 12.dp,
                vertical = if (compact) 6.dp else 7.dp
            )
    ) {
        Text(
            text,
            color = if (isSelected) Color(0xFF1B2A4A) else Color(0xFFF4F7FF),
            fontSize = if (compact) 11.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = allowEllipsis,
            overflow = if (allowEllipsis) TextOverflow.Ellipsis else TextOverflow.Clip
        )
    }
}

/**
 * The only sky controls above the dock (owner 0.8.17): one camera-view pill
 * that cycles Dome → Horizon → Top → Orbit, one Play/Pause pill and one Now
 * pill that lights up only when the sky shows a custom/past/future instant.
 * Three short pills in full Tamil/English, never truncated.
 */
@Composable
private fun SkyMiniBar(
    tamil: Boolean,
    cameraLabel: String,
    cameraActive: Boolean,
    playing: Boolean,
    isLive: Boolean,
    onCycleCamera: () -> Unit,
    onTogglePlay: () -> Unit,
    onNow: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SkyChip(
            cameraLabel, cameraActive,
            Modifier.weight(1f), compact = true, allowEllipsis = false
        ) { onCycleCamera() }
        SkyChip(
            if (playing) "❚❚ " + (if (tamil) "நிறுத்து" else "Pause")
            else "▶ " + (if (tamil) "இயக்கு" else "Play"),
            playing, Modifier.weight(1f), compact = true, allowEllipsis = false
        ) { onTogglePlay() }
        SkyChip(
            "● " + (if (tamil) "இப்போது" else "Now"),
            !isLive, Modifier.weight(1f), compact = true, allowEllipsis = false
        ) { onNow() }
    }
}

/** Compact icon-only header toggle (compass, clouds, theme, language). */
@Composable
private fun SkyIconToggle(
    text: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.clip(RoundedCornerShape(50))
            .background(
                if (isSelected) GOLD.copy(alpha = 0.92f)
                else Color(0xFF1B2745).copy(alpha = 0.85f)
            )
            .clickable { onClick() }
            .padding(horizontal = 7.dp, vertical = 4.dp)
    ) {
        Text(
            text,
            color = if (isSelected) Color(0xFF1B2A4A) else Color(0xFFF4F7FF),
            fontSize = 12.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, softWrap = false
        )
    }
}

@Composable
private fun DockButton(
    glyph: String,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF1B2745).copy(alpha = 0.85f))
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(glyph, color = GOLD, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(
            label, color = Color(0xFFF4F7FF), fontSize = 12.sp,
            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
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
                // Status words on the dark sky card use the same amber /
                // coral / mint tokens as every other warning (owner 0.8.18).
                planet.retrograde -> Text(
                    if (tamil) "வக்கிரம்" else "Retrograde",
                    color = WARN_AMBER, fontSize = 11.sp, fontWeight = FontWeight.Bold
                )
                planet.combust -> Text(
                    if (tamil) "அஸ்தமனம்" else "Combust",
                    color = WARN_CORAL, fontSize = 11.sp, fontWeight = FontWeight.Bold
                )
                else -> Text(
                    if (tamil) "நேர்" else "Direct",
                    color = WARN_GREEN, fontSize = 11.sp, fontWeight = FontWeight.Bold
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
            if (tamil) "கே.பி (நட்/உப/உப-உப)" else "KP (StL/SbL/SSL)",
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

/**
 * One place row in the sky editor. Every colour is explicit (owner 0.8.18):
 * `LocalContentColor` inside the always-dark sheet resolves to the light
 * theme's navy `onSurface`, which made the rows — and the frequent-places
 * header — unreadable in light mode. Rows are 16.7 : 1 and their coordinate
 * line 11.5 : 1 on #0B1633; a selected row adds a gold tint and gold text.
 */
@Composable
private fun PickerRow(
    label: String,
    place: Place,
    selected: Boolean = false,
    onPick: ((Place) -> Unit)? = null
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) GOLD.copy(alpha = 0.14f) else Color.Transparent)
            .then(if (onPick != null) Modifier.clickable { onPick(place) } else Modifier)
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        Text(
            label,
            color = if (selected) GOLD else ON_DARK_TEXT,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            String.format(Locale.US, "%.4f, %.4f · %s", place.lat, place.lon, place.zoneId),
            color = if (selected) GOLD else ON_DARK_LABEL,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PickerRowPlace(
    place: Place,
    tamil: Boolean,
    selected: Boolean = false,
    onPick: (Place) -> Unit
) {
    PickerRow(place.name(tamil), place, selected = selected, onPick = onPick)
}

// ---------------------------------------------------------------------
// SkyCanvas: pure Compose drawing of the observer-centric 3D dome.
// ---------------------------------------------------------------------

private fun skyShortTag(graha: Graha, tamil: Boolean): String = when (graha) {
    Graha.SUN -> if (tamil) "சூ" else "Su"
    Graha.MOON -> if (tamil) "சந்" else "Mo"
    Graha.MARS -> if (tamil) "செ" else "Ma"
    Graha.MERCURY -> if (tamil) "பு" else "Me"
    Graha.JUPITER -> if (tamil) "கு" else "Ju"
    Graha.VENUS -> if (tamil) "சு" else "Ve"
    Graha.SATURN -> if (tamil) "சனி" else "Sa"
    Graha.RAHU -> if (tamil) "ரா" else "Ra"
    Graha.KETU -> if (tamil) "கே" else "Ke"
    Graha.URANUS, Graha.NEPTUNE, Graha.PLUTO -> if (tamil) "?" else "?"
}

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
    basis: Triple<SkyProjectionEngine.Vec3, SkyProjectionEngine.Vec3, SkyProjectionEngine.Vec3>,
    zoom: Float,
    selected: Graha?,
    cloudsOn: Boolean,
    cloudField: SkyProjectionEngine.SkyCloudField,
    screenPos: MutableMap<Graha, Offset>,
    // Measured heights of the slim header and the bottom bars: the dome is
    // centred in the band they leave free (owner 0.8.17), never at 48 % of
    // the raw screen height, so a zenith planet cannot hide behind the header.
    topInsetPx: Float,
    bottomInsetPx: Float,
    onTapPlanet: (Graha) -> Unit,
    onTapEmpty: () -> Unit,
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
                    else onTapEmpty()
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
        val viewport = SkyProjectionEngine.skyViewport(h, topInsetPx, bottomInsetPx)
        val cy = viewport.centerYPx
        val scale = SkyProjectionEngine.domeScalePx(w, viewport, zoom)
        val proj = SkyProjector(cx, cy, scale, basis)

        val state = snap?.state ?: SkyProjectionEngine.SkyState.NIGHT
        // Dynamic multi-stop atmosphere (owner 0.8.16): the palette is a
        // continuous function of the Sun's altitude, so time-lapse sweeps
        // day → civil → nautical → night instead of switching bands.
        val atmosphere = SkyProjectionEngine.atmosphere(snap?.sunAltitudeDeg ?: -40.0)
        val stops = atmosphere.stops.map { stop ->
            stop.fraction to Color(stop.red, stop.green, stop.blue)
        }
        drawRect(
            Brush.verticalGradient(*stops.toTypedArray()),
            size = size
        )

        val snapshot = snap
        if (snapshot == null) return@Canvas
        val jd = snapshot.jdUt
        val lat = snapshot.latitudeDeg
        val lon = snapshot.longitudeDeg
        val ayan = snapshot.ayanamsaDeg

        // Sun glow + warm twilight band toward the Sun (owner 0.8.16).
        val sunPlanet = snapshot.planets.firstOrNull { it.graha == Graha.SUN }
        if (sunPlanet != null) {
            val (sx, sy, _) = proj.project(sunPlanet.dome)
            // Atmospheric warm band: strongest with the Sun on the horizon.
            if (atmosphere.sunWarmth > 0.01f) {
                val warmRadius = minOf(w, h) * (0.62f + 0.30f * atmosphere.sunWarmth)
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(
                            Color(0xFFFF9A4D).copy(alpha = 0.50f * atmosphere.sunWarmth),
                            Color(0xFFFF6E4A).copy(alpha = 0.22f * atmosphere.sunWarmth),
                            Color.Transparent
                        ),
                        center = Offset(sx, sy), radius = warmRadius
                    ),
                    radius = warmRadius, center = Offset(sx, sy)
                )
            }
            if (state != SkyProjectionEngine.SkyState.NIGHT) {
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

        // Procedural cloud field (owner 0.8.16): 18–24 multi-puff clusters in
        // the 8°–65° band, drifting with the wind and tinted by the Sun's
        // altitude and angular distance, projected through the same camera
        // basis so the clouds turn with the sky.
        if (cloudsOn) {
            val puffs = cloudField.puffsAt(
                snapshot.jdUt, snapshot.sunAltitudeDeg, snapshot.sunAzimuthDeg
            )
            val projected = puffs.mapNotNull { puff ->
                val (x, y, depth) = proj.project(puff.dome)
                if (depth <= -1.0f) null else Triple(puff, Offset(x, y), depth)
            }.sortedBy { it.third }
            for ((puff, pos, depth) in projected) {
                if (pos.x < -180f || pos.x > w + 180f || pos.y < -180f || pos.y > h + 180f) continue
                val tint = SkyProjectionEngine.cloudTint(
                    snapshot.sunAltitudeDeg, puff.sunProximity, puff.opacity
                )
                val radius = (Math.toRadians(puff.radiusDeg) * scale)
                    .toFloat()
                    .coerceIn(6.dp.toPx(), minOf(w, h) * 0.45f)
                val fade = ((depth + 2.6f) / 3.6f).coerceIn(0.18f, 1f)
                val core = Color(
                    tint.red.coerceIn(0f, 1f),
                    tint.green.coerceIn(0f, 1f),
                    tint.blue.coerceIn(0f, 1f),
                    (tint.alpha * fade).coerceIn(0f, 1f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(core, core.copy(alpha = core.alpha * 0.6f), Color.Transparent),
                        center = pos,
                        radius = radius
                    ),
                    radius = radius,
                    center = pos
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
                Color(0xFFFFFFFF).copy(alpha = 0.35f), Offset(x0, y0), Offset(x1, y1),
                strokeWidth = 1.2.dp.toPx()
            )
        }
        labelPaint.textSize = 12.5.sp.toPx()
        labelPaint.isFakeBoldText = true
        val signShorts = if (tamil) SIGN_SHORT_TA else SIGN_SHORT_EN
        for (signIdx in 0 until 12) {
            val lamT = signIdx * 30.0 + 15.0 + ayan
            val (alt, az) = SkyProjectionEngine.eclipticToHorizontal(lamT, 6.0, jd, lat, lon)
            val (x, y, depth) = proj.project(SkyProjectionEngine.domeUnit(alt, az))
            if (depth > 2.2f || x < 0f || x > w || !viewport.contains(y, 8.dp.toPx())) continue
            labelPaint.color = Color(0xFF040814).copy(alpha = 0.85f).toArgb()
            drawContext.canvas.nativeCanvas.drawText(signShorts[signIdx], x, y + 1.5f, labelPaint)
            labelPaint.color = GOLD.copy(alpha = if (alt >= 0.0) 0.95f else 0.4f).toArgb()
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
        labelPaint.textSize = 13.sp.toPx()
        labelPaint.color = Color(0xFFF4F7FF).copy(alpha = 0.95f).toArgb()
        val compassLabels = if (tamil) listOf("வ", "கி", "தெ", "மே")
        else listOf("N", "E", "S", "W")
        for ((idx, az) in listOf(0.0, 90.0, 180.0, 270.0).withIndex()) {
            val d = SkyProjectionEngine.domeUnit(0.0, az)
            // Slightly inside the horizon rim (never colliding with
            // the outer zodiac labels), haloed, HUD-clamped.
            val (x, y, _) = proj.project(SkyProjectionEngine.Vec3(d.x * 0.92, d.y * 0.92, d.z * 0.92))
            val margin = 22.dp.toPx()
            val cx2 = x.coerceIn(margin, (w - margin).coerceAtLeast(margin))
            val cy2 = y.coerceIn(
                viewport.topPx.coerceAtMost(h),
                viewport.bottomPx.coerceAtLeast(viewport.topPx)
            )
            labelPaint.color = Color(0xFF040814).copy(alpha = 0.85f).toArgb()
            drawContext.canvas.nativeCanvas.drawText(compassLabels[idx], cx2, cy2 + 1.5f, labelPaint)
            labelPaint.color = Color(0xFFF4F7FF).copy(alpha = 0.95f).toArgb()
            drawContext.canvas.nativeCanvas.drawText(compassLabels[idx], cx2, cy2, labelPaint)
        }

        // Standing observer at the exact centre (0,0,0).
        val (ox, oy, _) = proj.project(SkyProjectionEngine.Vec3(0.0, 0.0, 0.0))
        // Real directional human shadow (owner 0.7.5): the standing
        // figure's silhouette projected onto the ground plane along
        // the Sun's direction — opposite azimuth, stretched by
        // 1/tan(altitude). Hidden at night; faint Moon shadow only.
        fun drawHumanShadow(azimuthDeg: Double, altitudeDeg: Double, alpha: Float) {
            if (alpha <= 0f || altitudeDeg <= 0.5) return
            val altForShadow = altitudeDeg.coerceIn(6.0, 82.0)
            val sunDir = SkyProjectionEngine.domeUnit(altForShadow, azimuthDeg)
            if (sunDir.y <= 0.01) return
            // Shadow geometry from the engine (owner 0.7.5 / 0.8.16): the
            // ground shadow points exactly opposite the Sun and its length is
            // shadowLengthScale(altitude) — long at dawn, short at noon.
            val lengthScale = SkyProjectionEngine.shadowLengthScale(altitudeDeg)
            val shadowDir = SkyProjectionEngine.domeUnit(
                0.0, SkyProjectionEngine.shadowAzimuthDeg(azimuthDeg)
            )
            val sideVec = SkyProjectionEngine.domeUnit(
                0.0, SkyProjectionEngine.shadowAzimuthDeg(azimuthDeg) + 90.0
            )
            val heightU = 0.074 // figure height in dome units (x1.35 readable)
            val shadowColor = Color(0xFF0E1626) // dark navy-charcoal
            fun shadowPoint(side: Double, height: Double): Offset {
                val sideOffset = side * heightU
                val groundReach = height * heightU * lengthScale
                val (gx, gy, _) = proj.project(
                    SkyProjectionEngine.Vec3(
                        sideVec.x * sideOffset + shadowDir.x * groundReach,
                        0.0,
                        sideVec.z * sideOffset + shadowDir.z * groundReach
                    )
                )
                return Offset(gx, gy)
            }
            val outline = listOf(
                -0.13 to 0.00, -0.10 to 0.52, -0.32 to 0.66, -0.12 to 0.74,
                -0.07 to 0.88, 0.07 to 0.88, 0.12 to 0.74, 0.32 to 0.66,
                0.10 to 0.52, 0.13 to 0.00, 0.04 to 0.00, 0.03 to 0.40,
                -0.03 to 0.40, -0.04 to 0.00
            )
            val bodyPath = androidx.compose.ui.graphics.Path().apply {
                outline.forEachIndexed { idx, (side, hh) ->
                    val pt = shadowPoint(side, hh)
                    if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                }
                close()
            }
            // Soft radial base under the crisp silhouette.
            drawLine(
                shadowColor.copy(alpha = alpha * 0.45f),
                shadowPoint(0.0, 0.0), shadowPoint(0.0, 1.0),
                strokeWidth = 15.dp.toPx(), cap = StrokeCap.Round
            )
            drawPath(bodyPath, shadowColor.copy(alpha = alpha))
            val headPath = androidx.compose.ui.graphics.Path().apply {
                for (k2 in 0 until 8) {
                    val ang = k2 * (Math.PI / 4.0)
                    val pt = shadowPoint(
                        cos(ang) * 0.09,
                        0.97 + sin(ang) * 0.09
                    )
                    if (k2 == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                }
                close()
            }
            drawPath(headPath, shadowColor.copy(alpha = alpha))
        }
        if (sunPlanet != null && sunPlanet.altitudeDeg > 0.5) {
            // Fades out with the Sun through twilight (owner 0.8.16).
            val twilightFade = ((sunPlanet.altitudeDeg + 1.0) / 11.0)
                .coerceIn(0.0, 1.0).toFloat()
            drawHumanShadow(
                sunPlanet.azimuthDeg, sunPlanet.altitudeDeg,
                SkyProjectionEngine.shadowAlpha(sunPlanet.altitudeDeg) *
                    (0.25f + 0.75f * twilightFade)
            )
        } else {
            val moonBody = snapshot.planets.firstOrNull { it.graha == Graha.MOON }
            if (moonBody != null && moonBody.altitudeDeg > 10.0 &&
                SkyProjectionEngine.moonIllumination(snapshot.moonPhaseDeg) > 0.4
            ) {
                drawHumanShadow(moonBody.azimuthDeg, moonBody.altitudeDeg, 0.12f)
            }
        }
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

        // Phase-accurate Moon (owner 0.8.16): a lit limb arc plus an
        // elliptical terminator whose semi-axis is |1 − 2·illumination|,
        // so new → crescent → half → gibbous → full all read correctly.
        fun drawMoonDisc(pos: Offset, r: Float, alpha: Float, phaseDeg: Double) {
            val illum = SkyProjectionEngine.moonIllumination(phaseDeg).toFloat().coerceIn(0f, 1f)
            val moonColor = Color(0xFFE8EDF7)
            drawCircle(Color(0xFF2B3550).copy(alpha = alpha), radius = r, center = pos)
            if (illum >= 0.985f) {
                drawCircle(moonColor.copy(alpha = alpha), radius = r, center = pos)
                return
            }
            if (illum <= 0.015f) return
            val waxing = phaseDeg < 180.0
            val side = if (waxing) 1f else -1f
            // > 0 = crescent, < 0 = gibbous.
            val k = 1f - 2f * illum
            val lit = androidx.compose.ui.graphics.Path().apply {
                moveTo(pos.x, pos.y - r)
                arcTo(
                    androidx.compose.ui.geometry.Rect(
                        pos.x - r, pos.y - r, pos.x + r, pos.y + r
                    ),
                    -90f, 180f * side, false
                )
                val ex = (r * abs(k)).coerceAtLeast(0.35f)
                arcTo(
                    androidx.compose.ui.geometry.Rect(
                        pos.x - ex, pos.y - r, pos.x + ex, pos.y + r
                    ),
                    90f, if (k > 0f) -180f * side else 180f * side, false
                )
                close()
            }
            drawPath(lit, moonColor.copy(alpha = alpha))
            drawCircle(
                Color(0xFFB9CCF5).copy(alpha = 0.22f * alpha),
                radius = r, center = pos, style = Stroke(1.dp.toPx())
            )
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
            // Polished Sun halo (owner 0.8.16): soft disc + concentric rings.
            if (p.graha == Graha.SUN && state != SkyProjectionEngine.SkyState.NIGHT) {
                drawCircle(
                    Color(0xFFFFF3C4).copy(alpha = 0.16f * alpha),
                    radius = r * 5.2f, center = pos
                )
                for (ring in 1..2) {
                    drawCircle(
                        Color(0xFFFFE7A3).copy(alpha = (0.24f / ring) * alpha),
                        radius = r * (2.4f + ring * 1.6f), center = pos,
                        style = Stroke(1.1.dp.toPx())
                    )
                }
            }
            if (p.graha == Graha.MOON) {
                drawMoonDisc(pos, r, alpha, snapshot.moonPhaseDeg)
            } else {
                drawCircle(col.copy(alpha = alpha), radius = r, center = pos)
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

        // Minimal short planet tags only (full details live in the tap
        // card): "Su 10°" / "சூ 10°", retrograde suffix R / வ. Screen-space
        // repulsion nudges colliding tags vertically by 16 dp steps.
        labelPaint.textSize = 11.sp.toPx()
        labelPaint.isFakeBoldText = false
        val placed = mutableListOf<Offset>()
        val ordered = items.sortedWith(
            compareByDescending<SkyDrawItem> { item ->
                when (item.planet.graha) {
                    selected -> 3
                    Graha.SUN, Graha.MOON -> 2
                    else -> 1
                }
            }.thenByDescending { item -> item.planet.altitudeDeg }
        )
        for (it in ordered) {
            val p = it.planet
            if (it.pos.x < -20f || it.pos.x > w + 20f ||
                !viewport.contains(it.pos.y)
            ) continue
            val degInt = (AstroMath.normalize360(p.siderealLonDeg) % 30.0).toInt()
            val text = skyShortTag(p.graha, tamil) + " " + degInt + "°" +
                if (p.retrograde) (if (tamil) "வ" else "R") else ""
            val tw2 = labelPaint.measureText(text)
            val lx = it.pos.x.coerceIn(
                tw2 / 2f + 2f, (w - tw2 / 2f).coerceAtLeast(tw2 / 2f + 2f)
            )
            val baseY = it.pos.y - it.radiusPx - 7.dp.toPx()
            var ly = baseY
            var accepted = false
            for (dyFrac in listOf(0f, -16f, 16f, -32f, 32f)) {
                val candY = baseY + dyFrac.dp.toPx()
                val clash = placed.any { off ->
                    abs(off.x - lx) < 44.dp.toPx() && abs(off.y - candY) < 15.dp.toPx()
                }
                if (!clash) {
                    ly = candY
                    accepted = true
                    break
                }
            }
            val priority = p.graha == selected || p.graha == Graha.SUN || p.graha == Graha.MOON
            if (!accepted && !priority) continue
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

