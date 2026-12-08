package com.universalrp.appdisabler.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign

/** A string pair: English + Tamil. Both are always shown so the app suits every user. */
data class Bi(val en: String, val ta: String)

/** True when the device language is Tamil — Tamil is then shown first. */
@Composable
fun tamilFirst(): Boolean = LocalConfiguration.current.locales[0].language == "ta"

/** Single-line variant (toasts, buttons, one-line labels). */
@Composable
fun bi(b: Bi): String = if (tamilFirst()) b.ta else b.en

/** Language-neutral variant for use outside composables. */
fun biStatic(b: Bi, tamil: Boolean): String = if (tamil) b.ta else b.en

/**
 * Shows the same sentence in BOTH languages: device language first,
 * the other language underneath in a smaller secondary style.
 */
@Composable
fun BiText(
    b: Bi,
    style: TextStyle = MaterialTheme.typography.bodySmall,
    bold: Boolean = false,
    secondary: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
) {
    val taFirst = tamilFirst()
    val first = if (taFirst) b.ta else b.en
    val second = if (taFirst) b.en else b.ta
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(androidx.compose.ui.unit.Dp(1f))) {
        Text(
            first,
            style = style,
            fontWeight = if (bold) FontWeight.Bold else null,
            textAlign = textAlign,
            maxLines = maxLines
        )
        if (secondary && second.isNotBlank() && second != first) {
            Text(
                second,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = textAlign,
                maxLines = maxLines
            )
        }
    }
}

/** All bilingual copy used by the UI. */
object T {
    val appName = Bi("System App Disabler", "சிஸ்டம் செயலி முடக்கி")
    val appTagline = Bi("Disable only — nothing is uninstalled", "முடக்கல் மட்டும் — எதுவும் நீக்கப்படாது")
    val navSetup = Bi("Setup", "அமைப்பு")
    val navApps = Bi("Apps", "ஆப்கள்")

    // ---------- setup window ----------
    val setupTitle = Bi("Shizuku — one-time setup", "Shizuku — ஒரே முறை அமைப்பு")
    val setupDesc = Bi(
        "This app disables (never uninstalls) pre-installed apps. Android allows that only through the shell, and Shizuku provides the shell. No root, no PC.",
        "இந்த ஆப் முன்பே நிறுவப்பட்ட ஆப்களை நீக்காமல் முடக்குகிறது. Android அதை shell மூலம் மட்டுமே அனுமதிக்கும்; அந்த shell-ஐ Shizuku வழங்குகிறது. ரூட் இல்லை, கணினி இல்லை."
    )
    val statusReady = Bi("Shizuku running — ready", "Shizuku இயங்குகிறது — தயார்")
    val statusPermission = Bi("Shizuku running — permission needed", "Shizuku இயங்குகிறது — அனுமதி தேவை")
    val statusMissing = Bi("Shizuku not running", "Shizuku இயங்கவில்லை")
    val bodyReady = Bi(
        "Review each app before changing it. Enable requests recovery, but recovery can fail.",
        "மாற்றும்முன் ஒவ்வொரு செயலியையும் கவனமாகச் சரிபார்க்கவும். இயக்கு என்பதைத் தேர்ந்தெடுத்தாலும் மீட்பு தோல்வியடையலாம்."
    )
    val bodyPermission = Bi(
        "Tap “Allow Shizuku permission”, then Allow in the Shizuku dialog. Without it every action fails.",
        "“Shizuku அனுமதி வழங்கு” என்பதைத் தட்டி, Shizuku சாளரத்தில் Allow செய்யுங்கள். இல்லையெனில் அனைத்தும் தோல்வியாகும்."
    )
    val bodyMissing = Bi(
        "Install Shizuku, start it once, then return here. Nothing is deleted.",
        "Shizuku-ஐ நிறுவி ஒருமுறை இயக்கி, பிறகு இங்கே திரும்புங்கள். எதுவும் நீக்கப்படுவதில்லை."
    )
    val btnOpenShizuku = Bi("Open Shizuku", "Shizuku-ஐத் திற")
    val btnInstallShizuku = Bi("Install Shizuku", "Shizuku-ஐ நிறுவு")
    val btnAllowPermission = Bi("Allow Shizuku permission", "Shizuku அனுமதி வழங்கு")
    val btnGoApps = Bi("Go to Apps", "Apps-க்குச் செல்")
    val btnFullGuide = Bi("Step-by-step guide", "படிப்படியான வழிகாட்டி")
    val btnTestShell = Bi("Check Shizuku shell", "Shizuku shell சரிபார்")
    val testing = Bi("Checking…", "சரிபார்க்கிறது…")
    val quickCheck = Bi("Quick check", "விரைவு சரிபார்ப்பு")
    val q1 = Bi(
        "1. Settings → About phone → tap Build number 7× → Developer options → Wireless debugging ON",
        "1. Settings → About phone → Build number-ஐ 7 முறை தட்டுங்கள் → Developer options → Wireless debugging ON"
    )
    val q2 = Bi(
        "2. Shizuku → Pairing → enter the code shown (Android 11+, no PC)",
        "2. Shizuku → Pairing → காட்டப்படும் கோடை உள்ளிடுங்கள் (Android 11+, கணினி தேவையில்லை)"
    )
    val q3 = Bi(
        "3. Shizuku → Start → return here; this card turns green",
        "3. Shizuku → Start → இங்கே திரும்புங்கள்; இந்த அட்டை பச்சையாகும்"
    )
    val safeTitle = Bi("Safety and recovery", "பாதுகாப்பும் மீட்பும்")
    val safe1 = Bi(
        "• This app does not uninstall packages. Suspension is weaker than disabling and apps may still run.",
        "• இந்த ஆப் பேக்கேஜ்களை நீக்காது. இடைநிறுத்தம் முடக்கத்தை விட பலவீனமானது; ஆப்கள் தொடர்ந்து இயங்கலாம்."
    )
    val safe2 = Bi(
        "• Enable attempts to restore a package. If the phone cannot boot, this app cannot restore it.",
        "• Enable பேக்கேஜை மீட்டெடுக்க முயற்சிக்கும். போன் பூட் ஆகாவிட்டால் இந்த ஆப்பால் மீட்க முடியாது."
    )
    val safe3 = Bi(
        "• Disabling system packages can break features or prevent boot. OTA updates and banking are not guaranteed safe.",
        "• சிஸ்டம் பேக்கேஜ்களை முடக்குவது அம்சங்களைப் பாதிக்கலாம் அல்லது பூட்டைத் தடுக்கலாம். OTA மற்றும் வங்கி பாதுகாப்புக்கு உறுதி இல்லை."
    )
    val safetyChecklist = Bi(
        "• Any app may be needed. Keep camera and gallery apps unless you understand their role. Change one app at a time; then check your camera, photos, calls and other functions you rely on.",
        "• எந்தச் செயலியும் தேவைப்படலாம். கேமரா மற்றும் படத்தொகுப்பு செயலிகளின் பயன் தெரியாவிட்டால் அவற்றை வைத்திருங்கள். ஒரு செயலியை மட்டும் மாற்றி, கேமரா, படங்கள், அழைப்புகள் மற்றும் உங்களுக்குத் தேவையான அம்சங்களைச் சரிபார்க்கவும்."
    )
    val recoveryChecklist = Bi(
        "• Back up important data separately; this app does not back up app data. If something breaks, start Shizuku if needed, find the changed app and try Enable. Recovery can fail; if the phone cannot start, this app cannot help.",
        "• முக்கியத் தரவைத் தனியாகக் காப்புப் பிரதி எடுக்கவும்; இந்த ஆப் செயலித் தரவைக் காப்புப் பிரதி எடுக்காது. ஏதேனும் பாதிக்கப்பட்டால், தேவைப்பட்டால் Shizuku-வை இயக்கி, மாற்றிய செயலியைக் கண்டுபிடித்து Enable முயற்சிக்கவும். மீட்பு தோல்வியடையலாம்; போன் தொடங்காவிட்டால் இந்த ஆப்பால் உதவ முடியாது."
    )
    val helpTitle = Bi("Not sure about an app?", "ஆப் பற்றி சந்தேகமா?")
    val help1 = Bi(
        "Tap an app → Get more info → Google or AI explains what it does and whether it is safe.",
        "ஆப்பைத் தட்டுங்கள் → Get more info → Google அல்லது AI அது என்ன செய்கிறது, பாதுகாப்பானதா என்பதை விளக்கும்."
    )

    // ---------- apps window ----------
    val searchHint = Bi("Search app or package", "ஆப் அல்லது பேக்கேஜ் தேடு")
    val fAll = Bi("All", "அனைத்தும்")
    val fSystem = Bi("System", "சிஸ்டம்")
    val fOff = Bi("Needs restore", "மீட்டமைக்க வேண்டியவை")
    val fSafe = Bi("Safe", "பாதுகாப்பானவை")
    val fCaution = Bi("Caution", "கவனம்")
    val fNever = Bi("Never", "ஒருபோதும் இல்லை")
    val statsApps = Bi("%1\$d apps", "%1\$d ஆப்கள்")
    val offCount = Bi("%1\$d off", "%1\$d முடக்கப்பட்டது")
    // ---- header count tiles (symbols are drawn by StatTile, labels here) ----
    val fAny = Bi("Any", "எதுவும்")
    val statInstalled = Bi("installed", "நிறுவியவை")
    val statPreinstalled = Bi("pre-installed", "முன் நிறுவல்")
    val statUser = Bi("you added", "நீங்கள் சேர்த்தவை")
    val statOff = Bi("turned off", "முடக்கியவை")
    val statRunning = Bi("running", "இயங்குகிறது")
    val statRunningNeedsShizuku = Bi(
        "Start Shizuku to count apps that are running now.",
        "இப்போது இயங்கும் ஆப்களை எண்ண Shizuku-வை இயக்குங்கள்."
    )
    // ---- refuse to turn off the keyboard in use or a live accessibility service ----
    val blockedTitle = Bi("Not turned off — protected", "முடக்கப்படவில்லை — பாதுகாக்கப்பட்டது")
    val blockedRecovery = Bi(
        "If an app is already off, Enable requests recovery; it can fail. Shizuku may need to be started again.",
        "செயலி ஏற்கனவே முடக்கப்பட்டிருந்தால், Enable மீட்டெடுக்க முயற்சிக்கும்; அது தோல்வியடையலாம். Shizuku-வை மீண்டும் தொடங்க வேண்டியிருக்கலாம்."
    )
    val emptyList = Bi("No app matches this filter", "இந்த வடிகட்டலுக்கு ஆப் இல்லை")
    val actionDisable = Bi("Disable", "முடக்கு")
    val actionEnable = Bi("Enable", "இயக்கு")
    val actionAppInfo = Bi("App info", "ஆப் தகவல்")
    val actionGetInfo = Bi("Get more info", "மேலும் தகவல்")
    val rowSuspended = Bi("● Suspended — may still run; Enable tries recovery", "● இடைநிறுத்தப்பட்டது — இயங்கலாம்; Enable மீட்க முயற்சிக்கும்")
    val rowDisabled = Bi("● Disabled — Enable tries recovery", "● முடக்கப்பட்டது — Enable மீட்க முயற்சிக்கும்")
    val rowBlocked = Bi("⊘ Never disable — blocked", "⊘ முடக்கக் கூடாது — தடுக்கப்பட்டது")
    val rowBootloop = Bi(
        "⚠ Not allowed — the database says removal can stop this phone booting",
        "⚠ அனுமதி இல்லை — நீக்கினால் போன் பூட் ஆகாமல் போகலாம் என தரவுத்தளம் கூறுகிறது"
    )
    // ---- colour key: green safe, amber asks first, red never ----
    val legendSafe = Bi("Safe", "பாதுகாப்பு")
    val legendCaution = Bi("Asks first", "முதலில் கேட்கும்")
    val legendNever = Bi("Never", "ஒருபோதும்")
    val toastDisabled = Bi("Disabled %1\$s", "%1\$s முடக்கப்பட்டது")
    val toastEnabled = Bi("Enabled %1\$s", "%1\$s இயக்கப்பட்டது")
    val toastSuspended = Bi("Suspended %1\$s (this device blocks disable)", "%1\$s இடைநிறுத்தப்பட்டது (இந்த சாதனம் முடக்கலைத் தடுக்கிறது)")
    val toastRestored = Bi("Restored %1\$s", "%1\$s மீட்டெடுக்கப்பட்டது")
    val toastNeedShizuku = Bi("Shizuku not ready — finish setup first", "Shizuku தயாராக இல்லை — முதலில் அமைப்பை முடிக்கவும்")
    val toastProtected = Bi("Protected — cannot be disabled", "பாதுகாக்கப்பட்டது — முடக்க முடியாது")
    val exportDone = Bi("Saved %1\$s", "%1\$s சேமிக்கப்பட்டது")
    val errorTitle = Bi("Action failed", "செயல் தோல்வி")
    val unknownError = Bi("Unknown error", "அறியப்படாத பிழை")
    val actionClose = Bi("Close", "மூடு")

    // ---------- confirm ----------
    val confirmTitle = Bi("Caution — may break a feature", "கவனம் — ஏதேனும் அம்சம் பாதிக்கலாம்")
    val confirmMsg = Bi(
        "%1\$s is marked Caution — it may remove a feature (for example Game tools or Phone Manager). Disable anyway? Enable attempts recovery, but can fail.",
        "%1\$s ‘கவனம்’ எனக் குறிக்கப்பட்டுள்ளது — ஏதேனும் அம்சம் (உம். Game tools, Phone Manager) செயலிழக்கலாம். முடக்கவா? Enable மீட்க முயற்சிக்கும்; தோல்வியடையலாம்."
    )
    val actionDisableAnyway = Bi("Disable anyway", "இருந்தாலும் முடக்கு")
    val actionCancel = Bi("Cancel", "ரத்து")

    // ---------- details dialog ----------
    val catSafeBody = Bi(
        "Recommended by UAD, but effects vary by device. Check before disabling; safety is not guaranteed.",
        "UAD பரிந்துரைத்தாலும் விளைவுகள் சாதனத்தைப் பொறுத்து மாறும். முடக்கும் முன் சரிபாருங்கள்; பாதுகாப்புக்கு உறுதி இல்லை."
    )
    val catCautionBody = Bi(
        "Caution — may affect features. Enable can fail; recovery is not guaranteed.",
        "கவனம் — அம்சங்கள் பாதிக்கலாம். மீண்டும் இயக்க முடியாமல் போகலாம்."
    )
    val catCriticalBody = Bi(
        "Never disable — system/core package. Blocked by this app.",
        "ஒருபோதும் முடக்க வேண்டாம் — சிஸ்டம் முக்கிய பேக்கேஜ். இந்த ஆப் தடுக்கிறது."
    )
    val catBootloopBody = Bi(
        "The app database says removing or disabling this can leave the phone unable to boot, so this app will not turn it off. Nothing here uninstalls anything, and a phone that will not boot cannot be fixed from inside the app.",
        "இதை நீக்கினால் அல்லது முடக்கினால் போன் பூட் ஆகாமல் போகலாம் என தரவுத்தளம் கூறுகிறது; எனவே இந்த ஆப் இதை முடக்காது. இங்கு எதுவும் நீக்கப்படுவதில்லை, மேலும் பூட் ஆகாத போனை இந்த ஆப்பிலிருந்து சரிசெய்ய முடியாது."
    )
    val catUnlistedBody = Bi(
        "Not in the UAD list — check Google/AI before disabling.",
        "UAD பட்டியலில் இல்லை — முடக்கும் முன் Google/AI-ல் சரிபாருங்கள்."
    )
    val whatIsApp = Bi("What is this app?", "இந்த ஆப் என்ன?")
    val descMissingSystem = Bi(
        "Pre-installed system package added by the manufacturer or carrier. Search the web for its exact role.",
        "உற்பத்தியாளர் அல்லது நிறுவனம் முன்பே நிறுவிய சிஸ்டம் பேக்கேஜ். அதன் பயனை இணையத்தில் தேடுங்கள்."
    )
    val descMissingUser = Bi("User-installed app. Safe to manage normally.", "நீங்கள் நிறுவிய ஆப். சாதாரணமாக நிர்வகிக்கலாம்.")
    val whatHappens = Bi("What happens if turned off?", "முடக்கினால் என்ன ஆகும்?")
    // A successful suspend is not proof that the process cannot run or restart.
    val happenSuspended = Bi(
        "Suspension was reported successful. This is weaker than a real disable, and the app " +
            "may still run or restart. Tap Enable to restore; the saved status may become outdated.",
        "இடைநிறுத்தம் வெற்றியடைந்ததாக தெரிவிக்கப்பட்டது. இது முழு முடக்கத்தை விட பலவீனமானது; " +
            "ஆப் தொடர்ந்து இயங்கலாம் அல்லது மீண்டும் தொடங்கலாம். மீட்டெடுக்க Enable தட்டுங்கள். " +
            "சேமிக்கப்பட்ட நிலை மாறியிருக்கலாம்."
    )
    // FLAG_PERSISTENT alone does not establish the current process state or prove it cannot be disabled.
    val happenPersistent = Bi(
        "This package is marked persistent. Suspension was reported successful, but it may still " +
            "run or restart. Effects vary by device. Tap Enable to restore; the saved status may " +
            "be outdated.",
        "இந்த பேக்கேஜ் persistent எனக் குறிக்கப்பட்டுள்ளது. இடைநிறுத்தம் வெற்றியடைந்ததாக " +
            "தெரிவிக்கப்பட்டாலும் அது இயங்கலாம் அல்லது மீண்டும் தொடங்கலாம். சாதனத்தைப் பொறுத்து " +
            "விளைவுகள் மாறும். மீட்டெடுக்க Enable தட்டுங்கள்; சேமித்த நிலை மாறியிருக்கலாம்."
    )
    val happenDisabled = Bi(
        "Android reports it disabled. Enable requests recovery, but can fail.",
        "முடக்கப்பட்டதாக ஆண்ட்ராய்டு கூறுகிறது. மீண்டும் இயக்க முடியாமல் போகலாம்."
    )
    val happenSafe = Bi(
        "Effects differ by device. The request may fail or only suspend the app. Recovery can fail.",
        "விளைவுகள் சாதனத்தைப் பொறுத்து மாறும். கோரிக்கை தோல்வியடையலாம்; மீட்க முடியாமல் போகலாம்."
    )
    val happenCaution = Bi(
        "Features may stop working. Enable requests recovery, but can fail.",
        "அம்சங்கள் செயலிழக்கலாம். மீண்டும் இயக்க முடியாமல் போகலாம்."
    )
    val happenCritical = Bi("Would break the system — blocked.", "சிஸ்டத்தைப் பாதிக்கும் — தடுக்கப்பட்டுள்ளது.")
    val happenUnlisted = Bi(
        "Effects are unknown. Enable requests recovery, but can fail.",
        "விளைவுகள் தெரியாது. மீண்டும் இயக்க முடியாமல் போகலாம்."
    )
    val howToDisable = Bi("How to turn it off?", "எப்படி முடக்குவது?")
    val howReady = Bi(
        "Tap Disable and review. The device may refuse or suspend instead.",
        "கீழே முடக்கு என்பதைத் தட்டி ஆய்வு செய்யவும். சாதனம் மறுக்கலாம்."
    )
    val howNotReady = Bi(
        "Finish Shizuku setup in window 1 first, then tap Disable.",
        "முதலில் சாளரம் 1-ல் Shizuku அமைப்பை முடிக்கவும், பிறகு Disable தட்டவும்."
    )
    val webHead = Bi("Get more info from the web", "இணையத்தில் கூடுதல் தகவல்")
    val btnAskAi = Bi("Ask AI", "AI-யிடம் கேள்")
    val btnReddit = Bi("Reddit / XDA", "Reddit / XDA")
    val btnAllResults = Bi("All results", "அனைத்து முடிவுகள்")
    val btnGoogle = Bi("Google", "Google")

    // ---------- about ----------
    val aboutTitle = Bi("About System App Disabler", "சிஸ்டம் செயலி முடக்கி பற்றி")
    val aboutIntro = Bi(
        "Manage apps using Shizuku, without root or uninstalling packages. Disabling or suspending system apps can affect features or prevent boot; recovery is not guaranteed.",
        "Shizuku மூலம் ரூட் அல்லது பேக்கேஜ் நீக்கம் இல்லாமல் ஆப்களை நிர்வகிக்கலாம். சிஸ்டம் ஆப்களை முடக்குவது அல்லது இடைநிறுத்துவது அம்சங்களைப் பாதிக்கலாம் அல்லது பூட்டைத் தடுக்கலாம்; மீட்புக்கு உறுதி இல்லை."
    )
    val aboutApps = Bi("Our applications", "எங்கள் ஆப்கள்")
    val aboutLinks = Bi("Links", "இணைப்புகள்")
    val btnWebsite = Bi("Official website", "அதிகாரப்பூர்வ இணையதளம்")
    val btnGithub = Bi("GitHub repository", "GitHub களஞ்சியம்")
    val btnStore = Bi("Tamilan Store — download our apps", "தமிழன் ஸ்டோர் — எங்கள் ஆப்களைப் பதிவிறக்கு")
    val btnGetShizuku = Bi("Get Shizuku", "Shizuku-ஐப் பெறு")
    val credits = Bi(
        "Shizuku by Rikka (Apache 2.0) • UAD lists by 0x192 (GPL-3.0, 2394 entries).",
        "Shizuku — Rikka (Apache 2.0) • UAD பட்டியல் — 0x192 (GPL-3.0, 2394 பதிவுகள்)."
    )
    val thisApp = Bi("this app", "இந்த ஆப்")

    // ---------- guide screen ----------
    val managementUnknown = Bi(
        "Device management status could not be checked. Ask the provider or administrator before changing managed devices.",
        "சாதன நிர்வாக நிலையைச் சரிபார்க்க முடியவில்லை. மாற்றும்முன் வழங்குநர் அல்லது நிர்வாகியிடம் கேளுங்கள்."
    )
    val managedWarning = Bi(
        "A device owner is visible on this device. Changes can interfere with the provider or administrator; recovery may not be possible.",
        "இந்தச் சாதனத்தில் நிர்வாகி தெரிகிறார். மாற்றங்கள் வழங்குநரின் நிர்வாகத்தை பாதிக்கலாம்; மீட்க முடியாமல் போகலாம்."
    )
    val noBrowser = Bi("No app is available to open this help link.", "இந்த உதவி இணைப்பைத் திறக்க ஆப் எதுவும் இல்லை.")
    val tvGuideTitle = Bi("Android TV setup", "Android TV அமைப்பு")
    val tvGuideBody = Bi(
        "TV menus vary. Enable Developer options and wireless debugging if available, then follow Shizuku pairing instructions. Some TVs require a computer or do not offer wireless pairing. Turn debugging off when finished.",
        "TV பட்டியல்கள் மாறுபடும். Developer options மற்றும் wireless debugging இருந்தால் இயக்கி Shizuku இணைப்பு வழிமுறைகளைப் பின்பற்றவும். சில TV-களுக்கு கணினி தேவைப்படலாம் அல்லது wireless pairing இல்லாமல் இருக்கலாம். முடித்ததும் debugging-ஐ முடக்கவும்."
    )
    val guideTitle = Bi("Shizuku — 2 minute guide", "Shizuku — 2 நிமிட வழிகாட்டி")
    val guideIntro = Bi(
        "Shizuku provides shell access without root. This app does not uninstall packages, but disabling or suspending system apps can cause problems and recovery is not guaranteed.",
        "Shizuku ரூட் இல்லாமல் shell அணுகலை வழங்குகிறது. இந்த ஆப் பேக்கேஜ்களை நீக்காது; ஆனால் சிஸ்டம் ஆப்களை முடக்குவது அல்லது இடைநிறுத்துவது சிக்கல்களை ஏற்படுத்தலாம்; மீட்புக்கு உறுதி இல்லை."
    )
    val g1Title = Bi("Step 1 — Get Shizuku", "படி 1 — Shizuku பெறுங்கள்")
    val g1Body = Bi(
        "Install Shizuku from the official site, Play Store or GitHub.",
        "Shizuku-ஐ அதிகாரப்பூர்வ தளம், Play Store அல்லது GitHub-இல் இருந்து நிறுவுங்கள்."
    )
    val g2Title = Bi("Step 2 — Turn on Wireless debugging", "படி 2 — Wireless debugging இயக்கு")
    val g2Body = Bi(
        "Settings → About phone → tap Build number 7× → Developer options → Wireless debugging ON. In Shizuku choose Pairing and enter the code. Android 11+ needs no PC.",
        "Settings → About phone → Build number-ஐ 7 முறை தட்டுங்கள் → Developer options → Wireless debugging ON. Shizuku-வில் Pairing தேர்ந்தெடுத்து கோடை உள்ளிடுங்கள். Android 11+ கணினி தேவையில்லை."
    )
    val g3Title = Bi("Step 3 — Start Shizuku", "படி 3 — Shizuku தொடங்கு")
    val g3Body = Bi(
        "In Shizuku tap Start. When it says running, come back here — the card turns green.",
        "Shizuku-வில் Start தட்டுங்கள். இயங்குகிறது என்றதும் இங்கே திரும்புங்கள் — அட்டை பச்சையாகும்."
    )
    val gNever = Bi(
        "Some known critical packages and currently used input services are blocked, but no list can guarantee that every dangerous package is protected.",
        "தெரிந்த சில முக்கிய பேக்கேஜ்களும் தற்போது பயன்படுத்தும் உள்ளீட்டு சேவைகளும் தடுக்கப்படும்; எல்லா ஆபத்தான பேக்கேஜ்களும் பாதுகாக்கப்படும் என உறுதியில்லை."
    )
    val gBack = Bi("Back", "திரும்பு")
    val gFullSite = Bi("Open full guide with screenshots", "திரைப்படங்களுடன் முழு வழிகாட்டி")
}
