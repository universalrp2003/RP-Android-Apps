package com.universalrp.rpastrology.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.Manifest
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Switch
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.core.content.ContextCompat
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.universalrp.rpastrology.R
import com.universalrp.rpastrology.engine.AppPrefs
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.ProfileStore
import com.universalrp.rpastrology.engine.AyanamsaMode
import com.universalrp.rpastrology.engine.HouseSystem
import com.universalrp.rpastrology.engine.SignificatorView
import com.universalrp.rpastrology.kp.Place
import com.universalrp.rpastrology.kp.PlaceAtlas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * KP Settings (owner 0.7.0): ayanamsa, house system, lunar node,
 * Vimshottari year, default significator view and default location.
 * Saved offline; applied to every calculation from the next chart.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    tamil: Boolean,
    initialSettings: AstrologySettings,
    onSave: (AstrologySettings) -> Unit,
    onBack: () -> Unit,
    onAbout: () -> Unit = {}
) {
    val context = LocalContext.current
    var ayanamsa by remember { mutableStateOf(initialSettings.ayanamsa) }
    var houseSystem by remember { mutableStateOf(initialSettings.houseSystem) }
    var trueNode by remember { mutableStateOf(initialSettings.trueNode) }
    var yearDays by remember { mutableStateOf(initialSettings.yearDays) }
    var sigView by remember { mutableStateOf(initialSettings.significatorView) }
    var place by remember { mutableStateOf(initialSettings.defaultPlace()) }
    var query by remember { mutableStateOf("") }
    // Default Person + daily notification (owner 0.8.8).
    var savedProfiles by remember { mutableStateOf(ProfileStore(context).load()) }
    var defaultChartId by remember { mutableStateOf(AppPrefs.defaultChartId(context)) }
    var dailyEnabled by remember { mutableStateOf(AppPrefs.dailyNotificationEnabled(context)) }
    var dailyTime by remember { mutableStateOf(AppPrefs.dailyNotificationTime(context)) }
    var showDailyTimePicker by remember { mutableStateOf(false) }

    fun enableDailyForecast() {
        AppPrefs.setDailyNotificationEnabled(context, true)
        DailyForecastScheduler.ensureChannel(context)
        DailyForecastScheduler.schedule(context, dailyTime.first, dailyTime.second)
        dailyEnabled = true
    }

    // Register the permission launcher directly on the host Activity's
    // ActivityResultRegistry. rememberLauncherForActivityResult
    // (activity-compose 1.10.1) reads LocalActivityResultRegistryOwner
    // from the composition, which ComponentActivity.setContent does not
    // provide in this build — opening Settings crashed with
    // "No ActivityResultRegistryOwner was provided via
    // LocalActivityResultRegistryOwner". Manual registration (same
    // pattern as SafBridgeActivity) works regardless of composition
    // locals and survives configuration changes via the registry key.
    val hostActivity = remember(context) {
        generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<ComponentActivity>()
            .firstOrNull()
    }
    val permissionCallback = rememberUpdatedState { granted: Boolean ->
        if (granted) {
            enableDailyForecast()
        } else {
            dailyEnabled = false
            Toast.makeText(
                context,
                if (tamil) "அறிவிப்பு அனுமதி தேவை — அமைப்புகளில் அனுமதிக்கவும்."
                else "Notification permission needed — allow it in system settings.",
                Toast.LENGTH_LONG
            ).show()
        }
    }
    val notificationPermissionLauncher = remember(hostActivity) {
        hostActivity?.activityResultRegistry?.register(
            "settings-notification-permission",
            ActivityResultContracts.RequestPermission(),
            ActivityResultCallback<Boolean> { granted -> permissionCallback.value(granted) }
        )
    }
    DisposableEffect(notificationPermissionLauncher) {
        onDispose { notificationPermissionLauncher?.unregister() }
    }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { PlaceAtlas.loadExtended(context.applicationContext) }
    }
    LaunchedEffect(query) {
        results = if (query.isBlank()) emptyList() else withContext(Dispatchers.Default) {
            PlaceAtlas.search(query, limit = 10)
        }
    }

    @Composable
    fun <T> ChoiceRow(
        title: String,
        options: List<Pair<T, String>>,
        selected: T,
        onSelect: (T) -> Unit
    ) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
                options.forEach { (value, label) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(value) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected == value, onClick = { onSelect(value) })
                        Text(label, Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onBack) { Text("← " + stringResource(R.string.back)) }
        // About page (owner 0.8.5): reachable from Settings; the
        // "?" User Guide header icon reaches the same page.
        TextButton(onClick = onAbout) {
            Text(if (tamil) "எங்களைப் பற்றி" else "About")
        }
        Text(
            stringResource(R.string.settings_title),
            style = androidx.compose.material3.MaterialTheme.typography.titleLarge
        )
        Text(
            stringResource(R.string.settings_subtitle),
            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium
        )

        ChoiceRow(
            stringResource(R.string.set_ayanamsa),
            listOf(
                AyanamsaMode.KP_NEW to stringResource(R.string.set_ayan_kp_new),
                AyanamsaMode.KP_OLD to stringResource(R.string.set_ayan_kp_old),
                AyanamsaMode.LAHIRI to stringResource(R.string.set_ayan_lahiri),
                AyanamsaMode.RAMAN to stringResource(R.string.set_ayan_raman),
                AyanamsaMode.TRUE_CHITRA to stringResource(R.string.set_ayan_true_chitra)
            ),
            ayanamsa
        ) { ayanamsa = it }

        ChoiceRow(
            stringResource(R.string.set_house_system),
            listOf(
                HouseSystem.PLACIDUS to stringResource(R.string.set_house_placidus),
                HouseSystem.WHOLE_SIGN to stringResource(R.string.set_house_whole_sign),
                HouseSystem.EQUAL to stringResource(R.string.set_house_equal)
            ),
            houseSystem
        ) { houseSystem = it }

        ChoiceRow(
            stringResource(R.string.set_lunar_node),
            listOf(
                false to stringResource(R.string.set_node_mean),
                true to stringResource(R.string.set_node_true)
            ),
            trueNode
        ) { trueNode = it }

        ChoiceRow(
            stringResource(R.string.set_year_days),
            listOf(
                365.256364 to stringResource(R.string.set_year_sidereal),
                365.25 to stringResource(R.string.set_year_365),
                360.0 to stringResource(R.string.set_year_360)
            ),
            yearDays
        ) { yearDays = it }

        ChoiceRow(
            stringResource(R.string.set_significator_view),
            listOf(
                SignificatorView.KP_AD to stringResource(R.string.set_view_kp_ad),
                SignificatorView.BASKARAN to stringResource(R.string.set_view_baskaran),
                SignificatorView.DEVARAJ to stringResource(R.string.set_view_devaraj),
                SignificatorView.WEBJYOTISHI_AE to stringResource(R.string.set_view_webjyotishi)
            ),
            sigView
        ) { sigView = it }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(R.string.set_default_location),
                    style = androidx.compose.material3.MaterialTheme.typography.titleSmall
                )
                Text(
                    "${place.name(tamil)} — ${"%.4f".format(place.lat)}°, ${"%.4f".format(place.lon)}° (${place.zoneId})",
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium
                )
                Text(
                    stringResource(R.string.set_default_location_hint),
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.set_location_search_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                results.forEach { p ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { place = p; query = "" }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(p.name(tamil) + " — " + "%.4f".format(p.lat) + "°, " + "%.4f".format(p.lon) + "°")
                    }
                }
            }
        }

        // ★ Default Person (owner 0.8.8): the chart used for the
        // daily forecast card + notification.
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (tamil) "★ முதன்மை ஜாதகம் (Default Person)" else "★ Default Person",
                    style = androidx.compose.material3.MaterialTheme.typography.titleSmall
                )
                Text(
                    if (tamil) "தினசரி பலன் இந்த ஜாதகத்திற்கே கணக்கிடப்படும்."
                    else "The daily forecast is calculated for this chart.",
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    Modifier.fillMaxWidth().clickable {
                        AppPrefs.setDefaultChartId(context, null)
                        defaultChartId = null
                    }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = defaultChartId == null,
                        onClick = {
                            AppPrefs.setDefaultChartId(context, null)
                            defaultChartId = null
                        }
                    )
                    Text(
                        if (tamil) "இல்லை (No Default)" else "None",
                        Modifier.padding(start = 8.dp)
                    )
                }
                savedProfiles.forEach { profile ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            AppPrefs.setDefaultChartId(context, profile.id)
                            defaultChartId = profile.id
                        }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = defaultChartId == profile.id,
                            onClick = {
                                AppPrefs.setDefaultChartId(context, profile.id)
                                defaultChartId = profile.id
                            }
                        )
                        Text(
                            (if (defaultChartId == profile.id) "★ " else "") +
                                profile.name.ifBlank { "${profile.dateIso} ${profile.timeHms}" } +
                                " — ${profile.dateIso}",
                            Modifier.padding(start = 8.dp)
                        )
                    }
                }
                if (savedProfiles.isEmpty()) {
                    Text(
                        if (tamil) "சேமித்த ஜாதகங்கள் இல்லை — முதலில் ஒரு ஜாதகத்தைச் சேமிக்கவும்."
                        else "No saved charts yet — save a chart first.",
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Daily forecast notification (owner 0.8.8): fully offline
        // local alarm; permission asked only when switched on.
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        if (tamil) "தினசரி பலன் அறிவிப்பு" else "Daily Forecast Notification",
                        style = androidx.compose.material3.MaterialTheme.typography.titleSmall
                    )
                    Switch(
                        checked = dailyEnabled,
                        onCheckedChange = { turnOn ->
                            if (turnOn) {
                                val granted = Build.VERSION.SDK_INT < 33 ||
                                    ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.POST_NOTIFICATIONS
                                    ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    enableDailyForecast()
                                } else {
                                    val launcher = notificationPermissionLauncher
                                    if (launcher != null) {
                                        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        dailyEnabled = false
                                        Toast.makeText(
                                            context,
                                            if (tamil) "அறிவிப்பு அனுமதி தேவை — அமைப்புகளில் அனுமதிக்கவும்."
                                            else "Notification permission needed — allow it in system settings.",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            } else {
                                AppPrefs.setDailyNotificationEnabled(context, false)
                                DailyForecastScheduler.cancel(context)
                                dailyEnabled = false
                            }
                        }
                    )
                }
                Text(
                    if (tamil) "ஒவ்வொரு நாளும் தேர்ந்த நேரத்தில் முதன்மை ஜாதகத்தின் பலன் அறிவிப்பாக வரும் — முழுமையும் ஆஃப்லைனில்."
                    else "Your Default Person's forecast arrives daily at the chosen time — fully offline.",
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        if (tamil) "நேரம்" else "Time",
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium
                    )
                    TextButton(onClick = { showDailyTimePicker = true }) {
                        val fmt = java.time.format.DateTimeFormatter.ofPattern(
                            "hh:mm a",
                            if (tamil) java.util.Locale("ta") else java.util.Locale.ENGLISH
                        )
                        Text(fmt.format(java.time.LocalTime.of(dailyTime.first, dailyTime.second)))
                    }
                }
            }
        }

        if (showDailyTimePicker) {
            val tpState = rememberTimePickerState(
                initialHour = dailyTime.first,
                initialMinute = dailyTime.second,
                is24Hour = false
            )
            AlertDialog(
                onDismissRequest = { showDailyTimePicker = false },
                confirmButton = {
                    TextButton(onClick = {
                        dailyTime = tpState.hour to tpState.minute
                        AppPrefs.setDailyNotificationTime(context, tpState.hour, tpState.minute)
                        if (dailyEnabled) {
                            DailyForecastScheduler.schedule(context, tpState.hour, tpState.minute)
                        }
                        showDailyTimePicker = false
                    }) { Text(if (tamil) "சரி" else "OK") }
                },
                dismissButton = {
                    TextButton(onClick = { showDailyTimePicker = false }) {
                        Text(if (tamil) "ரத்து" else "Cancel")
                    }
                },
                text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        TimePicker(state = tpState)
                    }
                }
            )
        }

        Button(
            onClick = {
                onSave(
                    AstrologySettings(
                        ayanamsa = ayanamsa,
                        houseSystem = houseSystem,
                        trueNode = trueNode,
                        yearDays = yearDays,
                        significatorView = sigView
                    ).withPlace(place)
                )
                onBack()
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.settings_saved_toast))
        }
    }
}
