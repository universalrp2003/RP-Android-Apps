"""Keep ime-smoke.py's expected test counts in step with the test classes.

The emulator smoke script asserts an exact test count per instrumentation
class. That is a reasonable check, but a pinned count silently stops matching
when a test is added — and then a fully green run fails the step. It happened
twice in this repository: first in the Secret Message emulator script (see
EmulatorTestCountsMatchTest in test_phone_to_phone_no_text_wall.py), then here —
KeyboardLegacyVisualTest grew a second test while ime-smoke.py still waited
for a one-test OK line, so every --legacy run failed at the last step even
though both tests passed (23 December 2026).

EXPECTED_TESTS in the script is the single source the checks read; this guard
keeps it honest against the Java sources. When a test is added to one of
these classes, update EXPECTED_TESTS in the same commit.

The release variant's upgrade rehearsal had the same failure mode in its
other half: KeyboardUpgradeTest.verifyUpgradePreservesSettings pinned the
candidate versionName it expected on device ("1.1", from when the candidate
was 1.1) while releases moved on to 1.19, so every release-variant run failed
even though settings survived the upgrade (23 December 2026). The second
guard class below pins that expectation to build.gradle.kts, so a version
bump fails this suite locally instead of on the emulator.

The release variant then runs the full editor flow against the MINIFIED
release build using the DEBUG test APK. R8 stripped the R$id class the tests
reference at runtime, so the flow died with NoClassDefFoundError on its
second class (23 December 2026) — and renamed the other app classes (and
manifest-class members) the tests reference by name (FittingKeyButton,
KeyLayoutPolicy, KeyboardService.restricted). Manifest components keep their
class names via AGP's manifest rules, but not their members. proguard-rules
keeps the rest; the third guard class pins the R keep and computes the
referenced-class and referenced-member sets from the test sources, so a new
cross-reference fails this suite until its keep is added.
"""

import ast
import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
SCRIPT = ROOT / "tamilkeyboard" / "tools" / "ime-smoke.py"
TEST_ROOT = ROOT / "tamilkeyboard" / "app" / "src" / "androidTest"
BUILD_FILE = ROOT / "tamilkeyboard" / "app" / "build.gradle.kts"
UPGRADE_TEST = TEST_ROOT / "java/com/universalrp/tamilkeyboard/KeyboardUpgradeTest.java"
PROGUARD_RULES = ROOT / "tamilkeyboard" / "app" / "proguard-rules.pro"
MAIN_JAVA = ROOT / "tamilkeyboard" / "app" / "src" / "main/java/com/universalrp/tamilkeyboard"
MANIFEST = ROOT / "tamilkeyboard" / "app" / "src" / "main/AndroidManifest.xml"


def expected_tests():
    tree = ast.parse(SCRIPT.read_text(encoding="utf-8"))
    for node in tree.body:
        if isinstance(node, ast.Assign) and any(
                isinstance(target, ast.Name) and target.id == "EXPECTED_TESTS"
                for target in node.targets):
            return ast.literal_eval(node.value)
    raise AssertionError("EXPECTED_TESTS not found in ime-smoke.py")


def count_tests(class_name):
    files = list(TEST_ROOT.rglob(class_name + ".java")) + list(TEST_ROOT.rglob(class_name + ".kt"))
    if not files:
        raise AssertionError(f"{class_name} not found under {TEST_ROOT}")
    return sum(len(re.findall(r"@Test\b", f.read_text(encoding="utf-8"))) for f in files)


class ImeSmokeCountsMatchTest(unittest.TestCase):

    def test_expected_counts_match_the_classes(self):
        expected = expected_tests()
        self.assertTrue(expected, "EXPECTED_TESTS must not be empty")
        for class_name, count in expected.items():
            self.assertEqual(count_tests(class_name), count,
                             f"{class_name}: update EXPECTED_TESTS in ime-smoke.py")

    def test_every_expected_class_is_used_by_the_script(self):
        text = SCRIPT.read_text(encoding="utf-8")
        for class_name in expected_tests():
            # Once in EXPECTED_TESTS itself, and at least once more where the
            # script instruments or selects the class.
            self.assertGreaterEqual(text.count(class_name), 2, class_name)

    def test_no_hardcoded_one_test_ok_line_remains(self):
        text = SCRIPT.read_text(encoding="utf-8")
        for literal in ("'OK (1 test)'", '"OK (1 test)"', "'OK (2 tests)'", '"OK (2 tests)"'):
            self.assertNotIn(literal, text)


def build_version_name():
    match = re.search(r'versionName\s*=\s*"([^"]+)"', BUILD_FILE.read_text(encoding="utf-8"))
    if not match:
        raise AssertionError(f"versionName not found in {BUILD_FILE}")
    return match.group(1)


def version_expectation(method):
    segment = UPGRADE_TEST.read_text(encoding="utf-8").split(method, 1)[1]
    match = re.search(r'assertEquals\("([^"]+)",[^;]*?\.versionName\s*\)', segment)
    if not match:
        raise AssertionError(f"no versionName expectation in {method}")
    return match.group(1)


class UpgradeVersionExpectationTest(unittest.TestCase):

    def test_verify_expects_the_current_candidate_version(self):
        self.assertEqual(build_version_name(), version_expectation("verifyUpgradePreservesSettings"),
                         "update the expected versionName in KeyboardUpgradeTest with the release bump")

    def test_prepare_expects_the_frozen_public_10(self):
        # The workflow's download step pins the immutable Tamilan-Keyboard-v1.0.apk
        # by release tag and SHA-256, so the prepare half must keep expecting 1.0.
        self.assertEqual("1.0", version_expectation("preparePublic10Settings"))


def lane_test_files():
    """Instrumentation classes ime-smoke.py runs, including the upgrade pair."""
    files = []
    for name in set(expected_tests()) | {"KeyboardUpgradeTest"}:
        files += list(TEST_ROOT.rglob(name + ".java")) + list(TEST_ROOT.rglob(name + ".kt"))
    return files


def manifest_components():
    names = set()
    for raw in re.findall(r'android:name="([^"]+)"', MANIFEST.read_text(encoding="utf-8")):
        names.add(raw.rsplit(".", 1)[-1])
    return names


def referenced_main_classes():
    """Main-source classes named by the lane's tests (constants included;
    a keep for a merely-constant reference is harmless and conservative)."""
    main_classes = {p.stem for p in MAIN_JAVA.glob("*.java")}
    referenced = set()
    for path in lane_test_files():
        text = path.read_text(encoding="utf-8")
        for cls in main_classes:
            if re.search(r"\b" + re.escape(cls) + r"\b", text):
                referenced.add(cls)
    return referenced


def manifest_classes_with_member_refs():
    """Manifest classes the lane tests touch beyond a class literal; AGP's
    manifest rules keep their names but R8 still renames their members."""
    result = set()
    for path in lane_test_files():
        text = path.read_text(encoding="utf-8")
        for cls in manifest_components():
            for member in re.findall(r"\b" + re.escape(cls) + r"\.(\w+)", text):
                if member != "class":
                    result.add(cls)
    return result


class ReleaseKeepsRForTestApkTest(unittest.TestCase):

    def test_r_classes_are_kept_for_the_debug_test_apk(self):
        rules = PROGUARD_RULES.read_text(encoding="utf-8")
        self.assertIn("-keep class com.universalrp.tamilkeyboard.R { *; }", rules)
        self.assertIn("-keep class com.universalrp.tamilkeyboard.R$* { *; }", rules)


class ReleaseKeepsReferencedClassesTest(unittest.TestCase):

    def test_every_lane_referenced_app_class_is_kept(self):
        rules = PROGUARD_RULES.read_text(encoding="utf-8")
        # Manifest components keep their class names via AGP's manifest rules.
        required = referenced_main_classes() - manifest_components()
        self.assertTrue(required, "lane tests should reference some app classes")
        for cls in sorted(required):
            self.assertIn(f"-keep class com.universalrp.tamilkeyboard.{cls} {{ *; }}", rules,
                          f"{cls}: add a keep to proguard-rules.pro for the debug test APK")

    def test_manifest_class_members_referenced_by_the_lane_are_kept(self):
        rules = PROGUARD_RULES.read_text(encoding="utf-8")
        for cls in sorted(manifest_classes_with_member_refs()):
            self.assertIn(f"-keepclassmembers class com.universalrp.tamilkeyboard.{cls} {{ *; }}", rules,
                          f"{cls}: add a keepclassmembers rule to proguard-rules.pro for the debug test APK")


if __name__ == "__main__":
    unittest.main()
