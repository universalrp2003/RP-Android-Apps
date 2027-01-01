package com.universalrp.sitekanakku

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import java.time.LocalDate

@Composable
fun DailyEntryScreen(data: LedgerData, onDataChange: (LedgerData) -> Unit) {
    val language = data.settings.language
    val today = LocalDate.now()
    var selectedDate by remember { mutableStateOf(today) }
    var selectedSiteId by remember { mutableStateOf<String?>(null) }
    var selectedMaistryId by remember { mutableStateOf<String?>(null) }
    val activeSites = data.sites.filter { it.active }
    val activeMaistries = data.maistries.filter { it.active }
    val site = activeSites.firstOrNull { it.id == selectedSiteId } ?: activeSites.firstOrNull()
    val maistry = activeMaistries.firstOrNull { it.id == selectedMaistryId } ?: activeMaistries.firstOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            val businessName = data.businessName
            ScreenHeader(
                title = businessName ?: L10n.get(language, "dailyEntry"),
                subtitle = businessName?.let { L10n.get(language, "dailyEntry") },
            )
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { selectedDate = selectedDate.minusDays(1) }) {
                    Text("<")
                }
                DatePickerButton(
                    L10n.get(language, "date"),
                    selectedDate,
                    { selectedDate = it },
                    Modifier.weight(1f),
                )
                TextButton(onClick = { selectedDate = selectedDate.plusDays(1) }) {
                    Text(">")
                }
            }
            TextButton(onClick = { selectedDate = today }) {
                Text(L10n.get(language, "today"))
            }
        }
        item {
            Text(L10n.get(language, "site"), style = MaterialTheme.typography.titleSmall)
            if (activeSites.isEmpty()) {
                Text(L10n.get(language, "noSites"))
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(activeSites, key = { it.id }) { item ->
                        FilterChip(
                            selected = site?.id == item.id,
                            onClick = { selectedSiteId = item.id },
                            label = { Text(item.name) },
                        )
                    }
                }
            }
        }
        item {
            Text(L10n.get(language, "maistry"), style = MaterialTheme.typography.titleSmall)
            if (activeMaistries.isEmpty()) {
                Text(L10n.get(language, "noMaistries"))
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(activeMaistries, key = { it.id }) { item ->
                        FilterChip(
                            selected = maistry?.id == item.id,
                            onClick = { selectedMaistryId = item.id },
                            label = { Text(item.name) },
                        )
                    }
                }
            }
        }

        if (site != null && maistry != null) {
            val currentSite = site
            val currentMaistry = maistry
            val roles = data.roles.filter { it.maistryId == currentMaistry.id && it.active }
            val entries = data.attendanceEntries.filter {
                it.date == selectedDate && it.siteId == currentSite.id && it.maistryId == currentMaistry.id
            }
            if (roles.isEmpty()) {
                item { Text(L10n.get(language, "noRoles")) }
            }
            items(roles, key = { it.id }) { role ->
                val roleEntries = entries.filter { it.roleId == role.id }
                val count = roleEntries.sumOf { it.count }
                val subtotal = roleEntries.sumOf { it.laborCost }
                val displayRate = roleEntries.firstOrNull()?.rateSnapshot ?: role.dailyRate
                fun change(delta: Double) {
                    val nextCount = (count + delta).coerceAtLeast(0.0)
                    onDataChange(
                        LedgerActions.upsertAttendance(
                            data = data,
                            date = selectedDate,
                            siteId = currentSite.id,
                            maistryId = currentMaistry.id,
                            roleId = role.id,
                            count = nextCount,
                            note = roleEntries.firstOrNull()?.note,
                        ),
                    )
                }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(role.name(language), style = MaterialTheme.typography.titleMedium)
                                Text(Money.format(displayRate.toDouble()) + " / " + L10n.get(language, "day"))
                            }
                            Text(Money.format(subtotal), style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { change(-0.5) }) { Text("-") }
                            Text(
                                Money.formatCount(count),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(horizontal = 8.dp),
                            )
                            TextButton(onClick = { change(0.5) }) { Text("+0.5") }
                            TextButton(onClick = { change(1.0) }) { Text("+") }
                        }
                        if (roleEntries.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            LedgerTextField(
                                value = roleEntries.first().note.orEmpty(),
                                onValueChange = { note ->
                                    onDataChange(
                                        LedgerActions.upsertAttendance(
                                            data = data,
                                            date = selectedDate,
                                            siteId = currentSite.id,
                                            maistryId = currentMaistry.id,
                                            roleId = role.id,
                                            count = count,
                                            note = note,
                                        ),
                                    )
                                },
                                label = L10n.get(language, "noteOptional"),
                            )
                        }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(L10n.get(language, "grandTotal"), style = MaterialTheme.typography.titleMedium)
                        Text(
                            Money.format(entries.sumOf { it.laborCost }),
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = {
                            onDataChange(
                                LedgerActions.copyYesterday(
                                    data = data,
                                    date = selectedDate,
                                    siteId = currentSite.id,
                                    maistryId = currentMaistry.id,
                                ),
                            )
                        }) {
                            Text(L10n.get(language, "copyYesterday"))
                        }
                    }
                }
            }
            item {
                Text(L10n.get(language, "entriesLogged"), style = MaterialTheme.typography.titleMedium)
                if (entries.isEmpty()) {
                    Text(L10n.get(language, "noEntries"))
                } else {
                    entries.sortedBy { it.roleNameSnapshot }.forEach { entry ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp)) {
                                Text(entry.displayName(language, data.roles))
                                Text(
                                    Money.formatCount(entry.count) + " × " +
                                        Money.format(entry.rateSnapshot.toDouble()) + " = " +
                                        Money.format(entry.laborCost),
                                )
                                entry.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }
            }
        }
    }
}
