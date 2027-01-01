package com.universalrp.sitekanakku

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek

@Composable
fun SiteEditorDialog(
    initial: Site?,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onSave: (String, String?, String?, Boolean) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var client by remember { mutableStateOf(initial?.clientName.orEmpty()) }
    var location by remember { mutableStateOf(initial?.location.orEmpty()) }
    var active by remember { mutableStateOf(initial?.active ?: true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L10n.get(language, if (initial == null) "addSite" else "editSite")) },
        text = {
            Column {
                LedgerTextField(name, { name = it }, L10n.get(language, "name"))
                Spacer(Modifier.height(8.dp))
                LedgerTextField(
                    client,
                    { client = it },
                    L10n.get(language, if (client.isEmpty()) "clientName" else "client"),
                )
                Spacer(Modifier.height(8.dp))
                LedgerTextField(
                    location,
                    { location = it },
                    L10n.get(language, if (location.isEmpty()) "location" else "locationLabel"),
                )
                Spacer(Modifier.height(8.dp))
                ActiveRow(active, { active = it }, language)
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                onSave(name.trim(), client.trim().ifEmpty { null }, location.trim().ifEmpty { null }, active)
            }) { Text(L10n.get(language, "save")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(L10n.get(language, "cancel")) }
        },
    )
}

@Composable
fun MaistryEditorDialog(
    initial: Maistry?,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onSave: (String, String?, DayOfWeek, Boolean) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var phone by remember { mutableStateOf(initial?.phone.orEmpty()) }
    var day by remember { mutableStateOf(initial?.settlementDay ?: DayOfWeek.THURSDAY) }
    var active by remember { mutableStateOf(initial?.active ?: true) }
    var dayMenu by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L10n.get(language, if (initial == null) "addMaistry" else "editMaistry")) },
        text = {
            Column {
                LedgerTextField(name, { name = it }, L10n.get(language, "name"))
                Spacer(Modifier.height(8.dp))
                LedgerTextField(
                    phone,
                    { phone = it },
                    L10n.get(language, if (phone.isEmpty()) "phone" else "phoneLabel"),
                )
                Spacer(Modifier.height(8.dp))
                Text(L10n.get(language, "settlementDay"))
                Box {
                    OutlinedButton(onClick = { dayMenu = true }) {
                        Text(L10n.day(language, day))
                    }
                    DropdownMenu(expanded = dayMenu, onDismissRequest = { dayMenu = false }) {
                        DayOfWeek.values().forEach { item ->
                            DropdownMenuItem(
                                text = { Text(L10n.day(language, item)) },
                                onClick = {
                                    day = item
                                    dayMenu = false
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                ActiveRow(active, { active = it }, language)
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                onSave(name.trim(), phone.trim().ifEmpty { null }, day, active)
            }) { Text(L10n.get(language, "save")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(L10n.get(language, "cancel")) }
        },
    )
}

@Composable
fun RoleEditorDialog(
    initial: WageRole?,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onSave: (String, String, Int, Boolean) -> Unit,
) {
    var tamilName by remember { mutableStateOf(initial?.nameTamil.orEmpty()) }
    var englishName by remember { mutableStateOf(initial?.nameEnglish.orEmpty()) }
    var rate by remember { mutableStateOf((initial?.dailyRate ?: 500).toString()) }
    var active by remember { mutableStateOf(initial?.active ?: true) }
    val rateValue = rate.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L10n.get(language, if (initial == null) "addRole" else "editRole")) },
        text = {
            Column {
                LedgerTextField(tamilName, { tamilName = it }, L10n.get(language, "role") + " · தமிழ்")
                Spacer(Modifier.height(8.dp))
                LedgerTextField(englishName, { englishName = it }, L10n.get(language, "role") + " · English")
                Spacer(Modifier.height(8.dp))
                Text(L10n.get(language, "quickRoles"))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(LedgerActions.additionalRolePresets, key = { it.nameEnglish }) { preset ->
                        FilterChip(
                            selected = tamilName == preset.nameTamil && englishName == preset.nameEnglish,
                            onClick = {
                                tamilName = preset.nameTamil
                                englishName = preset.nameEnglish
                            },
                            label = { Text(preset.nameEnglish) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                LedgerTextField(
                    rate,
                    { value -> rate = value.filter { it in '0'..'9' } },
                    L10n.get(language, "dailyRate"),
                )
                Spacer(Modifier.height(8.dp))
                ActiveRow(active, { active = it }, language)
            }
        },
        confirmButton = {
            TextButton(enabled = tamilName.isNotBlank() && englishName.isNotBlank() && rateValue != null && rateValue >= 0, onClick = {
                onSave(tamilName.trim(), englishName.trim(), rateValue ?: 0, active)
            }) { Text(L10n.get(language, "save")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(L10n.get(language, "cancel")) }
        },
    )
}

@Composable
private fun ActiveRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit, language: AppLanguage) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(L10n.get(language, "active"), modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
