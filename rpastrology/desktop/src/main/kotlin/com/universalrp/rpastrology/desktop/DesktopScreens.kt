package com.universalrp.rpastrology.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.kp.KpSignificatorEngine
import com.universalrp.rpastrology.kp.RulingPlanets
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.MuhurthamEngine
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.Nakshatra
import com.universalrp.rpastrology.kp.PanchangamEngine
import com.universalrp.rpastrology.kp.PoruthamEngine
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DesktopApp(controller: DesktopController) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { controller.attachScope(scope) }
    DesktopTheme(controller.dark) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.fillMaxSize()) {
                DesktopRail(controller)
                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (controller.destination) {
                        DesktopDestination.HOROSCOPE -> DesktopHoroscopeScreen(controller)
                        DesktopDestination.PORUTHAM -> DesktopPoruthamScreen(controller)
                        DesktopDestination.PANCHANGAM -> DesktopPanchangamScreen(controller)
                        DesktopDestination.SKY, DesktopDestination.SOLAR -> DesktopSkyScreen(controller)
                        DesktopDestination.SAVED -> DesktopSavedScreen(controller)
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopRail(controller: DesktopController) {
    val items = listOf(
        DesktopDestination.HOROSCOPE to L(controller.tamil, "Horoscope & RP Now", "ஜாதகம் & RP இப்போது"),
        DesktopDestination.PORUTHAM to L(controller.tamil, "Porutham", "பொருத்தம்"),
        DesktopDestination.PANCHANGAM to L(controller.tamil, "Panchangam", "பஞ்சாங்கம்"),
        DesktopDestination.SKY to L(controller.tamil, "Live Sky", "நேரடி வானம்"),
        DesktopDestination.SOLAR to L(controller.tamil, "3D Solar System", "3D சூரிய குடும்பம்"),
        DesktopDestination.SAVED to L(controller.tamil, "Saved Charts", "சேமித்த ஜாதகங்கள்")
    )
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(modifier = Modifier.width(190.dp).padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("RP Astrology", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary)
            Text(L(controller.tamil, "Desktop · 0.8.27", "டெஸ்க்டாப் · 0.8.27"),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            items.forEach { (destination, label) ->
                val selected = controller.destination == destination ||
                    (destination == DesktopDestination.SKY && controller.destination == DesktopDestination.SOLAR)
                Button(
                    onClick = { controller.destination = destination },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !selected
                ) { Text(label, style = MaterialTheme.typography.labelLarge) }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            FilledTonalButton(onClick = { controller.tamil = !controller.tamil }, modifier = Modifier.fillMaxWidth()) {
                Text(if (controller.tamil) "English" else "தமிழ்")
            }
            FilledTonalButton(onClick = { controller.dark = !controller.dark }, modifier = Modifier.fillMaxWidth()) {
                Text(L(controller.tamil, if (controller.dark) "Light theme" else "Dark theme",
                    if (controller.dark) "லைட் தீம்" else "டார்க் தீம்"))
            }
            DesktopError(controller.error)
            DesktopNotice(controller.notice)
        }
    }
}

@Composable
private fun DesktopBirthForm(controller: DesktopController, secondary: Boolean = false) {
    val tamil = controller.tamil
    val input = if (secondary) controller.secondaryInput else controller.primaryInput
    val query = if (secondary) controller.secondaryPlaceQuery else controller.placeQuery
    val results = if (secondary) controller.secondaryPlaceResults else controller.placeResults
    fun update(next: BirthInput) {
        if (secondary) controller.secondaryInput = next else controller.primaryInput = next
    }
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        OutlinedTextField(value = input.name, onValueChange = { update(input.copy(name = it)) },
            label = { Text(L(tamil, "Name", "பெயர்")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            OutlinedTextField(value = input.localDateTime.toLocalDate().toString(),
                onValueChange = { value ->
                    val date = runCatching { LocalDate.parse(value) }.getOrNull()
                    if (date != null) update(input.copy(localDateTime = LocalDateTime.of(date, input.localDateTime.toLocalTime())))
                }, label = { Text(L(tamil, "Date (yyyy-mm-dd)", "தேதி (yyyy-mm-dd)")) },
                singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = input.localDateTime.toLocalTime().toString(),
                onValueChange = { value ->
                    val time = runCatching { LocalTime.parse(value) }.getOrNull()
                    if (time != null) update(input.copy(localDateTime = LocalDateTime.of(input.localDateTime.toLocalDate(), time)))
                }, label = { Text(L(tamil, "Time (HH:mm:ss)", "நேரம் (HH:mm:ss)")) },
                singleLine = true, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = query, onValueChange = {
            if (secondary) {
                controller.secondaryPlaceQuery = it
                controller.searchPlaces(it, secondary = true)
            } else {
                controller.placeQuery = it
                controller.searchPlaces(it)
            }
        }, label = { Text(L(tamil, "Place search · places_extended.tsv", "இடத் தேடல் · places_extended.tsv")) },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        if (results.isNotEmpty()) {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(modifier = Modifier.padding(3.dp)) {
                    results.forEach { place ->
                        TextButton(onClick = { controller.selectPlace(place, secondary) }) {
                            Text("${place.name(tamil)} · ${place.lat}, ${place.lon}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            OutlinedTextField(value = input.latitudeDeg.toString(), onValueChange = { value ->
                value.toDoubleOrNull()?.let { latitude ->
                    update(input.copy(latitudeDeg = latitude, zoneId = com.universalrp.rpastrology.kp.PlaceAtlas
                        .inferZoneId(latitude, input.longitudeDeg).id))
                }
            }, label = { Text("Latitude") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = input.longitudeDeg.toString(), onValueChange = { value ->
                value.toDoubleOrNull()?.let { longitude ->
                    update(input.copy(longitudeDeg = longitude, zoneId = com.universalrp.rpastrology.kp.PlaceAtlas
                        .inferZoneId(input.latitudeDeg, longitude).id))
                }
            }, label = { Text("Longitude") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = input.zoneId.id, onValueChange = { value ->
            runCatching { ZoneId.of(value) }.getOrNull()?.let { update(input.copy(zoneId = it)) }
        }, label = { Text(L(tamil, "Time zone", "நேர மண்டலம்")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun DesktopHoroscopeScreen(controller: DesktopController) {
    val scope = rememberCoroutineScope()
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(L(controller.tamil, "Horoscope & RP Now", "ஜாதகம் & RP இப்போது"),
            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        LiveRpNowCard(controller)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DesktopSection(L(controller.tamil, "Birth Details", "பிறப்பு விவரம்"), Modifier.weight(0.43f)) {
                DesktopBirthForm(controller)
                Button(onClick = { controller.calculatePrimary(scope) }, modifier = Modifier.fillMaxWidth()) {
                    if (controller.busy) CircularProgressIndicator(modifier = Modifier.padding(4.dp))
                    else Text(L(controller.tamil, "Calculate birth chart", "ஜாதகம் கணக்கிடு"))
                }
                OutlinedButton(onClick = { controller.saveCurrentChart() }, modifier = Modifier.fillMaxWidth()) {
                    Text(L(controller.tamil, "Save chart", "ஜாதகம் சேமி"))
                }
                DesktopError(controller.error)
            }
            DesktopSection(L(controller.tamil, "South Indian Rasi / KP Chart", "தென்னிந்திய ராசி / KP ஜாதகம்"), Modifier.weight(0.57f)) {
                val chart = controller.primaryChart
                if (chart == null) Text(L(controller.tamil, "Calculate a chart to see its KP details.", "KP விவரங்களுக்கு ஜாதகம் கணக்கிடுங்கள்."))
                else DesktopChartDetails(chart, controller.tamil)
            }
        }
        val forecast = controller.forecast
        if (forecast != null) {
            DesktopSection(L(controller.tamil, "Today's Forecast", "இன்றைய கணிப்பு")) {
                DesktopPill(forecast.verdict(controller.tamil),
                    if (forecast.clearLevel == 0) Color(0xFF2E7D32) else if (forecast.clearLevel == 1) Color(0xFFEF6C00) else Color(0xFFC62828))
                forecast.summary(controller.tamil).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                Text(if (controller.tamil) forecast.transitTa else forecast.transitEn, style = MaterialTheme.typography.bodySmall)
                Text(forecast.bestWindowText(ZoneId.of(controller.primaryInput.zoneId.id), controller.tamil),
                    style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun LiveRpNowCard(controller: DesktopController) {
    val scope = rememberCoroutineScope()
    val chart = controller.liveChart ?: controller.primaryChart
    DesktopSection(L(controller.tamil, "Live RP Now", "இப்போது RP கிரக நிலைகள்")) {
        if (chart == null) Text(L(controller.tamil, "Calculate to refresh the current ruling planets.", "தற்போதைய கிரக நிலைகளுக்கு கணக்கிடு"))
        else {
            val lagna = RulingPlanets.lagnaLevels(chart)
            val moon = RulingPlanets.moonLevels(chart)
            DesktopKeyValue(L(controller.tamil, "Lagna", "லக்னம்"),
                "${chart.ascendantSidereal.formatDeg()} · ${chart.ascendantSidereal.signStar(controller.tamil)}")
            DesktopKeyValue(L(controller.tamil, "Lagna KP", "லக்ன KP"),
                listOf(lagna.signLord, lagna.starLord, lagna.subLord).joinToString(", ") { it.name(controller.tamil) })
            DesktopKeyValue(L(controller.tamil, "Moon KP", "சந்திர KP"),
                listOf(moon.signLord, moon.starLord, moon.subLord).joinToString(", ") { it.name(controller.tamil) })
            DesktopKeyValue(L(controller.tamil, "Sun / Moon now", "சூரியன் / சந்திரன் இப்போது"),
                "${chart.planet(Graha.SUN).siderealLon.formatDeg()} · ${chart.moon.siderealLon.formatDeg()}")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { controller.calculateForecast(scope) }) {
                Text(L(controller.tamil, "Refresh Today's Forecast", "இன்றைய கணிப்பைப் புதுப்பி"))
            }
            OutlinedButton(onClick = {
                val chooser = DesktopFileDialogs.savePdf("RP_Horoscope")
                if (chooser != null) {
                    val chartToExport = controller.primaryChart
                    if (chartToExport != null) {
                        val forecastToExport = controller.forecast
                        val tamil = controller.tamil
                        scope.launch {
                            withContext(Dispatchers.IO) { DesktopPdfExporter().horoscope(chartToExport, forecastToExport, tamil, chooser) }
                        }
                    }
                }
            }) { Text(L(controller.tamil, "Export PDF", "PDF பதிவிறக்கு")) }
        }
    }
}

private fun Double.formatDeg(): String = String.format(Locale.US, "%.4f°", this)
private fun Double.signStar(tamil: Boolean): String {
    val sign = Nakshatra.signIndexOf(this)
    val star = Nakshatra.starIndexOf(this)
    return "${Names.sign(sign, tamil)} · ${Names.star(star, tamil)}-${Nakshatra.padaOf(this)}"
}

@Composable
private fun DesktopChartDetails(chart: ChartResult, tamil: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        DesktopKeyValue(L(tamil, "Lagna", "லக்னம்"), chart.ascendantSidereal.signStar(tamil))
        DesktopKeyValue(L(tamil, "Moon / Rasi", "சந்திரன் / ராசி"), chart.moon.siderealLon.signStar(tamil))
        HorizontalDivider()
        Text(L(tamil, "Planetary longitudes · KP Star / Sub / Sub-Sub / Sub-Sub-Sub", "கோள் தீர்க்கங்கள் · KP நட்சத்திர / உப / உப-உப / உப-உப-உப"),
            fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
        chart.planets.filter { it.graha in Names.GRAHAS_9 }.forEach { planet ->
            Text("${planet.graha.name(tamil)}  ${planet.siderealLon.formatDeg()}  ${planet.siderealLon.signStar(tamil)}",
                style = MaterialTheme.typography.bodySmall)
            Text("  ${planet.starLord.name(tamil)} / ${planet.subLord.name(tamil)} / ${planet.subSubLord.name(tamil)} / ${planet.subSubSubLord.name(tamil)}",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HorizontalDivider()
        Text(L(tamil, "House cusps and significators", "பாவ தீர்க்கங்கள் மற்றும் காரகர்கள்"), fontWeight = FontWeight.Bold)
        com.universalrp.rpastrology.kp.KpSignificatorEngine.houseSignificators(chart).forEach { house ->
            Text("${L(tamil, "House", "வீடு")} ${house.house} · ${chart.cuspsSidereal[house.house - 1].formatDeg()} · " +
                "A ${house.levelA.joinToString(",") { it.short(tamil) }} · B ${house.levelB.joinToString(",") { it.short(tamil) }} · " +
                "C ${house.levelC.joinToString(",") { it.short(tamil) }} · D ${house.levelD.joinToString(",") { it.short(tamil) }} · E ${house.levelE.short(tamil)}",
                style = MaterialTheme.typography.labelSmall)
        }
        HorizontalDivider()
        Text(L(tamil, "Vimshottari Dasha / Bhukti / Antara", "விம்சோத்தரி தசா / புக்தி / அந்தரம்"), fontWeight = FontWeight.Bold)
        DesktopAstrology.dashaChain(chart).forEachIndexed { index, period ->
            val level = L(tamil, listOf("Dasha", "Bhukti", "Antara")[index.coerceAtMost(2)],
                listOf("தசை", "புக்தி", "அந்தரம்")[index.coerceAtMost(2)])
            Text("$level · ${period.lord.name(tamil)} · ${period.start} → ${period.end}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun DesktopPoruthamScreen(controller: DesktopController) {
    val scope = rememberCoroutineScope()
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(L(controller.tamil, "Porutham · Two-chart comparison", "பொருத்தம் · இரண்டு ஜாதக ஒப்பீடு"),
            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DesktopSection(L(controller.tamil, "Groom / native chart", "மணமகன் ஜாதகம்"), Modifier.weight(1f)) {
                DesktopBirthForm(controller)
            }
            DesktopSection(L(controller.tamil, "Bride / partner chart", "மணமகள் ஜாதகம்"), Modifier.weight(1f)) {
                DesktopBirthForm(controller, secondary = true)
            }
        }
        Button(onClick = { controller.compare(scope) }, modifier = Modifier.fillMaxWidth()) {
            if (controller.busy) CircularProgressIndicator(modifier = Modifier.padding(4.dp))
            else Text(L(controller.tamil, "Compare both charts", "இரண்டு ஜாதகங்களையும் ஒப்பிடு"))
        }
        DesktopError(controller.error)
        val data = controller.porutham
        if (data == null) {
            Text(L(controller.tamil, "The complete Android-compatible verdict and all five comparison boxes appear here.",
                "முழுமையான தீர்ப்பும் ஐந்து ஒப்பீட்டு பெட்டிகளும் இங்கே தோன்றும்."), style = MaterialTheme.typography.bodySmall)
        } else {
            DesktopOverallVerdict(data, controller.tamil)
            DesktopTenPorutham(data, controller.tamil)
            DesktopStellarComparison(data, controller.tamil)
            DesktopBlessingsComparison(data, controller.tamil)
            DesktopRelationshipsComparison(data, controller.tamil)
            DesktopKpComparison(data, controller.tamil)
            OutlinedButton(onClick = {
                val file = DesktopFileDialogs.savePdf("RP_Porutham")
                if (file != null) {
                    val tamil = controller.tamil
                    scope.launch {
                        withContext(Dispatchers.IO) { DesktopPdfExporter().porutham(data, tamil, file) }
                    }
                }
            }, modifier = Modifier.fillMaxWidth()) {
                Text(L(controller.tamil, "Export complete Porutham PDF", "முழு பொருத்தம் PDF ஐப் பதிவிறக்கு"))
            }
        }
    }
}

@Composable
private fun DesktopOverallVerdict(data: DesktopPorutham, tamil: Boolean) {
    val overall = data.overall
    val color = when (overall.verdict) {
        PoruthamEngine.OverallVerdictKind.STRONG -> Color(0xFF2E7D32)
        PoruthamEngine.OverallVerdictKind.MODERATE -> Color(0xFFEF6C00)
        PoruthamEngine.OverallVerdictKind.CAUTION -> Color(0xFFC62828)
    }
    DesktopSection(L(tamil, "Overall Verdict", "ஒட்டுமொத்த பொருத்தம்")) {
        DesktopPill(overall.verdict(tamil), color)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DesktopPill(L(tamil, "10-Porutham", "10-பொருத்தம்") + " (%.1f / 10)".format(Locale.ENGLISH, overall.score), color)
            DesktopPill(PoruthamEngine.rajjuLabel(overall.rajjuMet, tamil), color)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DesktopPill(PoruthamEngine.vedhaLabel(overall.vedhaMet, tamil), color)
            DesktopPill(L(tamil, "KP Lagna & Star", "KP லக்னம் & நட்சத்திரம்") + ": ${overall.stellarFavourableCount}/4", color)
        }
        Text(L(tamil, "Strengths", "சாதகமான அம்சங்கள்"), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
        overall.strengths(tamil).forEach { Text("✓ $it", style = MaterialTheme.typography.bodySmall) }
        Text(L(tamil, "Watch-outs", "கவனிக்க வேண்டியவை"), fontWeight = FontWeight.Bold, color = Color(0xFFB26A00))
        overall.watchouts(tamil).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
        Text(L(tamil, "Practical interpretation", "நடைமுறை விளக்கம்"), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(overall.interpretation(tamil), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun DesktopTenPorutham(data: DesktopPorutham, tamil: Boolean) {
    DesktopSection(L(tamil, "Ten Porutham · stacked scorecard", "10 பொருத்தங்கள் · அடுக்கப்பட்ட மதிப்பெண் அட்டை")) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DesktopPill(PoruthamEngine.rajjuLabel(data.ten.rajjuMet, tamil),
                if (data.ten.rajjuMet) Color(0xFF2E7D32) else Color(0xFFC62828))
            DesktopPill(PoruthamEngine.vedhaLabel(data.ten.vedhaMet, tamil),
                if (data.ten.vedhaMet) Color(0xFF2E7D32) else Color(0xFFC62828))
        }
        data.ten.rows.forEach { row ->
            Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(row.name(tamil), modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        DesktopPill(row.status.label(tamil), when (row.status) {
                            PoruthamEngine.Status.MATCH -> Color(0xFF2E7D32)
                            PoruthamEngine.Status.PARTIAL -> Color(0xFFEF6C00)
                            PoruthamEngine.Status.MISMATCH -> Color(0xFFC62828)
                        })
                    }
                    Text("${"%.1f".format(Locale.ENGLISH, row.score)} / 1 · ${row.detail(tamil)}", style = MaterialTheme.typography.bodySmall)
                    Text(row.explanation(tamil), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(PoruthamEngine.tenPoruthamPracticalNote(data.ten, tamil), style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DesktopStellarComparison(data: DesktopPorutham, tamil: Boolean) {
    val st = data.stellar
    val explanation = PoruthamEngine.stellarExplanation(st)
    DesktopSection(L(tamil, "Comparison box · Stellar Lagna & Star", "ஒப்பீட்டு பெட்டி · ஸ்டெல்லார் லக்னம் & நட்சத்திரம்")) {
        DesktopKeyValue(L(tamil, "Groom Lagna", "மணமகன் லக்னம்"), Names.sign(st.maleLagnaSign, tamil))
        DesktopKeyValue(L(tamil, "Bride Lagna", "மணமகள் லக்னம்"), Names.sign(st.femaleLagnaSign, tamil))
        DesktopKeyValue(L(tamil, "Groom→Bride", "மணமகன்→மணமகள்"), explanation.lagnaMaleToFemaleletForUi(tamil))
        DesktopKeyValue(L(tamil, "Bride→Groom", "மணமகள்→மணமகன்"), explanation.lagnaFemaleToMaleletForUi(tamil))
        DesktopKeyValue(L(tamil, "Lagna element", "லக்ன தத்துவம்"), explanation.lagnaElementletForUi(tamil))
        DesktopKeyValue(L(tamil, "Groom→Bride Star", "மணமகன்→மணமகள் நட்சத்திரம்"), explanation.starMaleToFemaleletForUi(tamil))
        DesktopKeyValue(L(tamil, "Bride→Groom Star", "மணமகள்→மணமகன் நட்சத்திரம்"), explanation.starFemaleToMaleletForUi(tamil))
        DesktopKeyValue(L(tamil, "Moon element", "சந்திர தத்துவம்"), explanation.moonElementletForUi(tamil))
        Text(explanation.summaryletForUi(tamil), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DesktopBlessingsComparison(data: DesktopPorutham, tamil: Boolean) {
    DesktopSection(L(tamil, "Comparison box · Blessings", "ஒப்பீட்டு பெட்டி · ஆசீர்வாதங்கள்")) {
        data.stellar.blessings.forEach { row ->
            DesktopKeyValue(if (tamil) row.nameTa else row.nameEn, "${row.maleHouses} / ${row.femaleHouses}")
            Text(row.meaning(tamil), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(PoruthamEngine.blessingsTakeaway(data.stellar, tamil), style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DesktopRelationshipsComparison(data: DesktopPorutham, tamil: Boolean) {
    val st = data.stellar
    val explanation = PoruthamEngine.relationshipExplanation(st)
    DesktopSection(L(tamil, "Comparison box · Relationships", "ஒப்பீட்டு பெட்டி · உறவுகள்")) {
        Text(explanation.header(tamil), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
        DesktopKeyValue(L(tamil, "5/7/11 · Groom", "5/7/11 · மணமகன்"), st.rel579Male.joinToString(",") { it.name(tamil) })
        DesktopKeyValue(L(tamil, "5/7/11 · Bride", "5/7/11 · மணமகள்"), st.rel579Female.joinToString(",") { it.name(tamil) })
        DesktopKeyValue(L(tamil, "6/8/12 · Groom", "6/8/12 · மணமகன்"), st.rel6812Male.joinToString(",") { it.name(tamil) })
        DesktopKeyValue(L(tamil, "6/8/12 · Bride", "6/8/12 · மணமகள்"), st.rel6812Female.joinToString(",") { it.name(tamil) })
        Text(explanation.takeaway(tamil), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun DesktopKpComparison(data: DesktopPorutham, tamil: Boolean) {
    val kp = data.kp
    DesktopSection(L(tamil, "Comparison box · KP Porutham", "ஒப்பீட்டு பெட்டி · KP பொருத்தம்")) {
        for (house in listOf(7, 5, 11)) {
            val maleLord = when (house) { 7 -> kp.maleCsl7; 5 -> kp.maleCsl5; else -> kp.maleCsl11 }
            val femaleLord = when (house) { 7 -> kp.femaleCsl7; 5 -> kp.femaleCsl5; else -> kp.femaleCsl11 }
            val maleHouses = when (house) { 7 -> kp.maleCsl7Houses; 5 -> kp.maleCsl5Houses; else -> kp.maleCsl11Houses }
            val femaleHouses = when (house) { 7 -> kp.femaleCsl7Houses; 5 -> kp.femaleCsl5Houses; else -> kp.femaleCsl11Houses }
            Text("${L(tamil, "House", "பாவம்")} $house · ${maleLord.name(tamil)} / ${femaleLord.name(tamil)}", fontWeight = FontWeight.Bold)
            Text(PoruthamEngine.cslRole(house, tamil) + " — " + PoruthamEngine.cslAssessment(maleHouses, tamil),
                style = MaterialTheme.typography.bodySmall)
            Text(PoruthamEngine.cslRole(house, tamil) + " — " + PoruthamEngine.cslAssessment(femaleHouses, tamil),
                style = MaterialTheme.typography.bodySmall)
        }
        Text(kp.punarpuNote(tamil), style = MaterialTheme.typography.bodySmall)
        Text(if (tamil) kp.verdictTa else kp.verdictEn, style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold)
    }
}

// Local selectors keep the UI code independent of Android's ExplainText.
private fun PoruthamEngine.StellarExplanation.lagnaMaleToFemaleletForUi(tamil: Boolean) = if (tamil) lagnaMaleToFemaleTa else lagnaMaleToFemaleEn
private fun PoruthamEngine.StellarExplanation.lagnaFemaleToMaleletForUi(tamil: Boolean) = if (tamil) lagnaFemaleToMaleTa else lagnaFemaleToMaleEn
private fun PoruthamEngine.StellarExplanation.starMaleToFemaleletForUi(tamil: Boolean) = if (tamil) starMaleToFemaleTa else starMaleToFemaleEn
private fun PoruthamEngine.StellarExplanation.starFemaleToMaleletForUi(tamil: Boolean) = if (tamil) starFemaleToMaleTa else starFemaleToMaleEn
private fun PoruthamEngine.StellarExplanation.lagnaElementletForUi(tamil: Boolean) = if (tamil) lagnaElementTa else lagnaElementEn
private fun PoruthamEngine.StellarExplanation.moonElementletForUi(tamil: Boolean) = if (tamil) moonElementTa else moonElementEn
private fun PoruthamEngine.StellarExplanation.summaryletForUi(tamil: Boolean) = if (tamil) summaryTa else summaryEn

@Composable
private fun DesktopPanchangamScreen(controller: DesktopController) {
    val scope = rememberCoroutineScope()
    var event by remember { mutableStateOf(MuhurthamEngine.EventType.MARRIAGE) }
    var eventMenu by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(L(controller.tamil, "Daily Panchangam & Muhurtham", "தினசரி பஞ்சாங்கம் & முகூர்த்தம்"),
            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        DesktopSection(L(controller.tamil, "Date and place", "தேதி மற்றும் இடம்")) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = controller.dailyDate.toString(), onValueChange = {
                    runCatching { LocalDate.parse(it) }.getOrNull()?.let { date -> controller.dailyDate = date }
                }, label = { Text(L(controller.tamil, "Date (yyyy-mm-dd)", "தேதி (yyyy-mm-dd)")) },
                    singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = controller.skyPlaceQuery, onValueChange = {
                    controller.skyPlaceQuery = it
                    controller.searchPlaces(it, sky = true)
                }, label = { Text(L(controller.tamil, "Place search", "இடத் தேடல்")) },
                    singleLine = true, modifier = Modifier.weight(1f))
            }
            if (controller.skyPlaceResults.isNotEmpty()) {
                controller.skyPlaceResults.forEach { place ->
                    TextButton(onClick = {
                        controller.skyPlace = place
                        controller.skyPlaceQuery = place.nameEn
                        controller.skyPlaceResults = emptyList()
                    }) { Text("${place.name(controller.tamil)} · ${place.lat}, ${place.lon}") }
                }
            }
            Button(onClick = { controller.calculateDaily(scope) }, modifier = Modifier.fillMaxWidth()) {
                if (controller.busy) CircularProgressIndicator(modifier = Modifier.padding(4.dp))
                else Text(L(controller.tamil, "Calculate daily Panchangam", "தினசரி பஞ்சாங்கம் கணக்கிடு"))
            }
            DesktopError(controller.error)
        }
        val day = controller.daily
        if (day == null) {
            Text(L(controller.tamil, "Choose a date and place, then calculate the almanac.", "தேதி மற்றும் இடத்தை தேர்ந்தெடுத்து பஞ்சாங்கம் கணக்கிடுங்கள்."))
        } else {
            DesktopDailyElements(day, controller.tamil)
            DesktopHoraPanchangam(day, controller.tamil)
            DesktopMuhurthamTools(controller, event, { event = it }, eventMenu, { eventMenu = it }, scope)
        }
    }
}

private fun instantTime(instant: java.time.Instant, zone: ZoneId): String =
    DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH).format(instant.atZone(zone))

@Composable
private fun DesktopDailyElements(day: DesktopDailyPanchangam, tamil: Boolean) {
    val zone = day.chart.input.zoneId
    val sun = day.chart.planet(Graha.SUN).siderealLon
    val moon = day.chart.moon.siderealLon
    DesktopSection(L(tamil, "Tithi · Nakshatra · Yoga · Karana", "திதி · நட்சத்திரம் · யோகம் · கரணம்")) {
        DesktopKeyValue(L(tamil, "Tithi", "திதி"), PanchangamEngine.tithiFullLabel(day.tithi.index, tamil))
        DesktopKeyValue(L(tamil, "Nakshatra", "நட்சத்திரம்"), "${Names.star(day.chart.moon.starIndex, tamil)}-${day.chart.moon.pada} · ${Names.sign(day.chart.moon.signIndex, tamil)}")
        DesktopKeyValue(L(tamil, "Yoga", "யோகம்"), PanchangamEngine.yogaName(day.yogaIndex, tamil))
        DesktopKeyValue(L(tamil, "Karana", "கரணம்"), PanchangamEngine.karanaName(day.karanaIndex, tamil))
        DesktopKeyValue(L(tamil, "Sun / Moon", "சூரியன் / சந்திரன்"), "${sun.formatDeg()} · ${moon.formatDeg()}")
    }
    DesktopSection(L(tamil, "Kalam and auspicious windows", "காளம் மற்றும் சுப நேரங்கள்")) {
        val labels = mapOf(
            PanchangamEngine.KalamKind.RAHU_KALAM to L(tamil, "Rahu Kalam", "ராகு காலம்"),
            PanchangamEngine.KalamKind.YAMAGANDAM to L(tamil, "Yamagandam", "எமகண்டம்"),
            PanchangamEngine.KalamKind.GULIKAI to L(tamil, "Kuligai", "குளிகை")
        )
        day.kalams.forEach { (kind, window) ->
            DesktopKeyValue(labels.getValue(kind), "${instantTime(window.first, zone)} – ${instantTime(window.second, zone)}")
        }
        DesktopKeyValue(L(tamil, "Abhijit Muhurtham", "அபிஜித் முகூர்த்தம்"),
            "${instantTime(day.abhijit.first, zone)} – ${instantTime(day.abhijit.second, zone)}")
        DesktopKeyValue(L(tamil, "Gowri Panchangam", "கௌரி பஞ்சாங்கம்"),
            day.gowri.name(tamil) + if (day.gowri.good) " ✓" else " ✗")
        Text(L(tamil, "Gowri slot legend", "கௌரி நேரப் பட்டியல்"), fontWeight = FontWeight.Bold)
        MuhurthamEngine.GowriSlot.entries.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                row.forEach { slot -> DesktopPill(slot.name(tamil) + if (slot.good) " ✓" else "", 
                    if (slot.good) Color(0xFF2E7D32) else Color(0xFF8C1D18)) }
            }
        }
    }
}

@Composable
private fun DesktopHoraPanchangam(day: DesktopDailyPanchangam, tamil: Boolean) {
    val zone = day.chart.input.zoneId
    DesktopSection(L(tamil, "Hora Panchangam · 24 hours", "ஹோரை பஞ்சாங்கம் · 24 மணி நேரங்கள்")) {
        day.horas.forEachIndexed { index, hora ->
            DesktopKeyValue("${index + 1}. ${hora.lord.name(tamil)}",
                "${instantTime(hora.start, zone)} – ${instantTime(hora.end, zone)}")
        }
    }
}

@Composable
private fun DesktopMuhurthamTools(
    controller: DesktopController,
    event: MuhurthamEngine.EventType,
    onEvent: (MuhurthamEngine.EventType) -> Unit,
    menuOpen: Boolean,
    onMenuOpen: (Boolean) -> Unit,
    scope: kotlinx.coroutines.CoroutineScope
) {
    DesktopSection(L(controller.tamil, "Muhurtham tools", "முகூர்த்தக் கருவிகள்")) {
        Box {
            OutlinedButton(onClick = { onMenuOpen(true) }) { Text("${L(controller.tamil, "Event", "நிகழ்வு")}: ${event.title(controller.tamil)} ▾") }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { onMenuOpen(false) }) {
                MuhurthamEngine.EventType.entries.forEach { item ->
                    DropdownMenuItem(text = { Text(item.title(controller.tamil)) }, onClick = {
                        onEvent(item); onMenuOpen(false)
                    })
                }
            }
        }
        Button(onClick = { controller.scanMuhurtham(scope, event) }, modifier = Modifier.fillMaxWidth()) {
            if (controller.busy) CircularProgressIndicator(modifier = Modifier.padding(4.dp))
            else Text(L(controller.tamil, "Find best windows · 3 days", "சிறந்த நேரங்களைத் தேடு · 3 நாட்கள்"))
        }
        controller.muhurthamWindows.forEach { window ->
            Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text("${window.score}/100 · ${window.csl.name(controller.tamil)} · ${window.horaLord.name(controller.tamil)}",
                        fontWeight = FontWeight.Bold)
                    Text("${instantTime(window.start, controller.daily?.chart?.input?.zoneId ?: ZoneId.of("Asia/Kolkata"))} – " +
                        instantTime(window.end, controller.daily?.chart?.input?.zoneId ?: ZoneId.of("Asia/Kolkata")))
                    Text(if (controller.tamil) window.reasoningTa else window.reasoningEn,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun DesktopSavedScreen(controller: DesktopController) {
    val scope = rememberCoroutineScope()
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(L(controller.tamil, "Saved Charts", "சேமித்த ஜாதகங்கள்"), style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold)
        DesktopSection(L(controller.tamil, "Android-compatible charts.json", "Android இணக்கமான charts.json")) {
            Text(L(controller.tamil,
                "Windows: %APPDATA%\\RP Astrology\\charts.json\nLinux: ~/.config/rp-astrology/charts.json",
                "Windows: %APPDATA%\\RP Astrology\\charts.json\nLinux: ~/.config/rp-astrology/charts.json"),
                style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { controller.saveCurrentChart() }) { Text(L(controller.tamil, "Save current chart", "தற்போதைய ஜாதகம் சேமி")) }
                OutlinedButton(onClick = {
                    val file = DesktopFileDialogs.openJson()
                    if (file != null) {
                        val loaded = DesktopChartStore(file).load()
                        controller.profiles = loaded
                        controller.notice = L(controller.tamil, "Opened ${loaded.size} charts", "${loaded.size} ஜாதகங்கள் திறக்கப்பட்டன")
                    }
                }) { Text(L(controller.tamil, "Open JSON", "JSON திற")) }
                OutlinedButton(onClick = {
                    val file = DesktopFileDialogs.saveJson()
                    if (file != null) {
                        DesktopChartStore(file).save(controller.profiles)
                        controller.notice = L(controller.tamil, "Saved ${file.name}", "${file.name} சேமிக்கப்பட்டது")
                    }
                }) { Text(L(controller.tamil, "Save JSON", "JSON சேமி")) }
            }
        }
        if (controller.profiles.isEmpty()) {
            Text(L(controller.tamil, "No saved charts yet. Save the current birth chart first.", "இதுவரை சேமித்த ஜாதகங்கள் இல்லை. முதலில் தற்போதைய ஜாதகத்தை சேமிக்கவும்."))
        } else {
            controller.profiles.forEach { profile ->
                DesktopSection(profile.name.ifBlank { profile.dateIso }) {
                    DesktopKeyValue(L(controller.tamil, "Date & time", "தேதி & நேரம்"), "${profile.dateIso} ${profile.timeHms}")
                    DesktopKeyValue(L(controller.tamil, "Place", "இடம்"), "${profile.placeLabel} · ${profile.lat}, ${profile.lon}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { controller.openProfile(profile, scope) }) { Text(L(controller.tamil, "Open", "திற")) }
                        OutlinedButton(onClick = { controller.deleteProfile(profile) }) { Text(L(controller.tamil, "Delete", "அழி")) }
                    }
                }
            }
        }
        DesktopNotice(controller.notice)
    }
}
