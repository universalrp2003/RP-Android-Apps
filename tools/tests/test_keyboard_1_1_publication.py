"""Keyboard 1.1 publication pins and unchanged immutable earlier releases."""
import json
import unittest
from pathlib import Path
ROOT = Path(__file__).resolve().parents[2]
class Keyboard11PublicationTest(unittest.TestCase):
    def test_exact_published_candidate(self):
        r = json.loads((ROOT/'docs/tamilan-keyboard-1.1-publication-receipt.json').read_text())
        self.assertEqual((r['version'], r['version_code'], r['bytes']), ('1.1', 11, 178088))
        self.assertEqual((r['release_id'], r['asset_id']), (462794801, 810530800))
        self.assertFalse(r['rebuilt']); self.assertTrue(r['owner_reports_working'])
        self.assertTrue(r['upgrade_from_1_0_emulator_tested']); self.assertFalse(r['physical_phone_hash_matched'])
        site = (ROOT/'site/index.html').read_text(); pages = (ROOT/'.github/workflows/pages.yml').read_text()
        for value in (r['url'], r['apk_sha256'], r['published_at']): self.assertIn(value, site)
        self.assertIn('Latest public version: v1.1', site)
        card = site.split('id="app-tamilan-keyboard"', 1)[1].split('</article>', 1)[0]
        self.assertIn('Type in Tamil or English', card)
        self.assertIn('கணிப்பானைப் பயன்படுத்தலாம்', card)
        self.assertNotIn('The owner reports', card)
        self.assertNotIn('emulator-tested', card)
        self.assertNotIn('Test versions can be newer', card)
        self.assertIn(f'("{r["tag"]}", "Tamilan-Keyboard-v1.1.apk", {r["bytes"]}, "{r["apk_sha256"]}")', pages)
        app = next(x for x in json.loads((ROOT/'site/catalog-v6.json').read_text())['apps'] if x['id'] == 'tamilkeyboard')
        self.assertEqual((app['version'], app['size'], app['sha256'], app['url']), (r['version'], r['bytes'], r['apk_sha256'], r['url']))
        self.assertIn('if: ${{ false }}', (ROOT/'.github/workflows/publish-tamilan-keyboard-1-1.yml').read_text())
