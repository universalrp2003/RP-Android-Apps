package com.universalrp.rpastrology.ui

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.universalrp.rpastrology.R
import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { RpAstrologyApp() }
    }
}

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFF5C542),
    onPrimary = Color(0xFF1B2A4A),
    background = Color(0xFF11182B),
    onBackground = Color(0xFFE8ECF5),
    surface = Color(0xFF1C2642),
    onSurface = Color(0xFFE8ECF5),
    onSurfaceVariant = Color(0xFFAAB4CC),
    outline = Color(0xFF3A4666)
)

private enum class PlacePreset(val lat: Double, val lon: Double, val en: String, val ta: String) {
    PALLAPATTI(10.716667, 77.883333, "Pallapatti", "பள்ளப்பட்டி"),
    DINDIGUL(10.366667, 77.966667, "Dindigul", "திண்டுக்கல்"),
    CUSTOM(0.0, 0.0, "Custom", "தனியாக")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RpAstrologyApp() {
    // Tamil-first default (owner-approved); toggle is always one tap away.
    var tamil by remember { mutableStateOf(true) }
    var result by remember { mutableStateOf<ChartResult?>(null) }

    val baseContext = LocalContext.current
    val localizedContext = remember(baseContext, tamil) {
        val locale = if (tamil) Locale("ta") else Locale.ENGLISH
        val config = Configuration(baseContext.resources.configuration)
        config.setLocale(locale)
        baseContext.createConfigurationContext(config)
    }

    MaterialTheme(colorScheme = DarkScheme) {
        CompositionLocalProvider(LocalContext provides localizedContext) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    stringResource(R.string.app_name),
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                                Row {
                                    TextButton(onClick = { tamil = false }) {
                                        Text(
                                            stringResource(R.string.english),
                                            fontWeight = if (!tamil) FontWeight.Bold else FontWeight.Normal,
                                            color = if (!tamil) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(onClick = { tamil = true }) {
                                        Text(
                                            stringResource(R.string.tamil),
                                            fontWeight = if (tamil) FontWeight.Bold else FontWeight.Normal,
                                            color = if (tamil) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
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
                    if (current == null) {
                        BirthInputScreen(
                            tamil = tamil,
                            onCalculated = { result = it }
                        )
                    } else {
                        ChartResultScreen(
                            result = current,
                            tamil = tamil,
                            onBack = { result = null }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BirthInputScreen(tamil: Boolean, onCalculated: (ChartResult) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Prefilled with a verification chart (Ramesh Prathap, 13-Aug-1981
    // 12:26:30, Pallapatti) so the first calculation can be checked
    // degree-for-degree against the reference printout.
    var name by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.of(1981, 8, 13)) }
    var time by remember { mutableStateOf(LocalTime.of(12, 26, 30)) }
    var preset by remember { mutableStateOf(PlacePreset.PALLAPATTI) }
    var latText by remember { mutableStateOf("10.716667") }
    var lonText by remember { mutableStateOf("77.883333") }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val zone: ZoneId = ZoneId.of("Asia/Kolkata")

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.birth_details), style = MaterialTheme.typography.titleMedium)

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.your_name)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { showDatePicker = true }, Modifier.weight(1f)) {
                Text("${stringResource(R.string.date)}: ${dateFormatter(tamil).format(date)}")
            }
            Button(onClick = { showTimePicker = true }, Modifier.weight(1f)) {
                Text("${stringResource(R.string.time)}: %02d:%02d:%02d".format(time.hour, time.minute, time.second))
            }
        }

        Text(stringResource(R.string.place), style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlacePreset.entries.forEach { p ->
                FilterChip(
                    selected = preset == p,
                    onClick = {
                        preset = p
                        if (p != PlacePreset.CUSTOM) {
                            latText = p.lat.toString()
                            lonText = p.lon.toString()
                        }
                    },
                    label = { Text(if (tamil) p.ta else p.en) }
                )
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = latText,
                onValueChange = { latText = it },
                label = { Text(stringResource(R.string.latitude)) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
            OutlinedTextField(
                value = lonText,
                onValueChange = { lonText = it },
                label = { Text(stringResource(R.string.longitude)) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
        }
        Text("Asia/Kolkata · GMT+05:30", style = MaterialTheme.typography.labelMedium)

        if (error != null) {
            Text(error!!, color = MaterialTheme.colorScheme.error)
        }

        Button(
            onClick = {
                val lat = latText.toDoubleOrNull()
                val lon = lonText.toDoubleOrNull()
                if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
                    error = context.getString(R.string.error_check_input)
                    return@Button
                }
                busy = true
                error = null
                scope.launch {
                    try {
                        val input = BirthInput(
                            name = name.trim(),
                            localDateTime = LocalDateTime.of(date, time),
                            zoneId = zone,
                            latitudeDeg = lat,
                            longitudeDeg = lon
                        )
                        val res = withContext(Dispatchers.IO) { ChartEngine.calculate(context, input) }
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
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy
        ) {
            if (busy) {
                CircularProgressIndicator(Modifier.padding(end = 8.dp))
                Text(stringResource(R.string.calculating))
            } else {
                Text(stringResource(R.string.calculate))
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.about_engine),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (showDatePicker) {
        val millis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(initialSelectedDateMillis = millis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        date = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }

    if (showTimePicker) {
        val state = rememberTimePickerState(
            initialHour = time.hour,
            initialMinute = time.minute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    // TimePicker has no seconds; keep the previous seconds.
                    time = time.withHour(state.hour).withMinute(state.minute)
                    showTimePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            },
            text = { TimePicker(state = state) }
        )
    }
}

@Composable
private fun ChartResultScreen(result: ChartResult, tamil: Boolean, onBack: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(Modifier.fillMaxWidth()) {
            TextButton(onClick = onBack) { Text("←") }
            Column(Modifier.padding(top = 4.dp)) {
                Text(
                    result.input.name.ifBlank { formatLocalInput(result.input.localDateTime, tamil) },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    formatLocalInput(result.input.localDateTime, tamil),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "${stringResource(R.string.ayanamsa)}: ${AstroMath.formatDms(result.ayanamsaDeg)}",
                    style = MaterialTheme.typography.bodyMedium
                )
                LagnaLine(result, tamil)
            }
        }

        Text(stringResource(R.string.rashi_chart), style = MaterialTheme.typography.titleMedium)
        SouthIndianChart(result, tamil)

        Text(stringResource(R.string.kp_bhava_chart), style = MaterialTheme.typography.titleMedium)
        KpBhavaWheel(result, tamil)
        CuspGrid(result, tamil)

        Text(stringResource(R.string.planets), style = MaterialTheme.typography.titleMedium)
        PlanetRows(result, tamil)

        Text(stringResource(R.string.dasha), style = MaterialTheme.typography.titleMedium)
        DashaSection(result, tamil)

        Text(stringResource(R.string.panchangam_title), style = MaterialTheme.typography.titleMedium)
        PanchangamSection(result, tamil)

        Text(stringResource(R.string.vargas_title), style = MaterialTheme.typography.titleMedium)
        VargaSection(result, tamil)

        Text(stringResource(R.string.significators), style = MaterialTheme.typography.titleMedium)
        SignificatorsSection(result, tamil)

        Text(stringResource(R.string.aspects), style = MaterialTheme.typography.titleMedium)
        AspectsSection(result, tamil)

        Text(
            stringResource(R.string.about_engine),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}
