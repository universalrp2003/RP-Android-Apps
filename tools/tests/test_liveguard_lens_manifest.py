"""v3.23 — the floating magnifier lens: what it may and may not declare.

The lens is the first Live Guard feature that can see the whole screen. That makes the manifest the
security boundary, and a manifest is exactly the kind of file a later edit changes without anyone
noticing: dropping the foreground-service type means Android throws at the moment the owner taps the
handle, and re-adding an Accessibility service would silently widen what the app was allowed to read.
The repo has been promise-verified at this level before (see test_backup_policy.py), so the same
approach applies here.

Source-level gate, no build required.
"""

import pathlib
import unittest
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[2]
MANIFEST = ROOT / "cleaner" / "src" / "main" / "AndroidManifest.xml"
NOTIFY = ROOT / "cleaner" / "src" / "main" / "java" / "com" / "universalrp" / "cleansweep" / "notify"
UI = ROOT / "cleaner" / "src" / "main" / "java" / "com" / "universalrp" / "cleansweep" / "ui"
DATA = ROOT / "cleaner" / "src" / "main" / "java" / "com" / "universalrp" / "cleansweep" / "data"
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"


class LensManifestContract(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tree = ET.parse(MANIFEST)
        cls.root = cls.tree.getroot()
        cls.xml = MANIFEST.read_text(encoding="utf-8")
        cls.service = (NOTIFY / "LensProjectionService.kt").read_text(encoding="utf-8")
        cls.control = (NOTIFY / "FloatingLensControl.kt").read_text(encoding="utf-8")
        cls.geometry = (NOTIFY / "LensGeometry.kt").read_text(encoding="utf-8")
        cls.activity = (UI / "LensPermissionActivity.kt").read_text(encoding="utf-8")
        cls.repo = (DATA / "SettingsRepo.kt").read_text(encoding="utf-8")
        cls.boot = (NOTIFY / "BootReceiver.kt").read_text(encoding="utf-8")

    def permissions(self):
        return {
            node.get(ANDROID_NS + "name")
            for node in self.root.findall("uses-permission")
        }

    def components(self, tag):
        return {node.get(ANDROID_NS + "name"): node for node in self.root.findall("application/" + tag)}

    def test_screen_capture_foreground_permission_is_declared(self):
        # Android 14+ refuses a mediaProjection foreground service without this exact permission.
        self.assertIn("android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION", self.permissions())

    def test_lens_service_declares_the_media_projection_type(self):
        node = self.components("service").get(".notify.LensProjectionService")
        self.assertIsNotNone(node, "LensProjectionService is not declared in the manifest")
        self.assertEqual("mediaProjection", node.get(ANDROID_NS + "foregroundServiceType"))
        # Exported would let another app start the capture with a stolen consent token.
        self.assertEqual("false", node.get(ANDROID_NS + "exported"))

    def test_consent_activity_is_not_exported(self):
        node = self.components("activity").get(".ui.LensPermissionActivity")
        self.assertIsNotNone(node, "LensPermissionActivity is not declared in the manifest")
        self.assertEqual("false", node.get(ANDROID_NS + "exported"))
        self.assertEqual("true", node.get(ANDROID_NS + "excludeFromRecents"))

    def test_still_no_accessibility_service_anywhere(self):
        # The lens must not become the reason an Accessibility service comes back. It magnifies pixels
        # off the display; it never reads other apps' windows or automates their taps.
        combined = self.xml + self.service + self.control
        self.assertNotIn("accessibilityservice", combined.lower())
        self.assertNotIn("AccessibilityService", combined)
        self.assertNotIn("android.intent.action.BIND_ACCESSIBILITY_SERVICE", combined)
        for receiver in self.root.findall("application/service"):
            for filter_node in receiver.findall("intent-filter"):
                for action in filter_node.findall("action"):
                    self.assertNotEqual(
                        "android.accessibilityservice.AccessibilityService",
                        action.get(ANDROID_NS + "name"),
                    )

    def test_lens_is_off_until_the_owner_turns_it_on(self):
        # A feature that can see the screen cannot default on, whatever the other defaults became.
        self.assertIn('getBoolean(KEY_ENABLED, false)', self.control)
        self.assertRegex(self.repo, r"FLOATING_LENS_BUTTON\] \?: false")

    def test_boot_reattaches_the_handle_but_never_the_capture(self):
        # Boot may add the handle. Starting MediaProjection without a fresh consent is both impossible
        # on Android 14+ and exactly what the owner is not agreeing to by rebooting.
        self.assertIn("FloatingLensControl.sync(", self.boot)
        self.assertNotIn("LensProjectionService", self.boot)

    def test_the_lens_writes_nothing_to_disk(self):
        # No file, no cache, no upload: the crop lives in a Bitmap in this process and dies with it.
        for needle in ("openFileOutput", "File(", "getExternalFilesDir", "HttpURLConnection", "OkHttp",
                       "putString(", "Bitmap.createBitmap(", "MediaStore"):
            found = needle in self.service
            if needle == "Bitmap.createBitmap(":
                self.assertTrue(found, "the lens must allocate its own in-memory bitmap")
                continue
            self.assertFalse(found, f"LensProjectionService touches {needle!r}")
        self.assertNotIn("getExternalCacheDir", self.control)

    def test_foreground_service_type_is_passed_to_startforeground(self):
        # Android 14+ checks the runtime type against the manifest, not just the declaration.
        self.assertIn("ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION", self.service)
        self.assertIn("ServiceCompat.startForeground(", self.service)

    def test_consent_is_requested_per_session(self):
        # The consent intent comes from the activity, and the service is started from that result only.
        self.assertIn("createScreenCaptureIntent()", self.activity)
        self.assertIn("LensProjectionService.open(", self.activity)
        self.assertNotIn("getMediaProjection", self.control)
        self.assertIn("startForegroundService", self.service)

    def test_lens_touches_are_not_swallowed(self):
        # The lens window must be FLAG_NOT_TOUCHABLE, or the owner cannot scroll the text they are
        # trying to magnify. The handle window keeps its own touches so it can still be dragged.
        self.assertIn("FLAG_NOT_TOUCHABLE", self.service)
        self.assertNotIn("FLAG_NOT_TOUCHABLE", self.control)

    def test_documented_sizes(self):
        # The review asked for these numbers specifically; a silent change to them is a change to the
        # promise made in the release notes.
        self.assertIn("LENS_WIDTH_DP = 220", self.geometry)
        self.assertIn("LENS_HEIGHT_DP = 140", self.geometry)
        self.assertIn("DEFAULT_ZOOM = 2.5f", self.geometry)
        self.assertIn("ZOOM_LEVELS = listOf(2.0f, 3.0f, 4.0f)", self.geometry)
        self.assertIn("HANDLE_DP = 42", self.geometry)

    def test_privacy_policy_tells_the_truth_about_it(self):
        privacy = (ROOT / "PRIVACY.md").read_text(encoding="utf-8")
        section = privacy.split("### Ramesh Radio")[0]
        self.assertIn("magnifier", section.lower(), "the lens is not explained in the Live Guard privacy section")
        self.assertIn("screen capture", section.lower(), "the privacy copy must say the lens captures the screen")
        self.assertIn("not saved", section.lower(), "the privacy copy must say the captured pixels are not saved")
        # The sentence that made this app trustworthy is the one about not being an Accessibility
        # service. The lens must not be the reason it disappears.
        self.assertRegex(section, r"(?i)does not use an accessibility service")

    def test_release_notes_describe_what_ships(self):
        notes = (ROOT / "releases" / "live-guard-v3.23.md").read_text(encoding="utf-8")
        self.assertIn("magnifier", notes.lower(), "the lens is not in the release notes")
        self.assertIn("பூதக்கண்ணாடி", notes, "the lens is not in the Tamil release notes")
        # v3.23 review took the section cues back out, so the notes may not promise them any more.
        self.assertNotIn("அடுத்து", notes, "the release notes still promise spoken section cues")
        self.assertNotIn("announces itself", notes, "the release notes still promise spoken section cues")


if __name__ == "__main__":
    unittest.main()
