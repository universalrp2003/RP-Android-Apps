package com.universalrp.sitekanakku

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable
fun SitesScreen(data: LedgerData, onDataChange: (LedgerData) -> Unit) {
    val language = data.settings.language
    val context = LocalContext.current
    var selectedSiteId by remember { mutableStateOf<String?>(null) }
    val selected = data.sites.firstOrNull { it.id == selectedSiteId }

    if (selected == null) {
        val activeSites = data.sites.filter { it.active }
        val archivedSites = data.sites.filterNot { it.active }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { ScreenHeader(L10n.get(language, "sites")) }
            item { Text(L10n.get(language, "manageSites"), style = MaterialTheme.typography.titleMedium) }
            if (activeSites.isEmpty()) item { Text(L10n.get(language, "noSites")) }
            items(activeSites, key = { it.id }) { site -> SiteListCard(data, site, language, onSelect = { selectedSiteId = site.id }) }
            if (archivedSites.isNotEmpty()) {
                item { Text(L10n.get(language, "archived"), style = MaterialTheme.typography.titleMedium) }
            }
            items(archivedSites, key = { it.id }) { site -> SiteListCard(data, site, language, onSelect = { selectedSiteId = site.id }) }
        }
    } else {
        val currentSite = selected
        val today = LocalDate.now()
        var rangeMode by remember { mutableStateOf("all") }
        var customStart by remember { mutableStateOf(today.minusDays(6)) }
        var customEnd by remember { mutableStateOf(today) }
        val range = when (rangeMode) {
            "month" -> SettlementCalculator.monthRange(today)
            "custom" -> DateRange(customStart, customEnd)
            else -> DateRange()
        }
        val report = SiteReportCalculator.calculate(data, currentSite.id, range)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { selectedSiteId = null }) { Text("<") }
                    Text(currentSite.name, style = MaterialTheme.typography.headlineSmall)
                }
                if (!currentSite.clientName.isNullOrBlank()) {
                    Text(L10n.get(language, "client") + ": " + currentSite.clientName)
                }
                if (!currentSite.location.isNullOrBlank()) {
                    Text(L10n.get(language, "locationLabel") + ": " + currentSite.location)
                }
            }
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TextButton(onClick = { rangeMode = "all" }) {
                        Text(L10n.get(language, "allTime"), maxLines = 1, softWrap = false)
                    }
                    TextButton(onClick = { rangeMode = "month" }) {
                        Text(L10n.get(language, "thisMonth"), maxLines = 1, softWrap = false)
                    }
                    TextButton(onClick = { rangeMode = "custom" }) {
                        Text(L10n.get(language, "customRange"), maxLines = 1, softWrap = false)
                    }
                }
            }
            if (rangeMode == "custom") {
                item {
                    DatePickerButton(
                        L10n.get(language, "from"),
                        customStart,
                        {
                            customStart = it
                            if (customStart.isAfter(customEnd)) customEnd = customStart
                        },
                        Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    DatePickerButton(
                        L10n.get(language, "to"),
                        customEnd,
                        {
                            customEnd = it
                            if (customEnd.isBefore(customStart)) customStart = customEnd
                        },
                        Modifier.fillMaxWidth(),
                    )
                }
            }
            item {
                SectionCard(L10n.get(language, "report")) {
                    Text(L10n.get(language, "workerDays") + ": " + Money.formatCount(report.totalWorkerDays))
                    Text(L10n.get(language, "laborCost") + ": " + Money.format(report.totalLaborCost))
                }
            }
            item {
                SectionCard(L10n.get(language, "roleWise")) {
                    if (report.roleBreakdowns.isEmpty()) Text(L10n.get(language, "noEntries"))
                    report.roleBreakdowns.forEach { role -> Text(siteRoleLine(data, role, language)) }
                }
            }
            item {
                SectionCard(L10n.get(language, "maistryWise")) {
                    if (report.maistryBreakdowns.isEmpty()) Text(L10n.get(language, "noEntries"))
                    report.maistryBreakdowns.forEach { maistry ->
                        Text(maistry.maistryName + " · " + Money.formatCount(maistry.workerDays) + " " + L10n.get(language, "days"))
                        Text(Money.format(maistry.laborCost))
                        maistry.roles.forEach { role -> Text("  " + siteRoleLine(data, role, language)) }
                    }
                }
            }
            item {
                SectionCard(L10n.get(language, "dateWise")) {
                    if (report.dailyBreakdowns.isEmpty()) Text(L10n.get(language, "noEntries"))
                    report.dailyBreakdowns.forEach { day ->
                        Text(day.date.toString() + " · " + Money.format(day.laborCost))
                        day.entries.forEach { entry ->
                            Text("  " + entry.displayName(language, data.roles) + ": " + Money.formatCount(entry.count) + " × " + Money.format(entry.rateSnapshot.toDouble()))
                        }
                    }
                }
            }
            item {
                Button(onClick = {
                    ExportShare.shareText(context, ExportText.siteText(data, currentSite, range, language), language)
                }, modifier = Modifier.fillMaxWidth()) {
                    Text(L10n.get(language, "shareWhatsApp"))
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = {
                    ExportShare.sharePdf(context, "site-report.pdf", ExportText.sitePdfText(data, currentSite, range, language), language)
                }, modifier = Modifier.fillMaxWidth()) {
                    Text(L10n.get(language, "exportPdf"))
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = {
                    onDataChange(LedgerActions.setSiteActive(data, currentSite.id, !currentSite.active))
                    selectedSiteId = null
                }, modifier = Modifier.fillMaxWidth()) {
                    Text(L10n.get(language, if (currentSite.active) "archive" else "reactivate"))
                }
            }
        }
    }
}

@Composable
private fun SiteListCard(
    data: LedgerData,
    site: Site,
    language: AppLanguage,
    onSelect: () -> Unit,
) {
    val total = SiteReportCalculator.allTime(data, site.id).totalLaborCost
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = site.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!site.clientName.isNullOrBlank()) {
                            Text(
                                L10n.get(language, "client") + ": " + site.clientName,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (!site.location.isNullOrBlank()) {
                            Text(
                                L10n.get(language, "locationLabel") + ": " + site.location,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    LedgerStatusChip(site.active, language)
                }
                Text(
                    text = Money.format(total),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = onSelect,
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) { Text(L10n.get(language, "report")) }
        }
    }
}

private fun siteRoleLine(data: LedgerData, role: RoleTotal, language: AppLanguage): String {
    val rates = role.rateSnapshots.joinToString("/") { Money.format(it.toDouble()) }
    return role.displayName(language, data.roles) + ": " + Money.formatCount(role.workerDays) +
        " × " + rates + " = " + Money.format(role.laborCost)
}
