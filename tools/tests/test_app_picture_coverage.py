"""Check catalog-to-website and bundled Store screenshot coverage.

An icon is not a screenshot. Store itself is on the website but not in its own catalog.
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
}
# Daily Collection has its own launcher icon, not owner screenshots.
PENDING = {'dailycollection', 'rpastrology'}  # RP Astrology: owner screenshots pending (icon.svg placeholder)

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
        for name in index['smartgallery']:
            image = name.removeprefix('smartgallery-')
            self.assertEqual((ASSETS/name).read_bytes(), (SITE/'images/smart-gallery'/image).read_bytes())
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
                self.assertTrue((ASSETS / image).is_file(), image)
                self.assertGreater((ASSETS / image).stat().st_size, 0, image)
        self.assertTrue(any(s.endswith(('.png', '.jpg', '.jpeg', '.webp')) and (SITE / s).is_file()
                            for s in cards.cards['tamilan-store']))

    def test_weekly_money_uses_only_redacted_owner_photos(self):
        index = json.loads((ASSETS / 'index.json').read_text())
        names = ('home', 'new-loan', 'settings')
        self.assertEqual(index['weeklymoney'], [f'weeklymoney-owner-{n}.jpg' for n in names])
        for n in names:
            self.assertEqual((ASSETS / f'weeklymoney-owner-{n}.jpg').read_bytes(),
                             (SITE / f'images/weekly-money/owner-{n}.jpg').read_bytes())

    def test_tv_images_are_public_owner_photos(self):
        index = json.loads((ASSETS / 'index.json').read_text())
        for number in ('5', '1', '9'):
            name = f'tvguard-1.5-{number}.png'
            self.assertIn(name, index['tvguard'])
            self.assertEqual((ASSETS / name).read_bytes(), (SITE / f'images/tv-guard/{number}.png').read_bytes())

if __name__ == '__main__':
    unittest.main()
