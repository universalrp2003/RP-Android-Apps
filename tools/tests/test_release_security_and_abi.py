"""Release posture every active app must state explicitly: no cleartext, no backup,
and no x86 native code bloating the APK.

* `android:usesCleartextTraffic="false"` — undeclared means the platform legacy
  default (allowed on API 26/27, blocked from 28), a split behaviour nobody
  intends. The one deliberate exception is Ramesh Radio, whose seeded stations
  are partly plain http; tools/tests/test_cleartext_posture.py pins that set to
  exactly {:radio}, and this test keeps the same exception explicit.
* `android:allowBackup="false"` — these apps keep private records on the phone;
  a backup (or adb backup / cloud extraction) must never carry them away.
* Native apps (tensorflow-lite / sherpa-onnx / onnxruntime / JNA dependencies, or
  a jniLibs folder with .so files) must restrict `abiFilters` to ARM ABIs in the
  release build, so x86/x86_64 binaries never bloat or break the published APK.
  `abiFilters` may live in defaultConfig or in buildTypes.release; both reach the
  release APK. A subset (arm64-v8a only) is allowed — what matters is that no
  unlisted ABI slips in.

Library modules (:shared, :shared-voice) are not apps: their empty manifests
merge into hosts that declare their own posture.
"""

import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SETTINGS = ROOT / "settings.gradle.kts"
INCLUDE = re.compile(r'include\("(:[A-Za-z0-9_-]+)"\)')
PROJECT_DIR = re.compile(r'project\("(:[A-Za-z0-9_-]+)"\)\.projectDir = file\("([^"]+)"\)')
APPLICATION_TAG = re.compile(r"<application\b[^>]*>", re.S)

LIBRARY_MODULES = {":shared", ":shared-voice"}
# Ramesh Radio streams plain-http stations deliberately; see
# docs/investigations/2026-12-cleartext-posture.md. Every other active app must
# declare cleartext off. Shrinking this set is allowed with an owner decision.
DELIBERATELY_PERMISSIVE = {":radio"}

NATIVE_MARKERS = ("tensorflow-lite", "tensorflow", "tflite", "sherpa", "onnx", "jna")
ALLOWED_ABIS = {"arm64-v8a", "armeabi-v7a"}


def module_dirs():
    settings = SETTINGS.read_text(encoding="utf-8")
    overrides = dict(PROJECT_DIR.findall(settings))
    dirs = {}
    for name in INCLUDE.findall(settings):
        if name in LIBRARY_MODULES:
            continue
        directory = ROOT / overrides.get(name, name.lstrip(":"))
        manifest = directory / "src" / "main" / "AndroidManifest.xml"
        if manifest.is_file():
            dirs[name] = directory
    return dirs


def gradle_of(directory):
    for candidate in (directory / "build.gradle.kts", directory / "build.gradle"):
        if candidate.is_file():
            return candidate.read_text(encoding="utf-8")
    return ""


def application_attr(manifest_text, name):
    tag_match = APPLICATION_TAG.search(manifest_text)
    if not tag_match:
        return None
    match = re.search(rf'android:{name}="([^"]*)"', tag_match.group(0))
    return match.group(1) if match else None


def declared_abis(gradle_text):
    """Every ABI string named by an abiFilters statement in this build file."""
    abis = set()
    for statement in re.finditer(r"abiFilters[^\n;]*", gradle_text):
        abis.update(re.findall(r'"([^"]+)"', statement.group(0)))
    return abis


def is_native_app(directory, gradle_text):
    if any(marker in gradle_text for marker in NATIVE_MARKERS):
        return True
    jni_libs = directory / "src" / "main" / "jniLibs"
    return jni_libs.is_dir() and any(jni_libs.rglob("*.so"))


class ReleaseSecurityPostureTest(unittest.TestCase):
    def test_the_scan_finds_the_active_apps(self):
        self.assertGreaterEqual(len(module_dirs()), 18,
                                "only found a few active app modules; the scan is broken")

    def test_cleartext_traffic_is_declared_off_except_the_pinned_exception(self):
        offenders = []
        for name, directory in sorted(module_dirs().items()):
            value = application_attr(
                (directory / "src" / "main" / "AndroidManifest.xml").read_text(encoding="utf-8"),
                "usesCleartextTraffic")
            expected = "true" if name in DELIBERATELY_PERMISSIVE else "false"
            if value != expected:
                offenders.append(f"{name}: usesCleartextTraffic={value!r}, expected {expected!r}")
        self.assertEqual([], offenders,
                         "every active app must state its cleartext posture explicitly: "
                         + "; ".join(offenders))

    def test_backup_is_turned_off_everywhere(self):
        offenders = []
        for name, directory in sorted(module_dirs().items()):
            value = application_attr(
                (directory / "src" / "main" / "AndroidManifest.xml").read_text(encoding="utf-8"),
                "allowBackup")
            if value != "false":
                offenders.append(f"{name}: allowBackup={value!r}")
        self.assertEqual([], offenders,
                         "private on-device records must never leave via backup/extraction: "
                         + "; ".join(offenders))

    def test_native_apps_restrict_abis_to_arm(self):
        offenders = []
        native_found = 0
        for name, directory in sorted(module_dirs().items()):
            gradle_text = gradle_of(directory)
            if not is_native_app(directory, gradle_text):
                continue
            native_found += 1
            abis = declared_abis(gradle_text)
            if not abis:
                offenders.append(f"{name}: native code but no abiFilters anywhere in its build file")
            elif not abis <= ALLOWED_ABIS:
                offenders.append(f"{name}: abiFilters={sorted(abis)} escapes the ARM-only set")
        self.assertGreaterEqual(native_found, 3,
                                "native-app detection found almost nothing; the scan is broken")
        self.assertEqual([], offenders,
                         "native release APKs may ship arm64-v8a/armeabi-v7a only: "
                         + "; ".join(offenders))


if __name__ == "__main__":
    unittest.main()
