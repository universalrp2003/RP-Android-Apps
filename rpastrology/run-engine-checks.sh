#!/usr/bin/env bash
# Runs the on-device Swiss Ephemeris verification (instrumented test).
# Invoked from .github/workflows/rp-astrology-candidate.yml inside the
# Android emulator; the full log is kept at /tmp/rpastrology-connected.log
# for the follow-up "Surface instrumented-test failures" step.
set -uo pipefail

status=0
gradle :rpastrology:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.universalrp.rpastrology.engine.SwissEphEngineTest \
  --no-daemon 2>&1 | tee /tmp/rpastrology-connected.log || status=${PIPESTATUS[0]}

tail -30 /tmp/rpastrology-connected.log
exit "$status"
