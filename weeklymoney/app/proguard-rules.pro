# Weekly Money (Kadai Kanakku) R8 rules - deliberately narrow, same
# precedent as kurippu/app/proguard-rules.pro,
# voicenotes/proguard-rules.pro, launcher/proguard-rules.pro,
# announcer/proguard-rules.pro, podcast/proguard-rules.pro,
# tamilanstore/proguard-rules.pro, expensetracker/proguard-rules.pro,
# radio/proguard-rules.pro, equalizer/proguard-rules.pro,
# dailyvault/proguard-rules.pro and filemanager/app/proguard-rules.pro.
#
# Standalone Compose app: activities are manifest-referenced, and
# AndroidX/Compose publish their own consumer rules. Surveyed when
# minify was enabled: no reflection, resource-by-name lookup
# (getIdentifier), JNI, serialization or ServiceLoader surface in the
# app sources (the sample-build fixtures are read as files/assets, not
# reflected classes). Add a rule only when a minified-release
# regression is proven; crash stack traces can be retraced with the
# mapping.txt that R8 emits next to the release APK.
