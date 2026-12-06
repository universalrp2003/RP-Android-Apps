"""Local control guardrails; two-phone behavior still needs device testing."""
from pathlib import Path
import unittest
import wave

ROOT = Path(__file__).resolve().parents[2]
K = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'
P = ROOT / 'secretmessage/product/src/main/java/com/rpideas/secretmessage/preview'
RAW = ROOT / 'secretmessage/wifi-test/app/src/main/res/raw'

class ChatControlsTest(unittest.TestCase):
    def test_local_preferences_default_on_and_gate_call_and_transfer(self):
        prefs = (K / 'ChatFeatureSettings.kt').read_text()
        self.assertIn('getBoolean("files", true)', prefs)
        self.assertIn('getBoolean("calls", true)', prefs)
        session = (K / 'LanChatSession.kt').read_text()
        self.assertIn('worker?.cancel()', session)
        self.assertIn('VoiceCallHolders.disableCalls(this)', session)
        transfer = (K / 'AttachmentTransferWorker.kt').read_text()
        self.assertIn('!enabled() && frame is AttachmentSignalCodec.Frame.Offer', transfer)
        self.assertIn('AttachmentSignalCodec.ControlKind.DECLINE', transfer)
        coordinator = (K / 'VoiceCallCoordinator.kt').read_text()
        self.assertIn('!callsEnabled()', coordinator)
        self.assertIn('old.id != signal.callId', coordinator)
        self.assertIn('state.connected && time >= nextSpeakerAt', coordinator)
        self.assertIn('mutableSettings.value.chatSoundEnabled', (P / 'chat/ChatViewModel.kt').read_text())

    def test_sound_defaults_respect_existing_android_channel(self):
        self.assertIn('DEFAULT: BuiltInNotificationSound = STEALTH_TAP', (P / 'audio/BuiltInNotificationSound.kt').read_text())
        self.assertIn('.getBoolean(KEY_TAMIL, false)', (K / 'Tr.kt').read_text())
        # 1.1.0 moved the call channel out of Rings.kt into ChatNotification.kt, which owns both
        # the message and the call alert so they cannot drift apart. The guardrails below still
        # apply to the code that actually creates the channel.
        notification = (K / 'ChatNotification.kt').read_text()
        self.assertIn('/raw/secret_message_ring', notification,
                      'a call channel must not ask for a silent sound')
        self.assertNotIn('deleteNotificationChannel', notification)
        # The only deletion is the one-time removal of the pre-1.3.1 sounding message channel, in
        # its own file, because Android cannot make an existing channel silent.
        legacy = (K / 'LegacyChannels.kt').read_text()
        self.assertIn('deleteNotificationChannel', legacy)
        self.assertIn('CHANNEL_MESSAGES_LEGACY', legacy)
        # A call still vibrates; a message must not, because it already makes its own single tone.
        self.assertIn('enableVibration(true)', notification)
        ring = (K / 'Rings.kt').read_text()
        self.assertIn('Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS', ring)
        self.assertNotIn('deleteNotificationChannel', ring)
        self.assertIn('ChatNotification.ensureCallChannel', ring,
                      'the settings link must point at the channel that is actually used')
        self.assertIn('/raw/secret_message_ring', (K / 'VoiceIncomingAlert.kt').read_text())
        for name in ('stealth_double_tap.wav', 'secret_message_ring.wav'):
            with wave.open(str(RAW / name)) as sound:
                self.assertEqual(1, sound.getnchannels())
                self.assertEqual(44100, sound.getframerate())
                self.assertGreater(sound.getnframes(), 4000)
