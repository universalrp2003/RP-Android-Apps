"""Source guardrails for the publishing, local-only direct-call diagnostic candidate.

These checks do not prove a media path or physical-network success. They ensure the evidence is
wired for both media types, TURN stays off unless explicitly configured, and diagnostics remain
privacy-bounded.
"""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'
PHONE = ROOT / 'secretmessage/phone-to-phone/app/build.gradle.kts'
WIFI = ROOT / 'secretmessage/wifi-test/app/build.gradle.kts'


class DirectMediaDiagnosticsPolicy(unittest.TestCase):
    def test_both_peers_record_ice_and_sample_fixed_stats_fields(self):
        model = (SRC / 'DirectMediaDiagnostics.kt').read_text()
        self.assertIn('fun fromStats(stats: Iterable<DirectMediaStat>)', model)
        for field in ('dtlsState', 'selectedPair', 'pairsTotal', 'localCandidates',
                      'remoteCandidates', 'framesEncoded', 'framesDecoded'):
            self.assertIn(field, model)
        self.assertNotIn('Log.', model)
        self.assertNotIn('writeText', model)
        self.assertNotIn('SharedPreferences', model)
        for name in ('VoiceMediaPeer.kt', 'VideoMediaPeer.kt'):
            peer = (SRC / name).read_text()
            self.assertIn('override fun onIceConnectionChange', peer)
            self.assertNotIn('override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) = Unit', peer)
            self.assertIn('DirectMediaDiagnostics.fromStats', peer)
            self.assertIn('fun sampleDiagnostics()', peer)
            self.assertIn('statsInFlight.compareAndSet(false, true)', peer)

    def test_coordinators_keep_diagnostics_after_failure_and_sample_during_setup(self):
        for name in ('VoiceCallCoordinator.kt', 'VideoCallCoordinator.kt'):
            coordinator = (SRC / name).read_text()
            self.assertIn('fun sampleDiagnostics() = Unit', coordinator)
            self.assertIn('(state.connecting || state.connected)) media?.sampleDiagnostics()', coordinator)
            self.assertIn('override fun diagnostics(diagnostics: DirectMediaDiagnostics)', coordinator)
            self.assertIn('setup = state.setup.copy(media = diagnostics)', coordinator)
        voice = (SRC / 'VoiceCallCoordinator.kt').read_text()
        self.assertIn('override fun sampleDiagnostics() = peer.sampleDiagnostics()', voice)
        self.assertIn('override fun diagnostics(diagnostics: DirectMediaDiagnostics) = events.diagnostics(diagnostics)', voice)
        video = (SRC / 'VideoCallCoordinator.kt').read_text()
        for code in ('V01', 'V02', 'V03', 'V04', 'V05', 'V06', 'V07'):
            self.assertIn(f'"{code}"', video)

    def test_both_call_detail_screens_use_the_fixed_privacy_safe_view(self):
        view = (SRC / 'DirectMediaDiagnosticsText.kt').read_text()
        self.assertIn('internal fun DirectMediaDiagnosticsText', view)
        self.assertIn('Selected candidate pair:', view)
        self.assertIn('frames encoded/decoded:', view)
        self.assertNotIn('.address', view)
        self.assertNotIn('.sdp', view)
        for name in ('VoiceCallPanel.kt', 'VideoCallPanel.kt'):
            panel = (SRC / name).read_text()
            self.assertIn('DirectMediaDiagnosticsText(summary.media)', panel)
            self.assertIn('Direct call details', panel)

    def test_candidate_has_opt_in_turn_android_ten_and_does_not_change_other_app_minimum(self):
        policy = (SRC / 'DirectVoiceIce.kt').read_text()
        self.assertIn('fun servers(turn: DirectTurnConfiguration? = null)', policy)
        self.assertIn('stun:stun.cloudflare.com:3478', policy)
        self.assertIn('stun:stun.l.google.com:19302', policy)
        turn = (SRC / 'DirectTurnSettings.kt').read_text()
        self.assertIn('BuildConfig.DIAGNOSTIC_TURN_AVAILABLE', turn)
        self.assertIn('fun enableSaved()', turn)
        self.assertNotIn('DataStore', turn)
        self.assertNotIn('Log.', turn)
        store = (SRC / 'DirectTurnCredentialStore.kt').read_text()
        self.assertIn('getSharedPreferences', store)
        self.assertIn('AndroidKeyStore', store)
        self.assertIn('AES/GCM/NoPadding', store)
        diagnostics = (SRC / 'DirectMediaDiagnostics.kt').read_text()
        self.assertIn('val turnConfigured: Boolean = false', diagnostics)
        self.assertNotIn('password', diagnostics.lower())
        view = (SRC / 'DirectMediaDiagnosticsText.kt').read_text()
        self.assertIn('TURN configured for this call', view)
        phone = PHONE.read_text()
        wifi = WIFI.read_text()
        self.assertIn('DIAGNOSTIC_TURN_AVAILABLE", "true"', phone)
        self.assertIn('DIAGNOSTIC_TURN_AVAILABLE", "false"', wifi)
        self.assertIn('minSdk = 29', phone)
        self.assertIn('versionCode = 10', phone)
        self.assertIn('versionName = "1.3.6"', phone)
        self.assertIn('minSdk = 26', wifi)
        self.assertNotIn('minSdk = 29', wifi)


if __name__ == '__main__':
    unittest.main()
