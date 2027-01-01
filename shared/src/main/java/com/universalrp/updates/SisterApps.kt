package com.universalrp.updates

/**
 * One list, all twenty-seven RP Ideas Android apps (including the Android TV Guard, System App Disabler and Animal Sounds) + official project links.
 *
 * Every app's About screen renders this shared directory so adding or bumping an app
 * keeps every app in sync automatically.
 */
data class SisterApp(
    /** Stable id, used to mark the app the user is currently in. */
    val id: String,
    /** Name shown in English. */
    val name: String,
    /** Tamil name, where the app has one. */
    val tamilName: String,
    /** Tag prefix, e.g. `live-guard`. */
    val tagPrefix: String,
    /** Current version shown to the user. */
    val version: String,
    /** Android applicationId, used to open the app directly when it is installed. */
    val packageName: String,
    /** The About-screen label. */
    val aboutLabel: String,
    /** Last public stable tag; advance only after its release asset is live and digest-verified. */
    val publishedVersion: String = version,
)

object SisterApps {

    const val OFFICIAL_WEBSITE_URL = "https://universalrp2003.github.io/RP-Android-Apps/"
    const val GITHUB_REPO_URL = "https://github.com/universalrp2003/RP-Android-Apps"
    const val LEGACY_MIRROR_URL = "https://github.com/universalrp2003/InternetRadio"

    private const val RELEASE_BASE =
        "https://github.com/universalrp2003/RP-Android-Apps/releases/tag"

    /** The old repository stays a working fallback until the November migration review. */
    private const val FALLBACK_BASE =
        "https://github.com/universalrp2003/InternetRadio/releases/tag"

    val all: List<SisterApp> = listOf(
        SisterApp(
            id = "smsguard",
            name = "SMS Guard (குறுஞ்செய்தி காவலன்)",
            tamilName = "குறுஞ்செய்தி காவலன்",
            tagPrefix = "sms-guard",
            version = "1.1.28",
            publishedVersion = "1.1.28",
            packageName = "com.universalrp.smsguard",
            aboutLabel = "SMS Guard (குறுஞ்செய்தி காவலன்) — GitHub release",
        ),
        SisterApp(
            id = "liveguard",
            name = "Live Guard",
            tamilName = "கைபேசி காவலன்",
            tagPrefix = "live-guard",
            version = "3.24",
            publishedVersion = "3.24",
            packageName = "com.universalrp.cleansweep",
            aboutLabel = "Live Guard — GitHub release",
        ),
        SisterApp(
            id = "radio",
            name = "Ramesh Radio",
            tamilName = "தமிழன் வானொலி",
            tagPrefix = "ramesh-radio",
            version = "1.35",
            publishedVersion = "1.35",
            packageName = "com.universalrp.tamilnadufm",
            aboutLabel = "Ramesh Radio (தமிழன் வானொலி) — GitHub release",
        ),
        SisterApp(
            id = "pulseeq",
            name = "PulseEQ",
            tamilName = "பல்ஸ்இக்யூ",
            tagPrefix = "pulseeq",
            // 1.15 (audio focus and headphone-unplug handling, listener and device-effect
            // race fixes, foreground-service type fix) was published on 29 December 2026
            // from the exact signed CI candidate; its release asset digest was read from
            // the release API. No phone or TV install of these exact bytes is recorded.
            version = "1.15",
            publishedVersion = "1.15",
            packageName = "com.universalrp.pulseeq",
            aboutLabel = "PulseEQ — GitHub release",
        ),
        SisterApp(
            id = "vocalremover",
            name = "RP Vocal Remover Studio",
            tamilName = "இசை மட்டும் வேண்டும்",
            tagPrefix = "rp-vocal-remover-studio",
            version = "0.1.17",
            publishedVersion = "0.1.17",
            packageName = "com.universalrp.vocalremover",
            aboutLabel = "RP Vocal Remover Studio (இசை மட்டும் வேண்டும்) — GitHub release",
        ),
        SisterApp(
            id = "oorarivippu",
            name = "Oor Arivippu",
            tamilName = "ஊர் அறிவிப்பு",
            tagPrefix = "oor-arivippu",
            version = "1.1.27",
            publishedVersion = "1.1.27",
            packageName = "com.oorarivippu.voiceannouncer",
            aboutLabel = "Oor Arivippu — GitHub release",
        ),
        SisterApp(
            id = "secretmessage",
            name = "Secret Message",
            tamilName = "இரகசிய செய்தி",
            tagPrefix = "secret-message",
            version = "1.3.1",
            packageName = "com.rpideas.secretmessage",
            aboutLabel = "Secret Message — GitHub release",
        ),
        SisterApp(
            id = "voicenotes",
            name = "Voice Notes",
            tamilName = "குரல் குறிப்பு",
            tagPrefix = "voice-notes",
            version = "1.3.5",
            publishedVersion = "1.3.5",
            packageName = "com.universalrp.voicenotes",
            aboutLabel = "Voice Notes — GitHub release",
        ),
        SisterApp(
            id = "vasanthi",
            name = "Vasanthi AI",
            tamilName = "என்னைச் சுற்றி",
            tagPrefix = "vasanthi-ai",
            version = "1.1.7",
            publishedVersion = "1.1.7",
            packageName = "com.universalrp.vasanthi",
            aboutLabel = "Vasanthi AI — GitHub release",
        ),
        SisterApp(
            id = "launcher",
            name = "Elderly Launcher",
            tamilName = "முதியவர் திரை",
            tagPrefix = "elderly-launcher",
            version = "1.9",
            publishedVersion = "1.9",
            packageName = "com.universalrp.launcher",
            aboutLabel = "Elderly Launcher — GitHub release",
        ),
        SisterApp(
            id = "dailyvault", name = "DailyVault", tamilName = "தினக்கணக்கு",
            tagPrefix = "daily-vault", version = "0.6", publishedVersion = "0.6",
            packageName = "com.universalrp.dailyvault", aboutLabel = "தினக்கணக்கு / DailyVault — GitHub release",
        ),
        SisterApp(
            id = "tvguard", name = "Android TV Guard (டிவி காவலன்)", tamilName = "டிவி காவலன்",
            tagPrefix = "tvguard", version = "1.5.13", publishedVersion = "1.5.13",
            packageName = "com.universalrp.tvguard",
            aboutLabel = "Android TV Guard (டிவி காவலன்) — Android TV release",
        ),
        SisterApp(
            id = "appdisabler", name = "System App Disabler (சிஸ்டம் செயலி முடக்கி)",
            tamilName = "சிஸ்டம் செயலி முடக்கி",
            tagPrefix = "system-app-disabler", version = "0.6.0", publishedVersion = "0.6.0",
            packageName = "com.universalrp.appdisabler",
            aboutLabel = "System App Disabler (சிஸ்டம் செயலி முடக்கி) — GitHub release",
        ),
        SisterApp(
            id = "weeklymoney", name = "Weekly Money", tamilName = "வார வசூல்",
            tagPrefix = "weekly-money", version = "1.8.1", publishedVersion = "1.8.1",
            packageName = "com.universalrp.weeklymoney.preview.notebook",
            aboutLabel = "வார வசூல் / Weekly Money — GitHub release",
        ),
        SisterApp(
            id = "dailycollection", name = "Daily Collection", tamilName = "தின வசூல்",
            tagPrefix = "daily-collection", version = "1.1", publishedVersion = "1.1",
            packageName = "com.universalrp.dailycollection.preview.notebook",
            aboutLabel = "தின வசூல் / Daily Collection — GitHub release",
        ),
        SisterApp(
            id = "animalvoice", name = "Animal Sounds (விலங்கு ஒலிகள்)", tamilName = "விலங்கு ஒலிகள்",
            tagPrefix = "animal-sounds", version = "0.26", publishedVersion = "0.26",
            packageName = "com.universalrp.animalvoice.experimental",
            aboutLabel = "Animal Sounds (விலங்கு ஒலிகள்) — GitHub release",
        ),
        SisterApp(
            id = "filemanager", name = "Smart File Manager", tamilName = "ஸ்மார்ட் கோப்பு மேலாளர்",
            tagPrefix = "smart-file-manager", version = "0.11", publishedVersion = "0.11",
            packageName = "com.universalrp.smartfiles",
            aboutLabel = "ஸ்மார்ட் கோப்பு மேலாளர் / Smart File Manager — GitHub release",
        ),
        SisterApp(
            id = "rpastrology",
            name = "RP Astrology",
            tamilName = "ஆர்.பி. ஜோதிடம்",
            tagPrefix = "rp-astrology",
            // 0.8.22 was published as a signed CI release on 31 December 2026
            // (RP-Astrology-v0.8.22.apk): Famous Charts with read-only
            // milestones, Find Best Wedding Dates on Porutham matches, in-place
            // profile edit, Save Rectified Time, pre-1900 date pickers, Tamil
            // PDF file-name and layout fixes, and the Sky View sound removed.
            version = "0.8.22",
            publishedVersion = "0.8.22",
            packageName = "com.universalrp.rpastrology",
            aboutLabel = "RP Astrology (ஆர்.பி. ஜோதிடம்) — GitHub release",
        ),
        SisterApp(
            id = "phonetophone",
            name = "Phone to Phone",
            tamilName = "தொலைபேசி முதல் தொலைபேசி வரை",
            tagPrefix = "phone-to-phone",
            version = "1.3.7",
            publishedVersion = "1.3.7",
            packageName = "com.rpideas.phonetophone",
            aboutLabel = "Phone to Phone (தொலைபேசி தொடர்பு) — GitHub release",
        ),
        SisterApp(
            id = "kurippu",
            name = "Kurippu · Note",
            tamilName = "குறிப்பு",
            tagPrefix = "kurippu",
            version = "1.5",
            publishedVersion = "1.5",
            packageName = "com.universalrp.kurippu",
            aboutLabel = "Kurippu Note (குறிப்பு) — GitHub release",
        ),
        SisterApp(
            id = "tamilkeyboard",
            name = "Tamilan Keyboard",
            tamilName = "தமிழன் விசைப்பலகை",
            tagPrefix = "tamilan-keyboard",
            version = "1.23",
            publishedVersion = "1.23",
            packageName = "com.universalrp.tamilkeyboard.experimental",
            aboutLabel = "Tamilan Keyboard (தமிழன் விசைப்பலகை) — GitHub release",
        ),
        SisterApp(
            id = "smartgallery",
            name = "Smart Gallery",
            tamilName = "ஸ்மார்ட் கேலரி",
            tagPrefix = "smart-gallery",
            version = "0.12",
            publishedVersion = "0.12",
            packageName = "com.universalrp.smartgallery",
            aboutLabel = "Smart Gallery (ஸ்மார்ட் கேலரி) — GitHub release",
        ),
        SisterApp(
            id = "announcer",
            name = "RP Smart Announcer",
            tamilName = "அறிவிப்பான்",
            tagPrefix = "rp-smart-announcer",
            version = "0.15",
            publishedVersion = "0.15",
            packageName = "com.universalrp.announcer",
            aboutLabel = "RP Smart Announcer (அறிவிப்பான்) — GitHub release",
        ),
        SisterApp(
            id = "voiceengine",
            name = "RP Voice Engine",
            tamilName = "குரல்",
            tagPrefix = "rp-voice-engine",
            version = "0.11",
            publishedVersion = "0.11",
            packageName = "com.universalrp.voiceengine",
            aboutLabel = "RP Voice Engine (குரல்) — GitHub release",
        ),
        SisterApp(
            id = "speechengine",
            name = "RP Speech Recognition Engine",
            tamilName = "குரல் தட்டச்சு",
            tagPrefix = "rp-speech-recognition-engine",
            version = "0.11",
            publishedVersion = "0.11",
            packageName = "com.universalrp.speechengine",
            aboutLabel = "RP Speech Recognition Engine (குரல் தட்டச்சு) — GitHub release",
        ),
        SisterApp(
            id = "sitekanakku",
            name = "Site Ledger",
            tamilName = "சைட் கணக்கு",
            tagPrefix = "site-ledger",
            version = "1.0",
            publishedVersion = "1.0",
            packageName = "com.universalrp.sitekanakku",
            aboutLabel = "Site Ledger (சைட் கணக்கு) — GitHub release",
        ),
        SisterApp(
            id = "tamilanstore", name = "Tamilan Store", tamilName = "தமிழன்",
            tagPrefix = "tamilan-store", version = "0.35", publishedVersion = "0.35",
            packageName = "com.universalrp.tamilanstore", aboutLabel = "தமிழன் / Tamilan Store — GitHub release",
        ),
    )

    /** Official project hub links shown consistently across all RP Ideas About screens. */
    fun projectLinks(): List<Pair<String, String>> = listOfNotNull(
        byId("tamilanstore")?.let { "தமிழன் / Tamilan Store — official download" to releaseUrl(it) },
        byId("dailyvault")?.let { "தினக்கணக்கு / DailyVault — official download" to releaseUrl(it) },
        "RP-Android-Apps Official Website" to OFFICIAL_WEBSITE_URL,
        "RP-Android-Apps GitHub Repository" to GITHUB_REPO_URL,
        "Legacy Mirror Repository" to LEGACY_MIRROR_URL,
    )

    /** `label to url` for all twenty-seven RP Ideas Android apps. */
    fun releaseLinks(): List<Pair<String, String>> =
        all.map { it.aboutLabel to releaseUrl(it) }

    /** Same list, without the app the user is already looking at. */
    fun releaseLinks(excludeId: String?): List<Pair<String, String>> =
        all.filter { it.id != excludeId }.map { it.aboutLabel to releaseUrl(it) }

    fun releaseUrl(app: SisterApp): String = "$RELEASE_BASE/${app.tagPrefix}-v${app.publishedVersion}"

    /** The verified fallback used by the updater while the migration grace period runs. */
    fun fallbackUrl(app: SisterApp): String = "$FALLBACK_BASE/${app.tagPrefix}-v${app.publishedVersion}"

    fun byId(id: String): SisterApp? = all.firstOrNull { it.id == id }
}
