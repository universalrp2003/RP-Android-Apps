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
        current = json.loads((ROOT/'docs/tamilan-keyboard-1.11-publication-receipt.json').read_text())
        site = (ROOT/'site/index.html').read_text(); pages = (ROOT/'.github/workflows/pages.yml').read_text()
        for value in (current['url'], current['apk_sha256'], current['published_at']): self.assertIn(value, site)
        self.assertIn('Latest public version: v1.11', site)
        card = site.split('id="app-tamilan-keyboard"', 1)[1].split('</article>', 1)[0]
        self.assertIn('Type in Tamil or English', card)
        self.assertIn('கணிப்பானைப் பயன்படுத்தலாம்', card)
        self.assertIn(f'("{current["tag"]}", "Tamilan-Keyboard-v1.11.apk", {current["bytes"]}, "{current["apk_sha256"]}")', pages)
        app = next(x for x in json.loads((ROOT/'site/catalog-v6.json').read_text())['apps'] if x['id'] == 'tamilkeyboard')
        self.assertEqual((app['version'], app['size'], app['sha256'], app['url']), (current['version'], current['bytes'], current['apk_sha256'], current['url']))
        publisher = ROOT/'.github/workflows/publish-tamilan-keyboard-1-1.yml'
        if publisher.exists():
            self.assertIn('if: ${{ false }}', publisher.read_text())
        for live in (ROOT/'.github/workflows').glob('*.yml'):
            self.assertNotIn('publish-tamilan-keyboard-1-1', live.name)
