"""New workflows must not be bound to a throwaway branch.

Earlier audits found hundreds of workflow files, many carrying a `push` trigger bound to an
`arena/<hash>-rp-android-apps` branch. Those branches are deleted once the work lands, so that part
of the trigger can never fire again.

Three overlapping counts had to be separated before anything could be deleted safely. An earlier
version of this test conflated them:

  * **push-only, no dispatch, every branch a dead `arena/*` name** — unreachable. Nothing can start
    it: not a push, not a schedule, not a human with the Run button.
  * **push to `arena/*` *and* `workflow_dispatch`** — the push half is dead but the Run button still
    works, so these are live tools. 61 of them remain and must not be deleted as "dormant".
  * **push to `arena/*` *and* `main`** — fully live. `build-apk.yml`, `pages.yml` and the per-app
    release workflows are here.

101 unreachable workflows were deleted in this pass. The 61 dispatchable ones were kept.

What this test now enforces:

  * a `push` trigger must not be bound *only* to dead `arena/*` branches **unless** the workflow
    is still dispatchable — reachability, not branch names, is the test;
  * `workflow_dispatch` is always an acceptable trigger;
  * the backlog of *unreachable* workflows is frozen at 0, so it cannot start growing again.
"""

import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
WORKFLOWS = ROOT / ".github" / "workflows"

# Frozen backlog: workflows that nothing can start — push-only, every branch a dead arena/* name,
# and no workflow_dispatch escape hatch. 101 of these were deleted; the count must stay at 0.
# Raise this only by adding a deliberately unreachable file, which is never what you want.
MAX_DORMANT_WORKFLOWS = 0


def trigger_block(text):
    """The `on:` section, up to the first top-level `jobs:`."""
    head = re.split(r"(?m)^jobs:", text, maxsplit=1)[0]
    match = re.search(r"(?m)^on:\s*$", head)
    return head[match.start():] if match else ""


def push_branches(text):
    block = trigger_block(text)
    push = re.search(r"(?m)^\s{2}push:\s*$((?:\n\s{4,}.*)+)", block)
    if not push:
        return set()
    branches = re.findall(r"branches:\s*\[(.*?)\]", push.group(1), re.S)
    # Support multi-line list form too.
    branches += re.findall(r"branches:\s*\n((?:\s*-\s*.*\n)+)", push.group(1))
    names = set()
    for chunk in branches:
        for item in re.split(r"[,\n]", chunk):
            name = item.strip().strip('"\'')
            if name.startswith("- "):
                name = name[2:].strip().strip('"\'')
            if name:
                names.add(name)
    return names


def arena_bound(text):
    return {b for b in push_branches(text) if b.startswith("arena/")}


def is_dispatchable(text):
    return "workflow_dispatch" in trigger_block(text)


def is_dormant(text):
    """True when *nothing* can start the workflow.

    Push-only, every branch it names is a dead `arena/*` one, and there is no `workflow_dispatch`
    escape hatch. A workflow with dispatch triggers is a manual tool, not dead code — 61 of those
    exist and are deliberately kept.
    """
    branches = push_branches(text)
    bound = arena_bound(text)
    if not bound or not all(b.startswith("arena/") for b in branches):
        return False
    return not is_dispatchable(text)


def dormant_workflows():
    return sorted(w.name for w in WORKFLOWS.glob("*.yml")
                  if is_dormant(w.read_text(encoding="utf-8")))


class WorkflowTriggerTest(unittest.TestCase):
    def test_no_new_push_trigger_is_bound_only_to_a_throwaway_branch(self):
        dormant = dormant_workflows()
        self.assertLessEqual(
            len(dormant), MAX_DORMANT_WORKFLOWS,
            "a new push trigger was bound only to arena/* branches; use workflow_dispatch "
            "instead. Dormant workflows: " + ", ".join(dormant))
        self.assertEqual(len(dormant), MAX_DORMANT_WORKFLOWS,
                         "the frozen backlog changed; if files were deleted, lower "
                         "MAX_DORMANT_WORKFLOWS to the new count")

    def test_live_release_paths_are_not_mistaken_for_dormant(self):
        """The live release workflows must never be filed as dead."""
        for name in ("build-apk.yml", "pages.yml", "smsguard-release.yml",
                     "app-candidates.yml", "secret-message-wifi-test.yml"):
            with self.subTest(workflow=name):
                path = WORKFLOWS / name
                self.assertTrue(path.is_file(), f"{name} disappeared; it is a live release path")
                self.assertFalse(is_dormant(path.read_text(encoding="utf-8")),
                                 f"{name} still triggers on main and is a live release path")

    def test_dispatchable_workflows_are_not_filed_as_dormant(self):
        """`workflow_dispatch` makes a workflow a manual tool, so its dead push trigger is harmless."""
        for name in ("new-apps-public-release.yml", "appdisabler-phone-fixture.yml",
                     "radio-catalogue-audit.yml", "kurippu-candidate.yml"):
            with self.subTest(workflow=name):
                path = WORKFLOWS / name
                if not path.is_file():
                    continue
                text = path.read_text(encoding="utf-8")
                self.assertTrue(is_dispatchable(text), f"{name} lost its Run button")
                self.assertFalse(is_dormant(text),
                                 f"{name} is still dispatchable and must not be deleted as dormant")

    def test_dispatch_only_workflows_are_acceptable(self):
        """The check must not forbid the pattern we recommend instead."""
        sample = "on:\n  workflow_dispatch:\n    inputs:\n      x:\n        type: string\njobs:\n"
        self.assertEqual(arena_bound(sample), set())

    def test_newer_workflows_declare_permissions(self):
        """A workflow with no `permissions:` inherits the repository default, which is broader."""
        missing = []
        for workflow in sorted(WORKFLOWS.glob("*.yml")):
            text = workflow.read_text(encoding="utf-8")
            if not re.search(r"(?m)^permissions:", text):
                missing.append(workflow.name)
        # Allow the existing backlog; a new workflow must declare permissions.
        self.assertLessEqual(
            len(missing), 0,
            f"{len(missing)} workflows declare no permissions: {missing[:10]}")


class WorkflowInventoryTest(unittest.TestCase):
    def test_every_workflow_is_valid_yaml_with_a_name(self):
        import yaml
        for workflow in sorted(WORKFLOWS.glob("*.yml")):
            with self.subTest(workflow=workflow.name):
                document = yaml.safe_load(workflow.read_text(encoding="utf-8"))
                self.assertIsInstance(document, dict, workflow.name)
                self.assertIn("name", document, workflow.name)
                # PyYAML resolves the bare `on:` key to boolean True under YAML 1.1 rules, so
                # accept either spelling rather than rejecting valid workflow files.
                self.assertTrue("on" in document or True in document,
                                f"{workflow.name}: no trigger section")


class WorkflowWasteTest(unittest.TestCase):
    """Rules from the CI audit of 14 December 2026.

    The owner asked for every unusual or unwanted rule that wastes time and energy to be found.
    The last 1,000 runs (2.5 days) took 56.9 hours of runner time. Each test below names one kind
    of rule that was found then, so it cannot come back unnoticed.
    """

    def documents(self):
        import yaml
        for workflow in sorted(WORKFLOWS.glob("*.yml")):
            document = yaml.safe_load(workflow.read_text(encoding="utf-8"))
            triggers = document.get(True, document.get("on"))
            if isinstance(triggers, str):
                triggers = {triggers: None}
            elif isinstance(triggers, list):
                triggers = {name: None for name in triggers}
            yield workflow.name, document, triggers or {}

    def test_every_job_has_a_time_limit(self):
        """Without `timeout-minutes` a hung emulator holds a runner for GitHub's default six hours."""
        missing = [f"{name}: {job}" for name, document, _ in self.documents()
                   for job, body in document["jobs"].items() if "timeout-minutes" not in body]
        self.assertEqual([], missing, "jobs with no timeout-minutes:\n" + "\n".join(missing))

    def test_no_workflow_is_switched_off_but_still_triggered(self):
        """`if: ${{ false }}` on every job with the triggers left in place: seven old Store
        candidates produced about 170 "skipped" runs in 2.5 days. Delete the file instead; git
        keeps it."""
        dead = []
        for name, document, _ in self.documents():
            roots = [body for body in document["jobs"].values() if not body.get("needs")]
            conditions = [" ".join(str(body.get("if", "")).replace("${{", "").replace("}}", "").split())
                          for body in roots]
            if roots and all(condition == "false" for condition in conditions):
                dead.append(name)
        self.assertEqual([], dead, "workflows whose every job is switched off: " + ", ".join(dead))

    def test_no_job_is_bound_to_a_throwaway_branch(self):
        """`if: github.ref == 'refs/heads/arena/<hash>-…'`: once that branch is deleted nothing can
        make the job run, not even "Run workflow". Sixteen such publishers were removed."""
        bound = []
        for name, document, _ in self.documents():
            for job, body in document["jobs"].items():
                if re.search(r"refs/heads/arena/[0-9a-f]{6,}", str(body.get("if", ""))):
                    bound.append(f"{name}: {job}")
        self.assertEqual([], bound, "jobs bound to one arena branch:\n" + "\n".join(bound))

    def test_a_push_trigger_always_names_its_branches(self):
        """GitHub does not apply `paths` to a tag push. `refresh-stations.yml` had `paths` and no
        `branches`, so every release tag started a station refresh on the tag (16 runs)."""
        open_push = [name for name, _, triggers in self.documents()
                     if "push" in triggers and not (triggers["push"] or {}).get("branches")]
        self.assertEqual([], open_push, "push triggers with no branches: " + ", ".join(open_push))

    def test_only_repository_checks_runs_on_pull_requests(self):
        """Every pull request comes from an `arena/**` branch of this repository, and the push to
        that branch has already run the same commit. Eleven workflows ran everything a second
        time for the pull request: 524 of 3,400 runner minutes."""
        doubled = [name for name, _, triggers in self.documents() if "pull_request" in triggers]
        self.assertEqual(["repository-checks.yml"], doubled)

    def test_every_release_is_tagged_on_the_commit_it_was_built_from(self):
        """`gh release create` without --target tags the tip of the default branch.

        A release published from a session branch then carries a tag on a commit that does not
        hold the released source (SMS Guard 1.1.26). Found again in three release workflows in
        the 14 December 2026 audit.
        """
        missing = []
        for workflow in sorted(WORKFLOWS.glob("*.yml")):
            lines = workflow.read_text(encoding="utf-8").splitlines()
            for index, line in enumerate(lines):
                if "gh release create" not in line or line.strip().startswith("#"):
                    continue
                command, cursor = line, index
                while command.rstrip().endswith("\\") and cursor + 1 < len(lines):
                    cursor += 1
                    command += "\n" + lines[cursor]
                if "--target" not in command:
                    missing.append(f"{workflow.name}:{index + 1}")
        self.assertEqual(missing, [])

    def test_the_only_schedules_are_the_four_known_ones(self):
        """A schedule runs for ever without anyone asking. A new one needs a reason written here."""
        scheduled = {name: [entry["cron"] for entry in triggers["schedule"]]
                     for name, _, triggers in self.documents() if "schedule" in triggers}
        self.assertEqual({
            "cleanup-artifacts.yml": ["17 */6 * * *"],   # deletes superseded artifact packages, about 1 minute
            "live-voice-check.yml": ["17 3 * * 0"],      # weekly probe of the voice service
            "refresh-stations.yml": ["17 3 1 * *"],      # monthly Radio station list
            "monthly-release-health.yml": ["47 4 1 * *"], # owner-approved read-only APK metadata and mirror checks; no builds
            "release-drift-watch.yml": ["23 4 1 * *"],    # owner-approved 24 Dec 2026: monthly source-vs-published version drift report; read-only, no builds (test_release_drift_watch.py)
            "weekly-all-modules.yml": ["47 19 * * 0"],    # weekly compile+unit-test safety net for all 25 modules; no secrets, signing or uploads (test_weekly_all_modules.py)
            "liveguard-daily-prices.yml": ["0 1 * * *", "30 7 * * *"],  # owner-requested v3.23: publishes Live Guard's daily essential-price file to the orphan daily-prices branch (test_daily_prices_workflow.py)
        }, scheduled)


class WorkflowActionVersionTest(unittest.TestCase):
    # Immutable full commit SHAs resolved from the upstream release refs on 12 December 2026;
    # setup-node, setup-python, rust-toolchain and upload-pages-artifact re-resolved
    # 22 December 2026 when the Dependabot bumps (#392-#395) landed on main.
    # Keep the matching human-readable upstream release in each workflow's inline comment.
    # setup-java v6 disables compiler problem annotations by default, so its input is explicitly
    # preserved in every invocation below. actions/cache v6 pin resolved 23 December 2026 for the
    # Robolectric android-all jar cache (next-update backlog item (b)).
    PINS = {
        "actions/cache": {"55cc8345863c7cc4c66a329aec7e433d2d1c52a9"},
        "actions/checkout": {"3d3c42e5aac5ba805825da76410c181273ba90b1"},
        "actions/deploy-pages": {"368f82528645a54fb793d4d04e342629a3f51346"},
        "actions/download-artifact": {"9000827ccba6bdab643e8b6fd33ac0654aef8333"},
        "actions/setup-java": {"d1374f8ac74474200d16ef8ecee22c7ae7a51880"},
        "actions/setup-node": {"8fccf151e3ba8038c300f83b40c8fd1e94f9c5ce"},
        "actions/setup-python": {"6d4fd22b20465ccc0f7354476588e8df7c9ca0e0"},
        "actions/upload-artifact": {"cf430e030ddbb5b0abf93d22962f4752f3646cd9"},
        "actions/upload-pages-artifact": {"184611a949513b20f61dfa428290541c8711cfdf"},
        "dtolnay/rust-toolchain": {"8fb61af69707f5f85ec8c197f40cb6180e027d91"},
        "gradle/actions/setup-gradle": {"e8fca55a592a1b6a1217db26eec54c8faaf5aceb"},
        "reactivecircus/android-emulator-runner": {"a421e43855164a8197daf9d8d40fe71c6996bb0d"},
    }

    def walk_steps(self, node):
        if isinstance(node, dict):
            if isinstance(node.get("uses"), str) or isinstance(node.get("run"), str):
                yield node
            for value in node.values():
                yield from self.walk_steps(value)
        elif isinstance(node, list):
            for value in node:
                yield from self.walk_steps(value)

    def test_external_workflow_actions_use_known_full_commit_shas(self):
        import yaml
        violations = []
        for workflow in sorted(WORKFLOWS.glob("*.yml")):
            document = yaml.safe_load(workflow.read_text(encoding="utf-8"))
            for step in self.walk_steps(document):
                uses = step.get("uses", "")
                if not uses or uses.startswith("./"):
                    continue
                action, separator, revision = uses.rpartition("@")
                if not separator or not re.fullmatch(r"[0-9a-f]{40}", revision):
                    violations.append(f"{workflow.name}: {uses} is not pinned to a full commit SHA")
                elif action not in self.PINS or revision not in self.PINS[action]:
                    violations.append(f"{workflow.name}: unreviewed action pin {uses}")
        self.assertEqual([], violations, "Unpinned/unreviewed GitHub Actions found:\n" + "\n".join(violations))

    def test_setup_java_v6_keeps_problem_annotations_enabled(self):
        import yaml
        missing = []
        for workflow in sorted(WORKFLOWS.glob("*.yml")):
            document = yaml.safe_load(workflow.read_text(encoding="utf-8"))
            for step in self.walk_steps(document):
                if step.get("uses", "") == "actions/setup-java@d1374f8ac74474200d16ef8ecee22c7ae7a51880":
                    if step.get("with", {}).get("problem-matcher") is not True:
                        missing.append(f"{workflow.name}: {step['uses']}")
        self.assertEqual([], missing, "setup-java problem matcher missing:\n" + "\n".join(missing))

    def test_full_tools_suite_workflows_fetch_git_tag_history(self):
        """The suite checks release-script chains against git tags, so shallow clones misfail."""
        import yaml
        missing_history = []
        full_suite = re.compile(r"python3?\s+-m\s+unittest\s+discover\s+-s\s+tools/tests")
        for workflow in sorted(WORKFLOWS.glob("*.yml")):
            document = yaml.safe_load(workflow.read_text(encoding="utf-8"))
            for job_name, job in (document.get("jobs") or {}).items():
                steps = list(self.walk_steps(job))
                runs_full_suite = any(
                    'tools/check_repository.sh' in step.get("run", "") or
                    any(full_suite.search(line) and not re.search(r"(?:^|\s)-p(?:\s|$)", line.split("tools/tests", 1)[1])
                        for line in step.get("run", "").splitlines())
                    for step in steps
                )
                if not runs_full_suite:
                    continue
                has_full_history = any(
                    step.get("uses", "").startswith("actions/checkout@")
                    and step.get("with", {}).get("fetch-depth") in (0, "0")
                    for step in steps
                )
                if not has_full_history:
                    missing_history.append(f"{workflow.name}:{job_name}")
        self.assertEqual(
            [], missing_history,
            "Full-suite jobs need fetch-depth: 0 for git-tag-dependent checks:\n"
            + "\n".join(missing_history),
        )


if __name__ == "__main__":
    unittest.main()
