package com.rpideas.secretmessage.wifitest

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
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
    // Who owns each address, and which network Android is really using. Both are read off the main
    // thread because a reverse lookup can take a second, and both are asked once for the screen.
    var owners by remember { mutableStateOf<List<NetworkOwners.Owner>>(emptyList()) }
    var dnsServers by remember { mutableStateOf<List<NetworkOwners.Owner>>(emptyList()) }
    var routing by remember { mutableStateOf<NetworkOwners.Routing?>(null) }
    var networks by remember { mutableStateOf<List<NetworkChoice.Option>>(emptyList()) }
    var carrier by remember { mutableStateOf<String?>(null) }
    var deviceDetails by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var wifiName by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(publicAddress) {
        val identity = NetworkIdentity(context)
        routing = withContext(Dispatchers.IO) { NetworkOwners.routing(context) }
        // Every network that is up, with the one Android is using marked. The owner switched from
        // Wi-Fi to mobile data and the screen kept naming Wi-Fi; both interfaces really are up, so
        // the answer is to say which one is carrying traffic and what the chat is doing about it.
        networks = withContext(Dispatchers.IO) { NetworkChoice.options(context) }
        carrier = withContext(Dispatchers.IO) { NetworkOwners.carrierName(context) }
        wifiName = withContext(Dispatchers.IO) { NetworkOwners.wifiName(context) }
        dnsServers = withContext(Dispatchers.IO) { NetworkOwners.dnsServers(context) }
        // The same list the "everything" drop-down prints: type, metered, interface, addresses,
        // router, DNS, private DNS. Reading link properties is I/O, so it stays off the main thread.
        deviceDetails = withContext(Dispatchers.IO) { identity.details(publicAddress) }
        owners = withContext(Dispatchers.IO) {
            NetworkOwners.owners(
                publicAddress = publicAddress,
                // Taken from the same name the diagram resolved, so the two cannot disagree.
                relayResolved = identity.resolve(NetworkIdentity.relayHost()),
                stunHosts = ConnectionDiagram.STUN_SERVERS,
            )
        }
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

    // Presence is the result for the other phone, not this phone's own doorbell socket.
    val observedFacts = facts.copy(doorbell = when (reach) {
        Reach.ONLINE -> Doorbell.Presence.ONLINE
        Reach.OFFLINE -> Doorbell.Presence.OFFLINE
        Reach.CHECKING, Reach.UNKNOWN -> Doorbell.Presence.UNKNOWN
    })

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
                            ConnectionDiagnostics.headline(reach, observedFacts),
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

            // The drawing, the companies, and one drop-down with everything else. The owner's
            // report on this screen was the opposite: "More space on the connection check window
            // remove it". So the cards that repeated the same paragraph are gone, the node boxes
            // show only a name and its addresses, and every sentence moved into the one drop-down.
            ConnectionDiagramCard(
                facts = observedFacts,
                reach = reach,
                publicAddress = publicAddress,
                // Whether the way out is Wi-Fi or mobile data, as Android states it — the router
                // box is labelled from this rather than from the shape of an address.
                onWifiNetwork = when (networks.firstOrNull { it.isDefault }?.transport) {
                    "Wi-Fi" -> true
                    "mobile data" -> false
                    else -> null
                },
            )
            OwnersCard(owners = owners, dnsServers = dnsServers, routing = routing,
                networks = networks, chatOpen = observedFacts.hasChat(), chatDirect = observedFacts.sameWifi,
                carrier = carrier, wifiName = wifiName, publicAddress = publicAddress)

            var showEverything by remember { mutableStateOf(false) }
            Card {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        Modifier.fillMaxWidth().clickable { showEverything = !showEverything },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(tr("Every detail, in full"), fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f))
                        Icon(
                            if (showEverything) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (showEverything) tr("Hide the details") else tr("Show the details"),
                        )
                    }
                    if (showEverything) {
                        deviceDetails.forEach { (label, value) ->
                            Text("• " + tr(label) + " — " + value, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(ConnectionDiagnostics.pathLabel(observedFacts), style = MaterialTheme.typography.bodySmall)
                        observedFacts.lines().forEach { line ->
                            Text("• $line", style = MaterialTheme.typography.bodySmall)
                        }
                        ConnectionDiagram.protocols().forEach { (label, value) ->
                            Text("• " + tr("{0}: {1}", label, value), style = MaterialTheme.typography.bodySmall)
                        }
                        observedFacts.advice().forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                        observedFacts.tls?.let { tls ->
                            ConnectionDiagram.handshakeDetails(tls).forEach { line ->
                                Text("• $line", style = MaterialTheme.typography.bodySmall)
                            }
                        }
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
private fun ConnectionDiagramCard(
    facts: ConnectionFacts,
    reach: Reach,
    publicAddress: String?,
    onWifiNetwork: Boolean?,
) {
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
        onWifiNetwork = onWifiNetwork,
    )

    Card {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("The route your messages take"), fontWeight = FontWeight.Bold)
            Text(picture.route(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)

            picture.nodes.forEachIndexed { index, node ->
                DiagramNodeRow(node)
                picture.links.getOrNull(index)?.let { link ->
                    // Only the protocol name on the arrow: the whole suite on every hop was the
                    // bulk of the text on this screen. It is printed in full in the drop-down.
                    Text(
                        "      ↓  " + link.protocol.substringBefore(" · MLS"),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
        }
    }
}

/**
 * Who owns every address this phone is talking to, and which network it is actually using.
 *
 * The owner's request: *"Resolve every ip and tell which company own that like airtel bsnl
 * cloudflare google next dns like all details"*, and, after switching between Wi-Fi and mobile
 * data, *"I switched wifi and mobile data but it shows both its wifi"*.
 *
 * So this card answers both questions in one line per address: the address, the company, what the
 * app uses it for, and how the company was decided. The first line says which network is in use and
 * that the other one is simply still up. An address nobody claims says so, because a named owner
 * that is wrong is worse than an honest gap.
 */
@Composable
private fun OwnersCard(
    owners: List<NetworkOwners.Owner>,
    dnsServers: List<NetworkOwners.Owner>,
    routing: NetworkOwners.Routing?,
    networks: List<NetworkChoice.Option>,
    chatOpen: Boolean,
    chatDirect: Boolean,
    carrier: String?,
    wifiName: String?,
    publicAddress: String?,
) {
    Card {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("Who owns each address"), fontWeight = FontWeight.Bold)
            // One sentence, built from what Android reports plus what the chat is doing — the two
            // together are the only honest answer to "why does it still say Wi-Fi".
            routing?.let { route ->
                Text(
                    NetworkChoice.sentence(
                        using = route.using,
                        options = networks,
                        chat = NetworkChoice.ChatState(open = chatOpen, direct = chatDirect),
                    ),
                    fontSize = 12.sp,
                )
            }
            val network = listOfNotNull(
                wifiName?.let { tr("Wi-Fi network {0}", it) },
                carrier?.let { tr("Mobile carrier {0}", it) },
                publicAddress?.let { tr("Internet address {0}", NetworkIdentity.maskAddress(it)) },
            )
            if (network.isNotEmpty()) {
                Text(network.joinToString(" · "), fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (owners.isEmpty()) {
                Text(tr("Reading the addresses…"), fontSize = 12.sp)
            }
            owners.forEach { owner ->
                Text(owner.line(), fontSize = 12.sp)
            }
            dnsServers.forEach { owner ->
                Text(tr("DNS {0}", owner.line()), fontSize = 12.sp)
            }
        }
    }
}

/** One box: the hop's name and its addresses. The sentences live in the drop-down. */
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
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Text(node.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        node.addresses.forEach { address ->
            Text(address, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
        }
        // One short line only when the box would otherwise be blank, so nobody wonders.
        if (node.addresses.isEmpty()) {
            Text(node.note.substringBefore('.').take(90), fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The composables need an Android context; kept in one place so the screen stays readable. */
@Composable
private fun appContext() = androidx.compose.ui.platform.LocalContext.current.applicationContext
