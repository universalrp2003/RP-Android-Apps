package com.rpideas.secretmessage.wifitest

import com.rpideas.secretmessage.preview.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Explicit, process-local TURN test configuration. There is deliberately no SharedPreferences,
 * database, file, saved-instance-state or network credential broker: a new process starts with TURN
 * off, and the user must supply their own free Open Relay credential again.
 */
internal object DirectTurnSettings {
    @Volatile private var current: DirectTurnConfiguration? = null
    private val mutableActive = MutableStateFlow(false)
    val active: StateFlow<Boolean> = mutableActive.asStateFlow()

    fun configuration(): DirectTurnConfiguration? =
        if (BuildConfig.DIAGNOSTIC_TURN_AVAILABLE) current else null

    fun enable(configuration: DirectTurnConfiguration) {
        if (!BuildConfig.DIAGNOSTIC_TURN_AVAILABLE) return
        current = configuration
        mutableActive.value = true
    }

    fun disable() {
        current = null
        mutableActive.value = false
    }
}
