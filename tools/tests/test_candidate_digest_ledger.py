"""`docs/candidate-build-digests.md` must accumulate run sections, never be overwritten.

The Build APK record step used to write it with `{ ... } > "$RECORD"`, so every candidate build
deleted the runs before it. The ledger's whole purpose is tying a device test to one APK digest, so
losing an older run's rows destroys the evidence the step exists to produce.
"""

from pathlib import Path
import re
import sys
import unittest

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools"))

import merge_candidate_digests as ledger  # noqa: E402

LEGACY = """# Candidate build digests

- Workflow run: 100
- Source commit: aaa
- Ref: refs/heads/arena/x
- Built (UTC): 2027-01-01T09:00:00Z
- Apps built in this run: cleaner radio
- Note: candidate build output only. GitHub publication is not Play Protect approval.

| File | Bytes | SHA-256 |
| --- | --- | --- |
| `cleaner/build/outputs/apk/release/CleanSweep-v3.23.apk` | 2923752 | `bbb` |
"""


def section(run: int, apk: str, size: int = 1000) -> str:
    return (
        f"## Run {run} · 2027-01-01T1{run % 6}:00:00Z\n\n"
        "- Source commit: c\n- Ref: refs/heads/arena/x\n\n"
        "| File | Bytes | SHA-256 |\n| --- | --- | --- |\n"
        f"| `cleaner/build/outputs/apk/release/{apk}.apk` | {size} | `sha{run}` |\n"
    )


def run_ids(text: str) -> list[str]:
    """The run numbers of the sections in file order, which must be newest first."""
    return [line.split()[2] for line in text.splitlines() if line.startswith("## Run ")]


class WorkflowStepTest(unittest.TestCase):
    def setUp(self):
        self.workflow = (ROOT / ".github/workflows/build-apk.yml").read_text(encoding="utf-8")
        self.step = (self.workflow.split("      - name: Record candidate APK digests", 1)[1]
                     .split("\n      - name:", 1)[0])

    def test_the_step_never_redirects_the_ledger_with_a_single_arrow(self):
        # Any redirect into the ledger — one arrow or two — is the bug.
        self.assertIsNone(re.search(r">\s*\"\$RECORD\"", self.step), self.step)
        self.assertIn('> "$SECTION"', self.step)

    def test_the_step_appends_through_the_versioned_tool(self):
        self.assertIn('python3 tools/merge_candidate_digests.py --record "$RECORD" --section "$SECTION"',
                      self.step)

    def test_a_digest_push_cannot_trigger_another_candidate_build(self):
        # The step commits the ledger back to the branch. If that path were still a trigger, each
        # push would start a run that appends a section and pushes again, and it would never settle.
        ignored = self.workflow.split("paths-ignore:", 1)[1].split("workflow_dispatch:", 1)[0]
        self.assertIn('- "docs/candidate-build-digests.md"', ignored)

    def test_the_ledger_is_not_recorded_as_a_version_bearing_exception(self):
        # tools/tests/test_ci_scope.py forbids the broad forms; this pins that only the one file is added.
        ignored = self.workflow.split("paths-ignore:", 1)[1].split("workflow_dispatch:", 1)[0]
        for forbidden in ('- "docs/**"', '- "**/*.md"', '- "AGENTS.md"'):
            self.assertNotIn(forbidden, ignored)


class MergeTest(unittest.TestCase):
    def test_a_new_run_keeps_the_rows_of_the_run_before_it(self):
        merged = ledger.merge(LEGACY, section(200, "CleanSweep-v3.24"), "200")
        self.assertIn("CleanSweep-v3.23.apk", merged)
        self.assertIn("CleanSweep-v3.24.apk", merged)
        self.assertEqual(["200", "100"], run_ids(merged))

    def test_the_same_run_is_replaced_rather_than_duplicated(self):
        once = ledger.merge(LEGACY, section(200, "CleanSweep-v3.24"), "200")
        twice = ledger.merge(once, section(200, "CleanSweep-v3.24", size=1001), "200")
        self.assertEqual(["200", "100"], run_ids(twice))
        self.assertNotIn("| 1000 |", twice)
        self.assertIn("| 1001 |", twice)

    def test_a_retried_job_on_a_fresh_ledger_still_leaves_one_section(self):
        merged = ledger.merge("", section(300, "A"), "300")
        merged = ledger.merge(merged, section(300, "A"), "300")
        self.assertEqual(["300"], run_ids(merged))

    def test_only_the_newest_sections_survive(self):
        text = ""
        for run in range(1, 13):
            text = ledger.merge(text, section(run, f"App{run}"), str(run), keep=4)
        self.assertEqual(["12", "11", "10", "9"], run_ids(text))
        self.assertNotIn("App8", text)
        self.assertEqual(1, len([line for line in text.splitlines() if line.startswith("# Candidate")]))

    def test_pruning_is_stated_rather_than_silent(self):
        # The header says the file is a window, so a reader who needs an older run goes to that run's
        # job summary instead of assuming the ledger is complete.
        self.assertIn("prunes older ones past the newest", ledger.INTRO)
        self.assertIn("job summary", ledger.INTRO)

    def test_the_preamble_is_ownership_text_not_one_run_metadata(self):
        merged = ledger.merge(LEGACY, section(200, "X"), "200")
        preamble = merged.split("## Run 200", 1)[0]
        self.assertIn("# Candidate build digests", preamble)
        self.assertNotIn("- Workflow run:", preamble)
        self.assertNotIn("| File | Bytes | SHA-256 |", preamble)

    def test_a_section_naming_another_run_is_refused(self):
        with self.assertRaises(ValueError):
            ledger.merge("", section(200, "X"), "999")

    def test_a_section_without_a_run_header_is_refused(self):
        with self.assertRaises(ValueError):
            ledger.merge("", "# Candidate build digests\n", "200")

    def test_keep_below_one_is_refused(self):
        with self.assertRaises(ValueError):
            ledger.merge("", section(200, "X"), "200", keep=0)


class RepositoryLedgerTest(unittest.TestCase):
    def setUp(self):
        self.text = (ROOT / "docs/candidate-build-digests.md").read_text(encoding="utf-8")

    def test_the_ledger_now_holds_more_than_one_run(self):
        self.assertGreaterEqual(len([l for l in self.text.splitlines() if l.startswith("## Run ")]), 2)

    def test_the_324_candidate_rows_the_truncation_destroyed_are_back(self):
        # Written by run 53127856693 for source efc2443ea and stranded on the working branch when the
        # step's `>` overwrote the file again. Note the 2,924,144-byte candidate against the
        # 2,924,168-byte published asset: a rebuild, which is exactly why the two must coexist.
        self.assertIn("<!-- candidate-run: 53127856693 -->", self.text)
        self.assertIn("| `cleaner/build/outputs/apk/release/CleanSweep-v3.24.apk` | 2924144 |", self.text)
        self.assertIn("| `cleaner/build/outputs/apk/release/CleanSweep-v3.23.apk` | 2923752 |", self.text)

    def test_every_section_carries_the_marker_that_makes_it_replaceable(self):
        for run in [line.split()[2] for line in self.text.splitlines() if line.startswith("## Run ")]:
            self.assertIn(f"<!-- candidate-run: {run} -->", self.text, f"run {run} has no marker")


if __name__ == "__main__":
    unittest.main()
