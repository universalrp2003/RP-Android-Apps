# Launcher R8 rules - deliberately narrow, same precedent as
# kurippu/app/proguard-rules.pro and voicenotes/proguard-rules.pro.
#
# The home Activity and FileProvider are manifest-referenced, and every
# library this app uses (AndroidX, Compose, :shared) either publishes its
# own consumer rules or is plain Kotlin with no reflection, JNI,
# serialization or ServiceLoader surface (verified by grep across
# launcher and :shared sources when minify was enabled), so no keeps are
# needed today. Add a rule only when a minified-release regression is
# proven; crash stack traces can be retraced with the mapping.txt that
# R8 emits next to the release APK.
