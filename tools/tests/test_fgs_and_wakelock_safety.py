"""Foreground-service timeouts and wakelock discipline for active apps.

* Android 15/16 (API 35/36) enforces time limits on certain foreground service
  types and calls `Service.onTimeout(...)` when the limit is hit. A service
  declared `dataSync` or `mediaProcessing` in the manifest must override
  onTimeout, or the system stops it without the app saving its state first.
* A `PowerManager.WakeLock` acquired with no timeout stays held until an explicit
  release; one missed release path drains the battery indefinitely. Every
  WakeLock acquire in app code must pass a timeout. WifiLocks are not WakeLocks
  (their API has no timed acquire) and are classified by their assignment from
  `createWifiLock(...)`, so they are not flagged here.
"""

import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SETTINGS = ROOT / "settings.gradle.kts"
INCLUDE = re.compile(r'include\("(:[A-Za-z0-9_-]+)"\)')
PROJECT_DIR = re.compile(r'project\("(:[A-Za-z0-9_-]+)"\)\.projectDir = file\("([^"]+)"\)')
SERVICE_TAG = re.compile(r"<service\b[^>]*>", re.S)
BARE_ACQUIRE = re.compile(r"([A-Za-z_][A-Za-z0-9_]*)\??\.acquire\(\s*\)")

LIBRARY_MODULES = {":shared", ":shared-voice"}
TIME_LIMITED_TYPES = ("mediaProcessing", "dataSync")


def module_dirs():
    settings = SETTINGS.read_text(encoding="utf-8")
    overrides = dict(PROJECT_DIR.findall(settings))
    dirs = {}
    for name in INCLUDE.findall(settings):
        if name in LIBRARY_MODULES:
            continue
        directory = ROOT / overrides.get(name, name.lstrip(":"))
        if (directory / "src" / "main" / "AndroidManifest.xml").is_file():
            dirs[name] = directory
    return dirs


def kotlin_sources(directory):
    main = directory / "src" / "main"
    return list(main.rglob("*.kt")) if main.is_dir() else []


def find_service_file(directory, simple_name):
    declaration = re.compile(rf"\bclass\s+{re.escape(simple_name)}\b")
    for source in kotlin_sources(directory):
        if declaration.search(source.read_text(encoding="utf-8")):
            return source
    return None


def time_limited_services():
    """(module, manifest, service class simple name) with a time-limited FGS type."""
    found = []
    for name, directory in sorted(module_dirs().items()):
        manifest = directory / "src" / "main" / "AndroidManifest.xml"
        text = manifest.read_text(encoding="utf-8")
        for tag in SERVICE_TAG.finditer(text):
            type_match = re.search(r'android:foregroundServiceType="([^"]*)"', tag.group(0))
            name_match = re.search(r'android:name="([^"]*)"', tag.group(0))
            if not type_match or not name_match:
                continue
            if any(kind in type_match.group(1) for kind in TIME_LIMITED_TYPES):
                found.append((name, directory, name_match.group(1).rsplit(".", 1)[-1]))
    return found


def last_assignment_before(text, var, offset):
    """Text of the nearest `var = ...` assignment to var before offset, or ''."""
    matches = list(re.finditer(rf"\b{re.escape(var)}\s*=(?!=)", text[:offset]))
    if not matches:
        return ""
    start = matches[-1].start()
    return text[start:offset]


class ForegroundServiceTimeoutTest(unittest.TestCase):
    def test_the_scan_finds_time_limited_services(self):
        self.assertGreaterEqual(len(time_limited_services()), 2,
                                "found almost no dataSync/mediaProcessing services; scan broken")

    def test_every_time_limited_service_overrides_on_timeout(self):
        offenders = []
        for module, directory, simple_name in time_limited_services():
            source = find_service_file(directory, simple_name)
            if source is None:
                offenders.append(f"{module}: service class {simple_name} not found in sources")
            elif "override fun onTimeout" not in source.read_text(encoding="utf-8"):
                offenders.append(
                    f"{module}: {simple_name} ({source.relative_to(ROOT)}) does not override onTimeout")
        self.assertEqual([], offenders,
                         "API 35/36 stops time-limited foreground services via onTimeout: "
                         + "; ".join(offenders))


class WakeLockTimeoutTest(unittest.TestCase):
    def test_no_unbounded_wakelock_acquire(self):
        offenders = []
        scanned = 0
        for module, directory in sorted(module_dirs().items()):
            for source in kotlin_sources(directory):
                text = source.read_text(encoding="utf-8")
                if "newWakeLock" not in text and "WakeLock" not in text:
                    continue
                scanned += 1
                for match in BARE_ACQUIRE.finditer(text):
                    variable = match.group(1)
                    assignment = last_assignment_before(text, variable, match.start())
                    if "createWifiLock" in assignment:
                        continue  # WifiLock: no timed acquire exists; released explicitly.
                    if "newWakeLock" in assignment or "wake" in variable.lower():
                        line = text.count("\n", 0, match.start()) + 1
                        offenders.append(
                            f"{module}: {source.relative_to(ROOT)}:{line} "
                            f"{variable}.acquire() without a timeout")
                    else:
                        line = text.count("\n", 0, match.start()) + 1
                        offenders.append(
                            f"{module}: {source.relative_to(ROOT)}:{line} "
                            f"{variable}.acquire() without a timeout (receiver not classified)")
        self.assertGreaterEqual(scanned, 3, "wakelock scan found almost no files; scan broken")
        self.assertEqual([], offenders,
                         "every WakeLock acquire needs a timeout safety net: "
                         + "; ".join(offenders))


if __name__ == "__main__":
    unittest.main()
