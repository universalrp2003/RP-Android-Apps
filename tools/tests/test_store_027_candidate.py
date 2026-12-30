"""Static consistency checks for the unpublished Store 0.35 candidate gate.

They do not replace the signed APK, upgrade emulator or owner phone tests.
"""
import json
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]


class Store027CandidateTest(unittest.TestCase):
    def test_candidate_gate_matches_the_bundled_phone_and_new_store_version(self):
        workflow = (ROOT / '.github/workflows/store-027-candidate.yml').read_text()
        build = (ROOT / 'tamilanstore/build.gradle.kts').read_text()
        catalog = json.loads((ROOT / 'tamilanstore/src/main/assets/catalog.json').read_text())
        phone = next(a for a in catalog['apps'] if a['id'] == 'phonetophone')
        self.assertIn('versionCode = 37', build)
        self.assertIn('versionName = "0.35"', build)
        self.assertIn("versionCode='37' versionName='0.35'", workflow)
        for value in (phone['packageName'], phone['version'], str(phone['size']), phone['sha256']):
            self.assertIn(value, workflow)
        self.assertIn('signed-upgrade-027-smoke.py', workflow)
        self.assertIn('tamilan-store-0.35-signed-candidate', workflow)
        self.assertIn('contents: read', workflow)
        self.assertNotIn('gh release', workflow)

    def test_installer_handoff_still_fails_closed_with_diagnostics(self):
        test = (ROOT / 'tamilanstore/src/androidTest/java/com/universalrp/tamilanstore/ArchiveVerificationTest.kt').read_text()
        self.assertIn('device.dumpWindowHierarchy(bytes)', test)
        self.assertIn('fail("Android installer must offer confirmation.', test)
        self.assertNotIn('assumeTrue(button', test)

    def test_upgrade_fixture_keeps_the_public_previous_version_and_checks_candidate(self):
        script = (ROOT / 'tamilanstore/tools/signed-upgrade-027-smoke.py').read_text()
        self.assertIn("('0.34', 36)", script)
        self.assertIn("'bc9e9e4569532164dcb530fea99c554ed7810670b076242d5446b9e422d90d31'  # public Store 0.34 APK", script)
        self.assertIn("('0.35', 37)", script)
        self.assertIn("h.adb('install', '-r', str(candidate))", script)
        self.assertIn('private_file_preserved=True', script)
        self.assertIn('physical_phone_tested=False', script)
        self.assertIn('hashlib.sha256(candidate.read_bytes()).hexdigest() == before_digest', script)


if __name__ == '__main__':
    unittest.main()
