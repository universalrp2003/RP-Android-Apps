# App Disabler androidTest R8 rules (releaseAndroidTest minification).
#
# Two proven needs, both from the signed-TV candidate's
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
# The app's own release never references these classes (its
# candidate built clean since #420 without any of this), so the
# rules live here, not in proguard-rules.pro.

-dontwarn com.google.errorprone.annotations.**
-keep class androidx.test.** { *; }
-keep class androidx.compose.ui.test.** { *; }
