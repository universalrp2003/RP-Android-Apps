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
            self.assertIn(base + 'archive/refs/heads/main.zip', download_group)
            self.assertIn('Source ZIP · முழுத் தொகுப்பு', download_group)
        self.assertEqual(set(directories), found)


if __name__ == '__main__':
    unittest.main()
