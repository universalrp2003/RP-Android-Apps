package com.universalrp.rpastrology.ui

/**
 * About-page links (owner 0.8.5): official website, GitHub
 * repository and every RP sister-app release URL, copied
 * 100% verbatim from the shared directory that powers all
 * sibling About screens (SisterApps.releaseLinks in :shared).
 * rpastrology deliberately does not depend on :shared (zero-
 * network rule), so the URLs live here as constants; they are
 * opened only on a user tap via safeStartActivity.
 */
object AboutLinks {
    const val OFFICIAL_WEBSITE_URL = "https://universalrp2003.github.io/RP-Android-Apps/"
    const val GITHUB_REPO_URL = "https://github.com/universalrp2003/RP-Android-Apps"

    /** (label, url) for all RP Android apps. */
    val releaseLinks: List<Pair<String, String>> = listOf(
        "SMS Guard (குறுஞ்செய்தி காவலன்) — GitHub release" to "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/sms-guard-v1.1.27",
        "Live Guard — GitHub release" to "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/live-guard-v3.21",
        "Ramesh Radio (தமிழன் வானொலி) — GitHub release" to "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/ramesh-radio-v1.34",
        "PulseEQ — GitHub release" to "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/pulseeq-v1.14",
        "RP Vocal Remover Studio (இசை மட்டும் வேண்டும்) — GitHub release" to "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-vocal-remover-studio-v0.1.16",
        "Oor Arivippu — GitHub release" to "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/oor-arivippu-v1.1.26",
        "Secret Message — GitHub release" to "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/secret-message-v1.3.1",
        "Voice Notes — GitHub release" to "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/voice-notes-v1.3.4",
        "Vasanthi AI — GitHub release" to "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/vasanthi-ai-v1.1.6",
        "Elderly Launcher — GitHub release" to "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/elderly-launcher-v1.8",
        "தினக்கணக்கு / DailyVault — GitHub release" to "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/daily-vault-v0.5",
        "Android TV Guard (டிவி காவலன்) — Android TV release" to "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tvguard-v1.5.12",
        "System App Disabler (சிஸ்டம் செயலி முடக்கி) — GitHub release" to "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/system-app-disabler-v0.5.6",
        "வார வசூல் / Weekly Money — GitHub release" to "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/weekly-money-v1.7",
        "தின வசூல் / Daily Collection — GitHub release" to "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/daily-collection-v1.0",
        "Animal Sounds (விலங்கு ஒலிகள்) — GitHub release" to "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/animal-sounds-v0.23",
        "ஸ்மார்ட் கோப்பு மேலாளர் / Smart File Manager — GitHub release" to "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/smart-file-manager-v0.10",
        "தமிழன் / Tamilan Store — GitHub release" to "https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamilan-store-v0.33",
    )
}
