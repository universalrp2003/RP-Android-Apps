package com.rpideas.secretmessage.wifitest

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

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
    var reach by remember { mutableStateOf(Reach.CHECKING) }
    // Asked once, at the screen level: both the diagram and the details card describe the same
    // phone, so they must not disagree by asking a server twice.
    var publicAddress by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        val identity = NetworkIdentity(context)
        identity.publicAddressAsync { publicAddress = it }
    }
    var autoPing by remember { mutableStateOf(true) }
    var lastChecked by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(inboxId, autoPing) {
        if (!autoPing) return@LaunchedEffect
        while (true) {
            reach = Reach.CHECKING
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
                        if (reach == Reach.CHECKING) {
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
                            reach = Reach.CHECKING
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

            ConnectionDiagramCard(facts = facts, reach = reach, publicAddress = publicAddress)
            DeviceDetailsCard(facts = facts, publicAddress = publicAddress)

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

/**
 * The drawn route between the two phones: a box per hop, an arrow per link, with the real address
 * and the real protocol on each one.
 *
 * The owner asked for this by name: "need drawing and IP and next relay IP and this phone, full
 * diagram and used protocol, DNS etc, so both users will know everything". It is drawn with boxes
 * and arrows rather than a picture so it stays readable at any font size and can be selected and
 * read aloud.
 */
@Composable
private fun ConnectionDiagramCard(facts: ConnectionFacts, reach: Reach, publicAddress: String?) {
    val context = appContext()
    val identity = remember(context) { NetworkIdentity(context) }
    var thisAddresses by remember { mutableStateOf<List<String>>(emptyList()) }
    var resolved by remember { mutableStateOf<List<String>>(emptyList()) }

    // The relay's addresses are looked up when it is actually the relay path; there is no point
    // resolving a name this chat never used. The public address is asked of a STUN server on both
    // paths, because "which network am I on" is exactly what tells the two people whether a direct
    // link is possible.
    LaunchedEffect(facts.sameWifi) {
        thisAddresses = withContext(Dispatchers.IO) { identity.localAddresses() }
        if (!facts.sameWifi) {
            identity.resolveAsync(NetworkIdentity.relayHost()) { found -> resolved = found }
        }
    }

    val picture = ConnectionDiagram.picture(
        sameWifi = facts.sameWifi,
        thisAddresses = thisAddresses,
        peerAddress = null,
        relayHost = if (facts.sameWifi) null else NetworkIdentity.relayHost(),
        relayResolved = resolved,
        reach = reach,
        thisPublicAddress = publicAddress,
        handshake = facts.tls,
    )

    Card {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("The route your messages take"), fontWeight = FontWeight.Bold)
            Text(picture.route(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)

            picture.nodes.forEachIndexed { index, node ->
                DiagramNodeRow(node)
                picture.links.getOrNull(index)?.let { link ->
                    Text(
                        "      ↓  " + link.protocol,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }

            Text(picture.secrecy, style = MaterialTheme.typography.bodySmall)
        }
    }

    Card {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("What is used on each hop"), fontWeight = FontWeight.Bold)
            ConnectionDiagram.protocols().forEach { (label, value) ->
                Text(tr("{0}: {1}", label, value), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/**
 * Everything else the app can honestly say about this phone and the networks it is on.
 *
 * The owner asked to "capture and show all possible details", so this covers what a person can
 * check for themselves: which network is active, whether it is metered, the addresses Android
 * reports for each interface, the router the phone was given, DNS servers, the relays and STUN
 * servers the app is configured to use, and this app's own build.
 *
 * It stops where honesty stops. Android does not tell an app the other phone's address, the MAC
 * address of its own Wi-Fi interface, or the carrier's real public address, so those lines say so
 * instead of showing something that looks like an answer.
 */
@Composable
private fun DeviceDetailsCard(facts: ConnectionFacts, publicAddress: String?) {
    val context = appContext()
    // Reading link properties and every interface is I/O, so it happens off the main thread and
    // the card fills in when the answer arrives.
    var details by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    LaunchedEffect(context, publicAddress) {
        val identity = NetworkIdentity(context)
        details = withContext(Dispatchers.IO) { identity.details(publicAddress) }
    }
    Card {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("This phone and this network"), fontWeight = FontWeight.Bold)
            details.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr(label), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, fontSize = 11.sp, modifier = Modifier.weight(1f))
                }
            }
            facts.tls?.let { tls ->
                Text(tr("The relay connection"), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                ConnectionDiagram.handshakeDetails(tls).forEach { line ->
                    Text(line, fontSize = 11.sp)
                }
            }
        }
    }
}

/** One box: the hop's name, its addresses, and what it can and cannot see. */
@Composable
private fun DiagramNodeRow(node: ConnectionDiagram.Node) {
    val border = when (node.kind) {
        ConnectionDiagram.Node.Kind.THIS_PHONE, ConnectionDiagram.Node.Kind.OTHER_PHONE ->
            MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, border, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(node.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        if (node.addresses.isNotEmpty()) {
            node.addresses.forEach { address ->
                Text(address, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
            }
        }
        Text(node.note, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The composables need an Android context; kept in one place so the screen stays readable. */
@Composable
private fun appContext() = androidx.compose.ui.platform.LocalContext.current.applicationContext
