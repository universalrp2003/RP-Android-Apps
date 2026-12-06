package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import java.net.Inet4Address

/**
 * Which network the app itself is using — as opposed to which one Android uses for everything else.
 *
 * The owner switched from Wi-Fi to mobile data and the screen still named Wi-Fi, which read as the
 * app being wrong: *"I switched wifi and mobile data but it shows both its wifi"*.
 *
 * Reading [ConnectivityManager.activeNetwork] gives Android's own default, and that default is
 * chosen by a scoring system the user cannot see. What an app's sockets do after that depends on
 * whether it follows the default — this app's do: it does not bind a socket to a network of its own
 * choosing. So the honest answer has three parts, and this file gathers all three:
 *
 *  1. **Android's default** — what the system would use right now.
 *  2. **Every other network that is still up** — a switched-away interface keeps its address, which
 *     is why two addresses appeared and looked like the app could not make up its mind.
 *  3. **What that means for the chat** — the open chat follows the default, so it moves with the
 *     switch; a chat that has not started has picked nothing yet.
 *
 * On the screen this becomes one sentence. Nothing is guessed: when the chat has not started, the
 * sentence says so instead of implying the chat is on the default network.
 */
internal object NetworkChoice {

    /** One network Android reports: its name, its transport, and the address the phone holds on it. */
    data class Option(
        /** `wlan0`, `rmnet_data1`, … */
        val interfaceName: String,
        /** `Wi-Fi`, `mobile data`, `Ethernet`, `a VPN`, or the bare interface name. */
        val transport: String,
        /** The IPv4 address this phone holds on it, or null when Android reports none. */
        val address: String?,
        /** True for the network Android would use for ordinary traffic right now. */
        val isDefault: Boolean,
    ) {
        /** "Wi-Fi (wlan0 · 192.168.10.100)". */
        fun label(): String = buildString {
            append(transport)
            append(" (")
            append(interfaceName)
            if (address != null) append(" · ").append(address)
            append(')')
        }
    }

    /**
     * What the open chat is doing about networks.
     *
     * @param open true when a chat is running; false means it has not picked anything yet
     * @param direct true when the chat is on the same-Wi-Fi direct path rather than the relay
     */
    data class ChatState(val open: Boolean, val direct: Boolean)

    /**
     * The one sentence the screen opens with.
     *
     * @param using the transport carrying Android's default traffic
     * @param options every network that is up, default first
     * @param chat what the open chat is doing, or null when no chat is open
     */
    fun sentence(using: String, options: List<Option>, chat: ChatState?): String {
        val active = options.firstOrNull { it.isDefault } ?: options.firstOrNull()
        val others = options.filter { it !== active }
        return buildString {
            append("Android is sending ordinary traffic over ")
            append(active?.label() ?: using)
            append('.')
            if (others.isNotEmpty()) {
                append(' ')
                append(others.joinToString(", ") { it.label() })
                append(if (others.size == 1) " is" else " are")
                append(" also up. ")
            }
            // The part that answers the owner's question: what the chat is doing, not what the
            // phone as a whole would do.
            when {
                chat == null || !chat.open ->
                    append("No chat is open, so nothing has picked a network yet.")
                chat.direct ->
                    append("The open chat is on the same Wi-Fi as the other phone, so switching the " +
                        "phone to mobile data does not move it; it ends when that Wi-Fi goes away.")
                else -> append("The open chat follows Android's choice, so it moved with you when you " +
                    "switched.")
            }
        }
    }

    /**
     * Every network Android currently reports as up, default first, blocking.
     *
     * Both interfaces are genuinely still up after a switch — that is why two addresses used to be
     * listed with no word about which one mattered — so both are named, and the default is marked.
     */
    fun options(context: Context): List<Option> {
        val manager = runCatching {
            context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        }.getOrNull() ?: return emptyList()
        val active = runCatching { manager.activeNetwork }.getOrNull()
        val networks = runCatching { manager.allNetworks?.toList() }.getOrNull().orEmpty()
        return networks.mapNotNull { network -> option(manager, network, network == active) }
            .sortedByDescending { it.isDefault }
    }

    /** One network, read from Android. Null when Android has no properties for it. */
    private fun option(manager: ConnectivityManager, network: Network, isDefault: Boolean): Option? {
        val properties: LinkProperties = runCatching { manager.getLinkProperties(network) }.getOrNull()
            ?: return null
        val capabilities = runCatching { manager.getNetworkCapabilities(network) }.getOrNull()
        val name = properties.interfaceName ?: return null
        // Loopback is a network too, and it is never the answer.
        if (runCatching { network == manager.activeNetwork }.getOrDefault(false).not() && name.startsWith("lo")) {
            return null
        }
        val address = properties.linkAddresses.map { it.address }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
            ?.hostAddress
        return Option(
            interfaceName = name,
            transport = transport(capabilities, name),
            address = address,
            isDefault = isDefault,
        )
    }

    /** The transport in words, from the capabilities, falling back to the interface name. */
    fun transport(capabilities: NetworkCapabilities?, interfaceName: String): String = when {
        capabilities == null -> fromInterfaceName(interfaceName)
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile data"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "a VPN"
        else -> fromInterfaceName(interfaceName)
    }

    private fun fromInterfaceName(name: String): String = when {
        name.startsWith("wlan") -> "Wi-Fi"
        name.startsWith("rmnet") || name.startsWith("ccmni") -> "mobile data"
        name.startsWith("eth") -> "Ethernet"
        name.startsWith("tun") || name.startsWith("ppp") -> "a VPN"
        else -> name
    }
}
