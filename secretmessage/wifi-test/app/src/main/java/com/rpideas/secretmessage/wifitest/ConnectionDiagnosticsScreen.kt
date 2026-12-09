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
    // One coherent snapshot for the whole screen. DNS, STUN and RDAP are independent observations,
    // so each result keeps the server that supplied it instead of being merged into a guessed route.
    var publicAddresses by remember { mutableStateOf<List<PublicAddressObservation>>(emptyList()) }
    var link by remember { mutableStateOf(NetworkLinkDetails()) }
    var dnsReports by remember { mutableStateOf<List<DnsResolution>>(emptyList()) }
    var registrations by remember { mutableStateOf<Map<String, NetworkOwners.Registration>>(emptyMap()) }
    var owners by remember { mutableStateOf<List<NetworkOwners.Owner>>(emptyList()) }
    var routing by remember { mutableStateOf<NetworkOwners.Routing?>(null) }
    var networks by remember { mutableStateOf<List<NetworkChoice.Option>>(emptyList()) }
    var carrier by remember { mutableStateOf<String?>(null) }
    var deviceDetails by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var wifiName by remember { mutableStateOf<String?>(null) }
    val turnUrls = remember { DirectTurnSettings.savedConfiguration()?.urls.orEmpty() }
    val stunHosts = remember { ConnectionDiagram.STUN_SERVERS.mapNotNull(PublicDns::hostFromIceUrl) }
    val turnHosts = remember { turnUrls.mapNotNull(PublicDns::hostFromIceUrl).distinct() }
    LaunchedEffect(Unit) {
        val identity = NetworkIdentity(context)
        val observedPublic = withContext(Dispatchers.IO) { identity.publicAddresses() }
        val observedLink = withContext(Dispatchers.IO) { identity.linkDetails() }
        publicAddresses = observedPublic
        link = observedLink
        routing = withContext(Dispatchers.IO) { NetworkOwners.routing(context) }
        networks = withContext(Dispatchers.IO) { NetworkChoice.options(context) }
        carrier = withContext(Dispatchers.IO) { NetworkOwners.carrierName(context) }
        wifiName = withContext(Dispatchers.IO) { NetworkOwners.wifiName(context) }
        val reports = PublicDns.resolveAll(listOf(NetworkIdentity.relayHost()) + stunHosts + turnHosts)
        dnsReports = reports
        deviceDetails = withContext(Dispatchers.IO) { identity.details(observedLink, observedPublic, turnUrls) }
        val registrationAddresses = buildList {
            addAll(observedPublic.map { it.host })
            addAll(observedLink.dnsServers)
            addAll(reports.flatMap { it.android + it.public.flatMap { answer -> answer.addresses } })
            facts.tls?.remoteAddress?.let(::add)
            listOfNotNull(facts.voiceDiagnostics?.selectedPair, facts.videoDiagnostics?.selectedPair).forEach { pair ->
                pair.local?.address?.let(::add)
                pair.local?.relatedAddress?.let(::add)
                pair.remote?.address?.let(::add)
            }
        }
        registrations = NetworkOwners.lookupRegistrations(registrationAddresses)
        val relayFresh = reports.firstOrNull { it.host == NetworkIdentity.relayHost() }
            ?.let { it.android + it.public.flatMap { answer -> answer.addresses } }.orEmpty().distinct()
        val stunFresh = reports.filter { it.host in stunHosts }
            .flatMap { it.android + it.public.flatMap { answer -> answer.addresses } }.distinct()
        val turnFresh = reports.filter { it.host in turnHosts }
            .flatMap { it.android + it.public.flatMap { answer -> answer.addresses } }.distinct()
        owners = withContext(Dispatchers.IO) {
            NetworkOwners.owners(
                localAddresses = observedLink.localAddresses,
                publicAddresses = observedPublic,
                relayResolved = relayFresh,
                stunHosts = stunHosts,
                stunResolved = stunFresh,
                turnHosts = turnHosts,
                turnResolved = turnFresh,
                dnsServers = observedLink.dnsServers,
                registrations = registrations,
                liveRelay = facts.tls,
                mediaPairs = listOfNotNull(facts.voiceDiagnostics?.selectedPair, facts.videoDiagnostics?.selectedPair),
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
            val relayReport = dnsReports.firstOrNull { it.host == NetworkIdentity.relayHost() }
            val relayFresh = relayReport?.let { it.android + it.public.flatMap { answer -> answer.addresses } }
                .orEmpty().distinct()
            ConnectionDiagramCard(
                facts = observedFacts,
                reach = reach,
                link = link,
                publicAddress = publicAddresses.firstOrNull()?.endpoint,
                publicAddressSource = publicAddresses.firstOrNull()?.source,
                relayResolved = relayFresh,
                onWifiNetwork = when (link.transport) {
                    "Wi-Fi" -> true
                    "mobile data" -> false
                    else -> null
                },
            )
            DnsEvidenceCard(reports = dnsReports, handshake = observedFacts.tls)
            OwnersCard(owners = owners, routing = routing,
                networks = networks, chatOpen = observedFacts.hasChat(), chatDirect = observedFacts.sameWifi,
                carrier = carrier, wifiName = wifiName, publicAddresses = publicAddresses)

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
                        observedFacts.voiceDiagnostics?.let { media ->
                            Text("• " + tr("Last voice call media evidence"), style = MaterialTheme.typography.bodySmall)
                            DirectMediaDiagnosticsText(media)
                        }
                        observedFacts.videoDiagnostics?.let { media ->
                            Text("• " + tr("Last video call media evidence"), style = MaterialTheme.typography.bodySmall)
                            DirectMediaDiagnosticsText(media)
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

/** The drawn route, using only the coherent network snapshot collected by the screen. */
@Composable
private fun ConnectionDiagramCard(
    facts: ConnectionFacts,
    reach: Reach,
    link: NetworkLinkDetails,
    publicAddress: String?,
    publicAddressSource: String?,
    relayResolved: List<String>,
    onWifiNetwork: Boolean?,
) {
    val picture = ConnectionDiagram.picture(
        sameWifi = facts.sameWifi,
        thisAddresses = link.localAddresses,
        peerAddress = null,
        relayHost = if (facts.sameWifi) null else NetworkIdentity.relayHost(),
        relayResolved = if (facts.sameWifi) emptyList() else relayResolved,
        reach = reach,
        thisPublicAddress = publicAddress,
        publicAddressSource = publicAddressSource,
        gateway = link.gateway,
        dnsServers = link.dnsServers,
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
                    Text(
                        "      ↓  " + link.protocol.substringBefore(" · MLS"),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
            picture.lookups.forEach { lookup ->
                Text(tr("Lookup only — not a message hop"), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                DiagramNodeRow(lookup)
            }
        }
    }
}

/** Fresh resolver answers and the live relay socket are shown as separate evidence. */
@Composable
private fun DnsEvidenceCard(reports: List<DnsResolution>, handshake: ConnectionFacts.TlsHandshake?) {
    Card {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("DNS and live address evidence"), fontWeight = FontWeight.Bold)
            Text(tr("Android's answer is a fresh lookup, not proof of the address an open socket selected. Cloudflare and Google DoH answers are independent encrypted lookups and may differ."), fontSize = 12.sp)
            if (reports.isEmpty()) Text(tr("Reading DNS answers…"), fontSize = 12.sp)
            reports.forEach { report ->
                Text(report.host, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Text(tr("Android resolver: {0}", report.android.joinToString(", ").ifEmpty { "no answer" }), fontSize = 11.sp)
                report.public.forEach { answer ->
                    Text(
                        tr("{0}: {1}", answer.resolver, answer.addresses.joinToString(", ").ifEmpty { answer.error ?: "no answer" }) +
                            if (answer.error == null) " (${answer.elapsedMillis} ms)" else "",
                        fontSize = 11.sp,
                    )
                }
            }
            handshake?.remoteAddress?.let { remote ->
                val port = handshake.remotePort
                Text(
                    tr("Live relay socket peer: {0}", if (port == null) remote else "$remote:$port"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(tr("DoH sends these public service names to Cloudflare or Google. It does not send chat content, credentials or private addresses."), fontSize = 11.sp)
        }
    }
}

/** Registered network owners, their evidence, and the network Android is actually using. */
@Composable
private fun OwnersCard(
    owners: List<NetworkOwners.Owner>,
    routing: NetworkOwners.Routing?,
    networks: List<NetworkChoice.Option>,
    chatOpen: Boolean,
    chatDirect: Boolean,
    carrier: String?,
    wifiName: String?,
    publicAddresses: List<PublicAddressObservation>,
) {
    Card {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("Address owners and evidence"), fontWeight = FontWeight.Bold)
            Text(tr("RDAP registration names the network operator or address block, not the subscriber, current route or physical location. Lookups send public IPs to rdap.org and the authoritative regional registry; private addresses are not sent."), fontSize = 11.sp)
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
            val network = buildList {
                wifiName?.let { add(tr("Wi-Fi network {0}", it)) }
                carrier?.let { add(tr("Mobile carrier {0}", it)) }
                publicAddresses.forEach { add(tr("Internet address {0} (observed by {1})", it.endpoint, it.source)) }
            }
            if (network.isNotEmpty()) {
                Text(network.joinToString(" · "), fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (owners.isEmpty()) Text(tr("Reading the addresses…"), fontSize = 12.sp)
            owners.forEach { owner -> Text(owner.line(), fontSize = 12.sp) }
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
