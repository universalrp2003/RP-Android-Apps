import importlib.util
from pathlib import Path
import sys
import unittest

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'tools'))
spec = importlib.util.spec_from_file_location('radio_promotion_135', ROOT / 'tools/publish_radio_135.py')
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)

class Radio135PromotionTest(unittest.TestCase):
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
        self.assertIs(pin['physical_device_test'], False)
        self.assertIs(approved['physical_device_test'], False)
        workflow = (ROOT / '.github/workflows/promote-radio-135.yml').read_text()
        self.assertIn("github.ref == 'refs/heads/main'", workflow)
        self.assertIn('default: false', workflow)
        source = (ROOT / 'tools/publish_approved_tv_candidates.py').read_text()
        self.assertIn("elif app == 'radio135':", source)
        self.assertIn("if app == 'radio134':", source)
        self.assertIn("members != [pin['apk_name']]", source)
        self.assertIn("checks.append(('Ramesh-Radio-v1.35.apk'", (ROOT / 'tools/verify_live_three_releases.py').read_text())

if __name__ == '__main__':
    unittest.main()
