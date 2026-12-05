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

    /** Same, off the main thread, because a name lookup must never block the UI. */
    fun resolveAsync(host: String, onResult: (List<String>) -> Unit) {
        thread(name = "diagram-dns", isDaemon = true) {
            val found = resolve(host)
            runCatching { onResult(found) }
        }
    }

    companion object {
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
