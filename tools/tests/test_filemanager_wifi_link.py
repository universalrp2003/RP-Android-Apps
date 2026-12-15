"""The link Smart File Manager sends and the website page behind it follow one rule."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
INVITE = (ROOT / 'filemanager/app/src/main/java/com/universalrp/smartfiles/core/WifiInvite.kt').read_text()
SCREEN = (ROOT / 'filemanager/app/src/main/java/com/universalrp/smartfiles/ToolScreens.kt').read_text()
PAGE = (ROOT / 'site/wifi.html').read_text()


class WifiLinkTest(unittest.TestCase):
    def test_the_app_names_a_page_that_the_website_has(self):
        self.assertIn('const val PAGE = "wifi.html"', INVITE)
        self.assertTrue((ROOT / 'site/wifi.html').is_file())
        # The website address comes from the one place every app takes it from.
        self.assertEqual(2, SCREEN.count('WifiInvite.text(SisterApps.OFFICIAL_WEBSITE_URL, server.url, '))

    def test_app_and_page_accept_the_same_addresses(self):
        home = "n[0] == 10 || (n[0] == 172 && n[1] in 16..31) || (n[0] == 192 && n[1] == 168)"
        self.assertIn(home, INVITE)
        self.assertIn("n[0] === 10 || (n[0] === 172 && n[1] >= 16 && n[1] <= 31) || (n[0] === 192 && n[1] === 168)", PAGE)
        self.assertIn('n[4] !in 1024..65535', INVITE)
        self.assertIn('n[4] < 1024 || n[4] > 65535', PAGE)
        self.assertIn('n.joinToString("-")', INVITE)

    def test_the_page_only_goes_to_a_plain_address_it_built_itself(self):
        self.assertEqual(1, PAGE.count('location.replace('))
        self.assertIn('location.replace(target);', PAGE)
        self.assertIn("return 'http://' + n[0] + '.' + n[1] + '.' + n[2] + '.' + n[3] + ':' + n[4] + '/';", PAGE)
        # Read from the part after '#', which a browser never sends to the website.
        self.assertIn('phoneAddress(location.hash.slice(1))', PAGE)
        self.assertNotIn('location.search', PAGE)
        # Nothing from the link is written into the page as markup, and nothing is fetched.
        for word in ('innerHTML', 'document.write', 'eval(', 'fetch(', 'XMLHttpRequest', 'sendBeacon', '<img', '<iframe', 'src='):
            self.assertNotIn(word, PAGE, word)
        self.assertEqual(1, len(re.findall(r'<script', PAGE)))
        self.assertIn('<meta name="robots" content="noindex">', PAGE)
        self.assertIn('<meta name="referrer" content="no-referrer">', PAGE)
        self.assertNotIn('wifi.html', (ROOT / 'site/sitemap.xml').read_text())

    def test_the_deployment_compares_the_live_page_with_the_source(self):
        live = (ROOT / 'tools/verify_live_three_releases.py').read_text()
        self.assertIn("for name in ('index.html', 'wifi.html', ", live)

    def test_the_browser_test_covers_the_page(self):
        browser = (ROOT / 'tools/website-tests/usability.mjs').read_text()
        self.assertEqual(6, len(re.findall(r"await test\('Wi-Fi link page", browser)))


if __name__ == '__main__':
    unittest.main()
