"""Pin candidate workflows' version literals to the apps' build files.

Live candidate lanes verify the built APK's badging against a hardcoded
`versionCode='…' versionName='…'` literal and name artifacts/receipts after
the current version. Those literals are correct today and silently wrong at
the next version bump — the lane then fails its own verify step until someone
updates the workflow. It already happened twice for the Tamil keyboard (#451's
workflow pin, then the same decay inside its upgrade test); the keyboard lane
got a guard in test_keyboard_ime_smoke.py. This file is the same guard for the
appdisabler and radio candidate lanes inventoried in Phase 2 of
docs/ci-consolidation-plan.md: bump the version in the app's build file and
this suite tells you every workflow literal that must follow, locally.

Deliberately not pinned: the previous-release baselines (radio 1.33 download,
appdisabler 0.5.1 download). Those are frozen published artifacts, SHA-pinned
at their download steps; rolling them is a deliberate release-time decision,
not a build-file consequence.
"""

import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
WORKFLOWS = ROOT / ".github" / "workflows"


def build_version(build_file):
    text = build_file.read_text(encoding="utf-8")
    code = re.search(r"versionCode\s*=\s*(\d+)", text)
    name = re.search(r'versionName\s*=\s*"([^"]+)"', text)
    if not code or not name:
        raise AssertionError(f"versionCode/versionName not found in {build_file}")
    return code.group(1), name.group(1)


def workflow_text(name):
    return (WORKFLOWS / name).read_text(encoding="utf-8")


def badging_pin(workflow_name):
    match = re.search(r"versionCode='(\d+)' versionName='([^']+)'", workflow_text(workflow_name))
    if not match:
        raise AssertionError(f"no badging version pin in {workflow_name}")
    return match.group(1), match.group(2)


class RadioCandidatePinTest(unittest.TestCase):

    def test_badging_pin_matches_build_file(self):
        self.assertEqual(build_version(ROOT / "radio/build.gradle.kts"),
                         badging_pin("radio-candidate.yml"))

    def test_artifact_names_match_build_file(self):
        _, version_name = build_version(ROOT / "radio/build.gradle.kts")
        text = workflow_text("radio-candidate.yml")
        self.assertIn(f"Ramesh-Radio-v{version_name}.apk", text)
        self.assertIn(f"Ramesh-Radio-{version_name}-signed-candidate", text)


class AppdisablerCandidatePinTest(unittest.TestCase):

    def test_signed_tv_badging_pin_matches_build_file(self):
        self.assertEqual(build_version(ROOT / "appdisabler/app/build.gradle.kts"),
                         badging_pin("appdisabler-signed-tv-candidate.yml"))

    def test_signed_tv_receipt_and_artifact_match_build_file(self):
        version_code, version_name = build_version(ROOT / "appdisabler/app/build.gradle.kts")
        text = workflow_text("appdisabler-signed-tv-candidate.yml")
        self.assertIn(f"'versionName':'{version_name}', 'versionCode':{version_code}", text)
        self.assertIn(f"appdisabler-{version_name}-stable-signed-tested-candidate", text)
        self.assertIn(f"System-App-Disabler-{version_name}-signed-candidate.apk", text)

    def test_candidate_artifact_names_match_build_file(self):
        _, version_name = build_version(ROOT / "appdisabler/app/build.gradle.kts")
        text = workflow_text("appdisabler-candidate.yml")
        self.assertIn(f"appdisabler-{version_name}-debug-only", text)
        self.assertIn(f"appdisabler-{version_name}-release-candidate", text)


if __name__ == "__main__":
    unittest.main()
