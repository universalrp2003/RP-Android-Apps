package com.rpideas.secretmessage.wifitest

import android.content.Context
import com.rpideas.secretmessage.preview.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persistent, explicit TURN configuration for Phone to Phone.
 *
 * The first setup is opt-in, so TURN starts off on a new install. After that the on/off choice and
 * the user's own credential survive process restarts. Turning TURN off retains the encrypted
 * credential for the switch to turn it back on; Freeze stops calls but does not erase the setting.
 */
internal object DirectTurnSettings {
    private val lock = Any()
    private var current: DirectTurnConfiguration? = null
    private var enabled = false
    private var initialized = false
    private val mutableActive = MutableStateFlow(false)
    private val mutableHasCredential = MutableStateFlow(false)
    val active: StateFlow<Boolean> = mutableActive.asStateFlow()
    val hasCredential: StateFlow<Boolean> = mutableHasCredential.asStateFlow()

    /** Called once from the Phone to Phone Application, before a service or Activity can place a call. */
    fun initialize(context: Context) {
        synchronized(lock) {
            if (initialized) return
            initialized = true
            if (!BuildConfig.DIAGNOSTIC_TURN_AVAILABLE) return
            currentContext = context.applicationContext
            val stored = runCatching { DirectTurnCredentialStore(context).load() }.getOrNull()
            current = stored?.configuration
            enabled = stored?.enabled == true && current != null
            publish()
        }
    }

    fun configuration(): DirectTurnConfiguration? = synchronized(lock) {
        if (BuildConfig.DIAGNOSTIC_TURN_AVAILABLE && enabled) current else null
    }

    /** The decrypted in-memory credential, for the Settings switch and endpoint diagnostics only. */
    fun savedConfiguration(): DirectTurnConfiguration? = synchronized(lock) {
        if (BuildConfig.DIAGNOSTIC_TURN_AVAILABLE) current else null
    }

    /** Returns false when the private, encrypted preference could not be written. */
    fun enable(configuration: DirectTurnConfiguration): Boolean = synchronized(lock) {
        if (!BuildConfig.DIAGNOSTIC_TURN_AVAILABLE) return@synchronized false
        val app = currentContext ?: return@synchronized false
        if (!DirectTurnCredentialStore(app).save(configuration, true)) return@synchronized false
        current = configuration
        enabled = true
        publish()
        true
    }

    /** Re-enables the already saved credential without asking the user to paste it again. */
    fun enableSaved(): Boolean = synchronized(lock) {
        val configuration = current ?: return@synchronized false
        enable(configuration)
    }

    /** Turns TURN off without clearing the saved credential. Existing calls keep their snapshot. */
    fun disable(): Boolean = synchronized(lock) {
        val app = currentContext ?: return@synchronized false
        val configuration = current
        val saved = if (configuration != null) DirectTurnCredentialStore(app).save(configuration, false)
            else DirectTurnCredentialStore(app).setEnabled(false)
        if (!saved) return@synchronized false
        enabled = false
        publish()
        true
    }

    // The store is needed only while writing. Keeping the application context does not retain an
    // Activity, and the credential itself remains in the Keystore-encrypted preference payload.
    private var currentContext: Context? = null

    private fun publish() {
        mutableActive.value = BuildConfig.DIAGNOSTIC_TURN_AVAILABLE && enabled && current != null
        mutableHasCredential.value = BuildConfig.DIAGNOSTIC_TURN_AVAILABLE && current != null
    }
}

/** Pure state used by JVM tests to prove the switch survives a simulated process restart. */
internal class DirectTurnSettingsState {
    private var saved: DirectTurnConfiguration? = null
    private var enabled = false

    fun restore(configuration: DirectTurnConfiguration?, wasEnabled: Boolean) {
        saved = configuration
        enabled = wasEnabled && configuration != null
    }

    fun enable(configuration: DirectTurnConfiguration) {
        saved = configuration
        enabled = true
    }

    fun disable() {
        enabled = false
    }

    fun configuration(): DirectTurnConfiguration? = saved.takeIf { enabled }
    fun savedConfiguration(): DirectTurnConfiguration? = saved
    fun active(): Boolean = enabled && saved != null
}
