package com.universalrp.cleansweep.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BatteryFull
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.mutableStateOf
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.universalrp.cleansweep.MainViewModel
import com.universalrp.cleansweep.InsightsTab
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import com.universalrp.cleansweep.Screen
import com.universalrp.cleansweep.UiState
import com.universalrp.cleansweep.data.formatBytes
import com.universalrp.cleansweep.data.formatUptime
import com.universalrp.cleansweep.data.JunkKind
import com.universalrp.cleansweep.data.AppLang
import com.universalrp.cleansweep.data.Lang
import com.universalrp.cleansweep.data.tr
import com.universalrp.cleansweep.ui.theme.AccentCyan
import com.universalrp.cleansweep.ui.theme.DangerRed
import com.universalrp.cleansweep.ui.theme.AccentViolet
import com.universalrp.cleansweep.ui.theme.GoodGreen
import com.universalrp.cleansweep.ui.theme.OutlineC
import com.universalrp.cleansweep.ui.theme.SurfaceC
import com.universalrp.cleansweep.ui.theme.SurfaceHigh
import com.universalrp.cleansweep.ui.theme.TextPrimary
import com.universalrp.cleansweep.ui.theme.TextSecondary
import com.universalrp.cleansweep.ui.theme.WarnAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Compact screens and large text get two rows instead of overlapping small targets. */
@Composable
internal fun HomeHeader(
    voiceOn: Boolean,
    onOpenMenu: () -> Unit,
    onLanguage: () -> Unit,
    onGuide: () -> Unit,
    onVoice: () -> Unit,
    onVolume: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth().padding(
        start = HomeLayoutPolicy.SCREEN_HORIZONTAL_DP.dp,
        end = HomeLayoutPolicy.HEADER_TRAILING_DP.dp,
        top = HomeLayoutPolicy.HEADER_VERTICAL_DP.dp,
        bottom = HomeLayoutPolicy.HEADER_VERTICAL_DP.dp,
    )) {
        val compact = maxWidth < 360.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f
        @Composable fun menuAndTitle() {
            IconButton(onClick = onOpenMenu, modifier = Modifier.size(HomeLayoutPolicy.MIN_CONTROL_DP.dp)) {
                Icon(Icons.Outlined.Menu, contentDescription = tr("Menu"), tint = AccentCyan, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(8.dp))
        }
        @Composable fun actions() {
            val languageAction = if (Lang.isTamil) tr("Switch to English") else tr("Switch to Tamil")
            TextButton(onClick = onLanguage, modifier = Modifier.size(HomeLayoutPolicy.MIN_CONTROL_DP.dp)
                .semantics { contentDescription = languageAction }, contentPadding = PaddingValues(0.dp)) {
                Text(if (Lang.isTamil) "EN" else "த", color = AccentCyan, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            }
            IconButton(onClick = onGuide, modifier = Modifier.size(HomeLayoutPolicy.MIN_CONTROL_DP.dp)) {
                Icon(Icons.Outlined.MenuBook, contentDescription = tr("Guide"), tint = AccentCyan, modifier = Modifier.size(19.dp))
            }
            Box(
                modifier = Modifier.size(HomeLayoutPolicy.MIN_CONTROL_DP.dp)
                    .semantics(mergeDescendants = true) {
                        role = Role.Switch
                        stateDescription = if (voiceOn) tr("On") else tr("Off")
                        onClick { onVoice(); true }
                        onLongClick { onVolume(); true }
                    }
                    .pointerInput(voiceOn) { detectTapGestures(onTap = { onVoice() }, onLongPress = { onVolume() }) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (voiceOn) Icons.Outlined.VolumeUp else Icons.Outlined.VolumeOff,
                    contentDescription = if (voiceOn) tr("Voice announcements on. Tap to turn off") else tr("Voice announcements off. Tap to turn on"),
                    tint = if (voiceOn) AccentCyan else TextSecondary, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onSettings, modifier = Modifier.size(HomeLayoutPolicy.MIN_CONTROL_DP.dp)) {
                Icon(Icons.Outlined.Settings, contentDescription = tr("Settings"), tint = TextSecondary, modifier = Modifier.size(20.dp))
            }
        }
        if (compact) {
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    menuAndTitle()
                    Text(tr(Lang.appName()), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) { actions() }
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                menuAndTitle()
                Text(tr(Lang.appName()), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                actions()
            }
        }
    }
}

@Composable
fun HomeScreen(
    state: UiState,
    vm: MainViewModel,
    listState: LazyListState,
    onOpenMenu: () -> Unit = {},
) {
    // 2.52 — which Home sections are open. Saved, so a rotation or a trip to another screen
    // does not collapse what the user just opened.
    var cleaningOpen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var phoneOpen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var helpOpen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var moreToolsOpen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var showVolume by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val owner = LocalLifecycleOwner.current
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.DisposableEffect(context) {
        val clockReceiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, intent: android.content.Intent?) {
                vm.expireNewsForLocalDay(); vm.loadTamilInfoStrip()
            }
        }
        val filter = android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_DATE_CHANGED)
            addAction(android.content.Intent.ACTION_TIME_CHANGED)
            addAction(android.content.Intent.ACTION_TIMEZONE_CHANGED)
        }
        val registered = runCatching { context.applicationContext.registerReceiver(clockReceiver, filter) }.isSuccess
        onDispose { if (registered) runCatching { context.applicationContext.unregisterReceiver(clockReceiver) } }
    }
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var newsTick = 0
            while (isActive) {
                vm.refreshDashboardReadings()
                vm.expireNewsForLocalDay()
                if (newsTick++ % 4 == 0) { vm.loadTamilInfoStrip(); vm.loadMobile() }
                delay(15_000)
            }
        }
    }
    LaunchedEffect(state.usageAccess) {
        if (state.usageAccess && System.currentTimeMillis() - state.appCachesReadAtMs > 5 * 60_000L) vm.loadAppCaches()
    }
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        HomeHeader(
            voiceOn = state.voiceOn,
            onOpenMenu = onOpenMenu,
            onLanguage = { vm.setLanguage(if (Lang.isTamil) AppLang.EN else AppLang.TA) },
            onGuide = { vm.navigate(Screen.GUIDE) },
            onVoice = { vm.setVoiceOn(!state.voiceOn) },
            onVolume = { showVolume = true },
            onSettings = { vm.navigate(Screen.SETTINGS) },
        )

        // 2.95 — the running/glowing LED sweep that sat above the news card is gone: it repainted
        // every frame for decoration and was the heaviest thing on Home. A plain static rule keeps
        // the same spacing and the same visual separation, with no animation at all.
        HorizontalDivider(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HomeLayoutPolicy.SCREEN_HORIZONTAL_DP.dp),
            thickness = 1.dp,
            color = OutlineC,
        )

        if (state.tamilInfoVisible && !state.simpleMode) {
            TamilInfoStrip(
                items = state.tamilInfoItems,
                shown = state.newsShown,
                loading = state.newsLoading,
                outcome = state.newsOutcome,
                onShown = { vm.markNewsShown(it) },
                isPaused = state.tamilInfoPaused,
                onTogglePause = { vm.toggleTamilInfoPause() },
                onHide = { vm.toggleTamilInfoVisibility() },
                onRefresh = { vm.loadTamilInfoStrip(force = true) },
                startupPending = state.newsStartupPending,
                onSpeak = { text -> vm.speakTamilText(text) },
                onReadTopNews = { vm.readTodaysNewsNow() },
                onStopSpeaking = { vm.stopSpeakingNow() },
                newsVoiceBusy = state.newsVoiceBusy,
                voiceSpeaking = state.voiceSpeaking,
                newsReplayAvailable = state.newsReplayAvailable,
                onReplayNews = { vm.replayTodaysNewsNow() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = HomeLayoutPolicy.SCREEN_HORIZONTAL_DP.dp,
                        vertical = HomeLayoutPolicy.HEADER_VERTICAL_DP.dp,
                    ),
            )
        }

        // v2.58: Compact mini floating rain / storm / spinning cyclone strip right near Live News
        // ONLY when rain (~30 min), heavy downpour, or cyclone warning is active (or previewed).
        val miniWeatherSeverity = state.weather.previewSeverity
            ?: if (state.weather.enabled) state.weather.severity else com.universalrp.weather.WeatherSeverity.CLEAR_OR_NORMAL
        // Only the visible rain banner needs a periodic clock; it must not keep showing
        // an old "in 30 minutes" as if no time had passed.
        var weatherClockMs by androidx.compose.runtime.remember { mutableStateOf(System.currentTimeMillis()) }
        androidx.compose.runtime.LaunchedEffect(miniWeatherSeverity, state.weather.lastCheckedAtMs) {
            weatherClockMs = System.currentTimeMillis()
            while (miniWeatherSeverity == com.universalrp.weather.WeatherSeverity.RAIN_SOON) {
                kotlinx.coroutines.delay(60_000L)
                weatherClockMs = System.currentTimeMillis()
            }
        }
        val isWeatherPreview = state.weather.previewSeverity != null
        val rainMinutes = if (isWeatherPreview) state.weather.minutesUntilRain else
            com.universalrp.cleansweep.data.WeatherPresentationPolicy.remainingMinutes(state.weather.minutesUntilRain, state.weather.lastCheckedAtMs, weatherClockMs)
        val weatherStoreId = if (state.weather.savedPlaceName.isNotBlank()) com.universalrp.cleansweep.data.SimpleWeatherStore.HOME else com.universalrp.cleansweep.data.SimpleWeatherStore.GPS
        val latestForecast = if (miniWeatherSeverity != com.universalrp.weather.WeatherSeverity.CLEAR_OR_NORMAL && !isWeatherPreview)
            com.universalrp.cleansweep.data.SimpleWeatherStore.read(androidx.compose.ui.platform.LocalContext.current, weatherStoreId)?.snapshot else null
        com.universalrp.weather.WeatherMiniAlertBanner(
            severity = miniWeatherSeverity,
            placeName = state.weather.activePlaceName.ifBlank { state.weather.savedPlaceName },
            minutesUntilRain = rainMinutes,
            tamil = Lang.isTamil,
            isPreview = isWeatherPreview,
            isStale = !isWeatherPreview && (!com.universalrp.cleansweep.data.WeatherPresentationPolicy.matchesSnapshot(latestForecast, state.weather.lastCheckedAtMs) ||
                com.universalrp.cleansweep.data.WeatherPresentationPolicy.forecastIsOlder(
                    if (miniWeatherSeverity == com.universalrp.weather.WeatherSeverity.RAIN_SOON) state.weather.minutesUntilRain else null,
                    state.weather.lastCheckedAtMs, weatherClockMs)),
            onClick = {
                vm.refreshWeatherUiState()
                vm.navigate(Screen.WEATHER)
            },
            onDismissPreview = { vm.dismissWeatherPreviewAnimation() },
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = HomeLayoutPolicy.SCREEN_HORIZONTAL_DP.dp,
                    vertical = 3.dp,
                ),
        )

        if (showVolume) AnnouncementVolumeDialog { showVolume = false }

        LazyColumn(
            state = listState,
            // 2.42: the top inset used to be missing, so the first card was drawn flush
            // against the header and the LED strip — the clipping the owner reported. The
            // card gap is now the same 16 dp as the screen edge, on one scale.
            contentPadding = PaddingValues(
                start = HomeLayoutPolicy.SCREEN_HORIZONTAL_DP.dp,
                top = HomeLayoutPolicy.LIST_TOP_DP.dp,
                end = HomeLayoutPolicy.SCREEN_HORIZONTAL_DP.dp,
                bottom = HomeLayoutPolicy.LIST_BOTTOM_DP.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(HomeLayoutPolicy.CARD_GAP_DP.dp),
        ) {
            // Every section is keyed, so the restored scroll position still points at the
            // same card when a conditional card (setup prompt, health, last clean) appears
            // or disappears between visits.
            // Keep an empty permission summary out of the LazyColumn spacing rhythm.

            // 2.52 — the first screen now answers three questions and nothing else: what the
            // phone has, the one action that frees space, and the plan. Everything else is
            // grouped into tap-to-open sections below, so the page is short until asked.
            item(key = "hero") {
                Column {
                    HomePermissionSummary(state, vm)
                    HomeHeroCard(state, vm)
                }
            }

            if (state.simpleMode) {
                state.health?.let { health ->
                    item(key = "health_simple") { HealthSummaryCard(health) }
                }
            }

            item(key = "mobile_data_window") { HomeMobileDataCard(state, vm) }

            item(key = "weather_alert") { HomeWeatherAlertCard(state, vm) }



            item(key = "group_cleaning") {
                HomeSectionHeader(
                    icon = Icons.Outlined.DeleteSweep,
                    title = tr("Cleaning tools"),
                    summary = tr("Readings, temp junk, thumbnails, APKs, duplicates"),
                    expanded = cleaningOpen,
                    onToggle = { cleaningOpen = !cleaningOpen },
                )
            }
            if (cleaningOpen) {
                item(key = "storage") { LiveGuardMetricsMatrix(state, vm) }
                item(key = "tiles") { QuickCleaningTiles(vm) }
            }

            if (!state.simpleMode) {
            item(key = "group_phone") {
                HomeSectionHeader(
                    icon = Icons.Outlined.BatteryFull,
                    title = tr("Phone, network & security"),
                    summary = tr("Battery, heat, signal, permission review"),
                    expanded = phoneOpen,
                    onToggle = { phoneOpen = !phoneOpen },
                )
            }
            if (phoneOpen) {
                state.health?.let { health ->
                    item(key = "health") { HealthSummaryCard(health) }
                }
                item(key = "status_pill_controls") { StatusPillHomeControls(state, vm) }
                item(key = "history_tools") { InsightsShortcut(vm) }
                item(key = "quick") { HomeQuickGrid(state, vm) }
            }
            }

            if (!state.simpleMode) {
            item(key = "group_help") {
                HomeSectionHeader(
                    icon = Icons.Outlined.SmartToy,
                    title = tr("Assistant & setup"),
                    summary = tr("Ask the assistant, review what Live Guard may do"),
                    expanded = helpOpen,
                    onToggle = { helpOpen = !helpOpen },
                )
            }
            if (helpOpen) {
                item(key = "assistant") { AssistantCard(state, vm) }
                item(key = "reviewed_feature_setup") { FeatureSetupHomeCard(state, vm) }
            }
            }

            if (state.simpleMode) {
                item(key = "group_more_tools") {
                    HomeSectionHeader(
                        icon = Icons.Outlined.Apps,
                        title = tr("More Tools"),
                        summary = tr("News, assistant, security check and advanced tools"),
                        expanded = moreToolsOpen,
                        onToggle = { moreToolsOpen = !moreToolsOpen },
                    )
                }
                if (moreToolsOpen) {
                    if (state.tamilInfoVisible) {
                        item(key = "more_news") {
                            TamilInfoStrip(
                                items = state.tamilInfoItems,
                                shown = state.newsShown,
                                loading = state.newsLoading,
                                outcome = state.newsOutcome,
                                onShown = { vm.markNewsShown(it) },
                                isPaused = state.tamilInfoPaused,
                                onTogglePause = { vm.toggleTamilInfoPause() },
                                onHide = { vm.toggleTamilInfoVisibility() },
                                onRefresh = { vm.loadTamilInfoStrip(force = true) },
                                startupPending = state.newsStartupPending,
                                onSpeak = { text -> vm.speakTamilText(text) },
                                onReadTopNews = { vm.readTodaysNewsNow() },
                                onStopSpeaking = { vm.stopSpeakingNow() },
                                newsVoiceBusy = state.newsVoiceBusy,
                                voiceSpeaking = state.voiceSpeaking,
                                newsReplayAvailable = state.newsReplayAvailable,
                                onReplayNews = { vm.replayTodaysNewsNow() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = HomeLayoutPolicy.SCREEN_HORIZONTAL_DP.dp,
                                        vertical = HomeLayoutPolicy.HEADER_VERTICAL_DP.dp,
                                    ),
                            )
                        }
                    }
                    item(key = "more_status_pill_controls") { StatusPillHomeControls(state, vm) }
                    item(key = "more_history_tools") { InsightsShortcut(vm) }
                    item(key = "more_quick") { HomeQuickGrid(state, vm) }
                    item(key = "more_assistant") { AssistantCard(state, vm) }
                    item(key = "more_reviewed_feature_setup") { FeatureSetupHomeCard(state, vm) }
                }
            }
        }
    }
}

/**
 * 2.53 — the assistant on Home is a small symbol, as the owner asked.
 *
 * It used to be a full card: a 40 dp gradient tile, an ONLINE AI badge, a hint line and a text
 * field with its own Ask button — a second, half-finished assistant inside the home list. The
 * owner wants one tap that opens the assistant window proper. So this row is now an icon, a
 * one-line label and a chevron; the question box, the engine label and the badge all live on the
 * assistant screen, where answers are actually read.
 */
@Composable
private fun AssistantCard(state: UiState, vm: MainViewModel) {
    val online = state.assistantOnline && state.aiConfig.ready
    PanelCard(
        Modifier
            .fillMaxWidth()
            .clickable { vm.openAssistant() },
        color = SurfaceHigh,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Brush.linearGradient(listOf(AccentCyan, AccentViolet))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.SmartToy,
                    contentDescription = tr("Assistant"),
                    tint = TextPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    tr("Assistant"),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (online) state.aiEngineLabel else tr("Answers on this phone"),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                )
            }
            Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SetupCard(vm: MainViewModel) {
    PanelCard(
        Modifier
            .fillMaxWidth()
            .border(1.dp, WarnAmber.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
    ) {
        Column(Modifier.padding(HomeLayoutPolicy.CARD_PADDING_DP.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Warning, contentDescription = null, tint = WarnAmber)
                Spacer(Modifier.width(10.dp))
                Text(tr("Storage access needed"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                watchWords("Live Guard needs All files access to scan for junk, duplicates and empty folders. Find Live Guard on the next screen to allow it.",
                    "தேவையற்றவை, நகல்கள், காலி கோப்புறைகளை ஆய்வு செய்ய Live Guard-க்கு அனைத்து கோப்பு அணுகலும் தேவை. அடுத்த திரையில் Live Guard-ஐத் தேர்ந்தெடுத்து அனுமதிக்கவும்."),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
            Spacer(Modifier.height(12.dp))
            GradientButton(
                text = tr("Allow storage access"),
                icon = Icons.Outlined.Settings,
                onClick = { vm.requestAllFilesAccess() },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun StorageCard(state: UiState) {
    val storage = state.storage
    val freeRam = state.health?.device?.availableRamBytes
    PanelCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(contentAlignment = Alignment.Center) {
                StorageGauge(
                    usedFraction = storage?.usedFraction ?: 0f,
                    modifier = Modifier.size(150.dp),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        storage?.free?.formatBytes() ?: "—",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AccentCyan,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        "free storage",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                    if (freeRam != null && freeRam > 0L) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "${freeRam.formatBytes()} RAM",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = GoodGreen,
                        )
                    }
                }
            }
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f)) {
                StorageRow("Total", storage?.total?.formatBytes() ?: "—")
                Spacer(Modifier.height(8.dp))
                StorageRow("Used", storage?.used?.formatBytes() ?: "—")
                Spacer(Modifier.height(8.dp))
                StorageRow("Free", storage?.free?.formatBytes() ?: "—")
                Spacer(Modifier.height(12.dp))
                val pct = ((storage?.usedFraction ?: 0f) * 100).toInt()
                Text(
                    "$pct% of storage used",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (pct > 90) WarnAmber else TextSecondary,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                // 2.42: the authority, not the state mirror — the owner's phone-age estimate
                // stays exactly where it is, only the language it is written in is unified.
                val isTa = Lang.isTamil
                val phoneAge = state.phoneAge
                Text(
                    (if (isTa) "போன் வயது: " else "Est. phone age: ") + (phoneAge?.displayString(isTa) ?: tr("Calculating age estimate…")),
                    style = MaterialTheme.typography.labelSmall,
                    color = AccentCyan,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun StorageRow(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            modifier = Modifier.width(48.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun QuickCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SurfaceHighCard(modifier.clickable(onClick = onClick)) {
        Column(Modifier.padding(HomeLayoutPolicy.CARD_PADDING_DP.dp)) {
            Icon(icon, contentDescription = null, tint = AccentCyan)
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun SurfaceHighCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    androidx.compose.material3.Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = SurfaceHigh,
    ) {
        content()
    }
}

@Composable
fun TamilInfoStrip(
    items: List<com.universalrp.cleansweep.data.NewsHeadline>,
    shown: Set<String>, loading: Boolean,
    outcome: com.universalrp.cleansweep.data.TamilInfoStripRepo.Outcome,
    onShown: (String) -> Unit,
    isPaused: Boolean, onTogglePause: () -> Unit, onHide: () -> Unit,
    onRefresh: () -> Unit, onSpeak: (String) -> Unit,
    onReadTopNews: () -> Unit = {},
    onStopSpeaking: () -> Unit = {},
    newsVoiceBusy: Boolean = false,
    voiceSpeaking: Boolean = false,
    /** v3.23 — today's bulletin already spoke stories that can be heard again. */
    newsReplayAvailable: Boolean = false,
    onReplayNews: () -> Unit = {},
    /** 2.95: the opening minute holds the saved headlines and starts no feed fetch. */
    startupPending: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var currentKey by remember { mutableStateOf<String?>(null) }
    var showHeadlines by remember { mutableStateOf(false) }
    val latestShown by androidx.compose.runtime.rememberUpdatedState(shown)
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    androidx.compose.runtime.LaunchedEffect(items) {
        if (currentKey == null || items.none { it.key == currentKey })
            currentKey = com.universalrp.cleansweep.data.NewsPolicy.nextUnseen(items, latestShown)?.key
    }
    androidx.compose.runtime.LaunchedEffect(currentKey) { currentKey?.let(onShown) }
    androidx.compose.runtime.LaunchedEffect(currentKey, isPaused) {
        if (currentKey != null && !isPaused) {
            delay(12_000)
            currentKey = com.universalrp.cleansweep.data.NewsPolicy.nextUnseen(items, latestShown)?.key
        }
    }
    val headline = items.firstOrNull { it.key == currentKey }
    val empty = when {
        loading && items.isEmpty() -> "Fetching today's headlines…"
        startupPending && items.isEmpty() -> "Saved headlines appear here; fresh news is checked a minute after opening."
        items.isNotEmpty() -> "You're caught up with today's headlines. Tap to review."
        outcome == com.universalrp.cleansweep.data.TamilInfoStripRepo.Outcome.OFFLINE -> "Offline: no dated headlines from today are available."
        outcome == com.universalrp.cleansweep.data.TamilInfoStripRepo.Outcome.FEEDS_UNAVAILABLE -> "News feeds unavailable. No old news substituted."
        else -> "No dated headlines published today are available yet."
    }
    if (showHeadlines) AlertDialog(
        onDismissRequest = { showHeadlines = false },
        title = { Text(tr("Today's headlines")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onReadTopNews,
                        enabled = !newsVoiceBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentCyan, contentColor = Color(0xFF03202B)),
                    ) {
                        Text(
                            tr(when {
                                newsVoiceBusy && voiceSpeaking -> "Reading news…"
                                newsVoiceBusy -> "Preparing news audio…"
                                else -> "Read today's news"
                            }),
                            maxLines = 1, softWrap = false,
                        )
                    }
                    androidx.compose.material3.OutlinedButton(onClick = onStopSpeaking) {
                        Text(tr("Stop reading"), maxLines = 1, softWrap = false)
                    }
                    NewsReplayChip(available = newsReplayAvailable, onReplay = onReplayNews, enabled = !newsVoiceBusy)
                }
                // v3.23 — while a bulletin is speaking: Stop, Skip next, Open article.
                NewsPlaybackControls(onStop = onStopSpeaking)
                HorizontalDivider(color = OutlineC)
                if (items.isEmpty()) Text(tr(empty))
                items.take(com.universalrp.cleansweep.data.NewsPolicy.MAX_ITEMS).forEach { item ->
                    Text(item.title, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.clickable { currentKey = item.key; showHeadlines = false })
                    Text(com.universalrp.cleansweep.data.DisplayTime.clock(item.publishedAtMs), color = TextSecondary,
                        style = MaterialTheme.typography.labelSmall)
                    Row {
                        TextButton(onClick = { onSpeak(item.title) }) { Text(tr("Read aloud")) }
                        TextButton(onClick = { runCatching { uri.openUri(item.link) } }) { Text(tr("Open article")) }
                    }
                    HorizontalDivider(color = OutlineC)
                }
            }
        },
        confirmButton = { TextButton(onClick = { showHeadlines = false }) { Text(tr("Close")) } },
        dismissButton = { TextButton(onClick = { showHeadlines = false; onHide() }) { Text(tr("Hide news strip")) } },
    )
    Surface(modifier = modifier.clickable { showHeadlines = true }, shape = RoundedCornerShape(12.dp), color = SurfaceHigh,
        border = androidx.compose.foundation.BorderStroke(1.dp, OutlineC)) {
        Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, bottom = 8.dp)) {
            // A separate top control row leaves the complete width for headline text.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onReadTopNews, enabled = !newsVoiceBusy,
                    contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Text(watchWords("Read", "வாசி"), style = MaterialTheme.typography.labelSmall)
                }
                IconButton(onClick = onTogglePause) {
                    Icon(if (isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                        contentDescription = tr(if (isPaused) "Resume headlines" else "Pause headlines"), tint = TextSecondary,
                        modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onRefresh, enabled = !loading) {
                    if (loading) CircularProgressIndicator(Modifier.size(18.dp), color = AccentCyan, strokeWidth = 2.dp)
                    else Icon(Icons.Outlined.Refresh, contentDescription = tr("Refresh today's headlines"), tint = AccentCyan, modifier = Modifier.size(18.dp))
                }
            }
            Text(headline?.title ?: tr(empty), style = MaterialTheme.typography.bodySmall, color = TextPrimary,
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp))
            if (newsVoiceBusy && voiceSpeaking) {
                NewsPlaybackControls(onStop = onStopSpeaking, modifier = Modifier.padding(start = 4.dp))
            }
        }
    }
}

/**
 * Android 8, 9 and 10 need runtime storage permission before an app can delete
 * anything. Without it the scan still finds junk and every delete is refused — the
 * "0 MB cleaned" report users hit on phones like the Oppo A3s.
 */
@Composable
private fun LegacyStorageCard(vm: MainViewModel) {
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { vm.refresh() }

    PanelCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(HomeLayoutPolicy.CARD_PADDING_DP.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Warning, contentDescription = null, tint = WarnAmber)
                Spacer(Modifier.width(10.dp))
                Text(tr("Allow storage access to delete files"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                watchWords("On older Android versions, storage permission is needed to remove accessible files. Without it, Android can refuse deletion.",
                    "பழைய Android பதிப்புகளில் அணுகக்கூடிய கோப்புகளை நீக்க சேமிப்பு அனுமதி தேவை. அனுமதி இல்லாவிட்டால் Android நீக்குவதை மறுக்கலாம்."),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Spacer(Modifier.height(12.dp))
            GradientButton(
                text = tr("Allow storage access"),
                icon = Icons.Outlined.Warning,
                onClick = { launcher.launch(vm.legacyStoragePermissions()) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}


@Composable
private fun HomeMobileDataCard(state: UiState, vm: MainViewModel) {
    val pack = state.dataPackInfo
    val isUnlimited = pack?.isUnlimited5g == true
    var showQuotaDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var detailsOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    PanelCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(HomeLayoutPolicy.COMPACT_CARD_PADDING_DP.dp)) {
            HomeMobileSignal(state, vm)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Mobile & Data Pack"), style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = { detailsOpen = !detailsOpen }) {
                    Text(watchWords("Details", "விவரங்கள்"), style = MaterialTheme.typography.labelSmall)
                    Icon(if (detailsOpen) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null)
                }
                IconButton(onClick = { vm.loadUsage(); vm.loadMobile() }) {
                    Icon(Icons.Outlined.Refresh, contentDescription = tr("Refresh"), tint = AccentCyan, modifier = Modifier.size(18.dp))
                }
            }
            if (isUnlimited) {
                Text(tr("Unlimited 5G mode • Counters hidden (user-set)"), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (pack?.readingAvailable == true) Column(Modifier.weight(1f)) {
                        Text(tr("Mobile data (Today)"), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(pack.formattedToday, style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold, color = AccentCyan)
                    }
                    if (pack?.readingAvailable == true && com.universalrp.cleansweep.data.DataUsageTracker.hasConfiguredPlan(androidx.compose.ui.platform.LocalContext.current)) Column(Modifier.weight(1f)) {
                        Text(tr("Pack balance left"), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(pack.formattedRemaining, style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold, color = AccentViolet)
                    }
                }
            }
            if (detailsOpen) {
                Spacer(Modifier.height(8.dp))
                Text(tr("Android usage is an estimate, not the carrier's balance. Unlimited 5G is a user-set preference."), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                if (pack != null) Text(tr("Last checked %s", readingTime(pack.capturedAtMs)), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                if (pack?.isPartial == true) Text(tr("Partial observed mobile counter; full-period history may be unavailable."), style = MaterialTheme.typography.labelSmall, color = WarnAmber)
                TextButton(onClick = { vm.openInsights(InsightsTab.DATA_BUDGET) }) { Text(tr("Data budget & history")) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Unlimited 5G Pack"), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(checked = isUnlimited, onCheckedChange = { vm.setUnlimited5g(it) })
                }
                if (!isUnlimited) {
                    if (pack?.readingAvailable == true && com.universalrp.cleansweep.data.DataUsageTracker.hasConfiguredPlan(androidx.compose.ui.platform.LocalContext.current)) {
                        Text(tr("Pack Plan: ") + pack.formattedPackTotal + " / " + pack.formattedPackLimit,
                            style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        LinearProgressIndicator(progress = { pack.progressRatio }, modifier = Modifier.fillMaxWidth(),
                            color = AccentCyan, trackColor = SurfaceHigh)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { showQuotaDialog = true }, modifier = Modifier.weight(1f)) { Text(tr("Set Pack Size")) }
                        TextButton(onClick = { showResetDialog = true }, modifier = Modifier.weight(1f)) { Text(tr("Reset Recharge")) }
                    }
                } else {
                    Text(tr("Unlimited 5G is a user setting, not a verified carrier entitlement. Quota countdown and pack warnings are hidden."),
                        style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            }
        }
    }

    if (showResetDialog) {
        var inputGb by remember { mutableStateOf(pack?.packLimitGb?.let { if (it % 1f == 0f) it.toInt().toString() else it.toString() } ?: "12") }
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(tr("Reset Recharge Data Pack"), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        tr("Did you recharge a new data pack? Enter your pack size in GB (e.g. 1.5, 3, 6, 12, 25, 50 GB) and reset the counter to zero."),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = inputGb,
                        onValueChange = { inputGb = it },
                        label = { Text(tr("Pack Size in GB")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = AccentCyan,
                            unfocusedBorderColor = TextSecondary.copy(alpha = 0.4f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val size = inputGb.toFloatOrNull()
                        vm.resetDataPackCount(size)
                        showResetDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentViolet),
                ) {
                    Text(tr("Reset to 0 MB"), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(tr("Cancel"), color = TextSecondary)
                }
            },
        )
    }

    if (showQuotaDialog) {
        var inputGb by remember { mutableStateOf(pack?.packLimitGb?.let { if (it % 1f == 0f) it.toInt().toString() else it.toString() } ?: "12") }
        AlertDialog(
            onDismissRequest = { showQuotaDialog = false },
            title = { Text(tr("Change Data Pack Limit"), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        tr("Update your total data quota in GB without resetting current usage counter:"),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = inputGb,
                        onValueChange = { inputGb = it },
                        label = { Text(tr("Pack Quota (GB)")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = AccentCyan,
                            unfocusedBorderColor = TextSecondary.copy(alpha = 0.4f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val size = inputGb.toFloatOrNull() ?: 12f
                        vm.updateDataPackLimit(size)
                        showQuotaDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentCyan),
                ) {
                    Text(tr("Save Limit"), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showQuotaDialog = false }) {
                    Text(tr("Cancel"), color = TextSecondary)
                }
            },
        )
    }
}

/**
 * 2.52 — the per-kind scan tiles, moved out of the Home list body so they can live inside the
 * "Cleaning tools" section without the list turning into one long wall.
 */
@Composable
private fun QuickCleaningTiles(vm: MainViewModel) {
            Text(tr("Each tile scans for its own kind of junk only — then you tick what to clean."),
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickCard(
                    icon = Icons.Outlined.DeleteSweep,
                    title = tr("Temp & junk"),
                    subtitle = tr("Only .tmp, .log, leftovers"),
                    onClick = { vm.startScan(setOf(JunkKind.RESIDUAL), JunkKind.RESIDUAL.label) },
                    modifier = Modifier.weight(1f),
                )
                QuickCard(
                    icon = Icons.Outlined.Photo,
                    title = tr("Thumbnails"),
                    subtitle = tr("Only image cache files"),
                    onClick = { vm.startScan(setOf(JunkKind.THUMBNAILS), JunkKind.THUMBNAILS.label) },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickCard(
                    icon = Icons.Outlined.Android,
                    title = tr("APK files"),
                    subtitle = tr("Only installer packages"),
                    onClick = { vm.startScan(setOf(JunkKind.APK_FILES), JunkKind.APK_FILES.label) },
                    modifier = Modifier.weight(1f),
                )
                QuickCard(
                    icon = Icons.Outlined.ContentCopy,
                    title = tr("Duplicates"),
                    subtitle = tr("Only identical files"),
                    onClick = { vm.startScan(setOf(JunkKind.DUPLICATES), JunkKind.DUPLICATES.label) },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickCard(
                    icon = Icons.Outlined.Folder,
                    title = tr("Empty folders"),
                    subtitle = tr("Only empty folders"),
                    onClick = { vm.startScan(setOf(JunkKind.EMPTY_FOLDERS), JunkKind.EMPTY_FOLDERS.label) },
                    modifier = Modifier.weight(1f),
                )
                QuickCard(
                    icon = Icons.Outlined.FileDownload,
                    title = tr("Old downloads"),
                    subtitle = tr("Only old Download files"),
                    onClick = { vm.startScan(setOf(JunkKind.OLD_DOWNLOADS), JunkKind.OLD_DOWNLOADS.label) },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickCard(
                    icon = Icons.Outlined.SdStorage,
                    title = tr("Large files"),
                    subtitle = tr("Only files over the limit"),
                    onClick = { vm.startScan(setOf(JunkKind.LARGE_FILES), JunkKind.LARGE_FILES.label) },
                    modifier = Modifier.weight(1f),
                )
                QuickCard(
                    icon = Icons.Outlined.Android,
                    title = tr("App cache"),
                    subtitle = tr("Per-app caches, cached"),
                    onClick = { vm.navigate(Screen.APP_CACHE) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
}

/**
 * 2.52 — the shortcut grid, grouped under "Phone, network & security".
 */
@Composable
private fun HomeQuickGrid(state: UiState, vm: MainViewModel) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickCard(
                    icon = Icons.Outlined.BatteryFull,
                    title = tr("Phone health"),
                    subtitle = tr("Battery, heat, CPU, watts"),
                    onClick = { vm.navigate(Screen.HEALTH) },
                    modifier = Modifier.weight(1f),
                )
                QuickCard(
                    icon = Icons.Outlined.Security,
                    title = tr("Security check"),
                    subtitle = tr("Permissions, risky apps"),
                    onClick = { vm.loadSecurity() },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickCard(
                    icon = Icons.Outlined.SignalCellularAlt,
                    title = tr("Mobile & data"),
                    subtitle = tr("Signal, speed test, data used"),
                    onClick = { vm.navigate(Screen.MOBILE); vm.loadMobile() },
                    modifier = Modifier.weight(1f),
                )
                QuickCard(
                    icon = Icons.Outlined.Wifi,
                    title = tr("Wi-Fi devices"),
                    subtitle = tr("Who is on your network"),
                    onClick = {
                        vm.navigate(Screen.NETWORK)
                        vm.refreshNetworkDetails()
                    },
                    modifier = Modifier.weight(1f),
                )
                QuickCard(
                    icon = Icons.Outlined.Apps,
                    title = tr("Installed apps"),
                    subtitle = tr("Installed apps and usage records"),
                    onClick = { vm.loadAppInventory() },
                    modifier = Modifier.weight(1f),
                )
            }
            QuickCard(
                icon = Icons.Outlined.SmartToy,
                title = if (state.aiConfig.ready) "AI phone analysis" else "Set up AI analysis",
                subtitle = if (state.aiConfig.ready) {
                    "Explain everything in plain words"
                } else {
                    "The free option needs no signup"
                },
                onClick = {
                    if (state.aiConfig.ready) vm.runAiAnalysis() else vm.navigate(Screen.AI_SETTINGS)
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
}

/**
 * 2.52 — the live battery/heat line, unchanged in content, now its own composable.
 */
@Composable
private fun HealthSummaryCard(health: com.universalrp.cleansweep.data.HealthSnapshot) {
            PanelCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(HomeLayoutPolicy.CARD_PADDING_DP.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.BatteryFull,
                            contentDescription = null,
                            tint = GoodGreen,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Battery ${health.battery.percent}% • " +
                                    (health.battery.temperatureC?.let { "%.1f °C".format(it) }
                                        ?: "temp not reported"),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                buildString {
                                    append(health.battery.statusLabel)
                                    com.universalrp.cleansweep.data.ChargingHonestyPolicy.wattsText(health.battery.powerW)
                                        ?.let { append(" • $it") }
                                    health.cpuTempC?.let { append(" • CPU ${"%.0f".format(it)} °C") }
                                    append(" • uptime ${formatUptime(health.device.uptimeMs)}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        Text(tr("LIVE"),
                            style = MaterialTheme.typography.labelSmall,
                            color = GoodGreen,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
    
}

/**
 * 2.52 — the first thing on Home.
 *
 * Before this the top of the list was a four-tile readings matrix, a separate scan button and a
 * plan card, so the owner scrolled past a screenful before reaching anything actionable. The hero
 * shows the three numbers a person actually checks — free space, battery, signal — and puts the
 * one action that frees space inside the same card. Everything else moved into sections below.
 */
@Composable
private fun HomeHeroCard(state: UiState, vm: MainViewModel) {
    val storage = state.storage?.takeIf { it.total > 0 && it.free in 0..it.total }
    val battery = state.health?.battery
    val device = state.health?.device
    val quality = state.liveNetworkQuality
    val storageTone = when {
        storage == null -> TextSecondary
        storage.usedFraction > 0.9 -> WarnAmber
        else -> AccentCyan
    }

    PanelCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(HomeLayoutPolicy.CARD_PADDING_DP.dp)) {
            Text(
                tr("Free storage"),
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
            )
            Text(
                storage?.free?.formatBytes() ?: tr("Not measured"),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = storageTone,
            )
            if (storage != null) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { storage.usedFraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = storageTone,
                    trackColor = SurfaceHigh,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "${storage.used.formatBytes()} / ${storage.total.formatBytes()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
            }

            // 2.53 — the owner asked for the estimated phone age on Home. It is an estimate from
            // the model family / factory Android generation, never a manufacture or purchase
            // date; when the ROM hides that evidence the row says so instead of guessing.
            state.phoneAge?.let { age ->
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.PhoneAndroid,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        tr("Phone age"),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        age.displayString(com.universalrp.cleansweep.data.Lang.isTamil),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroChip(
                    icon = Icons.Outlined.BatteryFull,
                    value = battery?.let { "${it.percent}%" } ?: tr("—"),
                    label = tr("Battery"),
                    tone = if ((battery?.percent ?: 100) <= 20) WarnAmber else GoodGreen,
                    modifier = Modifier.weight(1f),
                )
                HeroChip(
                    icon = Icons.Outlined.Memory,
                    value = device?.availableRamBytes?.formatBytes() ?: tr("—"),
                    label = tr("RAM free"),
                    tone = AccentCyan,
                    modifier = Modifier.weight(1f),
                )
                HeroChip(
                    icon = Icons.Outlined.Speed,
                    value = quality?.pingMs?.let { "$it ms" } ?: tr("—"),
                    label = watchWords("Latency", "தாமதம்"),
                    tone = when (quality?.grade) {
                        com.universalrp.cleansweep.data.LiveNetworkQuality.QualityGrade.BAD_QUALITY -> DangerRed
                        com.universalrp.cleansweep.data.LiveNetworkQuality.QualityGrade.MEDIUM_QUALITY -> WarnAmber
                        null -> TextSecondary
                        else -> GoodGreen
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(10.dp))
            Surface(shape = RoundedCornerShape(10.dp), color = SurfaceHigh) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f).clickable { if (state.report != null) vm.navigate(Screen.RESULTS) else vm.startScan() }) {
                        Text(watchWords("Junk · last scan", "குப்பை · கடைசி ஆய்வு"), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(HomeCompactPolicy.mb(state.report?.totalBytes) ?: watchWords("Not checked", "சரிபார்க்கவில்லை"),
                            style = MaterialTheme.typography.bodyMedium, color = AccentCyan)
                    }
                    Column(Modifier.weight(1f).clickable { vm.navigate(Screen.APP_CACHE); vm.loadAppCaches() }) {
                        Text(watchWords("App cache · observed", "செயலி கேச் · கண்டறிந்தது"), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(HomeCompactPolicy.mb(HomeCompactPolicy.observedCacheBytes(state.usageAccess, state.appCachesReadAtMs,
                            state.appCaches.map { it.cacheBytes })) ?: watchWords("Not checked", "சரிபார்க்கவில்லை"),
                            style = MaterialTheme.typography.bodyMedium, color = AccentViolet)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            GradientButton(
                text = if (state.report != null) tr("Scan again") else tr("Scan & clean junk"),
                compact = true,
                icon = Icons.Outlined.AutoFixHigh,
                onClick = { vm.startScan() },
                modifier = Modifier.fillMaxWidth(),
                enabled = state.hasAllFilesAccess && state.legacyStorageOk,
            )
        }
    }
}

/** One number with a label, inside the hero card. Muted tones only: this is a summary, not an alert. */
@Composable
private fun HeroChip(
    icon: ImageVector,
    value: String,
    label: String,
    tone: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SurfaceHigh,
        modifier = modifier,
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Icon(icon, contentDescription = null, tint = tone, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(4.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
            )
        }
    }
}

/**
 * 2.52 — a section header that opens and closes.
 *
 * The owner asked for the Oor Arivippu pattern: important things on the first page, long
 * explanations folded away. A section is a slim card with an icon, its name, one line saying what
 * is inside, and a chevron; tapping it shows the cards underneath without leaving Home.
 */
@Composable
private fun HomeSectionHeader(
    icon: ImageVector,
    title: String,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    PanelCard(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle),
        color = if (expanded) SurfaceHigh else SurfaceC,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = HomeLayoutPolicy.CARD_PADDING_DP.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AccentCyan.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                )
                Text(
                    summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 2,
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = tr(if (expanded) "Collapse" else "Expand"),
                tint = AccentCyan,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun HomeMobileSignal(state: UiState, vm: MainViewModel) {
    val mobile = state.mobile
    val percent = com.universalrp.cleansweep.data.SimSignalPolicy.percent(mobile?.signalDbm, mobile?.signalKind)
    val operator = com.universalrp.cleansweep.data.ServingSignalPolicy.displayText(mobile?.operatorName)
    val network = com.universalrp.cleansweep.data.ServingSignalPolicy.displayText(mobile?.networkType)
    // 3.14: the same dBm → % reading the pill shows, so the two can never disagree.
    val wifi = state.networkReport?.wifi
    val wifiPercent = wifi?.signalPercent
    if (operator == null && network == null && percent == null && wifiPercent == null) return
    fun toneOf(value: Int?) = when (com.universalrp.cleansweep.data.SimSignalPolicy.tone(value)) {
        0 -> DangerRed; 1 -> WarnAmber; 2 -> GoodGreen; else -> TextSecondary
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable { vm.navigate(Screen.MOBILE); vm.loadMobile() }
            .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(operator ?: watchWords("SIM signal", "சிம் சிக்னல்"),
                style = MaterialTheme.typography.bodySmall, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (percent != null) Text("≈$percent%", style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold, color = toneOf(percent))
            Text(listOfNotNull(network, mobile?.signalDbm?.let { "$it dBm" })
                .joinToString(" · "),
                style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.weight(1.5f))
        }
        // Wi-Fi has its own line and its own "W", because it is a different radio: adding it to the
        // SIM line would read as a third SIM slot. The number itself comes from the router's dBm.
        if (wifiPercent != null) {
            Row(Modifier.fillMaxWidth().clickable { vm.navigate(Screen.NETWORK); vm.refreshNetworkDetails() }
                .padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(watchWords("Wi-Fi signal", "வைஃபை சிக்னல்"),
                    style = MaterialTheme.typography.bodySmall, maxLines = 1, modifier = Modifier.weight(1f))
                Text("$wifiPercent%", style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold, color = toneOf(wifiPercent))
                Text(listOfNotNull(wifi?.band, wifi?.rssiDbm?.let { "$it dBm" }).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.weight(1.5f))
            }
        }
    }
}

@Composable
private fun HomePermissionSummary(state: UiState, vm: MainViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val phoneGrant = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.onPhonePermissionResult() }
    val storageGrant = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.refresh() }
    val notifications = androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
    // Only enabled features: disabled GPS, Wi-Fi details and nearby towers must never nag here.
    val missing = buildList<Pair<String, () -> Unit>> {
        if (android.os.Build.VERSION.SDK_INT >= 30 && !state.hasAllFilesAccess)
            add(watchWords("File access", "கோப்பு அணுகல்") to { vm.requestAllFilesAccess() })
        if (!state.legacyStorageOk) add(watchWords("Storage permission", "சேமிப்பக அனுமதி") to { storageGrant.launch(vm.legacyStoragePermissions()) })
        if (!vm.phonePermissionGranted()) add(watchWords("Mobile signal", "மொபைல் சிக்னல்") to { phoneGrant.launch(vm.phonePermissions()) })
        if (!state.usageAccess) add(watchWords("Usage access", "பயன்பாட்டு அணுகல்") to { vm.requestUsageAccess() })
        if (state.statusPill && !state.statusPillAllowed)
            add(watchWords("Status pill overlay", "நிலை குறிக்கான மேலடுக்கு") to { vm.setStatusPill(true) })
        if ((state.chargeMonitor || state.persistentMonitor || com.universalrp.cleansweep.data.NetworkSplit.separateEnabled(context) ||
            com.universalrp.cleansweep.data.NetworkSplit.announceEnabled(context) ||
            com.universalrp.cleansweep.notify.DisasterUpdateNotifier.enabled(context) ||
            com.universalrp.cleansweep.notify.NoSignalBeep.enabled(context)) && !notifications)
            add(watchWords("Notifications", "அறிவிப்புகள்") to {
                context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName))
            })
        if (com.universalrp.cleansweep.data.SavedRainWatches.currentEnabled(context) && !com.universalrp.weather.WeatherPlaceResolver.hasLocationPermission(context))
            add(watchWords("Current-location weather", "தற்போதைய இருப்பிட வானிலை") to { vm.navigate(Screen.WEATHER) })
    }
    if (missing.isEmpty()) return
    var expanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    Column(Modifier.padding(bottom = 8.dp)) {
        TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(horizontal = 4.dp)) {
            Icon(Icons.Outlined.Security, contentDescription = null, tint = WarnAmber, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (Lang.isTamil) "${missing.size} அனுமதிகள் தேவை" else "${missing.size} permissions needed",
                style = MaterialTheme.typography.labelSmall, color = WarnAmber)
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null)
        }
        if (expanded) missing.forEach { (label, action) ->
            TextButton(onClick = action) { Text(label, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
