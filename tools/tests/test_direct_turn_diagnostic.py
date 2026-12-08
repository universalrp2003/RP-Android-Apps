"""Guardrails for Phone to Phone's persistent, explicit TURN setting and real diagnostics.

These are source contracts, not proof that a TURN allocation or a physical call works. No real
credential, account, API key or paid service belongs in this repository or in these tests.
"""
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'
PHONE = ROOT / 'secretmessage/phone-to-phone/app/build.gradle.kts'
WIFI = ROOT / 'secretmessage/wifi-test/app/build.gradle.kts'


def code_only(source):
    """Ignore explanatory comments; these gates concern executable source, not prose."""
    return re.sub(r'/\*.*?\*/|//[^\n]*', '', source, flags=re.S)


class DirectTurnDiagnosticPolicy(unittest.TestCase):
    def test_turn_is_off_by_default_and_only_phone_candidate_exposes_setup(self):
        self.assertIn('DIAGNOSTIC_TURN_AVAILABLE", "true"', PHONE.read_text())
        self.assertIn('DIAGNOSTIC_TURN_AVAILABLE", "false"', WIFI.read_text())
        settings = (SRC / 'AppSettings.kt').read_text()
        self.assertIn('if (BuildConfig.DIAGNOSTIC_TURN_AVAILABLE) DirectTurnSettingsPanel()', settings)
        turn = (SRC / 'DirectTurnSettings.kt').read_text()
        self.assertIn('private var enabled = false', turn)
        self.assertIn('if (BuildConfig.DIAGNOSTIC_TURN_AVAILABLE && enabled) current else null', turn)
        self.assertIn('if (!BuildConfig.DIAGNOSTIC_TURN_AVAILABLE) return', turn)
        self.assertIn('DirectTurnSettings.initialize(this)', (SRC / 'DirectTurnApp.kt').read_text())

    def test_switch_and_keystore_encrypted_credential_survive_restart(self):
        store = (SRC / 'DirectTurnCredentialStore.kt').read_text()
        for required in ('getSharedPreferences', 'AndroidKeyStore', 'AES/GCM/NoPadding',
                         'KeyProperties.PURPOSE_ENCRYPT', 'GCMParameterSpec'):
            self.assertIn(required, store)
        self.assertNotIn('setUserAuthRequired', store)
        settings = code_only((SRC / 'DirectTurnSettings.kt').read_text())
        panel = code_only((SRC / 'DirectTurnSettingsPanel.kt').read_text())
        self.assertIn('fun enableSaved()', settings)
        self.assertIn('fun disable()', settings)
        self.assertNotIn('fun clear()', settings)
        self.assertIn('onCheckedChange', panel)
        self.assertIn('Save and turn on', panel)
        self.assertNotIn('rememberSaveable', panel)
        self.assertNotIn('Turn off and clear TURN', panel)
        self.assertNotIn('DirectTurnSettings.disable()', (SRC / 'Freeze.kt').read_text())
        for name in ('DirectTurnConfig.kt', 'DirectTurnSettings.kt', 'DirectTurnSettingsPanel.kt',
                     'DirectTurnCredentialStore.kt'):
            source = code_only((SRC / name).read_text())
            for forbidden in ('Log.', 'println(', 'writeText'):
                self.assertNotIn(forbidden, source, name)

    def test_urls_are_bounded_and_restricted_to_metered_open_relay(self):
        config = (SRC / 'DirectTurnConfig.kt').read_text()
        for needle in ('MAX_URLS = 8', 'MAX_INPUT = 8_192', '^(turn|turns):',
                       'isOpenRelayHost(host)', 'host.endsWith(".metered.ca")',
                       'scheme == "turns" && transport == "udp"'):
            self.assertIn(needle, config)
        for forbidden in ('openrelayproject', 'apiKey=', 'secretKey=', 'OkHttp', 'HttpURLConnection', 'URL('):
            self.assertNotIn(forbidden, config)
        self.assertIn('credentials=<redacted>', config)

    def test_both_media_paths_snapshot_the_same_explicit_configuration(self):
        holder = (SRC / 'VoiceCallHolder.kt').read_text()
        video = (SRC / 'VideoMediaPeer.kt').read_text()
        self.assertIn('WebRtcVoiceMediaFactory(app) { DirectVoiceIce.servers(DirectTurnSettings.configuration()) }', holder)
        self.assertIn('iceServers: List<PeerConnection.IceServer> = DirectVoiceIce.servers(DirectTurnSettings.configuration())', video)
        self.assertIn('PeerConnection.RTCConfiguration(iceServers)', video)
        for name in ('VoiceMediaPeer.kt', 'VideoMediaPeer.kt'):
            self.assertIn('turnConfigured = DirectVoiceIce.hasTurn(iceServers)', (SRC / name).read_text())

    def test_diagnostics_keep_only_sanitized_selected_endpoints_and_counters(self):
        model = code_only((SRC / 'DirectMediaDiagnostics.kt').read_text())
        view = code_only((SRC / 'DirectMediaDiagnosticsText.kt').read_text())
        self.assertIn('val turnConfigured: Boolean = false', model)
        self.assertIn('selectedCandidatePairId', model)
        self.assertIn('TURN configured for this call: {0}.', view)
        self.assertIn('Selected local endpoint: {0}.', view)
        self.assertIn('Selected remote endpoint: {0}.', view)
        for forbidden in ('password', 'username', 'raw candidate', 'iceServers', 'server.urls'):
            self.assertNotIn(forbidden, model.lower())
            self.assertNotIn(forbidden, view.lower())
        self.assertIn('PublicDns.hostFromIceUrl', model)
        self.assertIn('A relay candidate was selected for this call', view)
        self.assertIn('Configured TURN alone does not prove relay use', view)

    def test_no_credential_broker_or_paid_provider_was_added(self):
        for name in ('DirectTurnConfig.kt', 'DirectTurnSettings.kt'):
            source = code_only((SRC / name).read_text()).lower()
            for provider in ('cloudflare', 'twilio', 'xirsys', 'expressturn'):
                self.assertNotIn(provider, source)
            self.assertNotIn('paid', source.replace('unpaid', ''))
        panel = code_only((SRC / 'DirectTurnSettingsPanel.kt').read_text()).lower()
        for endpoint in ('turn:global', 'turn:standard.relay.metered.live', 'turn:cloudflare'):
            self.assertNotIn(endpoint, panel)
        self.assertIn('do not paste an api key or account secret key.', panel)
        self.assertIn('20 gb monthly quota', panel)
        self.assertIn('no uptime guarantee', panel)


if __name__ == '__main__':
    unittest.main()
