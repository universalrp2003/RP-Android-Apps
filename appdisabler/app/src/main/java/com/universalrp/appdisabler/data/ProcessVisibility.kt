package com.universalrp.appdisabler.data

/**
 * Whether a shell process snapshot contains a process belonging to this package.
 * Android private subprocesses use `<package>:<name>`; don't miss those when the base
 * package process isn't present, and don't confuse a similarly-prefixed package name.
 * A null snapshot means unknown and is deliberately not treated as a visible process.
 */
internal fun packageHasVisibleProcess(packageName: String, processNames: Set<String>?): Boolean {
    if (packageName.isBlank() || processNames == null) return false
    return processNames.any { processName ->
        processName == packageName || processName.startsWith("$packageName:")
    }
}
