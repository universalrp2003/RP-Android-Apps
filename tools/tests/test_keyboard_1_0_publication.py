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
        site = (ROOT/'site/index.html').read_text()
        pages = (ROOT/'.github/workflows/pages.yml').read_text()
        for value in (r['url'], r['apk_sha256'], r['published_at']): self.assertIn(value, site)
        self.assertIn('Latest public version: v1.0', site)
        self.assertIn(f'("{r["tag"]}", "Tamilan-Keyboard-v1.0.apk", {r["bytes"]}, "{r["apk_sha256"]}")', pages)
        current = next(a for a in json.loads((ROOT/'site/catalog-v6.json').read_text())['apps'] if a['id'] == 'tamilkeyboard')
        self.assertEqual((current['version'], current['size'], current['sha256'], current['url']), (r['version'], r['bytes'], r['apk_sha256'], r['url']))
        publisher = (ROOT/'.github/workflows/publish-tamilan-keyboard-1-0.yml').read_text()
        self.assertIn('if: ${{ false }}', publisher)
        manifest = (ROOT/'tamilkeyboard/app/src/main/AndroidManifest.xml').read_text()
        self.assertNotIn('android.permission.INTERNET', manifest)
