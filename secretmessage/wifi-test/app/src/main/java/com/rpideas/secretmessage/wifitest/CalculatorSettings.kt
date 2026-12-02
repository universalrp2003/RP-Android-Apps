package com.rpideas.secretmessage.wifitest

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun CalculatorSettings(enabled: Boolean, onEnabled: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    AppSection(tr("Calculator mode")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Open as a calculator"))
                AppNote(tr("Enter your PIN and tap equals to open Secret Message."))
            }
            Switch(modifier = Modifier.semantics { contentDescription = "Calculator mode" }, checked = enabled, enabled = !busy, onCheckedChange = { checked ->
                if (checked) dialog = true else {
                    if (CalculatorMode.disable(context)) {
                        onEnabled(false)
                        message = if (runCatching { CalculatorMode.syncLauncher(context) }.isSuccess) null else "Android could not update the launcher icon."
                    } else message = "Could not save this setting."
                }
            })
        }
        AppNote(tr("Android App info always says Calculator. When on, notifications are generic. Android can still expose package, permissions and microphone use; this is not a security audit."))
        message?.let { AppNote(tr(it)) }
    }
    if (dialog) {
        AlertDialog(onDismissRequest = { if (!busy) { dialog = false; pin = ""; confirm = "" } },
            title = { Text(tr("Set calculator PIN")) },
            text = {
                Column {
                    Text(tr("Use 6 to 16 digits. There is no PIN recovery. If you forget it, clearing app data may be necessary and deletes local identity and settings."))
                    OutlinedTextField(value = pin, onValueChange = { pin = it.filter(Char::isDigit).take(16) },
                        label = { Text(tr("PIN")) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                    OutlinedTextField(value = confirm, onValueChange = { confirm = it.filter(Char::isDigit).take(16) },
                        label = { Text(tr("Confirm PIN")) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                }
            },
            confirmButton = { TextButton(enabled = !busy && CalculatorMode.validPin(pin) && pin == confirm, onClick = {
                busy = true
                val chosen = pin
                scope.launch {
                    val saved = withContext(Dispatchers.Default) { runCatching { CalculatorMode.enable(context, chosen) }.getOrDefault(false) }
                    if (saved) {
                        onEnabled(true)
                        message = if (runCatching { CalculatorMode.syncLauncher(context) }.isSuccess) null else "Android could not update the launcher icon."
                        dialog = false; pin = ""; confirm = ""
                    } else message = "Could not save this setting."
                    busy = false
                }
            }) { Text(tr("Enable")) } },
            dismissButton = { TextButton(enabled = !busy, onClick = { dialog = false; pin = ""; confirm = "" }) { Text(tr("Cancel")) } })
    }
}
