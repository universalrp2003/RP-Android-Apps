"""A publish script's "previous version" assertion must match the tag history it claims.

The per-version publish scripts (`tools/publish_*.py`, `tools/promote_verified_*.py`) are
deliberately not refactored into one parameterised tool: each one is a receipt for exactly one
release, it hard-asserts the digests it saw, and rewriting a shipped receipt would destroy the
only record that it did what it said. They are near-identical, and that is the point — you can
diff two of them and read the whole release.

What can silently rot is the *chain*. `publish_liveguard_312.py` asserts that the published APK it
compares permissions against is 3.05, because 3.06-3.11 were never tagged. Nothing checked that
before, so a typo there would have made a release receipt wrong while still passing.

These are static checks over files and git tags; they need no Android toolchain.
"""

import pathlib
import re
import subprocess
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
TOOLS = ROOT / "tools"

TAG_IN_SCRIPT = re.compile(r"'(live[a-z-]*-v\d+\.\d+)'")
PREVIOUS_ASSERTED = re.compile(r"versionName='(\d+\.\d+)'\"\s*in public_badging")
FAMILY = re.compile(r"^publish_([a-z]+)_(\d{3})\.py$")


def tags():
    out = subprocess.run(["git", "-C", str(ROOT), "tag"], capture_output=True, text=True)
    return {t.strip() for t in out.stdout.splitlines() if t.strip()}


def liveguard_publishers():
    """{version_tuple: path} for tools/publish_liveguard_<NNN>.py."""
    found = {}
    for path in sorted(TOOLS.glob("publish_liveguard_*.py")):
        match = FAMILY.match(path.name)
        if not match:
            continue
        digits = match.group(2)
        found[(int(digits[0]), int(digits[1:]))] = path
    return found


def version_text(pair):
    return f"{pair[0]}.{pair[1]:02d}"


class PublishReceiptChainTest(unittest.TestCase):
    def test_the_scan_finds_the_publishers(self):
        publishers = liveguard_publishers()
        self.assertGreaterEqual(len(publishers), 5,
                                f"only found {sorted(version_text(p) for p in publishers)}")

    def test_each_publisher_names_a_tag_that_exists(self):
        known = tags()
        for pair, path in sorted(liveguard_publishers().items()):
            with self.subTest(script=path.name):
                named = set(TAG_IN_SCRIPT.findall(path.read_text(encoding="utf-8")))
                self.assertTrue(named, f"{path.name} names no release tag")
                for tag in named:
                    self.assertIn(tag, known,
                                  f"{path.name} names {tag}, which is not a tag in this repository")

    def test_the_tag_matches_the_version_in_the_filename(self):
        for pair, path in sorted(liveguard_publishers().items()):
            with self.subTest(script=path.name):
                named = TAG_IN_SCRIPT.findall(path.read_text(encoding="utf-8"))
                self.assertTrue(named)
                version = version_text(pair)
                self.assertTrue(
                    any(tag.endswith("v" + version) for tag in named),
                    f"{path.name} is version {version} but names {sorted(named)}")

    def test_previous_version_assertion_is_reachable(self):
        """The 'previous public' it compares against must be a real earlier release.

        This is what caught the 3.06-3.11 gap: `publish_liveguard_312.py` compares against 3.05
        because that is the last tag before 3.12, not because it is the previous script.
        """
        released = set()
        for tag in tags():
            match = re.match(r"live-guard-v(\d+)\.(\d+)$", tag)
            if match:
                released.add(f"{int(match.group(1))}.{match.group(2)}")

        for pair, path in sorted(liveguard_publishers().items()):
            text = path.read_text(encoding="utf-8")
            match = PREVIOUS_ASSERTED.search(text)
            if not match:
                continue
            previous = match.group(1)
            version = version_text(pair)
            with self.subTest(script=path.name, previous=previous):
                self.assertNotEqual(previous, version,
                                    f"{path.name} compares against itself")
                self.assertLess(float(previous), float(version),
                                f"{path.name} compares against a newer build ({previous})")
                self.assertIn(previous, released,
                              f"{path.name} compares against {previous}, which was never tagged")
                # Nothing between `previous` and this version may have been published unseen.
                skipped = sorted(v for v in released
                                 if float(previous) < float(v) < float(version))
                self.assertEqual([], skipped,
                                 f"{path.name} skips over published versions {skipped}")

    def test_publishers_refuse_to_run_on_a_dirty_source(self):
        """A receipt that cannot prove which commit produced the APK is not a receipt."""
        for pair, path in sorted(liveguard_publishers().items()):
            with self.subTest(script=path.name):
                text = path.read_text(encoding="utf-8")
                self.assertIn("git", text)
                self.assertRegex(text, r"diff.*--exit-code|status.*--porcelain",
                                 f"{path.name} does not verify the working tree is clean")


if __name__ == "__main__":
    unittest.main()
