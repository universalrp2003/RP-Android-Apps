package com.universalrp.rpastrology.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent

/**
 * Crash-proof activity launch (owner 0.8.0): unwraps any
 * [ContextWrapper] chain (e.g. the per-app-language localized
 * context, which is NOT an Activity) to find a real [Activity];
 * when the context is not an Activity, adds
 * [Intent.FLAG_ACTIVITY_NEW_TASK] as Android requires. Never
 * throws — returns whether the launch succeeded so callers can
 * fall back gracefully. Use in place of every raw
 * `context.startActivity(...)`.
 */
fun safeStartActivity(context: Context, intent: Intent): Boolean {
    val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
        .firstOrNull { it is Activity } as? Activity
    if (activity == null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching { (activity ?: context).startActivity(intent) }.isSuccess
}
