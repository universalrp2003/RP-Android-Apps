#!/usr/bin/env bash
# Hosted-emulator smoke test for Secret Message (Internet relay and same Wi-Fi).
#
# It installs the given APK (CI passes the debug APK, because release APKs are ARM-only and cannot
# run on the x86_64 emulator; the signed release APK can still be passed manually on an ARM host) on an
# Android 15 (API 35) emulator and drives the real UI through the accessibility tree: the start
# screen, a chat hosted through the live relay until the relay opens the room, a chat hosted on the
# same Wi-Fi, the identity and loaded MLS engine (its protocol name on screen), settings and About,
# and no crash. One emulator cannot run both phones, so the two-phone chat itself is covered by the
# Rust loopback and relay tests and by device tests. This is not a device test.
set -Eeuo pipefail

APK="${1:?usage: run-wifi-test-on-emulator.sh <apk> [phone-to-phone-debug-apk]}"
PHONE_TO_PHONE_APK="${2:-}"
ACTIVITY="com.rpideas.secretmessage.wifitest.WifiTestActivity"
SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
# The release APK is com.rpideas.secretmessage and the debug APK com.rpideas.secretmessage.debug.
AAPT2_TOOL="$(find "$SDK_ROOT/build-tools" -type f -name aapt2 2>/dev/null | sort -V | tail -n 1 || true)"
PACKAGE="$("$AAPT2_TOOL" dump badging "$APK" 2>/dev/null | sed -n "s/^package: name='\([^']*\)'.*/\1/p" | head -n 1)"
AVD_NAME="${ANDROID_AVD_NAME:-secretmessage-wifi-test-smoke}"
IMAGE="${ANDROID_EMULATOR_IMAGE:-system-images;android-35;google_apis;x86_64}"
ANDROID_USER_HOME="${ANDROID_USER_HOME:-$HOME/.android}"
ANDROID_AVD_HOME="${ANDROID_AVD_HOME:-$ANDROID_USER_HOME/avd}"
unset ANDROID_SDK_HOME ANDROID_EMULATOR_HOME
export ANDROID_USER_HOME ANDROID_AVD_HOME
WORK="${RUNNER_TEMP:-${TMPDIR:-/tmp}}/secretmessage-wifi-test-smoke"
mkdir -p "$WORK"
SCREENSHOTS="$WORK/screenshots"
mkdir -p "$SCREENSHOTS"
EMULATOR_LOG="$WORK/emulator.log"
UI_XML="$WORK/window.xml"
STEP="setup"
echo "::notice title=Emulator step::${STEP}"

emit_failure() {
  local details="$1"
  details+=$'\n--- crash buffer ---\n'
  # Keep the crash reason and top native frames, not only the end of a long stack trace.
  details+="$("${ADB:-adb}" logcat -d -b crash 2>/dev/null | head -n 35 || true)"
  details+=$'\n--- recent log ---\n'
  details+="$("${ADB:-adb}" logcat -d -t 80 2>/dev/null | grep -v -E 'chatty|GnssHAL' | tail -n 50 || true)"
  if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
    { echo "## Wi-Fi test emulator smoke failed at: $STEP"; echo '```text'; printf '%s\n' "$details"; echo '```'; } >> "$GITHUB_STEP_SUMMARY"
  fi
  details="$(printf '%s' "$details" | head -c 3400)"
  details="${details//'%'/'%25'}"
  details="${details//$'\r'/'%0D'}"
  details="${details//$'\n'/'%0A'}"
  echo "::error title=secretmessage-wifi-test-emulator ($STEP)::$details"
}

on_error() {
  local status=$?
  trap - ERR
  emit_failure "Command failed (exit $status): $BASH_COMMAND"
  exit "$status"
}
trap on_error ERR

fail() {
  trap - ERR
  emit_failure "$1"
  exit 1
}

SDK_MANAGER="${ANDROID_SDK_MANAGER:-$(find "$SDK_ROOT/cmdline-tools" -type f -name sdkmanager 2>/dev/null | sort -V | tail -n 1 || true)}"
[[ -x "$SDK_MANAGER" ]] || fail "sdkmanager was not found under $SDK_ROOT/cmdline-tools"
[[ -s "$APK" ]] || fail "APK not found: $APK"
[[ "$PACKAGE" == com.rpideas.secretmessage || "$PACKAGE" == com.rpideas.secretmessage.debug ]] \
  || fail "Unexpected package in $APK: '$PACKAGE'"
if [[ -n "$PHONE_TO_PHONE_APK" ]]; then
  [[ -s "$PHONE_TO_PHONE_APK" ]] || fail "Phone to Phone APK not found: $PHONE_TO_PHONE_APK"
fi
[[ -e /dev/kvm ]] || fail "KVM is unavailable; refusing a slow software-emulated run."
sudo chmod 666 /dev/kvm

STEP="install emulator packages"

echo "::notice title=Emulator step::${STEP}"
yes 2>/dev/null | head -n 100 | "$SDK_MANAGER" --sdk_root="$SDK_ROOT" --licenses >/dev/null 2>&1 || true
"$SDK_MANAGER" --sdk_root="$SDK_ROOT" --install "platform-tools" "platforms;android-35" "emulator" "$IMAGE" > "$WORK/sdkmanager.log" 2>&1 \
  || fail "$(tail -n 40 "$WORK/sdkmanager.log")"
ADB="$SDK_ROOT/platform-tools/adb"
EMULATOR="$SDK_ROOT/emulator/emulator"
AVDMANAGER="$(dirname "$SDK_MANAGER")/avdmanager"

STEP="create AVD"

echo "::notice title=Emulator step::${STEP}"
mkdir -p "$ANDROID_AVD_HOME"
printf 'no\n' | "$AVDMANAGER" create avd --force --name "$AVD_NAME" --package "$IMAGE" --device "pixel_2" \
  --path "$ANDROID_AVD_HOME/$AVD_NAME.avd" > "$WORK/avd.log" 2>&1 || fail "$(cat "$WORK/avd.log")"

STEP="boot emulator"

# A notice per step, so a 30-minute timeout names the step it died in rather than the whole job.
echo "::notice title=Emulator step::${STEP}"
"$ADB" kill-server >/dev/null 2>&1 || true
"$ADB" start-server >/dev/null 2>&1
emulator_pid=""
cleanup() {
  if [[ -n "$emulator_pid" ]]; then
    "$ADB" emu kill >/dev/null 2>&1 || true
    wait "$emulator_pid" 2>/dev/null || true
  fi
}
trap cleanup EXIT
"$EMULATOR" -avd "$AVD_NAME" -port 5554 -accel on -no-window -gpu swiftshader_indirect -no-audio \
  -no-boot-anim -no-snapshot-load -no-snapshot-save -camera-front emulated -camera-back none -wipe-data > "$EMULATOR_LOG" 2>&1 &
emulator_pid=$!
sleep 5
kill -0 "$emulator_pid" 2>/dev/null || fail "Emulator exited early: $(tail -n 60 "$EMULATOR_LOG")"
timeout 120 "$ADB" wait-for-device || fail "ADB did not detect the emulator: $(tail -n 60 "$EMULATOR_LOG")"
booted=false
for _ in $(seq 1 120); do
  if [[ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == "1" ]]; then
    booted=true
    break
  fi
  sleep 2
done
[[ "$booted" == true ]] || fail "Emulator boot timed out: $(tail -n 60 "$EMULATOR_LOG")"
for setting in window_animation_scale transition_animation_scale animator_duration_scale; do
  "$ADB" shell settings put global "$setting" 0
done
"$ADB" shell input keyevent 82 >/dev/null 2>&1 || true
read -r SCREEN_W SCREEN_H < <("$ADB" shell wm size | tr -d '\r' | sed -n 's/^Physical size: \([0-9]*\)x\([0-9]*\)$/\1 \2/p') || true
[[ -n "${SCREEN_W:-}" && -n "${SCREEN_H:-}" ]] || fail "Could not read the emulator display size: $("$ADB" shell wm size 2>&1)"

dump_ui() {
  local attempt
  for attempt in 1 2 3 4 5; do
    # Some uiautomator failures exit zero without writing a file. Never reuse
    # an earlier viewport's XML as evidence for the current assertion.
    if "$ADB" shell rm -f /sdcard/window.xml >/dev/null 2>&1 \
      && timeout 60 "$ADB" shell uiautomator dump /sdcard/window.xml >/dev/null 2>&1 \
      && "$ADB" shell cat /sdcard/window.xml > "$UI_XML" 2>/dev/null \
      && grep -q '<hierarchy' "$UI_XML"; then
      return 0
    fi
    sleep 1
  done
  return 1
}

# Print "x y" for the first node whose attribute equals (or, with "contains", includes) the value.
find_node() {
  python3 - "$UI_XML" "$1" "$2" "${3:-equals}" "$SCREEN_W" "$SCREEN_H" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET

path, attribute, value, mode = sys.argv[1:5]
width, height = map(int, sys.argv[5:7])
for node in ET.parse(path).getroot().iter("node"):
    actual = node.get(attribute, "")
    if actual == value or (mode == "contains" and value in actual):
        match = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", node.get("bounds", ""))
        if match:
            x1, y1, x2, y2 = map(int, match.groups())
            # Compose can retain offscreen/zero-area semantics. They cannot prove
            # visibility or provide a safe tap coordinate; keep searching.
            x1, y1, x2, y2 = max(0, x1), max(0, y1), min(width, x2), min(height, y2)
            if x2 > x1 and y2 > y1:
                print((x1 + x2) // 2, (y1 + y2) // 2)
                sys.exit(0)
sys.exit(1)
PY
}

# Real emulator screenshots, containing only test-created state and no real contacts.
capture_screen() {
  "$ADB" exec-out screencap -p > "$SCREENSHOTS/$1.png"
  [[ -s "$SCREENSHOTS/$1.png" ]] || fail "Could not capture screenshot: $1"
}

app_alive() {
  [[ -n "$("$ADB" shell pidof "$PACKAGE" 2>/dev/null | tr -d '\r')" ]]
}

visible_text() {
  grep -o 'text="[^"]*"' "$UI_XML" 2>/dev/null | head -n 50 | tr '\n' ' '
}

LAUNCHER_RECOVERY_USED=false
wait_for() {
  local attribute="$1" value="$2" mode="${3:-equals}" seconds="${4:-20}" waited=0
  while (( waited < seconds )); do
    app_alive || fail "The app process is not running while waiting for: $value"
    if dump_ui && find_node "$attribute" "$value" "$mode" >/dev/null; then
      return 0
    fi
    # A fresh hosted emulator can leave Pixel Launcher's own startup ANR over the
    # healthy target app. Recover ONLY that system launcher, once, only at startup
    # on a GitHub emulator. Target-app crashes/ANRs and every UI assertion still fail.
    if [[ "$STEP" == "start screen in English, then check Tamil" && "$LAUNCHER_RECOVERY_USED" == false
          && "${CI:-}" == true && "${GITHUB_ACTIONS:-}" == true ]] &&
       [[ "$("$ADB" get-serialno)" == emulator-* ]] &&
       grep -Fq "Pixel Launcher isn't responding" "$UI_XML"; then
      LAUNCHER_RECOVERY_USED=true
      "$ADB" shell am force-stop com.google.android.apps.nexuslauncher
      echo '::notice title=Emulator startup recovery::Closed the system Pixel Launcher ANR; target app remains running and startup assertions are retried.'
    fi
    sleep 1
    waited=$((waited + 1))
  done
  fail "Timed out after ${seconds}s waiting for $attribute '$value'. Visible text: $(visible_text)"
}

# Scroll the connect screen: "down" shows its lower sections, "up" returns to the header.
scroll() {
  local x=$((SCREEN_W / 2)) low=$((SCREEN_H * 3 / 4)) high=$((SCREEN_H / 4))
  if [[ "$1" == down ]]; then
    "$ADB" shell input swipe "$x" "$low" "$x" "$high" 300
  else
    "$ADB" shell input swipe "$x" "$high" "$x" "$low" 300
  fi
  sleep 1
}

# Search either side of the current viewport, including after returning from Guide.
# Do not assume every preceding target leaves the screen above the next target.
# Bound both directions; missing controls and dead app processes still fail.
# The bound is 20 swipes each way because Settings now ends with the full 26-app About
# directory; the read-only metadata note below that list is more than 12 half-screen
# swipes from the About links above it.
scroll_until() {
  local attribute="$1" value="$2" mode="${3:-equals}" direction swipes
  for direction in down up; do
    for ((swipes=0; swipes<=20; swipes++)); do
      app_alive || fail "The app process is not running while looking for: $value"
      if dump_ui && find_node "$attribute" "$value" "$mode" >/dev/null; then
        return 0
      fi
      if (( swipes < 20 )); then
        scroll "$direction"
      fi
    done
  done
  fail "Could not find visible $attribute '$value' after bounded down/up scrolling. Visible text: $(visible_text)"
}

tap() {
  local attribute="$1" value="$2" mode="${3:-equals}" point
  wait_for "$attribute" "$value" "$mode" 15
  point="$(find_node "$attribute" "$value" "$mode")"
  # shellcheck disable=SC2086
  "$ADB" shell input tap $point
  sleep 1
}

STEP="WebRTC native startup and audio-only SDP (no microphone)"

echo "::notice title=Emulator step::${STEP}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DEBUG_APK="$ROOT/app/build/outputs/apk/debug/app-debug.apk"
TEST_APK="$ROOT/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
[[ -s "$DEBUG_APK" && -s "$TEST_APK" ]] || fail "Missing debug app or WebRTC instrumentation APK"
timeout 300 "$ADB" install -r "$DEBUG_APK" > "$WORK/voice-install.log" 2>&1 || fail "$(cat "$WORK/voice-install.log")"
timeout 300 "$ADB" install -r "$TEST_APK" >> "$WORK/voice-install.log" 2>&1 || fail "$(cat "$WORK/voice-install.log")"
timeout 900 "$ADB" shell am instrument -w -r -e class com.rpideas.secretmessage.wifitest.VoiceMediaNativeTest \
  com.rpideas.secretmessage.debug.test/androidx.test.runner.AndroidJUnitRunner > "$WORK/voice-test.log" 2>&1 \
  || fail "$(cat "$WORK/voice-test.log")"
grep -q 'OK (3 tests)' "$WORK/voice-test.log" || fail "$(cat "$WORK/voice-test.log")"

STEP="video camera permission boundary (no camera capture)"

echo "::notice title=Emulator step::${STEP}"
timeout 900 "$ADB" shell am instrument -w -r -e class com.rpideas.secretmessage.wifitest.ForegroundVideoCameraNativeTest \
  com.rpideas.secretmessage.debug.test/androidx.test.runner.AndroidJUnitRunner > "$WORK/video-camera-test.log" 2>&1 \
  || fail "$(cat "$WORK/video-camera-test.log")"
grep -q 'OK (2 tests)' "$WORK/video-camera-test.log" || fail "$(cat "$WORK/video-camera-test.log")"

STEP="native audio and video SDP and local transport without camera capture"

echo "::notice title=Emulator step::${STEP}"
timeout 900 "$ADB" shell am instrument -w -r -e class com.rpideas.secretmessage.wifitest.VideoSdpNativeTest \
  com.rpideas.secretmessage.debug.test/androidx.test.runner.AndroidJUnitRunner > "$WORK/video-sdp-test.log" 2>&1 \
  || fail "$(cat "$WORK/video-sdp-test.log")"
grep -q 'OK (1 test)' "$WORK/video-sdp-test.log" || fail "$(cat "$WORK/video-sdp-test.log")"

STEP="synthetic front-camera start and stop, emulator only"

echo "::notice title=Emulator step::${STEP}"
"$ADB" shell pm grant com.rpideas.secretmessage.debug android.permission.CAMERA \
  || fail "Could not grant debug camera permission"
timeout 120 "$ADB" shell am instrument -w -r -e class com.rpideas.secretmessage.wifitest.VideoCameraCaptureNativeTest \
  com.rpideas.secretmessage.debug.test/androidx.test.runner.AndroidJUnitRunner > "$WORK/video-capture-test.log" 2>&1 \
  || fail "$(cat "$WORK/video-capture-test.log")"
grep -q 'OK (1 test)' "$WORK/video-capture-test.log" || fail "$(cat "$WORK/video-capture-test.log")"

STEP="native video adapter to local peer with synthetic camera"

echo "::notice title=Emulator step::${STEP}"
"$ADB" shell pm grant com.rpideas.secretmessage.debug android.permission.RECORD_AUDIO \
  || fail "Could not grant debug microphone permission"
timeout 180 "$ADB" shell am instrument -w -r -e class com.rpideas.secretmessage.wifitest.VideoMediaIntegrationNativeTest \
  com.rpideas.secretmessage.debug.test/androidx.test.runner.AndroidJUnitRunner > "$WORK/video-integration-test.log" 2>&1 \
  || fail "$(cat "$WORK/video-integration-test.log")"
grep -q 'OK (1 test)' "$WORK/video-integration-test.log" || fail "$(cat "$WORK/video-integration-test.log")"
"$ADB" shell pm revoke com.rpideas.secretmessage.debug android.permission.CAMERA \
  || fail "Could not revoke debug camera permission"

STEP="two native voice coordinators, emulator only"

echo "::notice title=Emulator step::${STEP}"
# First the no-permission smoke above, then temporarily grant the debug app microphone for this
# in-process two-peer integration. Revoking from inside instrumentation can kill its process.
"$ADB" shell pm grant com.rpideas.secretmessage.debug android.permission.RECORD_AUDIO \
  || fail "Could not grant the debug app microphone permission"
# Repeat in fresh instrumentation processes to catch native startup races, not only one lucky run.
for attempt in 1 2 3; do
  STEP="two native voice coordinators, emulator only (attempt $attempt)"
  echo "::notice title=Emulator step::${STEP}"
  log="$WORK/voice-integration-$attempt.log"
  timeout 600 "$ADB" shell am instrument -w -r -e class com.rpideas.secretmessage.wifitest.VoiceCallIntegrationNativeTest \
    com.rpideas.secretmessage.debug.test/androidx.test.runner.AndroidJUnitRunner > "$log" 2>&1 \
    || fail "$(cat "$log")"
  grep -q 'OK (1 test)' "$log" || fail "$(cat "$log")"
done
STEP="incoming voice notification lifecycle, emulator only"
echo "::notice title=Emulator step::${STEP}"
"$ADB" shell pm grant com.rpideas.secretmessage.debug android.permission.POST_NOTIFICATIONS \
  || fail "Could not grant the debug app notification permission"
timeout 900 "$ADB" shell am instrument -w -r -e class com.rpideas.secretmessage.wifitest.VoiceIncomingNotificationTest \
  com.rpideas.secretmessage.debug.test/androidx.test.runner.AndroidJUnitRunner > "$WORK/voice-notification.log" 2>&1 \
  || fail "$(cat "$WORK/voice-notification.log")"
grep -q 'OK (2 tests)' "$WORK/voice-notification.log" || fail "$(cat "$WORK/voice-notification.log")"
STEP="explicit speaker route and cleanup, emulator only"
echo "::notice title=Emulator step::${STEP}"
timeout 900 "$ADB" shell am instrument -w -r -e class com.rpideas.secretmessage.wifitest.VoiceSpeakerRouteNativeTest \
  com.rpideas.secretmessage.debug.test/androidx.test.runner.AndroidJUnitRunner > "$WORK/voice-speaker.log" 2>&1 \
  || fail "$(cat "$WORK/voice-speaker.log")"
grep -q 'OK (1 test)' "$WORK/voice-speaker.log" || fail "$(cat "$WORK/voice-speaker.log")"
STEP="synthetic attachment consent, private cache and document save, emulator only"
echo "::notice title=Emulator step::${STEP}"
timeout 900 "$ADB" shell am instrument -w -r -e class com.rpideas.secretmessage.wifitest.AttachmentUiNativeTest \
  com.rpideas.secretmessage.debug.test/androidx.test.runner.AndroidJUnitRunner > "$WORK/attachment-ui.log" 2>&1 \
  || fail "$(cat "$WORK/attachment-ui.log")"
grep -q 'OK (4 tests)' "$WORK/attachment-ui.log" || fail "$(cat "$WORK/attachment-ui.log")"
STEP="short private voice-note recording, emulator microphone (not an audible or two-phone test)"
echo "::notice title=Emulator step::${STEP}"
timeout 900 "$ADB" shell am instrument -w -r -e class com.rpideas.secretmessage.wifitest.VoiceNoteRecordingNativeTest \
  com.rpideas.secretmessage.debug.test/androidx.test.runner.AndroidJUnitRunner > "$WORK/voice-note-recording.log" 2>&1 \
  || fail "$(cat "$WORK/voice-note-recording.log")"
grep -q 'OK (1 test)' "$WORK/voice-note-recording.log" || fail "$(cat "$WORK/voice-note-recording.log")"
STEP="private voice-note draft cleanup, emulator only (no audio capture)"
echo "::notice title=Emulator step::${STEP}"
timeout 900 "$ADB" shell am instrument -w -r -e class com.rpideas.secretmessage.wifitest.VoiceNoteStorageNativeTest \
  com.rpideas.secretmessage.debug.test/androidx.test.runner.AndroidJUnitRunner > "$WORK/voice-note-storage.log" 2>&1 \
  || fail "$(cat "$WORK/voice-note-storage.log")"
grep -q 'OK (1 test)' "$WORK/voice-note-storage.log" || fail "$(cat "$WORK/voice-note-storage.log")"
STEP="attachment queue Android Keystore and key-loss protection, emulator only"
echo "::notice title=Emulator step::${STEP}"
timeout 900 "$ADB" shell am instrument -w -r -e class com.rpideas.secretmessage.wifitest.AttachmentQueueKeystoreNativeTest \
  com.rpideas.secretmessage.debug.test/androidx.test.runner.AndroidJUnitRunner > "$WORK/attachment-queue-keystore.log" 2>&1 \
  || fail "$(tail -n 80 "$WORK/attachment-queue-keystore.log")"
grep -q 'OK (10 tests)' "$WORK/attachment-queue-keystore.log" || fail "$(tail -n 80 "$WORK/attachment-queue-keystore.log")"
STEP="offline text persistence, peer binding, deletion and corrupted-history guards, emulator only"
echo "::notice title=Emulator step::${STEP}"
timeout 900 "$ADB" shell am instrument -w -r -e class com.rpideas.secretmessage.wifitest.OfflineTextPersistenceNativeTest \
  com.rpideas.secretmessage.debug.test/androidx.test.runner.AndroidJUnitRunner > "$WORK/offline-text-persistence.log" 2>&1 \
  || fail "$(cat "$WORK/offline-text-persistence.log")"
grep -q 'OK (24 tests)' "$WORK/offline-text-persistence.log" || fail "$(cat "$WORK/offline-text-persistence.log")"
STEP="embedded Tamilan keyboard, emulator only"
echo "::notice title=Emulator step::${STEP}"
timeout 900 "$ADB" shell am instrument -w -r -e class com.rpideas.secretmessage.preview.ui.EmbeddedKeyboardNativeTest \
  com.rpideas.secretmessage.debug.test/androidx.test.runner.AndroidJUnitRunner > "$WORK/embedded-keyboard.log" 2>&1 \
  || fail "$(cat "$WORK/embedded-keyboard.log")"
grep -q 'OK (2 tests)' "$WORK/embedded-keyboard.log" || fail "$(cat "$WORK/embedded-keyboard.log")"
STEP="screenshot preference and window privacy, emulator only"
echo "::notice title=Emulator step::${STEP}"
timeout 900 "$ADB" shell am instrument -w -r -e class com.rpideas.secretmessage.wifitest.ScreenshotPrivacyNativeTest \
  com.rpideas.secretmessage.debug.test/androidx.test.runner.AndroidJUnitRunner > "$WORK/screenshot-privacy.log" 2>&1 \
  || fail "$(cat "$WORK/screenshot-privacy.log")"
grep -q 'OK (1 test)' "$WORK/screenshot-privacy.log" || fail "$(cat "$WORK/screenshot-privacy.log")"
"$ADB" shell pm revoke com.rpideas.secretmessage.debug android.permission.RECORD_AUDIO
"$ADB" uninstall com.rpideas.secretmessage.debug.test >/dev/null
"$ADB" uninstall com.rpideas.secretmessage.debug >/dev/null

if [[ -n "$PHONE_TO_PHONE_APK" ]]; then
  STEP="Phone to Phone separate package, brand and invite launcher smoke"
  echo "::notice title=Emulator step::${STEP}"
  PHONE_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../phone-to-phone" && pwd)"
  PHONE_TEST_APK="$PHONE_ROOT/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
  [[ -s "$PHONE_TEST_APK" ]] || fail "Missing Phone to Phone instrumentation APK"
  "$ADB" install -r "$PHONE_TO_PHONE_APK" > "$WORK/phone-to-phone-install.log" 2>&1 \
    || fail "$(cat "$WORK/phone-to-phone-install.log")"
  "$ADB" install -r "$PHONE_TEST_APK" >> "$WORK/phone-to-phone-install.log" 2>&1 \
    || fail "$(cat "$WORK/phone-to-phone-install.log")"
  # Count the tests the class actually declares instead of pinning a literal. This said
  # "OK (1 test)" while the class had two, so a fully green run still failed the step — and adding a
  # test to the class would have broken it again.
  BRAND_TEST_FILE="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)/phone-to-phone/app/src/androidTest/java/com/rpideas/secretmessage/wifitest/PhoneToPhoneBrandNativeTest.kt"
  BRAND_TESTS="$(grep -c '^\s*@Test' "$BRAND_TEST_FILE")"
  [[ "$BRAND_TESTS" -gt 0 ]] || fail "Could not count Phone to Phone brand tests in $BRAND_TEST_FILE"
  timeout 120 "$ADB" shell am instrument -w -r \
    -e class com.rpideas.secretmessage.wifitest.PhoneToPhoneBrandNativeTest \
    com.rpideas.phonetophone.debug.test/androidx.test.runner.AndroidJUnitRunner \
    > "$WORK/phone-to-phone-brand-test.log" 2>&1 \
    || fail "$(cat "$WORK/phone-to-phone-brand-test.log")"
  grep -q "OK ($BRAND_TESTS test" "$WORK/phone-to-phone-brand-test.log" \
    || fail "$(cat "$WORK/phone-to-phone-brand-test.log")"
  STEP="Phone to Phone public download commit, recovery and verification"
  timeout 120 "$ADB" shell am instrument -w -r \
    -e class com.rpideas.secretmessage.wifitest.PhoneDownloadsNativeTest \
    com.rpideas.phonetophone.debug.test/androidx.test.runner.AndroidJUnitRunner \
    > "$WORK/phone-downloads-test.log" 2>&1 \
    || fail "$(cat "$WORK/phone-downloads-test.log")"
  grep -q 'OK (4 tests)' "$WORK/phone-downloads-test.log" || fail "$(cat "$WORK/phone-downloads-test.log")"
  "$ADB" uninstall com.rpideas.phonetophone.debug.test >/dev/null
  "$ADB" uninstall com.rpideas.phonetophone.debug >/dev/null
fi

STEP="install and launch"

echo "::notice title=Emulator step::${STEP}"
timeout 300 "$ADB" install -r "$APK" > "$WORK/install.log" 2>&1 || fail "$(cat "$WORK/install.log")"
# Grant the notification permission up front so its system dialog does not cover the screen.
"$ADB" shell pm grant "$PACKAGE" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
"$ADB" logcat -c
"$ADB" shell am start -W -n "$PACKAGE/$ACTIVITY" > "$WORK/start.log" 2>&1 || fail "$(cat "$WORK/start.log")"

STEP="start screen in English, then check Tamil"

echo "::notice title=Emulator step::${STEP}"
# New installs default to English; the language control still supports Tamil.
wait_for text "No remembered phones yet." contains 40
tap content-desc "Settings"
scroll_until text "தமிழ்"
tap text "தமிழ்"
# Switching language rebuilds the page and keeps its scroll position, so the section heading this
# proves the switch by can be above the viewport. Scroll for it, exactly as the English case does.
scroll_until text "மொழி" equals
scroll_until text "English"
tap text "English"
"$ADB" shell input keyevent 4
sleep 1
wait_for text "No remembered phones yet." contains 20
tap content-desc "Calls"
# The calling notes are behind a drop-down now (report 11 moved them off the page), so the
# walk-through opens it and reads the sentence, exactly as a person would.
tap content-desc "How calling and status work"
wait_for text "A call first connects a verified chat; the other phone must answer both requests."
tap content-desc "How calling and status work"
tap content-desc "Chats"
tap content-desc "New chat"
wait_for text "Start or join a chat" equals 20
wait_for text "End-to-end encrypted"
# The invitation page retains the security disclosure even on a short viewport.
scroll_until text "Not independently security-reviewed" contains
scroll up

STEP="host a chat through the Internet relay and stop waiting"

echo "::notice title=Emulator step::${STEP}"
tap text "Start a chat"
wait_for text "Waiting for the other phone (up to 3 minutes)" equals 40
wait_for text "secretmessage://chat?relay=" contains 10
# The emulator reached the deployed relay over TLS (OkHttp WebSocket) and the relay opened the room.
wait_for text "Connected to the relay" contains 45
wait_for text "Share invite"
tap text "Stop waiting"
wait_for text "You stopped waiting for the other phone." equals 20

STEP="host a chat on the same Wi-Fi and stop waiting"

echo "::notice title=Emulator step::${STEP}"
scroll down
tap text "Start on the same Wi-Fi, without the relay"
scroll up
wait_for text "secretmessage://chat?host=" contains 20
wait_for text "Same Wi-Fi only" contains 10
tap text "Stop waiting"
wait_for text "You stopped waiting for the other phone." equals 20
wait_for text "Start a chat"
scroll up

STEP="settings"

echo "::notice title=Emulator step::${STEP}"
tap content-desc "Settings"
# There is one timer now, and the settings screen says so. The 60–300 second slider that used to
# own this wording was removed on the owner's instruction, so this asserts the live screen instead.
wait_for text "How long each message lasts"
wait_for text "This is the only timer" contains
scroll_until content-desc "Allow screenshots"
wait_for text "Off: screen capture is blocked"
tap content-desc "Allow screenshots"
wait_for text "Allow screen capture?"
tap text "Allow screenshots"
wait_for text "On while the app is unlocked"
tap content-desc "Allow screenshots"
wait_for text "Off: screen capture is blocked"
scroll_until text "About Secret Message"
scroll_until text "has not been independently security-reviewed" contains

STEP="app settings (1.1.0): ready for chats, this phone, guide and About"

echo "::notice title=Emulator step::${STEP}"
scroll_until text "Ready for chats"
scroll_until text "Remembered phones can call this phone"
# Hosting created this install's identity, stored encrypted under an Android Keystore key.
scroll_until text "key stored encrypted with an Android Keystore key" contains
# This phone's section names the loaded MLS engine and the session protocol (from the native library).
scroll_until text "secretmessage-wifi-chat/1" contains
scroll_until text "Copy connection report"
scroll_until text "Reset this phone's key"
scroll_until text "Open the guide"
tap text "Open the guide"
wait_for text "1. Start a chat with a new phone" equals 15
"$ADB" shell input keyevent 4
sleep 1
# About explains the read-only release-metadata check and offers the official website in a browser;
# the app never downloads or installs APKs. Keep the smoke test aligned with the current UI.
scroll_until text "Source code — InternetRadio"
scroll_until text "A read-only check fetches public release metadata" contains
wait_for text "The official website opens in your browser." contains
wait_for text "This app never downloads or installs APKs." contains
scroll_until text "Open official website"
scroll_until text "Do not bypass an Android security warning." contains
# About remains part of Settings; a single Back press returns to the phone list.
"$ADB" shell input keyevent 4
sleep 1
wait_for content-desc "New chat"

STEP="calculator mode setup and launcher replacement"

echo "::notice title=Emulator step::${STEP}"
tap content-desc "Settings"
scroll_until content-desc "Calculator mode"
tap content-desc "Calculator mode"
wait_for text "Set calculator PIN"
tap text "PIN"
"$ADB" shell input text 135790
tap text "Confirm PIN"
"$ADB" shell input text 135790
"$ADB" shell input keyevent 4
sleep 1
tap text "Enable"
wait_for content-desc "Calculator mode" equals 20
# Check the actual Android launcher resolution, not only the setting's UI state.
launcher="$("$ADB" shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER "$PACKAGE" | tr -d '\r')"
[[ "$launcher" == *CalculatorLauncher* ]] || fail "Calculator launcher is not active: $launcher"
# The explicit activity route is also gated, not just the calculator launcher alias.
"$ADB" shell input keyevent 3
"$ADB" shell am force-stop "$PACKAGE"
"$ADB" shell am start -W -n "$PACKAGE/$ACTIVITY" > "$WORK/calculator-start.log" 2>&1
STEP="calculator arithmetic, wrong PIN, correct PIN"
echo "::notice title=Emulator step::${STEP}"
wait_for text "AC" equals 30
wait_for text "0" equals 10
tap text "1"
tap text "0"
wait_for content-desc "Result 10" equals 10
tap text "AC"
tap text "1"
tap text "+"
tap text "2"
tap text "="
wait_for content-desc "Result 3" equals 10
tap text "AC"
for digit in 1 1 1 1 1 1; do tap text "$digit"; done
tap text "="
wait_for text "AC"
tap text "AC"
for digit in 1 3 5 7 9 0; do tap text "$digit"; done
tap text "="
wait_for content-desc "New chat" equals 30
tap content-desc "New chat"
wait_for text "Start a chat" equals 20
# Check the ongoing notification emitted by the real foreground service while a chat is starting.
tap text "Start a chat"
wait_for text "Waiting for the other phone (up to 3 minutes)" equals 40
"$ADB" shell dumpsys notification --noredact > "$WORK/calculator-notifications.txt"
grep -Fq "Background connection active" "$WORK/calculator-notifications.txt" || fail "Generic background notification was not observed."
tap text "Stop waiting"
wait_for text "You stopped waiting for the other phone." equals 20
STEP="disable calculator mode"
echo "::notice title=Emulator step::${STEP}"
tap content-desc "Settings"
scroll_until content-desc "Calculator mode"
tap content-desc "Calculator mode"
launcher="$("$ADB" shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER "$PACKAGE" | tr -d '\r')"
[[ "$launcher" == *SecretMessageLauncher* ]] || fail "Secret Message launcher was not restored: $launcher"
"$ADB" shell input keyevent 3
"$ADB" shell am force-stop "$PACKAGE"
"$ADB" shell am start -W -n "$PACKAGE/$ACTIVITY" > "$WORK/normal-start.log" 2>&1
wait_for content-desc "New chat" equals 30

STEP="crash check"

echo "::notice title=Emulator step::${STEP}"
app_alive || fail "The app exited during the smoke test"
if "$ADB" logcat -d -b crash 2>/dev/null | grep -q "$PACKAGE"; then
  fail "The crash buffer contains an entry for $PACKAGE"
fi
# Screen captures use the debug APK on an emulator only; signed release retains FLAG_SECURE.
# All content is fresh synthetic data. The extra is accepted only by debug builds on emulator.
STEP="capture synthetic interface screenshots"
echo "::notice title=Emulator step::${STEP}"
timeout 300 "$ADB" install -r "$DEBUG_APK" > "$WORK/screenshot-install.log" 2>&1 || fail "$(cat "$WORK/screenshot-install.log")"
PACKAGE=com.rpideas.secretmessage.debug
# Toggling readiness requests notification permission; do not let the OS dialog cover screenshots.
"$ADB" shell pm grant "$PACKAGE" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
"$ADB" shell am start -W -n "$PACKAGE/$ACTIVITY" --ez com.rpideas.secretmessage.TEST_SCREENSHOTS true > "$WORK/screenshot-start.log" 2>&1
wait_for text "No remembered phones yet." contains 40
capture_screen "01-home"
tap content-desc "New chat"
wait_for text "Start or join a chat"
capture_screen "01b-invitations"
"$ADB" shell input keyevent 4
sleep 1
tap content-desc "Settings"
scroll_until content-desc "Ready for chats"
capture_screen "02-ready-on"
tap content-desc "Ready for chats"
wait_for text "Off: remembered phones see this phone as not reachable." equals 10
capture_screen "03-ready-off"
tap content-desc "Ready for chats"
scroll_until content-desc "Calculator mode"
capture_screen "04-calculator-mode-off"
tap content-desc "Calculator mode"
wait_for text "Set calculator PIN"
tap text "PIN"
"$ADB" shell input text 135790
tap text "Confirm PIN"
"$ADB" shell input text 135790
"$ADB" shell input keyevent 4
sleep 1
tap text "Enable"
wait_for content-desc "Calculator mode" equals 20
capture_screen "05-calculator-mode-on"
"$ADB" shell input keyevent 3
"$ADB" shell am force-stop "$PACKAGE"
"$ADB" shell am start -W -n "$PACKAGE/$ACTIVITY" --ez com.rpideas.secretmessage.TEST_SCREENSHOTS true > "$WORK/screenshot-calculator.log" 2>&1
wait_for text "AC" equals 30
# The calculator is a lock screen; even synthetic capture must not bypass its secure flag.
"$ADB" uninstall "$PACKAGE" >/dev/null

echo "PASS: Secret Message launched on API 35, showed its start screen in English and checked switching languages, showed the not-reviewed note, hosted a chat through the deployed Internet relay (connected over TLS) and on the same Wi-Fi, stopped waiting on request each time, created its Keystore-wrapped identity, loaded the MLS engine (secretmessage-wifi-chat/1), opened settings with ready mode, this phone, the guide and About with a read-only release-metadata explanation and an official website browser link that does not download or install APKs, and did not crash."
