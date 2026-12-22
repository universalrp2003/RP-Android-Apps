"""Source contracts for the per-module R8/minify pilot boundary.

Release minification is opt-in per module (the convention plugin defaults
isMinifyEnabled=false; a module's own buildTypes block overrides it).
Rolling R8 out app-by-app — with a proven rules file per app — beats a
repo-wide flip that breaks reflection/JNI-heavy apps silently.

Currently enabled: :kurippu (pilot; comments-only rules, narrow by design),
:voicenotes (pre-existing), :launcher (widened after the :shared rollout;
surveyed: no reflection/JNI/serialization surface in app or :shared) and
:announcer (standalone; same survey, candidate workflow assembles release) and
:podcast (same survey; release workflow runs on this PR via its [podcast- token) and
:tamilanstore (same survey; candidate runs testReleaseUnitTest+lintRelease+assembleRelease) and
:expensetracker (same survey; release workflow runs via its [expensetracker- token) and
:radio (Media3/OkHttp consumer rules cover playback; candidate runs both JVM
variants + lintRelease + assembleRelease) and :equalizer (framework audiofx
APIs only, no JNI; Build APK assembles its release on the PR) and :dailyvault
(framework crypto only; its preview workflow now assembles the release too) and
:filemanager (direct-use Commons Compress/zip4j/XZ; PDFBox kept per upstream
reflection guidance - see its proguard-rules.pro) and :weeklymoney (standalone
Compose; candidate assembles release + lintRelease) and :appdisabler
(Shizuku newProcess kept by name - reflective shell path; see its rules) and
:tvguard (same Shizuku keep; other reflection targets framework classes only;
candidate runs signed-upgrade fixture + release androidTest assembly) and
:smsguard (WorkManager/OkHttp consumer rules; test-APK workflow assembles
the signed release) and :oorarivippu (Play-services-location consumer rules;
release workflow runs via its [oorarivippu- token) and :vasanthi (direct-API
TFLite YAMNet + ML Kit Translate, both shipping consumer rules; release
workflow runs via its [vasanthi- token) and :cleaner (framework-only
reflection; testBuildType=release verifies minified unit tests) and :vocalremover (JNA
keeps per upstream guidance for the sherpa-onnx FFI; Build APK releases +
its symbol gate adapted to mapping.txt) and :animalvoice (TFLite Java API
kept for the JNI boundary; candidate assembles release) and :smartgallery (Media3
consumer rules; candidate assembles release) and :voiceengine (sherpa-onnx
Java API kept for its JNI boundary; candidate assembles release) and
:speechengine (same sherpa keep; candidate assembles release) and
:tamilkeyboard (no runtime dependencies; candidates assemble release). This guard pins the exact set so enabling
minify anywhere else is a deliberate, reviewed widening — and so the pilot
cannot quietly switch itself off.
"""

import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]

MODULES = {
    "launcher": ROOT / "launcher/build.gradle.kts",
    "cleaner": ROOT / "cleaner/build.gradle.kts",
    "radio": ROOT / "radio/build.gradle.kts",
    "equalizer": ROOT / "equalizer/build.gradle.kts",
    "vocalremover": ROOT / "vocalremover/build.gradle.kts",
    "secretmessage": ROOT / "secretmessage/product/build.gradle.kts",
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

# The exact set of modules allowed to enable release minification. Widen
# deliberately, one app at a time, with a proven proguard-rules.pro.
MINIFY_ENABLED_MODULES = {"kurippu", "voicenotes", "launcher", "announcer", "podcast", "tamilanstore", "expensetracker", "radio", "equalizer", "dailyvault", "filemanager", "weeklymoney", "appdisabler", "tvguard", "smsguard", "oorarivippu", "vasanthi", "cleaner", "vocalremover", "animalvoice", "smartgallery", "voiceengine", "speechengine", "tamilkeyboard"}


class MinifyPilotTest(unittest.TestCase):
    def test_minify_set_is_exactly_the_pilot_modules(self):
        for name, path in sorted(MODULES.items()):
            with self.subTest(module=name):
                enabled = "isMinifyEnabled = true" in path.read_text(encoding="utf-8")
                self.assertEqual(
                    enabled,
                    name in MINIFY_ENABLED_MODULES,
                    "release minify set changed; widen MINIFY_ENABLED_MODULES "
                    "deliberately with a proven rules file",
                )

    def test_pilot_modules_ship_proguard_rules(self):
        for name in sorted(MINIFY_ENABLED_MODULES):
            with self.subTest(module=name):
                build = MODULES[name].read_text(encoding="utf-8")
                self.assertIn("proguard-rules.pro", build)
                self.assertTrue(
                    (MODULES[name].parent / "proguard-rules.pro").is_file(),
                    f"{name}: proguard-rules.pro referenced but missing",
                )

    def test_kurippu_pilot_shrinks_resources(self):
        self.assertIn(
            "isShrinkResources = true",
            MODULES["kurippu"].read_text(encoding="utf-8"),
        )


if __name__ == "__main__":
    unittest.main()
