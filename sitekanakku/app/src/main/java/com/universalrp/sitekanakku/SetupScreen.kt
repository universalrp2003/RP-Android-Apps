package com.universalrp.sitekanakku

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun SetupScreen(data: LedgerData, onDataChange: (LedgerData) -> Unit) {
    val language = data.settings.language
    val context = LocalContext.current
    var siteDialogOpen by remember { mutableStateOf(false) }
    var siteDialogInitial by remember { mutableStateOf<Site?>(null) }
    var maistryDialogOpen by remember { mutableStateOf(false) }
    var maistryDialogInitial by remember { mutableStateOf<Maistry?>(null) }
    var roleDialogOpen by remember { mutableStateOf(false) }
    var roleDialogInitial by remember { mutableStateOf<WageRole?>(null) }
    var roleDialogMaistryId by remember { mutableStateOf<String?>(null) }
    var roleListMaistryId by remember { mutableStateOf<String?>(null) }
    val roleListMaistry = data.maistries.firstOrNull { it.id == roleListMaistryId } ?: data.maistries.firstOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { ScreenHeader(L10n.get(language, "setup")) }
        item {
            SectionCard(L10n.get(language, "manageSites")) {
                data.sites.forEach { site ->
                    ManagementCard(
                        title = site.name,
                        active = site.active,
                        language = language,
                        details = {
                            site.clientName?.let {
                                ManagementDetail(L10n.get(language, "client") + ": " + it)
                            }
                            site.location?.let {
                                ManagementDetail(L10n.get(language, "locationLabel") + ": " + it)
                            }
                        },
                    ) {
                        TextButton(
                            onClick = {
                                siteDialogInitial = site
                                siteDialogOpen = true
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) { Text(L10n.get(language, "editSite")) }
                        TextButton(
                            onClick = {
                                onDataChange(LedgerActions.setSiteActive(data, site.id, !site.active))
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Text(L10n.get(language, if (site.active) "archive" else "reactivate"))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Button(onClick = {
                    siteDialogInitial = null
                    siteDialogOpen = true
                }) { Text(L10n.get(language, "addSite")) }
            }
        }
        item {
            SectionCard(L10n.get(language, "manageMaistries")) {
                data.maistries.forEach { maistry ->
                    val phone = maistry.phone
                    ManagementCard(
                        title = maistry.name,
                        active = maistry.active,
                        language = language,
                        details = {
                            ManagementDetail(
                                L10n.get(language, "settlementDay") + ": " +
                                    L10n.day(language, maistry.settlementDay),
                            )
                            phone?.let {
                                ManagementDetail(L10n.get(language, "phoneLabel") + ": " + it)
                            }
                        },
                    ) {
                        if (!phone.isNullOrBlank()) {
                            TextButton(
                                onClick = {
                                    context.startActivity(
                                        Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phone.orEmpty(), null)),
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp),
                            ) { Text(L10n.get(language, "call")) }
                        }
                        TextButton(
                            onClick = {
                                maistryDialogInitial = maistry
                                maistryDialogOpen = true
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) { Text(L10n.get(language, "editMaistry")) }
                        TextButton(
                            onClick = {
                                onDataChange(LedgerActions.setMaistryActive(data, maistry.id, !maistry.active))
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Text(L10n.get(language, if (maistry.active) "archive" else "reactivate"))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Button(onClick = {
                    maistryDialogInitial = null
                    maistryDialogOpen = true
                }) { Text(L10n.get(language, "addMaistry")) }
            }
        }
        item {
            SectionCard(L10n.get(language, "rolesAndRates")) {
                if (data.maistries.isEmpty()) {
                    Text(L10n.get(language, "noMaistries"))
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(data.maistries, key = { it.id }) { maistry ->
                            FilterChip(
                                selected = roleListMaistry?.id == maistry.id,
                                onClick = { roleListMaistryId = maistry.id },
                                label = { Text(maistry.name, maxLines = 1, softWrap = false) },
                            )
                        }
                    }
                    roleListMaistry?.let { selectedMaistry ->
                        data.rolesFor(selectedMaistry.id).forEach { role ->
                            ManagementCard(
                                title = role.name(language),
                                active = role.active,
                                language = language,
                                trailing = {
                                    Text(
                                        text = Money.format(role.dailyRate.toDouble()) + " / " +
                                            L10n.get(language, "day"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                },
                            ) {
                                TextButton(
                                    onClick = {
                                        roleDialogInitial = role
                                        roleDialogMaistryId = selectedMaistry.id
                                        roleDialogOpen = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                ) { Text(L10n.get(language, "editRole")) }
                                TextButton(
                                    onClick = {
                                        onDataChange(LedgerActions.setRoleActive(data, role.id, !role.active))
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                ) {
                                    Text(L10n.get(language, if (role.active) "archive" else "reactivate"))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                        Button(onClick = {
                            roleDialogInitial = null
                            roleDialogMaistryId = selectedMaistry.id
                            roleDialogOpen = true
                        }) { Text(L10n.get(language, "addRole")) }
                    }
                }
            }
        }
    }

    if (siteDialogOpen) {
        val editing = siteDialogInitial
        SiteEditorDialog(
            initial = editing,
            language = language,
            onDismiss = { siteDialogOpen = false },
            onSave = { name, client, location, active ->
                onDataChange(
                    if (editing == null) {
                        LedgerActions.addSite(data, name, client, location)
                    } else {
                        LedgerActions.updateSite(data, editing.id, name, client, location, active)
                    },
                )
                siteDialogOpen = false
            },
        )
    }
    if (maistryDialogOpen) {
        val editing = maistryDialogInitial
        MaistryEditorDialog(
            initial = editing,
            language = language,
            onDismiss = { maistryDialogOpen = false },
            onSave = { name, phone, day, active ->
                onDataChange(
                    if (editing == null) {
                        LedgerActions.addMaistry(data, name, phone, day)
                    } else {
                        LedgerActions.updateMaistry(data, editing.id, name, phone, day, active)
                    },
                )
                maistryDialogOpen = false
            },
        )
    }
    if (roleDialogOpen) {
        val editing = roleDialogInitial
        val ownerId = roleDialogMaistryId
        RoleEditorDialog(
            initial = editing,
            language = language,
            onDismiss = { roleDialogOpen = false },
            onSave = { tamilName, englishName, rate, active ->
                onDataChange(
                    if (editing != null) {
                        LedgerActions.updateRole(data, editing.id, tamilName, englishName, rate, active)
                    } else if (ownerId != null) {
                        LedgerActions.addRole(data, ownerId, tamilName, englishName, rate)
                    } else {
                        data
                    },
                )
                roleDialogOpen = false
            },
        )
    }
}

/** Two stable rows keep long Tamil names and rates from squeezing the actions. */
@Composable
private fun ManagementCard(
    title: String,
    active: Boolean,
    language: AppLanguage,
    details: (@Composable ColumnScope.() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                        details?.invoke(this)
                    }
                    Spacer(Modifier.width(6.dp))
                    LedgerStatusChip(active, language)
                }
                trailing?.invoke(this)
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) { actions() }
        }
    }
}

@Composable
private fun ManagementDetail(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
    )
}
