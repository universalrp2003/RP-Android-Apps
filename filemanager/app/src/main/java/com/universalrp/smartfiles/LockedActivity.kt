package com.universalrp.smartfiles

import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** Each entry point starts locked. Never persist an authenticated session. */
abstract class LockedActivity : FragmentActivity() {
    protected var locked by mutableStateOf(true)
        private set
    private var enabled by mutableStateOf(false)
    private val methods = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
    private lateinit var prompt: BiometricPrompt
    private var prompting = false
    private var retry by mutableStateOf(false)
    private var leftAt: Long? = null
    private var requestedSetting: Boolean? = null

    /** While the biometric lock is on, keep this app's screens out of screenshots and Recent Apps previews. */
    private fun updateSecureFlag() {
        if (Hub.store.biometricLock) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enabled = Hub.store.biometricLock
        updateSecureFlag()
        locked = enabled
        prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                prompting = false
                if (!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) return
                requestedSetting?.let {
                    enabled = it
                    Hub.store.biometricLock = it
                    updateSecureFlag()
                }
                requestedSetting = null
                locked = false
                if (this@LockedActivity is MainActivity) this@LockedActivity.consumePin()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                prompting = false
                retry = locked
                requestedSetting = null
                Toast.makeText(this@LockedActivity, errString, Toast.LENGTH_SHORT).show()
            }
        })
    }

    override fun onStart() {
        super.onStart()
        enabled = Hub.store.biometricLock
        updateSecureFlag()
        val elapsed = leftAt?.let { android.os.SystemClock.elapsedRealtime() - it }
        locked = enabled && (elapsed == null || elapsed >= Hub.store.lockSeconds * 1000L)
        leftAt = null
    }

    override fun onPostResume() {
        super.onPostResume()
        if (locked && !prompting && !retry) authenticate()
    }

    override fun onStop() {
        retry = false
        if (enabled && !locked) {
            leftAt = android.os.SystemClock.elapsedRealtime()
            locked = true
        }
        super.onStop()
    }

    private fun authenticate(setting: Boolean? = null) {
        if (BiometricManager.from(this).canAuthenticate(methods) != BiometricManager.BIOMETRIC_SUCCESS) {
            retry = locked
            Toast.makeText(this, tr("முதலில் திரைப் பூட்டை அமைக்கவும்", "Set up a screen lock in Android Settings first"), Toast.LENGTH_LONG).show()
            return
        }
        prompting = true
        retry = false
        requestedSetting = setting
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
            .setTitle(tr("ஸ்மார்ட் கோப்பு மேலாளர்", "Smart File Manager"))
            .setAllowedAuthenticators(methods).build())
    }

    @Composable
    fun LockSetting() {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("கைரேகை அல்லது திரைப் பூட்டு", "Biometric or device lock"), Modifier.weight(1f))
            Switch(checked = enabled, onCheckedChange = { authenticate(it) })
        }
        if (enabled) {
            var seconds by remember { mutableIntStateOf(Hub.store.lockSeconds) }
            Text(tr("மீண்டும் பூட்டும் நேரம்", "Lock after leaving"))
            Wrap {
                for ((delay, label) in listOf(0 to tr("உடனே", "Immediately"), 30 to "30 s", 60 to "1 min", 300 to "5 min")) {
                    Pill(label, seconds == delay, "delay:$delay") {
                        Hub.store.lockSeconds = delay
                        seconds = delay
                    }
                }
            }
        }
    }

    @Composable
    protected fun Guard(content: @Composable () -> Unit) {
        if (!locked) content() else {
            Surface(Modifier.fillMaxSize()) {
                Box(contentAlignment = Alignment.Center) {
                    if (retry) Button({ authenticate() }) { Text(tr("மீண்டும் முயலவும்", "Try again")) }
                }
            }
        }
    }
}
