package com.universalrp.sitekanakku.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

fun desktopText(controller: DesktopController, english: String, tamil: String): String =
    if (controller.tamil) tamil else english

@Composable
fun DesktopScreen(
    controller: DesktopController,
    title: String,
    subtitle: String? = null,
    filters: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalButton(onClick = { controller.setLanguage(if (controller.tamil)
                com.universalrp.sitekanakku.AppLanguage.ENGLISH else com.universalrp.sitekanakku.AppLanguage.TAMIL) }) {
                Text(if (controller.tamil) "English" else "தமிழ்")
            }
            Spacer(Modifier.width(7.dp))
            OutlinedButton(onClick = { controller.setDark(!controller.dark) }) {
                Text(desktopText(controller, if (controller.dark) "Light" else "Dark",
                    if (controller.dark) "லைட்" else "டார்க்"))
            }
        }
        HorizontalDivider()
        if (filters) DesktopFilterBar(controller)
        content()
    }
}

@Composable
fun DesktopFilterBar(controller: DesktopController) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            OutlinedTextField(
                value = controller.query,
                onValueChange = { controller.query = it },
                label = { Text(desktopText(controller, "Search transactions", "பரிவர்த்தனைகளைத் தேட")) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = controller.rangeStartText,
                onValueChange = { controller.rangeStartText = it },
                label = { Text(desktopText(controller, "From (yyyy-mm-dd)", "தொடக்கம் (yyyy-mm-dd)")) },
                singleLine = true,
                modifier = Modifier.width(190.dp),
            )
            OutlinedTextField(
                value = controller.rangeEndText,
                onValueChange = { controller.rangeEndText = it },
                label = { Text(desktopText(controller, "To (yyyy-mm-dd)", "முடிவு (yyyy-mm-dd)")) },
                singleLine = true,
                modifier = Modifier.width(190.dp),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            TextButton(onClick = { controller.clearFilters() }) {
                Text(desktopText(controller, "Clear filters", "வடிகட்டிகளை அழி"))
            }
            OutlinedButton(onClick = { controller.exportCsv("ledger") }) {
                Text(desktopText(controller, "Export filtered CSV", "வடிகட்டிய CSV ஏற்றுமதி"))
            }
            Text(desktopText(controller, "Dates use yyyy-mm-dd; leave blank for all time.",
                "தேதிகள் yyyy-mm-dd; அனைத்து காலத்திற்கு காலியாக விடுங்கள்."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun <T> DesktopDropdown(
    label: String,
    items: List<T>,
    selected: T?,
    onSelect: (T) -> Unit,
    text: (T) -> String,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(selected?.let(text) ?: label, maxLines = 1)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(text(item)) },
                    onClick = { onSelect(item); expanded = false },
                )
            }
        }
    }
}

@Composable
fun DesktopField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun DesktopDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    confirmText: String,
    cancelText: String = "Cancel",
    content: @Composable ColumnScope.() -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        },
        confirmButton = { Button(onClick = onConfirm) { Text(confirmText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(cancelText) } },
    )
}

@Composable
fun DesktopConfirm(
    controller: DesktopController,
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DesktopDialog(
        title = title,
        onDismiss = onDismiss,
        onConfirm = onConfirm,
        confirmText = desktopText(controller, "Delete", "அழி"),
        cancelText = desktopText(controller, "Cancel", "ரத்து"),
    ) {
        Text(message)
    }
}

@Composable
fun DesktopEmpty(message: String) {
    Text(message, style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun DesktopSpacing(height: androidx.compose.ui.unit.Dp = 8.dp) = Spacer(Modifier.height(height))
