# TV Guard androidTest R8 rules (releaseAndroidTest minification).
#
# One proven build-time need (signed candidate lane, 2026-12-29):
# androidx.test references error-prone's CanIgnoreReturnValue
# annotation, which is not bundled, and
# minifyReleaseAndroidTestWithR8 fails on the missing class.
# Annotation types are not resolved at class-load time, so the
# -dontwarn changes no runtime behavior (same proven rule as
# appdisabler/app/test-proguard-rules.pro). The app's own release
# never references the class, so the rule lives here, not in
# proguard-rules.pro.

-dontwarn com.google.errorprone.annotations.**
