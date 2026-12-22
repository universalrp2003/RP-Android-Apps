# Speech Engine R8 rules - deliberately narrow, same precedent as
# kurippu/app/proguard-rules.pro, voicenotes/proguard-rules.pro,
# launcher/proguard-rules.pro, announcer/proguard-rules.pro,
# podcast/proguard-rules.pro, tamilanstore/proguard-rules.pro,
# expensetracker/proguard-rules.pro, radio/proguard-rules.pro,
# equalizer/proguard-rules.pro, dailyvault/proguard-rules.pro,
# filemanager/app/proguard-rules.pro,
# weeklymoney/app/proguard-rules.pro, appdisabler/app/proguard-rules.pro,
# tvguard/app/proguard-rules.pro, smsguard/proguard-rules.pro,
# oorarivippu/proguard-rules.pro, vasanthi/proguard-rules.pro,
# cleaner/proguard-rules.pro, vocalremover/proguard-rules.pro,
# animalvoice/app/proguard-rules.pro,
# smartgallery/app/proguard-rules.pro and voiceengine/proguard-rules.pro.
#
# The sherpa-onnx keep protects the Java/JNI boundary: the AAR's Java
# classes (OfflineRecognizer and its config classes, constructed
# directly by this app) declare native methods that
# libsherpa-onnx-jni binds BY NAME via RegisterNatives. Renaming or
# shrinking that surface passes the build and fails engine load on
# device, so the whole com.k2fsa.sherpa.onnx Java API tree is kept
# verbatim (same rule as voiceengine/proguard-rules.pro). The cost is
# bounded - the weight is in the native libraries, which R8 does not
# touch. speechengine-candidate.yml assembles the release; narrowing
# this keep later needs on-device evidence.
#
# Everything else needs no keeps: the only other dependency is JUnit
# (test-only) and the activity is manifest-referenced. Surveyed when
# minify was enabled: no reflection, resource-by-name lookup
# (getIdentifier), JNI in app code (native access is through the
# sherpa keep above), serialization or ServiceLoader surface in the
# app sources. Crash stack traces can be retraced with the
# mapping.txt that R8 emits next to the release APK.

-keep class com.k2fsa.sherpa.onnx.** { *; }
