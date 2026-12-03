package com.rpideas.secretmessage.preview.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

internal val Night = Color(0xFF0B141A)
internal val Panel = Color(0xFF18262C)
internal val PanelRaised = Color(0xFF205142)
internal val Accent = Color(0xFF53D995)
internal val Warm = Color(0xFFFFD290)
internal val Ink = Color(0xFFF4F7F7)
internal val Muted = Color(0xFFB4C1C1)

// Brighter teal surfaces with high-contrast text, and distinct actions on the input deck.
internal val DeckBackground = Color(0xFF0A2530)
internal val ComposerBackground = Color(0xFF103944)
internal val ComposerBorder = Color(0xFF39747A)
internal val CanvasBackground = Color(0xFF071922)
internal val StrokeInk = Color(0xFF58EDE1)
internal val GlyphBackground = Color(0xFF0D2D38)
internal val KeyBackground = Color(0xFF17424C)
internal val KeyBorder = Color(0xFF477E83)
internal val KeyModifier = Color(0xFF28535D)
internal val KeyDelete = Color(0xFF49646D)
internal val SendGreen = Color(0xFF087D68)
internal val InsertBlue = Color(0xFF1166CC)
internal val DrawPurple = Color(0xFF6954D2)
internal val ToolGrey = Color(0xFF344F55)

@Composable
internal fun SecretMessageTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            secondary = Warm,
            background = Night,
            surface = Panel,
            onPrimary = Night,
            onSecondary = Night,
            onBackground = Ink,
            onSurface = Ink,
        ),
        content = content,
    )
}
