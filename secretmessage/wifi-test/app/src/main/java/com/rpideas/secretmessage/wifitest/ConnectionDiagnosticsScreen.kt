package com.rpideas.secretmessage.wifitest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * "Check the connection" (owner request). Shows the plain facts about how this phone reached the
 * other one, and re-checks reachability on a timer so the answer stays current while it is open.
 *
 * Deliberately not a debug log: every line is a sentence an owner can read aloud over the phone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConnectionDiagnosticsScreen(
    inboxId: String?,
    facts: ConnectionFacts,
    onBack: () -> Unit,
) {
    val context = appContext()
    val diagnostics = remember(context) { ConnectionDiagnostics(context) }
    var reach by remember { mutableStateOf(ConnectionDiagnostics.Reach.CHECKING) }
    var autoPing by remember { mutableStateOf(true) }
    var lastChecked by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(inboxId, autoPing) {
        if (!autoPing) return@LaunchedEffect
        while (true) {
            reach = ConnectionDiagnostics.Reach.CHECKING
            diagnostics.autoCheck(inboxId) { result ->
                reach = result
                lastChecked = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT)
                    .format(java.util.Date())
            }
            delay(ConnectionDiagnostics.AUTO_PING_MILLIS)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Connection check"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back"))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (reach == ConnectionDiagnostics.Reach.CHECKING) {
                            CircularProgressIndicator(Modifier.padding(end = 10.dp), strokeWidth = 2.dp)
                        }
                        Text(
                            ConnectionDiagnostics.headline(reach, facts),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    lastChecked?.let {
                        Text(tr("Last checked at {0}", it),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = autoPing, onCheckedChange = { autoPing = it })
                        Text(tr("Auto ping every 20 seconds"), fontSize = 13.sp,
                            modifier = Modifier.padding(start = 8.dp))
                    }
                    AssistChip(
                        onClick = {
                            reach = ConnectionDiagnostics.Reach.CHECKING
                            diagnostics.autoCheck(inboxId) { result ->
                                reach = result
                                lastChecked = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT)
                                    .format(java.util.Date())
                            }
                        },
                        label = { Text(tr("Check now")) },
                        leadingIcon = { Icon(Icons.Default.NetworkCheck, contentDescription = null) },
                        colors = AssistChipDefaults.assistChipColors(),
                    )
                }
            }

            Card {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("How the two phones are connected"), fontWeight = FontWeight.Bold)
                    Text(ConnectionDiagnostics.pathLabel(facts), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        tr("Voice and video calls use a different path from messages. Messages arriving " +
                            "does not prove a call will connect."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(tr("Voice: {0}", ConnectionDiagnostics.mediaLabel(facts.voiceMedia)),
                            fontSize = 13.sp)
                        Text(tr("Video: {0}", ConnectionDiagnostics.mediaLabel(facts.videoMedia)),
                            fontSize = 13.sp)
                    }
                }
            }

            Card {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("Technical details"), fontWeight = FontWeight.Bold)
                    facts.lines().forEach { line ->
                        Text("• $line", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            val advice = facts.advice()
            if (advice.isNotEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tr("What to try"), fontWeight = FontWeight.Bold)
                        advice.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }

            Button(
                onClick = onBack,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(tr("Back to the chat")) }
        }
    }
}

/** The composables need an Android context; kept in one place so the screen stays readable. */
@Composable
private fun appContext() = androidx.compose.ui.platform.LocalContext.current.applicationContext
