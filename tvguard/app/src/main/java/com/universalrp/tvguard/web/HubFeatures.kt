package com.universalrp.tvguard.web

/** A disabled control is rejected by the server, even for a direct HTTP request. */
data class HubFeatures(
    val remote: Boolean = false,
    val screenshot: Boolean = false,
    val ramBoost: Boolean = false
) {
    fun allows(path: String): Boolean = when {
        path == "/api/screenshot" -> remote && screenshot
        path == "/api/boost" -> remote && ramBoost
        // Every control lives under /api/. A route added later is closed until the remote switch
        // is on, without anyone having to remember to list it here.
        path.startsWith("/api/") -> remote
        else -> true
    }
}
