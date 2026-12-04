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
  for library in libsecretmessage_mls_spike.so libjingle_peerconnection_so.so; do
    [[ -s "$REPO/secretmessage/wifi-test/app/src/main/jniLibs/$abi/$library" ]] || {
      echo "Shared JNI library is missing for $abi: $library. Build the Secret Message native libraries first." >&2
      exit 2
    }
  done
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

check_package() {
  local apk="$1" expected="$2" label="$3" version="$4" badging
  badging="$("$AAPT2" dump badging "$apk")"
  grep -Fq "package: name='$expected' versionCode='1' versionName='$version'" <<<"$badging" || {
    echo "Unexpected package/version in $apk: $(head -n 1 <<<"$badging")" >&2
    exit 1
  }
  grep -Fq "application-label:'$label'" <<<"$badging" || { echo "Unexpected app label in $apk." >&2; exit 1; }
  if grep -Fq "uses-permission: name='android.permission.CAMERA'" <<<"$badging"; then
    echo "Phone to Phone unexpectedly requests CAMERA in $apk." >&2
    exit 1
  fi
  python3 - "$apk" <<'PY'
import sys, zipfile
apk = sys.argv[1]
abis = ("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
expected = {f"lib/{abi}/{name}" for abi in abis for name in ("libsecretmessage_mls_spike.so", "libjingle_peerconnection_so.so")}
with zipfile.ZipFile(apk) as z:
    missing = sorted(expected - set(z.namelist()))
if missing:
    raise SystemExit(f"{apk} lacks shared native libraries: " + ", ".join(missing))
PY
}
check_package "$DEBUG" com.rpideas.phonetophone.debug "Phone to Phone" "1.0.0-debug"
check_package "$RELEASE" com.rpideas.phonetophone "Phone to Phone" "1.0.0"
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
    echo "version=1.0.0"
  } >> "$GITHUB_OUTPUT"
fi
