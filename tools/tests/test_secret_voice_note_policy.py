"""Source guardrails; Android instrumentation and real phones are still needed."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
K = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'

class VoiceNotePolicy(unittest.TestCase):
    def test_capture_is_explicit_foreground_and_bounded(self):
        panel = (K / 'VoiceNotePanel.kt').read_text()
        capture = (K / 'VoiceNoteCapture.kt').read_text()
        for text in ('Lifecycle.Event.ON_PAUSE', 'capture.close()', 'CONNECTED_MLS_VERIFIED',
                     'permission.launch(Manifest.permission.RECORD_AUDIO)', 'lease.acquire()',
                     'controller.sendVoice(draft.file)'):
            self.assertIn(text, panel)
        # 1.1.0 raised the note from 60 s / 1 MiB to a WhatsApp-like 5 min / 8 MiB. The bound must
        # still exist and still be a constant, not a magic number copied into the recorder.
        self.assertIn('MAX_DURATION_MS = 300_000L', capture)
        self.assertIn('MAX_BYTES = 8L * 1024 * 1024', capture)
        self.assertIn('MIN_DURATION_MS = 500L', capture)
        self.assertIn('!foreground || !permission || !verifiedChat || callActive', capture)
        self.assertIn('if (!capture.cleanupFailed) lease.release()', panel)
        self.assertIn('capture.discardReady(draft)', panel)
        self.assertIn('readyDraft() != draft', capture)

    def test_verified_voice_playback_is_visible_in_chat(self):
        app = (K / 'WifiTestApp.kt').read_text()
        inline = (K / 'InlineVoiceMessage.kt').read_text()
        chat = (ROOT / 'secretmessage/product/src/main/java/com/rpideas/secretmessage/preview/ui/ChatScreen.kt').read_text()
        # 1.2.2: the bubble is no longer drawn from the transfer snapshot. Drawing it from
        # `phase == COMPLETE` made a played voice message disappear, because retiring the finished
        # transfer cleared that phase. The bubble now has its own `visible` flag and countdown.
        self.assertIn('var voiceBubble by remember', app)
        self.assertIn('if (voiceBubble.visible)', app)
        self.assertIn('ChatInlineTimelineItem("legacy-voice", voiceBubble.observedAt)', app)
        self.assertIn('InlineVoiceMessage(session, controller, incoming = voiceBubble.incoming, expectedFile = voiceBubble.file,', app)
        self.assertNotIn('it.voice && it.phase == AttachmentTransferEngine.Phase.COMPLETE', app)
        self.assertIn('if (inlineItemVisible) item', chat)
        self.assertIn('VoiceNotePlayer(session, controller, it)', inline)
        player = (K / 'VoiceNotePlayer.kt').read_text()
        self.assertIn('controller.playableVoice() == expectedFile', player)
        self.assertIn('takeIf { it == expectedFile }', player)
        # A finished transfer retires itself so the next message needs no tap; that must not take
        # the bubble with it, and the owner asked for no "Done" button in the conversation.
        self.assertIn('if (isNewest && controller.finishedOnItsOwn()) controller.retire()', inline)
        self.assertNotIn('controller.done()', inline)
        self.assertNotIn('Text(tr("Done"))', inline)
        self.assertNotIn('onClick = { controller.done() }', inline)
        self.assertNotIn('VoiceNotePlayer(session, controller)', (K / 'AttachmentPanel.kt').read_text())

    def test_finished_transfer_retires_without_losing_the_voice_note(self):
        controller = (K / 'AttachmentUiController.kt').read_text()
        app = (K / 'WifiTestApp.kt').read_text()
        # Retiring frees the engine for the next message but must not delete a voice file the
        # bubble is still showing: that deletion is what made a played note vanish.
        self.assertIn('val keep = worker.state.value.voice && receivedFile != null', controller)
        self.assertIn('fun releaseVoice(expected: File?)', controller)
        # Expiry, and only expiry, releases the file.
        self.assertIn('bubble.controller?.releaseVoice(bubble.file)', app)
        self.assertIn('bubble.lifetimeSeconds * 1_000L', app)
        self.assertNotIn('voiceViewSeconds = settings.viewSeconds', app)
        self.assertIn('if (receivedFile == expected)', controller)
        self.assertNotIn('storage.clear()', controller.split('fun releaseVoice(expected: File?)', 1)[1].split('override fun close()', 1)[0])

    def test_microphone_lives_inside_the_plus_in_the_corner(self):
        deck = (ROOT / 'secretmessage/product/src/main/java/com/rpideas/secretmessage/preview/ui/CustomInputDeck.kt').read_text()
        chat = (ROOT / 'secretmessage/product/src/main/java/com/rpideas/secretmessage/preview/ui/ChatScreen.kt').read_text()
        app = (K / 'WifiTestApp.kt').read_text()
        panel = (K / 'AttachmentPanel.kt').read_text()
        plus = (K / 'ComposerPlus.kt').read_text()
        # The owner's final layout: "Move the file attach + to bottom right corner in chat window,
        # also remove mic and include it in + inside record and send." The composer has one "+" slot
        # at its right end, the microphone is inside it, and the status panel owns neither.
        self.assertIn('plusMenu: @Composable () -> Unit = {}', deck)
        self.assertIn('plusMenu()', deck)
        self.assertIn('plusMenu = plusMenu', chat)
        self.assertIn('if (features.files && (attachments != null || attachmentPin != null)) {', app)
        self.assertIn('ComposerPlus(session, attachments, attachmentPin, onChooseAttachment)', app)
        self.assertNotIn('microphone: @Composable () -> Unit = {}', deck)
        self.assertNotIn('VoiceNotePanel(session, controller)', panel)
        self.assertIn('VoiceNotePanel(session, controller)', plus)
        # Selecting voice must leave the menu visible: the recorder is nested in it.
        self.assertNotIn('if (recording) open = false', plus)
        self.assertIn('if (!open) recording = false', plus)

    def test_voice_gesture_is_hold_to_talk_with_symbols_only(self):
        hold = (K / 'VoiceHold.kt').read_text()
        panel = (K / 'VoiceNotePanel.kt').read_text()
        for text in ('MIN_SEND_MILLIS = 1_000L', 'MAX_RECORD_MILLIS = 295_000L',
                     'CANCEL_DISTANCE_PX', 'LOCK_DISTANCE_PX', 'KEEP_RECORDING', 'LOCKED'):
            self.assertIn(text, hold)
        self.assertIn('awaitPointerEventScope', panel)
        # Locked means the finger is lifted and recording continues; a tap then sends.
        self.assertIn('VoiceHold.Outcome.LOCKED, VoiceHold.Outcome.KEEP_RECORDING -> Unit', panel)
        self.assertIn('VoiceHold.reachedLimit', panel)

    def test_receive_consent_completion_and_audio_exclusion(self):
        controller = (K / 'AttachmentUiController.kt').read_text()
        panel = (K / 'AttachmentPanel.kt').read_text()
        player = (K / 'VoiceNotePlayer.kt').read_text()
        call = (K / 'VoiceCallCoordinator.kt').read_text()
        self.assertIn('voice = true', controller)
        # Playback depends on the verified file still existing, not on the transfer phase: the
        # phase is cleared as soon as a finished transfer retires itself.
        self.assertIn('receivedFile?.takeIf { it.isFile && it.length() in 1..VoiceNoteCapture.MAX_BYTES }',
                      controller)
        self.assertIn('controller.accept()', panel)
        self.assertIn('controller.playableVoice()', player)
        self.assertIn('Lifecycle.Event.ON_PAUSE', player)
        self.assertIn('closeWhenReleased', call)
        self.assertIn('audio.acquire()', call)
        self.assertIn('audio.held()', call)

if __name__ == '__main__': unittest.main()
