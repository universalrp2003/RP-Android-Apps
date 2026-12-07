"""WhatsApp-style behaviour the owner asked for: ticks, away delivery, expiry, call ring.

These are static checks over Kotlin sources because the Android toolchain is not available where
this repository is often edited. Each one names the wrong behaviour it prevents from coming back.
"""

import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
PRODUCT = ROOT / "secretmessage" / "product" / "src" / "main" / "java" / "com" / "rpideas" / "secretmessage" / "preview"
WIFI = ROOT / "secretmessage" / "wifi-test" / "app" / "src" / "main" / "java" / "com" / "rpideas" / "secretmessage" / "wifitest"


class TicksTest(unittest.TestCase):
    def test_ticks_derive_from_the_real_delivery_state(self):
        ticks = (PRODUCT / "chat" / "MessageTicks.kt").read_text(encoding="utf-8")
        # A queued message shows the same single tick as an in-flight one: neither is acknowledged.
        self.assertIn("SENDING_UNDELIVERED", ticks)
        self.assertIn("QUEUED_FOR_PEER -> Kind.SENT", ticks)
        self.assertIn("DELIVERED_WAITING_VIEW -> Kind.DELIVERED", ticks)
        self.assertIn("VIEWED_COUNTING_DOWN -> Kind.READ", ticks)
        self.assertIn("!message.isFromLocalUser -> Kind.INCOMING", ticks,
                      "the other person's messages must never show ticks on this phone")

    def test_one_tick_is_never_promoted_on_a_timer(self):
        """Only an authenticated ack may turn one tick into two."""
        ticks = (PRODUCT / "chat" / "MessageTicks.kt").read_text(encoding="utf-8")
        self.assertNotIn("elapsedRealtime", ticks,
                         "ticks must not depend on a local clock; that would fake delivery")
        self.assertNotIn("remainingSeconds", ticks)

    def test_the_chat_screen_draws_them(self):
        screen = (PRODUCT / "ui" / "ChatScreen.kt").read_text(encoding="utf-8")
        self.assertIn("MessageTicksView(ticks)", screen)
        self.assertIn("ReadTickBlue", screen, "a read message must be visibly different")
        self.assertIn("contentDescription = label", screen,
                      "the ticks need an accessibility label, or a blind user loses the receipt")

    def test_the_timer_text_is_still_shown_next_to_the_ticks(self):
        """A tick cannot say how long is left, and the countdown is the point of this app."""
        screen = (PRODUCT / "ui" / "ChatScreen.kt").read_text(encoding="utf-8")
        self.assertIn("statusLine(message, nowElapsedMillis)", screen)


class AwayInboxTest(unittest.TestCase):
    def setUp(self):
        self.inbox = (WIFI / "AwayInbox.kt").read_text(encoding="utf-8")

    def test_expiry_uses_the_selected_message_lifetime(self):
        self.assertIn("MessageLifetime.clampLifetime(payload.lifetimeSeconds)", self.inbox)
        self.assertIn("MessageLifetime.DEFAULT_LIFETIME_SECONDS", self.inbox)
        self.assertNotIn("EXPIRY_MILLIS = 300_000L", self.inbox)

    def test_it_is_bounded(self):
        self.assertIn("MAX_ENTRIES = 50", self.inbox)
        self.assertIn("droppedForLimit", self.inbox, "a flood must be counted, not silently ignored")

    def test_it_never_touches_disk(self):
        for forbidden in ("File(", "getSharedPreferences", "cacheDir", "filesDir", "writeText"):
            self.assertNotIn(forbidden, self.inbox,
                             f"an unread message must not be written down ({forbidden})")

    def test_the_notification_never_carries_the_words(self):
        self.assertNotIn("payload.content", self.inbox.split("fun notificationText", 1)[1],
                         "the lock-screen line must not contain message text")

    def test_messages_arriving_with_the_chat_closed_are_kept(self):
        session = (WIFI / "LanChatSession.kt").read_text(encoding="utf-8")
        self.assertIn("AwayInbox.add(", session,
                      "a message that arrives while the chat is closed must not be dropped")
        self.assertIn("AwayInbox.markPersisted(entry)", session)
        self.assertIn("replayAwayForCurrentPeer()", session)


class ExpiryPurgeTest(unittest.TestCase):
    """An expired unread message must vanish from the sender's phone too.

    The hook that carries the purge lives in the product module, not in the app: the app depends on
    product, so product cannot import the app. An earlier version had it the other way round and
    the app did not compile at all — hence the explicit ownership check below.
    """

    def test_an_expired_unread_message_is_purged_on_the_sender_too(self):
        sweeper = (WIFI / "AwayInboxSweeper.kt").read_text(encoding="utf-8")
        self.assertIn("PurgeNowSync(entry.id)", sweeper,
                      "expiry must reach the sender, or the text lingers on their phone")
        self.assertIn("OutboundPurge.dispatch", sweeper)
        self.assertIn("expired.filter { it.persisted }", sweeper,
                      "an unsaved reminder must not purge the sender's waiting copy")

    def test_the_hook_lives_in_the_module_everyone_can_import(self):
        model = (PRODUCT / "chat" / "ChatViewModel.kt").read_text(encoding="utf-8")
        self.assertIn("object OutboundPurge", model)
        sweeper = (WIFI / "AwayInboxSweeper.kt").read_text(encoding="utf-8")
        self.assertNotIn("object OutboundPurge", sweeper,
                         "a second copy would silently receive nothing")
        self.assertIn("import com.rpideas.secretmessage.preview.chat.OutboundPurge", sweeper)

    def test_purge_is_connected_to_the_real_transport(self):
        model = (PRODUCT / "chat" / "ChatViewModel.kt").read_text(encoding="utf-8")
        self.assertIn("OutboundPurge.connect", model,
                      "without this the purge never leaves the phone")

    def test_a_missing_transport_does_not_crash_the_sweep(self):
        model = (PRODUCT / "chat" / "ChatViewModel.kt").read_text(encoding="utf-8")
        self.assertIn("send?.invoke(peer, payload) ?: false", model)

    def test_the_purge_does_not_run_on_the_sweep_thread(self):
        sweeper = (WIFI / "AwayInboxSweeper.kt").read_text(encoding="utf-8")
        self.assertIn("Dispatchers.Default", sweeper,
                      "the transport call suspends; on the main-thread tick it would block the UI")

    def test_removal_is_explained_to_both_sides(self):
        notice = (PRODUCT / "chat" / "RemovedNotice.kt").read_text(encoding="utf-8")
        self.assertIn("Your unread message was removed", notice,
                      "the owner asked for 'your unread message removed' text")
        self.assertIn("An unread message was removed when the chat ended", notice)

    def test_the_notice_never_echoes_content(self):
        notice = (PRODUCT / "chat" / "RemovedNotice.kt").read_text(encoding="utf-8")
        # The reason is an enum, so there is no string parameter a message could be passed into.
        self.assertRegex(notice, r"fun text\(reason: Reason, mine: Boolean\): String")
        # No String parameter exists that a message body could be passed into.
        self.assertNotRegex(notice, r"fun text\([^)]*String")


class CallRingTest(unittest.TestCase):
    def setUp(self):
        self.notif = (WIFI / "ChatNotification.kt").read_text(encoding="utf-8")

    def test_message_and_call_are_different_channels(self):
        # The message channel is silent by design: the app's own chosen tone is the only sound, so
        # Android's notification sound cannot double it. Android remembers a channel's sound, so the
        # id carries the promise and the old sounding channel is deleted at start.
        self.assertIn('CHANNEL_MESSAGES = "chat_messages_silent"', self.notif)
        self.assertIn('CHANNEL_MESSAGES_LEGACY = "chat_messages"', self.notif)
        # The deletion lives in its own file: ChatNotification must never delete a channel, or a
        # future edit could reset the sound somebody chose.
        legacy = (WIFI / "LegacyChannels.kt").read_text(encoding="utf-8")
        self.assertIn("deleteNotificationChannel", legacy)
        self.assertNotIn("deleteNotificationChannel", self.notif)
        self.assertIn('CHANNEL_CALLS = "chat_requests"', self.notif,
                      "a call and a message must not share a channel: one rings, one does not")

    def test_a_call_rings_continuously(self):
        # 1.2.0 moved the sound itself into RingPlayer, because a television cannot use the
        # platform ringtone and the owner reported calls arriving silently there.
        self.assertIn("startRinging", self.notif)
        player = (WIFI / "RingPlayer.kt").read_text(encoding="utf-8")
        self.assertIn("scheduleWithFixedDelay", player,
                      "a single notification chirp is not a ringing phone")
        self.assertIn("isLooping = true", player)

    def test_the_ring_stops(self):
        self.assertIn("fun stopRinging", self.notif)
        player = (WIFI / "RingPlayer.kt").read_text(encoding="utf-8")
        self.assertIn("fun stop()", player)
        rings = (WIFI / "Rings.kt").read_text(encoding="utf-8")
        self.assertIn("ChatNotification.stopRinging", rings,
                      "declining or answering must silence the phone")

    def test_a_call_can_be_reached_from_the_lock_screen(self):
        self.assertIn("setFullScreenIntent(fullScreen, true)", self.notif)
        self.assertIn("CATEGORY_CALL", self.notif)

    def test_a_message_announces_once_rather_than_ringing(self):
        self.assertNotIn("scheduleWithFixedDelay", self.notif.split("fun showMessages")[1].split("fun cancelMessages")[0],
                         "a message must not ring continuously")

    def test_a_call_produces_one_notification_not_two(self):
        rings = (WIFI / "Rings.kt").read_text(encoding="utf-8")
        self.assertNotIn("ChatNotification.showCall(context.applicationContext, incoming)", rings,
                         "RingNotifier.show already forwards; calling both double-alerts")
        self.assertEqual(rings.count("ChatNotification.showCall"), 1)

    def test_declining_from_the_notification_is_handled(self):
        activity = (WIFI / "WifiTestActivity.kt").read_text(encoding="utf-8")
        self.assertIn("ACTION_DECLINE_CALL", activity)
        self.assertIn("Rings.dismiss(this)", activity)

    def test_neither_channel_shows_text_or_a_name_on_the_lock_screen(self):
        # Only the message body may read the stored payload for counting, never for the text.
        for suspicious in ("payload.content", "message.content"):
            self.assertNotIn(suspicious, self.notif)


class VoiceNoteWhileAwayTest(unittest.TestCase):
    def test_a_completed_transfer_can_announce_itself(self):
        worker = (WIFI / "AttachmentTransferWorker.kt").read_text(encoding="utf-8")
        self.assertIn("onCompletedWhileAway", worker)
        self.assertIn("announced = key", worker,
                      "a repaint must not re-alert the same voice note")

    def test_the_alert_is_suppressed_while_the_chat_is_open(self):
        session = (WIFI / "LanChatSession.kt").read_text(encoding="utf-8")
        self.assertIn("if (!chatVisible) ArrivedAttachment.announce", session,
                      "announcing while the person is reading it would be noise")

    def test_the_voice_alert_does_not_ring_like_a_call(self):
        arrived = (WIFI / "ArrivedAttachment.kt").read_text(encoding="utf-8")
        self.assertNotIn("scheduleWithFixedDelay", arrived)
        self.assertNotIn("Ringtone", arrived)

    def test_the_file_name_stays_off_the_lock_screen(self):
        arrived = (WIFI / "ArrivedAttachment.kt").read_text(encoding="utf-8")
        # announce() takes the name, but it must not reach setContentText.
        body = arrived.split("val text = when", 1)[1].split(".build()", 1)[0]
        code = "\n".join(line for line in body.splitlines() if not line.strip().startswith("//"))
        self.assertNotIn("name", code.replace("name:", ""))

    def test_it_uses_the_same_message_channel_as_chat_messages(self):
        arrived = (WIFI / "ArrivedAttachment.kt").read_text(encoding="utf-8")
        self.assertIn("ChatNotification.CHANNEL_MESSAGES", arrived,
                      "voice notes and messages should look like one app, not two")
        # And it must not add a second sound on top of the notification.
        self.assertIn("MessageAlert.play(app)", arrived)


class NoOpenChatRequiredTest(unittest.TestCase):
    def test_the_receive_path_no_longer_requires_the_chat_to_be_open(self):
        session = (WIFI / "LanChatSession.kt").read_text(encoding="utf-8")
        block = session.split("val payload = PayloadCodec.decode(text)", 1)[1].split('"DELIVERED" ->', 1)[0]
        self.assertIn("!handled", block)
        self.assertIn("AwayInbox", block)
        # The old shape returned early when there was no listener.
        self.assertNotIn("listener?.invoke(payload) ?:", block)


if __name__ == "__main__":
    unittest.main()
