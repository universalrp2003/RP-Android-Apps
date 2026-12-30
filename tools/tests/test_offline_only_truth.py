"""The catalog's offlineOnly flag must tell the truth about the INTERNET permission.

`site/catalog-v13.json` is what the Store and the website show every user. An app
marked `"offlineOnly": true` while its manifest declares
`android.permission.INTERNET` is a false promise; an app marked `false` with no
INTERNET permission cannot actually reach anything, so the flag is noise in the
other direction. This test parses the catalog and every active app's manifest and
fails when the two disagree.

Mapping a catalog entry to its module: settings modules are matched by their
namespace/applicationId, first exactly, then by prefix (published variants such as
`com.universalrp.weeklymoney.preview.notebook` and `.experimental` packages keep
the module's manifest). Phone to Phone is built outside settings.gradle.kts, so
its known app directory is scanned as an extra candidate.

Live feeds beyond the committed snapshots are regenerated from public release
metadata by tools/build_store_catalog.py; apps flipped to false here therefore
also belong in that script's honest-catalog override list, or the next Pages
regeneration silently reverts them.
"""

import json
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SETTINGS = ROOT / "settings.gradle.kts"
INCLUDE = re.compile(r'include\("(:[A-Za-z0-9_-]+)"\)')
PROJECT_DIR = re.compile(r'project\("(:[A-Za-z0-9_-]+)"\)\.projectDir = file\("([^"]+)"\)')
INTERNET_PERMISSION = re.compile(
    r'<uses-permission\b[^>]*android:name="android\.permission\.INTERNET"')

# Catalog ids allowed to be offlineOnly=false without an INTERNET permission.
# Empty today: every not-offline-only app really can reach the network. Adding an
# entry needs a comment saying what the app reaches without the permission.
NO_INTERNET_ALLOWLIST = {}

# Standalone app builds that are not settings.gradle.kts modules but are
# published apps with their own manifests.
EXTRA_APP_DIRS = [ROOT / "secretmessage" / "phone-to-phone" / "app"]


def module_dirs():
    settings = SETTINGS.read_text(encoding="utf-8")
    overrides = dict(PROJECT_DIR.findall(settings))
    dirs = {}
    for name in INCLUDE.findall(settings):
        dirs[name] = ROOT / overrides.get(name, name.lstrip(":"))
    return dirs


def gradle_text(directory):
    for candidate in (directory / "build.gradle.kts", directory / "build.gradle"):
        if candidate.is_file():
            return candidate.read_text(encoding="utf-8")
    return ""


def module_ids(directory):
    """All namespace/applicationId values a build file declares (they can differ)."""
    return re.findall(r'(?:namespace|applicationId)\s*=\s*"([^"]+)"', gradle_text(directory))


def manifest_of(directory):
    manifest = directory / "src" / "main" / "AndroidManifest.xml"
    return manifest if manifest.is_file() else None


def catalog_manifests():
    """catalog id -> manifest Path, matched by package id (exact, then prefix)."""
    by_id = {}
    for directory in list(module_dirs().values()) + EXTRA_APP_DIRS:
        manifest = manifest_of(directory)
        if manifest is not None:
            for app_id in module_ids(directory):
                by_id.setdefault(app_id, manifest)
    catalog = json.loads((ROOT / "site" / "catalog-v13.json").read_text(encoding="utf-8"))
    resolved = {}
    for app in catalog["apps"]:
        package = app["packageName"]
        manifest = by_id.get(package)
        if manifest is None:
            # A module may declare both a namespace and a shorter applicationId;
            # several prefix hits are fine when they all name the same manifest.
            candidates = {by_id[mid] for mid in by_id
                          if package.startswith(mid + ".") or mid.startswith(package + ".")}
            if len(candidates) == 1:
                manifest = candidates.pop()
        if manifest is not None:
            resolved[app["id"]] = (app, manifest)
    return catalog, resolved


class OfflineOnlyTruthTest(unittest.TestCase):
    def test_the_scan_finds_the_catalog_and_its_manifests(self):
        """A silent scan of nothing would pass for free."""
        catalog, resolved = catalog_manifests()
        self.assertGreaterEqual(len(catalog["apps"]), 20)
        self.assertGreaterEqual(len(resolved), 20,
                                f"only resolved {len(resolved)} catalog entries to manifests")

    def test_every_catalog_entry_resolves_to_a_manifest(self):
        catalog, resolved = catalog_manifests()
        missing = sorted(app["id"] for app in catalog["apps"] if app["id"] not in resolved)
        self.assertEqual([], missing,
                         "catalog entries without a manifest in this repo: " + ", ".join(missing))

    def test_offline_only_true_never_holds_the_internet_permission(self):
        _, resolved = catalog_manifests()
        liars = []
        for app_id, (app, manifest) in sorted(resolved.items()):
            if app["offlineOnly"] and INTERNET_PERMISSION.search(
                    manifest.read_text(encoding="utf-8")):
                liars.append(f"{app_id} ({manifest.relative_to(ROOT)})")
        self.assertEqual([], liars,
                         "marked offlineOnly=true but declaring INTERNET: " + "; ".join(liars)
                         + " — flip the catalog entry to false (and add the id to the "
                           "honest-catalog override in tools/build_store_catalog.py)")

    def test_offline_only_false_really_holds_the_internet_permission(self):
        _, resolved = catalog_manifests()
        fakers = []
        for app_id, (app, manifest) in sorted(resolved.items()):
            if not app["offlineOnly"] and app_id not in NO_INTERNET_ALLOWLIST and not INTERNET_PERMISSION.search(
                    manifest.read_text(encoding="utf-8")):
                fakers.append(f"{app_id} ({manifest.relative_to(ROOT)})")
        self.assertEqual([], fakers,
                         "marked offlineOnly=false without INTERNET permission: "
                         + "; ".join(fakers)
                         + " — either the manifest is wrong or the app belongs on "
                           "NO_INTERNET_ALLOWLIST with a written reason")


if __name__ == "__main__":
    unittest.main()
