package com.universalrp.appdisabler.data

/** Strict dotted-decimal comparison without Int parsing or overflow. */
internal fun isNewerUpdateVersion(candidate: String, installed: String): Boolean {
    fun parts(value: String): List<String>? {
        if (value.length > 64 || !value.matches(Regex("[0-9]+(?:\\.[0-9]+){1,3}"))) return null
        return value.split('.').map { it.trimStart('0').ifEmpty { "0" } }
    }
    val candidateParts = parts(candidate) ?: return false
    val installedParts = parts(installed) ?: return false
    for (index in 0 until maxOf(candidateParts.size, installedParts.size)) {
        val left = candidateParts.getOrElse(index) { "0" }
        val right = installedParts.getOrElse(index) { "0" }
        val delta = if (left.length != right.length) left.length.compareTo(right.length) else left.compareTo(right)
        if (delta != 0) return delta > 0
    }
    return false
}
