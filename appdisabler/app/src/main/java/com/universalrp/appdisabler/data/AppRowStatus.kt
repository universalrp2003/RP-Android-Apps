package com.universalrp.appdisabler.data

/**
 * Concise row text built only from state the app currently observes. A remembered suspension
 * action is a recovery hint, not a substitute for the live suspension API result.
 */
internal fun appRowStatus(app: AppInfo, runningProcessNames: Set<String>?): String? {
    val processVisible = packageHasVisibleProcess(app.packageName, runningProcessNames)
    return when {
        !app.isEnabled && app.isSuspended && processVisible -> "● disabled + suspended · running now"
        !app.isEnabled && app.isSuspended -> "● disabled + suspended · may run"
        !app.isEnabled && processVisible -> "● disabled · running now"
        !app.isEnabled -> "● disabled · Enable to restore"
        app.isSuspended && processVisible -> "● suspended · running now"
        app.isSuspended -> "● suspended · may still run"
        !app.isSuspensionKnown && app.isSuspensionRemembered && processVisible -> "● suspension unknown · running now"
        !app.isSuspensionKnown && app.isSuspensionRemembered -> "● suspension unknown · Enable to recover"
        !app.isSuspensionKnown && processVisible -> "● suspension unknown · running now"
        !app.isSuspensionKnown -> "● suspension status unknown"
        processVisible -> "● running now"
        app.isStopped -> "● marked stopped by Android"
        else -> null
    }
}
