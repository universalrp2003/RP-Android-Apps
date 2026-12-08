package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The user's own TURN credential, retained across restarts as the setting requires.
 *
 * The URL/username/password are encrypted with a non-exportable Android Keystore AES key before
 * they reach private SharedPreferences. They are never logged, placed in saved instance state,
 * included in diagnostics or sent to the peer. Turning TURN off retains the encrypted credential
 * so the same switch can turn it back on; this class exposes no clear operation.
 */
internal class DirectTurnCredentialStore(context: Context) {
    private val app = context.applicationContext
    private val preferences = app.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    data class Stored(val configuration: DirectTurnConfiguration?, val enabled: Boolean)

    fun load(): Stored {
        val enabled = preferences.getBoolean(KEY_ENABLED, false)
        val payload = preferences.getString(KEY_PAYLOAD, null) ?: return Stored(null, false)
        val configuration = runCatching { decode(decrypt(payload)) }.getOrNull()
        return Stored(configuration, enabled && configuration != null)
    }

    fun save(configuration: DirectTurnConfiguration, enabled: Boolean): Boolean = runCatching {
        val payload = encrypt(encode(configuration))
        preferences.edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putString(KEY_PAYLOAD, payload)
            .commit()
    }.getOrDefault(false)

    fun setEnabled(enabled: Boolean): Boolean =
        preferences.edit().putBoolean(KEY_ENABLED, enabled).commit()

    private fun encrypt(plain: ByteArray): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain)
        return Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(encrypted, Base64.NO_WRAP)
    }

    private fun decrypt(payload: String): ByteArray {
        val parts = payload.split(':', limit = 2)
        require(parts.size == 2)
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val encrypted = Base64.decode(parts[1], Base64.NO_WRAP)
        require(iv.size == IV_BYTES && encrypted.size in 1..MAX_PAYLOAD_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(encrypted).also { require(it.size <= MAX_PAYLOAD_BYTES) }
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encode(configuration: DirectTurnConfiguration): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeByte(FORMAT_VERSION)
            writeString(out, configuration.username)
            writeString(out, configuration.password)
            out.writeByte(configuration.urls.size)
            configuration.urls.forEach { writeString(out, it) }
        }
        return bytes.toByteArray().also { require(it.size <= MAX_PAYLOAD_BYTES) }
    }

    private fun decode(bytes: ByteArray): DirectTurnConfiguration? {
        val input = DataInputStream(ByteArrayInputStream(bytes))
        if (input.readUnsignedByte() != FORMAT_VERSION) return null
        val username = readString(input) ?: return null
        val password = readString(input) ?: return null
        val count = input.readUnsignedByte()
        if (count !in 1..8) return null
        val urls = mutableListOf<String>()
        repeat(count) {
            val url = readString(input) ?: return null
            urls += url
        }
        if (input.available() != 0) return null
        val parsed = DirectTurnConfiguration.parse(urls.joinToString("\n"), username, password)
        return (parsed as? DirectTurnParseResult.Valid)?.configuration
    }

    private fun writeString(out: DataOutputStream, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_STRING_BYTES)
        out.writeInt(bytes.size)
        out.write(bytes)
    }

    private fun readString(input: DataInputStream): String? = runCatching {
        val length = input.readInt()
        if (length !in 1..MAX_STRING_BYTES) return null
        val bytes = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(bytes, offset, length - offset)
            if (read < 0) throw java.io.EOFException()
            offset += read
        }
        String(bytes, Charsets.UTF_8)
    }.getOrNull()

    companion object {
        private const val PREFERENCES = "direct-turn-setting-v1"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_PAYLOAD = "encrypted-credential-v1"
        private const val ANDROID_KEY_STORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "com.rpideas.phonetophone.direct-turn.v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val FORMAT_VERSION = 1
        private const val MAX_STRING_BYTES = 8_192
        private const val MAX_PAYLOAD_BYTES = 16_384
    }
}
