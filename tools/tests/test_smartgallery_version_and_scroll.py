"""Smart Gallery: version text must be derived, and scroll must survive navigation.

Owner device test of the 0.11 candidate (24 Dec 2026) found Settings showing a
hardcoded "0.10" and selection lists resetting scroll to the top on return.
These pins keep both regressions out: the version comes from the installed
package, and the grid/library scroll states live in a saveable-state holder
instead of a `key(...)` block that disposes them on navigation.
"""
import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
MAIN = ROOT / "smartgallery/app/src/main/java/com/universalrp/smartgallery/MainActivity.kt"
ABOUT = ROOT / "smartgallery/app/src/main/java/com/universalrp/smartgallery/About.kt"


class VersionIsDerived(unittest.TestCase):
    def test_no_hardcoded_version_literal_next_to_the_app_name(self) -> None:
        for path in (MAIN, ABOUT):
            text = path.read_text(encoding="utf-8")
            self.assertEqual([], re.findall(r'Smart Gallery[^"\n]*\d+\.\d+', text), str(path))

    def test_version_comes_from_the_installed_package(self) -> None:
        self.assertIn("derivedVersionName", MAIN.read_text(encoding="utf-8"))
        about = ABOUT.read_text(encoding="utf-8")
        self.assertIn("getPackageInfo", about)
        self.assertIn("derivedVersionName()", about)


class ScrollPositionsSurviveNavigation(unittest.TestCase):
    def test_main_activity_uses_a_saveable_state_holder(self) -> None:
        text = MAIN.read_text(encoding="utf-8")
        self.assertIn("rememberSaveableStateHolder", text)
        self.assertIn("SaveableStateProvider", text)

    def test_grid_state_is_not_disposed_by_a_key_block(self) -> None:
        self.assertNotIn("key(tab, category, folder, query)", MAIN.read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()
