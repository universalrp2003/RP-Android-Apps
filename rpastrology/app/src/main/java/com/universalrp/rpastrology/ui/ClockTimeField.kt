package com.universalrp.rpastrology.ui

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.universalrp.rpastrology.kp.SlashClock

/**
 * Visual transformation over raw hhmmss digits inserting ':' after hh and mm
 * (owner 0.8.17) — the time twin of [DateSlashVisualTransformation]. The
 * offset mapping keeps the cursor stable both ways, so backspace never jumps:
 * typing 075231 displays 07:52:31.
 */
class ClockColonVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = SlashClock.digitsOf(text.text)
        val transformed = SlashClock.displayOf(digits)
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val o = offset.coerceIn(0, digits.length)
                var r = o
                if (o > 2) r++
                if (o > 4) r++
                return r
            }

            override fun transformedToOriginal(offset: Int): Int {
                val o = offset.coerceIn(0, transformed.length)
                return transformed.subSequence(0, o).count { it != ':' }
            }
        }
        return TransformedText(AnnotatedString(transformed), mapping)
    }
}

/**
 * Editable `hh:mm:ss` field with auto-colons and strict validation.
 *
 * The AM/PM half lives in the caller's segmented toggle (the same instant can
 * be 12:07 AM or 12:07 PM), so this field only rejects impossible clock
 * readings: a real hour 1–12, minutes 0–59 and seconds 0–59. An invalid entry
 * shows an error and never reaches the ephemeris.
 */
@Composable
fun ClockTimeField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    tamil: Boolean,
    modifier: Modifier = Modifier,
    // Explicit colours (owner 0.8.18): the field also lives inside the
    // always-dark sky sheet, where the light theme's navy text would vanish.
    colors: TextFieldColors? = null
) {
    val digits = SlashClock.digitsOf(value)
    val complete = digits.length == 4 || digits.length == 6
    val invalid = complete && SlashClock.parse(digits, false) == null

    OutlinedTextField(
        value = digits,
        onValueChange = { raw -> onValueChange(SlashClock.displayOf(raw)) },
        label = { Text(label) },
        modifier = modifier,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        visualTransformation = ClockColonVisualTransformation(),
        isError = invalid,
        colors = colors ?: adaptiveFieldColors(),
        supportingText = {
            if (invalid) {
                Text(
                    if (tamil) "சரியான நேரத்தை உள்ளிடவும் (hh:mm:ss)"
                    else "Enter a valid time (hh:mm:ss)",
                    color = warnCoral()
                )
            }
        }
    )
}
