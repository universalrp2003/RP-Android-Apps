package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rpideas.secretmessage.preview.BuildConfig
import com.rpideas.secretmessage.preview.ui.Accent
import com.rpideas.secretmessage.preview.ui.Ink
import com.rpideas.secretmessage.preview.ui.Muted
import com.rpideas.secretmessage.preview.ui.Panel
import com.rpideas.secretmessage.wifitest.updates.AppUpdates

private val Danger = Color(0xFFFF8A80)

/** What the app's own settings sections show. */
internal data class AppSettingsInfo(
    val versionLabel: String,
    val identitySummary: String,
    val engineInfo: String,
    val readyEnabled: Boolean,
    val doorbell: Doorbell.Link,
    val hasDoorbellContacts: Boolean,
    val idle: Boolean,
    val message: String?,
    /** Changes when the app returns to the screen, so the battery status is read again. */
    val resumeCount: Int = 0,
)

/**
 * The app's sections below the product settings (owner requests for 1.1.0): language, ready for
 * chats, this phone (report, reset, forget), the guide, and About with the official website update link and
 * the other RP Ideas apps, as in Oor Arivippu.
 */
@Composable
internal fun AppSettingsSections(info: AppSettingsInfo, actions: ConnectActions, onOpenGuide: () -> Unit,
                                 calculatorEnabled: Boolean, onCalculatorEnabled: (Boolean) -> Unit,
                                 screenshotsAllowed: Boolean, onScreenshotsAllowed: (Boolean) -> Unit) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf<String?>(null) }

    if (info.message != null) {
        Text(tr(info.message), color = Accent, fontSize = 13.sp, lineHeight = 18.sp)
    }

    if (BuildConfig.CALCULATOR_MODE_AVAILABLE) CalculatorSettings(calculatorEnabled, onCalculatorEnabled)
    if (BuildConfig.DIAGNOSTIC_TURN_AVAILABLE) DirectTurnSettingsPanel()

    // The two switches the owner asked for, at the top because between them they decide whether
    // anything else on this screen can happen at all.
    var frozen by remember { mutableStateOf(AppSwitches.frozen(context)) }
    var restartOn by remember { mutableStateOf(AppSwitches.stopOnRestart(context)) }
    FreezeSection(frozen) { on ->
        frozen = on
        AppSwitches.setFrozen(context, on)
        if (on) {
            // Freezing must also let go of anything already running, otherwise "dead until I turn
            // it off" would be true of new messages but not of the one in progress.
            Freeze.apply(context)
            // Leaving the screen comes last, so the switch the person just touched is already
            // saved before the app steps aside.
            Freeze.activityOf(context)?.let { Freeze.leaveScreen(it) }
        } else {
            Freeze.lift(context)
        }
    }
    // The restart switch reads the same frozen value, so turning Freeze on disables it at once
    // instead of only after the settings screen is opened again.
    StartOnRestartSection(frozen, restartOn) { on ->
        restartOn = on
        AppSwitches.setStopOnRestart(context, on)
        // Apply it now: the away timer is already scheduled or already cancelled, and a switch that
        // only takes effect on the next chat looks broken.
        runCatching { WifiChat.existing()?.reapplyAwayPolicy() }
    }

    AppSection(tr("Language")) {
        LanguageToggle()
        AppNote(tr("The built-in keyboard supports Tamil and English. The drawing pad works in any language."))
    }

    AppSection(tr("Screenshots")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(tr("Allow screenshots and screen recording"), color = Ink, fontSize = 14.sp)
                Text(tr(if (screenshotsAllowed) "On while the app is unlocked" else "Off: screen capture is blocked"), color = Muted, fontSize = 11.sp)
            }
            Switch(modifier = Modifier.semantics { contentDescription = "Allow screenshots" },
                checked = screenshotsAllowed,
                onCheckedChange = { enabled -> if (enabled) confirm = "screenshots" else onScreenshotsAllowed(false) })
        }
        if (BuildConfig.APP_BRAND == "Phone to Phone") {
            AppNote(tr("Screen capture is allowed by default while this app is unlocked. You can turn it off here."))
        }
        AppNote(tr("Screenshots can expose private messages and stay in your gallery. Locks and background remain protected where Android supports it."))
    }

    AppSection(tr("Chat request notifications")) {
        AppNote(tr("Android keeps the sound you chose for existing notifications. Change it in Android settings; new installs use Stealth Double-Tap by default."))
        OutlinedButton(onClick = { RingNotifier.openSettings(context) }, modifier = Modifier.fillMaxWidth()) {
            Text(tr("Open chat request notification settings"))
        }
    }

    AppSection(tr("Ready for chats")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(tr("Remembered phones can call this phone"), color = Ink, fontSize = 14.sp)
                Text(readyStatus(info), color = Muted, fontSize = 11.sp, lineHeight = 15.sp)
            }
            Switch(modifier = Modifier.semantics { contentDescription = "Ready for chats" },
                checked = info.readyEnabled, onCheckedChange = actions::setReady)
        }
        AppNote(tr("Turn off to stop background readiness and its notification when no chat is open. You may miss chat requests."))
        val unrestricted = batteryUnrestricted(context)
        AppNote(
            if (unrestricted) {
                tr("Battery: not restricted. Android lets Secret Message stay ready.")
            } else {
                tr("Battery optimization is on, so Android may delay or miss chat requests. Allow Secret Message to run in the background.")
            },
        )
        if (!unrestricted) {
            OutlinedButton(onClick = actions::openBatterySettings, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Allow background use"))
            }
        }
        // The owner circled this paragraph: one screen of explanation about notifications and
        // Xiaomi autostart is not what a person opens Settings to read. The short line stays; the
        // detail is one tap away, in the same drop-down pattern used on the chat screen.
        var readyDetailsShown by remember { mutableStateOf(false) }
        Row(
            Modifier.fillMaxWidth().clickable { readyDetailsShown = !readyDetailsShown },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(tr("Why a notification appears, and the Xiaomi step"), color = Muted, fontSize = 12.sp,
                modifier = Modifier.weight(1f))
            Icon(
                if (readyDetailsShown) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (readyDetailsShown) tr("Hide") else tr("Show"),
                tint = Muted,
            )
        }
        if (readyDetailsShown) {
            AppNote(tr("While ready, Android shows a background notification, and calculator mode makes it generic."))
            AppNote(tr("On Xiaomi, Redmi and POCO phones, also turn on Autostart for Calculator. The guide has the steps."))
        }
    }

    AppSection(tr("This phone")) {
        AppNote(tr("Identity: {0}.", info.identitySummary))
        Text(tr("Engine: {0}", info.engineInfo), color = Muted, fontSize = 11.sp, lineHeight = 15.sp)
        TextButton(onClick = actions::copyReport) { Text(tr("Copy connection report")) }
        if (info.idle) {
            TextButton(onClick = { confirm = "reset" }) { Text(tr("Reset this phone's key")) }
            TextButton(onClick = { confirm = "forget" }) { Text(tr("Forget remembered phones"), color = Danger) }
        } else {
            AppNote(tr("Reset and Forget are available when no chat is open."))
        }
    }

    AppSection(tr("Guide")) {
        AppNote(tr("How to start a chat, call a remembered phone, and keep Secret Message ready."))
        OutlinedButton(onClick = onOpenGuide, modifier = Modifier.fillMaxWidth()) { Text(tr("Open the guide")) }
    }

    AboutSection(info.versionLabel, context)

    when (confirm) {
        "screenshots" -> ConfirmDialog(
            title = tr("Allow screen capture?"),
            body = tr("Screenshots and screen recordings can save private messages and be seen by other apps. Turn this on only if you accept that risk."),
            confirmLabel = tr("Allow screenshots"),
            onConfirm = { confirm = null; onScreenshotsAllowed(true) },
            onDismiss = { confirm = null },
        )
        "reset" -> ConfirmDialog(
            title = tr("Reset this phone's key?"),
            body = tr(
                "This phone gets a new key and a new doorbell. Remembered phones will show a key-change warning " +
                    "and need the safety-code comparison in the next chat.",
            ),
            confirmLabel = tr("Reset key"),
            onConfirm = {
                confirm = null
                actions.resetKey()
            },
            onDismiss = { confirm = null },
        )
        "forget" -> ConfirmDialog(
            title = tr("Forget all remembered phones?"),
            body = tr(
                "Their names, doorbells and keys are removed from this phone. The next chat with each phone needs " +
                    "an invite and the safety-code comparison.",
            ),
            confirmLabel = tr("Forget"),
            onConfirm = {
                confirm = null
                actions.forgetPhones()
            },
            onDismiss = { confirm = null },
        )
    }
}

/**
 * Freeze: one switch that stops the app doing anything at all until it is turned off.
 *
 * The owner asked for exactly this: "if user turn on freeze it must turn off all function, it need
 * to dead until turn off". So the switch is the promise. Turning it on cancels any quiet work this
 * phone was doing (no ring, no record, no call, no notification) and leaving it on means sends and
 * calls are refused rather than silently failing.
 */
@Composable
private fun FreezeSection(frozen: Boolean, onFrozenChange: (Boolean) -> Unit) {
    AppSection(tr("Freeze")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(tr("Freeze this app"), color = Ink, fontSize = 14.sp)
                Text(
                    tr(if (frozen) "Frozen: nothing is sent, received or notified" else "Off: the app works normally"),
                    color = if (frozen) Accent else Muted, fontSize = 11.sp, lineHeight = 15.sp,
                )
            }
            Switch(
                modifier = Modifier.semantics { contentDescription = "Freeze this app" },
                checked = frozen,
                onCheckedChange = onFrozenChange,
            )
        }
        AppNote(
            tr(
                "While frozen the app sends nothing, receives nothing, shows no notification, and touches no " +
                    "microphone or camera. Chat history already on this phone is kept and comes back when you " +
                    "turn Freeze off.",
            ),
        )
    }
}

/**
 * Start on restart: bring the app back on its own, and optionally end a chat whose other phone has
 * stopped answering.
 *
 * The second half is the answer to "if chat not ended and one phone presses Home, it goes silent
 * with no call or message notified". Only available while Freeze is off — the owner asked for that
 * order — because a frozen app that brings itself back would break the freeze promise.
 */
@Composable
private fun StartOnRestartSection(frozen: Boolean, restart: Boolean, onRestartChange: (Boolean) -> Unit) {
    val available = AppSwitches.stopOnRestartAvailable(frozen)
    AppSection(tr("Start on restart")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(tr("Start on restart"), color = Ink, fontSize = 14.sp)
                Text(
                    tr(
                        when {
                            !available -> "Turn Freeze off to use this"
                            restart -> "On: comes back by itself, and ends a chat that has gone silent"
                            else -> "Off"
                        },
                    ),
                    color = if (available && restart) Accent else Muted, fontSize = 11.sp, lineHeight = 15.sp,
                )
            }
            Switch(
                modifier = Modifier.semantics { contentDescription = "Start on restart" },
                checked = available && restart,
                enabled = available,
                onCheckedChange = onRestartChange,
            )
        }
        AppNote(
            tr(
                "When on, this phone comes back after a restart and after Android closes it, instead of waiting to " +
                    "be opened. It also ends a chat whose other phone has not answered for three minutes, so a new " +
                    "chat can start. Turn it off to keep a chat open as long as you like.",
            ),
        )
    }
}

@Composable
private fun AboutSection(versionLabel: String, context: Context) {
    AppSection(tr("About")) {
        Text(tr("Version: {0}", versionLabel), color = Ink, fontSize = 13.sp)
        HorizontalDivider(color = Muted.copy(alpha = 0.3f))
        Text(tr("Contributors"), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        AppNote(tr("Project development: Ramesh prathap .R · universalrp2003@gmail.com"))
        AppNote(tr("AI software assistance: Arena.ai Agent Mode"))
        // No Calculator line at all here unless this build actually has Calculator mode. The
        // previous version printed "Calculator mode belongs to Secret Message only…" in Phone to
        // Phone, which told the owner about a feature that is not in the app he was holding. A
        // note that only says what an app does not have is not information; it reads as a bug.
        if (BuildConfig.CALCULATOR_MODE_AVAILABLE) {
            AppNote(tr("Optional Calculator mode is available in Secret Message Settings."))
        }
        HorizontalDivider(color = Muted.copy(alpha = 0.3f))
        LinkButton(tr("All RP Ideas apps, guides and source code"), "https://universalrp2003.github.io/RP-Android-Apps/#regular-apps-title", context)
        LinkButton(tr("Official website — RP-Android-Apps"), "https://universalrp2003.github.io/RP-Android-Apps/", context)
        LinkButton(tr("Official downloads — RP-Android-Apps"), "https://github.com/universalrp2003/RP-Android-Apps", context)
        if (BuildConfig.APP_BRAND == "Secret Message") {
            LinkButton(tr("Source code — InternetRadio"), "https://github.com/universalrp2003/InternetRadio", context)
        }
        if (BuildConfig.APP_BRAND == "Phone to Phone") {
            LinkButton(tr("Phone to Phone app module source"), "https://github.com/universalrp2003/RP-Android-Apps/tree/main/secretmessage/phone-to-phone", context)
            LinkButton(tr("Shared chat, voice and attachment source"), "https://github.com/universalrp2003/RP-Android-Apps/tree/main/secretmessage/wifi-test", context)
            LinkButton(tr("Phone to Phone website and guide"), "https://universalrp2003.github.io/RP-Android-Apps/phone-to-phone-guide.html", context)
        }
        HorizontalDivider(color = Muted.copy(alpha = 0.3f))
        Text(tr("All RP Ideas apps"), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        AppNote(tr("Each official app listing has its current guide, downloads and app-specific source link."))
        OTHER_APPS.forEach { (label, url) -> LinkButton(label, url, context) }
        HorizontalDivider(color = Muted.copy(alpha = 0.3f))
        if (BuildConfig.APP_BRAND == "Secret Message") {
            com.universalrp.updates.BrowserReleaseUpdates("Secret-Message", tamil = Tr.tamil)
        }
    }
}

/** The current 27-app website index; each card links its own guide and source where available. */
private val OTHER_APPS = listOf(
    "Live Guard · கைபேசி காவலன்" to "https://universalrp2003.github.io/RP-Android-Apps/#app-live-guard",
    "Site Ledger · சைட் கணக்கு" to "https://universalrp2003.github.io/RP-Android-Apps/#app-site-ledger",
    "Tamilan Keyboard · தமிழன் விசைப்பலகை" to "https://universalrp2003.github.io/RP-Android-Apps/#app-tamilan-keyboard",
    "Android TV Guard · டிவி காவலன்" to "https://universalrp2003.github.io/RP-Android-Apps/#app-tv-guard",
    "Ramesh Radio · தமிழன் வானொலி" to "https://universalrp2003.github.io/RP-Android-Apps/#app-ramesh-radio",
    "System App Disabler · சிஸ்டம் செயலி முடக்கி" to "https://universalrp2003.github.io/RP-Android-Apps/#app-system-app-disabler",
    "Kurippu Note · குறிப்பு" to "https://universalrp2003.github.io/RP-Android-Apps/#app-kurippu",
    "Weekly Money · வார வசூல்" to "https://universalrp2003.github.io/RP-Android-Apps/#app-weekly-money",
    "SMS Guard · குறுஞ்செய்தி காவலன்" to "https://universalrp2003.github.io/RP-Android-Apps/#app-sms-guard",
    "Vasanthi AI · என்னைச் சுற்றி" to "https://universalrp2003.github.io/RP-Android-Apps/#app-vasanthi-ai",
    "Animal Sounds · விலங்கு ஒலிகள்" to "https://universalrp2003.github.io/RP-Android-Apps/#app-animal-sounds",
    "Elderly Launcher · முதியவர் திரை" to "https://universalrp2003.github.io/RP-Android-Apps/#app-elderly-launcher",
    "Oor Arivippu · ஊர் அறிவிப்பு" to "https://universalrp2003.github.io/RP-Android-Apps/#app-oor-arivippu",
    "Voice Notes · குரல் குறிப்புகள்" to "https://universalrp2003.github.io/RP-Android-Apps/#app-voice-notes",
    "Daily Vault · தினக்கணக்கு" to "https://universalrp2003.github.io/RP-Android-Apps/#app-daily-vault",
    "RP Vocal Remover Studio · இசை மட்டும் வேண்டும்" to "https://universalrp2003.github.io/RP-Android-Apps/#app-rp-vocal-remover-studio",
    "PulseEQ · ஒலி சமநிலையாக்கி" to "https://universalrp2003.github.io/RP-Android-Apps/#app-pulseeq",
    "Secret Message · இரகசிய செய்தி" to "https://universalrp2003.github.io/RP-Android-Apps/#app-secret-message",
    "Tamilan Store · தமிழன்" to "https://universalrp2003.github.io/RP-Android-Apps/#app-tamilan-store",
    "RP Astrology · ஆர்.பி. ஜோதிடம்" to "https://universalrp2003.github.io/RP-Android-Apps/#app-rpastrology",
    "Daily Collection · தின வசூல்" to "https://universalrp2003.github.io/RP-Android-Apps/#app-daily-collection",
    "Phone to Phone · தொலைபேசி முதல் தொலைபேசி வரை" to "https://universalrp2003.github.io/RP-Android-Apps/#app-phone-to-phone",
    "Smart Gallery · ஸ்மார்ட் கேலரி" to "https://universalrp2003.github.io/RP-Android-Apps/#app-smart-gallery",
    "Smart File Manager · ஸ்மார்ட் கோப்பு மேலாளர்" to "https://universalrp2003.github.io/RP-Android-Apps/#app-smart-file-manager",
    "RP Smart Announcer · அறிவிப்பான்" to "https://universalrp2003.github.io/RP-Android-Apps/#app-announcer",
    "RP Voice Engine · குரல்" to "https://universalrp2003.github.io/RP-Android-Apps/#app-voiceengine",
    "RP Speech Recognition Engine · குரல் தட்டச்சு" to "https://universalrp2003.github.io/RP-Android-Apps/#app-speechengine",
)

@Composable
private fun LinkButton(label: String, url: String, context: Context) {
    TextButton(
        onClick = {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(label) }
}

@Composable
private fun ConfirmDialog(title: String, body: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel, color = Danger) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

@Composable
internal fun AppSection(title: String, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(14.dp), color = Panel, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
internal fun AppNote(text: String) {
    Text(text, color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
}

private fun readyStatus(info: AppSettingsInfo): String = when {
    !info.readyEnabled -> tr("Off: remembered phones see this phone as not reachable.")
    !info.hasDoorbellContacts -> tr("Starts after your first chat with a phone that has Secret Message 1.1.0 or newer.")
    info.doorbell == Doorbell.Link.ONLINE -> tr("Ready: connected to the relay.")
    info.doorbell == Doorbell.Link.CONNECTING -> tr("Connecting to the relay…")
    info.doorbell == Doorbell.Link.RETRYING -> tr("No connection right now; trying again.")
    else -> tr("Starting…")
}

private fun batteryUnrestricted(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
