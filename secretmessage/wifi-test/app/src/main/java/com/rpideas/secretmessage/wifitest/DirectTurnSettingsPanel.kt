package com.rpideas.secretmessage.wifitest

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation

private const val TURN_URL_INPUT_ERROR = "Use one to eight turn: or turns: URLs on metered.ca, one per line. Copy them from your Open Relay ICE servers array."
private const val TURN_CREDENTIAL_INPUT_ERROR = "Enter the TURN username and password from the same Open Relay credential."
private const val TURN_URL_TOO_LONG_ERROR = "Each TURN URL is too long. Copy it again from the Open Relay ICE servers array."
private const val TURN_CREDENTIAL_TOO_LONG_ERROR = "The TURN username or password is too long. Copy it again from the Open Relay credential."

/** Phone to Phone diagnostic only; credentials stay in process memory and TURN starts off. */
@Composable
internal fun DirectTurnSettingsPanel() {
    val active by DirectTurnSettings.active.collectAsState()
    var showSetup by remember { mutableStateOf(false) }
    AppSection(tr("Direct call TURN test")) {
        AppNote(tr("TURN is off by default. It can relay voice or video when a direct network path fails."))
        AppNote(tr("Metered Open Relay may see IP addresses and call metadata. WebRTC media remains encrypted. The free service has no uptime guarantee and uses your account's 20 GB monthly quota."))
        if (active) {
            AppNote(tr("TURN is on for new calls on this phone. Existing calls are not changed. It turns off when the app restarts or Freeze is enabled."))
            OutlinedButton(onClick = { DirectTurnSettings.disable() }, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Turn off and clear TURN"))
            }
        } else {
            AppNote(tr("TURN is off. New calls use Cloudflare and Google STUN only."))
            OutlinedButton(onClick = { showSetup = true }, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Set up free Open Relay TURN"))
            }
        }
        OpenRelayLink()
    }
    if (showSetup && !active) DirectTurnSetupDialog(onDismiss = { showSetup = false })
}

@Composable
private fun DirectTurnSetupDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    // Deliberately not rememberSaveable: credentials must not enter Android saved instance state.
    var urls by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    fun clear() { urls = ""; username = ""; password = ""; error = null; onDismiss() }
    AlertDialog(
        onDismissRequest = { clear() },
        title = { Text(tr("Free Open Relay TURN test")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(tr("Create your own free account at metered.ca/tools/openrelay. In the dashboard, create a TURN credential and open Show ICE Servers Array."))
                Text(tr("Copy only the turn: and turns: URLs, one per line, plus the username and password. Do not paste an API key or account Secret key. New credentials can take up to two minutes to work."))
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
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                error?.let { Text(it) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when (val result = DirectTurnConfiguration.parse(urls, username, password)) {
                    is DirectTurnParseResult.Valid -> {
                        DirectTurnSettings.enable(result.configuration)
                        clear()
                    }
                    is DirectTurnParseResult.Invalid -> error = when (result.reason) {
                        DirectTurnInputError.URLS -> tr(TURN_URL_INPUT_ERROR)
                        DirectTurnInputError.CREDENTIALS -> tr(TURN_CREDENTIAL_INPUT_ERROR)
                        DirectTurnInputError.URL_TOO_LONG -> tr(TURN_URL_TOO_LONG_ERROR)
                        DirectTurnInputError.CREDENTIALS_TOO_LONG -> tr(TURN_CREDENTIAL_TOO_LONG_ERROR)
                    }
                }
            }) { Text(tr("Enable for new calls")) }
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
