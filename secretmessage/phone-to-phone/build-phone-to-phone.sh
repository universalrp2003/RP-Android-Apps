#!/usr/bin/env bash
# Builds the separately installed Phone to Phone candidate from shared Secret Message sources.
set -euo pipefail
ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
REPO="$(cd -- "$ROOT/../.." && pwd)"
APP="$ROOT/app"
SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
[[ -n "$SDK_ROOT" ]] || { echo "Android SDK not found." >&2; exit 2; }
AAPT2="$(find "$SDK_ROOT/build-tools" -type f -name aapt2 2>/dev/null | sort -V | tail -n 1 || true)"
[[ -n "$AAPT2" && -x "$AAPT2" ]] || { echo "aapt2 was not found under $SDK_ROOT/build-tools." >&2; exit 2; }

for abi in arm64-v8a armeabi-v7a x86 x86_64; do
  library=libsecretmessage_mls_spike.so
  [[ -s "$REPO/secretmessage/wifi-test/app/src/main/jniLibs/$abi/$library" ]] || {
    echo "Shared JNI library is missing for $abi: $library. Build the Secret Message native libraries first." >&2
    exit 2
  }
done

"$REPO/gradlew" -p "$ROOT" --no-daemon \
  :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:assembleRelease :app:lintDebug
DEBUG="$APP/build/outputs/apk/debug/app-debug.apk"
RELEASE_SIGNED="$APP/build/outputs/apk/release/app-release.apk"
RELEASE_UNSIGNED="$APP/build/outputs/apk/release/app-release-unsigned.apk"
if [[ -s "$RELEASE_SIGNED" ]]; then RELEASE="$RELEASE_SIGNED"; RELEASE_SIGNED_OK=true
else RELEASE="$RELEASE_UNSIGNED"; RELEASE_SIGNED_OK=false; fi
TEST="$APP/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
for apk in "$DEBUG" "$RELEASE" "$TEST"; do [[ -s "$apk" ]] || { echo "Missing output: $apk" >&2; exit 1; }; done

# Read the version from the build file once, so bumping the app cannot leave this script asserting
# last release's numbers. It did exactly that between 1.0.0 and 1.2.0.
VERSION_NAME="$(sed -n 's/^[[:space:]]*versionName = "\(.*\)"/\1/p' "$APP/build.gradle.kts" | tail -n 1)"
VERSION_CODE="$(sed -n 's/^[[:space:]]*versionCode = \([0-9]*\)/\1/p' "$APP/build.gradle.kts" | tail -n 1)"
[[ -n "$VERSION_NAME" && -n "$VERSION_CODE" ]] || { echo "Could not read the version from app/build.gradle.kts." >&2; exit 2; }
echo "Building Phone to Phone $VERSION_NAME ($VERSION_CODE)"

check_package() {
  local apk="$1" expected="$2" label="$3" version="$4" code="$5" kind="$6" badging
  badging="$("$AAPT2" dump badging "$apk")"
  grep -Fq "package: name='$expected' versionCode='$code' versionName='$version'" <<<"$badging" || {
    echo "Unexpected package/version in $apk: $(head -n 1 <<<"$badging")" >&2
    exit 1
  }
  # aapt2 versions use either sdkVersion or minSdkVersion for this same field.
  grep -Eiq "^(min)?sdkversion:[[:space:]]*'29'$" <<<"$badging" || {
    echo "Phone to Phone must require Android 10 (API 29) in $apk." >&2
    grep -i 'sdkversion:' <<<"$badging" >&2 || true
    exit 1
  }
  if grep -Eq "uses-permission:[[:space:]]*(name=)?'android.permission.(READ|WRITE)_EXTERNAL_STORAGE'" <<<"$badging"; then
    echo "Unexpected legacy storage permission in $apk." >&2; exit 1
  fi
  grep -Fq "application-label:'$label'" <<<"$badging" || { echo "Unexpected app label in $apk." >&2; exit 1; }
  # From 1.1.0 the app does request CAMERA, for video calls the owner asked for. The invariant that
  # still matters is that the hardware is optional, so a TV or a camera-less device can install it.
  if grep -Fq "uses-feature: name='android.hardware.camera'" <<<"$badging" &&
     grep -Fq "uses-feature: name='android.hardware.camera' required='true'" <<<"$badging"; then
    echo "Phone to Phone requires camera hardware in $apk; it must stay optional." >&2
    exit 1
  fi
  python3 - "$apk" "$kind" <<'PY'
import sys, zipfile
apk, kind = sys.argv[1:3]
# Debug keeps every ABI so the x86_64 CI emulator can load the native libraries; release is
# ARM-only (abiFilters in app/build.gradle.kts) and must not carry x86/x86_64 libraries.
abis = ("arm64-v8a", "armeabi-v7a") if kind == "release" else ("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
expected = {f"lib/{abi}/{name}" for abi in abis for name in ("libsecretmessage_mls_spike.so", "libjingle_peerconnection_so.so")}
with zipfile.ZipFile(apk) as z:
    names = set(z.namelist())
    missing = sorted(expected - set(z.namelist()))
if missing:
    raise SystemExit(f"{apk} lacks shared native libraries: " + ", ".join(missing))
if kind == "release":
    stray = sorted(n for n in names if n.startswith(("lib/x86/", "lib/x86_64/")))
    if stray:
        raise SystemExit(f"{apk} is a release APK but carries non-ARM native libraries: " + ", ".join(stray))
PY
}
check_package "$DEBUG" com.rpideas.phonetophone.debug "Phone to Phone" "$VERSION_NAME-debug" "$VERSION_CODE" debug
check_package "$RELEASE" com.rpideas.phonetophone "Phone to Phone" "$VERSION_NAME" "$VERSION_CODE" release
if [[ "$RELEASE_SIGNED_OK" == true ]]; then
  APKSIGNER="$(find "$SDK_ROOT/build-tools" -type f -name apksigner 2>/dev/null | sort -V | tail -n 1 || true)"
  [[ -n "$APKSIGNER" && -x "$APKSIGNER" ]] || { echo "apksigner was not found under $SDK_ROOT/build-tools." >&2; exit 2; }
  SIGNATURE="$("$APKSIGNER" verify --print-certs "$RELEASE")"
  FINGERPRINT="$(sed -n 's/.*certificate SHA-256 digest:[[:space:]]*//p' <<<"$SIGNATURE" | tr -d ' :\r' | tr 'A-F' 'a-f' | sort -u)"
  [[ "$FINGERPRINT" == 7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d ]] || {
    echo "Phone to Phone release APK signer does not match the pinned RP Ideas signer: $FINGERPRINT" >&2
    exit 1
  }
  echo "Phone to Phone release candidate signer SHA-256: $FINGERPRINT"
fi

echo "Phone to Phone debug APK: $DEBUG"
echo "Phone to Phone release candidate APK: $RELEASE (signed=$RELEASE_SIGNED_OK)"
echo "Phone to Phone instrumentation APK: $TEST"
if [[ -n "${GITHUB_OUTPUT:-}" ]]; then
  {
    echo "debug_apk=$DEBUG"
    echo "release_apk=$RELEASE"
    echo "release_signed=$RELEASE_SIGNED_OK"
    echo "test_apk=$TEST"
    echo "version=$VERSION_NAME"
  } >> "$GITHUB_OUTPUT"
fi
