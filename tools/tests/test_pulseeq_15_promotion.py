import json
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]


class PulseEq15PromotionTest(unittest.TestCase):
    def test_exact_candidate_pin_and_safe_dispatch(self):
        approved = json.loads((ROOT / 'docs/pulseeq/approved-1.15.json').read_text())
        self.assertTrue(approved['owner_authorized'])
        self.assertEqual(approved['run_id'], 52619258371)
        self.assertEqual(approved['bytes'], 1449946)
        self.assertEqual(approved['apk_sha256'],
                         '8d7f5317949636fcfee5e5d184036161d1b5f0ee41e5c404de34515ea7af9e70')
        publisher = (ROOT / 'tools/publish_pulseeq_1_15.py').read_text()
        self.assertIn("TAG = 'pulseeq-v1.15'", publisher)
        self.assertIn("versionCode='16' versionName='1.15'", publisher)
        self.assertIn('--verify-only', publisher)
        self.assertIn("receipt['File'] == 'equalizer-release.apk'", publisher)
        workflow = (ROOT / '.github/workflows/pulseeq-1-15-publish.yml').read_text()
        self.assertIn("github.ref == 'refs/heads/main'", workflow)
        self.assertIn('default: false', workflow)
        self.assertIn('run-id: 52619258371', workflow)


if __name__ == '__main__':
    unittest.main()
