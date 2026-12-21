"""Source contracts for the :shared library module migration.

The shared sources (updates UI, weather, voice engine, SMS Guard engine)
used to be injected into each app through sourceSets srcDir lines pointing
at shared/src/main/java — every includer compiled the same files itself,
and subsets (updates-only, full tree) were expressed per module. They are
now a real Android library module (:shared in shared/build.gradle.kts);
consumers depend on project(":shared") instead.

These tests pin the migration in both directions:

* every module in LIBRARY_CONSUMERS uses project(":shared") and carries no
  shared/ sourceSets injection;
* no other root module depends on :shared yet (widen LIBRARY_CONSUMERS per
  batch; the weekly all-modules workflow verifies each batch);
* :expensetracker stays on explicit sourceSets subsets by design (it keeps
  weather/voice out of its source set — see its build file comment);
* the non-root Secret Message builds (secretmessage/wifi-test,
  secretmessage/phone-to-phone) copy the updates package from paths that
  must keep existing.
"""

import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
SHARED_BUILD = ROOT / "shared/build.gradle.kts"
SETTINGS = ROOT / "settings.gradle.kts"
UPDATES_PACKAGE = ROOT / "shared/src/main/java/com/universalrp/updates"

MODULES = {
    "launcher": ROOT / "launcher/build.gradle.kts",
    "cleaner": ROOT / "cleaner/build.gradle.kts",
    "radio": ROOT / "radio/build.gradle.kts",
    "equalizer": ROOT / "equalizer/build.gradle.kts",
    "vocalremover": ROOT / "vocalremover/build.gradle.kts",
    "oorarivippu": ROOT / "oorarivippu/build.gradle.kts",
    "smsguard": ROOT / "smsguard/build.gradle.kts",
    "voicenotes": ROOT / "voicenotes/build.gradle.kts",
    "expensetracker": ROOT / "expensetracker/build.gradle.kts",
    "vasanthi": ROOT / "vasanthi/build.gradle.kts",
    "podcast": ROOT / "podcast/build.gradle.kts",
    "tamilanstore": ROOT / "tamilanstore/build.gradle.kts",
    "dailyvault": ROOT / "dailyvault/build.gradle.kts",
    "tvguard": ROOT / "tvguard/app/build.gradle.kts",
    "appdisabler": ROOT / "appdisabler/app/build.gradle.kts",
    "weeklymoney": ROOT / "weeklymoney/app/build.gradle.kts",
    "animalvoice": ROOT / "animalvoice/app/build.gradle.kts",
    "kurippu": ROOT / "kurippu/app/build.gradle.kts",
    "filemanager": ROOT / "filemanager/app/build.gradle.kts",
    "tamilkeyboard": ROOT / "tamilkeyboard/app/build.gradle.kts",
    "smartgallery": ROOT / "smartgallery/app/build.gradle.kts",
    "voiceengine": ROOT / "voiceengine/build.gradle.kts",
    "announcer": ROOT / "announcer/build.gradle.kts",
    "speechengine": ROOT / "speechengine/build.gradle.kts",
}

# Root modules migrated from sourceSets injection to project(":shared").
LIBRARY_CONSUMERS = {"launcher", "radio"}

# Deliberate sourceSets subsets (documented in the module build file).
SUBSET_EXCEPTIONS = {"expensetracker"}

DEPENDENCY = 'project(":shared")'
INJECTION = "shared/src/main/java"


class SharedModuleTest(unittest.TestCase):
    def test_settings_include_shared_library(self):
        self.assertTrue(SHARED_BUILD.is_file(), ":shared build file missing")
        self.assertIn('include(":shared")', SETTINGS.read_text(encoding="utf-8"))

    def test_shared_is_a_catalog_driven_library(self):
        text = SHARED_BUILD.read_text(encoding="utf-8")
        self.assertIn("libs.plugins.android.library", text)
        self.assertIn('namespace = "com.universalrp.shared"', text)

    def test_consumers_depend_without_injection(self):
        for name in sorted(LIBRARY_CONSUMERS):
            with self.subTest(module=name):
                text = MODULES[name].read_text(encoding="utf-8")
                self.assertIn(DEPENDENCY, text)
                self.assertNotIn(INJECTION, text)

    def test_others_do_not_depend_yet(self):
        for name, path in sorted(MODULES.items()):
            if name in LIBRARY_CONSUMERS:
                continue
            with self.subTest(module=name):
                self.assertNotIn(
                    DEPENDENCY,
                    path.read_text(encoding="utf-8"),
                    "module depends on :shared but is not in LIBRARY_CONSUMERS; "
                    "widen the set deliberately",
                )

    def test_subset_exception_keeps_explicit_srcdirs(self):
        for name in sorted(SUBSET_EXCEPTIONS):
            with self.subTest(module=name):
                self.assertIn(INJECTION, MODULES[name].read_text(encoding="utf-8"))

    def test_nonroot_secretmessage_copy_paths_exist(self):
        self.assertTrue(UPDATES_PACKAGE.is_dir(), "updates package moved or renamed")
        for relative in (
            "secretmessage/wifi-test/app/build.gradle.kts",
            "secretmessage/phone-to-phone/app/build.gradle.kts",
        ):
            with self.subTest(build=relative):
                self.assertIn(
                    "shared/src/main/java/com/universalrp/updates",
                    (ROOT / relative).read_text(encoding="utf-8"),
                )


if __name__ == "__main__":
    unittest.main()
