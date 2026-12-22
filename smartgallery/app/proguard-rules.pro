# Smart Gallery R8 rules - deliberately narrow, same precedent as
# kurippu/app/proguard-rules.pro, voicenotes/proguard-rules.pro,
# launcher/proguard-rules.pro, announcer/proguard-rules.pro,
# podcast/proguard-rules.pro, tamilanstore/proguard-rules.pro,
# expensetracker/proguard-rules.pro, radio/proguard-rules.pro,
# equalizer/proguard-rules.pro, dailyvault/proguard-rules.pro,
# filemanager/app/proguard-rules.pro,
# weeklymoney/app/proguard-rules.pro, appdisabler/app/proguard-rules.pro,
# tvguard/app/proguard-rules.pro, smsguard/proguard-rules.pro,
# oorarivippu/proguard-rules.pro, vasanthi/proguard-rules.pro,
# cleaner/proguard-rules.pro, vocalremover/proguard-rules.pro and
# animalvoice/app/proguard-rules.pro.
#
# Media3 (transformer/effect, used through the direct Builder API in
# Video.kt), Coil, Biometric and the AndroidX libraries all publish
# consumer rules covering their internal glue; activities are
# manifest-referenced. The offline-OCR assets are generated at build
# time and are not code, so minification cannot affect them. Surveyed
# when minify was enabled: no reflection, resource-by-name lookup
# (getIdentifier), JNI, serialization or ServiceLoader surface in the
# app sources. Add a rule only when a minified-release regression is
# proven; crash stack traces can be retraced with the mapping.txt
# that R8 emits next to the release APK.
# smartgallery-candidate.yml assembles the release.
