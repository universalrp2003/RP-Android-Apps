# Android TV Guard R8 rules - deliberately narrow, same precedent as
# kurippu/app/proguard-rules.pro, voicenotes/proguard-rules.pro,
# launcher/proguard-rules.pro, announcer/proguard-rules.pro,
# podcast/proguard-rules.pro, tamilanstore/proguard-rules.pro,
# expensetracker/proguard-rules.pro, radio/proguard-rules.pro,
# equalizer/proguard-rules.pro, dailyvault/proguard-rules.pro,
# filemanager/app/proguard-rules.pro, weeklymoney/app/proguard-rules.pro
# and appdisabler/app/proguard-rules.pro.
#
# Everything else needs no keeps: activities/services/providers
# (incl. ShizukuProvider) are manifest-referenced, AndroidX/Compose
# publish consumer rules, and the remaining reflective calls target
# framework classes by literal name (android.os.SystemProperties,
# android.window.* feature probes in HardwareAuditor), which R8 never
# obfuscates. No JNI, serialization or ServiceLoader surface.
#
# The one exception is the Shizuku shell path: HubShell.viaShizuku and
# ShizukuDiagnostics invoke Shizuku's hidden newProcess method BY NAME
# via getDeclaredMethod (same pattern as App Disabler). R8 cannot see
# reflective references, so keep that exact member unrenamed/unshrunk.

-keepattributes *Annotation*
-dontwarn java.lang.invoke.**

-keepclassmembers class rikka.shizuku.Shizuku {
    java.lang.Process newProcess(java.lang.String[], java.lang.String[], java.lang.String);
}

# Release-androidTest mapping divergence (same family proven for App
# Disabler on 2026-12-22, candidate runs 51039217316/51041303971/
# 51087976984/51093200691/51099559496): AGP applies the APP mapping
# (-applymapping) to the release androidTest R8 run, so any class the
# app obfuscates is renamed in test-code references too, while the
# androidTest dex expects the target app to provide stdlib/tracing/
# coroutines/compose classes under their real names. The signed-TV
# instrumentation then dies resolving e.g. kotlin Intrinsics members,
# and the lane's emulator step never completes. A full -keep (not
# -keepnames: members test code references must also not shrink) is
# the proven fix; the retained library size is the accepted cost.
-keep class kotlin.** { *; }
-keep class androidx.tracing.** { *; }
-keep class kotlinx.coroutines.** { *; }
-keep class androidx.compose.** { *; }

# Same applymapping divergence, app-class side (proven 2026-12-29,
# signed candidate run 52561607356): TvSignedUpdateTest seeds prefs
# through TvFeature.key, and the obfuscated enum class 'oz' in the
# candidate had no getKey() member at all. The release androidTests
# call these app classes directly, so each must exist under its real
# name with all members in the candidate dex. This is the complete
# direct-reference surface of tvguard androidTest (imports audit,
# 2026-12-29); classes reached only via framework/UI surfaces keep
# the narrow treatment above.
-keep class com.universalrp.tvguard.settings.TvFeature { *; }
-keep class com.universalrp.tvguard.settings.TvFeaturePreferences { *; }
-keep class com.universalrp.tvguard.settings.TvFeatureSettings { *; }
-keep class com.universalrp.tvguard.diagnostics.ShizukuDiagnostics { *; }
-keep class com.universalrp.tvguard.diagnostics.ShizukuDiagnosticsPreferences { *; }
-keep class com.universalrp.tvguard.hardware.StorageTruth { *; }
-keep class com.universalrp.tvguard.launcher.LaunchableApp { *; }
-keep class com.universalrp.tvguard.launcher.TvAppCatalog { *; }
-keep class com.universalrp.tvguard.overlay.OverlaySampler { *; }
-keep class com.universalrp.tvguard.overlay.StatusOverlayServiceKt { *; }
-keep class com.universalrp.tvguard.care.DownloadsPreview { *; }
-keep class com.universalrp.tvguard.ui.ApkScanner { *; }
-keep class com.universalrp.tvguard.ui.TvRecentAppsKt { *; }
-keep class com.universalrp.tvguard.web.HubRemote { *; }
-keep class com.universalrp.tvguard.web.HubShell { *; }
-keep class com.universalrp.tvguard.web.LocalWebTransferServer { *; }

# Same family, proven for App Disabler 2026-12-22 (runs
# 51102104785/51104668254) and for TV Guard 2026-12-29 (signed
# candidate run 52563760068 died on androidx.collection
# mutableIntObjectMapOf): applymapping rewrites test references
# to candidate-obfuscated names, but members the app itself does
# not use shrink away. lifecycle/savedstate ride along because
# createAndroidComposeRule drives the activity through exactly
# those trees; the concurrent trees are the ListenableFuture
# bridge compose-test code resolves. Mirrors the complete proven
# set in appdisabler/app/proguard-rules.pro - adding one tree per
# candidate run just burns a run per tree.
-keep class androidx.collection.** { *; }
-keep class androidx.lifecycle.** { *; }
-keep class androidx.savedstate.** { *; }
-keep class com.google.common.util.concurrent.** { *; }
-keep class androidx.concurrent.** { *; }

# TvRemoteFocusTest reads activity.homeRequestId directly, so
# MainActivity's members must keep their real names in the
# candidate (proven 2026-12-29, signed candidate run 52566029894:
# NoSuchMethodError getHomeRequestId()I on MainActivity - the
# class name survived via the manifest, the member did not).
-keep class com.universalrp.tvguard.ui.MainActivity { *; }
