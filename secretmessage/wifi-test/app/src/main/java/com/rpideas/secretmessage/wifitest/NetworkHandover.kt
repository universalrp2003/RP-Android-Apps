package com.rpideas.secretmessage.wifitest

import android.net.LinkProperties
import java.net.Inet4Address

/** Tracks only the current default network and its in-memory address signature. Never log it. */
internal class NetworkHandover<T> {
    private var current: T? = null
    private var seen = false
    private var addresses: Set<String>? = null

    /** Initial availability establishes a baseline; a subsequent network change requires refresh. */
    fun available(network: T): Boolean {
        val changed = seen && current != network
        if (current != network) addresses = null
        current = network
        seen = true
        return changed
    }
    fun lost(network: T): Boolean {
        if (current != network) return false
        current = null
        addresses = null
        return true
    }
    /** Empty initial address reports are ignored; a real later address change is significant. */
    fun addresses(network: T, signature: Set<String>): Boolean {
        if (current != network || signature.isEmpty()) return false
        val old = addresses
        val retained = old?.intersect(signature)
        val changed = old != null && retained.isNullOrEmpty()
        // Remember the common baseline: replacement is detected even if the new address was
        // briefly advertised alongside the old one, without reacting to additions alone.
        addresses = if (old == null || changed) signature.toSet() else retained
        return changed
    }
}

/** Prefer IPv4 when present; avoid link-local and loopback addresses and never persist this data. */
internal fun networkAddressSignature(properties: LinkProperties): Set<String> {
    val usable = properties.linkAddresses.map { it.address }.filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
    val ipv4 = usable.filterIsInstance<Inet4Address>()
    return (if (ipv4.isNotEmpty()) ipv4 else usable).mapNotNull { it.hostAddress }.toSet()
}
