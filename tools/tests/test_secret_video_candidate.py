"""Release-sensitive guardrails for foreground video call candidate."""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / 'secretmessage/wifi-test/app/src/main'
JAVA = MAIN / 'java/com/rpideas/secretmessage/wifitest'
ANDROID = '{http://schemas.android.com/apk/res/android}'
TOOLS = '{http://schemas.android.com/tools}'


class VideoCandidateGuardrails(unittest.TestCase):
    def test_camera_is_optional_and_audio_preview_remains_camera_free(self):
        manifest = ET.parse(MAIN / 'AndroidManifest.xml').getroot()
        cameras = [p for p in manifest.findall('uses-permission') if p.get(ANDROID + 'name') == 'android.permission.CAMERA']
        self.assertEqual(1, len(cameras))
        self.assertNotEqual('remove', cameras[0].get(TOOLS + 'node'))
        features = {p.get(ANDROID + 'name'): p.get(ANDROID + 'required') for p in manifest.findall('uses-feature')}
        self.assertEqual('false', features['android.hardware.camera'])
        self.assertEqual('false', features['android.hardware.camera.front'])
        preview = ET.parse(ROOT / 'secretmessage/product/src/main/AndroidManifest.xml').getroot()
        camera = next(p for p in preview.findall('uses-permission') if p.get(ANDROID + 'name') == 'android.permission.CAMERA')
        self.assertEqual('remove', camera.get(TOOLS + 'node'))

    def test_video_uses_only_verified_session_and_closes_with_chat(self):
        session = (JAVA / 'LanChatSession.kt').read_text()
        self.assertIn('status.value != MlsSessionStatus.CONNECTED_MLS_VERIFIED', session)
        self.assertIn('videoSignals.openVerified(verifiedPeer)', session)
        self.assertGreaterEqual(session.count('videoSignals.close()'), 3)
        self.assertIn('videoSignals.receive(text)', session)
        self.assertIn('session.audioUseGate.newLease()', (JAVA / 'VideoCallHolder.kt').read_text())

    def test_explicit_video_consent_and_foreground_stop(self):
        panel = (JAVA / 'VideoCallPanel.kt').read_text()
        for needle in ('Start video call?', 'Both people must accept.', 'The other person may record',
                       'RequestMultiplePermissions()', 'VideoAction.ACCEPT', 'Lifecycle.Event.ON_PAUSE',
                       'holder?.hangup()', 'Turn camera off', 'Switch to rear camera'):
            self.assertIn(needle, panel)
        media = (JAVA / 'VideoMediaPeer.kt').read_text()
        self.assertIn('DirectVoiceIce.servers(DirectTurnSettings.configuration())', media)
        self.assertIn('VideoSdpPolicy.authenticatedFingerprint', media)
        self.assertIn('camera?.suspendFrames()', media)
        coordinator = (JAVA / 'VideoCallCoordinator.kt').read_text()
        hangup = coordinator.split('@Synchronized fun hangup()', 1)[1].split('@Synchronized fun foregroundLost()', 1)[0]
        self.assertLess(hangup.index('releaseMedia()'), hangup.index('apply(VideoInvitation.hangup'))

if __name__ == '__main__':
    unittest.main()
