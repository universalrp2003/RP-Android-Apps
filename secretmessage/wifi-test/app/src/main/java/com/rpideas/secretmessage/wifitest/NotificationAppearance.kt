package com.rpideas.secretmessage.wifitest

import com.rpideas.secretmessage.preview.BuildConfig

import android.content.Context

/** Names and icons for notifications; never include chat contents or a contact's identity. */
internal object NotificationAppearance {
    fun discreet(context: Context): Boolean = BuildConfig.CALCULATOR_MODE_AVAILABLE && CalculatorMode.enabled(context)
    fun title(context: Context): String = if (discreet(context)) "Calculator" else BuildConfig.APP_BRAND
    fun icon(context: Context): Int = if (discreet(context)) android.R.drawable.ic_menu_manage else android.R.drawable.stat_notify_chat

    /** Repost only existing notifications when switching mode; preserve user channel settings. */
    fun refresh(context: Context) {
        ChatConnectionService.refreshAppearance(context)
        RingNotifier.refreshAppearance(context)
    }
}
