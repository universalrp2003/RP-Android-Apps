package com.rpideas.secretmessage.wifitest

import java.util.Locale

/** Open Relay TURN credentials. The Settings store encrypts them at rest; never log or diagnose them. */
internal data class DirectTurnConfiguration private constructor(
    val urls: List<String>,
    val username: String,
    val password: String,
) {
    /** A data class would otherwise print the password if a future caller accidentally logged it. */
    override fun toString(): String = "DirectTurnConfiguration(urls=${urls.size}, credentials=<redacted>)"

    companion object {
        private const val MAX_URLS = 8
        private const val MAX_INPUT = 8_192
        private val urlPattern = Regex(
            "^(turn|turns):([a-z0-9][a-z0-9.-]*):(\\d{1,5})(?:\\?transport=(udp|tcp))?$",
            RegexOption.IGNORE_CASE,
        )

        /** Accept only TURN URLs on Metered's Open Relay hosts, never an arbitrary credential destination. */
        fun parse(urlsText: String, username: String, password: String): DirectTurnParseResult {
            if (urlsText.length > MAX_INPUT) return DirectTurnParseResult.Invalid(DirectTurnInputError.URL_TOO_LONG)
            if (username.length > 512 || password.length > 1_024) {
                return DirectTurnParseResult.Invalid(DirectTurnInputError.CREDENTIALS_TOO_LONG)
            }
            val urls = urlsText.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase(Locale.ROOT) }
                .toList()
            if (urls.isEmpty()) return DirectTurnParseResult.Invalid(DirectTurnInputError.URLS)

            val normalized = LinkedHashSet<String>()
            for (url in urls) {
                if (url.length > 512) return DirectTurnParseResult.Invalid(DirectTurnInputError.URL_TOO_LONG)
                if (url.any { it.isWhitespace() || it.isISOControl() }) return DirectTurnParseResult.Invalid(DirectTurnInputError.URLS)
                val match = urlPattern.matchEntire(url) ?: return DirectTurnParseResult.Invalid(DirectTurnInputError.URLS)
                val scheme = match.groupValues[1].lowercase(Locale.ROOT)
                val host = match.groupValues[2].lowercase(Locale.ROOT)
                val port = match.groupValues[3].toIntOrNull() ?: return DirectTurnParseResult.Invalid(DirectTurnInputError.URLS)
                val transport = match.groupValues[4].lowercase(Locale.ROOT)
                if (port !in 1..65_535 || !isOpenRelayHost(host) || (scheme == "turns" && transport == "udp")) {
                    return DirectTurnParseResult.Invalid(DirectTurnInputError.URLS)
                }
                normalized += buildString {
                    append(scheme); append(':'); append(host); append(':'); append(port)
                    if (transport.isNotEmpty()) { append("?transport="); append(transport) }
                }
                if (normalized.size > MAX_URLS) return DirectTurnParseResult.Invalid(DirectTurnInputError.URLS)
            }

            val user = username.trim()
            val secret = password.trim()
            if (user.isEmpty() || secret.isEmpty() || user.any(Char::isISOControl) || secret.any(Char::isISOControl)) {
                return DirectTurnParseResult.Invalid(DirectTurnInputError.CREDENTIALS)
            }
            if (user.length > 256 || secret.length > 512) {
                return DirectTurnParseResult.Invalid(DirectTurnInputError.CREDENTIALS_TOO_LONG)
            }
            return DirectTurnParseResult.Valid(DirectTurnConfiguration(normalized.toList(), user, secret))
        }

        private fun isOpenRelayHost(host: String): Boolean {
            if (host != "metered.ca" && !host.endsWith(".metered.ca")) return false
            return host.split('.').all { label ->
                label.isNotEmpty() && label.length <= 63 && label.first().isLetterOrDigit() &&
                    label.last().isLetterOrDigit() && label.all { it.isLetterOrDigit() || it == '-' }
            }
        }
    }
}

internal sealed interface DirectTurnParseResult {
    data class Valid(val configuration: DirectTurnConfiguration) : DirectTurnParseResult
    data class Invalid(val reason: DirectTurnInputError) : DirectTurnParseResult
}

internal enum class DirectTurnInputError { URLS, CREDENTIALS, URL_TOO_LONG, CREDENTIALS_TOO_LONG }
