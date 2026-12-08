package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import okio.ByteString.Companion.readByteString
import java.net.InetAddress
import java.util.concurrent.TimeUnit

/**
 * Address evidence, not a guess about the person using the phone.
 *
 * Private ranges are identified by their RFC meaning. Public addresses are named only from an
 * authoritative RDAP network registration or labelled as unverified. RDAP identifies the registered
 * network operator/block, not the subscriber, current route, physical location or account holder.
 */
internal object NetworkOwners {
    internal data class Registration(
        val address: String,
        val name: String?,
        val handle: String?,
        val range: String?,
        val country: String?,
        val type: String?,
        val source: String?,
        val error: String? = null,
    )

    /** One address, its role, and the evidence behind any owner label. */
    data class Owner(
        val address: String,
        val role: String,
        val owner: String,
        val evidence: String,
        val registration: Registration? = null,
    ) {
        fun line(): String = buildString {
            append(address).append(" — ").append(owner).append(" · ").append(role)
            registration?.range?.let { append(" · block ").append(it) }
            registration?.country?.let { append(" · country ").append(it) }
            registration?.handle?.let { append(" · handle ").append(it) }
            append(" (").append(evidence).append(')')
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    /** Build the screen's evidence list from observed values and RDAP results. */
    fun owners(
        localAddresses: List<String>,
        publicAddresses: List<PublicAddressObservation>,
        relayResolved: List<String>,
        stunHosts: List<String>,
        stunResolved: List<String>,
        turnHosts: List<String>,
        turnResolved: List<String>,
        dnsServers: List<String>,
        registrations: Map<String, Registration>,
        liveRelay: ConnectionFacts.TlsHandshake? = null,
        mediaPairs: List<DirectSelectedCandidatePair> = emptyList(),
    ): List<Owner> = buildList {
        localAddresses.forEach { add(describe(it, "This phone · active network", registration = registrations[bareAddress(it)])) }
        publicAddresses.forEach { observation ->
            add(describe(
                observation.host,
                "This phone's public endpoint, observed by ${observation.source}",
                shown = observation.endpoint,
                registration = registrations[observation.host],
            ))
        }
        relayResolved.forEach { add(describe(it, "Relay address (fresh lookup)", registration = registrations[bareAddress(it)])) }
        stunResolved.forEach { add(describe(it, "STUN address (fresh lookup)", registration = registrations[bareAddress(it)])) }
        turnResolved.forEach { add(describe(it, "TURN address (fresh lookup)", registration = registrations[bareAddress(it)])) }
        dnsServers.forEach { add(describe(it, "DNS server configured by Android", registration = registrations[bareAddress(it)])) }
        liveRelay?.remoteAddress?.let { add(describe(it, "Live relay socket peer", registration = registrations[bareAddress(it)])) }
        liveRelay?.localAddress?.let { add(describe(it, "This phone · live relay socket", registration = registrations[bareAddress(it)])) }
        mediaPairs.forEach { pair ->
            pair.local?.address?.let { add(describe(it, "Selected local call endpoint", registration = registrations[bareAddress(it)])) }
            pair.local?.relatedAddress?.let { add(describe(it, "Selected local call related address", registration = registrations[bareAddress(it)])) }
            pair.remote?.address?.let { add(describe(it, "Selected remote call endpoint", registration = registrations[bareAddress(it)])) }
        }
        stunHosts.forEach { host ->
            val name = host.substringAfter("stun:").substringBefore(':')
            add(Owner(name, "Configured STUN service name", serviceName(name), "configured hostname, not an ownership lookup"))
        }
        turnHosts.forEach { host ->
            add(Owner(host, "Configured TURN service name", serviceName(host), "configured hostname, not an ownership lookup"))
        }
    }.distinctBy { it.address + it.role }

    /** Describe one address using only registry evidence; no owner is inferred from its range. */
    fun describe(
        address: String,
        role: String,
        shown: String = address,
        registration: Registration? = null,
    ): Owner {
        val bare = bareAddress(address)
        if (isPrivate(bare)) {
            val secondOctet = bare.split('.').getOrNull(1)?.toIntOrNull() ?: -1
            val carrierNat = bare.startsWith("100.") && secondOctet in 64..127
            return Owner(
                address = shown,
                role = role,
                owner = if (carrierNat) "Carrier-grade NAT private range" else "Private network address",
                evidence = if (carrierNat) "RFC 6598 shared carrier space; no public owner or subscriber identity" else "RFC 1918/private or special-use space; no public owner",
            )
        }
        val registered = registration?.takeIf { it.error == null && (!it.name.isNullOrBlank() || !it.handle.isNullOrBlank()) }
        return Owner(
            address = shown,
            role = role,
            owner = registered?.name ?: registered?.handle ?: "Owner not verified",
            evidence = when {
                registered != null -> "RDAP network registration; not subscriber identity, location or proof of the active route"
                registration?.error != null -> "RDAP: ${registration.error}"
                else -> "no RDAP registration was available; owner not guessed from an address range"
            },
            registration = registered ?: registration,
        )
    }

    /**
     * Look up public address registrations through rdap.org, which redirects to the authoritative
     * regional registry. This sends each queried public IP to rdap.org and that registry. Private,
     * loopback and link-local addresses are never sent. Results stay in memory for this screen.
     */
    suspend fun lookupRegistrations(addresses: List<String>): Map<String, Registration> = withContext(Dispatchers.IO) {
        val clean = addresses.map(::bareAddress).filter { isPublicLiteral(it) }.distinct().take(MAX_LOOKUPS)
        coroutineScope {
            clean.map { address -> async { address to lookup(address) } }.associate { it.await() }
        }
    }

    fun lookup(address: String): Registration {
        val bare = bareAddress(address)
        if (!isPublicLiteral(bare)) return Registration(bare, null, null, null, null, null, null, "not a public literal")
        return try {
            val url = HttpUrl.Builder().scheme("https").host("rdap.org")
                .addPathSegment("ip").addPathSegment(bare).build()
            val request = Request.Builder().url(url)
                .header("Accept", "application/rdap+json")
                .header("Cache-Control", "no-cache")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Registration(bare, null, null, null, null, null, response.request.url.toString(), "HTTP ${response.code}")
                } else {
                    parse(response.body?.source()?.readByteString(MAX_BODY_BYTES)?.utf8().orEmpty(), bare, response.request.url.toString())
                }
            }
        } catch (_: Exception) {
            Registration(bare, null, null, null, null, null, null, "lookup failed or timed out")
        }
    }

    internal fun parse(body: String, address: String, source: String): Registration = runCatching {
        val root = JSONObject(body)
        val start = root.optString("startAddress").takeIf { it.isNotBlank() }
        val end = root.optString("endAddress").takeIf { it.isNotBlank() }
        Registration(
            address = address,
            name = root.optString("name").takeIf { it.isNotBlank() },
            handle = root.optString("handle").takeIf { it.isNotBlank() },
            range = when {
                start == null -> null
                end == null -> start
                start == end -> start
                else -> "$start – $end"
            },
            country = root.optString("country").takeIf { it.isNotBlank() },
            type = root.optString("type").takeIf { it.isNotBlank() },
            source = source,
        )
    }.getOrElse { Registration(address, null, null, null, null, null, source, "invalid RDAP response") }

    /** Android's currently configured DNS servers, with no ownership claim without RDAP evidence. */
    fun dnsServers(context: Context): List<Owner> =
        NetworkIdentity(context).linkDetails().dnsServers.map { describe(it, "DNS server configured by Android") }

    /** The SIM's reported carrier name. This is separate from the registration of an IP block. */
    fun carrierName(context: Context): String? = runCatching {
        val manager = context.getSystemService(Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager
        manager?.networkOperatorName?.takeIf { it.isNotBlank() }
    }.getOrNull()

    /** The Wi-Fi network's own name, when Android will give it. */
    fun wifiName(context: Context): String? = runCatching {
        val manager = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = manager?.activeNetwork ?: return null
        val caps = manager.getNetworkCapabilities(network) ?: return null
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
        @Suppress("DEPRECATION")
        wifi?.connectionInfo?.ssid?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
    }.getOrNull()

    /** Which network Android says is carrying traffic, and which other transports are merely up. */
    fun routing(context: Context): Routing {
        val manager = runCatching {
            context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        }.getOrNull()
        val network = runCatching { manager?.activeNetwork }.getOrNull()
        val caps = runCatching { network?.let { manager?.getNetworkCapabilities(it) } }.getOrNull()
        val props = runCatching { network?.let { manager?.getLinkProperties(it) } }.getOrNull()
        val using = transport(caps) ?: "not reported"
        val others = runCatching { manager?.allNetworks?.toList().orEmpty() }.getOrDefault(emptyList())
            .mapNotNull { other -> runCatching { manager?.getNetworkCapabilities(other) }.getOrNull() }
            .mapNotNull(::transport)
            .filter { it != using }.distinct()
        return Routing(using, props?.interfaceName, others)
    }

    data class Routing(val using: String, val interfaceName: String?, val alsoUp: List<String>) {
        fun sentence(): String = buildString {
            append("Android is sending traffic over ").append(using)
            interfaceName?.let { append(" (").append(it).append(')') }
            append('.')
            if (alsoUp.isNotEmpty()) {
                append(' ').append(alsoUp.joinToString(", "))
                append(if (alsoUp.size == 1) " is" else " are")
                append(" also up but not in use. An unused interface keeps its address.")
            }
        }
    }

    private fun transport(capabilities: NetworkCapabilities?): String? = when {
        capabilities == null -> null
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile data"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
        else -> "another network type"
    }

    /** A hostname from a fresh lookup, blocking and capped. */
    fun resolve(host: String): List<String> = runCatching {
        InetAddress.getAllByName(host).mapNotNull { it.hostAddress }.distinct().take(4)
    }.getOrDefault(emptyList())

    fun isPrivate(address: String): Boolean {
        val parts = address.split('.')
        if (parts.size == 4) {
            val a = parts[0].toIntOrNull() ?: return false
            val b = parts[1].toIntOrNull() ?: return false
            return a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168) ||
                (a == 100 && b in 64..127) || a == 127 || a == 0 ||
                (a == 169 && b == 254) || (a == 224 && b in 224..255)
        }
        val lower = address.lowercase()
        return lower.startsWith("fc") || lower.startsWith("fd") || lower.startsWith("fe80:") ||
            lower == "::1" || lower == "::"
    }

    private fun isPublicLiteral(address: String): Boolean {
        if (isPrivate(address)) return false
        return if (address.count { it == '.' } == 3) {
            val parts = address.split('.')
            parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }
        } else address.contains(':') && PublicDns.isIpLiteral(address)
    }

    fun bareAddress(value: String): String {
        val trimmed = value.trim()
        if (trimmed.startsWith('[')) return trimmed.substringAfter('[').substringBefore(']')
        return if (trimmed.count { it == ':' } == 1) trimmed.substringBefore(':') else trimmed
    }

    private fun serviceName(host: String): String = when {
        host.contains("cloudflare") -> "Cloudflare (configured service name)"
        host.contains("google") -> "Google (configured service name)"
        host.contains("metered.ca") -> "Metered Open Relay (configured service name)"
        else -> "Configured service"
    }

    private const val MAX_LOOKUPS = 12
    private const val MAX_BODY_BYTES = 131_072L
}
