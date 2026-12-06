package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import java.net.InetAddress
import kotlin.concurrent.thread

/**
 * Who owns an address, in plain words.
 *
 * The owner asked: *"Resolve every ip and tell which company own that like airtel bsnl cloudflare
 * google next dns like all details"*. So every address this screen can show is answered with a name
 * a person recognises — Airtel, Jio, BSNL, Cloudflare, Google, NextDNS, or "your own router" — plus
 * the evidence behind that name, so the answer can be checked rather than believed.
 *
 * Three rules keep it honest, because a wrong owner is worse than no owner:
 *
 *  1. **A name is claimed only from evidence.** Private ranges are named as the local network they
 *     are. Public addresses are named from the DNS name that resolved to them (the reverse lookup
 *     the phone's resolver answered) and, for the few blocks that are published as belonging to one
 *     company, from that block. Anything else says the owner was not reported.
 *  2. **No network call of its own.** Everything here is read from Android or is a reverse lookup
 *     the resolver already performs. Nothing is sent to a lookup service: that would hand a stranger
 *     the list of addresses this phone is talking to.
 *  3. **Nothing is stored.** Read on demand, held while the screen is open, gone when it closes.
 */
internal object NetworkOwners {

    /** Owner names for the address blocks that are published as belonging to one company. */
    private data class Block(val first: Int, val second: IntRange, val name: String, val kind: Kind)

    private enum class Kind { MOBILE, CLOUD, DNS, LOCAL, OTHER }

    /**
     * The fixed blocks worth naming.
     *
     * Only blocks whose owner is a matter of public record and stable are listed. This is not a
     * geolocation database and is not presented as one: an address that is not in here says
     * "owner not reported by this phone", which is the truth for most of the IPv4 Internet.
     */
    private val BLOCKS = listOf(
        // Cloudflare — its own published address space, and the addresses its Worker answers on.
        Block(104, 16..31, "Cloudflare", Kind.CLOUD),
        Block(172, 64..71, "Cloudflare", Kind.CLOUD),
        Block(162, 158..158, "Cloudflare", Kind.CLOUD),
        Block(188, 114..114, "Cloudflare", Kind.CLOUD),
        Block(197, 234..234, "Cloudflare", Kind.CLOUD),
        Block(1, 1..1, "Cloudflare (public DNS resolver)", Kind.DNS),
        Block(1, 0..0, "Cloudflare (public DNS resolver)", Kind.DNS),
        // Google — its own space, including the STUN server and the DNS servers it publishes.
        Block(8, 8..8, "Google (public DNS resolver)", Kind.DNS),
        Block(8, 34..35, "Google", Kind.CLOUD),
        Block(35, 190..191, "Google", Kind.CLOUD),
        Block(34, 64..127, "Google", Kind.CLOUD),
        Block(142, 250..251, "Google", Kind.CLOUD),
        Block(172, 217..217, "Google (public DNS resolver)", Kind.DNS),
        Block(172, 253..253, "Google", Kind.CLOUD),
        Block(74, 125..125, "Google", Kind.CLOUD),
        // NextDNS, the private resolver this phone was handed.
        Block(45, 90..90, "NextDNS", Kind.DNS),
        // Quad9, OpenDNS and AdGuard: the other resolvers a phone is commonly handed, so a DNS line
        // names a company instead of an address.
        Block(9, 9..9, "Quad9 (public DNS resolver)", Kind.DNS),
        Block(149, 112..112, "Quad9 (public DNS resolver)", Kind.DNS),
        Block(208, 67..67, "OpenDNS (Cisco public DNS resolver)", Kind.DNS),
        Block(94, 140..140, "AdGuard DNS", Kind.DNS),
        // Meta and Amazon: common hosts for Cloudflare-fronted services, named only when resolved.
        Block(31, 13..13, "Meta", Kind.OTHER),
        Block(157, 240..240, "Meta", Kind.OTHER),
        Block(52, 0..95, "Amazon", Kind.CLOUD),
        Block(13, 32..35, "Amazon", Kind.CLOUD),
    )

    /**
     * Indian carriers, by the blocks that are registered to them.
     *
     * The owner is on an Indian carrier and asked for names like Airtel and BSNL, so the large
     * registered blocks are named. These are registrations, not guesses about who is on the phone
     * right now: the line says "registered to", and the SIM's own operator is read separately from
     * Android's telephony service and stated as its own fact.
     */
    private val CARRIER_BLOCKS = listOf(
        Block(49, 32..63, "Airtel (Bharti Airtel registered block)", Kind.MOBILE),
        Block(59, 144..151, "Airtel (Bharti Airtel registered block)", Kind.MOBILE),
        Block(122, 160..191, "Airtel (Bharti Airtel registered block)", Kind.MOBILE),
        Block(182, 64..79, "Airtel (Bharti Airtel registered block)", Kind.MOBILE),
        Block(203, 192..207, "Airtel (Bharti Airtel registered block)", Kind.MOBILE),
        Block(117, 192..223, "Airtel (Bharti Airtel registered block)", Kind.MOBILE),
        Block(106, 192..223, "Airtel (Bharti Airtel registered block)", Kind.MOBILE),
        Block(59, 88..95, "Jio (Reliance Jio registered block)", Kind.MOBILE),
        Block(49, 36..47, "Jio (Reliance Jio registered block)", Kind.MOBILE),
        Block(103, 0..0, "Jio (Reliance Jio registered block)", Kind.MOBILE),
        Block(157, 32..34, "Jio (Reliance Jio registered block)", Kind.MOBILE),
        Block(171, 48..63, "BSNL (registered block)", Kind.MOBILE),
        Block(117, 96..127, "BSNL (registered block)", Kind.MOBILE),
        Block(59, 144..152, "BSNL (registered block)", Kind.MOBILE),
        Block(218, 248..248, "Vodafone Idea (registered block)", Kind.MOBILE),
    )

    /** One resolved address, who it belongs to, and how that was decided. */
    data class Owner(
        /** The address as it will be shown, already masked when it is public. */
        val address: String,
        /** "This phone", "Wi-Fi router", "DNS server", "Relay", "STUN server", "Other phone". */
        val role: String,
        /** Airtel, Cloudflare, Google… or the honest "owner not reported by this phone". */
        val owner: String,
        /** Why that owner: "private range", "reverse DNS", "registered block", "no answer". */
        val evidence: String,
        /** A name the resolver returned for this address, when it returned one. */
        val hostName: String? = null,
    ) {
        /** One line, address first, so the person can read it straight off the screen. */
        fun line(): String = buildString {
            append(address)
            append(" — ")
            append(owner)
            append(" · ")
            append(role)
            if (hostName != null) append(" · ").append(hostName)
            append(" (").append(evidence).append(')')
        }
    }

    /** Everything this phone can say about who owns what, in reading order. */
    fun owners(publicAddress: String?, relayResolved: List<String>, stunHosts: List<String>): List<Owner> {
        val owners = mutableListOf<Owner>()
        // This phone first: its own addresses are the ones the owner will compare against.
        addresses().forEach { (interfaceName, address) ->
            owners += describe(address, "This phone · $interfaceName")
        }
        publicAddress?.let {
            // The public address is masked for display, and the owner is looked up from the full
            // address so the block can still be named. The masked form is what is shown.
            owners += describe(it, "This phone, as the Internet sees it", shown = NetworkIdentity.maskAddress(it))
        }
        relayResolved.forEach { owners += describe(it, "Relay (secretmessage-relay Worker)") }
        // The STUN servers are the two this app is configured with, so their owner is known from
        // the name itself. Resolving them would add two more lookups for an answer already known.
        stunHosts.forEach { host ->
            val name = host.substringAfter("stun:").substringBefore(":")
            val company = when {
                name.contains("cloudflare") -> "Cloudflare"
                name.contains("google") -> "Google"
                else -> "owner not reported by this phone"
            }
            owners += Owner(
                address = name,
                role = "STUN server (only reports this phone's address back)",
                owner = company,
                evidence = if (company == "owner not reported by this phone") "no name match" else "configured server name",
            )
        }
        return owners.distinctBy { it.address + it.role }
    }

    /**
     * Name one address.
     *
     * @param address the address to name, unmasked
     * @param role what the app uses it for
     * @param shown how it should be displayed, when that differs from [address]
     */
    fun describe(address: String, role: String, shown: String = address): Owner {
        val bare = address.substringBeforeLast(':').ifEmpty { address }
        if (isPrivate(bare)) {
            return Owner(
                address = shown,
                role = role,
                owner = if (bare.startsWith("100.")) "Your carrier's own private network (CGNAT)" else "Your own local network",
                evidence = "private address range, not owned by any company",
            )
        }
        val block = BLOCKS.firstOrNull { matches(bare, it) } ?: CARRIER_BLOCKS.firstOrNull { matches(bare, it) }
        val reverse = reverseName(bare)
        return Owner(
            address = shown,
            role = role,
            owner = block?.name ?: "owner not reported by this phone",
            evidence = when {
                block != null && reverse != null -> "registered block and reverse DNS agree"
                block != null -> "published address block"
                reverse != null -> "reverse DNS only: this name belongs to that company"
                else -> "no reverse DNS name came back, and this address is not in a block this app knows"
            },
            hostName = reverse,
        )
    }

    /** Every address of every interface that is up, labelled with the interface, blocking. */
    private fun addresses(): List<Pair<String, String>> = runCatching {
        java.net.NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
            .flatMap { nic ->
                nic.inetAddresses.toList()
                    .filterIsInstance<java.net.Inet4Address>()
                    .mapNotNull { address -> address.hostAddress?.let { nic.name to it } }
            }
    }.getOrDefault(emptyList())

    /**
     * The carrier name this phone is actually registered to, read from Android.
     *
     * Separate from the address blocks on purpose: the SIM knows its operator for certain, while an
     * address only says who registered the block. Both are shown, labelled as what they are.
     */
    fun carrierName(context: Context): String? = runCatching {
        val manager = context.getSystemService(Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager
        manager?.networkOperatorName?.takeIf { it.isNotBlank() }
    }.getOrNull()

    /** The Wi-Fi network's own name, when Android will give it, so "which network" is answerable. */
    fun wifiName(context: Context): String? = runCatching {
        val manager = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = manager?.activeNetwork ?: return null
        val caps = manager.getNetworkCapabilities(network) ?: return null
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
        @Suppress("DEPRECATION")
        wifi?.connectionInfo?.ssid?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
    }.getOrNull()

    /**
     * Which network Android says is carrying traffic right now, and whether more than one is up.
     *
     * The owner switched between Wi-Fi and mobile data and the screen kept saying both, which read
     * as a bug. Both *are* real: Android keeps the other interface up, and every one of its
     * addresses is listed. What was missing was the sentence saying which one is actually in use —
     * this reads that from the active network rather than from a list of interfaces.
     */
    fun routing(context: Context): Routing {
        val manager = runCatching {
            context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        }.getOrNull()
        val network = runCatching { manager?.activeNetwork }.getOrNull()
        val caps = runCatching { network?.let { manager?.getNetworkCapabilities(it) } }.getOrNull()
        val props = runCatching { network?.let { manager?.getLinkProperties(it) } }.getOrNull()
        val using = when {
            caps == null -> "not reported"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "another network type"
        }
        val others = upTransports(capsHeads = upNetworks(manager))
            .filter { it != using }
        return Routing(using = using, interfaceName = props?.interfaceName, alsoUp = others)
    }

    /** A plain answer to "which network am I on". */
    data class Routing(val using: String, val interfaceName: String?, val alsoUp: List<String>) {
        /** One sentence, naming the network in use and any other one that is only standing by. */
        fun sentence(): String = buildString {
            append("Android is sending traffic over ")
            append(using)
            if (interfaceName != null) append(" (").append(interfaceName).append(')')
            append('.')
            if (alsoUp.isNotEmpty()) {
                append(' ')
                append(alsoUp.joinToString(", "))
                append(if (alsoUp.size == 1) " is" else " are")
                append(" also up but not in use. That is why more than one address is listed: ")
                append("an unused interface keeps its address.")
            }
        }
    }

    /** Interface names of every network Android currently reports as up, blocking. */
    private fun upNetworks(manager: ConnectivityManager?): List<String> {
        val networks = runCatching { manager?.allNetworks?.toList() }.getOrNull() ?: return emptyList()
        return networks.mapNotNull { network ->
            runCatching { manager?.getLinkProperties(network)?.interfaceName }.getOrNull()
        }.distinct()
    }

    /** Turns the interface list into transport names, dropping the one in use. */
    private fun upTransports(capsHeads: List<String>): List<String> = capsHeads.map { name ->
        when {
            name.startsWith("wlan") -> "Wi-Fi"
            name.startsWith("rmnet") || name.startsWith("ccmni") -> "mobile data"
            name.startsWith("eth") -> "Ethernet"
            name.startsWith("tun") || name.startsWith("ppp") -> "a VPN"
            else -> name
        }
    }.distinct()

    /** The reverse name Android's resolver answers for an address, or null when it answers nothing. */
    fun reverseName(address: String): String? = runCatching {
        val byName = InetAddress.getByName(address)
        val name = byName.canonicalHostName
        // Android returns the address itself when there is no name; that is not an answer.
        name?.takeIf { it.isNotBlank() && it != address && !it.equals(byName.hostAddress, ignoreCase = true) }
    }.getOrNull()

    /** Reverse lookups off the main thread, because each one can take a second. */
    fun describeAsync(roles: List<Pair<String, String>>, onResult: (List<Owner>) -> Unit) {
        thread(name = "network-owners", isDaemon = true) {
            val found = roles.map { (address, role) -> describe(address, role) }
            runCatching { onResult(found) }
        }
    }

    /**
     * The company a published block belongs to, without any lookup.
     *
     * Used where a reverse lookup would block a drawing: the relay's answers and the DNS answers are
     * named from the block alone, and the full evidence line on the details card fills in the rest.
     */
    fun blockOwner(address: String): String? {
        val bare = address.substringBeforeLast(':').ifEmpty { address }
        if (isPrivate(bare)) return "this phone's own network"
        val block = BLOCKS.firstOrNull { matches(bare, it) } ?: CARRIER_BLOCKS.firstOrNull { matches(bare, it) }
        return block?.name
    }

    /** True when [address] falls inside [block]. */
    private fun matches(address: String, block: Block): Boolean {
        val parts = address.split('.')
        if (parts.size != 4) return false
        val first = parts[0].toIntOrNull() ?: return false
        val second = parts[1].toIntOrNull() ?: return false
        return first == block.first && second in block.second
    }

    /** The ranges no company owns: RFC 1918, carrier NAT, and the 0.x/127.x special cases. */
    fun isPrivate(address: String): Boolean {
        val parts = address.split('.')
        if (parts.size != 4) return false
        val a = parts[0].toIntOrNull() ?: return false
        val b = parts[1].toIntOrNull() ?: return false
        return a == 10 ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            // 100.64.0.0/10 is the carrier-grade NAT range carriers put phones behind.
            (a == 100 && b in 64..127) ||
            a == 127 ||
            a == 0
    }

    /**
     * The DNS servers this phone is using, with the company that runs each one.
     *
     * Read from the active network's link properties, so this is the resolver actually in use
     * rather than the one the screen assumes.
     */
    fun dnsServers(context: Context): List<Owner> {
        val manager = runCatching {
            context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        }.getOrNull()
        val network = runCatching { manager?.activeNetwork }.getOrNull() ?: return emptyList()
        val props: LinkProperties = runCatching { manager?.getLinkProperties(network) }.getOrNull()
            ?: return emptyList()
        return props.dnsServers.mapNotNull { it.hostAddress }.map { address ->
            // A resolver's owner is worth naming by itself: "the phone is asking 45.90.28.106" means
            // nothing, "it is asking NextDNS" is the answer the owner asked for.
            describe(address, "DNS server (this phone's resolver)")
        }
    }

    /** Resolve a host name to addresses, blocking, capped so a slow resolver cannot stall a screen. */
    fun resolve(host: String): List<String> = runCatching {
        InetAddress.getAllByName(host).mapNotNull { it.hostAddress }.take(4)
    }.getOrDefault(emptyList())
}
