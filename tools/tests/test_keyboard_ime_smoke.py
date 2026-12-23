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
"""

import ast
import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
SCRIPT = ROOT / "tamilkeyboard" / "tools" / "ime-smoke.py"
TEST_ROOT = ROOT / "tamilkeyboard" / "app" / "src" / "androidTest"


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


if __name__ == "__main__":
    unittest.main()
