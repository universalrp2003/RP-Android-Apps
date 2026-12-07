#!/usr/bin/env bash
# Exercise the Android 9 shared-storage branch using the real Phone to Phone debug APK.
set -Eeuo pipefail
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?Android SDK required}}"
MANAGER="$SDK/cmdline-tools/latest/bin/sdkmanager"
ADB="$SDK/platform-tools/adb"
WORK="${RUNNER_TEMP:-/tmp}/phone-download-api28"
mkdir -p "$WORK"
[[ -e /dev/kvm ]]
sudo chmod 666 /dev/kvm
"$MANAGER" --install 'system-images;android-28;google_apis;x86_64' > "$WORK/sdk.log" 2>&1
printf 'no\n' | "$SDK/cmdline-tools/latest/bin/avdmanager" create avd --force --name phone-download-api28 \
  --package 'system-images;android-28;google_apis;x86_64' --device pixel_2 > "$WORK/avd.log" 2>&1
"$ADB" kill-server >/dev/null 2>&1 || true
"$SDK/emulator/emulator" -avd phone-download-api28 -port 5554 -accel on -no-window -gpu swiftshader_indirect \
  -no-audio -no-boot-anim -no-snapshot -wipe-data > "$WORK/emulator.log" 2>&1 &
pid=$!
cleanup() { "$ADB" emu kill >/dev/null 2>&1 || true; wait "$pid" 2>/dev/null || true; }
trap cleanup EXIT
timeout 120 "$ADB" wait-for-device
booted=false
for _ in $(seq 1 120); do
  if [[ "$("$ADB" shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]; then booted=true; break; fi
  sleep 2
done
[[ "$booted" == true ]] || { tail -100 "$WORK/emulator.log"; exit 1; }
ROOT="$(cd "$(dirname "$0")" && pwd)"
"$ADB" install -r "$ROOT/app/build/outputs/apk/debug/app-debug.apk"
"$ADB" install -r "$ROOT/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
timeout 180 "$ADB" shell am instrument -w -r -e class com.rpideas.secretmessage.wifitest.PhoneDownloadsNativeTest \
  com.rpideas.phonetophone.debug.test/androidx.test.runner.AndroidJUnitRunner | tee "$WORK/result.log"
grep -q 'OK (3 tests)' "$WORK/result.log" || { echo '::error::Android 9 Downloads test failed'; exit 1; }
