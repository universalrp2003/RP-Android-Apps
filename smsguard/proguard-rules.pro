# SMS Guard R8 rules - deliberately narrow, same precedent as
# kurippu/app/proguard-rules.pro, voicenotes/proguard-rules.pro,
# launcher/proguard-rules.pro, announcer/proguard-rules.pro,
# podcast/proguard-rules.pro, tamilanstore/proguard-rules.pro,
# expensetracker/proguard-rules.pro, radio/proguard-rules.pro,
# equalizer/proguard-rules.pro, dailyvault/proguard-rules.pro,
# filemanager/app/proguard-rules.pro, weeklymoney/app/proguard-rules.pro,
# appdisabler/app/proguard-rules.pro and tvguard/app/proguard-rules.pro.
#
# Activities, SMS/role receivers and services are manifest-referenced,
# WorkManager workers are covered by WorkManager's own consumer rules
# (incl. worker instantiation), and OkHttp/AndroidX/Compose/:shared/
# :shared-voice publish consumer rules or are plain Kotlin. Surveyed
# when minify was enabled: no reflection, resource-by-name lookup
# (getIdentifier), JNI, serialization or ServiceLoader surface in the
# app or shared sources. Add a rule only when a minified-release
# regression is proven; crash stack traces can be retraced with the
# mapping.txt that R8 emits next to the release APK.
