# App Disabler R8 rules - deliberately narrow, same precedent as
# kurippu/app/proguard-rules.pro, voicenotes/proguard-rules.pro,
# launcher/proguard-rules.pro, announcer/proguard-rules.pro,
# podcast/proguard-rules.pro, tamilanstore/proguard-rules.pro,
# expensetracker/proguard-rules.pro, radio/proguard-rules.pro,
# equalizer/proguard-rules.pro, dailyvault/proguard-rules.pro,
# filemanager/app/proguard-rules.pro and
# weeklymoney/app/proguard-rules.pro.
#
# Everything else needs no keeps: activities/services/providers
# (incl. ShizukuProvider) are manifest-referenced, AndroidX/Compose
# publish consumer rules, and there is no other reflection, JNI,
# serialization or ServiceLoader surface in the app sources.
#
# The one exception is the Shizuku shell path: DisableManager.runShell
# invokes Shizuku's hidden newProcess method BY NAME via
# getDeclaredMethod("newProcess", String[].class, String[].class,
# String.class). R8 cannot see that reflective reference, so without
# this rule it would shrink/rename the method and every shell command
# (i.e. the app's core disable/enable actions) would fail at runtime.

-keepclassmembers class rikka.shizuku.Shizuku {
    java.lang.Process newProcess(java.lang.String[], java.lang.String[], java.lang.String);
}

# androidx.test (androidTest) references error-prone's
# CanIgnoreReturnValue annotation, which is not bundled. Annotation
# types are not resolved at class-load time, so this changes no
# runtime behavior; without it, minifyReleaseAndroidTestWithR8
# (exercised by appdisabler-signed-tv-candidate.yml) fails.
# Same situation as the JP2 rule in filemanager/app/proguard-rules.pro.
-dontwarn com.google.errorprone.annotations.**
