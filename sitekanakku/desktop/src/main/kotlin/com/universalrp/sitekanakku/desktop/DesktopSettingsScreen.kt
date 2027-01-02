package com.universalrp.sitekanakku.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.universalrp.sitekanakku.AppLanguage
import com.universalrp.sitekanakku.L10n
import com.universalrp.sitekanakku.LedgerActions

@Composable
fun DesktopSettingsScreen(controller: DesktopController) {
    var businessName by remember(controller.data.businessName) {
        mutableStateOf(controller.data.businessName.orEmpty())
    }
    var businessContact by remember(controller.data.businessContact) {
        mutableStateOf(controller.data.businessContact.orEmpty())
    }
    DesktopScreen(
        controller = controller,
        title = L10n.get(controller.language, "settings"),
        subtitle = L10n.get(controller.language, "settingsDescription"),
    ) {
        DesktopSection(L10n.get(controller.language, "businessProfile")) {
            DesktopField(businessName, { businessName = it }, L10n.get(controller.language, "businessOwnerName"))
            DesktopField(businessContact, { businessContact = it }, L10n.get(controller.language, "businessContact"))
            Button(onClick = {
                controller.update { LedgerActions.updateBusinessProfile(it, businessName, businessContact) }
            }, modifier = Modifier.fillMaxWidth()) { Text(L10n.get(controller.language, "save")) }
        }
        DesktopSection(L10n.get(controller.language, "language")) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { controller.setLanguage(AppLanguage.TAMIL) },
                    enabled = controller.language != AppLanguage.TAMIL) { Text("தமிழ்") }
                OutlinedButton(onClick = { controller.setLanguage(AppLanguage.ENGLISH) },
                    enabled = controller.language != AppLanguage.ENGLISH) { Text("English") }
            }
        }
        DesktopSection(L10n.get(controller.language, "theme")) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { controller.setDark(false) }, enabled = controller.dark) {
                    Text(L10n.get(controller.language, "light"))
                }
                OutlinedButton(onClick = { controller.setDark(true) }, enabled = !controller.dark) {
                    Text(L10n.get(controller.language, "dark"))
                }
            }
        }
        DesktopSection(L10n.get(controller.language, "settings")) {
            Button(onClick = { controller.backupJson() }, modifier = Modifier.fillMaxWidth()) {
                Text(L10n.get(controller.language, "backupJson"))
            }
            OutlinedButton(onClick = { controller.restoreJson() }, modifier = Modifier.fillMaxWidth()) {
                Text(L10n.get(controller.language, "restoreJson"))
            }
            OutlinedButton(onClick = { controller.exportCsv("ledger") }, modifier = Modifier.fillMaxWidth()) {
                Text(desktopText(controller, "Export all ledger CSV", "அனைத்து கணக்கையும் CSV ஏற்றுமதி"))
            }
            OutlinedButton(onClick = {
                controller.exportPdf(
                    desktopText(controller, "Site Ledger report", "சைட் கணக்கு அறிக்கை"),
                    DesktopReportText.ledger(controller.data, controller.range(), controller.language),
                )
            }, modifier = Modifier.fillMaxWidth()) { Text(L10n.get(controller.language, "exportPdf")) }
        }
        DesktopSection(desktopText(controller, "Local storage", "உள்ளூர் சேமிப்பு")) {
            Text(controller.store.path, style = MaterialTheme.typography.bodySmall)
            Text(desktopText(controller,
                "Windows: %APPDATA%\\Site Ledger\\ledger.json\nLinux: ~/.config/site-ledger/ledger.json",
                "விண்டோஸ்: %APPDATA%\\Site Ledger\\ledger.json\nலினக்ஸ்: ~/.config/site-ledger/ledger.json"),
                style = MaterialTheme.typography.bodySmall)
            Text(L10n.get(controller.language, "offlineDescription"), style = MaterialTheme.typography.bodySmall)
            Text(L10n.get(controller.language, "license"), style = MaterialTheme.typography.bodySmall)
        }
        DesktopMessage(controller.error, error = true)
        DesktopMessage(controller.notice)
    }
}
