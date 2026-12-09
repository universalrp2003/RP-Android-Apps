package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.os.Build
import android.os.SystemClock
import java.net.Inet4Address
import java.net.InetAddress
import kotlin.concurrent.thread

/** One public endpoint observed by a named STUN server. The port is part of the observation. */
internal data class PublicAddressObservation(
    val endpoint: String,
    val host: String,
    val source: String,
    val elapsedMillis: Long,
)

/** Values read from Android's active network. No gateway or owner is guessed from an address. */
internal data class NetworkLinkDetails(
    val localAddresses: List<String> = emptyList(),
    val allAddresses: List<String> = emptyList(),
    val interfaceName: String? = null,
    val transport: String = "not reported",
    val internet: Boolean? = null,
    val metered: Boolean? = null,
    val gateway: String? = null,
    val dnsServers: List<String> = emptyList(),
    val privateDns: String = "not reported",
)

/**
 * Network observations for the connection screen.
 *
 * Addresses are read on demand and kept only in memory. A STUN result is what that server observed,
 * not a promise of a globally routable address: VPNs, CGNAT and multiple routes can change it. A
 * fresh DNS lookup is labelled separately from the live relay socket's peer address.
 */
internal class NetworkIdentity(private val context: Context) {
    private val app = context.applicationContext

    fun linkDetails(): NetworkLinkDetails {
        val manager = runCatching {
            app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        }.getOrNull()
        val network = runCatching { manager?.activeNetwork }.getOrNull()
        val properties: LinkProperties? = runCatching { network?.let { manager?.getLinkProperties(it) } }.getOrNull()
        val capabilities = runCatching { network?.let { manager?.getNetworkCapabilities(it) } }.getOrNull()
        val transport = when {
            capabilities == null -> "not reported"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile data"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "other"
        }
        return NetworkLinkDetails(
            localAddresses = properties?.let(::addressesFrom).orEmpty(),
            allAddresses = interfaces(),
            interfaceName = properties?.interfaceName,
            transport = transport,
            internet = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
            metered = capabilities?.let { !it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) },
            gateway = properties?.routes?.firstOrNull { route ->
                val gateway = route.gateway
                route.isDefaultRoute && gateway != null && !gateway.isLoopbackAddress
            }?.gateway?.hostAddress,
            dnsServers = properties?.dnsServers?.mapNotNull { it.hostAddress }?.distinct().orEmpty(),
            privateDns = when {
                properties == null -> "not reported"
                Build.VERSION.SDK_INT < Build.VERSION_CODES.P -> "not reported on this Android version"
                properties.isPrivateDnsActive -> properties.privateDnsServerName?.let { "$it (active)" }
                    ?: "active, name not reported"
                else -> "off"
            },
        )
    }

    /** This phone's usable addresses on the active network, IPv4 first. */
    fun localAddresses(): List<String> = linkDetails().localAddresses

    /** A fresh Android resolver lookup. This is not the address of an already-open socket. */
    fun resolve(host: String): List<String> = runCatching {
        InetAddress.getAllByName(host).mapNotNull { it.hostAddress }.distinct().take(4)
    }.getOrDefault(emptyList())

    /**
     * Ask both configured STUN providers independently. Both answers are retained when they differ;
     * the screen never silently picks one and calls it the phone's single real address.
     */
    fun publicAddresses(): List<PublicAddressObservation> {
        val observations = mutableListOf<PublicAddressObservation>()
        for ((host, port) in stunTargets()) {
            val started = SystemClock.elapsedRealtime()
            val addresses = runCatching { InetAddress.getAllByName(host).toList() }.getOrDefault(emptyList())
                .sortedBy { if (it is Inet4Address) 0 else 1 }.take(2)
            for (address in addresses) {
                val result = runCatching {
                    java.net.DatagramSocket().use { socket ->
                        socket.soTimeout = STUN_TIMEOUT_MILLIS
                        socket.connect(address, port)
                        val request = StunBinding.request()
                        socket.send(java.net.DatagramPacket(request, request.size))
                        val buffer = ByteArray(2048)
                        val reply = java.net.DatagramPacket(buffer, buffer.size)
                        socket.receive(reply)
                        StunBinding.mappedIpv4(reply.data, reply.length, request)
                    }
                }.getOrNull()
                if (result != null) {
                    observations += PublicAddressObservation(
                        endpoint = result,
                        host = result.substringBeforeLast(':'),
                        source = host,
                        elapsedMillis = SystemClock.elapsedRealtime() - started,
                    )
                    break
                }
            }
        }
        return observations.distinctBy { it.endpoint + it.source }
    }

    fun publicAddress(): String? = publicAddresses().firstOrNull()?.endpoint

    /** Same, off the main thread. */
    fun publicAddressesAsync(onResult: (List<PublicAddressObservation>) -> Unit) {
        thread(name = "diagram-public-ip", isDaemon = true) {
            val found = publicAddresses()
            runCatching { onResult(found) }
        }
    }

    /** Every readable fact, labelled with its source and with the limits stated next to it. */
    fun details(
        link: NetworkLinkDetails,
        publicAddresses: List<PublicAddressObservation>,
        turnUrls: List<String>,
    ): List<Pair<String, String>> = buildList {
        add("Network type" to link.transport)
        add("Connected" to when (link.internet) {
            true -> "yes, Android reports Internet access"
            false -> "no Internet access reported"
            null -> "not reported"
        })
        add("Metered" to when (link.metered) {
            true -> "yes"
            false -> "no"
            null -> "not reported"
        })
        add("Interface" to link.interfaceName.orEmpty().ifBlank { "not reported" })
        add("All addresses" to link.allAddresses.joinToString(", ").ifEmpty { "not reported" })
        add("Router" to link.gateway.orEmpty().ifBlank { "not reported by Android" })
        add("DNS servers" to link.dnsServers.joinToString(", ").ifEmpty { "not reported" })
        add("Private DNS" to link.privateDns)
        add("Relay" to RelayLink.RELAY_URL)
        add("Calls use STUN" to ConnectionDiagram.STUN_SERVERS.joinToString(", "))
        add("TURN URLs" to turnUrls.joinToString(", ").ifEmpty { "not configured" })
        if (publicAddresses.isEmpty()) {
            add("Public address" to "neither STUN probe returned a usable IPv4 endpoint")
        } else {
            publicAddresses.forEach { observation ->
                add("Public address" to "${observation.endpoint} (observed by ${observation.source}; " +
                    "${observation.elapsedMillis} ms; VPN/CGNAT may apply)")
            }
        }
        add("Other phone's address" to "not given to this app by the relay; the two sockets are separate")
        add("This phone's MAC" to "not readable since Android 6")
        add("Address ownership" to "registration is not subscriber identity or proof of the route in use")
        add("Evidence limits" to "Android link properties describe the active network; fresh DNS answers do not prove an open socket's peer; the live relay socket and WebRTC selected pair are separate observations")
    }

    /** Addresses of every non-loopback interface that is up, labelled by interface. */
    private fun interfaces(): List<String> = runCatching {
        java.net.NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
            .flatMap { nic ->
                nic.inetAddresses.toList()
                    .mapNotNull { address -> address.hostAddress?.let { "${nic.name} · $it" } }
            }
    }.getOrDefault(emptyList())

    /** Reuse only the providers already disclosed for call media. */
    private fun stunTargets(): List<Pair<String, Int>> = ConnectionDiagram.STUN_SERVERS.mapNotNull { value ->
        val hostPart = value.substringAfter("stun:").substringBefore("?")
        val host = hostPart.substringBeforeLast(":")
        val port = hostPart.substringAfterLast(":").toIntOrNull()
        if (host.isBlank() || port == null || port !in 1..65535) null else host to port
    }

    companion object {
        private const val STUN_TIMEOUT_MILLIS = 1_500

        /** One address for a name, blocking; kept for callers that need a fresh lookup. */
        fun resolveOne(host: String): String? = runCatching {
            InetAddress.getAllByName(host).firstOrNull()?.hostAddress
        }.getOrNull()

        /**
         * Optional masking helper for a future privacy control. The connection screen shows the
         * full observed endpoint because the owner explicitly asked for the real address.
         */
        fun maskAddress(address: String): String {
            val host = address.substringBeforeLast(':').ifEmpty { address }
            val groups = host.split('.')
            if (groups.size != 4) return "x.x.x.x"
            return groups.take(3).joinToString(".") + ".x"
        }

        /** Usable addresses from [properties], IPv4 first; loopback/link-local are excluded. */
        fun addressesFrom(properties: LinkProperties): List<String> {
            val usable = properties.linkAddresses.map { it.address }
                .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
            val ipv4 = usable.filterIsInstance<Inet4Address>()
            return (if (ipv4.isNotEmpty()) ipv4 else usable)
                .mapNotNull { it.hostAddress }.distinct()
        }

        /** The relay's host name, without the scheme or path. */
        fun relayHost(url: String = RelayLink.RELAY_URL): String =
            url.substringAfter("://").substringBefore("/")
    }
}
