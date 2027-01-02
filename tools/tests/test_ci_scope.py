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

# Tools and research lanes that start when their own workflow file is edited and carry no guard.
# Each watches only its own file and its own script, so no app round reaches it. The list is
# frozen: a new workflow gets a guard instead of a line here. Dispatch-only lanes (Phase 3)
# leave the set the same way: they no longer start when their own file is edited.
UNGUARDED_SELF_TRIGGER = {
    "appdisabler-persistence-lab.yml", "appdisabler-phone-fixture.yml",
    "appdisabler-shizuku-persistence-lab.yml", "dailyvault-preview.yml", "liveguard-news-source-check.yml",
    "phone-download-storage-check.yml", "phone-to-phone-publish.yml",
    "publish-verified-2026-12-06-candidates.yml", "radio-catalogue-audit.yml",
    "smsguard-security-candidate.yml", "tvguard-candidate.yml",
}


def load(name):
    return yaml.safe_load((WORKFLOWS / name).read_text(encoding="utf-8"))


def root_jobs(document):
    return {job: body for job, body in document["jobs"].items() if not body.get("needs")}


class RuleTest(unittest.TestCase):
    def test_a_round_without_a_marker_leaves_the_path_filters_in_charge(self):
        """Except the stable release workflows: those build only when the round names their app."""
        for message in ("", "Fix a typo in the guide", "Merge pull request #1 from a/b\n\nTidy the docs", None):
            for name in ci_scope.GUARDS:
                self.assertEqual(ci_scope.starts(name, message), name not in ci_scope.RELEASES, (name, message))

    def test_a_readme_edit_starts_no_release_build(self):
        """12 December 2026: "Remove stale Weekly Money app ordinal from README" ran seven signed
        release builds. The deny-lists (paths-ignore) let every unlisted file through."""
        self.assertEqual(sorted(ci_scope.RELEASES), [
            "expensetracker-release.yml", "launcher-release.yml", "oorarivippu-release.yml",
            "podcast-release.yml", "smsguard-release.yml", "vasanthi-release.yml", "voicenotes-release.yml"])
        for name in ci_scope.RELEASES:
            self.assertIn(name, ci_scope.GUARDS)
            self.assertFalse(ci_scope.starts(name, "Remove stale Weekly Money app ordinal from README"), name)
            self.assertTrue(ci_scope.starts(name, "", event="workflow_dispatch"), name)
            self.assertFalse(ci_scope.starts(name, "x [publish-" + ci_scope.GUARDS[name][0] + "]", event="pull_request"))
            word = ci_scope.GUARDS[name][0]
            self.assertTrue(ci_scope.starts(name, f"Candidate [{word}-2-only]"), name)
            self.assertTrue(ci_scope.starts(name, f"Publish [publish-{word}]"), name)
            # No path filter: a publish marker must work on a commit that edits only notes.
            push = load(name)[True]["push"]
            self.assertEqual(push, {"branches": ["main", "arena/**"]}, name)
        self.assertTrue(ci_scope.starts("voicenotes-release.yml", "Voice Notes [candidate-voicenotes]"))
        self.assertFalse(ci_scope.starts("smsguard-release.yml", "Voice Notes [candidate-voicenotes]"))

    def test_a_single_app_marker_keeps_only_that_apps_workflows(self):
        message = "PulseEQ 1.15: stop the background timer [pulseeq-115-only]"
        kept = sorted(name for name in ci_scope.GUARDS if ci_scope.starts(name, message))
        self.assertEqual(kept, ["app-candidates.yml", "build-apk.yml", "pulseeq-candidate.yml"])
        message = "SMS Guard 1.1.27 candidate [smsguard-1127-only]"
        kept = sorted(name for name in ci_scope.GUARDS if ci_scope.starts(name, message))
        self.assertEqual(kept, ["smsguard-release.yml", "smsguard-test-apk.yml"])
        # An app with no guarded workflow of its own (TV Guard builds only from tvguard/**).
        message = "TV Guard 1.5.11 candidate [tvguard-1511-only]"
        self.assertEqual([name for name in ci_scope.GUARDS if ci_scope.starts(name, message)], [])
        # A round that names no app at all, such as a CI clean-up, starts none of them.
        message = "CI: remove dead rules [ci-cleanup-only]"
        self.assertEqual([name for name in ci_scope.GUARDS if ci_scope.starts(name, message)], [])

    def test_a_publish_marker_scopes_the_run_too(self):
        cases = {
            "Publish PulseEQ 1.15 [publish-pulseeq]": ["app-candidates.yml", "build-apk.yml", "pulseeq-candidate.yml"],
            "Publish Live Guard 3.20 [publish-liveguard]": ["build-apk.yml"],
            "Publish SMS Guard 1.1.27 [publish-smsguard]": ["smsguard-release.yml", "smsguard-test-apk.yml"],
            "Publish Expense Tracker 1.2 [publish-expensetracker]": ["expensetracker-release.yml"],
            "Publish Voice Notes [publish-voicenotes]": ["voicenotes-preview.yml", "voicenotes-release.yml"],
            "Publish the Store [publish-tamilanstore]": ["store-027-candidate.yml", "tamilanstore-preview.yml"],
            "Publish [publish-secretmessage]": ["secret-message-mls-upstream-candidate.yml", "secret-message-preview.yml",
                                                "secret-message-relay.yml", "secret-message-wifi-test.yml"],
        }
        for message, expected in cases.items():
            kept = sorted(name for name in ci_scope.GUARDS if ci_scope.starts(name, message))
            self.assertEqual(kept, expected, message)

    def test_every_publish_marker_a_guarded_workflow_reads_keeps_that_workflow(self):
        """A workflow must never skip its own publication."""
        import re
        for name, words in ci_scope.GUARDS.items():
            lines = (WORKFLOWS / name).read_text(encoding="utf-8").splitlines()
            text = "\n".join(line for line in lines if not line.lstrip().startswith("#"))
            for marker in sorted(set(re.findall(r"\[publish-[a-z0-9.-]+\]", text))):
                self.assertTrue(ci_scope.starts(name, f"Publish {marker}"), (name, marker))

    def test_the_merge_commit_and_the_pull_request_title_carry_the_marker(self):
        merge = "Merge pull request #305 from universalrp2003/arena/x\n\nPulseEQ 1.15: timer [pulseeq-115-only]"
        self.assertFalse(ci_scope.starts("expensetracker-release.yml", merge))
        self.assertTrue(ci_scope.starts("build-apk.yml", merge))
        merge = "Merge pull request #306 from universalrp2003/arena/x\n\nExpense Tracker 1.3 [expensetracker-13-only]"
        self.assertTrue(ci_scope.starts("expensetracker-release.yml", merge))
        self.assertFalse(ci_scope.starts("build-apk.yml", merge))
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
        for name in ci_scope.GUARDS:
            expected = ci_scope.workflow_expression(name)
            roots = root_jobs(load(name))
            self.assertTrue(roots, name)
            for job, body in roots.items():
                condition = ci_scope.normalise(body.get("if", ""))
                self.assertTrue(condition == expected or condition.endswith(f"&& ({expected})"),
                                f"{name}: job {job} lacks the one-app guard")

    def test_a_skipped_run_never_joins_a_publication_queue(self):
        """GitHub keeps one waiting run per concurrency group and cancels the older waiting one.
        A run whose job is skipped must therefore sit in a group of its own."""
        self.assertEqual(sorted(ci_scope.QUEUES), sorted(["build-apk.yml", *ci_scope.RELEASES]))
        for name in ci_scope.QUEUES:
            concurrency = load(name)["concurrency"]
            self.assertEqual(ci_scope.normalise(concurrency["group"]), ci_scope.queue_expression(name), name)
            self.assertIs(concurrency["cancel-in-progress"], False, name)
            self.assertIn(f"format('{name[:-4]}-skipped-{{0}}', github.run_id)", ci_scope.queue_expression(name))

    def test_build_apk_ignores_every_app_folder_it_does_not_build(self):
        """A push that changed only tvguard/ or launcher/ used to build all four Build APK apps."""
        import re
        settings = (ROOT / "settings.gradle.kts").read_text(encoding="utf-8")
        folders = {}
        for module in re.findall(r'^include\(":([a-z0-9-]+)"\)', settings, re.M):
            folders[module] = module
        for module, directory in re.findall(r'^project\(":([A-Za-z0-9_-]+)"\)\.projectDir = file\("([^"]+)"\)', settings, re.M):
            folders[module] = directory.split("/")[0]
        self.assertEqual(sorted(set(folders.values())), sorted(ci_scope.APP_FOLDERS),
                         "a module was added or removed: update APP_FOLDERS in tools/ci_scope.py")
        ignored = load("build-apk.yml")[True]["push"]["paths-ignore"]
        for folder in ci_scope.APP_FOLDERS:
            self.assertEqual(
                f"{folder}/**" in ignored,
                folder not in ci_scope.BUILD_APK_FOLDERS
                and folder not in ci_scope.SHARED_LIBRARY_FOLDERS,
                folder,
            )
        self.assertEqual(tuple(sorted(select_build_apps.APPS)), ci_scope.BUILD_APK_FOLDERS)
        self.assertNotIn("shared/**", ignored)
        # The PulseEQ publish commits edit only AGENTS.md, docs/ and releases/: one must stay a trigger.
        for name in ("AGENTS.md", "docs/**", "**/*.md"):
            self.assertNotIn(name, ignored)
        # An ignore entry for a workflow file that does not exist is a rule about nothing.
        for entry in ignored:
            if entry.startswith(".github/workflows/"):
                self.assertTrue((ROOT / entry).is_file(), f"build-apk.yml ignores a file that is gone: {entry}")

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
                self.assertTrue(name in ci_scope.GUARDS or name in ci_scope.ALWAYS_ON,
                                f"{name} starts on {event} to {branch} for another app's round; "
                                "guard it in tools/ci_scope.py or narrow its paths")

    def test_a_workflow_that_watches_its_own_file_is_guarded(self):
        """Editing a workflow file starts that workflow when the file is in its own path filter.
        A clean-up round edits many of them at once; none may start another app's build."""
        unguarded = set()
        for path in sorted(WORKFLOWS.glob("*.yml")):
            name = path.name
            started = ci_scope.triggered([f".github/workflows/{name}", "AGENTS.md"], "push", "arena/example")
            for other in started:
                if other in ci_scope.GUARDS or other in ci_scope.ALWAYS_ON:
                    continue
                # A workflow no app round can reach: it watches only its own file and its own tools.
                self.assertEqual(other, name, f"editing {name} starts {other}, which is not guarded")
                unguarded.add(name)
        self.assertEqual(sorted(unguarded), sorted(UNGUARDED_SELF_TRIGGER),
                         "a workflow that starts when its own file is edited needs the one-app guard")

    def test_an_unguarded_workflow_always_runs_once_started(self):
        for workflow in ("repository-checks.yml", "refresh-stations.yml"):
            self.assertNotIn(workflow, ci_scope.GUARDS)
            for message in ("Fix a typo", "Round [pulseeq-115-only]", "Tidy [ci-cleanup-only]"):
                self.assertTrue(ci_scope.starts(workflow, message))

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
        for name in ("expensetracker-release.yml", "smsguard-test-apk.yml", "store-027-candidate.yml",
                     "oorarivippu-test-apk.yml", "secret-message-wifi-test.yml", "build-apk.yml"):
            self.assertIn(name, started)
        # Build APK does not start for a push that changes only apps it does not build.
        other_apps = ["tvguard/app/build.gradle.kts", "launcher/src/main/java/A.kt", "site/index.html"]
        self.assertNotIn("build-apk.yml", ci_scope.triggered(other_apps, "push", "arena/example"))
        self.assertIn("build-apk.yml", ci_scope.triggered(other_apps + ["equalizer/build.gradle.kts"], "push", "main"))
        # A tool change no longer starts the signed Radio candidate.
        self.assertNotIn("radio-candidate.yml", ci_scope.triggered(["tools/ci_scope.py"], "push", "arena/example"))
        self.assertIn("radio-candidate.yml", ci_scope.triggered(["radio/build.gradle.kts"], "push", "arena/example"))


if __name__ == "__main__":
    unittest.main()
