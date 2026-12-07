#!/usr/bin/env bash
# Exercise the Android 9 shared-storage branch using the real Phone to Phone debug APK.
set -Eeuo pipefail
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?Android SDK required}}"
MANAGER="$SDK/cmdline-tools/latest/bin/sdkmanager"
ADB="$SDK/platform-tools/adb"
ANDROID_USER_HOME="${ANDROID_USER_HOME:-$HOME/.android}"
ANDROID_AVD_HOME="${ANDROID_AVD_HOME:-$ANDROID_USER_HOME/avd}"
unset ANDROID_SDK_HOME ANDROID_EMULATOR_HOME
export ANDROID_USER_HOME ANDROID_AVD_HOME
mkdir -p "$ANDROID_AVD_HOME"
WORK="${RUNNER_TEMP:-/tmp}/phone-download-api28"
mkdir -p "$WORK"
step=setup
on_error() {
  local status=$?
  trap - ERR
  { echo "Android 9 downloads test failed at: $step (exit $status)";
    case "$step" in
      install-image) file="$WORK/sdk.log" ;;
      create-avd) file="$WORK/avd.log" ;;
      boot-emulator) file="$WORK/emulator.log" ;;
      instrumentation) file="$WORK/result.log" ;;
      *) file="" ;;
    esac
    if [[ -n "$file" && -f "$file" ]]; then echo "--- $file ---"; tail -40 "$file" | tail -c 2500; fi
    "$ADB" devices -l 2>&1 || true; } > "$WORK/failure.log"
  if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
    { echo '### Android 9 download test failure'; echo '```'; cat "$WORK/failure.log"; echo '```'; } >> "$GITHUB_STEP_SUMMARY"
  fi
  details="$(tail -c 3000 "$WORK/failure.log")"
  details="${details//'%'/'%25'}"; details="${details//$'\r'/'%0D'}"; details="${details//$'\n'/'%0A'}"
  echo "::error title=Android 9 downloads ($step)::$details"
  exit "$status"
}
trap on_error ERR
[[ -e /dev/kvm ]]
sudo chmod 666 /dev/kvm
step=install-image
"$MANAGER" --install 'system-images;android-28;google_apis;x86_64' > "$WORK/sdk.log" 2>&1
step=create-avd
printf 'no\n' | "$SDK/cmdline-tools/latest/bin/avdmanager" create avd --force --name phone-download-api28 \
  --package 'system-images;android-28;google_apis;x86_64' --device pixel_2 \
  --path "$ANDROID_AVD_HOME/phone-download-api28.avd" > "$WORK/avd.log" 2>&1
"$ADB" kill-server >/dev/null 2>&1 || true
step=boot-emulator
"$SDK/emulator/emulator" -avd phone-download-api28 -port 5554 -accel on -no-window -gpu swiftshader_indirect \
  -no-audio -no-boot-anim -no-snapshot -wipe-data > "$WORK/emulator.log" 2>&1 &
pid=$!
cleanup() { "$ADB" emu kill >/dev/null 2>&1 || true; wait "$pid" 2>/dev/null || true; }
trap cleanup EXIT
sleep 5
kill -0 "$pid" 2>/dev/null || { echo "Emulator exited early" >&2; exit 1; }
timeout 120 "$ADB" wait-for-device
booted=false
for _ in $(seq 1 120); do
  if [[ "$("$ADB" shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]; then booted=true; break; fi
  sleep 2
done
[[ "$booted" == true ]] || { tail -100 "$WORK/emulator.log"; exit 1; }
ROOT="$(cd "$(dirname "$0")" && pwd)"
step=install-apks
"$ADB" install -r "$ROOT/app/build/outputs/apk/debug/app-debug.apk"
"$ADB" install -r "$ROOT/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
# Storage grants alter legacy process groups; each half starts in a fresh app process.
step=instrumentation
"$ADB" shell pm revoke com.rpideas.phonetophone.debug android.permission.WRITE_EXTERNAL_STORAGE
"$ADB" shell pm revoke com.rpideas.phonetophone.debug android.permission.READ_EXTERNAL_STORAGE
"$ADB" shell am force-stop com.rpideas.phonetophone.debug
timeout 180 "$ADB" shell am instrument -w -r \
  -e class 'com.rpideas.secretmessage.wifitest.PhoneDownloadsNativeTest#androidNineRefusesWithoutStoragePermission' \
  com.rpideas.phonetophone.debug.test/androidx.test.runner.AndroidJUnitRunner | tee "$WORK/result.log"
grep -q 'OK (1 test)' "$WORK/result.log"
"$ADB" shell pm grant com.rpideas.phonetophone.debug android.permission.WRITE_EXTERNAL_STORAGE
"$ADB" shell pm grant com.rpideas.phonetophone.debug android.permission.READ_EXTERNAL_STORAGE
"$ADB" shell am force-stop com.rpideas.phonetophone.debug
timeout 180 "$ADB" shell am instrument -w -r \
  -e class 'com.rpideas.secretmessage.wifitest.PhoneDownloadsNativeTest#androidNineCommitsACompleteFileWithStoragePermission' \
  com.rpideas.phonetophone.debug.test/androidx.test.runner.AndroidJUnitRunner | tee "$WORK/result.log"
grep -q 'OK (1 test)' "$WORK/result.log"
