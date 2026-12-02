package com.rpideas.secretmessage.wifitest

import android.content.Context

/** Names and icons for notifications; never include chat contents or a contact's identity. */
internal object NotificationAppearance {
    fun discreet(context: Context): Boolean = CalculatorMode.enabled(context)
    fun title(context: Context): String = if (discreet(context)) "Calculator" else "Secret Message"
    fun icon(context: Context): Int = if (discreet(context)) android.R.drawable.ic_menu_manage else android.R.drawable.stat_notify_chat

    /** Repost only existing notifications when switching mode; preserve user channel settings. */
    fun refresh(context: Context) {
        ChatConnectionService.refreshAppearance(context)
        RingNotifier.refreshAppearance(context)
    }
}
