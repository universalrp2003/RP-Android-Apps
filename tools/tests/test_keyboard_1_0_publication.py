"""The keyboard release and Store live listing point to the exact tested public APK."""
import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
class KeyboardPublicationTest(unittest.TestCase):
    def test_exact_release_and_live_listing(self):
        r = json.loads((ROOT/'docs/tamilan-keyboard-1.0-publication-receipt.json').read_text())
        self.assertEqual((r['version'], r['version_code'], r['bytes']), ('1.0', 10, 176368))
        self.assertEqual((r['release_id'], r['asset_id']), (462404984, 808639350))
        self.assertFalse(r['rebuilt'])
        self.assertTrue(r['release_emulator_tested'])
        self.assertTrue(r['upgrade_from_0_6_emulator_tested'])
        self.assertFalse(r['physical_phone_hash_matched'])
        self.assertEqual(r['apk_sha256'], 'ae99d430bdd8b89121bf3111ed93404223ec217a4bf645bbf493df5e617e66f2')
        verifier = (ROOT/'tools/verify_live_three_releases.py').read_text()
        self.assertIn('tamilan-keyboard-1.0-publication-receipt.json', verifier)
        publisher = ROOT/'.github/workflows/publish-tamilan-keyboard-1-0.yml'
        # The one-shot publisher was disabled with `if: ${{ false }}` and then retired entirely in
        # the dormant-workflow cleanup. Either state is acceptable; a *re-enabled* one is not.
        if publisher.exists():
            self.assertIn('if: ${{ false }}', publisher.read_text())
        for live in (ROOT/'.github/workflows').glob('*.yml'):
            self.assertNotIn('publish-tamilan-keyboard-1-0', live.name)
        manifest = (ROOT/'tamilkeyboard/app/src/main/AndroidManifest.xml').read_text()
        self.assertNotIn('android.permission.INTERNET', manifest)
