package com.universalrp.sitekanakku.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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

private val LightColors = lightColorScheme(
    primary = Color(0xFF285A46), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD8EADF), onPrimaryContainer = Color(0xFF173B2C),
    secondary = Color(0xFFB06B32), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF4E2CF), onSecondaryContainer = Color(0xFF4B2D16),
    tertiary = Color(0xFF315C8C), onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFFFBF4), onBackground = Color(0xFF1D2925),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF1D2925),
    surfaceVariant = Color(0xFFE7EEE9), onSurfaceVariant = Color(0xFF52615A),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF7FAF7),
    surfaceContainer = Color(0xFFF0F5F1), surfaceContainerHigh = Color(0xFFE7EEE9),
    surfaceContainerHighest = Color(0xFFDDE8E1), outline = Color(0xFF91A399),
    error = Color(0xFFB3261E), errorContainer = Color(0xFFF9DEDC),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9BD5B5), onPrimary = Color(0xFF103526),
    primaryContainer = Color(0xFF285A46), onPrimaryContainer = Color(0xFFE1F5E9),
    secondary = Color(0xFFF0B47D), onSecondary = Color(0xFF3B210D),
    secondaryContainer = Color(0xFF684326), onSecondaryContainer = Color(0xFFFFE4CC),
    tertiary = Color(0xFFB4CAE8), onTertiary = Color(0xFF172D49),
    background = Color(0xFF101915), onBackground = Color(0xFFEAF2ED),
    surface = Color(0xFF17231D), onSurface = Color(0xFFEAF2ED),
    surfaceVariant = Color(0xFF2A3A31), onSurfaceVariant = Color(0xFFB7C8BE),
    surfaceContainerLowest = Color(0xFF101915), surfaceContainerLow = Color(0xFF17231D),
    surfaceContainer = Color(0xFF1D2B24), surfaceContainerHigh = Color(0xFF26372E),
    surfaceContainerHighest = Color(0xFF30443A), outline = Color(0xFF71877A),
    error = Color(0xFFFFB4AB), errorContainer = Color(0xFF5C1F1A),
)

private val DesktopFont = FontFamily(
    Font("fonts/NotoSansTamil.ttf", FontWeight.Normal),
    Font("fonts/DejaVuSans.ttf", FontWeight.Normal),
)
private val BaseTypography = androidx.compose.material3.Typography()
private val DesktopTypography = androidx.compose.material3.Typography(
    displayLarge = BaseTypography.displayLarge.copy(fontFamily = DesktopFont),
    displayMedium = BaseTypography.displayMedium.copy(fontFamily = DesktopFont),
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = DesktopFont),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = DesktopFont),
    headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = DesktopFont),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = DesktopFont),
    titleLarge = BaseTypography.titleLarge.copy(fontFamily = DesktopFont),
    titleMedium = BaseTypography.titleMedium.copy(fontFamily = DesktopFont),
    titleSmall = BaseTypography.titleSmall.copy(fontFamily = DesktopFont),
    bodyLarge = BaseTypography.bodyLarge.copy(fontFamily = DesktopFont),
    bodyMedium = BaseTypography.bodyMedium.copy(fontFamily = DesktopFont),
    bodySmall = BaseTypography.bodySmall.copy(fontFamily = DesktopFont),
    labelLarge = BaseTypography.labelLarge.copy(fontFamily = DesktopFont),
    labelMedium = BaseTypography.labelMedium.copy(fontFamily = DesktopFont),
    labelSmall = BaseTypography.labelSmall.copy(fontFamily = DesktopFont),
)

@Composable
fun DesktopTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = DesktopTypography,
        content = content,
    )
}

@Composable
fun DesktopSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(modifier = modifier.fillMaxWidth(), colors = CardDefaults.cardColors()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
fun DesktopKeyValue(label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(label, modifier = Modifier.width(180.dp), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun DesktopMessage(message: String?, error: Boolean = false) {
    if (!message.isNullOrBlank()) {
        Text(message, color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun DesktopSurface(content: @Composable () -> Unit) {
    Surface(modifier = androidx.compose.ui.Modifier.fillMaxWidth(), content = content)
}
