"""Integration wiring; actual sanitizer and transport behavior have JVM regression tests.

Historical note: earlier revisions of this file pinned the cloud-HD-voice consent flow
(separate consent, bing.com transport, Microsoft disclosure). That feature was removed in
1.1.19: the cloud engine, consent storage and disclosure UI are gone, and the contract now
asserts speech can only ever be produced on-device.
"""
from pathlib import Path
import unittest
ROOT = Path(__file__).resolve().parents[2]
BASE = ROOT / 'smsguard/src/main/java/com/universalrp/smsguard'

class SmsSpeechPrivacyContracts(unittest.TestCase):
    def test_cloud_speech_is_removed_end_to_end(self):
        store = (BASE / 'data/GuardSettingsStore.kt').read_text()
        self.assertNotIn('cloudSpeechConsent', store)
        self.assertNotIn('cloud_speech', store)
        activity = (BASE / 'MainActivity.kt').read_text()
        self.assertNotIn('CloudSpeechDisclosure', activity)
        self.assertNotIn('showCloudSpeechDisclosure', activity)
        controls = (BASE / 'ui/ControlsTab.kt').read_text()
        self.assertNotIn('cloudSpeechConsent', controls)
        self.assertNotIn('setCloudSpeechConsent', controls)
        vm = (BASE / 'ui/MainViewModel.kt').read_text()
        self.assertNotIn('setCloudSpeechConsent', vm)
        announcer = (BASE / 'service/SmsVoiceAnnouncer.kt').read_text()
        self.assertNotIn('cloudSpeechConsent', announcer)
        self.assertNotIn('NeuralCloudVoiceEngine', announcer)
        self.assertFalse((BASE / 'service/NeuralCloudVoiceEngine.kt').exists())

    def test_documentation_covers_current_network_boundaries(self):
        policy = (ROOT / 'PRIVACY.md').read_text().split('### SMS Guard', 1)[1].split('## Encrypted transport', 1)[0]
        for name in ('cloudflare-dns.com', 'dns.google', 'huggingface.co', 'github.com', 'automatically', 'Valluvar', 'Amy'):
            self.assertIn(name, policy)
        self.assertNotIn('speech.platform.bing.com', policy)
        self.assertNotIn('separately consented cloud speech', (ROOT / 'site/index.html').read_text())

    def test_manual_and_transport_final_boundaries_fail_closed(self):
        vm = (BASE / 'ui/MainViewModel.kt').read_text()
        self.assertIn('SpeechPrivacy.prepare(msg.body)?.take(180)', vm)
        repo = (BASE / 'data/SmsRepository.kt').read_text()
        self.assertIn('val otp = OtpDetector.analyze(row.body)', repo)
        self.assertNotIn('if (isSent) OtpResult(false, null)', repo)
        planner = (BASE / 'engine/SmsAnnouncementPlanner.kt').read_text()
        self.assertIn('val safeBody = SpeechPrivacy.prepare(body) ?: return null', planner)
        announcer = (BASE / 'service/SmsVoiceAnnouncer.kt').read_text()
        self.assertIn('SpeechPrivacy.prepare(text) ?: return', announcer)
        # The voice picker admits only installed, non-network voices: no cloud consent gate.
        self.assertIn('!v.isNetworkConnectionRequired', announcer)
        self.assertIn('if (chosen == null)', announcer)
        self.assertNotIn('networkAllowed', announcer)
        self.assertNotIn('speech.platform.bing.com', announcer)

    def test_permissions_are_requested_at_point_of_use(self):
        activity = (BASE / 'MainActivity.kt').read_text()
        setup = activity.split('fun requestCompanionSmsPermissions()', 1)[1].split('fun openAppInfoForRestrictedSettings()', 1)[0]
        for name in ('SEND_SMS', 'READ_CONTACTS', 'READ_PHONE_STATE'):
            self.assertNotIn('Manifest.permission.' + name, setup)
        self.assertIn('SmsReadDisclosure', setup)
        # The optional Contacts / SIM-label buttons were removed with the cloud voice settings.
        self.assertNotIn('onRequestContacts =', activity)
        self.assertNotIn('onRequestSimInfo =', activity)
        vm = (BASE / 'ui/MainViewModel.kt').read_text()
        self.assertIn('if (!SmsRepository.hasSendSmsPermission(ctx))', vm)
        self.assertIn('onDone(false) // Keep the draft.', vm)
        self.assertIn('Draft kept. Tap Send again', activity)

    def test_public_warning_and_audit_access_are_honest(self):
        note = (ROOT / 'docs/sms-guard-play-protect.md').read_text()
        for text in ('App blocked to protect your device', 'READ_SMS', 'RECEIVE_SMS', 'not a universal secret detector', 'not** an independent audit', 'Keep Play Protect enabled'):
            self.assertIn(text, note)
        self.assertNotIn('are **never** uploaded', (ROOT / 'PRIVACY.md').read_text().split('### SMS Guard', 1)[1].split('## Release checks', 1)[0])
        ui = (BASE / 'ui/SmsPrivacyDialogs.kt').read_text()
        self.assertIn('Play Protect', ui)
        # No cloud-speech disclosure text survives in the dialogs.
        for text in ('speech.platform.bing.com', 'sender names, ordinary message text and transaction amounts', 'on-device voice only', 'மறுத்தால்'):
            self.assertNotIn(text, ui)

    def test_published_sms_card_discloses_local_speech_and_scoped_scan(self):
        site = (ROOT / 'site/index.html').read_text()
        card = site.split('<h2 id="app-sms-guard"', 1)[1].split('</article>', 1)[0]
        for text in ('Default-SMS setup restored', 'one-time explicit SMS-only warning', 'Cancelling leaves your default unchanged', 'Keep Play Protect enabled', 'installed file hash was not independently measured', 'SMS Guard selects voices reported as offline', 'the separate engine controls its own privacy behavior', 'not an independent audit', 'Incoming MMS is incomplete', 'Do not uninstall/reset'):
            self.assertIn(text, card)
        for text in ('Cloud HD voice is OFF until separate consent', 'sends the spoken text to Microsoft', 'Cloud voice opt-in', 'Play Protect installation block unresolved', 'new default-SMS setup is unavailable', 'nothing is uploaded anywhere', '100% OTP silence', 'Spoof-proof', 'OTP &amp; வங்கி எண்கள் ஒருபோதும் சொல்லப்படாது'):
            self.assertNotIn(text, card)

    def test_default_sms_acknowledgment_does_not_imply_role_or_cloud_consent(self):
        store = (BASE / 'data/GuardSettingsStore.kt').read_text()
        self.assertIn('smsOnlyDefaultAcknowledged: Boolean = false', store)
        setter = store.split('fun acknowledgeSmsOnlyDefault(', 1)[1].split('@Synchronized', 1)[0]
        self.assertIn('putBoolean("sms_only_default_ack_v1", true)', setter)
        self.assertNotIn('cloud_speech', setter)
        activity = (BASE / 'MainActivity.kt').read_text()
        self.assertIn('onDismiss = { showSmsOnlyDefaultDisclosure = false }', activity)
        messages = (BASE / 'ui/MessagesTab.kt').read_text()
        self.assertNotIn('SmsSecurityNotice(', messages)
        self.assertNotIn('Play Protect status: unresolved', (BASE / 'ui/SmsPrivacyDialogs.kt').read_text())
        self.assertIn('if (prefs.unsupportedMmsCount > 0)', messages)
        vm = (BASE / 'ui/MainViewModel.kt').read_text()
        internet = vm.split('fun setInternetEnabled(', 1)[1].split('\n    fun ', 1)[0]
        self.assertIn('if (!enabled) SmsVoiceAnnouncer.stop', internet)
        self.assertIn('GuardSettingsStore.updateInternetEnabled(ctx, enabled)', internet)

    def test_unsupported_mms_is_visible_without_claiming_download_or_logging_content(self):
        receiver = (BASE / 'service/SmsReceivers.kt').read_text().split('class MmsDeliverReceiver', 1)[1].split('class DefaultSmsChangedReceiver', 1)[0]
        for text in ('WAP_PUSH_DELIVER_ACTION', 'application/vnd.wap.mms-message', 'isDefaultSmsApp', 'UnsupportedMmsNotice.record', 'pending.finish()'):
            self.assertIn(text, receiver)
        self.assertNotIn('getByteArrayExtra', receiver)
        notice = (BASE / 'service/UnsupportedMmsNotice.kt').read_text()
        self.assertIn('recordUnsupportedMms', notice)
        self.assertIn('POST_NOTIFICATIONS', notice)
        self.assertNotIn('downloadMultimediaMessage', notice)
        self.assertNotIn('SmsVoiceAnnouncer', notice)

if __name__ == '__main__':
    unittest.main()
