package com.universalrp.rpastrology.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.sp

/** Android 0.8.27's warm sandalwood palette, shared by both desktop themes. */
private val LightColors = lightColorScheme(
    primary = Color(0xFF9A6200), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD68A), onPrimaryContainer = Color(0xFF3D2A00),
    secondary = Color(0xFF28365E), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF3E2C7), onSecondaryContainer = Color(0xFF3D2A00),
    tertiary = Color(0xFF1B5E20), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE3F0DF), onTertiaryContainer = Color(0xFF1B3A24),
    background = Color(0xFFFFFBF2), onBackground = Color(0xFF1B2A4A),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF1B2A4A),
    surfaceVariant = Color(0xFFFFE3B3), onSurfaceVariant = Color(0xFF5A4A2A),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFF8EC),
    surfaceContainer = Color(0xFFFFF1D6), surfaceContainerHigh = Color(0xFFFFE3B3),
    surfaceContainerHighest = Color(0xFFFFD9A0), outline = Color(0xFFB08954),
    error = Color(0xFFB3261E), errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF5C542), onPrimary = Color(0xFF1B2A4A),
    primaryContainer = Color(0xFF7A5E12), onPrimaryContainer = Color(0xFFFFF3C4),
    secondary = Color(0xFF8FD8FF), onSecondary = Color(0xFF0B2536),
    secondaryContainer = Color(0xFF5C4520), onSecondaryContainer = Color(0xFFFFE3B3),
    tertiary = Color(0xFF7BE0B8), onTertiary = Color(0xFF06301F),
    tertiaryContainer = Color(0xFF123B2A), onTertiaryContainer = Color(0xFFD9F5E5),
    background = Color(0xFF0C1322), onBackground = Color(0xFFF4F7FF),
    surface = Color(0xFF1B2745), onSurface = Color(0xFFF4F7FF),
    surfaceVariant = Color(0xFF2B3B63), onSurfaceVariant = Color(0xFFBCCBEF),
    surfaceContainerLowest = Color(0xFF141B33), surfaceContainerLow = Color(0xFF1B2745),
    surfaceContainer = Color(0xFF223158), surfaceContainerHigh = Color(0xFF2B3B63),
    surfaceContainerHighest = Color(0xFF35497A), outline = Color(0xFF5A6E9E),
    error = Color(0xFFFFB4AB), errorContainer = Color(0xFF5C1F1A),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val DesktopFont = FontFamily(Font("fonts/NotoSansTamil.ttf", FontWeight.Normal))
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
    labelSmall = BaseTypography.labelSmall.copy(fontFamily = DesktopFont)
)

@Composable
fun DesktopTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = DesktopTypography,
        content = content
    )
}

fun L(tamil: Boolean, english: String, tamilText: String): String = if (tamil) tamilText else english

@Composable
fun DesktopSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Card(modifier = modifier.fillMaxWidth(), colors = CardDefaults.cardColors()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
fun DesktopPill(text: String, background: Color, foreground: Color = Color.White) {
    Surface(shape = RoundedCornerShape(50), color = background, contentColor = foreground) {
        Text(text, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun DesktopKeyValue(label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(label, modifier = Modifier.width(190.dp), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun DesktopError(message: String?) {
    if (!message.isNullOrBlank()) {
        Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun DesktopNotice(message: String?) {
    if (!message.isNullOrBlank()) {
        Text(message, color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun DesktopSpacer(height: androidx.compose.ui.unit.Dp = 8.dp) = Spacer(Modifier.padding(vertical = height))
