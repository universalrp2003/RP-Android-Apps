# DailyVault R8 rules - deliberately narrow, same precedent as
# kurippu/app/proguard-rules.pro, voicenotes/proguard-rules.pro,
# launcher/proguard-rules.pro, announcer/proguard-rules.pro,
# podcast/proguard-rules.pro, tamilanstore/proguard-rules.pro,
# expensetracker/proguard-rules.pro, radio/proguard-rules.pro and
# equalizer/proguard-rules.pro.
#
# Activities/services are manifest-referenced, vault crypto is
# framework javax.crypto + AndroidKeyStore (no bundled native code),
# and every library this app uses (AndroidX, Compose, :shared)
# publishes its own consumer rules or is plain Kotlin. Surveyed when
# minify was enabled: no reflection, resource-by-name lookup
# (getIdentifier), JNI, serialization or ServiceLoader surface in the
# app or :shared sources. Add a rule only when a minified-release
# regression is proven; crash stack traces can be retraced with the
# mapping.txt that R8 emits next to the release APK.
