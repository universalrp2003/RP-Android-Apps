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
                     'controller.sendVoice(draft)'):
            self.assertIn(text, panel)
        # 1.1.0 raised the note from 60 s / 1 MiB to a WhatsApp-like 5 min / 8 MiB. The bound must
        # still exist and still be a constant, not a magic number copied into the recorder.
        self.assertIn('MAX_DURATION_MS = 300_000L', capture)
        self.assertIn('MAX_BYTES = 8L * 1024 * 1024', capture)
        self.assertIn('MIN_DURATION_MS = 500L', capture)
        self.assertIn('!foreground || !permission || !verifiedChat || callActive', capture)
        self.assertIn('if (!capture.cleanupFailed) lease.release()', panel)

    def test_verified_voice_playback_is_visible_in_chat(self):
        app = (K / 'WifiTestApp.kt').read_text()
        inline = (K / 'InlineVoiceMessage.kt').read_text()
        chat = (ROOT / 'secretmessage/product/src/main/java/com/rpideas/secretmessage/preview/ui/ChatScreen.kt').read_text()
        self.assertIn('it.voice && it.phase == AttachmentTransferEngine.Phase.COMPLETE', app)
        self.assertIn('InlineVoiceMessage(session, it, onSaveAttachment)', app)
        self.assertIn('if (inlineItemVisible) item', chat)
        self.assertIn('VoiceNotePlayer(session, controller)', inline)
        self.assertIn('controller.done()', inline)
        self.assertNotIn('VoiceNotePlayer(session, controller)', (K / 'AttachmentPanel.kt').read_text())

    def test_receive_consent_completion_and_audio_exclusion(self):
        controller = (K / 'AttachmentUiController.kt').read_text()
        panel = (K / 'AttachmentPanel.kt').read_text()
        player = (K / 'VoiceNotePlayer.kt').read_text()
        call = (K / 'VoiceCallCoordinator.kt').read_text()
        self.assertIn('voice = true', controller)
        self.assertIn('Phase.COMPLETE && state.voice', controller)
        self.assertIn('controller.accept()', panel)
        self.assertIn('controller.playableVoice()', player)
        self.assertIn('Lifecycle.Event.ON_PAUSE', player)
        self.assertIn('closeWhenReleased', call)
        self.assertIn('audio.acquire()', call)
        self.assertIn('audio.held()', call)

if __name__ == '__main__': unittest.main()
