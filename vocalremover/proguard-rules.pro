# Vocal Remover R8 rules - deliberately narrow, same precedent as
# kurippu/app/proguard-rules.pro, voicenotes/proguard-rules.pro,
# launcher/proguard-rules.pro, announcer/proguard-rules.pro,
# podcast/proguard-rules.pro, tamilanstore/proguard-rules.pro,
# expensetracker/proguard-rules.pro, radio/proguard-rules.pro,
# equalizer/proguard-rules.pro, dailyvault/proguard-rules.pro,
# filemanager/app/proguard-rules.pro,
# weeklymoney/app/proguard-rules.pro, appdisabler/app/proguard-rules.pro,
# tvguard/app/proguard-rules.pro, smsguard/proguard-rules.pro,
# oorarivippu/proguard-rules.pro, vasanthi/proguard-rules.pro and
# cleaner/proguard-rules.pro.
#
# The JNA rules below are JNA's own published ProGuard guidance
# (java-native-access/jna, www/FrequentlyAskedQuestions.md), widened
# from com.sun.jna.* to com.sun.jna.** because JNA's internal packages
# also drive the reflective NativeLibrary/Function/Structure machinery
# this app uses to reach libsherpa-onnx-c-api. SherpaUvrEngine's
# Structure subclasses are matched against @Structure.FieldOrder BY
# FIELD NAME and instantiated reflectively at runtime, so their member
# names must survive - hence keeping subclasses of com.sun.jna.**
# wholesale. The size cost (unused JNA subtrees no longer shrink) is
# accepted for the minification debut; narrowing it later needs
# on-device evidence, which CI cannot provide for the native path.
#
# Everything else needs no keeps: activities/services are
# manifest-referenced, AndroidX/Compose/OkHttp/:shared publish
# consumer rules. Surveyed when minify was enabled: no other
# reflection, resource-by-name lookup (getIdentifier), JNI in app
# code (native access is exclusively through the JNA keeps above),
# serialization or ServiceLoader surface in the app or shared sources.
# Build APK's Vocal Remover gate accepts the release-DEX symbols via
# mapping.txt (obfuscation renames them) - see build-apk.yml and the
# cleaner gate for the same pattern. Crash stack traces can be
# retraced with the mapping.txt R8 emits next to the release APK.

-keepattributes *Annotation*
-dontwarn java.awt.*
-keep class com.sun.jna.** { *; }
-keep class * extends com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { public *; }
