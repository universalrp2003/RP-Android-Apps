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
        self.assertIn('MAX_DURATION_MS = 60_000L', capture)
        self.assertIn('MAX_BYTES = 1_048_576L', capture)
        self.assertIn('!foreground || !permission || !verifiedChat || callActive', capture)
        self.assertIn('if (!capture.cleanupFailed) lease.release()', panel)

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
