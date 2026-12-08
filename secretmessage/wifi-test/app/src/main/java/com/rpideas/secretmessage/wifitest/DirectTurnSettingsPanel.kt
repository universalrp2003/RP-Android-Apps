package com.rpideas.secretmessage.wifitest

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.sp
import com.rpideas.secretmessage.preview.ui.Accent
import com.rpideas.secretmessage.preview.ui.Ink
import com.rpideas.secretmessage.preview.ui.Muted

private const val TURN_URL_INPUT_ERROR = "Use one to eight turn: or turns: URLs on metered.ca, one per line. Copy them from your Open Relay ICE servers array."
private const val TURN_CREDENTIAL_INPUT_ERROR = "Enter the TURN username and password from the same Open Relay credential."
private const val TURN_URL_TOO_LONG_ERROR = "Each TURN URL is too long. Copy it again from the Open Relay ICE servers array."
private const val TURN_CREDENTIAL_TOO_LONG_ERROR = "The TURN username or password is too long. Copy it again from the Open Relay credential."

/** Phone to Phone only. The switch and its Keystore-encrypted credential persist across restarts. */
@Composable
internal fun DirectTurnSettingsPanel() {
    val active by DirectTurnSettings.active.collectAsState()
    val hasCredential by DirectTurnSettings.hasCredential.collectAsState()
    var showSetup by remember { mutableStateOf(false) }
    var settingsError by remember { mutableStateOf<String?>(null) }
    AppSection(tr("Direct call TURN test")) {
        AppNote(tr("TURN is off by default. It can relay voice or video when a direct network path fails."))
        AppNote(tr("Metered Open Relay may see IP addresses and call metadata. WebRTC media remains encrypted. The free service has no uptime guarantee and uses your account's 20 GB monthly quota."))
        if (hasCredential) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Use TURN for new calls"), color = Ink, fontSize = 14.sp)
                    Text(
                        tr(if (active) "On: saved and retained after restart" else "Off: saved credential retained for later"),
                        color = if (active) Accent else Muted,
                        fontSize = 11.sp,
                    )
                }
                Switch(
                    modifier = Modifier.semantics { contentDescription = "Use TURN for new calls" },
                    checked = active,
                    onCheckedChange = { enabled ->
                        val saved = if (enabled) DirectTurnSettings.enableSaved() else DirectTurnSettings.disable()
                        settingsError = if (saved) null else tr("Could not save the TURN setting. The previous setting was kept.")
                    },
                )
            }
            AppNote(tr("The credential is encrypted with this phone's Android Keystore and kept in private app storage. Turning TURN off does not clear it. Freeze stops calls without changing this setting."))
            OutlinedButton(onClick = { showSetup = true }, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Edit TURN credential"))
            }
        } else {
            AppNote(tr("TURN is off. New calls use Cloudflare and Google STUN only."))
            OutlinedButton(onClick = { showSetup = true }, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Set up free Open Relay TURN"))
            }
        }
        settingsError?.let { AppNote(it) }
        AppNote(tr("Existing calls are not changed. Start a new call after changing this switch."))
        OpenRelayLink()
    }
    if (showSetup) {
        DirectTurnSetupDialog(
            initial = DirectTurnSettings.savedConfiguration(),
            onDismiss = { showSetup = false },
        )
    }
}

@Composable
private fun DirectTurnSetupDialog(initial: DirectTurnConfiguration?, onDismiss: () -> Unit) {
    // Deliberately not rememberSaveable: credentials must not enter Android saved instance state.
    var urls by remember { mutableStateOf(initial?.urls?.joinToString("\n").orEmpty()) }
    var username by remember { mutableStateOf(initial?.username.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    fun clear() { urls = ""; username = ""; password = ""; error = null; onDismiss() }
    AlertDialog(
        onDismissRequest = { clear() },
        title = { Text(tr(if (initial == null) "Free Open Relay TURN test" else "Edit TURN credential")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(tr("Create your own free account at metered.ca/tools/openrelay. In the dashboard, create a TURN credential and open Show ICE Servers Array."))
                Text(tr("Copy only the turn: and turns: URLs, one per line, plus the username and password. Do not paste an API key or account Secret key. New credentials can take up to two minutes to work."))
                if (initial != null) {
                    Text(tr("Enter the password again to replace the saved credential. The existing password is never shown."))
                }
                OutlinedTextField(
                    value = urls,
                    onValueChange = { urls = it.take(8_192); error = null },
                    label = { Text(tr("TURN URLs (one per line)")) },
                    placeholder = { Text("turn:standard.relay.metered.ca:80\nturn:standard.relay.metered.ca:443\nturns:standard.relay.metered.ca:443?transport=tcp") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    singleLine = false,
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.take(512); error = null },
                    label = { Text(tr("TURN username")) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it.take(1_024); error = null },
                    label = { Text(tr("TURN password")) },
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                )
                error?.let { Text(it) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when (val result = DirectTurnConfiguration.parse(urls, username, password)) {
                    is DirectTurnParseResult.Valid -> {
                        if (DirectTurnSettings.enable(result.configuration)) clear()
                        else error = tr("Could not save the TURN credential. The previous setting was kept.")
                    }
                    is DirectTurnParseResult.Invalid -> error = when (result.reason) {
                        DirectTurnInputError.URLS -> tr(TURN_URL_INPUT_ERROR)
                        DirectTurnInputError.CREDENTIALS -> tr(TURN_CREDENTIAL_INPUT_ERROR)
                        DirectTurnInputError.URL_TOO_LONG -> tr(TURN_URL_TOO_LONG_ERROR)
                        DirectTurnInputError.CREDENTIALS_TOO_LONG -> tr(TURN_CREDENTIAL_TOO_LONG_ERROR)
                    }
                }
            }) { Text(tr("Save and turn on")) }
        },
        dismissButton = { TextButton(onClick = { clear() }) { Text(tr("Cancel")) } },
    )
}

@Composable
private fun OpenRelayLink() {
    val context = LocalContext.current
    TextButton(onClick = {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.metered.ca/tools/openrelay/")))
        }
    }) { Text(tr("Open Relay setup page")) }
}
