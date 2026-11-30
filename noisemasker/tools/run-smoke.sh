#!/usr/bin/env bash
set -uo pipefail
python3 noisemasker/tools/smoke.py > "$RUNNER_TEMP/noisemasker-smoke.log" 2>&1
rc=$?
cat "$RUNNER_TEMP/noisemasker-smoke.log"
if [ "$rc" -ne 0 ]; then
  tail -n 8 "$RUNNER_TEMP/noisemasker-smoke.log" | while IFS= read -r line; do echo "::error::$line"; done
fi
exit "$rc"
