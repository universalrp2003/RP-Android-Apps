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
            'daily-collection': 'tools/daily_candidate', 'weekly-money': 'weeklymoney', 'sms-guard': 'smsguard', 'vasanthi-ai': 'vasanthi',
            'animal-sounds': 'animalvoice', 'elderly-launcher': 'launcher', 'oor-arivippu': 'oorarivippu',
            'voice-notes': 'voicenotes', 'daily-vault': 'dailyvault', 'rp-vocal-remover-studio': 'vocalremover',
            'speechengine': 'speechengine', 'voiceengine': 'voiceengine', 'announcer': 'announcer', 'smart-gallery': 'smartgallery',
            'pulseeq': 'equalizer', 'smart-file-manager': 'filemanager',
            'secret-message': 'secretmessage', 'phone-to-phone': 'secretmessage/phone-to-phone', 'tamilan-store': 'tamilanstore',
            'rpastrology': 'rpastrology',
        }
        cards = re.findall(r'<article\b[^>]*class="card"[^>]*>.*?</article>', html, re.S)
        self.assertEqual(len(directories), len(cards))
        found = set()
        base = 'https://github.com/universalrp2003/RP-Android-Apps/'
        for card in cards:
            name = re.search(r'<h2[^>]*id="app-([^"]+)', card).group(1)
            self.assertIn(name, directories)
            found.add(name)
            if name == 'daily-collection':
                self.assertIn(base + 'tree/50ebb5b71a044939c53aa0a80ff4769ad48cebce/dailycollection', card)
                self.assertIn(base + 'archive/50ebb5b71a044939c53aa0a80ff4769ad48cebce.zip', card)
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

    def test_latest_release_rows_have_direct_app_source_links_on_public_main(self):
        root = Path(__file__).resolve().parents[2]
        html = (root / 'site/index.html').read_text(encoding='utf-8')
        card_sources = {}
        for card in re.findall(r'<article\b[^>]*class="card"[^>]*>.*?</article>', html, re.S):
            app_id = re.search(r'<h2[^>]*id="(app-[^"]+)"', card).group(1)
            source = re.search(r'<p class="source-code-link".*?<a href="https://github\.com/universalrp2003/RP-Android-Apps/tree/main/([^"]+)"', card, re.S)
            self.assertIsNotNone(source, app_id)
            card_sources[app_id] = source.group(1)
        rows = re.findall(r'<tr>\s*<td class="lname"><a href="#(app-[^"]+)">.*?</a> <a class="table-source" href="https://github\.com/universalrp2003/RP-Android-Apps/tree/main/([^"]+)"', html, re.S)
        self.assertEqual(len(rows), 26)
        self.assertEqual(len({app_id for app_id, _ in rows}), 26)
        for app_id, path in rows:
            self.assertEqual(path, card_sources[app_id])

    def test_phone_to_phone_public_release_has_apk_guide_and_visible_source_links(self):
        root = Path(__file__).resolve().parents[2]
        html = (root / 'site/index.html').read_text(encoding='utf-8')
        block = html.split('id="app-phone-to-phone"', 1)[1].split('</article>', 1)[0]
        self.assertIn('phone-to-phone-guide.html', block)
        self.assertIn('tree/main/secretmessage/phone-to-phone', block)
        self.assertIn('Phone to Phone 1.3.6 — released', block)
        self.assertIn('Phone-to-Phone-v1.3.6.apk', block)
        self.assertIn('App source code', block)
        card = html.split('id="app-phone-to-phone"', 1)[1].split('<!-- Secret Message -->', 1)[0]
        for detail in ('MLS end-to-end encryption protects chat messages', '20-digit safety code',
                       'text, drawings and pictures', 'time order',
                       'verified chat after both people accept', 'recipient approval',
                       'has not been independently security-audited'):
            self.assertIn(detail, card)
        self.assertIn('video calls', card)
        self.assertIn('Optional TURN', card)
        guide = (root / 'site/phone-to-phone-guide.html').read_text(encoding='utf-8')
        self.assertIn('camera permission', guide)
        self.assertIn('<meta name="viewport"', guide)
        self.assertIn('Phone to Phone 1.3.6 is publicly released', guide)
        self.assertIn('exact installed APK hash was not captured', guide)
        for detail in ('MLS (RFC 9420, mls-rs with AWS-LC)', '20-digit safety code',
                       'configured lifetime', 'both people accept before audio starts',
                       'bounded to 128 MiB', 'Downloads/Phone to Phone', 'plaintext',
                       'AES-256-GCM', 'invite-token, device-ID and public-key metadata',
                       'MLS signing key is a software key decrypted into app memory'):
            self.assertIn(detail, guide)
        self.assertNotIn('What the first version is intended to include', guide)
        self.assertNotIn('remain required before release', guide)
        self.assertNotIn('will not include video calling or request camera permission', guide)
        self.assertIn('phone-to-phone-v1.3.6/Phone-to-Phone-v1.3.6.apk', guide)
        self.assertIn('secretmessage/phone-to-phone', guide)
        self.assertIn('phone-to-phone-guide.html', (root / 'site/sitemap.xml').read_text())


if __name__ == '__main__':
    unittest.main()
