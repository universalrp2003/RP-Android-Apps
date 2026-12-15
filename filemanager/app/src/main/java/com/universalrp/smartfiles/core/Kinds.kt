package com.universalrp.smartfiles.core

/**
 * What another app means when it asks the person for files of some kind, for example
 * "audio/&#42;" (any sound file), "image/png" (exactly that) or a star for both halves (anything).
 */
object Kinds {
    /** The family a name belongs to by its ending, for files whose exact kind the device does not know. */
    private fun family(name: String): String = when (Names.category(name)) {
        Category.IMAGE -> "image"
        Category.VIDEO -> "video"
        Category.AUDIO -> "audio"
        else -> ""
    }

    /**
     * True when a file called [name] is of one of the [wanted] kinds. [type] is the kind the
     * device itself gives for the name's ending, or null when it knows none.
     */
    fun accepts(name: String, type: String?, wanted: List<String>): Boolean {
        val exact = type?.trim()?.lowercase() ?: ""
        val family = family(name)
        if (wanted.isEmpty()) return true
        return wanted.any { raw ->
            val kind = raw.trim().lowercase()
            when {
                kind.isEmpty() || kind == "*" || kind == "*/*" -> true
                kind.endsWith("/*") -> {
                    val half = kind.dropLast(2)
                    exact.startsWith("$half/") || family == half
                }
                else -> exact == kind
            }
        }
    }

    /**
     * True for the part of Android that installs apps, by its package name (Google's, the plain
     * Android one, and the makers' own, all carry "packageinstaller"). It answers only an app
     * that holds the install permission, so it is left out of this app's "open with" list.
     */
    fun isInstaller(packageName: String): Boolean = packageName.lowercase().contains("packageinstaller")

    /**
     * True when an app other than [own] answers "open a document" on this device; [handlers]
     * are the package names that answer it. Then this app leaves that question alone.
     */
    fun othersAnswer(handlers: List<String>, own: String): Boolean = handlers.any { it != own }
}
