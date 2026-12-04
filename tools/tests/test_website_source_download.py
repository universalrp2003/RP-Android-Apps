"""The source archive must be easy to find and clearly distinct from APK downloads."""
from html.parser import HTMLParser
from pathlib import Path
import re
import unittest


class HeaderLinks(HTMLParser):
    def __init__(self):
        super().__init__()
        self.in_header = False
        self.current = None
        self.links = []

    def handle_starttag(self, tag, attrs):
        if tag == 'header':
            self.in_header = True
        elif self.in_header and tag == 'a':
            self.current = [dict(attrs).get('href'), '']

    def handle_data(self, data):
        if self.current is not None:
            self.current[1] += data

    def handle_endtag(self, tag):
        if tag == 'a' and self.current is not None:
            self.links.append(self.current)
            self.current = None
        elif tag == 'header':
            self.in_header = False


class SourceDownloadTest(unittest.TestCase):
    def test_visible_header_source_archive_and_repository(self):
        html = (Path(__file__).resolve().parents[2] / 'site/index.html').read_text(encoding='utf-8')
        parser = HeaderLinks()
        parser.feed(html)
        links = dict(parser.links)
        self.assertIn('Source Code', links['https://github.com/universalrp2003/RP-Android-Apps'])
        self.assertIn('Download Source Code ZIP', links['https://github.com/universalrp2003/RP-Android-Apps/archive/refs/heads/main.zip'])
        self.assertIn('not an installable APK', html)
        self.assertIn('may differ from a released version', html)

    def test_every_app_has_both_source_directory_and_source_zip_near_apk(self):
        root = Path(__file__).resolve().parents[2]
        html = (root / 'site/index.html').read_text(encoding='utf-8')
        directories = {
            'live-guard': 'cleaner', 'tamilan-keyboard': 'tamilkeyboard', 'tv-guard': 'tvguard',
            'ramesh-radio': 'radio', 'system-app-disabler': 'appdisabler', 'kurippu': 'kurippu',
            'weekly-money': 'weeklymoney', 'sms-guard': 'smsguard', 'vasanthi-ai': 'vasanthi',
            'animal-sounds': 'animalvoice', 'elderly-launcher': 'launcher', 'oor-arivippu': 'oorarivippu',
            'voice-notes': 'voicenotes', 'daily-vault': 'dailyvault', 'rp-vocal-remover-studio': 'vocalremover',
            'pulseeq': 'equalizer', 'expense-tracker': 'expensetracker', 'tamil-podcast': 'podcast',
            'secret-message': 'secretmessage', 'tamilan-store': 'tamilanstore',
        }
        cards = re.findall(r'<article\b[^>]*class="card"[^>]*>.*?</article>', html, re.S)
        self.assertEqual(len(directories), len(cards))
        found = set()
        base = 'https://github.com/universalrp2003/RP-Android-Apps/'
        for card in cards:
            name = re.search(r'<h2[^>]*id="app-([^"]+)', card).group(1)
            self.assertIn(name, directories)
            found.add(name)
            self.assertTrue((root / directories[name]).is_dir())
            download_group = re.search(r'<div class="hero-links">(.*?)</div>', card, re.S).group(1)
            self.assertIn('data-apk=', download_group)
            self.assertIn(base + 'tree/main/' + directories[name], download_group)
            source_near_heading = card.split('</h2>', 1)[1].split('<p class="tagline"', 1)[0]
            self.assertIn(base + 'tree/main/' + directories[name], source_near_heading)
            self.assertIn('Source code:', source_near_heading)
            self.assertIn(base + 'archive/refs/heads/main.zip', download_group)
            self.assertIn('Source ZIP · முழுத் தொகுப்பு', download_group)
        self.assertEqual(set(directories), found)

    def test_phone_to_phone_preview_links_guide_and_own_source_without_claiming_release(self):
        root = Path(__file__).resolve().parents[2]
        html = (root / 'site/index.html').read_text(encoding='utf-8')
        block = html.split('<section class="phone-preview"', 1)[1].split('</section>', 1)[0]
        self.assertIn('phone-to-phone-guide.html', block)
        self.assertIn('tree/main/secretmessage/phone-to-phone', block)
        self.assertIn('no public APK download', block)
        self.assertIn('Video calling is intentionally excluded from version 1.0.0', block)
        self.assertIn('Calculator mode belongs to Secret Message only', block)
        self.assertIn('clear voice on BSNL fibre Wi-Fi', block)
        self.assertIn('latest in-app About/app list', block)
        self.assertIn('passed CI build/signing and Android 15 emulator checks', block)
        self.assertIn('required physical-device verification is complete', block)
        guide = (root / 'site/phone-to-phone-guide.html').read_text(encoding='utf-8')
        self.assertIn('<meta name="viewport"', guide)
        self.assertIn('refreshed Phone to Phone candidate', guide)
        self.assertIn('required physical-device verification is complete', guide)
        self.assertIn('clear two-phone voice on BSNL fibre Wi-Fi', guide)
        self.assertIn('clear two-phone voice on BSNL fibre Wi-Fi and on a BSNL Wi-Fi ↔ Airtel mobile-data path', guide)
        self.assertIn('will not include video calling or request camera permission', guide)
        self.assertIn('Calculator mode belongs to Secret Message, not Phone to Phone', guide)
        self.assertIn('no public APK download', guide)
        self.assertIn('secretmessage/phone-to-phone', guide)
        self.assertIn('phone-to-phone-guide.html', (root / 'site/sitemap.xml').read_text())


if __name__ == '__main__':
    unittest.main()
