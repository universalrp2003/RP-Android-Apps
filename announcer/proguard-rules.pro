# Announcer R8 rules - deliberately narrow, same precedent as
# kurippu/app/proguard-rules.pro, voicenotes/proguard-rules.pro and
# launcher/proguard-rules.pro.
#
# The launcher Activity is manifest-referenced, and every library this
# app uses (AndroidX, Compose) publishes its own consumer rules, so no
# keeps are needed today. Surveyed when minify was enabled: no
# reflection, JNI, serialization or ServiceLoader surface in the app
# sources. Add a rule only when a minified-release regression is proven;
# crash stack traces can be retraced with the mapping.txt that R8 emits
# next to the release APK.
