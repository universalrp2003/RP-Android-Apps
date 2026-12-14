"""One app per round: another app's commit must not start this app's builds.

Owner rule, 14 December 2026, after the PulseEQ 1.14 publication started Expense Tracker,
SMS Guard, Tamilan Store and other builds three times: "if I asked you to build and publish,
just do it for that one application; don't touch anything else". These tests pin the rule in
tools/ci_scope.py and the guard text in every workflow that another app's round can start.
"""
import sys
import unittest
from pathlib import Path

import yaml

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools"))

import ci_scope  # noqa: E402
import select_build_apps  # noqa: E402

WORKFLOWS = ROOT / ".github" / "workflows"


def load(name):
    return yaml.safe_load((WORKFLOWS / name).read_text(encoding="utf-8"))


def root_jobs(document):
    return {job: body for job, body in document["jobs"].items() if not body.get("needs")}


class RuleTest(unittest.TestCase):
    def test_a_round_without_a_marker_changes_nothing(self):
        for message in ("", "Fix a typo in the guide", "Merge pull request #1 from a/b\n\nTidy the docs", None):
            for name, words in ci_scope.GUARDS.items():
                self.assertTrue(ci_scope.runs(words, message), (name, message))

    def test_a_single_app_marker_keeps_only_that_apps_workflows(self):
        message = "PulseEQ 1.15: stop the background timer [pulseeq-115-only]"
        kept = sorted(name for name, words in ci_scope.GUARDS.items() if ci_scope.runs(words, message))
        self.assertEqual(kept, ["app-candidates.yml", "build-apk.yml"])
        message = "SMS Guard 1.1.27 candidate [smsguard-1127-only]"
        kept = sorted(name for name, words in ci_scope.GUARDS.items() if ci_scope.runs(words, message))
        self.assertEqual(kept, ["smsguard-release.yml", "smsguard-test-apk.yml"])
        # An app with no guarded workflow of its own (TV Guard builds only from tvguard/**).
        message = "TV Guard 1.5.11 candidate [tvguard-1511-only]"
        self.assertEqual([name for name, words in ci_scope.GUARDS.items() if ci_scope.runs(words, message)], [])

    def test_a_publish_marker_scopes_the_run_too(self):
        cases = {
            "Publish PulseEQ 1.15 [publish-pulseeq]": ["app-candidates.yml", "build-apk.yml"],
            "Publish Live Guard 3.20 [publish-liveguard]": ["build-apk.yml"],
            "Publish SMS Guard 1.1.27 [publish-smsguard]": ["smsguard-release.yml", "smsguard-test-apk.yml"],
            "Publish Expense Tracker 1.2 [publish-expensetracker]": ["expensetracker-release.yml"],
            "Publish Voice Notes [publish-voicenotes]": ["voicenotes-preview.yml", "voicenotes-release.yml"],
            "Publish the Store [publish-tamilanstore]": ["store-026-candidate.yml", "tamilanstore-preview.yml"],
            "Publish [publish-secretmessage]": ["secret-message-wifi-test.yml"],
        }
        for message, expected in cases.items():
            kept = sorted(name for name, words in ci_scope.GUARDS.items() if ci_scope.runs(words, message))
            self.assertEqual(kept, expected, message)

    def test_every_publish_marker_a_guarded_workflow_reads_keeps_that_workflow(self):
        """A workflow must never skip its own publication."""
        import re
        for name, words in ci_scope.GUARDS.items():
            lines = (WORKFLOWS / name).read_text(encoding="utf-8").splitlines()
            text = "\n".join(line for line in lines if not line.lstrip().startswith("#"))
            for marker in sorted(set(re.findall(r"\[publish-[a-z0-9.-]+\]", text))):
                self.assertTrue(ci_scope.runs(words, f"Publish {marker}"), (name, marker))

    def test_the_merge_commit_and_the_pull_request_title_carry_the_marker(self):
        merge = "Merge pull request #305 from universalrp2003/arena/x\n\nPulseEQ 1.15: timer [pulseeq-115-only]"
        self.assertFalse(ci_scope.runs(ci_scope.GUARDS["expensetracker-release.yml"], merge))
        self.assertTrue(ci_scope.runs(ci_scope.GUARDS["build-apk.yml"], merge))
        # GitHub's contains() ignores case; so does the Python copy of the rule.
        self.assertFalse(ci_scope.runs(("smsguard",), "x [PulseEQ-115-ONLY]"))

    def test_candidate_matrix_follows_the_marker(self):
        everything = ["launcher", "podcast", "vasanthi", "radio", "equalizer"]
        self.assertEqual(ci_scope.candidate_modules(""), everything)
        self.assertEqual(ci_scope.candidate_modules("docs only"), everything)
        self.assertEqual(ci_scope.candidate_modules("x [pulseeq-115-only]"), ["equalizer"])
        self.assertEqual(ci_scope.candidate_modules("x [equalizer-115-only]"), ["equalizer"])
        self.assertEqual(ci_scope.candidate_modules("x [publish-radio]"), ["radio"])
        self.assertEqual(ci_scope.candidate_modules("x [launcher-2-only]"), ["launcher"])
        self.assertEqual(ci_scope.candidate_modules("x [smsguard-1127-only]"), [])

    def test_build_apk_reads_the_merge_commit_body_for_single_app_markers_only(self):
        shared = ["shared/src/main/java/com/universalrp/updates/SisterApps.kt", "equalizer/build.gradle.kts"]
        subject = "Merge pull request #305 from universalrp2003/arena/x"
        apps = select_build_apps.select("push", "", subject, shared, subject + "\n\nPulseEQ 1.15 [pulseeq-115-only]")[0]
        self.assertEqual(apps, ["equalizer"])
        # A publish marker in the body never narrows or publishes anything.
        apps = select_build_apps.select("push", "", subject, shared, subject + "\n\nPublish [publish-pulseeq]")[0]
        self.assertEqual(apps, list(select_build_apps.APPS))
        # The subject still wins over the body.
        apps = select_build_apps.select("push", "", "x [radio-134-only]", shared, "x [radio-134-only]\n\n[pulseeq-1-only]")[0]
        self.assertEqual(apps, ["radio"])
        workflow = (WORKFLOWS / "build-apk.yml").read_text(encoding="utf-8")
        self.assertIn('message="$(git log -1 --format=%B)"', workflow)
        self.assertIn('--subject "$subject" --message "$message")', workflow)


class WorkflowGuardTest(unittest.TestCase):
    def test_every_guarded_workflow_carries_the_exact_expression(self):
        for name, words in ci_scope.GUARDS.items():
            expected = ci_scope.guard_expression(words)
            roots = root_jobs(load(name))
            self.assertTrue(roots, name)
            for job, body in roots.items():
                condition = ci_scope.normalise(body.get("if", ""))
                self.assertTrue(condition == expected or condition.endswith(f"&& ({expected})"),
                                f"{name}: job {job} lacks the one-app guard")

    def test_guarded_jobs_have_no_status_function_that_would_defeat_the_skip(self):
        for name in ci_scope.GUARDS:
            for job, body in load(name)["jobs"].items():
                condition = str(body.get("if", ""))
                for function in ("always()", "failure()", "cancelled()"):
                    self.assertNotIn(function, condition, f"{name}: job {job}")

    def test_candidate_matrix_comes_from_the_scope_job(self):
        document = load("app-candidates.yml")
        candidate = document["jobs"]["candidate"]
        self.assertEqual(candidate["needs"], "scope")
        self.assertEqual(candidate["strategy"]["matrix"]["module"], "${{ fromJSON(needs.scope.outputs.modules) }}")
        self.assertIn("needs.scope.outputs.modules != '[]'", candidate["if"])
        text = (WORKFLOWS / "app-candidates.yml").read_text(encoding="utf-8")
        self.assertIn('python3 tools/ci_scope.py modules --message "$COMMIT_MESSAGE" --github-output "$GITHUB_OUTPUT"', text)
        self.assertIn("COMMIT_MESSAGE: ${{ github.event.head_commit.message }}", text)
        self.assertEqual(list(ci_scope.CANDIDATE_MODULES), ["launcher", "podcast", "vasanthi", "radio", "equalizer"])

    def test_another_apps_round_starts_only_guarded_or_always_on_workflows(self):
        """The files every release round edits must not reach an unguarded app build."""
        files = list(ci_scope.ROUND_FILES)
        for event, branch in (("push", "arena/example"), ("pull_request", "main"), ("push", "main")):
            for name in ci_scope.triggered(files, event, branch):
                if name in ci_scope.GUARDS or name in ci_scope.ALWAYS_ON:
                    continue
                roots = root_jobs(load(name))
                switched_off = all(ci_scope.normalise(body.get("if", "")) == "false" for body in roots.values())
                self.assertTrue(switched_off, f"{name} starts on {event} to {branch} for another app's round; "
                                              "guard it in tools/ci_scope.py or narrow its paths")

    def test_always_on_list_is_short_and_real(self):
        self.assertEqual(sorted(ci_scope.ALWAYS_ON), ["new-apps-public-release.yml", "pages.yml",
                                                      "repository-checks.yml", "website-usability.yml"])
        for name in list(ci_scope.ALWAYS_ON) + list(ci_scope.GUARDS):
            self.assertTrue((WORKFLOWS / name).is_file(), name)
        self.assertFalse(set(ci_scope.ALWAYS_ON) & set(ci_scope.GUARDS))
        # The Store and Daily Vault publisher is left alone because it already asks for its own marker.
        publish = load("new-apps-public-release.yml")["jobs"]["publish"]["if"]
        self.assertIn("[publish-tamilanstore]", publish)
        self.assertIn("[publish-dailyvault]", publish)

    def test_path_filter_reader_matches_github_rules(self):
        self.assertTrue(ci_scope._pattern("shared/**").match("shared/src/main/A.kt"))
        self.assertTrue(ci_scope._pattern("**/README.md").match("README.md"))
        self.assertTrue(ci_scope._pattern("**/README.md").match("equalizer/README.md"))
        self.assertTrue(ci_scope._pattern("releases/*.md").match("releases/pulseeq-v1.14.md"))
        self.assertFalse(ci_scope._pattern("releases/*.md").match("releases/old/pulseeq.md"))
        self.assertTrue(ci_scope._pattern("arena/**").match("arena/18ade40f-rp-android-apps"))
        self.assertTrue(ci_scope._paths_match({"paths": ["site/**", "!site/apks/**"]}, ["site/index.html"]))
        self.assertFalse(ci_scope._paths_match({"paths": ["site/**", "!site/apks/**"]}, ["site/apks/a.apk"]))
        self.assertFalse(ci_scope._paths_match({"paths-ignore": ["docs/**"]}, ["docs/a.md"]))
        self.assertTrue(ci_scope._paths_match({"paths-ignore": ["docs/**"]}, ["docs/a.md", "AGENTS.md"]))
        # The PulseEQ 1.14 pointer commit, as it happened: these builds started on the branch push.
        started = ci_scope.triggered(list(ci_scope.ROUND_FILES), "push", "arena/example")
        for name in ("expensetracker-release.yml", "smsguard-test-apk.yml", "store-026-candidate.yml",
                     "oorarivippu-test-apk.yml", "secret-message-wifi-test.yml", "build-apk.yml"):
            self.assertIn(name, started)


if __name__ == "__main__":
    unittest.main()
