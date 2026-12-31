package com.universalrp.rpastrology.ui

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.sp
import com.universalrp.rpastrology.kp.SlashDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Visual transformation over raw ddMMyyyy digits inserting '/'
 * after dd and MM (owner 0.8.3). Proper OffsetMapping both ways
 * keeps the cursor stable and backspace smooth (zero jumping):
 * typing 13081981 displays 13/08/1981.
 */
class DateSlashVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = SlashDate.digitsOf(text.text)
        val transformed = SlashDate.displayOf(digits)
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
                return transformed.subSequence(0, o).count { it != '/' }
            }
        }
        return TransformedText(AnnotatedString(transformed), mapping)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SlashDateFieldCore(
    text: String,
    onTextChange: (String) -> Unit,
    onPickedDate: (LocalDate) -> Unit,
    label: String,
    tamil: Boolean,
    modifier: Modifier = Modifier,
    showPickerButton: Boolean = true,
    // Explicit colours (owner 0.8.18): the field is used both on the
    // theme-coloured cards and inside the always-dark sky sheet.
    colors: TextFieldColors? = null
) {
    // Dialog button labels come from the app-language flag directly:
    // stringResource inside a Dialog does not reliably inherit the
    // per-app localized context.
    val okText = if (tamil) "சரி" else "OK"
    val cancelText = if (tamil) "ரத்து" else "Cancel"
    var showPicker by remember { mutableStateOf(false) }
    val digits = SlashDate.digitsOf(SlashDate.toDisplayText(text))
    val parsed = if (digits.length == 8) SlashDate.parseDigits(digits) else null
    val invalid = digits.length == 8 && parsed == null

    OutlinedTextField(
        value = digits,
        onValueChange = { raw -> onTextChange(SlashDate.displayOf(raw)) },
        label = { Text(label) },
        modifier = modifier,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        visualTransformation = DateSlashVisualTransformation(),
        isError = invalid,
        colors = colors ?: adaptiveFieldColors(),
        supportingText = {
            if (invalid) {
                Text(
                    if (tamil) "சரியான தேதியை உள்ளிடவும் (dd/MM/yyyy)"
                    else "Enter a valid date (dd/MM/yyyy)",
                    color = warnCoral()
                )
            }
        },
        trailingIcon = {
            if (showPickerButton) {
                IconButton(onClick = { showPicker = true }) {
                    Text("📅", fontSize = 16.sp)
                }
            }
        }
    )

    if (showPicker) {
        // Bidirectional sync: a fully typed date pre-selects here.
        val initial = parsed ?: SlashDate.parse(text) ?: LocalDate.now()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = SlashDate.pickerSafe(initial).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = SlashDate.PICKER_YEARS
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { ms ->
                            onPickedDate(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate())
                        }
                        showPicker = false
                    }
                ) { Text(okText) }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text(cancelText) }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

/**
 * String-backed auto-slash date field: [value] is the displayed
 * dd/MM/yyyy text (partial while typing). Parents parse with
 * [SlashDate.parse] (accepts both dd/MM/yyyy and saved yyyy-MM-dd).
 */
@Composable
fun AutoSlashDateField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    tamil: Boolean,
    modifier: Modifier = Modifier,
    showPickerButton: Boolean = true,
    colors: TextFieldColors? = null
) {
    SlashDateFieldCore(
        text = value,
        onTextChange = onValueChange,
        onPickedDate = { picked -> onValueChange(SlashDate.format(picked)) },
        label = label,
        tamil = tamil,
        modifier = modifier,
        showPickerButton = showPickerButton,
        colors = colors
    )
}

/**
 * LocalDate-backed auto-slash date field: typing keeps partial
 * text locally and reports only complete valid dates; the 📅
 * Material3 picker pre-selects the typed date and picking fills
 * dd/MM/yyyy text. External programmatic changes sync into the text.
 */
@Composable
fun AutoSlashDateField(
    date: LocalDate?,
    onDateChange: (LocalDate?) -> Unit,
    label: String,
    tamil: Boolean,
    modifier: Modifier = Modifier,
    showPickerButton: Boolean = true,
    colors: TextFieldColors? = null
) {
    var text by remember { mutableStateOf(date?.let { SlashDate.format(it) } ?: "") }
    LaunchedEffect(date) {
        if (SlashDate.parse(text) != date) {
            text = date?.let { SlashDate.format(it) } ?: ""
        }
    }
    SlashDateFieldCore(
        text = text,
        onTextChange = { newDisplay ->
            text = newDisplay
            val parsed = SlashDate.parse(newDisplay)
            if (parsed != null) {
                onDateChange(parsed)
            } else if (newDisplay.isBlank()) {
                onDateChange(null)
            }
        },
        onPickedDate = { picked ->
            text = SlashDate.format(picked)
            onDateChange(picked)
        },
        label = label,
        tamil = tamil,
        modifier = modifier,
        showPickerButton = showPickerButton,
        colors = colors
    )
}
