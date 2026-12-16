package com.universalrp.smartgallery

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import java.time.LocalTime

internal fun FragmentActivity.authenticate(cipher: javax.crypto.Cipher? = null, done: (Boolean) -> Unit) {
    val mode = if (cipher == null) BiometricManager.Authenticators.BIOMETRIC_WEAK else BiometricManager.Authenticators.BIOMETRIC_STRONG
    if (BiometricManager.from(this).canAuthenticate(mode) != BiometricManager.BIOMETRIC_SUCCESS) {
        Toast.makeText(this, "Set up a supported biometric in Android Settings", Toast.LENGTH_LONG).show()
        done(false)
        return
    }
    val prompt = BiometricPrompt(this, object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = done(true)
        override fun onAuthenticationError(code: Int, message: CharSequence) = done(false)
    })
    val info = BiometricPrompt.PromptInfo.Builder().setTitle("Smart Gallery").setAllowedAuthenticators(mode)
        .setNegativeButtonText(getString(android.R.string.cancel)).build()
    if (cipher == null) prompt.authenticate(info) else prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
}

abstract class ProtectedActivity : FragmentActivity() {
    private var locked by mutableStateOf(true)
    private var asking = false
    private var leftAt = 0L
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        locked = getSharedPreferences("gallery", 0).getBoolean("lock", false)
    }
    override fun onStop() {
        leftAt = android.os.SystemClock.elapsedRealtime()
        val prefs = getSharedPreferences("gallery",0)
        if (prefs.getBoolean("lock",false) && prefs.getInt("lockDelay",0)==0) locked = true
        super.onStop()
    }
    override fun onResume() {
        super.onResume()
        val prefs = getSharedPreferences("gallery",0)
        if (android.os.Build.VERSION.SDK_INT>=33) setRecentsScreenshotEnabled(!prefs.getBoolean("hideRecent",false))
        if (leftAt>0 && prefs.getBoolean("lock",false) && android.os.SystemClock.elapsedRealtime()-leftAt >= prefs.getInt("lockDelay",0)*1000L) locked=true
        leftAt=0
        if (locked) unlock()
    }
    private fun unlock() {
        if (asking) return
        asking = true
        authenticate { asking = false; locked = !it }
    }
    @Composable protected fun Guard(content: @Composable () -> Unit) {
        val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        if (locked) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Button({ unlock() }) { Text("Retry / மீண்டும்") }
        } else holder.SaveableStateProvider("gallery", content)
    }
}

class OpenPhoto : ProtectedActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val uri = intent.data
        if (intent.action != Intent.ACTION_VIEW || uri?.scheme != "content" || uri.authority == "$packageName.exports") {
            finish(); return
        }
        setContent { Guard {
            var failed by remember { mutableStateOf(false) }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (failed) Text("Cannot open photo", color = androidx.compose.ui.graphics.Color.White)
                else AsyncImage(uri, "Photo", Modifier.fillMaxSize(), onError = { failed = true })
            }
        } }
    }
}

@Composable internal fun MainActivity.DefaultViewer(close: () -> Unit) {
    AlertDialog(close, title = { Text(tr("Use Smart Gallery by default?", "இயல்புநிலை கேலரியாகப் பயன்படுத்தவா?")) },
        text = { Text(tr("Open a photo from Files, choose Smart Gallery and tap Always if offered. If another app opens automatically, clear its defaults in Android Settings first.",
            "கோப்புகளில் படத்தைத் திறந்து Smart Gallery → எப்போதும் என்பதைத் தேர்ந்தெடுக்கவும். தேவைப்பட்டால் பழைய செயலியின் இயல்புநிலையை நீக்கவும்.")) },
        confirmButton = { TextButton({
            close()
            runCatching { startActivity(Intent(android.provider.Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)) }
        }) { Text(tr("Manage apps", "செயலிகள்")) } },
        dismissButton = { TextButton(close) { Text(tr("Done", "முடிந்தது")) } })
}

@Composable internal fun MainActivity.Onboarding(permissions: Array<String>, restricted: Boolean, refresh: () -> Unit) {
    val prefs = remember { getSharedPreferences("gallery", 0) }
    var guide by remember { mutableStateOf(false) }
    val access = rememberLauncherForActivityResult(RequestMultiplePermissions()) { refresh(); guide = true }
    var welcome by remember { mutableStateOf(!prefs.getBoolean("asked",false)) }
    if (welcome) AlertDialog({}, title = { Text(tr("Welcome to Smart Gallery","ஸ்மார்ட் கேலரிக்கு வரவேற்கிறோம்")) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            PrivacyStatement()
            GuideLinks(welcome = true)
            Spacer(Modifier.height(12.dp))
            Text(tr("Next, choose which photos and videos to show. Find the full guide in Settings.","அடுத்து காட்ட வேண்டிய படங்கள் மற்றும் காணொளிகளைத் தேர்ந்தெடுக்கவும். அமைப்புகளில் வழிகாட்டி உள்ளது."))
        }
    }, confirmButton = { TextButton({
        prefs.edit().putBoolean("asked",true).apply(); welcome=false
        if(restricted) access.launch(permissions) else guide=true
    }) { Text(tr("Continue","தொடரவும்")) } })
    if (guide) DefaultViewer { guide = false }
}

@Composable internal fun scheduledDark(mode: Int): Boolean {
    val hour by produceState(LocalTime.now().hour) {
        while (true) { delay(30000); value = LocalTime.now().hour }
    }
    return when (mode) {
        0 -> hour !in 6..17
        1 -> androidx.compose.foundation.isSystemInDarkTheme()
        2 -> false
        else -> true
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun MainActivity.Preferences(mode: Int, choose: (Int) -> Unit) {
    val prefs = remember { getSharedPreferences("gallery", 0) }
    var lock by remember { mutableStateOf(prefs.getBoolean("lock", false)) }
    var guide by remember { mutableStateOf(false) }
    if (guide) DefaultViewer { guide = false }
    Text(tr("Colours", "நிறங்கள்"), style = MaterialTheme.typography.titleLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(tr("Day white, night dark", "பகல் வெள்ளை, இரவு கருப்பு"), tr("Follow the phone", "சாதனத்தைப் பின்பற்று"),
            tr("Always white", "எப்போதும் வெள்ளை"), tr("Always dark", "எப்போதும் கருப்பு")).forEachIndexed { index, label ->
            if (mode == index) Button({ choose(index) }) { Text(label) }
            else OutlinedButton({ choose(index) }) { Text(label) }
        }
    }
    if (mode == 0) Text(tr("Light from 6 am to 6 pm", "காலை 6 முதல் மாலை 6 வரை வெள்ளை"))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Biometric app lock", "உயிர்முறைப் பூட்டு"), Modifier.weight(1f))
        Switch(lock, { enabled -> authenticate { if (it) { lock = enabled; prefs.edit().putBoolean("lock", enabled).apply() } } })
    }
    var seconds by remember { mutableIntStateOf(prefs.getInt("interval", 4)) }
    var fade by remember { mutableStateOf(prefs.getBoolean("fade", true)) }
    Text(tr("Slideshow", "படத் தொடர்") + " · $seconds s")
    Slider(seconds.toFloat(), { seconds = it.toInt(); prefs.edit().putInt("interval", seconds).apply() }, valueRange = 2f..10f, steps = 7)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Fade between photos", "மெதுவாக மாற்று"), Modifier.weight(1f))
        Switch(fade, { fade = it; prefs.edit().putBoolean("fade", it).apply() })
    }
    TextButton({ guide = true }) { Text(tr("Default gallery", "இயல்புநிலை கேலரி")) }
}
