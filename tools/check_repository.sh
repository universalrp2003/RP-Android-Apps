#!/usr/bin/env bash
# Read-only source gates shared by pull requests and Android candidate builds.
set -euo pipefail
cd "$(dirname "$0")/.."
export PYTHONPATH="$PWD/tools${PYTHONPATH:+:$PYTHONPATH}"
python3 tools/verify_cleaner_localization.py
python3 tools/verify_continuous_playback.py
python3 tools/verify_apps_localization.py
python3 tools/verify_vasanthi_sound_labels.py
python3 tools/verify_cleaner_core_manifest.py
python3 -m unittest discover -s tools/tests -p 'test_*.py' -v
python3 tools/verify_cleaner_next_update_source.py
