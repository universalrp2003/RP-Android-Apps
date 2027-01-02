package com.universalrp.sitekanakku.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.universalrp.sitekanakku.AttendanceEntry
import com.universalrp.sitekanakku.L10n
import com.universalrp.sitekanakku.Money
import java.time.LocalDate

@Composable
fun DesktopAttendanceScreen(controller: DesktopController) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<AttendanceEntry?>(null) }
    var deleting by remember { mutableStateOf<AttendanceEntry?>(null) }
    val entries = DesktopLedgerQueries.attendance(controller.data, controller.filter())
    DesktopScreen(
        controller = controller,
        title = desktopText(controller, "Attendance transactions", "வருகை பரிவர்த்தனைகள்"),
        subtitle = desktopText(controller, "Add, edit or delete count-based worker attendance.",
            "எண்ணிக்கை அடிப்படையிலான ஆள் வருகையைச் சேர்க்க, திருத்த அல்லது நீக்க."),
        filters = true,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { adding = true }) { Text(desktopText(controller, "+ Add attendance", "+ வருகை சேர்")) }
            OutlinedButton(onClick = { controller.exportCsv("attendance") }) {
                Text(desktopText(controller, "Export attendance CSV", "வருகை CSV ஏற்றுமதி"))
            }
        }
        if (entries.isEmpty()) DesktopEmpty(L10n.get(controller.language, "noEntries"))
        entries.forEach { entry ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${entry.date} · ${controller.data.site(entry.siteId)?.name ?: entry.siteId}",
                                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("${controller.data.maistry(entry.maistryId)?.name ?: entry.maistryId} · " +
                                entry.displayName(controller.language, controller.data.roles))
                        }
                        Text(Money.format(entry.laborCost), style = MaterialTheme.typography.titleSmall)
                    }
                    Text("${Money.formatCount(entry.count)} × ${Money.format(entry.rateSnapshot.toDouble())} / " +
                        L10n.get(controller.language, "day"))
                    entry.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { editing = entry }) { Text(L10n.get(controller.language, "editSite")) }
                        TextButton(onClick = { deleting = entry }) {
                            Text(desktopText(controller, "Delete", "அழி"), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
    if (adding || editing != null) {
        AttendanceEditorDialog(
            controller = controller,
            initial = editing,
            onDismiss = { adding = false; editing = null },
        )
    }
    deleting?.let { entry ->
        DesktopConfirm(
            controller = controller,
            title = desktopText(controller, "Delete attendance", "வருகையை நீக்க"),
            message = "${entry.date} · ${entry.displayName(controller.language, controller.data.roles)}",
            onDismiss = { deleting = null },
            onConfirm = {
                controller.update { DesktopLedgerActions.deleteAttendance(it, entry.id) }
                deleting = null
            },
        )
    }
}

@Composable
private fun AttendanceEditorDialog(
    controller: DesktopController,
    initial: AttendanceEntry?,
    onDismiss: () -> Unit,
) {
    val data = controller.data
    var dateText by remember(initial?.id) { mutableStateOf((initial?.date ?: controller.selectedDate).toString()) }
    var siteId by remember(initial?.id) { mutableStateOf(initial?.siteId ?: data.sites.firstOrNull()?.id) }
    var maistryId by remember(initial?.id) { mutableStateOf(initial?.maistryId ?: data.maistries.firstOrNull()?.id) }
    var roleId by remember(initial?.id) {
        mutableStateOf(initial?.roleId ?: data.rolesFor(maistryId.orEmpty()).firstOrNull()?.id)
    }
    var countText by remember(initial?.id) { mutableStateOf((initial?.count ?: 1.0).toString()) }
    var note by remember(initial?.id) { mutableStateOf(initial?.note.orEmpty()) }
    var formError by remember { mutableStateOf<String?>(null) }
    val roles = data.rolesFor(maistryId.orEmpty()).filter { it.active || it.id == initial?.roleId }
    DesktopDialog(
        title = desktopText(controller, if (initial == null) "Add attendance" else "Edit attendance",
            if (initial == null) "வருகை சேர்" else "வருகையைத் திருத்து"),
        onDismiss = onDismiss,
        onConfirm = {
            val date = runCatching { LocalDate.parse(dateText) }.getOrNull()
            val count = countText.toDoubleOrNull()
            when {
                date == null -> formError = desktopText(controller, "Enter a valid date.", "சரியான தேதியை உள்ளிடவும்.")
                siteId == null -> formError = desktopText(controller, "Select a site.", "ஒரு சைட்டைத் தேர்ந்தெடுக்கவும்.")
                maistryId == null -> formError = desktopText(controller, "Select a maistry.", "ஒரு மேஸ்திரியைத் தேர்ந்தெடுக்கவும்.")
                roleId == null -> formError = desktopText(controller, "Select a work role.", "ஒரு வேலை வகையைத் தேர்ந்தெடுக்கவும்.")
                count == null || count < 0 -> formError = desktopText(controller, "Enter a non-negative count.",
                    "எதிர்மறை அல்லாத எண்ணிக்கையை உள்ளிடவும்.")
                else -> {
                    controller.update {
                        if (initial == null) DesktopLedgerActions.addAttendance(
                            it, date, siteId!!, maistryId!!, roleId!!, count, note,
                        ) else DesktopLedgerActions.updateAttendance(
                            it, initial.id, count, note, date = date, siteId = siteId!!,
                            maistryId = maistryId!!, roleId = roleId!!,
                        )
                    }
                    if (controller.error == null) onDismiss()
                }
            }
        },
        confirmText = L10n.get(controller.language, "save"),
        cancelText = L10n.get(controller.language, "cancel"),
    ) {
        DesktopField(dateText, { dateText = it }, desktopText(controller, "Date (yyyy-mm-dd)", "தேதி (yyyy-mm-dd)"))
        DesktopDropdown(
            label = L10n.get(controller.language, "selectSite"), items = data.sites,
            selected = data.site(siteId.orEmpty()), onSelect = { siteId = it.id },
            text = { it.name }, modifier = Modifier.fillMaxWidth(),
        )
        DesktopDropdown(
            label = L10n.get(controller.language, "selectMaistry"), items = data.maistries,
            selected = data.maistry(maistryId.orEmpty()),
            onSelect = {
                maistryId = it.id
                roleId = data.rolesFor(it.id).firstOrNull()?.id
            },
            text = { it.name }, modifier = Modifier.fillMaxWidth(),
        )
        DesktopDropdown(
            label = desktopText(controller, "Work role", "வேலை வகை"), items = roles,
            selected = data.role(roleId.orEmpty()), onSelect = { roleId = it.id },
            text = { it.name(controller.language) }, modifier = Modifier.fillMaxWidth(),
        )
        DesktopField(countText, { countText = it }, L10n.get(controller.language, "count"))
        DesktopField(note, { note = it }, L10n.get(controller.language, "noteOptional"), singleLine = false)
        DesktopMessage(formError, error = true)
    }
}
