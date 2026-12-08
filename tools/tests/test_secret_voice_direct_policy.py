"""Candidate guardrails: STUN by default, explicit diagnostic TURN only, no preview microphone."""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
WIFI = ROOT / 'secretmessage/wifi-test/app/src/main'
JAVA = WIFI / 'java/com/rpideas/secretmessage/wifitest'
ANDROID = '{http://schemas.android.com/apk/res/android}'
TOOLS = '{http://schemas.android.com/tools}'


class DirectVoicePolicyTests(unittest.TestCase):
    def test_direct_stun_default_and_explicit_diagnostic_turn_only(self):
        policy = (JAVA / 'DirectVoiceIce.kt').read_text()
        self.assertIn('stun:stun.cloudflare.com:3478', policy)
        self.assertIn('stun:stun.l.google.com:19302', policy)
        self.assertIn('fun servers(turn: DirectTurnConfiguration? = null)', policy)
        self.assertIn('.setUsername(turn.username)', policy)
        self.assertIn('.setPassword(turn.password)', policy)
        self.assertFalse((JAVA / 'VoiceIcePolicy.kt').exists())
        turn = (JAVA / 'DirectTurnSettings.kt').read_text()
        self.assertIn('BuildConfig.DIAGNOSTIC_TURN_AVAILABLE', turn)
        self.assertNotIn('getSharedPreferences', turn)
        self.assertNotIn('import android.content.Context', turn)
        self.assertNotIn('DataStore', turn)
        self.assertNotIn('Log.', turn)
        self.assertNotIn('writeText', turn)
        panel = (JAVA / 'VoiceCallPanel.kt').read_text()
        holder = (JAVA / 'VoiceCallHolder.kt').read_text()
        self.assertIn('DirectVoiceIce.servers(DirectTurnSettings.configuration())', holder)
        self.assertIn('Some networks cannot connect', panel)
        self.assertIn('coordinator.hangup(); coordinator.shutdown()', holder)
        self.assertIn('it.setResumed(false); it.setVisible(false)', panel)
        wifi = (ROOT / 'secretmessage/wifi-test/app/build.gradle.kts').read_text()
        phone = (ROOT / 'secretmessage/phone-to-phone/app/build.gradle.kts').read_text()
        self.assertIn('DIAGNOSTIC_TURN_AVAILABLE", "false"', wifi)
        self.assertIn('DIAGNOSTIC_TURN_AVAILABLE", "true"', phone)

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
