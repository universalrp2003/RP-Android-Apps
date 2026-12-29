import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SHA = '1d7452ce651551c1e1fd5c4a4dcc73764a6f317ac58a1d69cb71bd9e719ac3c1'


class TvGuard153PublicationTest(unittest.TestCase):
    def test_catalog_and_receipt_match_exact_public_apk(self):
        receipt = json.loads((ROOT / 'docs/tvguard-v1.5.3-publication.json').read_text())
        self.assertEqual((receipt['apk_sha256'], receipt['bytes'], receipt['rebuilt']), (SHA, 11900631, False))
        for file in ('tools/tests/store-027.json',):
            data = json.loads((ROOT / file).read_text())
            tv = next(a for a in data['apps'] if a['id'] == 'tvguard')
            self.assertEqual((tv['version'], tv['size'], tv['sha256'], tv['url']), ('1.5.3', receipt['bytes'], SHA, receipt['url']))
        self.assertNotIn('tvguard', {a['id'] for a in json.loads((ROOT / 'site/catalog.json').read_text())['apps']})

    def test_website_carries_limitations_and_checked_public_pin(self):
        page = (ROOT / 'site/index.html').read_text()
        guide = (ROOT / 'site/tv-guard-guide.html').read_text()
        current = next(a for a in json.loads((ROOT/'site/catalog-v7.json').read_text())['apps'] if a['id']=='tvguard')
        for index in range(2, 8):
            catalog = json.loads((ROOT/f'site/catalog-v{index}.json').read_text())
            tv = next(a for a in catalog['apps'] if a['id']=='tvguard')
            self.assertEqual((tv['version'],tv['size'],tv['sha256'],tv['url']), (current['version'],current['size'],current['sha256'],current['url']))
        self.assertEqual((current['version'], current['size'], current['sha256']),
                         ('1.5.13', 10605585, '58a2c02d59ed12d5315201337e006fab0e3baf9db048840cf171028c55223cae'))
        self.assertIn(current['sha256'], page)
        self.assertNotIn('including an unpublished candidate', guide)
        readme = (ROOT / 'README.md').read_text()
        self.assertIn('System App Disabler is a separate optional app.', readme)
        # No physical-device test was made; the installed hash was not independently checked.
        self.assertIn('No physical-device test of this release was made before publication.', page)
        self.assertIn('The installed device hash was not independently checked.', page)
        self.assertIn('other tv models were not tested', page.lower())
        self.assertNotIn('No physical TV, remote, manufacturer firmware or Shizuku service was tested', page)
        # The remote's use of Shizuku and the open hub are disclosed where people download.
        self.assertIn('The browser remote uses Shizuku too', page)
        self.assertIn('the browser remote also sends keys, clicks, app launches and the Restart or Power off command through Shizuku', guide)
        self.assertIn('The hub has no password and no encryption.', guide)
        self.assertIn('The security audit can still miss findings', guide)
        self.assertIn('not a verified measure of physical disk capacity', guide)
        workflow = (ROOT / '.github/workflows/pages.yml').read_text()
        self.assertIn(current['sha256'], workflow)
        self.assertIn('Android-TV-Guard-v1.5.13.apk', workflow)
