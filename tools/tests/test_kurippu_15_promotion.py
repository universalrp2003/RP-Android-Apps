import json
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]


class Kurippu15PromotionTest(unittest.TestCase):
    def test_exact_candidate_pin_and_safe_dispatch(self):
        approved = json.loads((ROOT / 'docs/kurippu/approved-1.5.json').read_text())
        self.assertTrue(approved['owner_authorized'])
        self.assertEqual(approved['run_id'], 52591715133)
        self.assertEqual(approved['bytes'], 1206530)
        self.assertEqual(approved['apk_sha256'],
                         '67f5652bca8291ad3b9530c233afedefb87b76b0af6cb2b5524b4a833658300c')
        publisher = (ROOT / 'tools/publish_kurippu_1_5.py').read_text()
        self.assertIn("TAG = 'kurippu-v1.5'", publisher)
        self.assertIn("versionCode='12' versionName='1.5'", publisher)
        self.assertIn('--verify-only', publisher)
        self.assertIn("evidence['from_version'] == '1.4'", publisher)
        workflow = (ROOT / '.github/workflows/kurippu-1-5-publish.yml').read_text()
        self.assertIn("github.ref == 'refs/heads/main'", workflow)
        self.assertIn('default: false', workflow)
        self.assertIn('run-id: 52591715133', workflow)


if __name__ == '__main__':
    unittest.main()
