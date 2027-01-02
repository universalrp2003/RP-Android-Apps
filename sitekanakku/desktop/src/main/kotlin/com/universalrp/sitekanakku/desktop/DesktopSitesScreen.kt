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
import com.universalrp.sitekanakku.L10n
import com.universalrp.sitekanakku.LedgerActions
import com.universalrp.sitekanakku.Money
import com.universalrp.sitekanakku.Site
import com.universalrp.sitekanakku.SiteReportCalculator

@Composable
fun DesktopSitesScreen(controller: DesktopController) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Site?>(null) }
    var deleting by remember { mutableStateOf<Site?>(null) }
    val selected = controller.data.site(controller.selectedSiteId.orEmpty())
    DesktopScreen(
        controller = controller,
        title = desktopText(controller, "Sites & reports", "சைட்கள் & அறிக்கைகள்"),
        subtitle = desktopText(controller, "Site-wise worker-day, role, maistry and date summaries.",
            "சைட் வாரியாக ஆள் நாட்கள், வேலை வகைகள், மேஸ்திரிகள் மற்றும் தேதி சுருக்கங்கள்."),
        filters = true,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { adding = true }) { Text(L10n.get(controller.language, "addSite")) }
            if (selected != null) OutlinedButton(onClick = {
                controller.exportCsv("attendance")
            }) { Text(desktopText(controller, "Export site CSV", "சைட் CSV ஏற்றுமதி")) }
        }
        if (selected == null) {
            if (controller.data.sites.isEmpty()) DesktopEmpty(L10n.get(controller.language, "noSites"))
            controller.data.sites.forEach { site ->
                val total = SiteReportCalculator.allTime(controller.data, site.id).totalLaborCost
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(site.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                site.clientName?.let { Text("${L10n.get(controller.language, "client")}: $it") }
                                site.location?.let { Text("${L10n.get(controller.language, "locationLabel")}: $it") }
                            }
                            Text(Money.format(total), style = MaterialTheme.typography.titleSmall)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { controller.selectedSiteId = site.id }) {
                                Text(L10n.get(controller.language, "report"))
                            }
                            TextButton(onClick = { editing = site }) { Text(L10n.get(controller.language, "editSite")) }
                            TextButton(onClick = { deleting = site }) {
                                Text(desktopText(controller, "Delete", "அழி"), color = MaterialTheme.colorScheme.error)
                            }
                            TextButton(onClick = {
                                controller.update { LedgerActions.setSiteActive(it, site.id, !site.active) }
                            }) { Text(L10n.get(controller.language, if (site.active) "archive" else "reactivate")) }
                        }
                    }
                }
            }
        } else {
            SiteReport(controller, selected)
        }
    }
    if (adding || editing != null) SiteEditorDialog(controller, editing, onDismiss = { adding = false; editing = null })
    deleting?.let { site ->
        DesktopConfirm(
            controller = controller,
            title = desktopText(controller, "Delete site", "சைட்டை நீக்க"),
            message = site.name,
            onDismiss = { deleting = null },
            onConfirm = {
                controller.update { DesktopLedgerActions.deleteSite(it, site.id) }
                if (controller.error == null) {
                    deleting = null
                    if (controller.selectedSiteId == site.id) controller.selectedSiteId = null
                }
            },
        )
    }
}

@Composable
private fun SiteReport(controller: DesktopController, site: Site) {
    val range = controller.range()
    val report = SiteReportCalculator.calculate(controller.data, site.id, range)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            TextButton(onClick = { controller.selectedSiteId = null }) {
                Text(desktopText(controller, "← All sites", "← அனைத்து சைட்கள்"))
            }
            Button(onClick = {
                controller.exportPdf(
                    desktopText(controller, "Site report", "சைட் அறிக்கை"),
                    DesktopReportText.site(controller.data, site, range, controller.language),
                    "site-report",
                )
            }) { Text(L10n.get(controller.language, "exportPdf")) }
            OutlinedButton(onClick = {
                val filtered = controller.filter().copy(siteId = site.id)
                val output = DesktopFileDialogs.saveCsv(java.io.File("site-report.csv"))
                if (output != null) {
                    output.writeText(DesktopCsvExporter.attendanceCsv(controller.data, filtered), Charsets.UTF_8)
                    controller.notice = desktopText(controller, "CSV export saved.", "CSV ஏற்றுமதி சேமிக்கப்பட்டது.")
                }
            }) { Text(desktopText(controller, "Export site CSV", "சைட் CSV ஏற்றுமதி")) }
        }
        DesktopSection(L10n.get(controller.language, "report")) {
            DesktopKeyValue(L10n.get(controller.language, "workerDays"), Money.formatCount(report.totalWorkerDays))
            DesktopKeyValue(L10n.get(controller.language, "laborCost"), Money.format(report.totalLaborCost))
        }
        DesktopSection(L10n.get(controller.language, "roleWise")) {
            if (report.roleBreakdowns.isEmpty()) DesktopEmpty(L10n.get(controller.language, "noEntries"))
            report.roleBreakdowns.forEach { role ->
                Text("${role.displayName(controller.language, controller.data.roles)}: " +
                    "${Money.formatCount(role.workerDays)} = ${Money.format(role.laborCost)}")
            }
        }
        DesktopSection(L10n.get(controller.language, "maistryWise")) {
            report.maistryBreakdowns.forEach { maistry ->
                Text("${maistry.maistryName}: ${Money.formatCount(maistry.workerDays)} " +
                    L10n.get(controller.language, "days") + " · ${Money.format(maistry.laborCost)}",
                    fontWeight = FontWeight.Bold)
                maistry.roles.forEach { role ->
                    Text("  ${role.displayName(controller.language, controller.data.roles)}: " +
                        "${Money.formatCount(role.workerDays)} = ${Money.format(role.laborCost)}")
                }
            }
        }
        DesktopSection(L10n.get(controller.language, "dateWise")) {
            report.dailyBreakdowns.forEach { day ->
                Text("${day.date}: ${Money.formatCount(day.workerDays)} · ${Money.format(day.laborCost)}")
                day.entries.forEach { entry ->
                    Text("  ${entry.displayName(controller.language, controller.data.roles)}: " +
                        "${Money.formatCount(entry.count)} × ${Money.format(entry.rateSnapshot.toDouble())}")
                }
            }
        }
    }
}
