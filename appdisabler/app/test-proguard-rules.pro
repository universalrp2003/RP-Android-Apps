# App Disabler androidTest R8 rules (releaseAndroidTest minification).
#
# Three proven needs, both from the signed-TV candidate's
# minifyReleaseAndroidTestWithR8 + instrumentation run:
#
# 1. androidx.test references error-prone's CanIgnoreReturnValue
#    annotation, which is not bundled - without the -dontwarn the
#    minify task fails (annotation types are not resolved at
#    class-load time, so this changes no runtime behavior; same
#    situation as the JP2 rule in filemanager/app/proguard-rules.pro).
#
# 2. The test-only trees (androidx.test, androidx.compose.ui.test)
#    are loaded reflectively by the instrumentation runner/espresso
#    machinery at runtime; shrinking/renaming them surfaces as
#    NoClassDefFoundError for an obfuscated name during the
#    instrumentation run. Classes shared with the app (compose
#    runtime, AndroidX core) are NOT kept here: AGP aligns those via
#    the app's mapping (-applymapping), and keeping them original in
#    the test APK would diverge the two copies.
#
# 3. -dontshrink: with only (1)+(2) the build passed but
#    instrumentation still died resolving an obfuscated name
#    (NoClassDefFoundError: Lw4/j;) - a class the test R8 run had
#    shrunk away while runtime machinery still loads it. The test
#    APK is a CI-only harness (never shipped), so not shrinking it
#    costs nothing user-facing; renaming still applies and AGP
#    aligns shared classes via the app's -applymapping.
#
# The app's own release never references these classes (its
# candidate built clean since #420 without any of this), so the
# rules live here, not in proguard-rules.pro.

-dontwarn com.google.errorprone.annotations.**
-dontshrink
-keep class androidx.test.** { *; }
-keep class androidx.compose.ui.test.** { *; }
