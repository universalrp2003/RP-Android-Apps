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
/**
 * Unwraps any [ContextWrapper] chain to the hosting [Activity]
 * (owner 0.8.3): returns null when there is none, or when the
 * activity is finishing/destroyed — dialogs and windows must
 * never be created from a non-Activity or dead context
 * (WindowManager.BadTokenException on Xiaomi/MIUI).
 */
fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) {
            return ctx.takeUnless { it.isFinishing || it.isDestroyed }
        }
        ctx = ctx.baseContext
    }
    return (ctx as? Activity)?.takeUnless { it.isFinishing || it.isDestroyed }
}

fun safeStartActivity(context: Context, intent: Intent): Boolean {
    val activity = context.findActivity()
    if (activity == null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching { (activity ?: context).startActivity(intent) }.isSuccess
}
