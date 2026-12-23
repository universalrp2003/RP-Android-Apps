"""One Build APK run builds only the apps it is about.

The owner saw six artifacts on a PulseEQ run and asked for the builds to be separate. These
tests pin the selection rules in tools/select_build_apps.py and the workflow wiring that makes
each app build, verify and upload on its own.
"""
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools"))

import select_build_apps as scope  # noqa: E402

ALL = list(scope.APPS)
WORKFLOW = (ROOT / ".github/workflows/build-apk.yml").read_text(encoding="utf-8")


class SelectionRulesTest(unittest.TestCase):
    def apps(self, event="push", input_app="", subject="", changed=None):
        return scope.select(event, input_app, subject, changed)[0]

    def test_manual_run_builds_the_chosen_app_only(self):
        for app in ALL:
            self.assertEqual(self.apps("workflow_dispatch", app), [app])
        self.assertEqual(self.apps("workflow_dispatch", "all"), ALL)
        with self.assertRaises(SystemExit):
            self.apps("workflow_dispatch", "launcher")

    def test_publish_marker_builds_only_the_published_app(self):
        shared = ["shared/src/main/java/com/universalrp/updates/AppLanguage.kt", "equalizer/build.gradle.kts"]
        self.assertEqual(self.apps(subject="Publish PulseEQ 1.13 [publish-pulseeq]", changed=shared), ["equalizer"])
        self.assertEqual(self.apps(subject="Live Guard 3.20 [publish-liveguard]", changed=shared), ["cleaner"])
        self.assertEqual(self.apps(subject="Radio [publish-radio]", changed=shared), ["radio"])
        self.assertEqual(self.apps(subject="Vocal [publish-vocalremover]", changed=shared), ["vocalremover"])

    def test_two_publish_markers_build_everything_so_the_refusal_hides_nothing(self):
        self.assertEqual(self.apps(subject="x [publish-radio] [publish-pulseeq]", changed=[]), ALL)

    def test_single_app_marker_wins_over_shared_files(self):
        shared = ["shared/src/main/java/com/universalrp/updates/AppLanguage.kt", "tools/verify_apps_localization.py"]
        self.assertEqual(self.apps(subject="Player list [pulseeq-113-only]", changed=shared), ["equalizer"])
        self.assertEqual(self.apps(subject="Rain line [liveguard-320-only]", changed=shared), ["cleaner"])
        self.assertEqual(self.apps(subject="Stations [radio-only]", changed=shared), ["radio"])
        self.assertEqual(self.apps(subject="Export [vocalremover-0.1.17-only]", changed=shared), ["vocalremover"])

    def test_a_marker_for_another_app_does_not_narrow_this_workflow(self):
        shared = ["shared/src/main/java/com/universalrp/updates/SisterApps.kt"]
        self.assertEqual(self.apps(subject="Store [store-026-only]", changed=shared), ALL)
        self.assertEqual(self.apps(subject="SMS [smsguard-1.1.26-only]", changed=shared), ALL)
        # Two different apps named: no single app, so the files decide.
        self.assertEqual(self.apps(subject="[radio-only] [pulseeq-only]", changed=shared), ALL)

    def test_changed_files_select_the_touched_app_folders(self):
        self.assertEqual(self.apps(changed=["equalizer/src/main/java/A.kt", "docs/pulseeq.md"]), ["equalizer"])
        self.assertEqual(self.apps(changed=["radio/build.gradle.kts", "tools/tests/test_x.py"]), ["radio"])
        self.assertEqual(self.apps(changed=["radio/a.kt", "cleaner/b.kt"]), ["cleaner", "radio"])

    def test_shared_code_or_another_module_builds_every_app(self):
        for path in ("shared/src/main/java/com/universalrp/updates/AppLanguage.kt", "build.gradle.kts",
                     "settings.gradle.kts", "gradle/libs.versions.toml", "launcher/src/main/java/A.kt",
                     "appdisabler/app/src/main/java/com/universalrp/updates/SisterApps.kt",
                     ".github/actions/prepare-release-signing/action.yml"):
            self.assertEqual(self.apps(changed=["equalizer/src/main/java/A.kt", path]), ALL, path)

    def test_unknown_or_empty_change_lists_build_every_app(self):
        self.assertEqual(self.apps(changed=None), ALL)
        self.assertEqual(self.apps(changed=[]), ALL)
        self.assertEqual(self.apps(changed=["tools/select_build_apps.py", ".github/workflows/pages.yml", "AGENTS.md"]), ALL)

    def test_classification(self):
        self.assertEqual(scope.classify("equalizer/README.md"), "equalizer")
        self.assertEqual(scope.classify("docs/x.json"), "neutral")
        self.assertEqual(scope.classify("releases/latest-tag.txt"), "neutral")
        self.assertEqual(scope.classify("shared/x.kt"), "shared")
        self.assertEqual(scope.classify("radio"), "shared")


class WorkflowWiringTest(unittest.TestCase):
    def step(self, name):
        marker = f"      - name: {name}\n"
        self.assertEqual(WORKFLOW.count(marker), 1, name)
        body = WORKFLOW.split(marker, 1)[1]
        return body.split("\n      - name: ", 1)[0]

    def test_the_scope_step_runs_before_the_build_and_reads_no_untrusted_text_inline(self):
        self.assertLess(WORKFLOW.index("- name: Choose the apps this run builds"), WORKFLOW.index("- name: Build the APKs"))
        step = self.step("Choose the apps this run builds")
        self.assertIn("id: scope", step)
        self.assertIn("tools/select_build_apps.py", step)
        self.assertIn('subject="$(git log -1 --format=%s)"', step)
        # The commit message must never be pasted into the script by the expression engine.
        self.assertNotIn("head_commit.message", step)

    def test_a_one_app_run_compiles_only_that_app(self):
        step = self.step("Build the APKs")
        self.assertIn('if [ "$BUILD_ALL" = "true" ]; then', step)
        self.assertIn('test_task=testDebugUnitTest', step)
        self.assertIn('if [ "$app" = "cleaner" ]; then test_task=testReleaseUnitTest; fi', step)
        self.assertIn('tasks+=(":$app:$test_task" ":$app:assembleDebug" ":$app:assembleRelease")', step)
        self.assertIn('if [ "$app" != "vocalremover" ]; then tasks+=(":$app:bundleRelease"); fi', step)
        self.assertIn('gradle "${tasks[@]}" --no-daemon 2>&1 | tee build.log', step)

    def test_every_app_artifact_is_uploaded_only_for_its_own_app(self):
        for name, key in (("Upload CleanSweep APK", "cleaner"), ("Upload PulseEQ APK", "equalizer"),
                          ("Upload Ramesh Radio APK", "radio"), ("Upload RP Vocal Remover Studio APKs", "vocalremover")):
            self.assertIn(f"if: ${{{{ steps.scope.outputs.{key} == 'true' }}}}", self.step(name), name)
        self.assertIn("steps.scope.outputs.all == 'true' || steps.scope.outputs.cleaner == 'true'",
                      self.step("Upload Google Play bundles (.aab)"))
        self.assertIn("always() && (steps.scope.outputs.all == 'true' || failure())", self.step("Upload unit-test reports"))

    def test_app_specific_gates_follow_the_selection(self):
        self.assertIn("steps.scope.outputs.cleaner == 'true'", self.step("Verify required CleanSweep regression suites"))
        self.assertIn("steps.scope.outputs.vocalremover == 'true'",
                      self.step("Verify Vocal Remover recovery and export regression suites"))
        verify = self.step("Verify built APKs")
        for app, first_check in (("cleaner", "LiveGuardMetricsMatrix("), ("equalizer", '=== PulseEQ checks ==='),
                                 ("radio", "=== Ramesh Radio checks ==="), ("vocalremover", "=== RP VOCAL REMOVER STUDIO checks")):
            guard = f"          if want {app}; then\n"
            self.assertIn(guard, verify)
            # The app's block of checks sits under its own guard.
            before = verify[: verify.index(first_check)]
            self.assertTrue(before.rstrip().endswith(f"if want {app}; then") or f"if want {app}; then" in before[-400:],
                            f"{app} checks are not under their guard")
        # A chosen app never loses its release checks: it is always in the list they walk.
        for app, var in (("cleaner", "CLEANER_REL"), ("radio", "RADIO_REL"), ("equalizer", "EQ_REL"),
                         ("vocalremover", "VOCAL_REMOVER_REL")):
            self.assertIn(f'if want {app}; then RELS+=("${var}"); fi', verify)
        self.assertEqual(verify.count('for rel in "${RELS[@]}"; do'), 4)
        self.assertNotIn('for rel in "$CLEANER_REL" "$RADIO_REL"', verify)

    def test_publication_needs_only_the_selected_apps_apk(self):
        publish = self.step("Publish or mirror the one selected app")
        self.assertIn('test -f "$SELECTED_REL" || { echo "Missing verified release input: $SELECTED_REL"; exit 1; }', publish)
        self.assertNotIn('for file in "$CLEANER_REL" "$RADIO_REL" "$EQ_REL" "$VOCAL_REL"; do', publish)
        # "all" is a build-only choice: the publisher still refuses anything but one named app.
        self.assertGreaterEqual(publish.count('*) echo "::error::Select exactly one supported app; nothing was published."; exit 1 ;;'), 2)
        self.assertIn("          - all\n", WORKFLOW.split("workflow_dispatch:", 1)[1].split("permissions:", 1)[0])


if __name__ == "__main__":
    unittest.main()
