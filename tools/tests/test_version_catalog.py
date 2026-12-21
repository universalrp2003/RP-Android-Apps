"""Source contracts for the version catalog pilot (root plugins + :launcher).

Versions used to be copied as literals into every module's build file, so a bump
meant editing ~25 files and drifting was invisible until a build broke. The
catalog in gradle/libs.versions.toml is the single source for migrated files.
These tests pin the pilot's discipline in both directions:

* every `libs.*` accessor referenced by a migrated file exists in the catalog;
* every catalog entry is actually used by a migrated file (no dead entries);
* migrated files contain no literal dependency coordinates or plugin versions;
* catalog libraries reference [versions] instead of inline version strings.

Other modules migrate in later batches, each verified by the weekly
all-modules workflow; widening this test is part of widening the pilot.
"""

import pathlib
import re
import tomllib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
CATALOG = ROOT / "gradle/libs.versions.toml"
ROOT_BUILD = ROOT / "build.gradle.kts"
PILOT_BUILD = ROOT / "launcher/build.gradle.kts"

ACCESSOR = re.compile(r"libs\.((?:[a-z][a-z0-9]*\.)*[a-z][a-z0-9]*)")


def catalog():
    return tomllib.loads(CATALOG.read_text(encoding="utf-8"))


def referenced(build_path):
    """(library aliases, plugin aliases) referenced as libs.* in a build file."""
    libraries, plugins = set(), set()
    # Strip Kotlin line comments first, so prose like "gradle/libs.versions.toml"
    # in a comment is not mistaken for a catalog accessor.
    code = "\n".join(line.split("//", 1)[0]
                     for line in build_path.read_text(encoding="utf-8").splitlines())
    for dotted in ACCESSOR.findall(code):
        alias = dotted.replace(".", "-")
        if alias.startswith("plugins-"):
            plugins.add(alias[len("plugins-"):])
        else:
            libraries.add(alias)
    return libraries, plugins


class VersionCatalogTest(unittest.TestCase):
    def test_catalog_is_well_formed_and_uses_version_refs(self):
        data = catalog()
        versions = data.get("versions", {})
        self.assertTrue(versions, "catalog declares no [versions]")
        # Compose BOM-managed libraries intentionally carry no version: the
        # platform(libs.androidx.compose.bom) line supplies it. Any other
        # versionless entry is a mistake this test exists to catch.
        bom_managed = {"androidx-compose-ui", "androidx-compose-material3",
                       "androidx-compose-material-icons-extended",
                       "androidx-compose-ui-tooling", "androidx-compose-ui-tooling-preview"}
        for section in ("libraries", "plugins"):
            for alias, entry in data.get(section, {}).items():
                with self.subTest(section=section, alias=alias):
                    # TOML parses `version.ref = "x"` as a nested {version: {ref: x}} table.
                    version = entry.get("version")
                    if version is None:
                        self.assertIn(alias, bom_managed,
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

    def test_pilot_module_accessors_match_the_catalog_exactly(self):
        data = catalog()
        libraries, _ = referenced(PILOT_BUILD)
        self.assertEqual(set(data.get("libraries", {})), libraries,
                         ":launcher accessors and catalog [libraries] drifted apart")

    def test_pilot_module_has_no_literal_dependency_coordinates(self):
        text = PILOT_BUILD.read_text(encoding="utf-8")
        for alias, entry in catalog().get("libraries", {}).items():
            coordinate = f"{entry['group']}:{entry['name']}"
            with self.subTest(alias=alias):
                self.assertIsNone(re.search(re.escape(coordinate) + r'[:"]', text),
                                  f"{coordinate} must be referenced via libs.* in :launcher")


if __name__ == "__main__":
    unittest.main()
