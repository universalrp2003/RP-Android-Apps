"""SMS Guard 1.1.26: a received message must be read aloud, and promptly.

13 December 2026, owner report with screenshots: an ICICI Bank debit SMS was on the lock screen
for nine minutes and was never read aloud; other messages were read aloud "a long time after".

Reading the code found three things, none of which a JVM test could see because each lives in how
Android treats the app:

1. The announcement was handed to a background thread and the SMS broadcast then finished. The
   only wake lock belonged to the incoming-SMS check and was released at that same moment. With
   the screen off nothing kept the processor on or the app unfrozen while a downloaded voice was
   being loaded and prepared, so speech happened whenever the phone next let the app run.
2. Turning the screen on stops speech (a 1.1.3 feature). The SMS notification itself wakes the
   lock screen on MIUI and other phones, so the message cancelled its own announcement.
3. "Stop" arriving while a downloaded voice was still being prepared did not stop anything; and
   a clip whose play position never advanced blocked every later announcement.

The behaviour itself needs a phone. These tests pin the wiring so it cannot quietly come undone.
"""
from pathlib import Path
import re
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
BASE = ROOT / "smsguard/src/main/java/com/universalrp/smsguard"
ANDROID = "{http://schemas.android.com/apk/res/android}"
TOOLS = "{http://schemas.android.com/tools}"


def strip_comments(kotlin: str) -> str:
    kotlin = re.sub(r"/\*.*?\*/", "", kotlin, flags=re.S)
    return re.sub(r"(?m)^\s*//.*$", "", kotlin)


class AnnouncementKeepAliveContracts(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.manifest = ET.parse(ROOT / "smsguard/src/main/AndroidManifest.xml").getroot()
        cls.announcer = strip_comments((BASE / "service/SmsVoiceAnnouncer.kt").read_text(encoding="utf-8"))
        cls.service = strip_comments((BASE / "service/SmsAnnouncementService.kt").read_text(encoding="utf-8"))
        cls.engine = strip_comments((BASE / "tts/SherpaOnnxTtsEngine.kt").read_text(encoding="utf-8"))

    # --- 1. the announcement is kept alive ------------------------------------------------

    def test_manifest_declares_exactly_the_playback_foreground_service(self):
        permissions = {p.get(ANDROID + "name"): p for p in self.manifest.findall("uses-permission")}
        for name in ("android.permission.FOREGROUND_SERVICE",
                     "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
                     "android.permission.WAKE_LOCK"):
            self.assertIn(name, permissions)
            self.assertIsNone(permissions[name].get(TOOLS + "node"), name + " must not be stripped")
        other_types = sorted(n for n in permissions
                             if n.startswith("android.permission.FOREGROUND_SERVICE_")
                             and n != "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK")
        self.assertEqual([], other_types)

        services = {s.get(ANDROID + "name"): s for s in self.manifest.findall("application/service")}
        service = services[".service.SmsAnnouncementService"]
        self.assertEqual("false", service.get(ANDROID + "exported"))
        self.assertEqual("mediaPlayback", service.get(ANDROID + "foregroundServiceType"))
        self.assertEqual([], list(service), "no intent-filter: nothing outside the app starts it")
        typed = [n for n, s in services.items() if s.get(ANDROID + "foregroundServiceType")]
        self.assertEqual([".service.SmsAnnouncementService"], typed)

    def test_every_announcement_is_bracketed_by_keep_alive(self):
        enqueue = self.announcer.split("private fun enqueue(", 1)[1].split("private fun runAnnouncement(", 1)[0]
        self.assertLess(enqueue.index("AnnouncementKeepAlive.begin(appCtx)"), enqueue.index("speechWorker.execute"))
        self.assertIn("if (!submitted) AnnouncementKeepAlive.end(appCtx)", enqueue)

        run = self.announcer.split("private fun runAnnouncement(", 1)[1].split("private fun stoppedOutcome(", 1)[0]
        body, final = run.split("} finally {", 1)
        self.assertNotIn("AnnouncementKeepAlive.end", body)
        self.assertEqual(1, final.count("AnnouncementKeepAlive.end(appCtx)"),
                         "released exactly once, on every path out of the job")
        self.assertIn("AnnouncementKeepAlive.extend(appCtx)", body)

        # Both public entry points go through enqueue; neither talks to the worker directly.
        self.assertEqual(1, self.announcer.count("speechWorker.execute"))
        for entry in ("fun speak(", "fun speakSequenceOneByOne("):
            public = self.announcer.split(entry, 1)[1].split("\n    }\n", 1)[0]
            self.assertIn("enqueue(", public)

    def test_wake_lock_always_has_a_timeout_and_is_released(self):
        keep_alive = self.service.split("object AnnouncementKeepAlive", 1)[1].split("class SmsAnnouncementService", 1)[0]
        self.assertIn("PowerManager.PARTIAL_WAKE_LOCK", keep_alive)
        self.assertIn("setReferenceCounted(false)", keep_alive)
        self.assertEqual(["WAKE_TIMEOUT_MS"], re.findall(r"\.acquire\(([^)]*)\)", keep_alive))
        timeout = re.search(r"WAKE_TIMEOUT_MS = ([0-9L *]+)\n", keep_alive).group(1)
        millis = 1
        for factor in timeout.replace("L", "").split("*"):
            millis *= int(factor)
        self.assertTrue(95_000 < millis <= 10 * 60_000, millis)
        end = keep_alive.split("fun end(", 1)[1]
        self.assertIn("release()", end)
        self.assertIn("stopService(", end)

    def test_service_start_can_never_crash_the_sms_path(self):
        # startForegroundService() obliges startForeground() within seconds and crashes the app
        # otherwise - including when the announcement ends first. An ordinary start has no such
        # trap, and both calls are allowed to fail.
        for path in (BASE).rglob("*.kt"):
            self.assertNotIn("startForegroundService(", strip_comments(path.read_text(encoding="utf-8")), path.name)
        begin = self.service.split("fun begin(", 1)[1].split("fun extend(", 1)[0]
        self.assertRegex(begin, r"runCatching \{\s*appCtx\.startService\(")
        start = self.service.split("override fun onStartCommand(", 1)[1].split("override fun onDestroy(", 1)[0]
        self.assertRegex(start, r"runCatching \{\s*ServiceCompat\.startForeground\(")
        self.assertIn("FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK", start)
        self.assertIn("if (AnnouncementKeepAlive.isIdle()) stopSelf()", start)
        self.assertIn("START_NOT_STICKY", start)

    def test_reading_aloud_notice_is_silent_and_says_nothing_about_the_message(self):
        self.assertIn("NotificationManager.IMPORTANCE_LOW", self.service)
        self.assertIn(".setSilent(true)", self.service)
        self.assertIn("ACTION_STOP_VOICE", self.service)
        for forbidden in ("SmsRepository", "IncomingSmsProcessor", "getStringExtra", "BigTextStyle", "sender", "body"):
            self.assertNotIn(forbidden, self.service, forbidden)
        receivers = (BASE / "service/SmsReceivers.kt").read_text(encoding="utf-8")
        self.assertIn("ACTION_STOP_VOICE -> SmsVoiceAnnouncer.stop(", receivers)

    # --- 2. the notification's own screen wake ---------------------------------------------

    def test_screen_wake_goes_through_the_grace_rule(self):
        receiver = self.announcer.split("private val screenOnReceiver", 1)[1].split("private fun ensureScreenReceiverRegistered", 1)[0]
        self.assertLess(receiver.index("AnnouncementStopPolicy.shouldStopForScreenWake("), receiver.index("stop("))
        self.assertEqual(1, receiver.count("stop("))
        self.assertIn("StopReason.SCREEN", receiver)
        self.assertIn("Intent.ACTION_USER_PRESENT", receiver)
        enqueue = self.announcer.split("private fun enqueue(", 1)[1].split("private fun runAnnouncement(", 1)[0]
        self.assertIn("lastRequestElapsedMs.set(requestedAtElapsed)", enqueue)
        self.assertIn("SystemClock.elapsedRealtime()", enqueue)

    # --- 3. stop really stops, and playback cannot hang the queue ---------------------------

    def test_stop_during_voice_preparation_prevents_playback(self):
        speak = self.engine.split("fun speak(", 1)[1].split("private fun playPcm(", 1)[0]
        generate = speak.index("tts.generate(")
        self.assertIn("if (isCancelled()) return true", speak[generate:])
        self.assertLess(speak.index("if (isCancelled()) return true", generate), speak.index("playPcm("))
        self.assertIn("isCancelled = { playbackEpoch.get() != epoch }", self.announcer)

    def test_playback_wait_is_bounded(self):
        play = self.engine.split("private fun playPcm(", 1)[1].split("fun stop()", 1)[0]
        self.assertIn("PlaybackWaitPolicy.maxWaitMillis(written, sampleRate)", play)
        self.assertRegex(play, r"while \([^\n]*System\.nanoTime\(\) < deadlineNs\)")
        self.assertIn("!isCancelled()", play)

    def test_voice_model_is_not_loaded_while_holding_the_stop_lock(self):
        create = self.announcer.split("private fun getOrCreateSherpaEngine(", 1)
        self.assertNotIn("@Synchronized", create[0].rsplit("\n\n", 1)[1])
        body = create[1].split("\n    }\n", 1)[0]
        before, after = body.split("SherpaOnnxTtsEngine.create(", 1)
        self.assertEqual(before.count("{"), before.count("}") + 2,
                         "create() runs inside runCatching only, not inside synchronized")

    # --- every outcome is recorded, without the message --------------------------------------

    def test_outcome_is_recorded_on_every_path_and_carries_no_message_text(self):
        run = self.announcer.split("private fun runAnnouncement(", 1)[1].split("private fun stoppedOutcome(", 1)[0]
        self.assertIn("recordOutcome(", run.split("} finally {", 1)[1])
        enqueue = self.announcer.split("private fun enqueue(", 1)[1].split("private fun runAnnouncement(", 1)[0]
        self.assertIn("AnnouncementOutcome.SKIPPED_CALL", enqueue)
        self.assertIn("AnnouncementOutcome.SKIPPED_APP_VOLUME_ZERO", enqueue)

        record = self.announcer.split("private fun recordOutcome(", 1)[1].split("private data class SpeakResult", 1)[0]
        for forbidden in ("text", "lines", "safeText", "cleaned"):
            self.assertNotRegex(record, r"\b%s\b" % forbidden)
        policy = (BASE / "engine/AnnouncementPolicy.kt").read_text(encoding="utf-8")
        fields = re.search(r"data class AnnouncementRecord\((.*?)\n\)", policy, re.S).group(1)
        self.assertEqual(
            ["atEpochMs", "outcome", "engine", "waitMs", "runMs", "keptAwake", "mediaVolumeZero"],
            re.findall(r"val (\w+):", fields),
        )
        diagnostics = strip_comments((BASE / "service/AnnouncementDiagnostics.kt").read_text(encoding="utf-8"))
        log_line = diagnostics.split("Log.i(", 1)[1].split("\n        )", 1)[0]
        self.assertEqual(
            {"outcome.code", "engine.ifEmpty", "waitMs", "runMs", "keptAwake", "mediaVolumeZero"},
            {m.split(" ")[0].rstrip("}") for m in re.findall(r"\$\{record\.([^}]*)\}", log_line)},
        )

    def test_recent_announcements_are_shown_on_the_controls_screen(self):
        controls = (BASE / "ui/ControlsTab.kt").read_text(encoding="utf-8")
        self.assertIn("RecentAnnouncementsCard(tamil = prefs.tamil, palette = palette)", controls)


if __name__ == "__main__":
    unittest.main()
