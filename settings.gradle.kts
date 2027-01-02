pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    // Shared convention plugin (rp.android.application): see build-logic/.
    // All modules except :secretmessage (local preview) apply it.
    includeBuild("build-logic")
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "RP-Ideas"
include(":cleaner")
include(":equalizer")
include(":radio")
include(":vocalremover")
include(":secretmessage")
project(":secretmessage").projectDir = file("secretmessage/product")
include(":oorarivippu")
include(":smsguard")
include(":voicenotes")
include(":expensetracker")
include(":vasanthi")
include(":podcast")
include(":launcher")

// Isolated, owner-approved store preview; never part of existing releases.
include(":tamilanstore")

// Private manual daily-spend and information vault; isolated preview.
include(":dailyvault")

// Android TV Guard: Hardware truth auditor, TV debloater, and clean home launcher
include(":tvguard")
project(":tvguard").projectDir = file("tvguard/app")

// System App Disabler - RP: pre-installed bloat disabler (disable-only via Shizuku)
include(":appdisabler")
project(":appdisabler").projectDir = file("appdisabler/app")

// Offline-only Weekly Money preview; no release/signing/publication integration.
include(":weeklymoney")
project(":weeklymoney").projectDir = file("weeklymoney/app")

// Isolated, experimental offline bioacoustics prototype; not a public sister-app release.
include(":animalvoice")
project(":animalvoice").projectDir = file("animalvoice/app")

// குறிப்பு: a separate, offline notebook candidate; not a published portfolio app.
include(":kurippu")
project(":kurippu").projectDir = file("kurippu/app")
include(":filemanager")
project(":filemanager").projectDir = file("filemanager/app")

// Offline-first Tamil and English keyboard experiment; no publication integration.
include(":tamilkeyboard")
project(":tamilkeyboard").projectDir = file("tamilkeyboard/app")

// Offline KP/stellar astrology (Swiss Ephemeris via NDK); preview candidate, no publication integration yet.
include(":rpastrology")
project(":rpastrology").projectDir = file("rpastrology/app")

// Compose Multiplatform Desktop candidate. It shares the Android module's
// pure-Kotlin engine/kp sources but is not an APK or a published app.
include(":rpastrology-desktop")
project(":rpastrology-desktop").projectDir = file("rpastrology/desktop")

include(":smartgallery")
project(":smartgallery").projectDir = file("smartgallery/app")
include(":voiceengine")
include(":announcer")
include(":speechengine")

// Shared sources (updates/weather/SMS Guard engine) as a library module;
// the voice engine is split into its own library (OkHttp stays with speakers).
include(":shared")
include(":shared-voice")
include(":dailycollection")
project(":dailycollection").projectDir = file("dailycollection/app")

// Offline-only count-based construction labor and wage ledger; not published.
include(":sitekanakku")
project(":sitekanakku").projectDir = file("sitekanakku/app")

// Compose Multiplatform desktop front end. It shares only the Android module's
// pure-Kotlin ledger sources; Android UI, identity and releases are untouched.
include(":sitekanakku-desktop")
project(":sitekanakku-desktop").projectDir = file("sitekanakku/desktop")
