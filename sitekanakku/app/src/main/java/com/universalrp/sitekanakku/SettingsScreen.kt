package com.universalrp.sitekanakku

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(data: LedgerData, onDataChange: (LedgerData) -> Unit) {
    val language = data.settings.language
    val context = LocalContext.current
    var aboutOpen by remember { mutableStateOf(false) }
    var businessName by remember(data.businessName) { mutableStateOf(data.businessName.orEmpty()) }
    var businessContact by remember(data.businessContact) { mutableStateOf(data.businessContact.orEmpty()) }
    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            try {
                val output = context.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("No backup output stream")
                output.use { it.write(LedgerCodec.encode(data).toByteArray(Charsets.UTF_8)) }
                Toast.makeText(context, L10n.get(language, "backupDone"), Toast.LENGTH_SHORT).show()
            } catch (error: Exception) {
                Toast.makeText(context, L10n.get(language, "exportError"), Toast.LENGTH_SHORT).show()
            }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("No restore input stream")
                val restored = input.bufferedReader(Charsets.UTF_8).use { LedgerCodec.decode(it.readText()) }
                onDataChange(restored)
                Toast.makeText(context, L10n.get(language, "restoreDone"), Toast.LENGTH_SHORT).show()
            } catch (error: Exception) {
                Toast.makeText(context, L10n.get(language, "restoreError"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            ScreenHeader(L10n.get(language, "settings"), L10n.get(language, "settingsDescription"))
        }
        item {
            SectionCard(L10n.get(language, "businessProfile")) {
                LedgerTextField(
                    value = businessName,
                    onValueChange = { businessName = it },
                    label = L10n.get(language, "businessOwnerName"),
                )
                Spacer(Modifier.height(8.dp))
                LedgerTextField(
                    value = businessContact,
                    onValueChange = { businessContact = it },
                    label = L10n.get(language, "businessContact"),
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        onDataChange(
                            LedgerActions.updateBusinessProfile(data, businessName, businessContact),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(L10n.get(language, "save")) }
            }
        }
        item {
            SectionCard(L10n.get(language, "language")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = language == AppLanguage.TAMIL,
                        onClick = { onDataChange(LedgerActions.setLanguage(data, AppLanguage.TAMIL)) },
                        label = { Text(L10n.get(language, "tamil")) },
                    )
                    Spacer(Modifier.width(4.dp))
                    FilterChip(
                        selected = language == AppLanguage.ENGLISH,
                        onClick = { onDataChange(LedgerActions.setLanguage(data, AppLanguage.ENGLISH)) },
                        label = { Text(L10n.get(language, "english")) },
                    )
                }
            }
        }
        item {
            SectionCard(L10n.get(language, "theme")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = !data.settings.darkTheme,
                        onClick = { onDataChange(LedgerActions.setDarkTheme(data, false)) },
                        label = { Text(L10n.get(language, "light")) },
                    )
                    Spacer(Modifier.width(4.dp))
                    FilterChip(
                        selected = data.settings.darkTheme,
                        onClick = { onDataChange(LedgerActions.setDarkTheme(data, true)) },
                        label = { Text(L10n.get(language, "dark")) },
                    )
                }
            }
        }
        item {
            SectionCard(L10n.get(language, "settings")) {
                Button(onClick = { backupLauncher.launch("sitekanakku-backup.json") }, modifier = Modifier.fillMaxWidth()) {
                    Text(L10n.get(language, "backupJson"))
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        restoreLauncher.launch(
                            arrayOf("application/json", "text/plain", "application/octet-stream"),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(L10n.get(language, "restoreJson")) }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { aboutOpen = true },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(L10n.get(language, "about")) }
            }
        }
        item {
            Column(Modifier.padding(vertical = 8.dp)) {
                Text(L10n.get(language, "offlineDescription"))
                Spacer(Modifier.height(6.dp))
                Text(L10n.get(language, "license"), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    if (aboutOpen) {
        AboutDialog(language = language, onDismiss = { aboutOpen = false })
    }
}
