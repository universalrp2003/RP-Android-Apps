"""v3.23 review — the contracts the follow-up changes are held to.

Two things are pinned here, chosen because a later edit can undo either of them without anybody
noticing.

The first is the app's boundary. Live Guard reads the sensors and the notification records it owns,
fetches weather and news over HTTPS, and draws overlays; it cannot see what is on the rest of the
screen. The floating magnifier lens was the one v3.23 feature that could have, and it was removed
before release: Android 16 hands a MediaProjection client a per-session "share one app" chooser, so a
reading aid that has to follow a finger across another app's text would mean answering a system dialog
every single time the owner wanted it. That makes the manifest the security boundary rather than the
settings screen, and a manifest is exactly the kind of file that gets edited back. A screen-capture
permission, a `mediaProjection` foreground-service type, or any of the lens's classes reappearing is a
regression, and it fails here. (The repo has been promise-verified at this level before — see
test_backup_policy.py.)

The second is copy: the morning briefing does not read the battery out loud, the switch that once
offered it is gone rather than dead, and the bulletin says nothing between two stories.

Source-level gate. No build, no device, no network.
"""

import pathlib
import unittest
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[2]
CLEANER = ROOT / "cleaner" / "src"
MAIN = CLEANER / "main"
MANIFEST = MAIN / "AndroidManifest.xml"
DATA = MAIN / "java" / "com" / "universalrp" / "cleansweep" / "data"
UI = MAIN / "java" / "com" / "universalrp" / "cleansweep" / "ui"
NOTIFY = MAIN / "java" / "com" / "universalrp" / "cleansweep" / "notify"
VOICE = MAIN / "java" / "com" / "universalrp" / "cleansweep" / "voice"
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"

# Every name the feature used, so a resurrected half of it cannot hide behind a rename of the other.
LENS_IDENTIFIERS = (
    "FloatingLensControl",
    "LensProjectionService",
    "LensPermissionActivity",
    "LensGeometry",
    "floating_lens",
    "setFloatingLens",
    "floatingLens",
    "createScreenCaptureIntent",
    "getMediaProjection",
)


class ScreenCanNotBeSeenContract(unittest.TestCase):
    """Live Guard cannot see the screen. Nothing in this build may give it a way to."""

    @classmethod
    def setUpClass(cls):
        cls.xml = MANIFEST.read_text(encoding="utf-8")
        cls.root = ET.fromstring(cls.xml)
        cls.main_sources = "\n".join(
            path.read_text(encoding="utf-8") for path in sorted(MAIN.rglob("*.kt"))
        )

    def permissions(self):
        return {node.get(ANDROID_NS + "name") for node in self.root.findall("uses-permission")}

    def components(self, tag):
        return {node.get(ANDROID_NS + "name"): node for node in self.root.findall("application/" + tag)}

    def test_no_screen_capture_permission_is_declared(self):
        # FOREGROUND_SERVICE_MEDIA_PROJECTION is only ever needed by a mediaProjection service. Both
        # belong to the lens; neither may come back with a future "while we are in there" edit.
        self.assertNotIn("android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION", self.permissions())
        self.assertNotIn("android.permission.MEDIA_PROJECTION", self.permissions())

    def test_no_foreground_service_declares_a_capture_type(self):
        for tag in ("service", "activity"):
            for name, node in self.components(tag).items():
                declared = node.get(ANDROID_NS + "foregroundServiceType") or ""
                self.assertNotIn("mediaProjection", declared, f"{name} declares a screen-capture service type")
        self.assertNotIn("mediaProjection", self.xml)

    def test_the_lens_components_are_not_declared(self):
        declared = set(self.components("service")) | set(self.components("activity"))
        for name in (".notify.LensProjectionService", ".ui.LensPermissionActivity"):
            self.assertNotIn(name, declared, f"{name} is still in the manifest")

    def test_the_lens_sources_are_gone(self):
        for path in (
            NOTIFY / "FloatingLensControl.kt",
            NOTIFY / "LensGeometry.kt",
            NOTIFY / "LensProjectionService.kt",
            UI / "LensPermissionActivity.kt",
            MAIN / "res" / "drawable" / "ic_stat_lens.xml",
            CLEANER / "test" / "java" / "com" / "universalrp" / "cleansweep" / "notify" / "LensGeometryTest.kt",
        ):
            self.assertFalse(path.exists(), f"the removed feature left a file behind: {path.name}")

    def test_no_code_in_the_app_can_capture_the_screen(self):
        # Stronger than deleting the files: no surviving source mentions the API or the pref key, so
        # there is no call path that could be re-enabled by flipping a constant.
        for needle in LENS_IDENTIFIERS:
            self.assertNotIn(needle, self.main_sources, f"{needle} is still referenced in cleaner/src/main")

    def test_the_settings_switch_for_it_is_really_gone(self):
        # A row that renders a state nobody sets is the classic leftover of a feature removal.
        settings = (UI / "SettingsScreen.kt").read_text(encoding="utf-8")
        model = (MAIN / "java" / "com" / "universalrp" / "cleansweep" / "MainViewModel.kt").read_text(encoding="utf-8")
        repo = (DATA / "SettingsRepo.kt").read_text(encoding="utf-8")
        boot = (NOTIFY / "BootReceiver.kt").read_text(encoding="utf-8")
        for text, where in ((settings, "SettingsScreen.kt"), (model, "MainViewModel.kt"),
                            (repo, "SettingsRepo.kt"), (boot, "BootReceiver.kt")):
            for needle in LENS_IDENTIFIERS:
                self.assertNotIn(needle, text, f"{needle} still appears in {where}")
        # The overlay that did survive, and its switch, are untouched by the removal.
        self.assertIn("FloatingVolumeControl", boot)
        self.assertIn("floating_volume_button", repo)

    def test_still_no_accessibility_service_anywhere(self):
        combined = self.xml + self.main_sources
        self.assertNotIn("accessibilityservice", combined.lower())
        self.assertNotIn("BIND_ACCESSIBILITY_SERVICE", combined)
        for service in self.root.findall("application/service"):
            for filter_node in service.findall("intent-filter"):
                for action in filter_node.findall("action"):
                    self.assertNotEqual(
                        "android.accessibilityservice.AccessibilityService",
                        action.get(ANDROID_NS + "name"),
                    )

    def test_privacy_policy_makes_no_claim_about_a_lens(self):
        privacy = (ROOT / "PRIVACY.md").read_text(encoding="utf-8")
        section = privacy.split("### Ramesh Radio")[0]
        lowered = section.lower()
        self.assertNotIn("magnifier", lowered, "the privacy policy still describes a removed feature")
        self.assertNotIn("screen capture", lowered, "the privacy policy still claims a screen-capture path")
        self.assertNotIn("mediaprojection", lowered, "the privacy policy still names MediaProjection")
        # The sentence that made this app trustworthy predates the lens and must outlive it.
        self.assertRegex(section, r"(?i)does not use an accessibility service")

    def test_release_notes_do_not_announce_it(self):
        notes = (ROOT / "releases" / "live-guard-v3.23.md").read_text(encoding="utf-8")
        self.assertNotIn("magnifier", notes.lower(), "the release notes still promise a magnifier lens")
        self.assertNotIn("பூதக்கண்ணாடி", notes, "the Tamil release notes still promise a magnifier lens")
        # v3.23 took the spoken section cues back out, so the notes may not promise those either.
        self.assertNotIn("அடுத்து", notes, "the release notes still promise spoken section cues")
        self.assertNotIn("announces itself", notes, "the release notes still promise spoken section cues")
        # And what does ship is still in there, in both languages.
        self.assertIn("price-change alerts", notes)
        self.assertIn("தினசரி விலை", notes)
        self.assertIn("Home Place", notes)


class BriefingCopyContract(unittest.TestCase):
    """What the morning briefing says, and which switches it offers, after the review."""

    @classmethod
    def setUpClass(cls):
        cls.briefings = (VOICE / "Briefings.kt").read_text(encoding="utf-8")
        cls.window = (UI / "BriefingWindow.kt").read_text(encoding="utf-8")
        cls.plan = (VOICE / "NewsPlaybackPlan.kt").read_text(encoding="utf-8")

    def test_morning_has_no_battery_line_but_evening_keeps_it(self):
        morning = self.briefings.split("fun morning(")[1].split("fun morningNow")[0]
        evening = self.briefings.split("fun evening(")[1]
        self.assertNotIn("battery(c,ta)", morning, "the morning briefing still reads the battery")
        self.assertIn("battery(c,ta)", evening, "the evening summary must keep its battery line")
        self.assertIn("nightBattery", evening)

    def test_the_dead_battery_toggle_is_not_offered(self):
        # A switch that controls a line that no longer exists is worse than no switch at all.
        self.assertNotIn("Battery and charging", self.window)
        self.assertIn("Battery and sampled drops", self.window, "evening battery is a separate switch")

    def test_only_the_two_opt_in_sections_stay_opt_in(self):
        self.assertIn('setOf("evening","morningUsage")', self.briefings)
        self.assertNotIn('"nightHeadlines")', self.briefings.split("fun on(")[1].split("\n")[1])

    def test_no_spoken_section_cue_survives(self):
        # The file's own comment quotes the phrases it removed, so check the code rather than the text:
        # no cue string and no transition helper may appear on a line that can execute.
        code = "\n".join(
            line for line in self.plan.splitlines()
            if not line.strip().startswith(("*", "//", "/*"))
        )
        self.assertNotIn("அடுத்து", code)
        self.assertNotIn("Next, ", code)
        self.assertNotIn("transition(", code)
        self.assertNotIn("category", code.replace("BalancedNewsPolicy.category", ""))
        # The humour warning is not a section label and stays.
        self.assertIn("உண்மைச் செய்தியல்ல", code)


if __name__ == "__main__":
    unittest.main()
