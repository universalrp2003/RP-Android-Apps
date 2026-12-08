package com.rpideas.secretmessage.wifitest

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import okio.ByteString.Companion.readByteString
import java.net.Inet6Address
import java.net.InetAddress
import java.util.Locale
import java.util.concurrent.TimeUnit

/** A fresh DNS answer, labelled with the resolver that supplied it. */
internal data class DnsResolverAnswer(
    val resolver: String,
    val addresses: List<String>,
    val error: String? = null,
    val elapsedMillis: Long,
)

internal data class DnsResolution(
    val host: String,
    val android: List<String>,
    val public: List<DnsResolverAnswer>,
)

/**
 * Independent, encrypted DNS checks for the public service names this app uses.
 *
 * Android's answer is a fresh system lookup, not proof of which address an already-open socket
 * selected. Cloudflare and Google answers are separate DNS-over-HTTPS observations. They can differ
 * because of geography, load balancing, filtering or timing; the live relay handshake remains the
 * source of truth for the relay socket's actual peer address.
 */
internal object PublicDns {
    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private data class Resolver(val name: String, val endpoint: String)

    private val resolvers = listOf(
        Resolver("Cloudflare DoH", "https://cloudflare-dns.com/dns-query"),
        Resolver("Google DoH", "https://dns.google/resolve"),
    )

    suspend fun resolveAll(hosts: List<String>): List<DnsResolution> = withContext(Dispatchers.IO) {
        val clean = hosts.map { it.trim().lowercase(Locale.ROOT) }
            .filter { isHostname(it) || isIpLiteral(it) }
            .distinct()
            .take(MAX_HOSTS)
        coroutineScope {
            clean.map { host -> async { resolve(host) } }.map { it.await() }
        }
    }

    fun resolve(host: String): DnsResolution {
        val clean = host.trim().lowercase(Locale.ROOT)
        val android = runCatching {
            InetAddress.getAllByName(clean).mapNotNull { it.hostAddress }.distinct().take(MAX_ADDRESSES)
        }.getOrDefault(emptyList())
        val public = if (isIpLiteral(clean)) emptyList() else resolvers.map { resolver ->
            query(resolver, clean)
        }
        return DnsResolution(clean, android, public)
    }

    private fun query(resolver: Resolver, host: String): DnsResolverAnswer {
        val started = System.nanoTime()
        return try {
            val url = HttpUrl.Builder().apply {
                if (resolver.name.startsWith("Google")) {
                    scheme("https"); host("dns.google"); addPathSegment("resolve")
                } else {
                    parse(resolver.endpoint)
                }
                addQueryParameter("name", host)
                addQueryParameter("type", "A")
            }.build()
            val request = Request.Builder().url(url)
                .header("Accept", "application/dns-json")
                .header("Cache-Control", "no-cache")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    DnsResolverAnswer(resolver.name, emptyList(), "HTTP ${response.code}", elapsed(started))
                } else {
                    val body = response.body?.source()?.readByteString(MAX_BODY_BYTES)?.utf8().orEmpty()
                    val parsed = parseBody(body)
                    DnsResolverAnswer(
                        resolver.name,
                        parsed,
                        when {
                            parsed.isEmpty() && body.contains("\"Status\": 0", ignoreCase = true) -> "no A records"
                            body.contains("\"Status\": 0", ignoreCase = true) -> null
                            else -> "resolver did not return a successful answer"
                        },
                        elapsed(started),
                    )
                }
            }
        } catch (_: Exception) {
            DnsResolverAnswer(resolver.name, emptyList(), "lookup failed or timed out", elapsed(started))
        }
    }

    /** Exposed as a pure parser so the fixed JSON fields can be tested without network access. */
    internal fun parseBody(body: String): List<String> = runCatching {
        val root = JSONObject(body)
        if (root.optInt("Status", -1) != 0) return emptyList()
        val answers = root.optJSONArray("Answer") ?: return emptyList()
        buildList {
            for (index in 0 until minOf(answers.length(), 32)) {
                val answer = answers.optJSONObject(index) ?: continue
                if (answer.optInt("type", -1) != 1) continue
                val address = answer.optString("data").trim()
                if (isIpLiteral(address)) add(address)
            }
        }.distinct().take(MAX_ADDRESSES)
    }.getOrDefault(emptyList())

    /** Extract only a hostname from a bounded TURN/STUN URL; credentials are never accepted here. */
    fun hostFromIceUrl(url: String): String? {
        val match = Regex("^[a-z]+:([a-z0-9][a-z0-9.-]*):[0-9]{1,5}(?:\\?transport=(?:udp|tcp))?$", RegexOption.IGNORE_CASE)
            .matchEntire(url) ?: return null
        return match.groupValues[1].lowercase(Locale.ROOT)
    }

    fun isHostname(value: String): Boolean =
        value.length in 1..253 && value.split('.').all { label ->
            label.isNotEmpty() && label.length <= 63 && label.first().isLetterOrDigit() &&
                label.last().isLetterOrDigit() && label.all { it.isLetterOrDigit() || it == '-' }
        }

    fun isIpLiteral(value: String): Boolean {
        if (IPV4.matches(value)) return value.split('.').all { (it.toIntOrNull() ?: -1) in 0..255 }
        return value.contains(':') && value.length <= 45 && runCatching {
            InetAddress.getByName(value) is Inet6Address
        }.getOrDefault(false)
    }

    private fun elapsed(started: Long): Long =
        ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(0L)

    private const val MAX_HOSTS = 6
    private const val MAX_ADDRESSES = 4
    private const val MAX_BODY_BYTES = 65_536L
    private val IPV4 = Regex("^(?:[0-9]{1,3}\\.){3}[0-9]{1,3}$")
}
