"""Guardrails for the unpublished Phone to Phone runtime TURN diagnostic.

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
        self.assertIn('@Volatile private var current: DirectTurnConfiguration? = null', turn)
        self.assertIn('if (BuildConfig.DIAGNOSTIC_TURN_AVAILABLE) current else null', turn)
        self.assertIn('if (!BuildConfig.DIAGNOSTIC_TURN_AVAILABLE) return', turn)

    def test_credentials_are_runtime_memory_only_and_redacted(self):
        for name in ('DirectTurnConfig.kt', 'DirectTurnSettings.kt', 'DirectTurnSettingsPanel.kt'):
            source = code_only((SRC / name).read_text())
            for forbidden in ('SharedPreferences', 'DataStore', 'rememberSaveable', 'Log.', 'println(', 'writeText'):
                self.assertNotIn(forbidden, source, name)
        config = (SRC / 'DirectTurnConfig.kt').read_text()
        self.assertIn('credentials=<redacted>', config)
        self.assertIn('PasswordVisualTransformation()', (SRC / 'DirectTurnSettingsPanel.kt').read_text())
        self.assertIn('DirectTurnSettings.disable()', (SRC / 'Freeze.kt').read_text())

    def test_urls_are_bounded_and_restricted_to_metered_open_relay(self):
        config = (SRC / 'DirectTurnConfig.kt').read_text()
        for needle in ('MAX_URLS = 8', 'MAX_INPUT = 8_192', '^(turn|turns):',
                       'isOpenRelayHost(host)', 'host.endsWith(".metered.ca")',
                       'scheme == "turns" && transport == "udp"'):
            self.assertIn(needle, config)
        for forbidden in ('openrelayproject', 'apiKey=', 'secretKey=', 'OkHttp', 'HttpURLConnection', 'URL('):
            self.assertNotIn(forbidden, config)

    def test_both_media_paths_snapshot_the_same_explicit_configuration(self):
        holder = (SRC / 'VoiceCallHolder.kt').read_text()
        video = (SRC / 'VideoMediaPeer.kt').read_text()
        self.assertIn('WebRtcVoiceMediaFactory(app) { DirectVoiceIce.servers(DirectTurnSettings.configuration()) }', holder)
        self.assertIn('iceServers: List<PeerConnection.IceServer> = DirectVoiceIce.servers(DirectTurnSettings.configuration())', video)
        self.assertIn('PeerConnection.RTCConfiguration(iceServers)', video)
        for name in ('VoiceMediaPeer.kt', 'VideoMediaPeer.kt'):
            self.assertIn('turnConfigured = DirectVoiceIce.hasTurn(iceServers)', (SRC / name).read_text())

    def test_diagnostics_expose_only_a_fixed_turn_flag_and_candidate_categories(self):
        model = code_only((SRC / 'DirectMediaDiagnostics.kt').read_text())
        view = code_only((SRC / 'DirectMediaDiagnosticsText.kt').read_text())
        self.assertIn('val turnConfigured: Boolean = false', model)
        self.assertIn('TURN configured for this call: {0}.', view)
        for forbidden in ('password', 'username', 'credential', 'iceServers', 'server.urls'):
            self.assertNotIn(forbidden, model.lower())
            self.assertNotIn(forbidden, view.lower())
        self.assertIn('diagnostics.localCandidates.relay', view)
        self.assertIn('pair.localType.name', view)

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
