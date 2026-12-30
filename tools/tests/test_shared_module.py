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
* the voice package lives in :shared-voice, which :shared builds on
  (weather announcements speak through the neural engine): VOICE_CONSUMERS
  also depend on it directly, nobody else does;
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
    "dailycollection": ROOT / "dailycollection/app/build.gradle.kts",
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

# Root modules migrated from sourceSets injection to project(":shared"):
# the pilot pair plus the full-tree and updates-only includers. Apps that
# never included the shared sources are not consumers and must not depend.
LIBRARY_CONSUMERS = {
    "launcher", "radio",
    "cleaner", "equalizer", "oorarivippu", "smsguard", "vocalremover", "voicenotes",
    "animalvoice", "dailyvault", "dailycollection", "filemanager", "podcast", "tvguard", "vasanthi", "weeklymoney",
}

# Apps that actually use the voice package (com.universalrp.voice) and so
# depend on :shared-voice as well.
VOICE_CONSUMERS = {"cleaner", "oorarivippu", "smsguard", "voicenotes"}

# Deliberate sourceSets subsets (documented in the module build file).
SUBSET_EXCEPTIONS = {"expensetracker"}

DEPENDENCY = 'project(":shared")'
VOICE_DEPENDENCY = 'project(":shared-voice")'
INJECTION = "shared/src/main/java"


class SharedModuleTest(unittest.TestCase):
    def test_settings_include_shared_library(self):
        self.assertTrue(SHARED_BUILD.is_file(), ":shared build file missing")
        settings = SETTINGS.read_text(encoding="utf-8")
        self.assertIn('include(":shared")', settings)
        self.assertIn('include(":shared-voice")', settings)

    def test_shared_is_a_catalog_driven_library(self):
        text = SHARED_BUILD.read_text(encoding="utf-8")
        self.assertIn("libs.plugins.rp.library", text)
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
                text = path.read_text(encoding="utf-8")
                self.assertNotIn(
                    DEPENDENCY,
                    text,
                    "module depends on :shared but is not in LIBRARY_CONSUMERS; "
                    "widen the set deliberately",
                )
                self.assertNotIn(VOICE_DEPENDENCY, text)

    def test_voice_consumers_depend_on_shared_voice(self):
        for name in sorted(VOICE_CONSUMERS):
            with self.subTest(module=name):
                self.assertIn(VOICE_DEPENDENCY, MODULES[name].read_text(encoding="utf-8"))
        for name in sorted(LIBRARY_CONSUMERS - VOICE_CONSUMERS):
            with self.subTest(module=name):
                self.assertNotIn(VOICE_DEPENDENCY, MODULES[name].read_text(encoding="utf-8"))

    def test_shared_builds_on_shared_voice_one_way(self):
        # The weather announcement runtime speaks through the neural voice
        # engine, so :shared depends on :shared-voice (implementation: no
        # voice type appears in :shared public signatures). The edge must
        # stay one-way: nothing in :shared-voice may reference :shared
        # packages. CI's :shared:compileDebugKotlin is the real compile
        # proof; this pins the declared shape.
        self.assertIn(
            'implementation(project(":shared-voice"))',
            SHARED_BUILD.read_text(encoding="utf-8"),
        )
        voice_root = ROOT / "shared-voice/src/main/java"
        for path in sorted(voice_root.rglob("*.kt")):
            text = path.read_text(encoding="utf-8")
            for forbidden in ("com.universalrp.weather", "com.universalrp.updates"):
                self.assertNotIn(
                    forbidden,
                    text,
                    f"{path.relative_to(ROOT)} references :shared package "
                    f"{forbidden}; the shared -> shared-voice edge must stay one-way",
                )

    def test_voice_package_lives_in_shared_voice_only(self):
        self.assertFalse(
            (ROOT / "shared/src/main/java/com/universalrp/voice").exists(),
            "voice sources belong to :shared-voice now",
        )
        moved = ROOT / "shared-voice/src/main/java/com/universalrp/voice"
        self.assertEqual(
            sorted(p.name for p in moved.glob("*.kt")),
            ["NeuralBudgetPolicy.kt", "NeuralRetryPolicy.kt",
             "NeuralVoiceFailover.kt", "SharedNeuralVoiceEngine.kt"],
        )
        build = (ROOT / "shared-voice/build.gradle.kts").read_text(encoding="utf-8")
        self.assertIn("libs.plugins.rp.library", build)
        self.assertIn("libs.okhttp", build)
        self.assertNotIn("libs.okhttp", SHARED_BUILD.read_text(encoding="utf-8"))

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
