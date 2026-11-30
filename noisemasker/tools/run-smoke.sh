#!/usr/bin/env bash
set -uo pipefail
python3 noisemasker/tools/smoke.py > "$RUNNER_TEMP/noisemasker-smoke.log" 2>&1
rc=$?
cat "$RUNNER_TEMP/noisemasker-smoke.log"
if [ "$rc" -ne 0 ]; then
  while IFS= read -r line; do echo "::error::$line"; done < "$RUNNER_TEMP/noisemasker-smoke.log"
fi
exit "$rc"
