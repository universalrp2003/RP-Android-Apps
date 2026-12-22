# Vasanthi AI R8 rules - deliberately narrow, same precedent as
# kurippu/app/proguard-rules.pro, voicenotes/proguard-rules.pro,
# launcher/proguard-rules.pro, announcer/proguard-rules.pro,
# podcast/proguard-rules.pro, tamilanstore/proguard-rules.pro,
# expensetracker/proguard-rules.pro, radio/proguard-rules.pro,
# equalizer/proguard-rules.pro, dailyvault/proguard-rules.pro,
# filemanager/app/proguard-rules.pro,
# weeklymoney/app/proguard-rules.pro, appdisabler/app/proguard-rules.pro,
# tvguard/app/proguard-rules.pro, smsguard/proguard-rules.pro and
# oorarivippu/proguard-rules.pro.
#
# The ML surface is direct-API only: TensorFlow Lite's Interpreter is
# constructed directly over the bundled YAMNet model (assets are not
# touched by resource shrinking), with no reflective delegate loading,
# and ML Kit Translate is used via Translation.getClient. Both
# libraries ship consumer rules covering their JNI/GMS glue.
# Activities/services are manifest-referenced; AndroidX/Compose/:shared
# publish consumer rules or are plain Kotlin. Surveyed when minify was
# enabled: no reflection, resource-by-name lookup (getIdentifier), JNI
# in app code, serialization or ServiceLoader surface in the app or
# shared sources. Add a rule only when a minified-release regression
# is proven; crash stack traces can be retraced with the mapping.txt
# that R8 emits next to the release APK.
