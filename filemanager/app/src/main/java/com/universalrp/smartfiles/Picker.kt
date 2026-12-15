package com.universalrp.smartfiles

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.universalrp.smartfiles.core.Kinds

/**
 * Decides whether this app answers "open a document" for other apps.
 *
 * On a phone Android's own Files app answers it, and this app stays out of the way. Some
 * televisions have no such app; then a music player's "add songs" opens nothing at all, unless
 * a file manager answers. Only in that case this app's chooser is switched on.
 */
object Picker {
    private const val ALIAS = "com.universalrp.smartfiles.PickDocument"

    /** Looks at the device and switches the chooser on or off. Returns true when it is on. */
    fun settle(context: Context): Boolean {
        return try {
            val manager = context.packageManager
            val ask = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            val handlers = manager.queryIntentActivities(ask, 0).mapNotNull { it.activityInfo?.packageName }
            val on = !Kinds.othersAnswer(handlers, context.packageName)
            val alias = ComponentName(context.packageName, ALIAS)
            val wanted = if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            if (manager.getComponentEnabledSetting(alias) != wanted) manager.setComponentEnabledSetting(alias, wanted, PackageManager.DONT_KILL_APP)
            on
        } catch (e: RuntimeException) {
            false
        }
    }
}
