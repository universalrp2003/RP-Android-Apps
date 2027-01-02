"""Source contracts for the weekly all-modules build check.

The weekly workflow is a safety net, not a release path: it compiles and unit-tests
every Gradle module once a week so a break in a module that no app round touched is
found within a week. These tests pin the limits that keep it boring:

* it runs only on its schedule or by manual dispatch -- never on a code push;
* it is read-only: no secrets, no signing preparation, no artifact uploads, no
  publication commands, so it can never change what a public APK contains;
* its Gradle task list covers exactly the modules in settings.gradle.kts, so
  adding a module there without adding it here fails loudly instead of silently
  shrinking the safety net;
* its unit-test task is each module's tested build type -- release for the five
  modules that pin testBuildType=release, debug for the rest -- because AGP 9
  creates unit-test tasks only for the tested build type by default.
"""

import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
WORKFLOW = ROOT / ".github/workflows/weekly-all-modules.yml"
SETTINGS = ROOT / "settings.gradle.kts"

INCLUDE = re.compile(r'include\("(:[A-Za-z0-9_-]+)"\)')
TASK = re.compile(
    r":([A-Za-z0-9_-]+):(testDebugUnitTest|testReleaseUnitTest|assembleDebug|test|assemble)\b"
)

# The desktop candidate is a JVM application, not an Android variant module.
JVM_MODULES = {"rpastrology-desktop", "sitekanakku-desktop"}


def settings_modules():
    return {name.lstrip(":") for name in INCLUDE.findall(SETTINGS.read_text(encoding="utf-8"))}


def workflow_text():
    return WORKFLOW.read_text(encoding="utf-8")


def trigger_block(text):
    head = re.split(r"(?m)^jobs:", text, maxsplit=1)[0]
    match = re.search(r"(?m)^on:\s*$", head)
    return head[match.start():] if match else ""


class WeeklyAllModulesTest(unittest.TestCase):
    def test_covers_every_gradle_module_exactly_once_per_task(self):
        modules = settings_modules()
        self.assertGreaterEqual(len(modules), 20)
        tasks = TASK.findall(workflow_text())
        for task in ("assembleDebug", "assemble"):
            covered = [name for name, kind in tasks if kind == task]
            expected = modules - JVM_MODULES if task == "assembleDebug" else JVM_MODULES
            self.assertEqual(sorted(expected), sorted(covered),
                             f"weekly task list for {task} drifted from settings.gradle.kts")
            self.assertEqual(len(covered), len(set(covered)), f"{task} lists a module twice")
        # Each module runs the unit tests of its one tested build type (the AGP 9
        # default): five modules pin testBuildType=release in their build files,
        # every other module tests on debug. Pinned here so flipping a module's
        # tested build type without updating weekly is a loud failure, not a
        # silent "task not found" on the next scheduled run.
        unit_tasks = ("testDebugUnitTest", "testReleaseUnitTest", "test")
        covered = [name for name, kind in tasks if kind in unit_tasks]
        self.assertEqual(sorted(modules), sorted(covered),
                         "weekly tested-variant unit-test task list drifted from settings.gradle.kts")
        self.assertEqual(len(covered), len(set(covered)), "a module lists its unit-test task twice")
        release_tested = {name for name, kind in tasks if kind == "testReleaseUnitTest"}
        self.assertEqual({"cleaner", "launcher", "oorarivippu", "voicenotes", "tvguard"}, release_tested)

    def test_runs_only_on_schedule_or_manual_dispatch(self):
        triggers = trigger_block(workflow_text())
        self.assertIn("schedule:", triggers)
        self.assertIn("workflow_dispatch:", triggers)
        self.assertNotIn("push:", triggers)
        self.assertNotIn("pull_request:", triggers)

    def test_read_only_no_secrets_no_signing_no_uploads_no_publication(self):
        text = workflow_text()
        permissions = text[text.index("permissions:"):text.index("concurrency:")]
        self.assertIn("contents: read", permissions)
        self.assertNotIn("write", permissions)
        for forbidden in ("secrets.", "prepare-release-signing", "upload-artifact",
                          "download-artifact", "gh release", "pages"):
            self.assertNotIn(forbidden, text)

    def test_job_has_a_bounded_time_limit(self):
        self.assertIn("timeout-minutes: 120", workflow_text())


if __name__ == "__main__":
    unittest.main()
