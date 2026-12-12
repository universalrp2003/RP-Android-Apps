from pathlib import Path
import re
import subprocess
import unittest

ROOT = Path(__file__).resolve().parents[2]

class MaintenanceContractTest(unittest.TestCase):
    def test_every_artifact_upload_has_bounded_retention(self):
        for path in (ROOT / '.github/workflows').glob('*.yml'):
            text = path.read_text()
            for block in re.split(r'(?m)^      - ', text):
                if re.search(r'uses: actions/upload-artifact@', block):
                    match = re.search(r'retention-days:\s*(\d+)', block)
                    self.assertIsNotNone(match, str(path))
                    self.assertGreaterEqual(int(match.group(1)), 1)
                    self.assertLessEqual(int(match.group(1)), 30)

    def test_failure_diagnostics_stay_on_the_run(self):
        workflows = ROOT / '.github/workflows'
        build = (workflows / 'build-apk.yml').read_text()
        self.assertIn('source-check.log', build.split('- name: Surface build errors')[1].split('- name: Upload build log')[0])
        self.assertIn('source-check.log', build.split('- name: Upload build log')[1])
        for name in ('build-apk', 'app-candidates', 'appdisabler-candidate'):
            text = (workflows / (name + '.yml')).read_text()
            self.assertNotRegex(text, r'git add (?:-f )?(?:ci-logs|ci-build-failure|ci-candidate)')
        self.assertFalse(list(ROOT.glob('ci-*-failure.md')))

    def test_no_contact_numbers_in_owner_test_notes(self):
        for path in (ROOT / 'AGENTS.md', ROOT / 'docs/archive/sms-guard-development-2026-11.md'):
            self.assertIsNone(re.search(r'(?<!\w)(?:\+91[ -]?)?[6-9]\d{9}(?!\w)', path.read_text()),
                              f'Redact contact details in {path.name}')

    def test_historical_radio_failure_is_archived_not_destroyed(self):
        self.assertFalse((ROOT / 'ci-candidate-radio-failure.md').exists())
        archive = ROOT / 'docs/archive/ci/ci-candidate-radio-failure.md'
        text = archive.read_text()
        self.assertIn('8f52da565ce2b72fb730cbca05b644f6e58bbb5e', text)
        self.assertIn('Unresolved reference', text)

    def test_required_preflight_and_release_key_is_not_in_checkout(self):
        self.assertTrue((ROOT / 'tools/_tmp_preflight.py').is_file())
        tracked = subprocess.run(
            ['git', 'ls-files', '--error-unmatch', 'ci-keystore/release.p12'],
            cwd=ROOT, capture_output=True, text=True,
        )
        self.assertNotEqual(tracked.returncode, 0, tracked.stdout)
        self.assertIn('ci-keystore/', (ROOT / '.gitignore').read_text())
        self.assertTrue((ROOT / 'tools/prepare_release_signing.py').is_file())

if __name__ == '__main__':
    unittest.main()
