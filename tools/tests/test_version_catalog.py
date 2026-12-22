"""Source contracts for the version catalog (root plugins + migrated modules).

Versions used to be copied as literals into every module's build file, so a bump
meant editing ~25 files and drifting was invisible until a build broke. The
catalog in gradle/libs.versions.toml is the single source for migrated files:
root plugins, :launcher, the four Build APK modules (:cleaner, :radio,
:equalizer, :vocalremover), :secretmessage, :oorarivippu, :smsguard,
:voicenotes, :expensetracker, :vasanthi, :podcast, :tamilanstore,
:dailyvault, :tvguard, :appdisabler, :weeklymoney, :animalvoice. The remaining
modules migrate in a final batch, verified by the weekly all-modules workflow.
These tests pin the discipline in both directions:

* every `libs.*` accessor referenced by a migrated file exists in the catalog;
* every catalog entry is actually used by a migrated file (no dead entries);
* migrated files contain no literal dependency coordinates — except the exact
  allowlist below: JNA's `@aar` notation (no proven catalog equivalent yet) and
  version-alignment debts (smsguard/tamilanstore WorkManager 2.10.1 vs catalog
  2.10.0; expensetracker/vasanthi activity-compose 1.9.3 vs catalog 1.10.1;
  secretmessage fragment-ktx 1.6.2 vs catalog 1.8.6; tvguard/appdisabler
  Robolectric literals (aligned at 4.18.1; accessor form pending); animalvoice TensorFlow Lite 2.14.0 vs
  catalog 2.16.1) to be aligned in dedicated upgrade PRs, never silently
  inside a migration batch;
* catalog libraries reference [versions] instead of inline version strings,
  except the pinned BOM-managed set whose version comes from the Compose BOM.

Widening MIGRATED_MODULES is part of widening a migration batch.
"""

import pathlib
import re
import tomllib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
CATALOG = ROOT / "gradle/libs.versions.toml"
ROOT_BUILD = ROOT / "build.gradle.kts"

MIGRATED_MODULES = {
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
    "shared": ROOT / "shared/build.gradle.kts",
}

# The exact literal coordinates allowed in migrated files, pinned so the set
# cannot quietly grow. Each is alignment debt with a named owner decision
# pending (see module docstring), not a permanent pattern to copy.
ALLOWLISTED_LITERALS = {
    "net.java.dev.jna:jna:5.14.0@aar",
    "androidx.work:work-runtime-ktx:2.10.1",
    "androidx.activity:activity-compose:1.9.3",
    "androidx.fragment:fragment-ktx:1.6.2",
    "org.robolectric:robolectric:4.18.1",
    "org.tensorflow:tensorflow-lite:2.14.0",
}

ACCESSOR = re.compile(r"libs\.((?:[a-z][a-z0-9]*\.)*[a-z][a-z0-9]*)")
LITERAL_COORDINATE = re.compile(r'"([a-z][\w.-]*:[\w.-]+(?::[0-9][^"\s]*)?)"')
DEPENDENCY_LINE = re.compile(
    r"\b(implementation|testImplementation|androidTestImplementation|debugImplementation|"
    r"releaseImplementation|coreLibraryDesugaring|api|compileOnly|runtimeOnly|kapt|ksp)\b")


def catalog():
    return tomllib.loads(CATALOG.read_text(encoding="utf-8"))


def code_only(build_path):
    """Build file text with Kotlin line comments stripped.

    Prevents prose like "gradle/libs.versions.toml" in a comment from being
    mistaken for a catalog accessor, and commented-out coordinates from
    counting as literals.
    """
    return "\n".join(line.split("//", 1)[0]
                     for line in build_path.read_text(encoding="utf-8").splitlines())


def referenced(build_path):
    """(library aliases, plugin aliases) referenced as libs.* in a build file."""
    libraries, plugins = set(), set()
    for dotted in ACCESSOR.findall(code_only(build_path)):
        alias = dotted.replace(".", "-")
        if alias.startswith("plugins-"):
            plugins.add(alias[len("plugins-"):])
        else:
            libraries.add(alias)
    return libraries, plugins


def literal_coordinates(build_path):
    found = set()
    for line in code_only(build_path).splitlines():
        if DEPENDENCY_LINE.search(line):
            found.update(LITERAL_COORDINATE.findall(line))
    return found


class VersionCatalogTest(unittest.TestCase):
    def test_catalog_is_well_formed_and_uses_version_refs(self):
        data = catalog()
        versions = data.get("versions", {})
        self.assertTrue(versions, "catalog declares no [versions]")
        # Compose BOM-managed libraries intentionally carry no version: the
        # platform(libs.androidx.compose.bom) line supplies it. Any other
        # versionless entry is a mistake this test exists to catch.
        bom_managed = {"androidx-compose-foundation", "androidx-compose-runtime",
                       "androidx-compose-ui", "androidx-compose-ui-graphics",
                       "androidx-compose-ui-test-junit4", "androidx-compose-ui-test-manifest",
                       "androidx-compose-material3",
                       "androidx-compose-material-icons-extended",
                       "androidx-compose-ui-tooling", "androidx-compose-ui-tooling-preview",
                       "androidx-compose-animation"}
        # rp-application / rp-library are provided by the included build in
        # build-logic/; they must stay versionless here (their AGP/Kotlin
        # versions are pinned equal to this catalog by
        # test_convention_plugin.py).
        versionless_plugins = {"rp-application", "rp-library"}
        for section in ("libraries", "plugins"):
            for alias, entry in data.get(section, {}).items():
                with self.subTest(section=section, alias=alias):
                    # TOML parses `version.ref = "x"` as a nested {version: {ref: x}} table.
                    version = entry.get("version")
                    if version is None:
                        allowed = bom_managed | (versionless_plugins if section == "plugins" else set())
                        self.assertIn(alias, allowed,
                                      f"{alias} is versionless but not BOM-managed")
                        continue
                    ref = version.get("ref") if isinstance(version, dict) else None
                    self.assertIsNotNone(ref, f"{alias} must use version.ref, not an inline version")
                    self.assertIn(ref, versions, f"{alias} references missing version {ref!r}")
                    self.assertEqual({"ref"}, set(version), f"{alias} carries an inline version")

    def test_root_plugins_come_from_the_catalog(self):
        _, plugins = referenced(ROOT_BUILD)
        self.assertEqual({"android-application", "kotlin-android", "kotlin-compose"}, plugins)
        root_text = ROOT_BUILD.read_text(encoding="utf-8")
        self.assertNotIn('version "', root_text, "root plugin versions must live in the catalog")

    def test_migrated_accessors_match_the_catalog_exactly(self):
        data = catalog()
        used = set()
        for module, build in MIGRATED_MODULES.items():
            with self.subTest(module=module):
                libraries, _ = referenced(build)
                for alias in libraries:
                    self.assertIn(alias, data.get("libraries", {}),
                                  f"{module} references libs alias {alias!r} missing from the catalog")
                used |= libraries
        self.assertEqual(set(data.get("libraries", {})), used,
                         "catalog [libraries] drifted from what migrated modules reference")

    def test_migrated_modules_have_no_literal_coordinates_except_the_allowlist(self):
        found = set()
        for module, build in MIGRATED_MODULES.items():
            with self.subTest(module=module):
                found |= literal_coordinates(build)
        self.assertEqual(ALLOWLISTED_LITERALS, found,
                         "literal dependency coordinates in migrated modules drifted from the allowlist")


if __name__ == "__main__":
    unittest.main()
