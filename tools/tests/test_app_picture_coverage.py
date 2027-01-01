"""Check catalog-to-website and website-hosted Store screenshot coverage.

An icon is not a screenshot. Store itself is on the website but not in its own catalog.
Since Store 0.33 the Store keeps only the screenshot index in its APK assets; the WebP pictures
themselves live under site/screenshots/ and are fetched lazily by the app.
"""
import json
import unittest
from html.parser import HTMLParser
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SITE = ROOT / 'site'
ASSETS = ROOT / 'tamilanstore/src/main/assets/screenshots'

APP_CARDS = {
    'smsguard': 'sms-guard', 'liveguard': 'live-guard', 'radio': 'ramesh-radio',
    'pulseeq': 'pulseeq', 'vocalremover': 'rp-vocal-remover-studio',
    'oorarivippu': 'oor-arivippu', 'secretmessage': 'secret-message',
    'voicenotes': 'voice-notes',
    'vasanthi': 'vasanthi-ai', 'launcher': 'elderly-launcher',
    'dailyvault': 'daily-vault', 'tvguard': 'tv-guard', 'appdisabler': 'system-app-disabler',
    'dailycollection': 'daily-collection', 'weeklymoney': 'weekly-money', 'animalvoice': 'animal-sounds', 'kurippu': 'kurippu',
    'tamilkeyboard': 'tamilan-keyboard', 'phonetophone': 'phone-to-phone',
    'filemanager': 'smart-file-manager', 'speechengine': 'speechengine', 'voiceengine': 'voiceengine', 'announcer': 'announcer', 'smartgallery': 'smart-gallery',
    'rpastrology': 'rpastrology',
    'sitekanakku': 'site-ledger',
}
# Daily Collection has its own launcher icon, not owner screenshots.
PENDING = {'dailycollection'}

class Cards(HTMLParser):
    def __init__(self):
        super().__init__()
        self.card = None
        self.cards = {}
    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == 'article':
            self.card = {'id': None, 'images': []}
        elif self.card is not None:
            if tag == 'h2' and attrs.get('id', '').startswith('app-'):
                self.card['id'] = attrs['id'][4:]
            if tag == 'img':
                self.card['images'].append(attrs.get('src', ''))
    def handle_endtag(self, tag):
        if tag == 'article' and self.card is not None:
            if self.card['id']:
                self.cards[self.card['id']] = self.card['images']
            self.card = None

class PictureCoverage(unittest.TestCase):
    def test_site_and_store_catalog_app_coverage(self):
        catalog = json.loads((SITE / 'catalog-v13.json').read_text())
        bundled = json.loads((ROOT / 'tamilanstore/src/main/assets/catalog.json').read_text())
        ids = {a['id'] for a in catalog['apps']}
        self.assertEqual(ids, {a['id'] for a in bundled['apps']})
        self.assertEqual(ids, set(APP_CARDS))
        cards = Cards()
        cards.feed((SITE / 'index.html').read_text())
        self.assertEqual(set(cards.cards), set(APP_CARDS.values()) | {'tamilan-store'})
        index = json.loads((ASSETS / 'index.json').read_text())
        self.assertEqual(len(index['announcer']), 8)
        self.assertEqual(len(index['smartgallery']), 13)
        # The APK ships the index only: no picture binaries under assets/screenshots any more.
        self.assertEqual({'index.json'}, {f.name for f in ASSETS.iterdir()})
        self.assertEqual(ids - set(index), PENDING)
        self.assertEqual(set(index) - ids, set())
        for app, slug in APP_CARDS.items():
            shots = [s for s in cards.cards[slug] if s.lower().endswith(('.png', '.jpg', '.jpeg', '.webp'))]
            if app in PENDING:
                self.assertFalse(shots, f'{app}: update pending status when real pictures are added')
                continue
            self.assertTrue(shots, app)
            for image in shots:
                self.assertTrue((SITE / image).is_file(), image)
            self.assertTrue(index[app], app)
            for image in index[app]:
                self.assertEqual(Path(image).name, image)
                self.assertTrue(image.endswith('.webp'), image)
                hosted = SITE / 'screenshots' / image
                self.assertTrue(hosted.is_file(), image)
                self.assertGreater(hosted.stat().st_size, 0, image)
        self.assertTrue(any(s.endswith(('.png', '.jpg', '.jpeg', '.webp')) and (SITE / s).is_file()
                            for s in cards.cards['tamilan-store']))

    def test_weekly_money_uses_only_redacted_owner_photos(self):
        index = json.loads((ASSETS / 'index.json').read_text())
        names = ('home', 'new-loan', 'settings')
        self.assertEqual(index['weeklymoney'], [f'weeklymoney-owner-{n}.webp' for n in names])
        for n in names:
            self.assertTrue((SITE / 'screenshots' / f'weeklymoney-owner-{n}.webp').is_file(), n)

    def test_tv_images_are_public_owner_photos(self):
        index = json.loads((ASSETS / 'index.json').read_text())
        for number in ('5', '1', '9'):
            self.assertIn(f'tvguard-1.5-{number}.webp', index['tvguard'])
            self.assertTrue((SITE / 'screenshots' / f'tvguard-1.5-{number}.webp').is_file(), number)

if __name__ == '__main__':
    unittest.main()
