package com.rpideas.secretmessage.wifitest

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.util.Base64
import com.rpideas.secretmessage.preview.BuildConfig
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Local UI gate, not a data-encryption key or a defense against a compromised device. */
internal object CalculatorMode {
    private const val PREFS = "calculator_mode"
    private const val ITERATIONS = 210_000
    private const val SALT_BYTES = 16
    private const val HASH_BITS = 256
    private const val NORMAL = "com.rpideas.secretmessage.wifitest.SecretMessageLauncher"
    private const val CALCULATOR = "com.rpideas.secretmessage.wifitest.CalculatorLauncher"

    fun enabled(context: Context): Boolean = BuildConfig.CALCULATOR_MODE_AVAILABLE && prefs(context).getBoolean("enabled", false)
    fun validPin(pin: String): Boolean = pin.length in 6..16 && pin.all { it in '0'..'9' }

    /** Called off the main thread, only after confirming the PIN twice. */
    fun enable(context: Context, pin: String): Boolean {
        if (!BuildConfig.CALCULATOR_MODE_AVAILABLE) return false
        require(validPin(pin))
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val hash = derive(pin, salt)
        // Persist the verifier before enabling the lock; a failed write must never lock the user out.
        return prefs(context).edit().putString("salt", encode(salt)).putString("hash", encode(hash))
            .putBoolean("enabled", true).commit()
    }

    fun disable(context: Context): Boolean = prefs(context).edit().clear().commit()

    /** Invalid or corrupt stored data fails closed, not as an empty/no-PIN lock. */
    fun verify(context: Context, pin: String): Boolean {
        if (!validPin(pin)) return false
        return try {
            val preferences = prefs(context)
            val salt = Base64.decode(preferences.getString("salt", null) ?: return false, Base64.NO_WRAP)
            val expected = Base64.decode(preferences.getString("hash", null) ?: return false, Base64.NO_WRAP)
            if (salt.size != SALT_BYTES || expected.size != HASH_BITS / 8) return false
            MessageDigest.isEqual(expected, derive(pin, salt))
        } catch (_: IllegalArgumentException) { false }
    }

    /** Enable the destination first, so a launcher always remains available if a change fails. */
    fun syncLauncher(context: Context) {
        if (!BuildConfig.CALCULATOR_MODE_AVAILABLE) return
        val manager = context.packageManager
        val enabled = enabled(context)
        val chosen = ComponentName(context.packageName, if (enabled) CALCULATOR else NORMAL)
        val other = ComponentName(context.packageName, if (enabled) NORMAL else CALCULATOR)
        manager.setComponentEnabledSetting(chosen, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        manager.setComponentEnabledSetting(other, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, HASH_BITS)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }
}
