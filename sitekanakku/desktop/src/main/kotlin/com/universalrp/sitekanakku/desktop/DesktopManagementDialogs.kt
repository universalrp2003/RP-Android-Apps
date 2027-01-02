package com.universalrp.sitekanakku.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.universalrp.sitekanakku.L10n
import com.universalrp.sitekanakku.LedgerActions
import com.universalrp.sitekanakku.Maistry
import com.universalrp.sitekanakku.Site
import com.universalrp.sitekanakku.WageRole
import java.time.DayOfWeek

@Composable
internal fun SiteEditorDialog(
    controller: DesktopController,
    initial: Site?,
    onDismiss: () -> Unit,
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var client by remember(initial?.id) { mutableStateOf(initial?.clientName.orEmpty()) }
    var location by remember(initial?.id) { mutableStateOf(initial?.location.orEmpty()) }
    var active by remember(initial?.id) { mutableStateOf(initial?.active ?: true) }
    var formError by remember { mutableStateOf<String?>(null) }
    DesktopDialog(
        title = desktopText(controller, if (initial == null) "Add site" else "Edit site",
            if (initial == null) "சைட் சேர்" else "சைட்டைத் திருத்து"),
        onDismiss = onDismiss,
        onConfirm = {
            if (name.isBlank()) formError = desktopText(controller, "Site name is required.", "சைட் பெயர் தேவை.")
            else {
                controller.update {
                    if (initial == null) LedgerActions.addSite(it, name, client, location)
                    else LedgerActions.updateSite(it, initial.id, name, client, location, active)
                }
                if (controller.error == null) onDismiss()
            }
        },
        confirmText = L10n.get(controller.language, "save"),
        cancelText = L10n.get(controller.language, "cancel"),
    ) {
        DesktopField(name, { name = it }, L10n.get(controller.language, "name"))
        DesktopField(client, { client = it }, L10n.get(controller.language, "clientName"))
        DesktopField(location, { location = it }, L10n.get(controller.language, "location"))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L10n.get(controller.language, "active"))
            Switch(checked = active, onCheckedChange = { active = it })
        }
        DesktopMessage(formError, error = true)
    }
}

@Composable
internal fun MaistryEditorDialog(
    controller: DesktopController,
    initial: Maistry?,
    onDismiss: () -> Unit,
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var phone by remember(initial?.id) { mutableStateOf(initial?.phone.orEmpty()) }
    var day by remember(initial?.id) { mutableStateOf(initial?.settlementDay ?: DayOfWeek.THURSDAY) }
    var active by remember(initial?.id) { mutableStateOf(initial?.active ?: true) }
    var formError by remember { mutableStateOf<String?>(null) }
    DesktopDialog(
        title = desktopText(controller, if (initial == null) "Add maistry" else "Edit maistry",
            if (initial == null) "மேஸ்திரி சேர்" else "மேஸ்திரியைத் திருத்து"),
        onDismiss = onDismiss,
        onConfirm = {
            if (name.isBlank()) formError = desktopText(controller, "Maistry name is required.", "மேஸ்திரியின் பெயர் தேவை.")
            else {
                controller.update {
                    if (initial == null) LedgerActions.addMaistry(it, name, phone, day)
                    else LedgerActions.updateMaistry(it, initial.id, name, phone, day, active)
                }
                if (controller.error == null) onDismiss()
            }
        },
        confirmText = L10n.get(controller.language, "save"),
        cancelText = L10n.get(controller.language, "cancel"),
    ) {
        DesktopField(name, { name = it }, L10n.get(controller.language, "name"))
        DesktopField(phone, { phone = it }, L10n.get(controller.language, "phone"))
        DesktopDropdown(
            label = L10n.get(controller.language, "settlementDay"), items = DayOfWeek.values().toList(),
            selected = day, onSelect = { day = it }, text = { L10n.day(controller.language, it) },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L10n.get(controller.language, "active"))
            Switch(checked = active, onCheckedChange = { active = it })
        }
        DesktopMessage(formError, error = true)
    }
}

@Composable
internal fun RoleEditorDialog(
    controller: DesktopController,
    ownerId: String,
    initial: WageRole?,
    onDismiss: () -> Unit,
) {
    var tamilName by remember(initial?.id) { mutableStateOf(initial?.nameTamil.orEmpty()) }
    var englishName by remember(initial?.id) { mutableStateOf(initial?.nameEnglish.orEmpty()) }
    var rate by remember(initial?.id) { mutableStateOf((initial?.dailyRate ?: 500).toString()) }
    var active by remember(initial?.id) { mutableStateOf(initial?.active ?: true) }
    var formError by remember { mutableStateOf<String?>(null) }
    DesktopDialog(
        title = desktopText(controller, if (initial == null) "Add work role" else "Edit work role",
            if (initial == null) "வேலை வகை சேர்" else "வேலை வகையைத் திருத்து"),
        onDismiss = onDismiss,
        onConfirm = {
            val dailyRate = rate.toIntOrNull()
            when {
                tamilName.isBlank() || englishName.isBlank() ->
                    formError = desktopText(controller, "Both role names are required.", "இரண்டு பெயர் மொழிகளும் தேவை.")
                dailyRate == null || dailyRate < 0 -> formError = desktopText(controller,
                    "Enter a non-negative daily rate.", "எதிர்மறை அல்லாத தினசரி கூலியை உள்ளிடவும்.")
                else -> {
                    controller.update {
                        if (initial == null) LedgerActions.addRole(it, ownerId, tamilName, englishName, dailyRate)
                        else LedgerActions.updateRole(it, initial.id, tamilName, englishName, dailyRate, active)
                    }
                    if (controller.error == null) onDismiss()
                }
            }
        },
        confirmText = L10n.get(controller.language, "save"),
        cancelText = L10n.get(controller.language, "cancel"),
    ) {
        DesktopField(tamilName, { tamilName = it }, desktopText(controller, "Tamil name", "தமிழ் பெயர்"))
        DesktopField(englishName, { englishName = it }, desktopText(controller, "English name", "ஆங்கில பெயர்"))
        DesktopField(rate, { rate = it }, L10n.get(controller.language, "dailyRate"))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L10n.get(controller.language, "active"))
            Switch(checked = active, onCheckedChange = { active = it })
        }
        DesktopMessage(formError, error = true)
    }
}
