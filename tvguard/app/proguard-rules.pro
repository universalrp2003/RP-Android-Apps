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
