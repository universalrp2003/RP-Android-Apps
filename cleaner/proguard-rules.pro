# CleanSweep R8 rules - deliberately narrow, same precedent as
# kurippu/app/proguard-rules.pro, voicenotes/proguard-rules.pro,
# launcher/proguard-rules.pro, announcer/proguard-rules.pro,
# podcast/proguard-rules.pro, tamilanstore/proguard-rules.pro,
# expensetracker/proguard-rules.pro, radio/proguard-rules.pro,
# equalizer/proguard-rules.pro, dailyvault/proguard-rules.pro,
# filemanager/app/proguard-rules.pro,
# weeklymoney/app/proguard-rules.pro, appdisabler/app/proguard-rules.pro,
# tvguard/app/proguard-rules.pro, smsguard/proguard-rules.pro,
# oorarivippu/proguard-rules.pro and vasanthi/proguard-rules.pro.
#
# Activities/services/receivers are manifest-referenced, and every
# library this app uses (AndroidX, Compose, OkHttp, WorkManager,
# Datastore, :shared, :shared-voice) publishes its own consumer rules
# or is plain Kotlin. The only reflective calls in app code target
# framework classes by literal name (android.os.SystemProperties in
# PhoneAgeEstimator; the hidden WifiManager.isWifiApEnabled method in
# UsageStats), which R8 never obfuscates - no keeps needed. There is
# no JNI, serialization or ServiceLoader surface. Add a rule only when
# a minified-release regression is proven; crash stack traces can be
# retraced with the mapping.txt that R8 emits next to the release APK.
#
# Note (build-apk.yml v2.41 gate): R8 renames the policy methods, so their
# readable names no longer appear as strings in the release DEX. The gate
# therefore also accepts each symbol from mapping.txt, which lists the
# kept (not shrunk-away) members R8 emitted - the same "compiled into the
# shipped bytes" proof, adapted to a minified release. The retired-class
# absence checks stay plain greps and pass either way.
