"""Source contracts for the shared Android convention plugin (build-logic/).

Every module used to copy the same android {} boilerplate: compileSdk 36,
minSdk 26, targetSdk 36, Java 17 compile options, Kotlin jvmTarget 17,
text/XML lint reports, and the owner signing identity (ci-keystore/release.p12,
cleansweep alias, password from RP_RELEASE_KEYSTORE_PASSWORD env) wired into
debug/release build types. The included build in build-logic/ now owns those
conventions as the `rp.android.application` plugin; modules keep only what
differs (namespace, applicationId, versions, ndk/packaging extras, and any
buildType overrides, which run after the plugin and therefore win).

These tests pin the migration in both directions:

* every module in CONVENTION_MODULES applies libs.plugins.rp.application and
  carries no keystore/signing boilerplate of its own;
* no other module applies the plugin yet (widening CONVENTION_MODULES is part
  of widening a migration batch);
* the build-logic catalog versions stay equal to the root version catalog
  (an included build cannot read the root catalog, so both files are bumped
  together — see build-logic/gradle/libs.versions.toml).

:secretmessage is the local preview module: it has no signing integration by
design and stays explicit (EXCLUDED_MODULES), never silently migrated.
"""

import pathlib
import re
import tomllib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
BUILD_LOGIC = ROOT / "build-logic"
ROOT_CATALOG = ROOT / "gradle/libs.versions.toml"
BUILD_LOGIC_CATALOG = BUILD_LOGIC / "gradle/libs.versions.toml"
SETTINGS = ROOT / "settings.gradle.kts"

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
    "sitekanakku": ROOT / "sitekanakku/app/build.gradle.kts",
}

# Modules migrated to the convention plugin: every app module except
# :secretmessage, the local preview module, which stays explicit (it has no
# signing integration by design; see EXCLUDED_MODULES).
CONVENTION_MODULES = {
    "launcher", "cleaner", "radio", "equalizer", "vocalremover", "oorarivippu",
    "smsguard", "voicenotes", "expensetracker", "vasanthi", "podcast",
    "tamilanstore", "dailyvault", "tvguard", "appdisabler", "weeklymoney",
    "animalvoice", "kurippu", "filemanager", "tamilkeyboard", "smartgallery",
    "voiceengine", "announcer", "speechengine", "sitekanakku",
}

# Deliberately not migrated: the local UI preview keeps its own android {}
# block and debug-key signing; applying the plugin would owner-sign its
# preview builds when the CI secret is present.
EXCLUDED_MODULES = {"secretmessage"}

PLUGIN_ACCESSOR = "libs.plugins.rp.application"
SIGNING_BOILERPLATE = (
    "ci-keystore/release.p12",
    "RP_RELEASE_KEYSTORE_PASSWORD",
    "signingConfigs {",
)


class ConventionPluginTest(unittest.TestCase):
    def test_settings_include_build_logic(self):
        self.assertIn(
            'includeBuild("build-logic")',
            SETTINGS.read_text(encoding="utf-8"),
            "settings.gradle.kts must include build-logic in pluginManagement",
        )

    def test_plugin_registered_with_matching_class(self):
        build = (BUILD_LOGIC / "build.gradle.kts").read_text(encoding="utf-8")
        self.assertIn('id = "rp.android.application"', build)
        cls = re.search(r'implementationClass = "(\w+)"', build)
        self.assertIsNotNone(cls, "build-logic must register an implementation class")
        source = BUILD_LOGIC / "src/main/kotlin" / f"{cls.group(1)}.kt"
        self.assertTrue(source.exists(), f"plugin class file missing: {source}")
        text = source.read_text(encoding="utf-8")
        for fact in ("ci-keystore/release.p12", "cleansweep", "RP_RELEASE_KEYSTORE_PASSWORD"):
            self.assertIn(fact, text, f"plugin must own the signing facts ({fact})")

    def test_build_logic_versions_match_root_catalog(self):
        root = tomllib.loads(ROOT_CATALOG.read_text(encoding="utf-8"))["versions"]
        logic = tomllib.loads(BUILD_LOGIC_CATALOG.read_text(encoding="utf-8"))["versions"]
        for key in ("agp", "kotlin"):
            self.assertEqual(
                logic[key],
                root[key],
                f"build-logic {key}={logic[key]} must equal root catalog {key}={root[key]}",
            )

    def test_convention_modules_use_plugin_without_signing_boilerplate(self):
        for name in sorted(CONVENTION_MODULES):
            with self.subTest(module=name):
                text = MODULES[name].read_text(encoding="utf-8")
                self.assertIn(
                    PLUGIN_ACCESSOR,
                    text,
                    "convention modules must apply libs.plugins.rp.application",
                )
                for needle in SIGNING_BOILERPLATE:
                    self.assertNotIn(
                        needle,
                        text,
                        "signing boilerplate moved to build-logic; do not re-add it",
                    )

    def test_module_sets_partition_all_modules(self):
        self.assertEqual(CONVENTION_MODULES | EXCLUDED_MODULES, set(MODULES))
        self.assertFalse(CONVENTION_MODULES & EXCLUDED_MODULES)

    def test_plugin_wires_both_build_types_to_the_owner_signer(self):
        # The debug/release signer pairing for migrated modules lives in the
        # plugin (debug falls back to the generated debug key).
        source = (
            BUILD_LOGIC / "src/main/kotlin/RpAndroidApplicationConventionPlugin.kt"
        ).read_text(encoding="utf-8")
        self.assertIn('named("debug")', source)
        self.assertIn('named("release")', source)
        self.assertIn("ownerSigningConfig ?: debugSigningConfig", source)
        self.assertIn("bt.signingConfig = ownerSigningConfig", source)

    def test_other_modules_do_not_apply_plugin_yet(self):
        for name, path in sorted(MODULES.items()):
            if name in CONVENTION_MODULES:
                continue
            with self.subTest(module=name):
                self.assertNotIn(
                    PLUGIN_ACCESSOR,
                    path.read_text(encoding="utf-8"),
                    "module applies the convention plugin but is not in "
                    "CONVENTION_MODULES; widen the set deliberately",
                )


if __name__ == "__main__":
    unittest.main()
