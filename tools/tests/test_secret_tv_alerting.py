"""Android TV alerting: a call and a message must both be seen and heard on a television.

Reported from a real Android TV in 1.2.0: everything worked except that nothing ever alerted — no
sound and no window. The causes were all in the alerting path, not in the chat:

1.  `showCall` returned early when notifications were unavailable, and returned *before* starting
    the ringtone. A TV cannot post a notification at all, so a call never made a sound.
2.  The ringtone used `Ringtone` on the phone's ring stream. Televisions have no usable ring
    stream, so even the fallback was silent.
3.  The in-app call screen only appeared when the activity was launched *from* the notification.
    A TV has no notification shade, so that launch never happened and nothing covered the screen.
4.  Message alerts relied entirely on the notification's own sound.

These tests pin the fixes, each by the mistake it prevents from coming back.
"""

import pathlib
import unittest
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[2]
WIFI = ROOT / "secretmessage" / "wifi-test" / "app" / "src" / "main" / "java" / "com" / "rpideas" / "secretmessage" / "wifitest"
PHONE = ROOT / "secretmessage" / "phone-to-phone" / "app"


class CallMustRingWithoutNotificationsTest(unittest.TestCase):
    def setUp(self):
        self.notif = (WIFI / "ChatNotification.kt").read_text(encoding="utf-8")

    def test_the_ring_is_not_gated_on_the_notification_permission(self):
        # Whole function, however long it grows.
        block = self.notif.split("fun showCall(", 1)[1].split("\n    }", 1)[0]
        gate = block.index("val canNotify = allowed(app)")
        ring = block.index("startRinging(app)")
        self.assertLess(gate, ring, "the ring decision must be independent of the notification")
        # The old shape returned before ringing.
        self.assertNotIn("if (!allowed(app)) return", block,
                         "returning early on no-notification made calls silent on TV")

    def test_the_ring_plays_even_when_the_notification_is_skipped(self):
        block = self.notif.split("fun showCall(", 1)[1].split("\n    }", 1)[0]
        self.assertIn("if (canNotify) {", block)
        # startRinging must be outside the canNotify block, so it runs either way. Taken from the
        # last occurrence, which is the one after the notification is posted.
        tail = block.rsplit("startRinging(app)", 1)[0]
        self.assertIn("if (canNotify) {", tail)
        # Nothing between the canNotify block and the ring may be a return.
        after = block.split("if (canNotify) {", 1)[1]
        self.assertNotIn("return", after.split("startRinging(app)", 1)[0],
                         "nothing may return before the ring starts")

    def test_the_ring_uses_a_media_player_not_the_platform_ringtone(self):
        player = (WIFI / "RingPlayer.kt").read_text(encoding="utf-8")
        self.assertIn("MediaPlayer()", player)
        self.assertIn("isLooping = true", player)
        self.assertNotIn("RingtoneManager.getRingtone", player,
                         "Ringtone is silent or null on a television")

    def test_the_ring_uses_a_stream_a_television_actually_has(self):
        player = (WIFI / "RingPlayer.kt").read_text(encoding="utf-8")
        self.assertIn("AudioAttributes.USAGE_ALARM", player,
                      "the notification/ring stream is often routed nowhere on TV")
        self.assertIn("STREAM_ALARM", player)

    def test_the_ring_keeps_going(self):
        player = (WIFI / "RingPlayer.kt").read_text(encoding="utf-8")
        self.assertIn("scheduleWithFixedDelay", player,
                      "some TV firmware stops a looping player after one pass")
        self.assertIn("if (!current.isPlaying) current.start()", player)

    def test_the_ring_can_be_stopped(self):
        player = (WIFI / "RingPlayer.kt").read_text(encoding="utf-8")
        self.assertIn("fun stop()", player)
        rings = (WIFI / "Rings.kt").read_text(encoding="utf-8")
        self.assertIn("ChatNotification.stopRinging", rings)


class CallMustReachTheScreenTest(unittest.TestCase):
    def test_the_in_app_ring_takes_over_the_screen(self):
        app = (WIFI / "WifiTestApp.kt").read_text(encoding="utf-8")
        block = app.split("val ringTakeover =", 1)[1][:1_200]
        self.assertIn("IncomingCallScreen(", block,
                      "a TV has no shade, so the window itself must show the call")
        self.assertIn("return", block, "the takeover must replace the rest of the screen")

    def test_the_screen_is_kept_awake_while_ringing(self):
        app = (WIFI / "WifiTestApp.kt").read_text(encoding="utf-8")
        block = app.split("val ringTakeover =", 1)[1][:1_200]
        self.assertIn("keepScreenOn = true", block,
                      "a TV that sleeps would ring to nobody")

    def test_the_window_can_be_raised_and_the_display_woken(self):
        presentation = (WIFI / "RingPresentation.kt").read_text(encoding="utf-8")
        self.assertIn("ACQUIRE_CAUSES_WAKEUP", presentation)
        self.assertIn("startActivity(intent)", presentation)
        self.assertIn("FLAG_ACTIVITY_BROUGHT_TO_FRONT", presentation)

    def test_it_only_raises_an_app_that_was_already_in_use(self):
        presentation = (WIFI / "RingPresentation.kt").read_text(encoding="utf-8")
        self.assertIn("RECENT_MILLIS", presentation)
        self.assertIn("if (!recent) return", presentation,
                      "a background app must not be able to force itself over the screen")

    def test_a_shown_ring_asks_to_be_presented(self):
        rings = (WIFI / "Rings.kt").read_text(encoding="utf-8")
        self.assertIn("RingPresentation.request(context)", rings)


class MessageMustBeAudibleTest(unittest.TestCase):
    def test_a_message_sounds_when_no_notification_can(self):
        notif = (WIFI / "ChatNotification.kt").read_text(encoding="utf-8")
        block = notif.split("fun showMessages(", 1)[1][:1200]
        self.assertIn("MessageAlert.play(context)", block)
        # 1.3.1: the tone is now played for every arrival, not only when the notification cannot be
        # shown, because the notification channel itself is silent (see the parity test). The
        # television case still holds: the sound is played before the permission check returns.
        self.assertIn("if (alert) MessageAlert.play(context)\n        if (!allowed(context)) return", block)
        self.assertIn("setSound(null, null)", notif,
                      "a sounding message channel would double the app's own tone")

    def test_the_message_sound_never_loops(self):
        alert = (WIFI / "MessageAlert.kt").read_text(encoding="utf-8")
        self.assertIn("isLooping = false", alert,
                      "a looping message tone would be indistinguishable from a call")
        self.assertNotIn("scheduleWithFixedDelay", alert)

    def test_the_message_sound_never_overlaps_a_ringing_call(self):
        alert = (WIFI / "MessageAlert.kt").read_text(encoding="utf-8")
        self.assertIn("if (RingPlayer.isRinging()) return", alert)

    def test_a_countdown_update_does_not_re_alert(self):
        notif = (WIFI / "ChatNotification.kt").read_text(encoding="utf-8")
        self.assertIn("alert: Boolean = true", notif)
        self.assertIn(".setOnlyAlertOnce(!alert)", notif,
                      "the sweeper refreshes every second; each tick must not chirp")
        sweeper = (WIFI / "AwayInboxSweeper.kt").read_text(encoding="utf-8")
        self.assertIn("alert = hasNew", sweeper)
        self.assertIn("private var alerted: Set<Pair<String, String>>", sweeper)
        self.assertIn("!alerted.containsAll(ids)", sweeper)


class CallersStillResolveTest(unittest.TestCase):
    """A method that is called but no longer defined is a compile error nobody sees until CI."""

    def test_every_stop_ringing_caller_has_a_definition(self):
        notif = (WIFI / "ChatNotification.kt").read_text(encoding="utf-8")
        self.assertIn("fun stopRinging(context: Context)", notif,
                      "declining, answering and expiry all call this; losing it breaks the build")
        for path in WIFI.glob("*.kt"):
            text = path.read_text(encoding="utf-8")
            if path.name == "ChatNotification.kt":
                continue
            if "ChatNotification.stopRinging" in text:
                self.assertIn("fun stopRinging", notif, f"{path.name} calls it")

    def test_the_ring_player_defines_start_and_stop(self):
        player = (WIFI / "RingPlayer.kt").read_text(encoding="utf-8")
        for name in ("fun start(context: Context)", "fun stop()", "fun isRinging()"):
            self.assertIn(name, player)

    def test_layout_params_import_is_not_needed_only_for_legacy_window_flags(self):
        # Guards against a half-removed method leaving an unresolved reference behind.
        activity = (WIFI / "WifiTestActivity.kt").read_text(encoding="utf-8")
        if "LayoutParams.FLAG_TURN_SCREEN_ON" in activity:
            self.assertIn("import android.view.WindowManager", activity)


class TelevisionManifestTest(unittest.TestCase):
    def test_leanback_is_declared_and_optional(self):
        manifest = ET.parse(PHONE / "src" / "main" / "AndroidManifest.xml").getroot()
        android = "{http://schemas.android.com/apk/res/android}"
        features = {f.get(android + "name"): f.get(android + "required")
                    for f in manifest.findall("uses-feature")}
        self.assertEqual("false", features.get("android.software.leanback"),
                         "leanback lets a TV launcher list the app; it must stay optional")
        self.assertEqual("false", features.get("android.hardware.touchscreen"),
                         "requiring touchscreen would make the app uninstallable on a TV")

    def test_no_feature_is_required(self):
        manifest = ET.parse(PHONE / "src" / "main" / "AndroidManifest.xml").getroot()
        android = "{http://schemas.android.com/apk/res/android}"
        required = [f.get(android + "name") for f in manifest.findall("uses-feature")
                    if f.get(android + "required") != "false"]
        self.assertEqual([], required, f"these would block a TV install: {required}")


if __name__ == "__main__":
    unittest.main()
