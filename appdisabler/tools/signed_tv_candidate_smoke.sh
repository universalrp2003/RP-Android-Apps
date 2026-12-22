#!/usr/bin/env bash
# No package changes except installations on a disposable Android TV emulator.
set -euo pipefail
: "${RUNNER_TEMP:?missing CI scratch directory}"
work="$RUNNER_TEMP/disabler-signed"
pkg=com.universalrp.appdisabler
runner=com.universalrp.appdisabler.test/androidx.test.runner.AndroidJUnitRunner
old="$work/old-0.5.1.apk"
candidate="$work/System-App-Disabler-0.5.5-signed-candidate.apk"
test_apk="$work/disabler-release-androidTest.apk"
case "$(adb get-serialno | tr -d '\r')" in emulator-*) ;; *) echo 'Refusing a non-emulator' >&2; exit 1;; esac
for f in "$old" "$candidate" "$test_apk"; do test -s "$f"; done
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb install "$old"
adb install -t "$test_apk"
uid_before="$(adb shell cmd package list packages -U "$pkg" | tr -d '\r' | sed -n "s/^package:$pkg uid://p")"
test -n "$uid_before"
probe() {
  local phase="$1"
  adb shell am force-stop "$pkg" || true
  adb shell am force-stop com.universalrp.appdisabler.test || true
  echo "probe $phase start app-pid=$(adb shell pidof "$pkg" 2>/dev/null || echo none) test-pid=$(adb shell pidof com.universalrp.appdisabler.test 2>/dev/null || echo none)"
  # timeout: a wedged instrumentation session must fail at the verify
  # step below with its partial log, not hang the whole TV step. The
  # verify script is the sole arbiter, so tolerate the timeout kill.
  # Runs 51065122831/51067510877/51069914129: the post-upgrade session
  # produces zero output for the full cap while an app process exists.
  # So if the phase log is still empty after ~45s, SIGQUIT-dump both
  # processes' stacks while wedged - the main-thread frames name the
  # exact blocking point - plus recent logcat signatures.
  timeout 240 adb shell am instrument -w -r -e class com.universalrp.appdisabler.SignedUpdateTest \
    -e disablerUpgradePhase "$phase" "$runner" | tr -d '\r' | tee "$work/upgrade-$phase.log" &
  probe_bg=$!
  for _ in 1 2 3 4 5 6 7 8 9; do
    kill -0 "$probe_bg" 2>/dev/null || break
    [ -s "$work/upgrade-$phase.log" ] && break
    sleep 5
  done
  if [ ! -s "$work/upgrade-$phase.log" ]; then
    echo "probe $phase silent; thread dumps:"
    # Signalling another uid's process needs CAP_KILL; the shell user
    # may not have it (run 51075808724's dump came back empty). The
    # disposable emulator permits adb root - try it, ignore failure.
    adb root >/dev/null 2>&1 || true
    adb wait-for-device || true
    for p in $(adb shell pidof com.universalrp.appdisabler.test 2>/dev/null | tr -d '\r'); do adb shell kill -3 "$p" 2>&1 | tr -d '\r' | awk -v p="$p" '{print "sigquit pid=" p ": " $0}'; done
    for p in $(adb shell pidof "$pkg" 2>/dev/null | tr -d '\r'); do adb shell kill -3 "$p" 2>&1 | tr -d '\r' | awk -v p="$p" '{print "sigquit pid=" p ": " $0}'; done
    sleep 5
    adb logcat -d -t 600 2>/dev/null | grep -A30 "DALVIK THREADS" | head -n 40 | awk '{print "threaddump: "$0}' || true
    adb logcat -d -t 600 2>/dev/null | grep -i -E "appdisabler|fatal|AndroidRuntime|has died|Start proc" | grep -v katniss | tail -n 8 | awk '{print "logcat: "$0}' || true
  fi
  wait "$probe_bg" || true
  echo "probe $phase done app-pid=$(adb shell pidof "$pkg" 2>/dev/null || echo none) test-pid=$(adb shell pidof com.universalrp.appdisabler.test 2>/dev/null || echo none)"
  python3 tvguard/tools/verify_instrumentation.py "$work/upgrade-$phase.log" \
    --class-name com.universalrp.appdisabler.SignedUpdateTest --test preserveSyntheticStateAcrossUpdate
}
probe seed
# Run 51065122831: after this in-place upgrade the next am instrument
# never starts a session at all (upgrade-verify.log stayed at zero
# lines for its full cap, even with force-stop inside probe). The
# seed session leaves its test process bound to the old app build, so
# clear both processes BEFORE replacing the app, not just before the
# next probe. Force-stop preserves data (synthetic state survives)
# and the pidof echo after the upgrade probe below shows what the
# verify session left behind.
adb shell am force-stop "$pkg" || true
adb shell am force-stop com.universalrp.appdisabler.test || true
echo "pre-upgrade app-pid=$(adb shell pidof "$pkg" 2>/dev/null || echo none) test-pid=$(adb shell pidof com.universalrp.appdisabler.test 2>/dev/null || echo none)"
adb install -r "$candidate"
uid_after="$(adb shell cmd package list packages -U "$pkg" | tr -d '\r' | sed -n "s/^package:$pkg uid://p")"
test "$uid_before" = "$uid_after"
# Consume the complete dump before checking it: grep -q can exit on an early match and
# SIGPIPE adb/tr under pipefail even though the version is correct (exit status 141).
adb shell dumpsys package "$pkg" | tr -d '\r' > "$work/package-after-upgrade.txt"
grep -Fq 'versionName=0.5.5' "$work/package-after-upgrade.txt"
# Does the candidate start outside instrumentation at all? On runs
# 51065122831/51067510877 the verify session never started while an
# app process appeared during the wait, so exercise a plain launcher
# start first (this also absorbs any first-start dexopt cost), then
# clear processes again for the probe.
timeout 60 adb shell monkey -p "$pkg" -c android.intent.category.LAUNCHER 1 2>/dev/null | tr -d '\r' | awk '{print "launch: "$0}' || true
sleep 3
echo "launch-check app-pid=$(adb shell pidof "$pkg" 2>/dev/null || echo none)"
adb shell am force-stop "$pkg" || true
adb shell am force-stop com.universalrp.appdisabler.test || true
# Refresh the test package registration against the replaced target
# build: every post-upgrade session so far hung before starting
# (zero output, app process present), which fits a stale
# instrumentation registration in system_server surviving the
# in-place target replace. Reinstalling the identical test APK is
# stateless (it holds no upgrade state) and re-registers it cleanly.
adb install -r -t "$test_apk"
probe verify
adb shell am force-stop "$pkg" || true
adb shell am force-stop com.universalrp.appdisabler.test || true
timeout 600 adb shell am instrument -w -r -e class com.universalrp.appdisabler.TvFocusTest "$runner" \
  | tr -d '\r' | tee "$work/tv-focus.log" || true
python3 tvguard/tools/verify_instrumentation.py "$work/tv-focus.log" \
  --class-name com.universalrp.appdisabler.TvFocusTest \
  --test navigationAndPlanAreReachableByRemote \
  --test guideBackButtonAndSystemBackReturnToSetup \
  --test appCardOpensDetailsWithoutDisablingAnything \
  --test searchAndFilterControlsWorkWithRemote
probe verify
mapfile -t paths < <(adb shell pm path "$pkg" | tr -d '\r' | sed -n 's/^package://p')
test "${#paths[@]}" -eq 1
installed="$(adb shell sha256sum "${paths[0]}" | tr -d '\r' | awk '{print $1}')"
expected="$(sha256sum "$candidate" | awk '{print $1}')"
test "$installed" = "$expected"
echo "::notice title=Signed Disabler TV checks::Public 0.5.1 updated in place; UID and synthetic preferences, inventory and private file survived; four TV focus tests passed on SHA-256 $expected. No real package was disabled."
