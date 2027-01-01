package com.universalrp.rpastrology.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import com.universalrp.rpastrology.engine.AppPrefs
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.SignificatorView
import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.BtrSavedEvent
import com.universalrp.rpastrology.engine.ChartKey
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartProfile
import com.universalrp.rpastrology.engine.ChartResult
import android.net.Uri
import com.universalrp.rpastrology.engine.CoordinateParser
import com.universalrp.rpastrology.engine.LatLon
import com.universalrp.rpastrology.engine.ProfileJson
import com.universalrp.rpastrology.engine.ProfileStore
import com.universalrp.rpastrology.kp.FamousCharts
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.Nakshatra
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.Place
import com.universalrp.rpastrology.kp.PlaceAtlas
import com.universalrp.rpastrology.kp.Vimshottari
import com.universalrp.rpastrology.kp.AiPromptExporter
import com.universalrp.rpastrology.kp.BtrEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Period
import java.time.ZoneId
import java.util.Locale

class MainActivity : ComponentActivity() {

    companion object {
        /** Notification tap deep link (owner 0.8.8): open Today's Full Prediction. */
        const val EXTRA_OPEN_TODAY_FORECAST = "open_today_forecast"
    }

    private val sharedText = mutableStateOf<String?>(null)
    private val todayDeepLink = mutableStateOf(false)

    /**
     * Records the next crash's stack trace to crash_trace.txt so the
     * app can display it on the following launch (device-side beta
     * diagnosis, e.g. OEM-specific crashes the emulator cannot
     * reproduce). Never throws; the platform handler still runs.
     */
    private fun installCrashCapture() {
        runCatching {
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    val trace = throwable.stackTraceToString().take(6000)
                    java.io.File(filesDir, "crash_trace.txt").writeText(trace)
                }
                previous?.uncaughtException(thread, throwable)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installCrashCapture()
        super.onCreate(savedInstanceState)
        sharedText.value = intent?.sharedTextExtra()
        todayDeepLink.value = intent?.getBooleanExtra(EXTRA_OPEN_TODAY_FORECAST, false) == true
        // Re-arm the daily forecast alarm if the user enabled it.
        runCatching { DailyForecastScheduler.rescheduleIfEnabled(applicationContext) }
        setContent {
            RpAstrologyApp(
                sharedText = sharedText.value,
                onSharedConsumed = { sharedText.value = null },
                todayDeepLink = todayDeepLink.value
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        sharedText.value = intent.sharedTextExtra()
        val dl = intent.getBooleanExtra(EXTRA_OPEN_TODAY_FORECAST, false)
        if (dl) todayDeepLink.value = true
    }

    /** Text shared into the app (e.g. Google Maps → Share → RP Astrology). */
    private fun Intent?.sharedTextExtra(): String? {
        if (this == null || action != Intent.ACTION_SEND) return null
        return getStringExtra(Intent.EXTRA_TEXT)
    }
}

/**
 * Phase 3 colour scheme (owner request: different colours for text and
 * background for easy understanding):
 *  - gold (primary): section headings, key values, primary actions
 *  - sky (secondary): field labels accents, planet/subject names
 *  - pale blue (onSurfaceVariant): secondary labels
 *  - near-white (onSurface): values
 *  - mint (tertiary): success confirmations
 * Cards (surface) sit on a darker background; header bands and input
 * fields use surfaceVariant so every layer is visually separated.
 */
private val DarkScheme = darkColorScheme(
    primary = Color(0xFFF5C542),
    onPrimary = Color(0xFF1B2A4A),
    primaryContainer = Color(0xFF7A5E12),
    onPrimaryContainer = Color(0xFFFFF3C4),
    // Warm sandalwood tonal container (0.8.23) — never the default
    // lavender #E8DEF8; indigo-ink surfaces below keep the sky feel.
    secondary = Color(0xFF8FD8FF),
    onSecondary = Color(0xFF0B2536),
    secondaryContainer = Color(0xFF5C4520),
    onSecondaryContainer = Color(0xFFFFE3B3),
    tertiary = Color(0xFF7BE0B8),
    onTertiary = Color(0xFF06301F),
    tertiaryContainer = Color(0xFF123B2A),
    onTertiaryContainer = Color(0xFFD9F5E5),
    background = Color(0xFF0C1322),
    onBackground = Color(0xFFF4F7FF),
    surface = Color(0xFF1B2745),
    onSurface = Color(0xFFF4F7FF),
    surfaceVariant = Color(0xFF2B3B63),
    onSurfaceVariant = Color(0xFFBCCBEF),
    surfaceContainerLowest = Color(0xFF141B33),
    surfaceContainerLow = Color(0xFF1B2745),
    surfaceContainer = Color(0xFF223158),
    surfaceContainerHigh = Color(0xFF2B3B63),
    surfaceContainerHighest = Color(0xFF35497A),
    outline = Color(0xFF5A6E9E),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF5C1F1A),
    onErrorContainer = Color(0xFFFFDAD6)
)

/** Opposite (light) theme (owner request 2026-12-26): warm cream
 *  background with stronger, more colourful accents. */
private val LightScheme = lightColorScheme(
    primary = Color(0xFF9A6200),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD68A),
    onPrimaryContainer = Color(0xFF3D2A00),
    // Indigo-ink secondary with a warm sandalwood container (0.8.23):
    // tonal buttons/pills now share the soft-amber family instead of
    // the default M3 lavender #E8DEF8.
    secondary = Color(0xFF28365E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF3E2C7),
    onSecondaryContainer = Color(0xFF3D2A00),
    tertiary = Color(0xFF1B5E20),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE3F0DF),
    onTertiaryContainer = Color(0xFF1B3A24),
    background = Color(0xFFFFFBF2),
    onBackground = Color(0xFF1B2A4A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B2A4A),
    surfaceVariant = Color(0xFFFFE3B3),
    onSurfaceVariant = Color(0xFF5A4A2A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF8EC),
    surfaceContainer = Color(0xFFFFF1D6),
    surfaceContainerHigh = Color(0xFFFFE3B3),
    surfaceContainerHighest = Color(0xFFFFD9A0),
    outline = Color(0xFFB08954),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

/**
 * Tamil glyphs render visually larger than Latin at the same sp
 * (owner 0.7.1 feedback: text everywhere felt oversized and wrapped).
 * Scaling every Material text style keeps the layout rhythm while
 * making Tamil comfortably smaller; English is untouched, and PDFs
 * (own paint sizes) are unaffected.
 */
private fun scaledTypography(base: androidx.compose.material3.Typography, scale: Float):
    androidx.compose.material3.Typography {
    fun androidx.compose.ui.text.TextStyle.s() = copy(
        fontSize = fontSize * scale,
        lineHeight = lineHeight * scale
    )
    return androidx.compose.material3.Typography(
        displayLarge = base.displayLarge.s(),
        displayMedium = base.displayMedium.s(),
        displaySmall = base.displaySmall.s(),
        headlineLarge = base.headlineLarge.s(),
        headlineMedium = base.headlineMedium.s(),
        headlineSmall = base.headlineSmall.s(),
        titleLarge = base.titleLarge.s(),
        titleMedium = base.titleMedium.s(),
        titleSmall = base.titleSmall.s(),
        bodyLarge = base.bodyLarge.s(),
        bodyMedium = base.bodyMedium.s(),
        bodySmall = base.bodySmall.s(),
        labelLarge = base.labelLarge.s(),
        labelMedium = base.labelMedium.s(),
        labelSmall = base.labelSmall.s()
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RpAstrologyApp(sharedText: String?, onSharedConsumed: () -> Unit, todayDeepLink: Boolean = false) {
    val baseContext = LocalContext.current
    // Tamil-first default (owner-approved); toggle is always one tap away
    // and the choice now persists across launches (Phase 3).
    var tamil by remember { mutableStateOf(AppPrefs.tamil(baseContext)) }
    var darkScheme by remember { mutableStateOf(AppPrefs.dark(baseContext)) }
    var result by remember { mutableStateOf<ChartResult?>(null) }
    var settings by remember { mutableStateOf(AstrologySettings.load(baseContext)) }
    var crashTrace by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        crashTrace = runCatching {
            val f = java.io.File(baseContext.filesDir, "crash_trace.txt")
            if (f.exists()) f.readText().take(4000) else ""
        }.getOrDefault("")
    }
    if (crashTrace.isNotBlank()) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { crashTrace = "" },
            title = { Text("Last crash report") },
            text = {
                Text(
                    crashTrace,
                    Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                    style = MaterialTheme.typography.labelSmall
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    runCatching {
                        val cm = baseContext.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                            as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("crash", crashTrace))
                        java.io.File(baseContext.filesDir, "crash_trace.txt").delete()
                    }
                    crashTrace = ""
                }) { Text("Copy & close") }
            },
            dismissButton = {
                TextButton(onClick = {
                    runCatching { java.io.File(baseContext.filesDir, "crash_trace.txt").delete() }
                    crashTrace = ""
                }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
    // State that must survive navigation (owner 0.8.19): the Sky View's
    // manual date/time/place/camera and each chart's BTR session, keyed by
    // chart identity so tab switches and returning never reset them.
    val skyState = remember { SkyViewState(initialSkyPlace(baseContext)) }
    val btrSessions = remember { mutableStateMapOf<String, BtrSession>() }
    val appScope = rememberCoroutineScope()
    var homeScreen by remember { mutableStateOf<String?>(null) }
    // In-place profile edit (owner 0.8.22): the saved profile being edited.
    var editingProfile by remember { mutableStateOf<ChartProfile?>(null) }
    // Famous chart open read-only (0.8.22); null for the user's own charts.
    var famousChart by remember { mutableStateOf<FamousCharts.FamousChart?>(null) }
    val famousScope = rememberCoroutineScope()
    fun openFamous(c: FamousCharts.FamousChart) {
        famousScope.launch {
            val res = runCatching {
                withContext(Dispatchers.IO) { ChartEngine.calculate(baseContext, c.birthInput(), settings) }
            }.getOrNull()
            if (res != null) {
                famousChart = c
                result = res
            }
        }
    }
    // Wisdom disclaimer (owner 0.8.5): first launch + new DOB calc.
    var showDisclaimer by remember {
        mutableStateOf(!AppPrefs.seenFirstLaunchDisclaimer(baseContext))
    }
    // 0.5.0: the live 3D sky is the first launch screen (unless the app
    // was opened from a Maps share, which lands straight on the form).
    var showSky by remember { mutableStateOf(sharedText.isNullOrBlank()) }

    // Daily-forecast deep link (owner 0.8.8): notification tap (or the
    // Home today-card) computes the Default Person's chart and opens
    // it straight on the KP Brain "Today's Full Prediction" answer.
    var openToday by remember { mutableStateOf(todayDeepLink) }
    LaunchedEffect(todayDeepLink) {
        if (todayDeepLink) openToday = true
    }
    LaunchedEffect(openToday) {
        if (openToday) {
            val chart = withContext(Dispatchers.Default) {
                runCatching {
                    TodayForecastNow.defaultProfile(baseContext)?.let { profile ->
                        TodayForecastNow.chartForProfile(baseContext, profile, settings)
                    }
                }.getOrNull()
            }
            if (chart != null) {
                result = chart
                showSky = false
                homeScreen = null
            } else {
                openToday = false
            }
        }
    }

    // Android system Back: navigate within the app (tool window -> home,
    // half-baked input screen is cleared back to the start). Dialogs and
    // pickers handle their own back first (they register later).
    BackHandler(enabled = homeScreen != null || result != null) {
        if (result != null) {
            result = null
        } else {
            homeScreen = null
        }
    }

    // Wisdom disclaimer dialog (first launch / new date of birth).
    if (showDisclaimer) {
        WisdomDisclaimerDialog(tamil) {
            showDisclaimer = false
            AppPrefs.setSeenFirstLaunchDisclaimer(baseContext)
        }
    }

    val localizedContext = remember(baseContext, tamil) {
        val locale = if (tamil) Locale("ta") else Locale.ENGLISH
        val config = Configuration(baseContext.resources.configuration)
        config.setLocale(locale)
        baseContext.createConfigurationContext(config)
    }

    val appTypography = remember(tamil) {
        if (tamil) scaledTypography(androidx.compose.material3.Typography(), 0.85f)
        else androidx.compose.material3.Typography()
    }
    MaterialTheme(
        colorScheme = if (darkScheme) DarkScheme else LightScheme,
        typography = appTypography
    ) {
        CompositionLocalProvider(LocalContext provides localizedContext) {
            Scaffold(
                topBar = {
                    // The Live Sky is a true full-screen experience: hide
                    // the app bar there so only its floating HUD shows.
                    if (!(result == null && showSky)) TopAppBar(
                        title = {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                // Shrink-to-fit title (owner 0.8.7): start at
                                // 16sp; if the layout reports width overflow,
                                // step down until ஆர்.பி. ஜோதிடம் fits fully on
                                // any screen width — ellipsis is the last resort.
                                var titleFontSize by remember(tamil) {
                                    mutableStateOf(15.sp)
                                }
                                Text(
                                    stringResource(R.string.app_name),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = titleFontSize,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    onTextLayout = { layout ->
                                        if (layout.didOverflowWidth && titleFontSize > 11.sp) {
                                            titleFontSize = (titleFontSize.value - 0.5f).sp
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(top = 6.dp, end = 4.dp)
                                )
                                // Compact buttons (owner 0.8.6 fix): drop
                                // Material3's 48dp minimum interactive size
                                // so ?/theme/settings/pill fit beside the
                                // full ஆர்.பி. ஜோதிடம் title (no ellipsis).
                                androidx.compose.runtime.CompositionLocalProvider(
                                    androidx.compose.material3.LocalMinimumInteractiveComponentSize provides 32.dp
                                ) {
                                Row {
                                    TextButton(
                                        onClick = { homeScreen = "guide" },
                                        modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 32.dp).height(32.dp),
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 2.dp)
                                    ) {
                                        Text("?", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                    }
                                    TextButton(
                                        onClick = {
                                            darkScheme = !darkScheme
                                            AppPrefs.setDark(baseContext, darkScheme)
                                        },
                                        modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 32.dp).height(32.dp),
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 2.dp)
                                    ) {
                                        Text(if (darkScheme) "☀" else "🌙", fontSize = 16.sp)
                                    }
                                    TextButton(
                                        onClick = { homeScreen = "settings" },
                                        modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 32.dp).height(32.dp),
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 2.dp)
                                    ) {
                                        Text("\u2699", fontSize = 16.sp)
                                    }
                                    // Single compact language pill (owner
                                    // 0.8.4): "EN" while in Tamil mode
                                    // (tap to switch to English), "த"
                                    // while in English mode (tap to
                                    // switch to Tamil). One button frees
                                    // width so title + ?/theme/settings
                                    // never clip on narrow screens.
                                    TextButton(
                                        onClick = {
                                            val next = !tamil
                                            tamil = next
                                            AppPrefs.setTamil(baseContext, next)
                                        },
                                        modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 32.dp).height(32.dp).padding(end = 10.dp),
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            if (tamil) "EN" else "த",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                }
            ) { padding ->
                Column(Modifier.fillMaxSize().padding(padding)) {
                    val current = result
                    if (current == null && showSky) {
                        LiveSkyScreen(
                            state = skyState,
                            tamil = tamil,
                            dark = darkScheme,
                            onToggleDark = { darkScheme = !darkScheme },
                            onSetTamil = { tamil = it },
                            onOpenHoroscope = { showSky = false; homeScreen = null },
                            onOpenPanchangam = { showSky = false; homeScreen = "panchangam" },
                            onOpenPorutham = { showSky = false; homeScreen = "porutham" },
                            onOpenProfiles = { showSky = false; homeScreen = null },
                            onOpenChart = { date, time, place ->
                                // 1-tap bridge (owner 0.8.19): the chart for the
                                // exact sky date, time and place, opened at once.
                                appScope.launch {
                                    val zone = runCatching { ZoneId.of(place.zoneId) }
                                        .getOrDefault(ZoneId.of("Asia/Kolkata"))
                                    val label = if (tamil) "வான் காட்சி" else "Sky View"
                                    val chart = withContext(Dispatchers.Default) {
                                        runCatching {
                                            ChartEngine.calculate(
                                                baseContext,
                                                BirthInput(
                                                    label, LocalDateTime.of(date, time), zone,
                                                    place.lat, place.lon
                                                ),
                                                settings
                                            )
                                        }.getOrNull()
                                    } ?: return@launch
                                    result = chart
                                    showSky = false
                                }
                            }
                        )
                    } else if (current == null) {
                        when (homeScreen) {
                            "guide" -> UserGuideScreen(
                                tamil = tamil,
                                onBack = { homeScreen = null },
                                onAbout = { homeScreen = "about" }
                            )
                            "panchangam" -> PanchangamScreen(
                                tamil = tamil,
                                onBack = { homeScreen = null }
                            )
                            "porutham" -> PoruthamScreen(
                                tamil = tamil,
                                onBack = { homeScreen = null }
                            )
                            "hora" -> HoraScreen(
                                tamil = tamil,
                                onBack = { homeScreen = null }
                            )
                            "about" -> AboutScreen(
                                tamil = tamil,
                                onBack = { homeScreen = null }
                            )
                            "settings" -> SettingsScreen(
                                tamil = tamil,
                                initialSettings = settings,
                                onSave = { updated ->
                                    settings = updated
                                    AstrologySettings.save(baseContext, updated)
                                    Toast.makeText(baseContext, baseContext.getString(R.string.settings_saved_toast), Toast.LENGTH_SHORT).show()
                                },
                                onBack = { homeScreen = null },
                                onAbout = { homeScreen = "about" }
                            )
                            "muhurtham" -> MuhurthamScreen(
                                tamil = tamil,
                                settings = settings,
                                onBack = { homeScreen = null }
                            )
                            else -> BirthInputScreen(
                                tamil = tamil,
                                sharedText = sharedText,
                                onSharedConsumed = onSharedConsumed,
                                onCalculated = { chart ->
                                    editingProfile = null
                                    famousChart = null
                                    // New DOB (owner 0.8.5): if the
                                    // birth date/time differs from the
                                    // last calculated chart, show the
                                    // wisdom disclaimer over the chart.
                                    val birthKey = chart.input.localDateTime.toString()
                                    val prev = AppPrefs.lastCalculatedBirth(baseContext)
                                    AppPrefs.setLastCalculatedBirth(baseContext, birthKey)
                                    result = chart
                                    if (prev != null && prev != birthKey) {
                                        showDisclaimer = true
                                    }
                                },
                                onOpenPanchangam = { homeScreen = "panchangam" },
                                onOpenPorutham = { homeScreen = "porutham" },
                                onOpenHora = { homeScreen = "hora" },
                                onOpenMuhurtham = { homeScreen = "muhurtham" },
                                onOpenSky = { showSky = true },
                                settings = settings,
                                onOpenTodayForecast = { openToday = true },
                                onOpenSettings = { homeScreen = "settings" },
                                editing = editingProfile,
                                onStartEdit = { editingProfile = it },
                                onCancelEdit = { editingProfile = null },
                                onOpenFamous = { c -> openFamous(c) }
                            )
                        }
                    } else {
                        ChartResultScreen(
                            initialResult = current,
                            tamil = tamil,
                            dark = darkScheme,
                            settings = settings,
                            onBack = {
                                result = null
                                famousChart = null
                            },
                            famous = famousChart,
                            autoToday = openToday,
                            onTodayConsumed = { openToday = false },
                            btrSession = btrSessions.getOrPut(
                                ChartKey.of(
                                    current.input.name,
                                    current.input.localDateTime.toLocalDate().toString(),
                                    current.input.latitudeDeg,
                                    current.input.longitudeDeg
                                )
                            ) { BtrSession() },
                            onEdit = { p ->
                                editingProfile = p
                                result = null
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun appFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    focusedIndicatorColor = MaterialTheme.colorScheme.primary,
    unfocusedIndicatorColor = MaterialTheme.colorScheme.outline,
    focusedLabelColor = MaterialTheme.colorScheme.secondary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    cursorColor = MaterialTheme.colorScheme.primary
)

/**
 * Opens Google Maps (geo: intent) so the user can long-press the exact
 * birth spot and Share it back into RP Astrology (coords auto-fill).
 */
/** On-device OCR of a picked screenshot: reads the image text and
 * extracts the first coordinate pair (e.g. the "10.720346,77.876457" bar
 * in a Google Maps screenshot). Returns "lat, lon" text or null.
 * The ML Kit text-recognition model is bundled, so this works offline. */
private fun openInMaps(context: Context, query: String): Boolean {
    if (query.isBlank()) return false
    // safeStartActivity unwraps wrapper contexts (localized app
    // context is not an Activity) and adds FLAG_ACTIVITY_NEW_TASK
    // only when needed — raw startActivity from a wrapper throws.
    val flags = Intent.FLAG_ACTIVITY_NEW_TASK
    val geoUri = Uri.parse("geo:0,0?q=" + Uri.encode(query))
    val pinned = Intent(Intent.ACTION_VIEW, geoUri).apply {
        setPackage("com.google.android.apps.maps")
        addFlags(flags)
    }
    if (safeStartActivity(context, pinned)) return true
    val unpinned = Intent(Intent.ACTION_VIEW, geoUri).apply { addFlags(flags) }
    if (safeStartActivity(context, unpinned)) return true
    // No maps app handled the geo: intent: fall back to the Google
    // Maps web URL in the browser.
    val webUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(query))
    val web = Intent(Intent.ACTION_VIEW, webUri).apply { addFlags(flags) }
    return safeStartActivity(context, web)
}

private fun shareText(context: Context, subject: String, body: String) {
    // Start the chooser from the Activity itself, not the configuration
    // wrapper used for in-app language switching: some OEM launchers crash
    // on choosers started from a wrapper context (owner report: Share and
    // Export buttons closed the 0.3.0 candidate). Never crash on share:
    // fall back to copying the text to the clipboard.
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
    }
    val chooser = Intent.createChooser(send, subject)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val started = safeStartActivity(context, chooser)
    if (!started) {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText(subject, body))
        }
    }
}

private fun profileShareText(p: ChartProfile): String {
    val head = p.name.ifBlank { "${p.dateIso} ${p.timeHms}" }
    val ll = "${CoordinateParser.format(p.lat)}, ${CoordinateParser.format(p.lon)}"
    val llUrl = "${CoordinateParser.format(p.lat)},${CoordinateParser.format(p.lon)}"
    return "$head\n${p.dateIso} ${p.timeHms}\n${p.placeLabel}: $ll (${p.zoneId})\n" +
        "https://www.google.com/maps?q=$llUrl"
}

/** Compact quick-tool tile (0.8.23): icon + short label, low height. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeToolTile(
    icon: String,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier.height(58.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
        )
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 2.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(icon, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
            Text(
                label,
                fontSize = 10.5.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 2
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BirthInputScreen(
    tamil: Boolean,
    sharedText: String?,
    onSharedConsumed: () -> Unit,
    onCalculated: (ChartResult) -> Unit,
    onOpenPanchangam: () -> Unit = {},
    onOpenPorutham: () -> Unit = {},
    onOpenHora: () -> Unit = {},
    onOpenMuhurtham: () -> Unit = {},
    onOpenSky: () -> Unit = {},
    settings: AstrologySettings = AstrologySettings.DEFAULT,
    onOpenTodayForecast: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    /** Profile being edited in place (owner 0.8.22); null for a new chart. */
    editing: ChartProfile? = null,
    onStartEdit: (ChartProfile) -> Unit = {},
    onCancelEdit: () -> Unit = {},
    /** Opens a famous chart read-only; the birth form is left untouched (0.8.22). */
    onOpenFamous: (FamousCharts.FamousChart) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { ProfileStore(context) }
    val last = remember { AppPrefs.lastInput(context) }

    // Prefilled with a verification chart (Ramesh Prathap, 13-Aug-1981
    // 12:26:30, Pallapatti) on first run; afterwards the last-used inputs
    // are restored (Phase 3 persistence).
    var name by remember { mutableStateOf(last?.name ?: "") }
    var date by remember {
        mutableStateOf(
            last?.let { runCatching { LocalDate.parse(it.dateIso) }.getOrNull() }
                ?: LocalDate.of(1981, 8, 13)
        )
    }
    var time by remember {
        mutableStateOf(
            last?.let { runCatching { LocalTime.parse(it.timeHms) }.getOrNull() }
                ?: LocalTime.of(12, 26, 30)
        )
    }
    var latText by remember { mutableStateOf(last?.latText ?: "10.716667") }
    var lonText by remember { mutableStateOf(last?.lonText ?: "77.883333") }
    var zoneIdText by remember { mutableStateOf(last?.zoneId ?: "Asia/Kolkata") }
    var placeLabel by remember {
        mutableStateOf(
            last?.placeLabel?.takeIf { it.isNotBlank() }
                ?: if (tamil) "பள்ளப்பட்டி" else "Pallapatti"
        )
    }
    var selectedPlace by remember { mutableStateOf<Place?>(null) }
    var placeQuery by remember { mutableStateOf("") }
    var extendedTick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { PlaceAtlas.loadExtended(context) }
        extendedTick++
    }
    var pasteText by remember { mutableStateOf("") }
    // Advanced place section (0.8.23): Maps/manual coords collapsed by default.
    var advancedOpen by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    // Saved list tab (owner 0.8.22): My Profiles or read-only Famous Charts.
    var famousTab by remember { mutableStateOf(false) }

    // Edit mode (owner 0.8.22): prefill the whole birth form from the profile.
    LaunchedEffect(editing) {
        editing?.let { e ->
            name = e.name
            runCatching { date = LocalDate.parse(e.dateIso) }
            runCatching { time = LocalTime.parse(e.timeHms) }
            latText = CoordinateParser.format(e.lat)
            lonText = CoordinateParser.format(e.lon)
            zoneIdText = e.zoneId
            placeLabel = e.placeLabel
            selectedPlace = PlaceAtlas.byNameEn(e.placeLabel)
            error = null
            message = null
        }
    }

    val zone: ZoneId = remember(zoneIdText) {
        runCatching { ZoneId.of(zoneIdText) }.getOrDefault(ZoneId.of("Asia/Kolkata"))
    }
    val latVal = latText.toDoubleOrNull()?.takeIf { it in -90.0..90.0 }
    val lonVal = lonText.toDoubleOrNull()?.takeIf { it in -180.0..180.0 }
    // Shortcut chips = frequently used places (most recently picked
    // first); seeded with common Tamil Nadu towns on first run.
    var freqTick by remember { mutableStateOf(0) }
    val quickPlaces = remember(freqTick) { AppPrefs.frequentPlaces(context) }

    fun applyPlace(place: Place) {
        AppPrefs.recordFrequent(context, place)
        freqTick++
        latText = CoordinateParser.format(place.lat)
        lonText = CoordinateParser.format(place.lon)
        zoneIdText = place.zoneId
        placeLabel = place.name(tamil)
        selectedPlace = place
        placeQuery = ""
        error = null
        message = "${context.getString(R.string.coords_filled)}: " +
            "${CoordinateParser.format(place.lat)}, ${CoordinateParser.format(place.lon)} · $placeLabel"
    }

    var profiles by remember { mutableStateOf(store.load()) }
    // ★ Default Person changes (owner 0.8.8) recompose card + list.
    var defaultTick by remember { mutableStateOf(0) }
    // Refresh the saved list whenever we return from the SAF picker.
    val hostActivity = context as? androidx.activity.ComponentActivity
    DisposableEffect(hostActivity) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                profiles = store.load()
            }
        }
        hostActivity?.lifecycle?.addObserver(observer)
        onDispose { hostActivity?.lifecycle?.removeObserver(observer) }
    }
    var busy by remember { mutableStateOf(false) }

    fun applyPasted(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.startsWith("[")) {
            // JSON profile backup pasted back in.
            val imported = ProfileJson.decode(trimmed)
            if (imported.isEmpty()) {
                error = context.getString(R.string.coords_not_found)
                message = null
                return
            }
            val knownIds = profiles.map { it.id }.toSet()
            val stamp = System.currentTimeMillis()
            val fresh = imported.mapIndexed { idx, p ->
                if (p.id == 0L || p.id in knownIds) p.copy(id = stamp + idx) else p
            }
            profiles = profiles + fresh
            store.saveAll(profiles)
            message = "${context.getString(R.string.import_done)} (${fresh.size})"
            error = null
            return
        }
        val refPlace = PlaceAtlas.findByLooseName(trimmed)
        val coords = CoordinateParser.parse(
            trimmed,
            refPlace?.let { LatLon(it.lat, it.lon) }
        )
        if (coords == null) {
            val isShortLink = trimmed.contains("maps.app.goo.gl") || trimmed.contains("goo.gl/")
            error = context.getString(
                if (isShortLink) R.string.coords_short_link else R.string.coords_not_found
            )
            message = null
            return
        }
        latText = CoordinateParser.format(coords.lat)
        lonText = CoordinateParser.format(coords.lon)
        val near = PlaceAtlas.nearest(coords.lat, coords.lon)
        if (near != null) {
            zoneIdText = near.zoneId
            selectedPlace = near
        } else {
            zoneIdText = PlaceAtlas.inferZoneId(coords.lat, coords.lon).id
            selectedPlace = null
        }
        placeLabel = CoordinateParser.placeNameOf(trimmed)
            ?: near?.name(tamil)
            ?: context.getString(R.string.place_custom_maps)
        message = "${context.getString(R.string.coords_filled)}: " +
            "${CoordinateParser.formatPair(coords)} · $placeLabel · $zoneIdText"
        error = null
    }

    // Text shared from Google Maps (or another app) fills the boxes.
    LaunchedEffect(sharedText) {
        if (!sharedText.isNullOrBlank()) {
            pasteText = sharedText
            advancedOpen = true
            applyPasted(sharedText)
            onSharedConsumed()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Live Ruling Planets (Now) at the currently entered place.
        LiveRulingCard(tamil = tamil, lat = latVal, lon = lonVal, zone = zone)

        // Today's Forecast for the ★ Default Person (owner 0.8.8).
        TodayForecastCard(
            tamil = tamil,
            profiles = profiles,
            settings = settings,
            defaultTick = defaultTick,
            onOpenTodayForecast = onOpenTodayForecast,
            onOpenSettings = onOpenSettings,
            onSetDefault = { profile ->
                AppPrefs.setDefaultChartId(context, profile.id)
                defaultTick++
            }
        )

        // Compact quick-tools strip (0.8.23): five low tiles, one touch away.
        SectionHeader(stringResource(R.string.home_more_title))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HomeToolTile("♥", if (tamil) "பொருத்தம்" else "Porutham", Modifier.weight(1f), onOpenPorutham)
            HomeToolTile("☀", if (tamil) "ஹோரா" else "Hora", Modifier.weight(1f), onOpenHora)
            HomeToolTile("💍", if (tamil) "முகூர்த்தம்" else "Muhurtham", Modifier.weight(1f), onOpenMuhurtham)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HomeToolTile("☾", if (tamil) "பஞ்சாங்கம்" else "Panchangam", Modifier.weight(1f), onOpenPanchangam)
            HomeToolTile("✦", if (tamil) "நேரலை வானம்" else "Live Sky", Modifier.weight(1f), onOpenSky)
            // Third cell keeps the 3+2 grid visually balanced.
            Spacer(Modifier.weight(1f))
        }

        SectionHeader(stringResource(R.string.birth_details))

        // Name + Date/Time on one compact inline row (0.8.23).
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.your_name)) },
                modifier = Modifier.weight(1.05f),
                singleLine = true,
                colors = appFieldColors()
            )
            DateTimeButtons(
                date = date,
                time = time,
                tamil = tamil,
                onDate = { date = it },
                onTime = { time = it },
                modifier = Modifier.weight(1.5f),
                centerAction = { }
            )
        }

        Text(
            stringResource(R.string.place),
            color = MaterialTheme.colorScheme.secondary,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleSmall
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickPlaces.forEach { place ->
                FilterChip(
                    selected = selectedPlace == place,
                    onClick = { applyPlace(place) },
                    label = { Text(place.name(tamil)) }
                )
            }
        }
        TextField(
            value = placeQuery,
            onValueChange = { placeQuery = it },
            label = { Text(stringResource(R.string.search_place)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            colors = appFieldColors()
        )
        if (placeQuery.isNotBlank()) {
            remember(placeQuery, extendedTick) { PlaceAtlas.search(placeQuery, limit = 10) }
                .forEach { place ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .clickable { applyPlace(place) }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        place.name(tamil),
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${CoordinateParser.format(place.lat)}, ${CoordinateParser.format(place.lon)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Single-line selected-place + timezone summary (0.8.23).
        val offset = zone.rules.getOffset(date.atStartOfDay(zone).toInstant())
        val offAbs = kotlin.math.abs(offset.totalSeconds)
        val offText = "%s%02d:%02d".format(
            if (offset.totalSeconds < 0) "-" else "+",
            offAbs / 3600,
            (offAbs % 3600) / 60
        )
        Text(
            "📍 $placeLabel · $zoneIdText GMT$offText",
            color = MaterialTheme.colorScheme.secondary,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
        // Advanced place section: collapsed by default (0.8.23). All
        // manual Lat/Lon, paste and Maps behaviour is unchanged inside.
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { advancedOpen = !advancedOpen }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                (if (tamil) "மேம்பட்ட இடம் · Google Maps / ஆயத்தொலைவுகள்"
                else "Advanced · Google Maps / Coordinates") +
                    if (advancedOpen) " ▾" else " ▸",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f)
            )
        }
        if (advancedOpen) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextField(
                value = latText,
                onValueChange = { v ->
                    latText = v
                    val la = v.toDoubleOrNull()
                    val lo = lonText.toDoubleOrNull()
                    if (la != null && lo != null && la in -90.0..90.0 && lo in -180.0..180.0) {
                        selectedPlace = null
                        placeLabel = context.getString(R.string.custom_place)
                        zoneIdText = PlaceAtlas.inferZoneId(la, lo).id
                    }
                },
                label = { Text(stringResource(R.string.latitude)) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = appFieldColors()
            )
            TextField(
                value = lonText,
                onValueChange = { v ->
                    lonText = v
                    val la = latText.toDoubleOrNull()
                    val lo = v.toDoubleOrNull()
                    if (la != null && lo != null && la in -90.0..90.0 && lo in -180.0..180.0) {
                        selectedPlace = null
                        placeLabel = context.getString(R.string.custom_place)
                        zoneIdText = PlaceAtlas.inferZoneId(la, lo).id
                    }
                },
                label = { Text(stringResource(R.string.longitude)) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = appFieldColors()
            )
        }
        // Google Maps paste/share: coordinates fill the boxes above.
        Text(
            stringResource(R.string.paste_coords_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        TextField(
                value = pasteText,
                onValueChange = { pasteText = it },
                label = { Text(stringResource(R.string.place_coords)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                colors = appFieldColors()
            )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(modifier = Modifier.weight(1f).height(36.dp), colors = warmTonalButtonColors(), onClick = {
                val clipboard =
                    context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val clip = clipboard?.primaryClip
                    ?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)
                    ?.coerceToText(context)
                    ?.toString()
                if (!clip.isNullOrBlank()) {
                    pasteText = clip
                    applyPasted(clip)
                } else {
                    error = context.getString(R.string.coords_not_found)
                    message = null
                }
            }) {
                Text(stringResource(R.string.paste_button))
            }
            FilledTonalButton(modifier = Modifier.weight(1f).height(36.dp), colors = warmTonalButtonColors(), onClick = { applyPasted(pasteText) }) {
                Text(stringResource(R.string.apply_button))
            }
        }
        // Visual guide (owner request): a Google-Maps-style coordinate bar
        // teaching the user to copy the numbers at the top of Maps and
        // paste them above. Drawn natively — no bundled screenshot needed.
        Card(Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF3C4043))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "10.265094,77.9066973",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text("✕", color = Color.White)
                }
                Text(
                    stringResource(R.string.maps_coords_guide),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        OutlinedButton(
            onClick = {
                val la = latText.toDoubleOrNull()
                val lo = lonText.toDoubleOrNull()
                val query = if (la != null && lo != null && la in -90.0..90.0 && lo in -180.0..180.0) {
                    "$latText,$lonText"
                } else {
                    placeLabel
                }
                if (!openInMaps(context, query)) {
                    error = context.getString(R.string.maps_not_found)
                    message = null
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.maps_open_button))
        }
        Text(
            stringResource(R.string.maps_pick_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall
        )
        } // end advanced place section

        if (editing != null) {
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (tamil) "✏️ திருத்துகிறீர்கள்: ${editing.name.ifBlank { editing.placeLabel }}"
                        else "✏️ Editing: ${editing.name.ifBlank { editing.placeLabel }}",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall
                    )
                    TextButton(onClick = onCancelEdit) {
                        Text(if (tamil) "ரத்து" else "Cancel")
                    }
                }
            }
        }
        if (message != null) {
            Text(message!!, color = MaterialTheme.colorScheme.tertiary)
        }
        if (error != null) {
            Text(error!!, color = MaterialTheme.colorScheme.error)
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = {
                val lat = latText.toDoubleOrNull()
                val lon = lonText.toDoubleOrNull()
                if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
                    error = context.getString(R.string.error_check_input)
                    return@Button
                }
                val zoneId = runCatching { ZoneId.of(zoneIdText) }
                    .getOrDefault(ZoneId.of("Asia/Kolkata"))
                AppPrefs.saveLastInput(
                    context,
                    AppPrefs.LastInput(
                        name = name.trim(),
                        dateIso = date.toString(),
                        timeHms = "%02d:%02d:%02d".format(time.hour, time.minute, time.second),
                        latText = latText,
                        lonText = lonText,
                        placeLabel = placeLabel,
                        zoneId = zoneIdText
                    )
                )
                busy = true
                error = null
                scope.launch {
                    try {
                        val input = BirthInput(
                            name = name.trim(),
                            localDateTime = LocalDateTime.of(date, time),
                            zoneId = zoneId,
                            latitudeDeg = lat,
                            longitudeDeg = lon
                        )
                        val activeSettings = AstrologySettings.load(context)
                        val res = withContext(Dispatchers.IO) {
                            ChartEngine.calculate(context, input, activeSettings)
                        }
                        if (editing != null && editing.id > 0L) {
                            val edited = ChartProfile(
                                id = editing.id,
                                name = name.trim(),
                                dateIso = date.toString(),
                                timeHms = "%02d:%02d:%02d".format(time.hour, time.minute, time.second),
                                lat = lat,
                                lon = lon,
                                placeLabel = placeLabel,
                                zoneId = zoneIdText
                            )
                            withContext(Dispatchers.IO) { store.update(editing.id, edited) }
                            profiles = store.load()
                        }
                        busy = false
                        onCalculated(res)
                    } catch (e: UnsatisfiedLinkError) {
                        busy = false
                        error = context.getString(R.string.error_native)
                    } catch (e: ExceptionInInitializerError) {
                        busy = false
                        error = context.getString(R.string.error_native)
                    } catch (e: Exception) {
                        busy = false
                        error = context.getString(R.string.error_check_input)
                    }
                }
            },
            modifier = Modifier.weight(1.9f).height(48.dp),
            enabled = !busy
        ) {
            if (busy) {
                CircularProgressIndicator(Modifier.padding(end = 8.dp))
                Text(stringResource(R.string.calculating))
            } else {
                Text(stringResource(R.string.calculate))
            }
        }
            FilledTonalButton(
                onClick = {
                    val la = latText.toDoubleOrNull()
                    val lo = lonText.toDoubleOrNull()
                    if (la == null || lo == null || la !in -90.0..90.0 || lo !in -180.0..180.0) {
                        error = context.getString(R.string.error_check_input)
                        message = null
                        return@FilledTonalButton
                    }
                    val existingEdit = editing?.takeIf { it.id > 0L }
                    if (existingEdit != null) {
                        store.update(
                            existingEdit.id,
                            ChartProfile(
                                id = existingEdit.id,
                                name = name.trim(),
                                dateIso = date.toString(),
                                timeHms = "%02d:%02d:%02d".format(time.hour, time.minute, time.second),
                                lat = la,
                                lon = lo,
                                placeLabel = placeLabel,
                                zoneId = zoneIdText
                            )
                        )
                        profiles = store.load()
                    } else {
                        val profile = ChartProfile(
                            id = System.currentTimeMillis(),
                            name = name.trim(),
                            dateIso = date.toString(),
                            timeHms = "%02d:%02d:%02d".format(time.hour, time.minute, time.second),
                            lat = la,
                            lon = lo,
                            placeLabel = placeLabel,
                            zoneId = zoneIdText
                        )
                        profiles = profiles + profile
                        store.saveAll(profiles)
                    }
                    message = context.getString(R.string.profile_saved)
                    error = null
                },
                modifier = Modifier.weight(1f).height(48.dp), colors = warmTonalButtonColors()
            ) {
                Text(stringResource(R.string.save_profile))
            }
        }

        SectionHeader(stringResource(R.string.saved_profiles))
        // Compact JSON bar (0.8.23): export / import / share-backup in
        // one slim row here instead of a button stack in the form above.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilledTonalButton(
                onClick = {
                    // Crash fix (owner 0.8.0): the localized context
                    // is not an Activity — launching raw threw
                    // AndroidRuntimeException (NEW_TASK flag).
                    // safeStartActivity unwraps/flags as needed.
                    val ok = runCatching {
                        safeStartActivity(context, SafBridgeActivity.exportIntent(context))
                    }.getOrDefault(false)
                    if (!ok) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.json_open_failed),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                },
                modifier = Modifier.weight(1f).height(36.dp), colors = warmTonalButtonColors()
            ) {
                Text(stringResource(R.string.json_export), fontSize = 11.sp, maxLines = 1)
            }
            FilledTonalButton(
                onClick = {
                    val ok = runCatching {
                        safeStartActivity(context, SafBridgeActivity.importIntent(context))
                    }.getOrDefault(false)
                    if (!ok) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.json_open_failed),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                },
                modifier = Modifier.weight(1f).height(36.dp), colors = warmTonalButtonColors()
            ) {
                Text(stringResource(R.string.json_import), fontSize = 11.sp, maxLines = 1)
            }
            FilledTonalButton(
                onClick = {
                    // Duplicate-button cleanup (owner 0.8.0): this is
                    // now a clean Share-JSON action — writes the
                    // backup to an app-private cache file and shares
                    // it via FileProvider ACTION_SEND. Never crashes.
                    val ok = runCatching {
                        val dir = java.io.File(context.cacheDir, "horoscopes")
                        dir.mkdirs()
                        val file = java.io.File(dir, "rp_astrology_charts_backup.json")
                        file.writeText(
                            ProfileJson.encodeBackup(profiles, AstrologySettings.load(context)),
                            Charsets.UTF_8
                        )
                        val uri = androidx.core.content.FileProvider.getUriForFile(
                            context, context.packageName + ".fileprovider", file
                        )
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "application/json"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.app_name))
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        safeStartActivity(
                            context,
                            Intent.createChooser(send, context.getString(R.string.export_backup))
                        )
                    }.getOrDefault(false)
                    if (!ok) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.json_open_failed),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                },
                modifier = Modifier.weight(0.45f).height(36.dp), colors = warmTonalButtonColors(),
                enabled = profiles.isNotEmpty()
            ) {
                Text("↗", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = !famousTab,
                onClick = { famousTab = false },
                label = { Text(if (tamil) "என் ஜாதகங்கள்" else "My Profiles") }
            )
            FilterChip(
                selected = famousTab,
                onClick = { famousTab = true },
                label = { Text(if (tamil) "பிரபல ஜாதகங்கள்" else "Famous Charts") }
            )
        }
        if (famousTab) {
            FamousChartsPanel(
                tamil = tamil,
                onLoad = { c ->
                    // Persist the user's own form first so it is restored unchanged on Back.
                    AppPrefs.saveLastInput(
                        context,
                        AppPrefs.LastInput(
                            name = name.trim(),
                            dateIso = date.toString(),
                            timeHms = "%02d:%02d:%02d".format(time.hour, time.minute, time.second),
                            latText = latText,
                            lonText = lonText,
                            placeLabel = placeLabel,
                            zoneId = zoneIdText
                        )
                    )
                    onOpenFamous(c)
                }
            )
        } else if (profiles.isEmpty()) {
            Text(
                stringResource(R.string.no_profiles),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            profiles.forEach { p ->
                // Compact 2-line saved card (0.8.23): tap loads the chart
                // into the form; ★/✎/↗/✕ icon buttons on the right. No
                // raw lat/lon clutter.
                Card(
                    onClick = {
                        name = p.name
                        runCatching { date = LocalDate.parse(p.dateIso) }
                        runCatching { time = LocalTime.parse(p.timeHms) }
                        latText = CoordinateParser.format(p.lat)
                        lonText = CoordinateParser.format(p.lon)
                        zoneIdText = p.zoneId
                        placeLabel = p.placeLabel
                        selectedPlace = PlaceAtlas.byNameEn(p.placeLabel)
                        error = null
                        message = null
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                p.name.ifBlank { "${p.dateIso} ${p.timeHms}" },
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                if (p.placeLabel.isBlank()) {
                                    "${p.dateIso} ${p.timeHms}"
                                } else {
                                    "${p.dateIso} ${p.timeHms} · ${p.placeLabel}"
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                        val isDefaultNow = remember(p.id, defaultTick) {
                            AppPrefs.defaultChartId(context) == p.id
                        }
                        IconButton(
                            onClick = {
                                AppPrefs.setDefaultChartId(
                                    context, if (isDefaultNow) null else p.id
                                )
                                defaultTick++
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Text(
                                if (isDefaultNow) "★" else "☆",
                                fontSize = 18.sp,
                                color = if (isDefaultNow) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        IconButton(
                            onClick = { onStartEdit(p) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Text("✎", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                        IconButton(
                            onClick = {
                                sharePdfFile(
                                    context,
                                    context.getString(R.string.app_name),
                                    createProfilePdf(context, p, tamil),
                                    profileShareText(p)
                                )
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Text("↗", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                        IconButton(
                            onClick = {
                                if (AppPrefs.defaultChartId(context) == p.id) {
                                    AppPrefs.setDefaultChartId(context, null)
                                    defaultTick++
                                }
                                profiles = profiles.filterNot { it.id == p.id }
                                store.saveAll(profiles)
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Text(
                                "✕",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.about_engine),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            label,
            Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            maxLines = 1,
            softWrap = false
        )
        Text(
            value,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 13.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun ChartResultScreen(
    initialResult: ChartResult,
    tamil: Boolean,
    dark: Boolean,
    settings: AstrologySettings = AstrologySettings.DEFAULT,
    onBack: () -> Unit,
    /** Open straight on KP Brain Today's Full Prediction (owner 0.8.8). */
    autoToday: Boolean = false,
    onTodayConsumed: () -> Unit = {},
    /** BTR inputs/results for this chart, hoisted above the tabs (owner 0.8.19). */
    btrSession: BtrSession,
    /** Open this chart's birth form for in-place editing (owner 0.8.22). */
    onEdit: (ChartProfile) -> Unit = {},
    /** Non-null when this is a read-only famous chart (0.8.22). */
    famous: FamousCharts.FamousChart? = null
) {
    var result by remember(initialResult) { mutableStateOf(initialResult) }
    val context = LocalContext.current
    val chartKey = ChartKey.of(
        result.input.name,
        result.input.localDateTime.toLocalDate().toString(),
        result.input.latitudeDeg,
        result.input.longitudeDeg
    )
    // Load this chart's saved BTR events once; afterwards the session owns them.
    LaunchedEffect(chartKey) {
        val saved = withContext(Dispatchers.IO) {
            runCatching {
                ProfileStore(context).load().firstOrNull { it.chartKey == chartKey }?.btrEvents
            }.getOrNull().orEmpty()
        }
        btrSession.seed(saved)
    }
    var tab by remember {
        mutableStateOf(
            if (autoToday) {
                // KP Brain position in tabOrder below (tab id 15, last).
                13
            } else {
                // Positions in tabOrder (BTR=14 first): BTR 0, CuspalLinks 4, Aspects 8.
                when (settings.significatorView) {
                    SignificatorView.KP_AD -> 0
                    SignificatorView.BASKARAN -> 8
                    SignificatorView.DEVARAJ -> 4
                    SignificatorView.WEBJYOTISHI_AE -> 0
                }
            }
        )
    }
    var showSnapshot by remember { mutableStateOf(false) }
    var showAskAi by remember { mutableStateOf(false) }
    var poruthamStar by remember { mutableStateOf(-1) }
    var poruthamSign by remember { mutableStateOf(-1) }
    val scope = rememberCoroutineScope()

    // Display order (owner request 2026-12-26): Details first, then the
    // chart sections, Prediction (பலன்) last. Hora and Porutham are no
    // longer result tabs — both live on the home page (tiles + their own
    // windows, where male/female details are entered). Values are
    // original tab indices.
    // BTR first (owner 0.7.3): rectify the birth time before reading.
    val tabOrder = listOf(14, 0, 1, 2, 3, 4, 5, 6, 7, 9, 11, 12, 8, 15)
    val tabLabels = listOf(
        stringResource(R.string.tab_details),
        stringResource(R.string.tab_kundali),
        stringResource(R.string.tab_bhava),
        stringResource(R.string.tab_cuspal_links),
        stringResource(R.string.dasha),
        stringResource(R.string.tab_transit),
        stringResource(R.string.significators),
        stringResource(R.string.aspects),
        stringResource(R.string.tab_prediction),
        stringResource(R.string.tab_tarabalam),
        stringResource(R.string.tab_hora),
        stringResource(R.string.tab_ashtakavarga),
        stringResource(R.string.tab_shadbala),
        stringResource(R.string.tab_porutham),
        stringResource(R.string.btr_title),
        stringResource(R.string.tab_kp_brain)
    )

    val input = result.input
    val moon = result.moon
    val (balY, balM, balD) = Vimshottari.splitDays(result.dashaBalanceDays)
    val age = Period.between(input.localDateTime.toLocalDate(), LocalDate.now(input.zoneId))
    val nearestPlace = PlaceAtlas.nearest(input.latitudeDeg, input.longitudeDeg)
    val ascSign = Nakshatra.signIndexOf(result.ascendantSidereal)
    val ascStar = Nakshatra.starIndexOf(result.ascendantSidereal)
    val ascPada = Nakshatra.padaOf(result.ascendantSidereal)
    val llText = "${CoordinateParser.format(input.latitudeDeg)}, ${CoordinateParser.format(input.longitudeDeg)}"
    val bioText = buildString {
        append(input.name.ifBlank { formatLocalInput(input.localDateTime, tamil) })
        append("\n")
        append(formatLocalInput(input.localDateTime, tamil))
        append("\n")
        append(stringResource(R.string.lagna))
        append(": ${Names.sign(ascSign, tamil)} ${AstroMath.formatInSign(result.ascendantSidereal)} · ${Names.star(ascStar, tamil)}-$ascPada\n")
        append("${Graha.MOON.name(tamil)}: ${Names.sign(moon.signIndex, tamil)} · ${Names.star(moon.starIndex, tamil)}-${moon.pada}\n")
        append("${stringResource(R.string.dasha_balance)}: ${result.dashaBalanceLord.name(tamil)} — ${balY}y ${balM}m ${balD}d\n")
        append(
            "https://www.google.com/maps?q=" +
                "${CoordinateParser.format(input.latitudeDeg)},${CoordinateParser.format(input.longitudeDeg)}"
        )
    }

    fun shareCurrentPage() {
        val page = pageForTab(tabOrder[tab])
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                createPagePdf(context, input, result, tamil, page, poruthamStar, poruthamSign, dark, settings, java.time.Instant.now())
            }
            sharePdfFile(context, context.getString(R.string.app_name), file, bioText)
        }
    }

    fun shareAllPages() {
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                createAllPagesPdf(context, input, result, tamil, poruthamStar, poruthamSign, dark, settings, java.time.Instant.now())
            }
            sharePdfFile(context, context.getString(R.string.app_name), file, bioText)
        }
    }

    fun reportSaved(saved: String?) {
        Toast.makeText(
            context,
            saved?.let { context.getString(R.string.pdf_saved, it) }
                ?: context.getString(R.string.pdf_save_failed),
            Toast.LENGTH_LONG
        ).show()
    }

    fun saveCurrentPage() {
        val page = pageForTab(tabOrder[tab])
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                createPagePdf(context, input, result, tamil, page, poruthamStar, poruthamSign, dark, settings, java.time.Instant.now())
            }
            val saved = withContext(Dispatchers.IO) { savePdfToDownloads(context, file) }
            reportSaved(saved)
        }
    }

    fun saveAllPages() {
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                createAllPagesPdf(context, input, result, tamil, poruthamStar, poruthamSign, dark, settings, java.time.Instant.now())
            }
            val saved = withContext(Dispatchers.IO) { savePdfToDownloads(context, file) }
            reportSaved(saved)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("←") }
                if (famous == null) TextButton(onClick = {
                    val saved = ProfileStore(context).load().firstOrNull { it.chartKey == chartKey }
                    val lat = input.latitudeDeg
                    val lon = input.longitudeDeg
                    onEdit(
                        ChartProfile(
                            id = saved?.id ?: 0L,
                            name = input.name,
                            dateIso = input.localDateTime.toLocalDate().toString(),
                            timeHms = "%02d:%02d:%02d".format(
                                input.localDateTime.hour,
                                input.localDateTime.minute,
                                input.localDateTime.second
                            ),
                            lat = lat,
                            lon = lon,
                            placeLabel = saved?.placeLabel
                                ?: PlaceAtlas.nearest(lat, lon)?.name(tamil)
                                ?: CoordinateParser.format(lat) + ", " + CoordinateParser.format(lon),
                            zoneId = input.zoneId.id
                        )
                    )
                }) { Text("✏️", fontSize = 16.sp) }
                Column(Modifier.weight(1f)) {
                    Text(
                        input.name.ifBlank { formatLocalInput(input.localDateTime, tamil) },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    Text(
                        formatLocalInput(input.localDateTime, tamil),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
            if (famous != null) FamousReadOnlyBanner(tamil = tamil, chart = famous)
            // Compact action pills (owner 0.8.8): 36dp tall, 11sp text,
            // with the KP Brain pill jumping straight to the KP Brain tab.
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = { saveAllPages() },
                    modifier = Modifier.weight(1f).height(36.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 0.dp)
                ) {
                    Text(
                        stringResource(R.string.save),
                        fontSize = 11.sp, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
                OutlinedButton(
                    onClick = { shareAllPages() },
                    modifier = Modifier.weight(1f).height(36.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 0.dp)
                ) {
                    Text(
                        stringResource(R.string.share_all_short),
                        fontSize = 11.sp, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
                OutlinedButton(
                    onClick = { tab = tabOrder.indexOf(15) },
                    modifier = Modifier.weight(1f).height(36.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 0.dp)
                ) {
                    Text(
                        stringResource(R.string.tab_kp_brain),
                        fontSize = 11.sp, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
                OutlinedButton(
                    onClick = { showAskAi = true },
                    modifier = Modifier.weight(1f).height(36.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 0.dp)
                ) {
                    Text(
                        stringResource(R.string.ask_ai),
                        fontSize = 11.sp, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }

        val resultScrollState = rememberScrollState()
        ScrollableTabRow(
            selectedTabIndex = tab,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            tabOrder.map { tabLabels[it] }.forEachIndexed { i, label ->
                Tab(
                    selected = tab == i,
                    onClick = { tab = i }
                ) {
                    Text(
                        label,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        fontWeight = if (tab == i) FontWeight.Bold else FontWeight.Normal,
                        color = if (tab == i) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(resultScrollState)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (tabOrder[tab]) {
                0 -> {
                    SectionHeader(stringResource(R.string.tab_details))
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            MetaRow(
                                stringResource(R.string.your_name),
                                input.name.ifBlank { "–" }
                            )
                            MetaRow(
                                stringResource(R.string.place),
                                nearestPlace?.name(tamil) ?: llText
                            )
                            MetaRow(stringResource(R.string.place_coords), llText)
                            MetaRow(
                                stringResource(R.string.timezone),
                                "${input.zoneId.id} · ${MetaRowOffset(result)}"
                            )
                            MetaRow(
                                stringResource(R.string.ayanamsa),
                                AstroMath.formatDms(result.ayanamsaDeg)
                            )
                            MetaRow(
                                stringResource(R.string.dasha_balance),
                                "${result.dashaBalanceLord.name(tamil)} — ${balY}y ${balM}m ${balD}d"
                            )
                            MetaRow(
                                stringResource(R.string.age),
                                "${age.years}y ${age.months}m ${age.days}d"
                            )
                            LagnaLine(result, tamil)
                        }
                    }
                    SectionHeader(stringResource(R.string.panchangam_title))
                    PanchangamSection(result, tamil)
                    SectionHeader(stringResource(R.string.monthly_good_days))
                    MonthlyGoodDaysSection(
                        tamil = tamil,
                        settings = settings,
                        place = Place(
                            nameEn = input.name.ifBlank { "Birth place" },
                            nameTa = input.name.ifBlank { "பிறப்பிடம்" },
                            lat = input.latitudeDeg,
                            lon = input.longitudeDeg,
                            zoneId = input.zoneId.id
                        ),
                        native = result
                    )
                }
                1 -> {
                    SectionHeader(stringResource(R.string.rashi_chart))
                    SouthIndianChart(result, tamil, Names.vargaCenter(1, tamil))
                    SectionHeader(stringResource(R.string.vargas_title))
                    VargaSection(result, tamil)
                    SectionHeader(stringResource(R.string.planets))
                    PlanetRows(result, tamil)
                }
                2 -> {
                    SectionHeader(stringResource(R.string.kp_bhava_chart))
                    BirthRulingSection(result, tamil)
                    KpBhavaWheel(result, tamil)
                    CuspGrid(result, tamil)
                }
                3 -> {
                    SectionHeader(stringResource(R.string.tab_cuspal_links))
                    CuspalLinksSection(result, tamil)
                }
                4 -> {
                    SectionHeader(stringResource(R.string.dasha))
                    DashaSection(result, tamil, settings)
                    OutlinedButton(
                        onClick = { showSnapshot = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.check_any_date))
                    }
                }
                5 -> {
                    SectionHeader(stringResource(R.string.tab_transit))
                    TransitSection(result, tamil)
                }
                6 -> {
                    SectionHeader(stringResource(R.string.significators))
                    SignificatorsSection(result, tamil)
                }
                7 -> {
                    SectionHeader(stringResource(R.string.aspects))
                    AspectsSection(result, tamil)
                }
                8 -> {
                    SectionHeader(stringResource(R.string.tab_prediction))
                    PredictionSection(result, tamil)
                }
                9 -> {
                    SectionHeader(stringResource(R.string.tab_tarabalam))
                    TarabalamSection(result, tamil)
                }
                11 -> {
                    SectionHeader(stringResource(R.string.tab_ashtakavarga))
                    AshtakavargaSection(result, tamil)
                }
                12 -> {
                    SectionHeader(stringResource(R.string.tab_shadbala))
                    ShadbalaSection(result, tamil)
                }
                14 -> {
                    SectionHeader(stringResource(R.string.btr_title))
                    BtrScreen(
                        result = result,
                        tamil = tamil,
                        settings = settings,
                        onRecalculate = { newResult -> result = newResult },
                        readOnly = famous != null,
                        session = btrSession,
                        onEventsChanged = { events ->
                            if (famous != null) return@BtrScreen
                            // Save on the matching profile, if this chart is saved.
                            scope.launch(Dispatchers.IO) {
                                val store = ProfileStore(context)
                                val all = store.load()
                                if (all.any { it.chartKey == chartKey }) {
                                    store.saveAll(
                                        all.map { p ->
                                            if (p.chartKey == chartKey) p.copy(btrEvents = events) else p
                                        }
                                    )
                                }
                            }
                        }
                    )
                }
                15 -> {
                    SectionHeader(stringResource(R.string.tab_kp_brain))
                    KpBrainScreen(
                        result = result,
                        tamil = tamil,
                        settings = settings,
                        scrollState = resultScrollState,
                        initialQuestionId = if (autoToday) "today_forecast" else null,
                        onInitialConsumed = onTodayConsumed
                    )
                }
            }

            Button(onClick = { shareAllPages() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.share_all_pages))
            }
            OutlinedButton(onClick = { shareCurrentPage() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.share_page))
            }
            OutlinedButton(onClick = { saveAllPages() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.save_all_pages))
            }
            OutlinedButton(onClick = { saveCurrentPage() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.save_page))
            }

            OutlinedButton(
                onClick = { tab = tabOrder.indexOf(15) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("🧠 " + stringResource(R.string.tab_kp_brain))
            }

            OutlinedButton(
                onClick = { showAskAi = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.ask_ai))
            }

            Text(
                stringResource(R.string.about_engine),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }

    if (showSnapshot) {
        DateSnapshotSheet(
            result = result,
            tamil = tamil,
            settings = settings,
            onDismiss = { showSnapshot = false }
        )
    }
    if (showAskAi) {
        AskAiSheet(
            result = result,
            tamil = tamil,
            settings = settings,
            onDismiss = { showAskAi = false }
        )
    }
}

/** "GMT+05:30" for the chart's zone at the chart date. */
private fun MetaRowOffset(result: ChartResult): String {
    val zone = result.input.zoneId
    val off = zone.rules.getOffset(result.input.localDateTime.atZone(zone).toInstant())
    val offAbs = kotlin.math.abs(off.totalSeconds)
    return "GMT%s%02d:%02d".format(
        if (off.totalSeconds < 0) "-" else "+",
        offAbs / 3600,
        (offAbs % 3600) / 60
    )
}
