# Voice Engine R8 rules - deliberately narrow, same precedent as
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
# animalvoice/app/proguard-rules.pro and
# smartgallery/app/proguard-rules.pro.
#
# The sherpa-onnx keep protects the Java/JNI boundary: the AAR's
# Java classes (OfflineTts and its config classes, which this app
# constructs directly) declare native methods that libsherpa-onnx-jni
# binds BY NAME via RegisterNatives. Renaming or shrinking that
# surface passes the build and fails engine load on device, so the
# whole com.k2fsa.sherpa.onnx Java API tree is kept verbatim. The
# cost is bounded - unused sherpa recognizer classes stop shrinking,
# but the weight is in the native libraries, which R8 does not touch.
# voiceengine-candidate.yml assembles the release; narrowing this
# keep later needs on-device evidence.
#
# Everything else needs no keeps: activities/services are
# manifest-referenced, AndroidX/Compose/WorkManager/OkHttp publish
# consumer rules, Commons Compress is used through its direct API.
# Surveyed when minify was enabled: no reflection, resource-by-name
# lookup (getIdentifier), JNI in app code (native access is through
# the sherpa keep above), serialization or ServiceLoader surface in
# the app sources. Crash stack traces can be retraced with the
# mapping.txt that R8 emits next to the release APK.

-keep class com.k2fsa.sherpa.onnx.** { *; }
