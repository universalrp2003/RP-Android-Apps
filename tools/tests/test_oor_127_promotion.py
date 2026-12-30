import json
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]


class Oor127PromotionTest(unittest.TestCase):
    def test_exact_candidate_pin_and_safe_dispatch(self):
        approved = json.loads((ROOT / 'docs/oor-1.1.27-approved.json').read_text())
        self.assertTrue(approved['owner_authorized'])
        self.assertEqual(approved['run_id'], 52665227445)
        self.assertEqual(approved['bytes'], 1806523)
        self.assertEqual(approved['apk_sha256'],
                         '24b4baa8084cb617ff921b3842957e29a1c29d2bd64cc135ff62c9b2728578f1')
        self.assertEqual(approved['signer'],
                         '7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d')
        pub = json.loads((ROOT / 'docs/oor-1.1.27-publication.json').read_text())
        self.assertEqual((pub['tag'], pub['bytes'], pub['apk_sha256'], pub['source']),
                         ('oor-arivippu-v1.1.27', approved['bytes'], approved['apk_sha256'], approved['source']))
        self.assertEqual((pub['release_id'], pub['asset_id']), (503343198, 968997957))
        publisher = (ROOT / 'tools/publish_oor_1_1_27.py').read_text()
        self.assertIn("TAG = 'oor-arivippu-v1.1.27'", publisher)
        self.assertIn("versionCode='32' versionName='1.1.27'", publisher)
        self.assertIn('--verify-only', publisher)
        self.assertIn("oorarivippu-stable-candidate-", publisher)
        workflow = (ROOT / '.github/workflows/oorarivippu-1-1-27-publish.yml').read_text()
        self.assertIn("github.ref == 'refs/heads/main'", workflow)
        self.assertIn('default: false', workflow)
        self.assertIn('candidate_run_id', workflow)


if __name__ == '__main__':
    unittest.main()
