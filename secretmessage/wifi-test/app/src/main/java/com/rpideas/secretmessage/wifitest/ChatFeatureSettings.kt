package com.rpideas.secretmessage.wifitest

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Local choices, never peer-controlled. Persist across chats and app restarts. */
internal class ChatFeatureSettings(context: Context) {
    data class Choices(val files: Boolean = true, val calls: Boolean = true)
    private val prefs = context.applicationContext.getSharedPreferences("chat_features", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(Choices(prefs.getBoolean("files", true), prefs.getBoolean("calls", true)))
    val choices = mutable.asStateFlow()
    @Synchronized fun setFiles(value: Boolean) {
        mutable.value = mutable.value.copy(files = value)
        prefs.edit().putBoolean("files", value).apply()
    }
    @Synchronized fun setCalls(value: Boolean) {
        mutable.value = mutable.value.copy(calls = value)
        prefs.edit().putBoolean("calls", value).apply()
    }
}
