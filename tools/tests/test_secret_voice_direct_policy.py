"""Candidate guardrails: no paid TURN relay, and no microphone in the offline preview."""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
WIFI = ROOT / 'secretmessage/wifi-test/app/src/main'
JAVA = WIFI / 'java/com/rpideas/secretmessage/wifitest'
ANDROID = '{http://schemas.android.com/apk/res/android}'
TOOLS = '{http://schemas.android.com/tools}'


class DirectVoicePolicyTests(unittest.TestCase):
    def test_direct_stun_only_and_no_credential_broker(self):
        policy = (JAVA / 'DirectVoiceIce.kt').read_text()
        self.assertIn('stun:stun.cloudflare.com:3478', policy)
        self.assertIn('stun:stun.l.google.com:19302', policy)
        self.assertNotIn('turn:', policy.lower())
        self.assertNotIn('turns:', policy.lower())
        self.assertFalse((JAVA / 'VoiceIcePolicy.kt').exists())
        panel = (JAVA / 'VoiceCallPanel.kt').read_text()
        holder = (JAVA / 'VoiceCallHolder.kt').read_text()
        self.assertIn('DirectVoiceIce.servers()', holder)
        self.assertIn('Some networks cannot connect', panel)
        self.assertIn('coordinator.hangup(); coordinator.shutdown()', holder)
        self.assertIn('it.setResumed(false); it.setVisible(false)', panel)

    def test_speaker_override_is_call_scoped_and_normal_permission_only(self):
        candidate = ET.parse(WIFI / 'AndroidManifest.xml').getroot()
        permission = [p for p in candidate.findall('uses-permission')
                      if p.get(ANDROID + 'name') == 'android.permission.MODIFY_AUDIO_SETTINGS']
        self.assertEqual(1, len(permission))
        self.assertNotEqual('remove', permission[0].get(TOOLS + 'node'))
        panel = (JAVA / 'VoiceCallPanel.kt').read_text()
        self.assertIn('state.connected) {', panel)
        self.assertIn('holder?.setSpeaker(next)', panel)
        self.assertIn('route.close()', (JAVA / 'VoiceCallHolder.kt').read_text())
        self.assertIn('clearCommunicationDevice()', (JAVA / 'VoiceSpeakerRoute.kt').read_text())

    def test_microphone_is_for_wifi_candidate_not_offline_preview(self):
        candidate = ET.parse(WIFI / 'AndroidManifest.xml').getroot()
        microphone = [p for p in candidate.findall('uses-permission')
                      if p.get(ANDROID + 'name') == 'android.permission.RECORD_AUDIO']
        self.assertEqual(1, len(microphone))
        self.assertNotEqual('remove', microphone[0].get(TOOLS + 'node'))
        preview = ET.parse(ROOT / 'secretmessage/product/src/main/AndroidManifest.xml').getroot()
        microphone = [p for p in preview.findall('uses-permission')
                      if p.get(ANDROID + 'name') == 'android.permission.RECORD_AUDIO']
        self.assertEqual(1, len(microphone))
        self.assertEqual('remove', microphone[0].get(TOOLS + 'node'))


if __name__ == '__main__':
    unittest.main()
