package com.universalrp.sitekanakku

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

@Composable
fun ScreenHeader(title: String, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
fun LedgerStatusChip(active: Boolean, language: AppLanguage) {
    val colors = if (active) {
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(shape = RoundedCornerShape(50), color = colors.first) {
        Text(
            text = L10n.get(language, if (active) "active" else "archived"),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            color = colors.second,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun DatePickerButton(
    label: String,
    date: LocalDate,
    onDateChange: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    OutlinedButton(
        onClick = {
            DatePickerDialog(
                context,
                { _, year, month, dayOfMonth ->
                    onDateChange(LocalDate.of(year, month + 1, dayOfMonth))
                },
                date.year,
                date.monthValue - 1,
                date.dayOfMonth,
            ).show()
        },
        modifier = modifier,
    ) {
        Text(label.removeSuffix(":") + ": " + date.toString())
    }
}

@Composable
fun LedgerTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun CashDialog(
    title: String,
    initialAmount: Int,
    initialDate: LocalDate,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, Int, String?) -> Unit,
    helperText: String? = null,
) {
    var amountText by remember { mutableStateOf(if (initialAmount > 0) initialAmount.toString() else "") }
    var date by remember { mutableStateOf(initialDate) }
    var note by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                DatePickerButton(
                    L10n.get(language, "date"),
                    date,
                    { date = it },
                    Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                LedgerTextField(
                    value = amountText,
                    onValueChange = { value ->
                        amountText = value.filter { it in '0'..'9' }
                        invalid = false
                    },
                    label = L10n.get(language, "amount"),
                )
                Spacer(Modifier.height(8.dp))
                LedgerTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = L10n.get(language, "noteOptional"),
                )
                if (helperText != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(helperText, style = MaterialTheme.typography.bodySmall)
                }
                if (invalid) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        L10n.get(language, "invalidAmount"),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val amount = amountText.toIntOrNull()
                if (amount == null || amount <= 0) {
                    invalid = true
                } else {
                    onConfirm(date, amount, note.trim().ifEmpty { null })
                }
            }) {
                Text(L10n.get(language, "save"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(L10n.get(language, "cancel"))
            }
        },
    )
}
