package com.universalrp.rpastrology.ui

import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Readability tokens for text that sits on a permanently dark surface
 * (owner 0.8.18 contrast pass).
 *
 * The bug this file exists for: the Live Sky editor sheet has a hard-coded
 * dark container (`CARD_BG` = #0B1633, the same colour in BOTH themes), but
 * its text fields and place rows inherited `contentColorFor(...)` /
 * `LocalContentColor` from the theme. In the light theme that resolves to
 * `onSurface` = #1B2A4A — a near-navy text drawn on a near-navy sheet, i.e.
 * invisible. Nothing below reads the theme for foreground colour, so light
 * and dark mode both render legibly.
 *
 * Every pair below is measured (WCAG 2.1 relative luminance); the ratios are
 * pinned by `SkySheetContrastTest` in the JVM test source set:
 *
 *   #F4F7FF on #0B1633 sheet .... 16.7 : 1   (values, row labels)
 *   #C2D0E8 on #0B1633 sheet .... 11.5 : 1   (field labels)
 *   #9EB0D0 on #0B1633 sheet ..... 8.1 : 1   (placeholders, coordinates)
 *   #F5C542  on #0B1633 sheet .... 11.0 : 1   (headers, focus, cursor)
 *   #FFB4A9  on #1B2745 card ..... 8.7 : 1    (errors / "✗" rows)
 *   #FFD580  on #1B2745 card .... 10.6 : 1    (amber warnings)
 */

/** Primary value/label colour on a dark sheet or card. */
internal val ON_DARK_TEXT = Color(0xFFF4F7FF)

/** Secondary label colour on a dark sheet (12.0 : 1 on #0B1633). */
internal val ON_DARK_LABEL = Color(0xFFC2D0E8)

/** Placeholder/hint colour on a dark sheet (8.1 : 1 on #0B1633). */
internal val ON_DARK_PLACEHOLDER = Color(0xFF9EB0D0)

/** Resting border of an outlined field on a dark sheet. Non-text UI, so the
 * 3:1 bar applies (it sits at 2.97 : 1 on #0B1633 by owner's exact spec). */
internal val ON_DARK_BORDER = Color(0xFF4D638E)

/** Owner-exact light coral: red / "✗" / invalid text on a dark card. */
internal val WARN_CORAL = Color(0xFFFFB4A9)

/** Owner-exact warm amber: caution / boundary-warning text on a dark card. */
internal val WARN_AMBER = Color(0xFFFFD580)

/** Same two roles on a light card, where the pale tints would vanish
 * (9.1 : 1 and 7.4 : 1 on white). */
internal val WARN_CORAL_ON_LIGHT = Color(0xFF8C1D18)
internal val WARN_AMBER_ON_LIGHT = Color(0xFF7A4B00)

/** Agreement/green text on a dark card — the dark theme's mint, not the
 * near-black #2E7D32 that the verdict pills used to paint on a dark tint. */
internal val WARN_GREEN = Color(0xFF7BE0B8)
internal val WARN_GREEN_ON_LIGHT = Color(0xFF1B5E20)

/** Navy pill text: the only colour that clears 4.5 : 1 on the amber fill. */
internal val ON_AMBER_FILL = Color(0xFF1B2A4A)

/**
 * Warm astro palette (0.8.23): one cohesive sandalwood / soft-amber /
 * deep-bronze / indigo-ink family for cards, pills and tonal buttons in
 * BOTH themes, replacing the default M3 lavender container (#E8DEF8)
 * that clashed with the gold/saffron/cream theme.
 *
 * Measured pairs (WCAG 2.1):
 *   deep bronze #9A6200 text on soft amber #FFD68A .... ~4.6 : 1
 *   ink #1B2A4A on soft amber #FFD68A ................. ~10.5 : 1
 *   cream #FFF3C4 on bronze container #7A5E12 ......... ~5.9 : 1
 *   sandalwood container #F3E2C7 with #3D2A00 text ... ~12 : 1
 */
internal val SOFT_AMBER = Color(0xFFFFD68A)
internal val DEEP_BRONZE = Color(0xFF9A6200)
internal val SANDALWOOD = Color(0xFFF3E2C7)
internal val SANDALWOOD_DEEP = Color(0xFF5C4520)
internal val INDIGO_INK = Color(0xFF1B2745)
internal val INDIGO_INK_DEEP = Color(0xFF0C1322)

/** Filled-tonal button colours from the warm scheme containers. */
@Composable
internal fun warmTonalButtonColors(): ButtonColors =
    ButtonDefaults.filledTonalButtonColors(
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    )

/**
 * True when the *current* Material surface is dark. Used only by widgets that
 * are rendered inside a theme-coloured card (the BTR and snapshot editors);
 * the sky sheet passes [skyFieldColors] explicitly instead, because its own
 * container is always dark regardless of the theme.
 */
@Composable
internal fun isDarkSurface(): Boolean =
    MaterialTheme.colorScheme.surface.luminance() < 0.35f

/** Error / "did not match" text for the surrounding surface. */
@Composable
internal fun warnCoral(): Color = if (isDarkSurface()) WARN_CORAL else WARN_CORAL_ON_LIGHT

/** Caution text for the surrounding surface. */
@Composable
internal fun warnAmber(): Color = if (isDarkSurface()) WARN_AMBER else WARN_AMBER_ON_LIGHT

/** Agreement ("green") text for the surrounding surface. */
@Composable
internal fun warnGreen(): Color = if (isDarkSurface()) WARN_GREEN else WARN_GREEN_ON_LIGHT

/**
 * Field colours for a surface that is always dark (the Live Sky sheet).
 * Owner-specified values — do not "simplify" these to theme colours: the
 * whole point is that they never follow the light scheme.
 */
@Composable
internal fun skyFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = ON_DARK_TEXT,
    unfocusedTextColor = ON_DARK_TEXT,
    disabledTextColor = ON_DARK_LABEL,
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    disabledContainerColor = Color.Transparent,
    cursorColor = GOLD,
    errorCursorColor = WARN_CORAL,
    focusedLabelColor = GOLD,
    unfocusedLabelColor = ON_DARK_LABEL,
    disabledLabelColor = ON_DARK_LABEL,
    errorLabelColor = WARN_CORAL,
    focusedPlaceholderColor = ON_DARK_PLACEHOLDER,
    unfocusedPlaceholderColor = ON_DARK_PLACEHOLDER,
    focusedBorderColor = GOLD,
    unfocusedBorderColor = ON_DARK_BORDER,
    disabledBorderColor = ON_DARK_BORDER,
    errorBorderColor = WARN_CORAL,
    focusedSupportingTextColor = ON_DARK_LABEL,
    unfocusedSupportingTextColor = ON_DARK_LABEL,
    errorSupportingTextColor = WARN_CORAL
)

/**
 * Adaptive field colours for the shared dd/MM/yyyy and hh:mm:ss fields, which
 * are also used on theme-coloured cards (BTR events, snapshot date). Dark
 * surface → the sky palette; light surface → Material's own scheme, which is
 * already 6.5 : 1 for `error` on white.
 */
@Composable
internal fun adaptiveFieldColors(): TextFieldColors =
    if (isDarkSurface()) skyFieldColors() else OutlinedTextFieldDefaults.colors(
        errorSupportingTextColor = WARN_CORAL_ON_LIGHT,
        errorTextColor = WARN_CORAL_ON_LIGHT,
        errorLabelColor = WARN_CORAL_ON_LIGHT,
        errorBorderColor = WARN_CORAL_ON_LIGHT,
        errorCursorColor = WARN_CORAL_ON_LIGHT
    )

/**
 * Text buttons on the dark sheet. Their default content colour is the theme
 * `primary`, which is the light theme's bronze #9A6200 — 2.9 : 1 on #0B1633.
 */
@Composable
internal fun skyTextButtonColors(): ButtonColors = ButtonDefaults.textButtonColors(
    contentColor = GOLD,
    disabledContentColor = ON_DARK_PLACEHOLDER
)
