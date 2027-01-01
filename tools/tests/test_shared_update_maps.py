"""The two update-path maps in `shared/` must describe the same apps.

`shared/` has no Gradle module and therefore no Kotlin test source set, so nothing exercises
`OfficialReleaseVersion.assetPrefixes` or `AppUpdates.ids`. They are the same fifteen apps written
twice, in opposite directions:

    assetPrefixes:  "smsguard" -> "SMS-Guard"     (app id -> release asset prefix)
    ids:            "SMS-Guard" -> "smsguard"     (display prefix -> app id)

They agree today. Nothing fails if they stop agreeing, and the failure mode is silent:
`AppUpdates.Control` returns early on an unknown prefix, so the app simply stops telling users that
an update exists. This test reads both literal maps and compares them.

See docs/investigations/2026-12-shared-update-coverage.md.
"""

import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
SHARED = ROOT / "shared" / "src" / "main" / "java" / "com" / "universalrp" / "updates"
OFFICIAL = SHARED / "OfficialReleaseVersion.kt"
APP_UPDATES = SHARED / "AppUpdates.kt"
SISTER_APPS = SHARED / "SisterApps.kt"
TVGUARD_MAIN = ROOT / "tvguard/app/src/main/java/com/universalrp/tvguard/ui/MainActivity.kt"
TVGUARD_GRADLE = ROOT / "tvguard/app/build.gradle.kts"

# `assetPrefixes` uses `"id" to "Prefix",` pairs inside a mapOf(...).
ASSET_PAIR = re.compile(r'"([a-z]+)"\s+to\s+"([A-Za-z0-9-]+)"')
# `ids` uses the same syntax with the two sides swapped in meaning.
IDS_PAIR = re.compile(r'"([A-Za-z0-9-]+)"\s+to\s+"([a-z]+)"')
SISTER_ID = re.compile(r'\bid\s*=\s*"([a-z]+)"')

# Apps absent from the shared notice: Disabler uses a module-local catalog adapter, Store
# owns its update flow, the two notebook apps use their own catalog checks, RP Astrology
# (joined the public catalogue at 0.8.6) has no self-update notice wired yet, and the seven
# standalone-module apps (Announcer, Voice/Speech engines, Smart Gallery, Kurippu, Tamilan
# Keyboard, Phone to Phone) joined the SisterApps About directory in the 2026-12-29 About
# sync without wiring the shared AppUpdates notice.
EXCLUDED_FROM_SELF_UPDATE = {"appdisabler", "tamilanstore", "weeklymoney", "dailycollection", "rpastrology",
                             "announcer", "voiceengine", "speechengine", "smartgallery",
                             "kurippu", "tamilkeyboard", "phonetophone", "sitekanakku"}


def asset_prefixes():
    """app id -> asset prefix."""
    return dict(ASSET_PAIR.findall(OFFICIAL.read_text(encoding="utf-8")))


def display_ids():
    """display prefix -> app id."""
    return dict(IDS_PAIR.findall(APP_UPDATES.read_text(encoding="utf-8")))


def sister_app_ids():
    return set(SISTER_ID.findall(SISTER_APPS.read_text(encoding="utf-8")))


class SharedUpdateMapTest(unittest.TestCase):
    def test_the_parser_actually_finds_the_maps(self):
        """Guard against a regex that silently matches nothing and passes every check below."""
        prefixes = asset_prefixes()
        ids = display_ids()
        self.assertGreaterEqual(len(prefixes), 13, f"parsed only {sorted(prefixes)}")
        self.assertGreaterEqual(len(ids), 13, f"parsed only {sorted(ids)}")
        self.assertGreaterEqual(len(sister_app_ids()), 16,
                                f"parsed only {sorted(sister_app_ids())}")

    def test_both_maps_name_the_same_apps(self):
        by_prefix = set(asset_prefixes())
        by_display = set(display_ids().values())
        self.assertEqual(
            by_prefix, by_display,
            "OfficialReleaseVersion.assetPrefixes and AppUpdates.ids disagree: "
            f"only in assetPrefixes={sorted(by_prefix - by_display)}, "
            f"only in ids={sorted(by_display - by_prefix)}")

    def test_every_self_updating_app_exists_in_sister_apps(self):
        known = sister_app_ids()
        for app_id in sorted(asset_prefixes()):
            with self.subTest(app_id=app_id):
                self.assertIn(app_id, known,
                              f"assetPrefixes has {app_id!r}, which SisterApps does not list")

    def test_only_the_expected_apps_are_left_out(self):
        """An app silently dropping out of the update list is the failure this pins."""
        missing = sister_app_ids() - set(asset_prefixes())
        self.assertEqual(
            EXCLUDED_FROM_SELF_UPDATE, missing,
            "the set of apps excluded from the automatic update check changed; update "
            "EXCLUDED_FROM_SELF_UPDATE and the investigation doc if that is intended")

    def test_tv_guard_uses_the_shared_notice_and_release_asset_identity(self):
        ids = display_ids()
        prefixes = asset_prefixes()
        source = TVGUARD_MAIN.read_text(encoding="utf-8")
        gradle = TVGUARD_GRADLE.read_text(encoding="utf-8")
        self.assertEqual(ids.get("Android-TV-Guard"), "tvguard")
        self.assertEqual(prefixes.get("tvguard"), "Android-TV-Guard")
        self.assertIn('AppUpdates.Control("Android-TV-Guard", automatic = true)', source)
        self.assertRegex(gradle, r'versionCode\s*=\s*if \(upgradeFixture\) 1 else 20')
        self.assertRegex(gradle, r'versionName\s*=\s*if \(upgradeFixture\) "1\.0" else "1\.5\.13"')

    def test_the_expected_asset_naming_convention_is_uniform(self):
        """`expectedAssetName` hardcodes `-v<version>.apk`; the prefixes must not embed a version."""
        for app_id, prefix in sorted(asset_prefixes().items()):
            with self.subTest(app_id=app_id):
                self.assertNotRegex(prefix, r"\d",
                                    f"{app_id}: asset prefix {prefix!r} contains a digit, so it "
                                    "cannot be combined with a version at runtime")
                self.assertEqual(prefix, prefix.strip())


if __name__ == "__main__":
    unittest.main()
