package com.universalrp.rpastrology.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.KpSignificatorEngine
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.Nakshatra
import com.universalrp.rpastrology.kp.Place
import com.universalrp.rpastrology.kp.RulingPlanets
import java.util.Locale

private val DesktopFont = FontFamily(
    Font("fonts/NotoSansTamil.ttf", FontWeight.Normal)
)

private val DefaultTypography = androidx.compose.material3.Typography()
private val DesktopTypography = androidx.compose.material3.Typography(
    displayLarge = DefaultTypography.displayLarge.copy(fontFamily = DesktopFont),
    displayMedium = DefaultTypography.displayMedium.copy(fontFamily = DesktopFont),
    displaySmall = DefaultTypography.displaySmall.copy(fontFamily = DesktopFont),
    headlineLarge = DefaultTypography.headlineLarge.copy(fontFamily = DesktopFont),
    headlineMedium = DefaultTypography.headlineMedium.copy(fontFamily = DesktopFont),
    headlineSmall = DefaultTypography.headlineSmall.copy(fontFamily = DesktopFont),
    titleLarge = DefaultTypography.titleLarge.copy(fontFamily = DesktopFont),
    titleMedium = DefaultTypography.titleMedium.copy(fontFamily = DesktopFont),
    titleSmall = DefaultTypography.titleSmall.copy(fontFamily = DesktopFont),
    bodyLarge = DefaultTypography.bodyLarge.copy(fontFamily = DesktopFont),
    bodyMedium = DefaultTypography.bodyMedium.copy(fontFamily = DesktopFont),
    bodySmall = DefaultTypography.bodySmall.copy(fontFamily = DesktopFont),
    labelLarge = DefaultTypography.labelLarge.copy(fontFamily = DesktopFont),
    labelMedium = DefaultTypography.labelMedium.copy(fontFamily = DesktopFont),
    labelSmall = DefaultTypography.labelSmall.copy(fontFamily = DesktopFont)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF315C8C),
    secondary = Color(0xFF7A5A32),
    background = Color(0xFFF7F9FC),
    surface = Color(0xFFFFFFFF),
    onBackground = Color(0xFF17202B),
    onSurface = Color(0xFF17202B)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9EB0D0),
    secondary = Color(0xFFFFD580),
    background = Color(0xFF101722),
    surface = Color(0xFF18232F),
    onBackground = Color(0xFFF4F7FF),
    onSurface = Color(0xFFF4F7FF)
)

private fun localized(english: String, tamil: String, isTamil: Boolean): String =
    if (isTamil) tamil else english

private fun degrees(value: Double): String = String.format(Locale.US, "%.4f°", value)

private fun signAndStar(longitude: Double, tamil: Boolean): String {
    val sign = Nakshatra.signIndexOf(longitude)
    val star = Nakshatra.starIndexOf(longitude)
    return "${Names.sign(sign, tamil)} · ${Names.star(star, tamil)} ${Nakshatra.padaOf(longitude)}"
}

private fun grahaList(values: List<Graha>, tamil: Boolean): String =
    if (values.isEmpty()) "—" else values.joinToString(", ") { it.name(tamil) }

/**
 * Phase 1 desktop window. The composable is deliberately stateless so the
 * headless screenshot test can render a real, already-computed native chart.
 */
@Composable
fun Phase1App(
    tamil: Boolean,
    dark: Boolean,
    onTamilChange: (Boolean) -> Unit = {},
    onDarkChange: (Boolean) -> Unit = {},
    name: String = "",
    onNameChange: (String) -> Unit = {},
    date: String = "1981-08-13",
    onDateChange: (String) -> Unit = {},
    time: String = "12:26:30",
    onTimeChange: (String) -> Unit = {},
    placeQuery: String = "Pallapatti",
    onPlaceQueryChange: (String) -> Unit = {},
    placeResults: List<Place> = emptyList(),
    onPlaceSelected: (Place) -> Unit = {},
    onCalculate: () -> Unit = {},
    chart: ChartResult? = null,
    liveChart: ChartResult? = null,
    calculating: Boolean = false,
    error: String? = null
) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = DesktopTypography
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            localized("RP Astrology", "ஆர்.பி. ஜோதிடம்", tamil),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            localized("Desktop Phase 1 · offline native Swiss Ephemeris", "டெஸ்க்டாப் Phase 1 · ஆஃப்லைன் native Swiss Ephemeris", tamil),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                        )
                    }
                    FilledTonalButton(onClick = { onTamilChange(!tamil) }) {
                        Text(if (tamil) "EN" else "தமிழ்")
                    }
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(onClick = { onDarkChange(!dark) }) {
                        Text(localized(if (dark) "Light" else "Dark", if (dark) "லைட்" else "டார்க்", tamil))
                    }
                }

                HorizontalDivider()

                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Text(
                            localized("Birth Details", "பிறப்பு விவரங்கள்", tamil),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = name,
                            onValueChange = onNameChange,
                            label = { Text(localized("Name", "பெயர்", tamil)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = date,
                            onValueChange = onDateChange,
                            label = { Text(localized("Date (yyyy-mm-dd)", "தேதி (yyyy-mm-dd)", tamil)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = time,
                            onValueChange = onTimeChange,
                            label = { Text(localized("Time (HH:mm:ss)", "நேரம் (HH:mm:ss)", tamil)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = placeQuery,
                            onValueChange = onPlaceQueryChange,
                            label = { Text(localized("Place search", "இடத் தேடல்", tamil)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (placeResults.isNotEmpty()) {
                            Card {
                                Column(modifier = Modifier.padding(4.dp)) {
                                    for (place in placeResults) {
                                        TextButton(onClick = { onPlaceSelected(place) }) {
                                            Text(
                                                "${place.name(tamil)}  ${place.lat}, ${place.lon}",
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Button(onClick = onCalculate, modifier = Modifier.fillMaxWidth()) {
                            if (calculating) CircularProgressIndicator(modifier = Modifier.padding(4.dp))
                            else Text(localized("Calculate birth chart", "ஜாதகம் கணக்கிடு", tamil))
                        }
                        error?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        LiveRpNowCard(liveChart, tamil)
                        BirthHoroscopeCard(chart, tamil)
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveRpNowCard(chart: ChartResult?, tamil: Boolean) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                localized("Live RP Now", "இப்போது RP கிரக நிலைகள்", tamil),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            val current = chart
            if (current == null) {
                Text(localized("Calculate to refresh the current ruling planets.", "தற்போதைய கிரக நிலைகளுக்கு கணக்கிடு", tamil))
            } else {
                val zone = current.input.zoneId
                val instant = current.input.localDateTime.atZone(zone).toInstant()
                val lagna = RulingPlanets.lagnaLevels(current)
                val moon = RulingPlanets.moonLevels(current)
                Text("${localized("Lagna", "லக்னம்", tamil)}: ${degrees(current.ascendantSidereal)} · ${signAndStar(current.ascendantSidereal, tamil)}")
                Text("${localized("Lagna KP", "லக்ன KP", tamil)}: ${grahaList(listOf(lagna.signLord, lagna.starLord, lagna.subLord), tamil)}")
                Text("${localized("Moon KP", "சந்திர KP", tamil)}: ${grahaList(listOf(moon.signLord, moon.starLord, moon.subLord), tamil)}")
                Text("${localized("Day lord", "நாள் அதிபதி", tamil)}: ${RulingPlanets.dayLordAt(instant, zone).name(tamil)}")
            }
        }
    }
}

@Composable
private fun BirthHoroscopeCard(chart: ChartResult?, tamil: Boolean) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                localized("Birth Horoscope", "பிறப்பு ஜாதகம்", tamil),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            val current = chart
            if (current == null) {
                Text(localized("No chart calculated yet.", "இன்னும் ஜாதகம் கணக்கிடப்படவில்லை.", tamil))
            } else {
                Text("${localized("Lagna", "லக்னம்", tamil)}: ${degrees(current.ascendantSidereal)} · ${signAndStar(current.ascendantSidereal, tamil)}")
                Text("${localized("Rasi", "ராசி", tamil)}: ${degrees(current.moon.siderealLon)} · ${signAndStar(current.moon.siderealLon, tamil)}")
                HorizontalDivider()
                Text(localized("Planetary longitudes (KP sidereal)", "கோள் தீர்க்கங்கள் (KP சித்திரை)", tamil), fontWeight = FontWeight.Bold)
                for (planet in current.planets.filter { it.graha in Names.GRAHAS_9 }) {
                    Text(
                        "${planet.graha.name(tamil)}  ${degrees(planet.siderealLon)}  ·  ${signAndStar(planet.siderealLon, tamil)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                HorizontalDivider()
                Text(localized("KP Significators", "KP காரகர்கள்", tamil), fontWeight = FontWeight.Bold)
                for (house in KpSignificatorEngine.houseSignificators(current)) {
                    Text(
                        "${localized("House", "வீடு", tamil)} ${house.house}: " +
                            "A ${grahaList(house.levelA, tamil)} · B ${grahaList(house.levelB, tamil)} · " +
                            "C ${grahaList(house.levelC, tamil)} · D ${grahaList(house.levelD, tamil)} · E ${house.levelE.name(tamil)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}
