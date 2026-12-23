# CleanSweep androidTest R8 rules (releaseAndroidTest minification).
#
# One proven build-time need: androidx.test references error-prone's
# CanIgnoreReturnValue annotation, which is not bundled, and
# minifyReleaseAndroidTestWithR8 fails on it (proven identically on
# main and on the tested-variant branch in liveguard-314 runs
# 51226957943 and 51225594818). Annotation types are not resolved at
# class-load time, so the -dontwarn changes no runtime behavior (same
# situation as the JP2 rule in filemanager/app/proguard-rules.pro and
# the identical rule in appdisabler/app/test-proguard-rules.pro).
# Bundling the real error_prone_annotations jar was tried there and
# rejected: it drags in its own missing references.
#
# The app's own release never references the class (its candidate
# builds clean), so the rule lives here, not in proguard-rules.pro.
#
# Runtime note: AGP applies the app R8 mapping to the androidTest R8
# run, which is what broke App Disabler's emulator instrumentation
# until its app rules gained full keeps (PR #436). CleanSweep's app
# rules stay deliberately narrow (see proguard-rules.pro; the
# Build APK v2.41 DEX gate depends on the current renaming), so that
# wider decision is left to whoever next runs a cleaner emulator
# candidate - it is not preemptively widened here.

-dontwarn com.google.errorprone.annotations.**
