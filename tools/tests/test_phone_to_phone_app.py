"""Contracts for the separately branded, side-by-side Phone to Phone candidate."""
from pathlib import Path
import re
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
WIFI = ROOT / 'secretmessage/wifi-test'
PHONE = ROOT / 'secretmessage/phone-to-phone'
ANDROID = '{http://schemas.android.com/apk/res/android}'
TOOLS = '{http://schemas.android.com/tools}'


class PhoneToPhoneBuildContract(unittest.TestCase):
    def test_original_secret_message_identity_stays_fixed(self):
        gradle = (WIFI / 'app/build.gradle.kts').read_text()
        self.assertIn('applicationId = "com.rpideas.secretmessage"', gradle)
        self.assertIn('buildConfigField("String", "APP_BRAND", "\\"Secret Message\\"")', gradle)
        self.assertIn('buildConfigField("boolean", "CALCULATOR_MODE_AVAILABLE", "true")', gradle)
        self.assertIn('buildConfigField("String", "INVITE_SCHEME", "\\"secretmessage\\"")', gradle)
        self.assertIn('buildConfigField("boolean", "VIDEO_CALL_AVAILABLE", "true")', gradle)

    def test_new_app_has_separate_id_brand_icon_and_invite_scheme(self):
        gradle = (PHONE / 'app/build.gradle.kts').read_text()
        manifest = ET.parse(PHONE / 'app/src/main/AndroidManifest.xml').getroot()
        app = manifest.find('application')
        self.assertIn('applicationId = "com.rpideas.phonetophone"', gradle)
        # 1.1.0: the owner asked for video calls in this app, so the flag flipped on and the
        # camera permission now ships with it. 1.0.0 stays published and immutable.
        # The exact version moves with each release; what must not move is being at or below the
        # published 1.0.0 (whose code was 1).
        code = re.search(r'versionCode = (\d+)', gradle)
        self.assertIsNotNone(code)
        self.assertGreater(int(code.group(1)), 1, 'a new build must outrank the published 1.0.0')
        self.assertIn('versionName = "', gradle)
        self.assertIn('CALCULATOR_MODE_AVAILABLE", "false"', gradle)
        self.assertIn('VIDEO_CALL_AVAILABLE", "true"', gradle)
        self.assertIn('APP_BRAND", "\\"Phone to Phone\\""', gradle)
        self.assertEqual('Phone to Phone', app.get(ANDROID + 'label'))
        self.assertEqual('@mipmap/ic_phone_to_phone', app.get(ANDROID + 'icon'))
        aliases = {a.get(ANDROID + 'name'): a for a in app.findall('activity-alias')}
        self.assertNotIn('com.rpideas.secretmessage.wifitest.CalculatorLauncher', aliases)
        self.assertEqual('Phone to Phone', aliases['com.rpideas.phonetophone.PhoneToPhoneLauncher'].get(ANDROID + 'label'))
        schemes = {d.get(ANDROID + 'scheme') for d in manifest.findall('.//data')}
        self.assertTrue({'phonetophone', 'secretmessage'} <= schemes)
        # 1.1.0 needs the camera for video, so the 1.0.0 "always strip it" rule is gone. The
        # permission must be a real request, not a removal that Android applies at merge time.
        camera_permission = next(p for p in manifest.findall('uses-permission')
                                 if p.get(ANDROID + 'name') == 'android.permission.CAMERA')
        self.assertIsNone(camera_permission.get(TOOLS + 'node'))
        self.assertIn('srcFile("src/main/AndroidManifest.xml")', gradle)
        self.assertIn('../wifi-test/app/src/main', gradle)
        properties = (PHONE / 'gradle.properties').read_text()
        self.assertIn('android.useAndroidX=true', properties)

    def test_features_are_shared_and_calculator_ui_is_disabled_only_by_build_flag(self):
        source = (WIFI / 'app/src/main/java/com/rpideas/secretmessage/wifitest').resolve()
        for name in ('LanChatSession.kt', 'VideoCallPanel.kt', 'VoiceCallPanel.kt', 'AttachmentPanel.kt'):
            self.assertTrue((source / name).is_file(), name)
        activity = (source / 'WifiTestActivity.kt').read_text()
        settings = (source / 'AppSettings.kt').read_text()
        self.assertIn('BuildConfig.CALCULATOR_MODE_AVAILABLE && CalculatorMode.enabled(this)', activity)
        self.assertIn('if (BuildConfig.CALCULATOR_MODE_AVAILABLE) CalculatorSettings', settings)
        self.assertIn('if (!BuildConfig.CALCULATOR_MODE_AVAILABLE) return', (source / 'CalculatorMode.kt').read_text())
        self.assertIn('BuildConfig.INVITE_SCHEME', (source / 'InviteLink.kt').read_text())
        self.assertIn('InviteLink.acceptsScheme(data.scheme)', activity)
        self.assertIn('if (BuildConfig.VIDEO_CALL_AVAILABLE) VideoCallPanel(session)',
                      (source / 'WifiTestApp.kt').read_text())
        self.assertIn('BuildConfig.VIDEO_CALL_AVAILABLE && videoSignals.receive(text)',
                      (source / 'LanChatSession.kt').read_text())
        workflow = (ROOT / '.github/workflows/secret-message-wifi-test.yml').read_text()
        # Once: in the push trigger. The pull-request trigger, which listed it a second time, was
        # removed on 14 December 2026 because it ran the commit the push had already run.
        self.assertEqual(workflow.count('- "secretmessage/phone-to-phone/**"'), 1)
        self.assertNotIn('pull_request:', workflow)
        self.assertIn('Prepare the shared RP Ideas release signer', workflow)
        self.assertIn('Require the signed Phone to Phone release candidate', workflow)

    def test_webrtc_jni_is_resolved_from_gradle_not_expected_in_shared_source_tree(self):
        build = (PHONE / 'build-phone-to-phone.sh').read_text()
        self.assertIn('library=libsecretmessage_mls_spike.so', build)
        self.assertNotIn('jniLibs/$abi/libjingle_peerconnection_so.so', build)
        self.assertIn('libjingle_peerconnection_so.so', build)
        self.assertIn('expected - set(z.namelist())', build)

    def test_about_keeps_calculator_mode_separate_and_links_all_apps_and_sources(self):
        """Phone to Phone must not describe a Calculator feature it does not ship.

        The build already declares CALCULATOR_MODE_AVAILABLE (as "false" for Phone to Phone), so the
        brand comparison that used to guard a disclaimer line is gone. The disclaimer named a feature
        from another app in a screen the owner would read on his own phone, which is what he
        reported as an unrelated text bug in the About section.
        """
        settings = (WIFI / 'app/src/main/java/com/rpideas/secretmessage/wifitest/AppSettings.kt').read_text()
        self.assertNotIn(
            'Calculator mode belongs to Secret Message only; Phone to Phone stays plainly branded.', settings,
            'Phone to Phone About must not talk about Calculator mode at all')
        # The note that does remain is gated on the build actually offering the feature.
        calculator_note = settings.split('Optional Calculator mode is available in Secret Message Settings.')[0]
        self.assertIn('if (BuildConfig.CALCULATOR_MODE_AVAILABLE)', calculator_note.rsplit('\n', 2)[0] + "\n" + calculator_note.rsplit('\n', 1)[-1],
                      'the Calculator note must be behind the CALCULATOR_MODE_AVAILABLE check')
        self.assertIn('BuildConfig.APP_BRAND == "Phone to Phone"', settings)
        self.assertIn('BuildConfig.CALCULATOR_MODE_AVAILABLE', settings)
        self.assertIn('All RP Ideas apps, guides and source code', settings)
        self.assertIn('Phone to Phone website and guide', settings)
        self.assertIn('if (BuildConfig.APP_BRAND == "Secret Message")', settings)
        app_links = re.findall(r'RP-Android-Apps/#(app-[a-z0-9-]+)', settings)
        self.assertEqual(17, len(app_links))
        self.assertEqual(17, len(set(app_links)))
        index = (ROOT / 'site/index.html').read_text()
        for app_id in app_links:
            self.assertIn(f'id="{app_id}"', index)

    def test_phone_drops_legacy_storage_and_keeps_other_expected_permissions(self):
        old = ET.parse(WIFI / 'app/src/main/AndroidManifest.xml').getroot()
        new = ET.parse(PHONE / 'app/src/main/AndroidManifest.xml').getroot()
        names = lambda root: {p.get(ANDROID + 'name') for p in root.findall('uses-permission')
                              if p.get(TOOLS + 'node') != 'remove'}
        # Phone to Phone requires Android 10+, so it removes the shared Android 8–9 legacy
        # permissions. Camera and full-screen intent are its only deliberate additions.
        legacy = {'android.permission.READ_EXTERNAL_STORAGE', 'android.permission.WRITE_EXTERNAL_STORAGE'}
        self.assertEqual(
            (names(old) - legacy) | {'android.permission.CAMERA', 'android.permission.USE_FULL_SCREEN_INTENT'},
            names(new))
        self.assertTrue(legacy <= {p.get(ANDROID + 'name') for p in new.findall('uses-permission')
                                   if p.get(TOOLS + 'node') == 'remove'})
        self.assertIn('minSdk = 29', (PHONE / 'app/build.gradle.kts').read_text())
        features = lambda root: {(p.get(ANDROID + 'name'), p.get(ANDROID + 'required'))
                                 for p in root.findall('uses-feature') if p.get(TOOLS + 'node') != 'remove'}
        # The camera features are declared optional in both apps now; Phone to Phone adds
        # camera.any so a phone with any camera can install and still make video calls.
        self.assertEqual(
            features(old) | {('android.hardware.camera.any', 'false')},
            features(new))

if __name__ == '__main__':
    unittest.main()
