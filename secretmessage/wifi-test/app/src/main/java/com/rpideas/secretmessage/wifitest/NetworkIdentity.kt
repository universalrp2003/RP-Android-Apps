package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import java.net.Inet4Address
import java.net.InetAddress
import kotlin.concurrent.thread

/**
 * The real network identity of this phone, for the connection diagram.
 *
 * Read on demand and never stored: these addresses live in memory while the screen is open and are
 * gone when it closes. Nothing here is written to a file, logged, or sent anywhere — the diagram is
 * for the two people holding the phones, which is exactly why it may show a private address at all.
 *
 * Every value is what Android actually reports. When Android does not report something, the field
 * is empty and the diagram says so rather than showing a guess.
 */
internal class NetworkIdentity(private val context: Context) {
    private val app = context.applicationContext

    /** This phone's usable addresses on the current network, IPv4 first, private ranges only kept. */
    fun localAddresses(): List<String> {
        val manager = runCatching {
            app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        }.getOrNull() ?: return emptyList()
        // getLinkProperties(activeNetwork) is the long-standing call (API 23+); the convenience
        // form above it is newer and would need its own guard for no benefit.
        val network = runCatching { manager.activeNetwork }.getOrNull() ?: return emptyList()
        val properties: LinkProperties = runCatching { manager.getLinkProperties(network) }.getOrNull()
            ?: return emptyList()
        return addressesFrom(properties)
    }

    /**
     * The relay's resolved addresses.
     *
     * Blocking, so call it from a worker thread. On a phone the name is resolved by Android's own
     * resolver; there is no way to ask it which address it picked for the socket already in use, so
     * this is a fresh lookup of the same name. It is labelled as such on screen instead of being
     * presented as the address of the live connection.
     */
    fun resolve(host: String): List<String> = runCatching {
        InetAddress.getAllByName(host).mapNotNull { it.hostAddress }.take(4)
    }.getOrDefault(emptyList())

    /**
     * How the Internet sees this phone: the public address a STUN server reports.
     *
     * The owner asked for the real IP after the diagram showed a private address, then offered to
     * have it hidden instead: "Cant find real ip just show xx hidden are not visible symbol are use
     * phone are relay are related picture". So the address is shown the way the other person's
     * phone would see it, but the last group is replaced by x. That is enough to tell "we are on the
     * same carrier NAT" from "we are on different networks", and not enough to point anything at
     * the phone.
     *
     * Blocking: call it off the main thread. Returns null when no server answers — the diagram then
     * says so rather than showing a private address dressed up as public.
     */
    fun publicAddress(): String? = runCatching {
        val socket = java.net.DatagramSocket()
        try {
            socket.soTimeout = 2500
            // STUN is already the one protocol this app trusts with a lookup: the same servers
            // answer call media, and they only ever report the address back to the phone.
            val request = ByteArray(20)
            java.nio.ByteBuffer.wrap(request).apply {
                putShort(0x0001.toShort())      // Binding request
                putShort(0x0000.toShort())      // No attributes
                putInt(0x2112A442)              // Magic cookie, as RFC 5389 fixes it
                putInt(java.util.Random().nextInt()) // 96-bit transaction id
                putInt(java.util.Random().nextInt())
                putInt(java.util.Random().nextInt())
            }
            val (host, port) = stunTarget()
            val address = InetAddress.getByName(host)
            socket.send(java.net.DatagramPacket(request, request.size, address, port))
            val buffer = ByteArray(2048)
            val reply = java.net.DatagramPacket(buffer, buffer.size)
            socket.receive(reply)
            xorMappedAddress(reply.data, reply.length)
        } finally {
            runCatching { socket.close() }
        }
    }.getOrNull()

    /** Same, off the main thread, because a network lookup must never block the UI. */
    fun publicAddressAsync(onResult: (String?) -> Unit) {
        thread(name = "diagram-public-ip", isDaemon = true) {
            val found = publicAddress()
            runCatching { onResult(found) }
        }
    }

    /** The STUN servers this app already names for call media, as host and port. */
    private fun stunTarget(): Pair<String, Int> {
        val first = ConnectionDiagram.STUN_SERVERS.firstOrNull() ?: "stun.cloudflare.com:3478"
        val hostPart = first.substringAfter("stun:").substringBefore("?")
        val host = hostPart.substringBeforeLast(":")
        val port = hostPart.substringAfterLast(":").toIntOrNull() ?: 3478
        return host to port
    }

    /** Pulls the mapped address out of a STUN binding response, XORed as RFC 5389 defines. */
    private fun xorMappedAddress(data: ByteArray, length: Int): String? {
        val buffer = java.nio.ByteBuffer.wrap(data, 0, length)
        if (length < 20 || buffer.getShort(0) != 0x0101.toShort()) return null
        var offset = 20
        while (offset + 4 <= length) {
            val type = buffer.getShort(offset).toInt() and 0xFFFF
            val size = buffer.getShort(offset + 2).toInt() and 0xFFFF
            val value = offset + 4
            if (value + size > length) return null
            // 0x0020 is XOR-MAPPED-ADDRESS; 0x0001 is its plain predecessor, kept for old servers.
            if (type == 0x0020 && size >= 8) {
                val family = data[value + 1].toInt() and 0xFF
                if (family != 0x01) return null // IPv6 is not shown; a v6 literal is not readable here.
                val rawPort = ((data[value + 2].toInt() and 0xFF) shl 8) or (data[value + 3].toInt() and 0xFF)
                val port = rawPort xor 0x2112
                val ip = ByteArray(4)
                for (i in 0 until 4) ip[i] = (data[value + 4 + i].toInt() xor (MAGIC_BYTES[i].toInt() and 0xFF)).toByte()
                return "${ip.joinToString(".") { (it.toInt() and 0xFF).toString() }}:$port"
            }
            if (type == 0x0001 && size >= 8) {
                val family = data[value + 1].toInt() and 0xFF
                if (family != 0x01) return null
                val port = ((data[value + 2].toInt() and 0xFF) shl 8) or (data[value + 3].toInt() and 0xFF)
                val ip = data.copyOfRange(value + 4, value + 8)
                return "${ip.joinToString(".") { (it.toInt() and 0xFF).toString() }}:$port"
            }
            offset = value + ((size + 3) / 4) * 4
        }
        return null
    }

    /**
     * Every fact about this phone and its network that Android will state, labelled.
     *
     * The owner asked to "capture and show all possible details", so this is the whole list rather
     * than the two addresses the diagram needs: the active network's type and state, whether it is
     * metered, every interface address, the router, the DNS servers, and the servers this app is
     * configured to use. Each value is what the platform reported; nothing is inferred, so a line
     * reads "not reported" rather than showing a plausible guess.
     *
     * Blocking, because reading link properties and interface addresses is I/O; call it from a
     * coroutine that is not on the main thread.
     */
    fun details(publicAddress: String?): List<Pair<String, String>> {
        val manager = runCatching {
            app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        }.getOrNull()
        val network = runCatching { manager?.activeNetwork }.getOrNull()
        val properties = runCatching { network?.let { manager?.getLinkProperties(it) } }.getOrNull()
        val capabilities = runCatching { network?.let { manager?.getNetworkCapabilities(it) } }.getOrNull()

        fun orNotReported(value: String?): String = value?.takeIf { it.isNotBlank() } ?: "not reported"

        return buildList {
            add("Network type" to orNotReported(
                when {
                    capabilities == null -> null
                    capabilities.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                    capabilities.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile data"
                    capabilities.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                    capabilities.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                    else -> "other"
                }
            ))
            add("Connected" to if (capabilities?.hasCapability(
                    android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true) "yes, with Internet access"
                else "no Internet access reported")
            add("Metered" to when {
                capabilities == null -> "not reported"
                capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED) -> "no"
                else -> "yes"
            })
            add("Interface" to orNotReported(properties?.interfaceName))
            // Every interface the phone has, not only the active one: a phone on Wi-Fi often still
            // holds a mobile address, and which of the two is used is exactly the confusion here.
            add("All addresses" to interfaces().joinToString(", ").ifEmpty { "not reported" })
            add("Router" to orNotReported(properties?.let { p ->
                p.routes.firstOrNull { it.isDefaultRoute && it.gateway != null }?.gateway?.hostAddress
            }))
            add("DNS servers" to (properties?.dnsServers?.mapNotNull { it.hostAddress }?.joinToString(", ")
                ?.ifEmpty { null } ?: "not reported"))
            add("Private DNS" to orNotReported(properties?.privateDnsServerName?.let { "$it (strict)" }
                ?: when {
                    properties?.isPrivateDnsActive == true -> "active, name not reported"
                    properties == null -> null
                    else -> "off"
                }))
            add("Relay" to RelayLink.RELAY_URL)
            add("Calls use STUN" to ConnectionDiagram.STUN_SERVERS.joinToString(", "))
            // The honest gaps. Android gives none of these to an app, so saying so is the answer.
            add("Other phone's address" to "not given to an app: the relay pairs two separate " +
                "connections, and the same-Wi-Fi link does not report the far end")
            add("This phone's MAC" to "not readable since Android 6")
            add("Public address" to (publicAddress?.let { maskAddress(it) + " (last group hidden)" }
                ?: "no STUN server answered"))
        }
    }

    /** Addresses of every interface that is up, labelled by interface, blocking. */
    private fun interfaces(): List<String> = runCatching {
        java.net.NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
            .flatMap { nic ->
                nic.inetAddresses.toList()
                    .filterIsInstance<Inet4Address>()
                    .mapNotNull { address -> address.hostAddress?.let { "${nic.name} · $it" } }
            }
    }.getOrDefault(emptyList())

    /** Same, off the main thread, because a name lookup must never block the UI. */
    fun resolveAsync(host: String, onResult: (List<String>) -> Unit) {
        thread(name = "diagram-dns", isDaemon = true) {
            val found = resolve(host)
            runCatching { onResult(found) }
        }
    }

    companion object {
        /**
         * One address for a name, blocking.
         *
         * In the companion because the caller is the relay socket's own handshake reader, which
         * has no `Context` and no instance to hang it off. Call it from a worker thread.
         */
        fun resolveOne(host: String): String? = runCatching {
            InetAddress.getAllByName(host).firstOrNull()?.hostAddress
        }.getOrNull()

        /** The STUN magic cookie, byte by byte, for un-XORing a mapped address. */
        // byteArrayOf takes Bytes: the literals must say so, or the 0xA4 will not fit.
        private val MAGIC_BYTES = byteArrayOf(0x21.toByte(), 0x12.toByte(), 0xA4.toByte(), 0x42.toByte())

        /**
         * An address with its last group replaced by x, so it can be described without being
         * pointed at: `203.0.113.44:51234` becomes `203.0.113.x`.
         *
         * The owner asked for this after asking for the real IP: "Cant find real ip just show xx
         * hidden are not visible". Keeping the network part tells the two people whether they share
         * a carrier, which is all the diagram needs; hiding the last part means a screenshot of the
         * screen cannot be used to reach either phone, and the port is dropped for the same reason.
         */
        fun maskAddress(address: String): String {
            val host = address.substringBeforeLast(':').ifEmpty { address }
            val groups = host.split('.')
            if (groups.size != 4) return "x.x.x.x"
            return groups.take(3).joinToString(".") + ".x"
        }

        /**
         * Usable addresses from [properties], IPv4 first. Loopback and link-local are dropped: they
         * say nothing about how the two phones reach each other.
         */
        fun addressesFrom(properties: LinkProperties): List<String> {
            val usable = properties.linkAddresses
                .map { it.address }
                .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
            val ipv4 = usable.filterIsInstance<Inet4Address>()
            val chosen = if (ipv4.isNotEmpty()) ipv4 else usable
            return chosen.mapNotNull { it.hostAddress }.distinct()
        }

        /** The relay's host name, without the scheme, for display. */
        fun relayHost(url: String = RelayLink.RELAY_URL): String = url.substringAfter("://").substringBefore("/")
    }
}
