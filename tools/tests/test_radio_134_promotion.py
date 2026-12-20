import importlib.util
from pathlib import Path
import sys
import unittest

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'tools'))
spec = importlib.util.spec_from_file_location('radio_promotion', ROOT / 'tools/publish_radio_134.py')
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)

class RadioPromotionTest(unittest.TestCase):
    def test_live_pages_verifies_exact_release_bytes(self):
        source = (ROOT / 'tools/verify_live_three_releases.py').read_text()
        self.assertIn("checks.append(('Ramesh-Radio-v1.34.apk', json.loads((ROOT/'docs/ramesh-radio-v1.34-publication-receipt.json').read_text())))", source)

    def test_exact_candidate_and_safe_dispatch(self):
        import json
        pin = module.PIN
        approved = json.loads((ROOT / pin['authorization']).read_text())
        for pin_key, record_key in [('run', 'candidate_run'), ('artifact_id', 'artifact_id'),
                                    ('artifact_sha256', 'artifact_sha256'), ('source', 'source'),
                                    ('apk_sha256', 'apk_sha256')]:
            self.assertEqual(pin[pin_key], approved[record_key])
        self.assertTrue(approved['owner_authorized'])
        self.assertFalse(approved['installed_phone_hash_matched'])
        workflow = (ROOT / '.github/workflows/promote-radio-134.yml').read_text()
        self.assertIn("github.ref == 'refs/heads/main'", workflow)
        self.assertIn('default: false', workflow)
        source = (ROOT / 'tools/publish_approved_tv_candidates.py').read_text()
        self.assertIn("if app == 'radio134':", source)
        self.assertIn("members != [pin['apk_name']]", source)

if __name__ == '__main__':
    unittest.main()
