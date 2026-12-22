# Animal Voice R8 rules - deliberately narrow, same precedent as
# kurippu/app/proguard-rules.pro, voicenotes/proguard-rules.pro,
# launcher/proguard-rules.pro, announcer/proguard-rules.pro,
# podcast/proguard-rules.pro, tamilanstore/proguard-rules.pro,
# expensetracker/proguard-rules.pro, radio/proguard-rules.pro,
# equalizer/proguard-rules.pro, dailyvault/proguard-rules.pro,
# filemanager/app/proguard-rules.pro,
# weeklymoney/app/proguard-rules.pro, appdisabler/app/proguard-rules.pro,
# tvguard/app/proguard-rules.pro, smsguard/proguard-rules.pro,
# oorarivippu/proguard-rules.pro, vasanthi/proguard-rules.pro,
# cleaner/proguard-rules.pro and vocalremover/proguard-rules.pro.
#
# The TensorFlow Lite keeps below protect the Java/JNI boundary: the
# native runtime binds Java native methods and fields (Interpreter and
# its Options included) BY NAME via RegisterNatives/getFieldID, and
# the Task/support layers (AudioClassifier over the bundled
# yamnet.tflite, plus its metadata extraction) reflect over their own
# API classes. Renaming or shrinking any of that surface breaks
# inference at runtime while leaving the build green, so the whole
# org.tensorflow.lite Java API tree is kept unrenamed. The cost is
# small - TFLite's size is its native libraries, which R8 does not
# touch (models are noCompress assets, likewise untouched by resource
# shrinking). Narrowing this needs on-device evidence, which CI
# cannot provide for the native path.
#
# Everything else needs no keeps: activities are manifest-referenced,
# AndroidX/Compose/:shared publish consumer rules or are plain Kotlin.
# Surveyed when minify was enabled: no reflection, resource-by-name
# lookup (getIdentifier), JNI in app code, serialization or
# ServiceLoader surface in the app or shared sources. Crash stack
# traces can be retraced with the mapping.txt R8 emits next to the
# release APK. animalvoice-candidate.yml assembles the release.

-keep class org.tensorflow.lite.** { *; }

# TFLite support's AutoValue-generated builders (e.g. TensorAudioFormat)
# reference the @AutoValue.Builder annotation type from the
# auto-value-annotations jar, which is compile-time-only and not bundled.
# R8 reports com.google.auto.value.AutoValue$Builder as missing; annotation
# types are not resolved at class-load time, so this changes no runtime
# behavior (same situation as the JP2 decoder rule in
# filemanager/app/proguard-rules.pro).
-dontwarn com.google.auto.value.**
