"""Source-level regression guards; these do not replace Android lifecycle/device tests."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
APP = ROOT / 'secretmessage/wifi-test/app/src/main'
JAVA = APP / 'java/com/rpideas/secretmessage/wifitest'

class BackgroundVoicePolicy(unittest.TestCase):
    def test_microphone_service_is_private_and_declared(self):
        manifest = (APP / 'AndroidManifest.xml').read_text()
        self.assertIn('android.permission.FOREGROUND_SERVICE_MICROPHONE', manifest)
        service = manifest.split('android:name="com.rpideas.secretmessage.wifitest.VoiceCallBackgroundService"', 1)[1].split('/>', 1)[0]
        self.assertIn('android:exported="false"', service)
        self.assertIn('android:foregroundServiceType="microphone"', service)

    def test_call_starts_from_resumed_verified_explicit_request(self):
        panel = (JAVA / 'VoiceCallPanel.kt').read_text()
        holder = (JAVA / 'VoiceCallHolder.kt').read_text()
        service = (JAVA / 'VoiceCallBackgroundService.kt').read_text()
        self.assertIn('request.owner !== current', panel)
        self.assertIn('Lifecycle.State.RESUMED', panel)
        self.assertIn('!isResumed() || !isCurrent() || !microphoneAllowed()', holder)
        self.assertLess(service.index('ServiceCompat.startForeground'), service.index('current.execute(request.action)'))
        self.assertIn('session.voiceSignals.handle() == handle', holder)
        self.assertIn('pending?.holder === owner', service)

    def test_teardown_waits_for_audio_and_end_token_is_scoped(self):
        service = (JAVA / 'VoiceCallBackgroundService.kt').read_text()
        holder = (JAVA / 'VoiceCallHolder.kt').read_text()
        self.assertIn('token == activeToken', service)
        self.assertIn('PendingIntent.FLAG_IMMUTABLE', service)
        self.assertIn('!active.hasAudioLease()', service)
        self.assertIn('main.postDelayed(drain', service)
        self.assertIn('!notificationsAvailable(this) || !active.microphoneAllowed()', service)
        self.assertIn('active?.serviceStopped()', service)
        self.assertIn('if (!value && !foregroundService.get())', holder)
        self.assertIn('coordinator.hangup(); coordinator.shutdown()', holder)

if __name__ == '__main__':
    unittest.main()
