"""Phone to Phone 1.1.0: video, full-screen incoming calls, bigger transfers, diagnostics.

The Android toolchain is not available in every environment this repository is edited in, so the
Java/Kotlin half of these features cannot be compiled here. These tests are the substitute that
still fails loudly if the features are half-wired: they check that every new capability has its
build flag, permission, manifest attribute, entry point and test, and that the old "1.0.0 has no
video" assumptions are gone rather than left behind contradicting the new behaviour.

Each check names the exact mistake it prevents.
"""

import pathlib
import re
import unittest
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[2]
APP = ROOT / "secretmessage" / "phone-to-phone" / "app"
GRADLE = APP / "build.gradle.kts"
MANIFEST = APP / "src" / "main" / "AndroidManifest.xml"
SMS = ROOT / "secretmessage"
SHARED = SMS / "wifi-test" / "app" / "src" / "main" / "java" / "com" / "rpideas" / "secretmessage" / "wifitest"
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"


def manifest_text():
    return MANIFEST.read_text(encoding="utf-8")


def requested_permissions():
    tree = ET.parse(MANIFEST)
    names = set()
    for node in tree.getroot().findall("uses-permission"):
        name = node.get(ANDROID_NS + "name")
        if name:
            names.add(name)
    return names


class VideoCallTest(unittest.TestCase):
    def test_video_is_enabled_for_this_app(self):
        """1.0.0 shipped with video off on purpose; 1.1.0 turns it on."""
        gradle = GRADLE.read_text(encoding="utf-8")
        self.assertIn('buildConfigField("boolean", "VIDEO_CALL_AVAILABLE", "true")', gradle,
                      "the video flag is off, so no video UI or signalling is reachable")

    def test_camera_permission_ships_with_the_feature(self):
        text = manifest_text()
        self.assertIn('<uses-permission android:name="android.permission.CAMERA" />', text,
                      "video without the CAMERA permission fails at the first frame")
        self.assertNotIn('android:name="android.permission.CAMERA" tools:node="remove"', text,
                         "the old removal rule must be gone, or the permission is stripped at merge time")

    def test_camera_is_optional_hardware_so_voice_users_can_install(self):
        text = manifest_text()
        for feature in ("android.hardware.camera", "android.hardware.camera.front"):
            match = re.search(r'uses-feature android:name="' + re.escape(feature) + r'"([^/]*)/', text)
            self.assertIsNotNone(match, f"{feature} is not declared")
            self.assertIn('android:required="false"', match.group(1),
                          f"{feature} must be required=false or a phone without it cannot install")

    def test_the_video_ui_and_signalling_are_reachable(self):
        """The shared code gates video on the flag; both gates must exist and both must be on now."""
        lan = (SHARED / "LanChatSession.kt").read_text(encoding="utf-8")
        self.assertIn("BuildConfig.VIDEO_CALL_AVAILABLE", lan)
        app = (SHARED / "WifiTestApp.kt").read_text(encoding="utf-8")
        self.assertIn("if (BuildConfig.VIDEO_CALL_AVAILABLE) VideoCallPanel(session)", app)

    def test_android_test_no_longer_asserts_video_is_absent(self):
        test = (APP / "src/androidTest/java/com/rpideas/secretmessage/wifitest/"
                "PhoneToPhoneBrandNativeTest.kt").read_text(encoding="utf-8")
        self.assertNotIn("assertFalse(BuildConfig.VIDEO_CALL_AVAILABLE)", test,
                         "a shipped assertion still says this app has no video")
        self.assertNotIn("assertFalse(Manifest.permission.CAMERA in requested)", test,
                         "a shipped assertion still says this app must not request the camera")


class IncomingCallSurfaceTest(unittest.TestCase):
    def test_the_surface_exists_and_is_wired_into_the_activity(self):
        surface = SHARED / "IncomingCallSurface.kt"
        self.assertTrue(surface.is_file(), "the full-screen incoming call surface is missing")
        text = surface.read_text(encoding="utf-8")
        for needed in ("fun canShowOverLock", "fun shouldTakeOver", "fun callerLabel", "IncomingCallScreen"):
            self.assertIn(needed, text)
        self.assertIn("onAnswer", text)
        self.assertIn("onDecline", text)

    def test_activity_can_appear_over_the_lock_screen_and_other_apps(self):
        text = manifest_text()
        self.assertIn('android:showWhenLocked="true"', text,
                      "without this an incoming call cannot appear over the lock screen")
        self.assertIn('android:turnScreenOn="true"', text,
                      "the screen must wake for an incoming call, like a phone call")
        self.assertIn("android.permission.USE_FULL_SCREEN_INTENT", requested_permissions(),
                      "Android 14+ needs this for a full-screen incoming-call intent")

    def test_answering_does_not_end_a_live_chat_by_accident(self):
        text = (SHARED / "IncomingCallSurface.kt").read_text(encoding="utf-8")
        self.assertIn("fun shouldTakeOver(connected: Boolean, pendingIsThisRing: Boolean)", text)
        self.assertIn("!connected || pendingIsThisRing", text,
                      "a ring must not take over an unrelated live chat or call")


class AttachmentAndVoiceSizeTest(unittest.TestCase):
    def test_file_cap_was_raised_to_one_hundred_and_twenty_eight_mebibytes(self):
        guard = (SHARED / "AttachmentReceiveGuard.kt").read_text(encoding="utf-8")
        # 64 MiB refused the owner's own 78 MB app package, the first file he tried to send.
        self.assertIn("const val MAX_BYTES = 128L * 1024 * 1024", guard,
                      "the file cap is not the 128 MiB the 78 MB report required")

    def test_the_cap_is_still_a_cap(self):
        """Raising it must not turn it into 'unlimited': the receive guard checks it."""
        guard = (SHARED / "AttachmentReceiveGuard.kt").read_text(encoding="utf-8")
        self.assertIn("require(expectedSize in 1..MAX_BYTES", guard)
        storage = (SHARED / "AttachmentStorage.kt").read_text(encoding="utf-8")
        self.assertIn("AttachmentReceiveGuard.MAX_BYTES", storage)

    def test_chunk_size_was_not_raised_with_the_file_cap(self):
        """Chunks travel inside MLS frames; a bigger file must not mean a bigger frame."""
        guard = (SHARED / "AttachmentReceiveGuard.kt").read_text(encoding="utf-8")
        self.assertIn("const val MAX_CHUNK = 16 * 1024", guard)

    def test_voice_notes_are_whatsapp_length_but_bounded(self):
        capture = (SHARED / "VoiceNoteCapture.kt").read_text(encoding="utf-8")
        self.assertIn("const val MAX_DURATION_MS = 300_000L", capture,
                      "a 60 second cut-off is not what the owner asked for")
        self.assertIn("MIN_DURATION_MS = 500L", capture)
        self.assertRegex(capture, r"MAX_BYTES = \d+L? ?\* ?1024 ?\* ?1024",
                         "the byte cap must stay explicit so a draft cannot grow without limit")


class DiagnosticsTest(unittest.TestCase):
    def test_the_screen_and_its_entry_point_exist(self):
        self.assertTrue((SHARED / "ConnectionFacts.kt").is_file())
        self.assertTrue((SHARED / "ConnectionDiagnostics.kt").is_file())
        self.assertTrue((SHARED / "ConnectionDiagnosticsScreen.kt").is_file())
        app = (SHARED / "WifiTestApp.kt").read_text(encoding="utf-8")
        self.assertIn("ConnectionDiagnosticsScreen(", app, "the screen is unreachable")
        self.assertIn("showConnectionCheck", app)
        self.assertIn("Check the connection", app, "the button has no label")

    def test_reachability_comes_from_the_relay_not_a_guess(self):
        diag = (SHARED / "ConnectionDiagnostics.kt").read_text(encoding="utf-8")
        self.assertIn("Doorbell.presence(inboxId)", diag,
                      "reachability must ask the relay, which is what the doorbell already does")
        self.assertIn("AUTO_PING_MILLIS", diag, "auto ping is a stated requirement")
        self.assertIn("Doorbell.link.value == Doorbell.Link.OFF", diag,
                      "this phone being offline must not be reported as the other phone being offline")

    def test_diagnostics_show_only_observed_addresses_with_their_source(self):
        # The owner asked for the real public IP and real relay/TURN endpoints. The invariant is
        # therefore no invented address and no fresh lookup disguised as a live socket peer.
        facts = (SHARED / "ConnectionFacts.kt").read_text(encoding="utf-8")
        self.assertIn("val remoteAddress: String?", facts,
                      "the relay's real address belongs on the diagram")
        self.assertIn("data class TlsHandshake", facts,
                      "the handshake facts come from the live connection, not a guess")
        # Everything in the handshake model is nullable: an absent field must stay absent rather
        # than be filled with a plausible value.
        block = facts.split("data class TlsHandshake", 1)[1].split(") {", 1)[0]
        for line in block.splitlines():
            if line.strip().startswith("val "):
                self.assertIn("?", line, f"handshake field must be nullable: {line.strip()}")
        identity = (SHARED / "NetworkIdentity.kt").read_text(encoding="utf-8")
        self.assertIn("data class PublicAddressObservation", identity,
                      "each public endpoint must retain the STUN server that observed it")
        screen = (SHARED / "ConnectionDiagnosticsScreen.kt").read_text(encoding="utf-8")
        diagram = (SHARED / "ConnectionDiagram.kt").read_text(encoding="utf-8")
        self.assertIn("Internet · this phone · $it", diagram)
        self.assertNotIn("NetworkIdentity.maskAddress", diagram)
        self.assertIn("publicAddresses.firstOrNull()?.endpoint", screen)
        self.assertNotIn("Log.", screen, "none of this may be logged")
        self.assertNotIn("writeText", screen, "none of this may be written to a file")

    def test_the_verdict_never_promises_calls_from_messages(self):
        facts = (SHARED / "ConnectionFacts.kt").read_text(encoding="utf-8")
        self.assertIn("does not prove calls will connect", facts,
                      "the whole point of the diagnostics screen is that these are different paths")


class VersionBumpTest(unittest.TestCase):
    def test_version_and_code_were_bumped_together(self):
        """Anything above the published 1.0.0 is fine; being at 1.0.0 is not."""
        gradle = GRADLE.read_text(encoding="utf-8")
        code = re.search(r"versionCode = (\d+)", gradle)
        name = re.search(r'versionName = "([\d.]+)"', gradle)
        self.assertIsNotNone(code, "the app must declare a versionCode")
        self.assertIsNotNone(name, "the app must declare a versionName")
        self.assertGreater(int(code.group(1)), 1,
                           "installed 1.0.0 phones cannot update to the same code")
        self.assertNotEqual(name.group(1), "1.0.0",
                            "1.0.0 is published; a new build must have its own version")
        # The version in the name and the code must move together, not drift apart. For major
        # version 1 the convention is versionCode = minor + 1 + patch: 1.0.0 -> 1, 1.1.0 -> 2,
        # 1.2.0 -> 3, 1.3.0 -> 4, 1.3.1 -> 5. The patch part was added for 1.3.1, because the older
        # minor + 1 rule gave 1.3.1 the same code as 1.3.0 — and a phone will not install an update
        # whose versionCode has not gone up, so the fix would have been undeliverable.
        major, minor, patch, *_ = (int(part) for part in name.group(1).split("."))
        self.assertEqual(major, 1, "this convention only covers major version 1; update the test")
        self.assertEqual(minor + 1 + patch, int(code.group(1)),
                         f"versionCode {code.group(1)} does not match versionName {name.group(1)}")

    def test_the_published_1_0_0_receipt_is_untouched(self):
        """1.0.0 is published and immutable; a new version must not rewrite its record."""
        release = SMS / "phone-to-phone" / "releases" / "phone-to-phone-v1.0.0.md"
        self.assertTrue(release.is_file())
        text = release.read_text(encoding="utf-8")
        self.assertNotIn("1.1.0", text,
                         "the 1.0.0 release note must not be edited to describe 1.1.0")

    def test_no_document_still_says_video_is_unavailable_in_this_app(self):
        candidate = (ROOT / "docs" / "phone-to-phone-candidate.md").read_text(encoding="utf-8")
        # The 1.0.0 paragraph is history and may keep saying so; the live status must not.
        self.assertTrue(
            "1.1.0" in candidate,
            "docs/phone-to-phone-candidate.md must record the 1.1.0 change, or the only "
            "description of this app still says video is disabled")


if __name__ == "__main__":
    unittest.main()
