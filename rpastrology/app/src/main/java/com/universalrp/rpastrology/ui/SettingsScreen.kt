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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.universalrp.rpastrology.engine.AstrologySettings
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
