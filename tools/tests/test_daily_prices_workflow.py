"""The daily-price publisher writes one file to one orphan branch, and never anything else.

The app reads the same URL this workflow writes, so the two sides are pinned against each other here:
a branch rename, a `site/**` write, or a `main` push would either break Live Guard's price alerts in
silence or rebuild Pages twice a day. Both are the kind of failure nobody notices until an owner hears
"gold went up" read out from a stale number, so the workflow is checked as a contract.
"""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
WORKFLOW = ROOT / ".github/workflows/liveguard-daily-prices.yml"
FETCHER = ROOT / "tools/fetch_daily_prices.py"
REPO = ROOT / "cleaner/src/main/java/com/universalrp/cleansweep/data/DailyPricesRepo.kt"
BRANCH = "daily-prices"


class ReadsTheWorkflow(unittest.TestCase):
    """Comments are excluded from `code`, because the header explains what the workflow refuses to do."""

    @classmethod
    def setUpClass(cls):
        cls.text = WORKFLOW.read_text(encoding="utf-8")
        cls.code = "\n".join(line for line in cls.text.splitlines()
                             if not line.strip().startswith("#"))
        cls.step_names = [line.strip()[len("- name: "):].strip()
                          for line in cls.text.splitlines() if line.strip().startswith("- name: ")]


class WorkflowShape(ReadsTheWorkflow):
    def test_the_file_exists_and_names_itself(self):
        self.assertTrue(WORKFLOW.is_file(), "Live Guard's price publisher workflow is missing")
        self.assertIn("name: Live Guard daily prices", self.text)

    def test_it_runs_on_a_schedule_and_on_demand_only(self):
        self.assertIn("schedule:", self.text)
        self.assertIn("workflow_dispatch:", self.text)
        self.assertNotIn("push:", self.code)
        self.assertNotIn("pull_request", self.code)

    def test_it_only_ever_runs_in_the_real_repository(self):
        self.assertIn(f"if: github.repository == 'universalrp2003/{ROOT.name}'", self.text)

    def test_it_cannot_run_two_publishes_at_once_and_never_cancels_one_midway(self):
        self.assertIn("concurrency:", self.text)
        self.assertIn("group: liveguard-daily-prices", self.text)
        self.assertIn("cancel-in-progress: false", self.text)

    def test_it_is_bounded_in_time_and_scope(self):
        self.assertIn("timeout-minutes: 12", self.text)
        self.assertIn("contents: write", self.text)
        self.assertNotIn("secrets.", self.code)
        self.assertNotIn("pull-requests:", self.code)

    def test_the_fetcher_tests_run_before_the_tree_is_switched_to_the_orphan_branch(self):
        """On `daily-prices` the tools directory does not exist, so a late test step would test nothing."""
        test_at = next(index for index, name in enumerate(self.step_names) if "Test the fetcher" in name)
        switch_at = next(index for index, name in enumerate(self.step_names) if "Switch to the" in name)
        self.assertLess(test_at, switch_at, "the fetcher's own tests must run while tools/ still exists")
        self.assertIn("-m unittest discover", self.code)
        self.assertIn("test_fetch_daily_prices.py", self.code)

    def test_the_script_survives_the_branch_switch(self):
        self.assertIn(f'cp tools/{FETCHER.name} "$RUNNER_TEMP/{FETCHER.name}"', self.code)
        self.assertIn(f'python3 "$RUNNER_TEMP/{FETCHER.name}"', self.code)

    def test_the_branch_is_created_as_an_orphan_when_it_does_not_exist_yet(self):
        self.assertIn(f"BRANCH={BRANCH}", self.code)
        self.assertIn('git ls-remote --exit-code --heads origin "$BRANCH"', self.code)
        self.assertIn('git checkout --orphan "$BRANCH"', self.code)
        self.assertIn("git rm -rf --cached .", self.code)

    def test_only_the_price_file_is_ever_staged(self):
        self.assertIn("git add daily-prices.json", self.code)
        self.assertNotIn("git add -A", self.code)
        self.assertNotIn("git add .", self.code)

    def test_it_never_touches_main_or_the_pages_tree(self):
        self.assertNotIn("site/", self.code)
        self.assertNotIn("HEAD:main", self.code)
        self.assertNotIn("--force", self.code)
        # A collision is resolved by rebasing onto the newer snapshot, never by overwriting it.
        self.assertIn(f"git pull --rebase origin {BRANCH}", self.code)
        self.assertIn(f"git push origin HEAD:{BRANCH}", self.code)

    def test_an_unchanged_file_is_not_committed(self):
        self.assertIn("git diff --cached --quiet", self.code)

    def test_the_file_is_checked_immediately_before_it_is_committed(self):
        self.assertIn("--check --output daily-prices.json", self.code)
        check_at = next(index for index, name in enumerate(self.step_names) if "Check the file" in name)
        commit_at = next(index for index, name in enumerate(self.step_names) if "Commit only" in name)
        self.assertLess(check_at, commit_at)


class ProducerAndAppAgree(ReadsTheWorkflow):
    def test_the_app_reads_the_branch_this_workflow_publishes(self):
        source = REPO.read_text(encoding="utf-8")
        url = re.search(r'const val SOURCE_URL = "([^"]+)"', source).group(1)
        self.assertEqual("https://raw.githubusercontent.com/universalrp2003/RP-Android-Apps/"
                         f"{BRANCH}/daily-prices.json", url)

    def test_the_fetcher_writes_the_file_the_app_reads(self):
        self.assertTrue(FETCHER.is_file())
        self.assertIn('parser.add_argument("--output", default="daily-prices.json"',
                      FETCHER.read_text(encoding="utf-8"))
        self.assertIn("--output daily-prices.json --previous daily-prices.json", self.code)

    def test_the_workflow_is_declared_in_the_schedule_list_with_a_reason(self):
        """A scheduled workflow runs forever without anyone asking; the hygiene list has to say why."""
        hygiene = (ROOT / "tools/tests/test_workflow_hygiene.py").read_text(encoding="utf-8")
        entry = [line for line in hygiene.splitlines() if WORKFLOW.name in line]
        self.assertEqual(1, len(entry), f"{WORKFLOW.name} must be declared exactly once in the schedule list")
        self.assertIn("test_daily_prices_workflow.py", entry[0])


if __name__ == "__main__":
    unittest.main()
