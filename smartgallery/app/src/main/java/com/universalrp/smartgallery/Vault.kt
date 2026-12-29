package com.universalrp.smartgallery

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.MediaStore
import android.view.WindowManager
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.File
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec

internal fun vaultCipher(entry: File?): Cipher {
    val alias = "gallery-vault-v1"
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    val key = store.getKey(alias, null) ?: run {
        check(entry == null)
        KeyGenerator.getInstance("AES", "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setUserAuthenticationRequired(true).setInvalidatedByBiometricEnrollment(false).build())
        }.generateKey()
    }
    return Cipher.getInstance("AES/GCM/NoPadding").apply {
        if (entry == null) init(Cipher.ENCRYPT_MODE, key)
        else init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, entry.inputStream().use { input ->
            ByteArray(12).also { java.io.DataInputStream(input).readFully(it) }
        }))
    }
}

internal val MainActivity.safe get() = File(noBackupFilesDir, "vault").apply { mkdirs() }


@Composable internal fun MainActivity.Vault(refresh: () -> Unit) {
    var revision by remember { mutableIntStateOf(0) }
    val files = remember(revision) { safe.listFiles().orEmpty().filter { it.extension in listOf("vault","original") }.sortedDescending() }
    val scope = rememberCoroutineScope()
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var active by remember { mutableStateOf<File?>(null) }
    var confirm by remember { mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { photo = null }
    fun error() = Toast.makeText(this, "Vault operation failed", Toast.LENGTH_LONG).show()
    var original by remember { mutableStateOf<OriginalSource?>(null) }
    val unlocked=original
    // While decrypted vault media is on screen, block screenshots and Recent Apps previews.
    val secureScreen = unlocked != null || photo != null
    DisposableEffect(secureScreen) {
        if (secureScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (secureScreen) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    if(unlocked!=null) { OriginalViewer(unlocked,checkNotNull(active)) { original=null;revision++;refresh() };return }
    val image = photo
    if (image == null) {
        Text(tr("Encrypted original files and legacy JPEG copies · strong biometric required. Uninstalling or resetting device security may destroy access. Originals stay in Media.",
            "மறையாக்கப்பட்ட அசல் கோப்புகள் மற்றும் பழைய JPEG நகல்கள் · வலுவான பயோமெட்ரிக் தேவை. செயலியை நீக்கினாலோ சாதனப் பாதுகாப்பை மீட்டமைத்தாலோ அணுகல் அழியலாம். அசல்கள் ஊடகத்தில் இருக்கும்."))
        LazyColumn {
            itemsIndexed(files) { i, file ->
                OutlinedButton({
                    val cipher = runCatching { vaultCipher(file) }.getOrNull()
                    if (cipher == null) error() else authenticate(cipher) { ok ->
                        if (ok) scope.launch {
                            if(file.extension=="original") {
                                val src=runCatching { OriginalSource(file,cipher) }.getOrNull()
                                if(src==null) error() else { active=file; original=src }; return@launch
                            }
                            val decoded = withContext(Dispatchers.IO) {
                                runCatching {
                                    val bytes = file.readBytes()
                                    val raw = cipher.doFinal(bytes, 12, bytes.size - 12)
                                    BitmapFactory.decodeByteArray(raw, 0, raw.size)
                                }.getOrNull()
                            }
                            if (decoded == null) error() else { active = file; photo = decoded }
                        }
                    }
                }, Modifier.fillMaxWidth()) { Text(tr("Private media", "தனிப்பட்ட கோப்பு") + " ${files.size - i}") }
            }
        }
    } else {
        androidx.activity.compose.BackHandler { photo = null }
        Column {
            Image(image.asImageBitmap(), null, Modifier.fillMaxWidth().weight(1f))
            Row {
                TextButton({ photo = null }) { Text(tr("Close", "மூடு")) }
                if (Build.VERSION.SDK_INT >= 29) TextButton({ scope.launch {
                    if (withContext(Dispatchers.IO) { runCatching { contentResolver.saveCopy(image) }.isSuccess }) {
                        refresh(); photo = null
                        Toast.makeText(this@Vault, "Public copy saved", Toast.LENGTH_SHORT).show()
                    } else error()
                } }) { Text(tr("Export copy", "நகல் சேமி")) }
                TextButton({ confirm = true }) { Text(tr("Delete", "நீக்கு")) }
            }
        }
        if (confirm) AlertDialog({ confirm = false }, title = { Text(tr("Permanently delete private copy?", "நகலை நிரந்தரமாக நீக்கவா?")) },
            confirmButton = { TextButton({
                if (active?.delete() == true) { photo = null; revision++ } else error()
                confirm = false
            }) { Text(tr("Delete", "நீக்கு")) } }, dismissButton = { TextButton({ confirm = false }) { Text(tr("Cancel", "ரத்து")) } })
    }
}
