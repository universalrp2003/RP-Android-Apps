"""Every directory a FileProvider hands out must be declared in its paths XML.

`FileProvider.getUriForFile` throws IllegalArgumentException when the file is not
under a root declared in the provider's paths file. That crash only shows when a
user shares that exact file type, so the mapping from code to XML is pinned here:
for every active app whose manifest declares a FileProvider, each plain
subdirectory constructed under cacheDir/filesDir/external roots in Kotlin must be
covered by a matching `<cache-path>`/`<files-path>`/`<external-*>` entry (a path
of "" or "." covers the whole root), and the provider's meta-data XML must exist.

Scope notes, deliberately narrow and documented:
* Only settings.gradle.kts app modules are scanned (standalone variant builds
  such as secretmessage/wifi-test are their own lanes). Library modules are out.
* A "subdirectory" is a plain literal directory name in `File(<root>, "name")`:
  no path separator, no interpolation, no file extension. Dynamic file names and
  non-shared data directories are not candidates; the one known non-shared
  plain directory is allowlisted below with its reason.
"""

import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SETTINGS = ROOT / "settings.gradle.kts"
INCLUDE = re.compile(r'include\("(:[A-Za-z0-9_-]+)"\)')
PROJECT_DIR = re.compile(r'project\("(:[A-Za-z0-9_-]+)"\)\.projectDir = file\("([^"]+)"\)')
PROVIDER_TAG = re.compile(r"<provider\b[^>]*FileProvider[^>]*>", re.S)
PATHS_ENTRY = re.compile(r"<(cache-path|files-path|external-path|external-files-path|external-cache-path|root-path)\b[^>]*>")
SUBDIR_CONSTRUCTION = re.compile(
    r'\bFile\(\s*[A-Za-z0-9_.]*?(externalCacheDir|externalFilesDir|cacheDir|filesDir)\s*,\s*"([^"]+)"')

LIBRARY_MODULES = {":shared", ":shared-voice"}

# Plain subdirectories that are never handed to FileProvider:
# (module, root kind, subdir) -> reason
NOT_SHARED_ALLOWLIST = {
    (":rpastrology", "filesDir", "ephe"):
        "Swiss ephemeris data directory read by the native bridge, never shared",
}

# Which paths-XML tags can cover each Kotlin root kind.
ROOT_TAGS = {
    "cacheDir": {"cache-path"},
    "filesDir": {"files-path"},
    "externalCacheDir": {"external-cache-path", "external-path"},
    "externalFilesDir": {"external-files-path", "external-path"},
}


def module_dirs():
    settings = SETTINGS.read_text(encoding="utf-8")
    overrides = dict(PROJECT_DIR.findall(settings))
    dirs = {}
    for name in INCLUDE.findall(settings):
        if name in LIBRARY_MODULES:
            continue
        directory = ROOT / overrides.get(name, name.lstrip(":"))
        manifest = directory / "src" / "main" / "AndroidManifest.xml"
        if manifest.is_file() and "androidx.core.content.FileProvider" in manifest.read_text(
                encoding="utf-8"):
            dirs[name] = directory
    return dirs


def covered_entries(directory):
    """(tag, normalized path) for every entry of every paths XML in the module."""
    entries = []
    xml_dir = directory / "src" / "main" / "res" / "xml"
    if not xml_dir.is_dir():
        return entries
    for xml in xml_dir.glob("*.xml"):
        text = xml.read_text(encoding="utf-8")
        if "<paths" not in text:
            continue
        for tag_match in PATHS_ENTRY.finditer(text):
            path_match = re.search(r'\bpath="([^"]*)"', tag_match.group(0))
            path = path_match.group(1) if path_match else ""
            entries.append((tag_match.group(1), path.strip().strip("/")))
    return entries


def is_covered(entries, root_kind, subdir):
    for tag, path in entries:
        if tag not in ROOT_TAGS[root_kind]:
            continue
        if path in ("", "."):
            return True
        if subdir == path or subdir.startswith(path + "/"):
            return True
    return False


def plain_subdirs(directory):
    """(root kind, subdir) pairs built as File(<root>, "plain-name") in main sources."""
    found = set()
    sources = directory / "src" / "main"
    for kotlin in sources.rglob("*.kt"):
        for root_kind, name in SUBDIR_CONSTRUCTION.findall(kotlin.read_text(encoding="utf-8")):
            if "/" not in name and "$" not in name and "." not in name and len(name) >= 2:
                found.add((root_kind, name))
    return found


class FileProviderPathsTest(unittest.TestCase):
    def test_the_scan_finds_the_provider_apps(self):
        self.assertGreaterEqual(len(module_dirs()), 4,
                                "only found a few FileProvider apps; the scan is broken")

    def test_provider_metadata_xml_exists(self):
        missing = []
        for name, directory in sorted(module_dirs().items()):
            manifest = (directory / "src" / "main" / "AndroidManifest.xml").read_text(
                encoding="utf-8")
            provider = PROVIDER_TAG.search(manifest)
            self.assertIsNotNone(provider, f"{name}: FileProvider tag not parseable")
            # The paths resource lives in the provider's <meta-data> child element.
            element_end = manifest.find("</provider>", provider.end())
            element = manifest[provider.start():element_end if element_end != -1 else provider.end() + 400]
            resource = re.search(r'@xml/([A-Za-z0-9_]+)', element)
            if not resource:
                missing.append(f"{name}: provider has no @xml meta-data resource")
                continue
            xml_file = directory / "src" / "main" / "res" / "xml" / f"{resource.group(1)}.xml"
            if not xml_file.is_file():
                missing.append(f"{name}: missing {xml_file.relative_to(ROOT)}")
        self.assertEqual([], missing, "; ".join(missing))

    def test_every_constructed_subdirectory_is_covered(self):
        offenders = []
        for name, directory in sorted(module_dirs().items()):
            entries = covered_entries(directory)
            for root_kind, subdir in sorted(plain_subdirs(directory)):
                if (name, root_kind, subdir) in NOT_SHARED_ALLOWLIST:
                    continue
                if not is_covered(entries, root_kind, subdir):
                    offenders.append(
                        f"{name}: File({root_kind}, \"{subdir}\") has no covering paths entry")
        self.assertEqual([], offenders,
                         "FileProvider would throw for these directories: " + "; ".join(offenders)
                         + " — add a matching <cache-path>/<files-path> entry to the module's "
                           "paths XML (or allowlist the directory above with a reason)")


if __name__ == "__main__":
    unittest.main()
