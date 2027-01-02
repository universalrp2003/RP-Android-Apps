"""CONTRIBUTING.md's module map must match the real Gradle build files.

The repository has twenty apps, and the Gradle project name frequently differs from the product
name (`:cleaner` ships as Live Guard, `:radio` ships as Ramesh Radio, `:weeklymoney` has an
`applicationId` ending in `.notebook`). That mismatch is the most common source of "the command
did nothing" confusion, so the table in CONTRIBUTING.md is checked against the build files
themselves rather than trusted by eye.
"""

import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
CONTRIBUTING = ROOT / "CONTRIBUTING.md"
SETTINGS = ROOT / "settings.gradle.kts"

INCLUDE = re.compile(r'include\("(:[A-Za-z0-9_-]+)"\)')
PROJECT_DIR = re.compile(r'project\("(:[A-Za-z0-9_-]+)"\)\.projectDir = file\("([^"]+)"\)')


def gradle_modules():
    """{':name': build.gradle.kts path} as declared by settings.gradle.kts."""
    settings = SETTINGS.read_text(encoding="utf-8")
    overrides = dict(PROJECT_DIR.findall(settings))
    modules = {}
    for name in INCLUDE.findall(settings):
        directory = overrides.get(name, name.lstrip(":"))
        modules[name] = ROOT / directory / "build.gradle.kts"
    return modules


def installed_application_ids(build_file):
    """The applicationId a user actually installs.

    A module may append a fixed applicationIdSuffix in a build type, which changes the installed
    id (Weekly Money ships as `...preview.notebook`). The suffix is only counted when it is a
    literal string; a conditional suffix managed by a Gradle property is reported through the
    base id plus whatever literal suffixes the file declares.
    """
    text = build_file.read_text(encoding="utf-8")
    match = re.search(r'applicationId = "([^"]+)"', text)
    if not match:
        return []
    base = match.group(1)
    literals = re.findall(r'applicationIdSuffix = "([^"]+)"', text)
    conditional = re.findall(r'applicationIdSuffix = if \([^)]*\) "([^"]+)" else "([^"]+)"', text)
    ids = {base}
    for suffix in literals:
        ids.add(base + suffix)
    for left, right in conditional:
        ids.add(base + left)
        ids.add(base + right)
    return sorted(ids)


class ModuleMapTest(unittest.TestCase):
    def setUp(self):
        self.contributing = CONTRIBUTING.read_text(encoding="utf-8")
        self.modules = gradle_modules()

    def test_settings_declares_the_modules_the_doc_lists(self):
        self.assertGreaterEqual(len(self.modules), 20)
        for name, build_file in sorted(self.modules.items()):
            with self.subTest(module=name):
                self.assertTrue(build_file.is_file(), f"{name} -> {build_file} does not exist")
                build_text = build_file.read_text(encoding="utf-8")
                if "android.library" in build_text or "libs.plugins.rp.library" in build_text:
                    continue  # library module (:shared): no applicationId by design
                if name in {":rpastrology-desktop", ":sitekanakku-desktop"}:
                    continue  # JVM Compose candidates: not Android applicationIds
                ids = installed_application_ids(build_file)
                self.assertTrue(ids, f"{name} has no applicationId")
                documented = [i for i in ids if i in self.contributing]
                self.assertTrue(documented,
                                f"CONTRIBUTING.md does not list {name} (one of {ids})")

    def test_every_documented_application_id_is_real(self):
        documented = set(re.findall(r"`(com\.[a-z0-9.]+)`", self.contributing))
        real = set()
        for build_file in self.modules.values():
            if build_file.is_file():
                real.update(installed_application_ids(build_file))
        self.assertEqual(sorted(documented - real), [],
                         "CONTRIBUTING.md documents applicationIds that no module defines")

    def test_housekeeping_files_exist(self):
        for name in ("CONTRIBUTING.md", "SECURITY.md", ".editorconfig", "PRIVACY.md", "LICENSE"):
            with self.subTest(file=name):
                self.assertTrue((ROOT / name).is_file(), f"{name} is missing")

    def test_contributing_does_not_promise_a_command_that_cannot_work(self):
        """`./gradlew` must exist, and the doc must mention the toolchain it actually pins."""
        self.assertTrue((ROOT / "gradlew").is_file())
        wrapper = (ROOT / "gradle/wrapper/gradle-wrapper.properties").read_text(encoding="utf-8")
        version = re.search(r"gradle-([0-9.]+)-bin\.zip", wrapper).group(1)
        self.assertIn(version, self.contributing,
                      f"CONTRIBUTING.md should name the pinned Gradle {version}")


if __name__ == "__main__":
    unittest.main()
