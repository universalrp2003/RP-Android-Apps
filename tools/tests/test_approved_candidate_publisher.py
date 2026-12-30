import json
import importlib.util
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location(
    'approved_tv_candidate_publisher', ROOT / 'tools/publish_approved_tv_candidates.py')
publisher = importlib.util.module_from_spec(spec)
spec.loader.exec_module(publisher)


class ApprovedCandidatePublisherTests(unittest.TestCase):
    def test_only_the_owner_authorized_immutable_candidates_are_selectable(self):
        self.assertEqual(set(publisher.CANDIDATES), {'appdisabler', 'tamilanstore032', 'tamilanstore031', 'tamilanstore030', 'tamilanstore029', 'tamilanstore028', 'keyboard114', 'keyboard119', 'keyboard120', 'keyboard121', 'keyboard122', 'keyboard123', 'keyboard118', 'keyboard117', 'speechengine09', 'speechengine010', 'speechengine011', 'speechengine07', 'liveguard321', 'announcer014', 'announcer015', 'announcer013', 'announcer011', 'announcer010', 'voiceengine010', 'voiceengine011', 'voiceengine09', 'voiceengine08', 'voiceengine07', 'smartgallery011', 'smartgallery012', 'appdisabler056', 'smartgallery010', 'smartgallery09', 'smartgallery08', 'appdisabler060', 'filemanager010', 'filemanager011', 'tvguard', 'tvguard1513', 'filemanager', 'animalvoice', 'smartgallery'})
        workflow = (ROOT / '.github/workflows/publish-approved-tv-candidates.yml').read_text()
        for app in publisher.CANDIDATES:
            self.assertIn(f'          - {app}\n', workflow)
        for app, pin in publisher.CANDIDATES.items():
            with self.subTest(app=app):
                approval = json.loads((ROOT / pin['authorization']).read_text())
                self.assertTrue(approval['owner_authorized'])
                self.assertEqual(approval['candidate_run'], pin['run'])
                self.assertEqual(approval['artifact_id'], pin['artifact_id'])
                self.assertEqual(approval['artifact_sha256'], pin['artifact_sha256'])
                self.assertEqual(approval['source'], pin['source'])
                # The record says what was really done. The disabler candidate had no device test;
                # the TV Guard candidate was installed by the owner on a TV, and says how.
                self.assertIs(approval['physical_device_test'], pin['physical_device_test'])
                if pin['physical_device_test']:
                    self.assertGreater(len(approval['physical_device_test_note']), 80)
                self.assertTrue((ROOT / pin['notes']).is_file())
                self.assertTrue(pin['steps'])

    def test_the_device_test_claim_matches_each_candidate(self):
        self.assertIs(publisher.CANDIDATES['appdisabler']['physical_device_test'], False)
        self.assertIs(publisher.CANDIDATES['tvguard']['physical_device_test'], True)
        approval = json.loads((ROOT / publisher.CANDIDATES['tvguard']['authorization']).read_text())
        # What the owner did not report must be stated next to what they did.
        self.assertIn('Not reported either way', approval['physical_device_test_note'])
        self.assertIn('was not checked on the TV', approval['physical_device_test_note'])
        self.assertEqual(approval['apk_sha256'], publisher.CANDIDATES['tvguard']['apk_sha256'])
        script = (ROOT / 'tools/publish_approved_tv_candidates.py').read_text()
        self.assertIn("is not pin['physical_device_test']", script)


    def test_appdisabler_056_is_published_from_the_candidate_the_owner_installed(self):
        pin = publisher.CANDIDATES['appdisabler056']
        approval = json.loads((ROOT / pin['authorization']).read_text())
        self.assertIs(pin['physical_device_test'], True)
        self.assertEqual((pin['version'], pin['version_code'], pin['run']), ('0.5.6', 12, 51541972961))
        self.assertEqual(approval['apk_sha256'], pin['apk_sha256'])
        self.assertIsNone(pin['apk_bytes'])
        self.assertIsNone(approval['apk_bytes'])
        # The removal the owner asked for, and what nobody measured.
        note = approval['physical_device_test_note']
        self.assertIn('v0.5.6 (this app)', note)
        self.assertIn('was not independently measured on the device', note)
        self.assertIn('Not reported either way', note)
        self.assertTrue(approval['emulator_candidate_test'])
        self.assertEqual(pin['tag'], 'system-app-disabler-v' + pin['version'])
        self.assertEqual(pin['apk_name'], 'System-App-Disabler-v' + pin['version'] + '.apk')
        self.assertEqual(pin['candidate_file'], 'System-App-Disabler-0.5.6-signed-candidate')
        # This lane's receipt omits signerSha256; the publisher asserts it only
        # when present and always verifies the signer on the APK itself.
        script = (ROOT / 'tools/publish_approved_tv_candidates.py').read_text()
        self.assertIn("if 'signerSha256' in receipt and receipt['signerSha256'] != SIGNER:", script)
        self.assertIn('signer_matches != {SIGNER}', script)
        # The 0.5.6 run's steps named the then-public 0.5.1 baseline. The lane has
        # since moved its baseline to public 0.5.6 (see the 0.6.0 pin), so the
        # historical step names no longer appear in the workflow; the publisher
        # checks them against the immutable run record, not the live file.
        self.assertEqual(pin['steps'][1], 'Download and verify the public 0.5.1 baseline')

    def test_appdisabler_060_is_published_without_a_device_test_claim(self):
        pin = publisher.CANDIDATES['appdisabler060']
        approval = json.loads((ROOT / pin['authorization']).read_text())
        # Honest record: no physical-device test of these bytes was made.
        self.assertIs(pin['physical_device_test'], False)
        self.assertEqual((pin['version'], pin['version_code'], pin['run']), ('0.6.0', 13, 52524357467))
        self.assertEqual(approval['apk_sha256'], pin['apk_sha256'])
        self.assertIsNone(pin['apk_bytes'])
        self.assertIsNone(approval['apk_bytes'])
        note = approval['physical_device_test_note']
        self.assertIn('No physical-device test', note)
        self.assertIn('was not independently measured', note)
        self.assertIn('Not reported either way', note)
        self.assertTrue(approval['emulator_candidate_test'])
        self.assertEqual(pin['tag'], 'system-app-disabler-v' + pin['version'])
        self.assertEqual(pin['apk_name'], 'System-App-Disabler-v' + pin['version'] + '.apk')
        self.assertEqual(pin['candidate_file'], 'System-App-Disabler-0.6.0-signed-candidate')
        # The headline fix: the publisher refuses the removed permission.
        self.assertEqual(pin['refused_permissions'], ('android.permission.REQUEST_DELETE_PACKAGES',))
        # The steps are those of the candidate workflow, word for word.
        workflow = (ROOT / pin['workflow']).read_text()
        for step in pin['steps']:
            self.assertIn('- name: ' + step + '\n', workflow)

    def test_tvguard_1513_is_published_without_a_device_test_claim(self):
        pin = publisher.CANDIDATES['tvguard1513']
        approval = json.loads((ROOT / pin['authorization']).read_text())
        # Honest record: no physical-device test of these bytes was made.
        self.assertIs(pin['physical_device_test'], False)
        self.assertEqual((pin['version'], pin['version_code'], pin['run']), ('1.5.13', 20, 52570772933))
        self.assertEqual(approval['apk_sha256'], pin['apk_sha256'])
        self.assertIsNone(pin['apk_bytes'])
        self.assertIsNone(approval['apk_bytes'])
        note = approval['physical_device_test_note']
        self.assertIn('No physical-device test', note)
        self.assertIn('was not independently measured', note)
        self.assertIn('Not reported either way', note)
        self.assertTrue(approval['emulator_candidate_test'])
        self.assertEqual(pin['tag'], 'tvguard-v' + pin['version'])
        self.assertEqual(pin['apk_name'], 'Android-TV-Guard-v' + pin['version'] + '.apk')
        self.assertEqual(pin['candidate_file'], 'Android-TV-Guard-1.5.13-signed-candidate')
        # The steps are those of the candidate workflow, word for word.
        workflow = (ROOT / pin['workflow']).read_text()
        for step in pin['steps']:
            self.assertIn('- name: ' + step + '\n', workflow)

    def test_the_file_manager_is_published_without_the_install_permission(self):
        pin = publisher.CANDIDATES['filemanager']
        approval = json.loads((ROOT / pin['authorization']).read_text())
        self.assertIs(pin['physical_device_test'], False)
        self.assertTrue(approval['emulator_candidate_test'])
        self.assertEqual(approval['apk_sha256'], pin['apk_sha256'])
        self.assertEqual(approval['apk_bytes'], pin['apk_bytes'])
        self.assertEqual(approval['tag'], pin['tag'])
        # Play Protect blocked 0.4, which carried the permission; the publisher refuses it.
        self.assertEqual(pin['refused_permissions'], ('android.permission.REQUEST_INSTALL_PACKAGES',))
        script = (ROOT / 'tools/publish_approved_tv_candidates.py').read_text()
        self.assertIn("for permission in pin.get('refused_permissions', ()):", script)
        # What the owner saw and what nobody saw stand next to each other.
        note = approval['physical_device_test_note']
        self.assertEqual((pin['version'], pin['version_code'], pin['run']), ('0.9', 9, 49702555583))
        self.assertEqual(approval['upgrade_from'], '0.8')
        self.assertEqual((approval['unit_tests'], approval['android_tests']), (112, 26))
        self.assertIn('Not reported', note)
        self.assertIn('television', note)
        # A published version keeps its record and its notes.
        for version in ('0.5', '0.7', '0.8'):
            self.assertTrue((ROOT / f'docs/smart-file-manager-v{version}-publication-authorization.json').is_file())
            self.assertTrue((ROOT / f'releases/smart-file-manager-v{version}.md').is_file())
        # The archive is taken apart by name: the file, its checksum line and two reports.
        self.assertEqual(set(pin['bundle']), {pin['apk_name'], pin['apk_name'] + '.sha256', 'badging.txt', 'signer.txt'})
        # The Store's feed builder finds a release by these two names.
        self.assertEqual(pin['tag'], 'smart-file-manager-v' + pin['version'])
        self.assertEqual(pin['apk_name'], 'Smart-File-Manager-v' + pin['version'] + '.apk')

    def test_animal_sounds_026_is_pinned_to_the_verified_candidate(self):
        pin = publisher.CANDIDATES['animalvoice']
        approval = json.loads((ROOT / pin['authorization']).read_text())
        # 0.26 was not installed on a phone: CI tests and the emulator exercise are the record.
        self.assertIs(pin['physical_device_test'], False)
        self.assertIs(approval['physical_device_test'], False)
        for key in ('apk_sha256', 'apk_bytes', 'tag', 'version', 'version_code'):
            self.assertEqual(approval[key], pin[key], key)
        self.assertEqual((pin['version'], pin['version_code'], pin['run']), ('0.26', 26, 52731729814))
        self.assertEqual(pin['source'], approval['source'])
        self.assertEqual(pin['package'], 'com.universalrp.animalvoice.experimental')
        note = approval['physical_device_test_note']
        self.assertIn('No physical phone was used for 0.26', note)
        self.assertIn('ARM-only', note)
        self.assertIn('not been seen anywhere yet', note)
        notes = (ROOT / pin['notes']).read_text()
        self.assertIn('has not been tested on a physical phone', notes)
        self.assertIn('Not seen anywhere yet', notes)
        self.assertIn(pin['apk_sha256'], notes)
        self.assertEqual(set(pin['bundle']), {pin['apk_name'], pin['apk_name'] + '.sha256', 'badging.txt', 'signer.txt'})
        # The update notice and the Store's feed builder find a release by these two names.
        self.assertEqual(pin['tag'], 'animal-sounds-v' + pin['version'])
        self.assertEqual(pin['apk_name'], 'Animal-Sounds-v' + pin['version'] + '.apk')
        # The steps are those of the candidate workflow, word for word.
        workflow = (ROOT / pin['workflow']).read_text()
        for step in pin['steps']:
            self.assertIn('- name: ' + step + '\n', workflow)

    def test_precreated_release_tag_must_point_directly_to_pinned_source(self):
        tag = 'system-app-disabler-v0.5.5'
        source = publisher.CANDIDATES['appdisabler']['source']
        publisher.validate_remote_tag(tag, source, 0, f'{source}\trefs/tags/{tag}\n', '')
        with self.assertRaisesRegex(ValueError, 'does not point directly at pinned source'):
            publisher.validate_remote_tag(tag, source, 0, f'other\\trefs/tags/{tag}\\n', '')
        with self.assertRaises(RuntimeError):
            publisher.validate_remote_tag(tag, source, 1, '', 'network failure')

    def test_only_an_exact_candidate_draft_can_be_resumed(self):
        pin = publisher.CANDIDATES['appdisabler']
        release = {
            'id': 42, 'tag_name': pin['tag'], 'draft': True, 'prerelease': False,
            'assets': [{'name': pin['apk_name']}, {'name': pin['apk_name'] + '.sha256'}],
        }
        self.assertEqual(publisher.select_existing_draft([release], pin), release)
        self.assertIsNone(publisher.select_existing_draft([], pin))
        wrong_assets = {**release, 'assets': [{'name': 'other.apk'}]}
        with self.assertRaisesRegex(ValueError, 'asset set mismatch'):
            publisher.select_existing_draft([wrong_assets], pin)
        stable_release = {**release, 'draft': False}
        with self.assertRaisesRegex(ValueError, 'non-draft'):
            publisher.select_existing_draft([stable_release], pin)

    def test_pins_match_the_recorded_appdisabler_apk_digest(self):
        # The pin is an OWNER-AUTHORIZED artifact, and `docs/appdisabler-0.5.5-publication-authorization.json`
        # is what records it. `docs/appdisabler-candidate-build-digest.md` is rewritten by every
        # appdisabler-candidate push, so it records the latest candidate, not the approved one - comparing the
        # two made this test fail on main as soon as a newer candidate run was recorded. The authorization
        # file is the evidence that cannot drift; the digest file is checked for the invariant that it did
        # record a real build.
        pin = publisher.CANDIDATES['appdisabler']
        approval = json.loads((ROOT / pin['authorization']).read_text())
        self.assertEqual(approval['candidate_run'], pin['run'])
        self.assertEqual(approval['artifact_id'], pin['artifact_id'])
        self.assertEqual(approval['artifact_sha256'], pin['artifact_sha256'])
        self.assertEqual(approval['apk_sha256'], pin['apk_sha256'])
        self.assertEqual(approval['apk_bytes'], pin['apk_bytes'])
        self.assertEqual(approval['source'], pin['source'])
        digest = (ROOT / 'docs/appdisabler-candidate-build-digest.md').read_text()
        self.assertRegex(digest, r'\| run \| \d+ \|')
        self.assertRegex(digest, r'\| apk_sha256 \| [0-9a-f]{64} \|')

    def test_each_publication_is_single_app_and_targeted_only_at_main(self):
        workflow = (ROOT / '.github/workflows/publish-approved-tv-candidates.yml').read_text()
        self.assertIn('workflow_dispatch:', workflow)
        self.assertIn("if: github.ref == 'refs/heads/main'", workflow)
        self.assertIn('type: choice', workflow)
        self.assertIn('publish_release:', workflow)
        self.assertIn('default: false', workflow)
        self.assertIn('secrets.RP_ANDROID_APPS_RELEASE_TOKEN || github.token', workflow)
        self.assertIn('args+=(--publish)', workflow)
        self.assertIn('cancel-in-progress: false', workflow)
        script = (ROOT / 'tools/publish_approved_tv_candidates.py').read_text()
        self.assertIn("if os.environ.get('GITHUB_REF') != 'refs/heads/main'", script)
        self.assertIn('if not publish_release:', script)
        self.assertNotIn("'--latest=false'", script)
        self.assertIn("'-f', 'make_latest=false'", script)
        self.assertIn("'--verify-tag'", script)

    def test_release_notes_disclose_device_test_limits_in_both_languages(self):
        for app, pin in publisher.CANDIDATES.items():
            notes = (ROOT / pin['notes']).read_text()
            self.assertIn('## தமிழ்', notes)
            self.assertIn('physical', notes.lower())
            self.assertIn('சோதிக்கப்படவில்லை', notes)


if __name__ == '__main__':
    unittest.main()
