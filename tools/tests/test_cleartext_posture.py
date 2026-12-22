"""Every app must state its cleartext-traffic posture, and changes must be conscious.

`minSdk` is 26 (29 for Vocal Remover), so an app that does not declare
`android:usesCleartextTraffic` gets the *legacy* platform default: plaintext allowed on API 26
and 27, blocked from API 28. That is a split behaviour nobody intends, so the set of apps
sitting in it is pinned here rather than left to memory.

See docs/investigations/2026-12-cleartext-posture.md for the reasoning and the two follow-ups.
"""

import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
SETTINGS = ROOT / "settings.gradle.kts"
INCLUDE = re.compile(r'include\("(:[A-Za-z0-9_-]+)"\)')
PROJECT_DIR = re.compile(r'project\("(:[A-Za-z0-9_-]+)"\)\.projectDir = file\("([^"]+)"\)')
APPLICATION_TAG = re.compile(r"<application\b[^>]*>", re.S)
DECLARED = re.compile(r'android:usesCleartextTraffic="(true|false)"')

# Ramesh Radio is deliberately permissive: 202 of 616 seeded stations are plain http.
DELIBERATELY_PERMISSIVE = {":radio"}

# These apps send nothing private over plaintext today, but they do not say so, so on API 26/27
# the platform would permit it. Shrinking this set is always allowed; growing it is a decision.
UNDECLARED = {
    ":speechengine",  # Offline only, no INTERNET permission.
    ":cleaner",          # Live Guard — see the custom-AI-endpoint bug in the investigation doc
    ":equalizer",
    ":oorarivippu",
    ":smsguard",
    ":voicenotes",
    ":expensetracker",
    ":vasanthi",
    ":podcast",
    ":launcher",
    ":appdisabler",
    ":tvguard",
    ":secretmessage",    # product/ — the published build comes from wifi-test/, which has no manifest
    ":shared",           # library module: empty manifest merges nothing; apps declare their own
    ":shared-voice",     # library module: empty manifest merges nothing; apps declare their own
}


def manifests():
    settings = SETTINGS.read_text(encoding="utf-8")
    overrides = dict(PROJECT_DIR.findall(settings))
    found = {}
    for name in INCLUDE.findall(settings):
        directory = ROOT / overrides.get(name, name.lstrip(":"))
        manifest = directory / "src" / "main" / "AndroidManifest.xml"
        if manifest.is_file():
            found[name] = manifest
    return found


def declared_values():
    """Map module -> 'true'/'false'/None, read only from the <application> tag itself."""
    values = {}
    for name, manifest in manifests().items():
        text = manifest.read_text(encoding="utf-8")
        tag = APPLICATION_TAG.search(text)
        match = DECLARED.search(tag.group(0)) if tag else None
        values[name] = match.group(1) if match else None
    return values


class CleartextPostureTest(unittest.TestCase):
    def test_the_manifest_scan_finds_the_apps_at_all(self):
        """A silent scan of nothing would make every assertion below pass for free."""
        values = declared_values()
        self.assertGreaterEqual(len(values), 18, f"only found {len(values)} manifests")
        self.assertIn(":radio", values)
        self.assertIn(":cleaner", values)

    def test_cleartext_is_turned_off_explicitly_where_it_is_off(self):
        values = declared_values()
        explicit_false = {m for m, v in values.items() if v == "false"}
        self.assertGreaterEqual(len(explicit_false), 7,
                                f"only {len(explicit_false)} apps declare cleartext off: "
                                f"{sorted(explicit_false)}")
        for module in sorted(explicit_false):
            with self.subTest(module=module):
                self.assertNotIn(module, DELIBERATELY_PERMISSIVE,
                                 f"{module} declares cleartext off but is listed as permissive")

    def test_the_permissive_set_is_exactly_radio(self):
        """Radio streams plain http on purpose; nothing else may opt in silently."""
        values = declared_values()
        permissive = {m for m, v in values.items() if v == "true"}
        self.assertEqual(DELIBERATELY_PERMISSIVE, permissive,
                         "an app changed its cleartext posture without updating "
                         "docs/investigations/2026-12-cleartext-posture.md and PRIVACY.md")

    def test_no_new_app_joins_the_undeclared_set(self):
        values = declared_values()
        undeclared = {m for m, v in values.items() if v is None}
        new = sorted(undeclared - UNDECLARED)
        self.assertEqual([], new,
                         "these apps do not declare android:usesCleartextTraffic, so on API 26/27 "
                         "plaintext is allowed by the platform default: " + ", ".join(new)
                         + " — declare it explicitly")
        self.assertEqual([], sorted(UNDECLARED - undeclared),
                         "these apps now declare cleartext explicitly; remove them from "
                         "UNDECLARED so the pin cannot drift")

    def test_network_security_configs_are_named_as_evidence(self):
        """Documents the current fact: there are none, and the attribute carries the posture."""
        configs = list(ROOT.glob("*/**/res/xml/network_security_config.xml"))
        if configs:
            self.skipTest(f"network security configs now exist: {len(configs)} — update the doc")
        self.assertFalse([c for c in ROOT.rglob("network_security_config.xml") if ".git" not in c.parts])


if __name__ == "__main__":
    unittest.main()
