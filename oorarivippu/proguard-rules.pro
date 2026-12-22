# Oor Arivippu R8 rules - deliberately narrow, same precedent as
# kurippu/app/proguard-rules.pro, voicenotes/proguard-rules.pro,
# launcher/proguard-rules.pro, announcer/proguard-rules.pro,
# podcast/proguard-rules.pro, tamilanstore/proguard-rules.pro,
# expensetracker/proguard-rules.pro, radio/proguard-rules.pro,
# equalizer/proguard-rules.pro, dailyvault/proguard-rules.pro,
# filemanager/app/proguard-rules.pro,
# weeklymoney/app/proguard-rules.pro, appdisabler/app/proguard-rules.pro,
# tvguard/app/proguard-rules.pro and smsguard/proguard-rules.pro.
#
# Activities/services/receivers are manifest-referenced, and every
# library this app uses (AndroidX, Compose, OkHttp, Play services
# location, :shared, :shared-voice) publishes its own consumer rules
# or is plain Kotlin. Surveyed when minify was enabled: no reflection,
# resource-by-name lookup (getIdentifier), JNI, serialization or
# ServiceLoader surface in the app or shared sources. Add a rule only
# when a minified-release regression is proven; crash stack traces can
# be retraced with the mapping.txt that R8 emits next to the release APK.
