package com.universalrp.sitekanakku.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.universalrp.sitekanakku.L10n
import com.universalrp.sitekanakku.LedgerActions
import com.universalrp.sitekanakku.Maistry
import com.universalrp.sitekanakku.Money
import com.universalrp.sitekanakku.Site
import com.universalrp.sitekanakku.WageRole

@Composable
fun DesktopSetupScreen(controller: DesktopController) {
    var addingSite by remember { mutableStateOf(false) }
    var editingSite by remember { mutableStateOf<Site?>(null) }
    var deletingSite by remember { mutableStateOf<Site?>(null) }
    var addingMaistry by remember { mutableStateOf(false) }
    var editingMaistry by remember { mutableStateOf<Maistry?>(null) }
    var deletingMaistry by remember { mutableStateOf<Maistry?>(null) }
    var addingRole by remember { mutableStateOf(false) }
    var editingRole by remember { mutableStateOf<WageRole?>(null) }
    var deletingRole by remember { mutableStateOf<WageRole?>(null) }
    var roleMaistryId by remember { mutableStateOf(controller.data.maistries.firstOrNull()?.id) }
    val roleOwner = controller.data.maistry(roleMaistryId.orEmpty()) ?: controller.data.maistries.firstOrNull()

    DesktopScreen(
        controller = controller,
        title = desktopText(controller, "Setup", "அமைப்பு"),
        subtitle = desktopText(controller, "Manage sites, maistries, work categories and daily rates.",
            "சைட்கள், மேஸ்திரிகள், வேலை வகைகள் மற்றும் தினசரி கூலிகளை நிர்வகிக்கவும்."),
    ) {
        DesktopSection(L10n.get(controller.language, "manageSites")) {
            controller.data.sites.forEach { site ->
                ManagementRow(
                    title = site.name,
                    detail = site.clientName?.let { "${L10n.get(controller.language, "client")}: $it" }
                        ?: site.location,
                    active = site.active,
                    onEdit = { editingSite = site },
                    onArchive = { controller.update { LedgerActions.setSiteActive(it, site.id, !site.active) } },
                    onDelete = { deletingSite = site },
                    controller = controller,
                )
            }
            Button(onClick = { addingSite = true }) { Text(L10n.get(controller.language, "addSite")) }
        }
        DesktopSection(L10n.get(controller.language, "manageMaistries")) {
            controller.data.maistries.forEach { maistry ->
                ManagementRow(
                    title = maistry.name,
                    detail = "${L10n.day(controller.language, maistry.settlementDay)}" +
                        (maistry.phone?.let { " · $it" } ?: ""),
                    active = maistry.active,
                    onEdit = { editingMaistry = maistry },
                    onArchive = { controller.update { LedgerActions.setMaistryActive(it, maistry.id, !maistry.active) } },
                    onDelete = { deletingMaistry = maistry },
                    controller = controller,
                )
            }
            Button(onClick = { addingMaistry = true }) { Text(L10n.get(controller.language, "addMaistry")) }
        }
        DesktopSection(L10n.get(controller.language, "rolesAndRates")) {
            if (controller.data.maistries.isEmpty()) DesktopEmpty(L10n.get(controller.language, "noMaistries"))
            else {
                DesktopDropdown(
                    label = L10n.get(controller.language, "selectMaistry"), items = controller.data.maistries,
                    selected = roleOwner, onSelect = { roleMaistryId = it.id }, text = { it.name },
                    modifier = Modifier.fillMaxWidth(),
                )
                roleOwner?.let { owner ->
                    controller.data.rolesFor(owner.id).forEach { role ->
                        ManagementRow(
                            title = role.name(controller.language),
                            detail = "${Money.format(role.dailyRate.toDouble())} / ${L10n.get(controller.language, "day")}",
                            active = role.active,
                            onEdit = { editingRole = role },
                            onArchive = { controller.update { LedgerActions.setRoleActive(it, role.id, !role.active) } },
                            onDelete = { deletingRole = role },
                            controller = controller,
                        )
                    }
                    Button(onClick = { addingRole = true }) { Text(L10n.get(controller.language, "addRole")) }
                }
            }
        }
    }
    if (addingSite || editingSite != null) SiteEditorDialog(controller, editingSite,
        onDismiss = { addingSite = false; editingSite = null })
    if (addingMaistry || editingMaistry != null) MaistryEditorDialog(controller, editingMaistry,
        onDismiss = { addingMaistry = false; editingMaistry = null })
    if ((addingRole && roleOwner != null) || editingRole != null) RoleEditorDialog(
        controller = controller,
        ownerId = editingRole?.maistryId ?: roleOwner?.id.orEmpty(),
        initial = editingRole,
        onDismiss = { addingRole = false; editingRole = null },
    )
    deletingSite?.let { site ->
        DesktopConfirm(controller, desktopText(controller, "Delete site", "சைட்டை நீக்க"), site.name,
            onDismiss = { deletingSite = null },
            onConfirm = {
                controller.update { DesktopLedgerActions.deleteSite(it, site.id) }
                if (controller.error == null) deletingSite = null
            })
    }
    deletingMaistry?.let { maistry ->
        DesktopConfirm(controller, desktopText(controller, "Delete maistry", "மேஸ்திரியை நீக்க"), maistry.name,
            onDismiss = { deletingMaistry = null },
            onConfirm = {
                controller.update { DesktopLedgerActions.deleteMaistry(it, maistry.id) }
                if (controller.error == null) deletingMaistry = null
            })
    }
    deletingRole?.let { role ->
        DesktopConfirm(controller, desktopText(controller, "Delete work role", "வேலை வகையை நீக்க"),
            role.name(controller.language), onDismiss = { deletingRole = null },
            onConfirm = {
                controller.update { DesktopLedgerActions.deleteRole(it, role.id) }
                if (controller.error == null) deletingRole = null
            })
    }
}

@Composable
private fun ManagementRow(
    title: String,
    detail: String?,
    active: Boolean,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    controller: DesktopController,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (!detail.isNullOrBlank()) Text(detail, style = MaterialTheme.typography.bodySmall)
                }
                Text(if (active) L10n.get(controller.language, "active") else L10n.get(controller.language, "archived"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                TextButton(onClick = onEdit) { Text(L10n.get(controller.language, "editSite")) }
                TextButton(onClick = onArchive) {
                    Text(L10n.get(controller.language, if (active) "archive" else "reactivate"))
                }
                TextButton(onClick = onDelete) {
                    Text(desktopText(controller, "Delete", "அழி"), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
