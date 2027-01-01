"""Contracts for the standalone Site Ledger release page and its owner-supplied gallery."""
from hashlib import sha256
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[2]
SITE = ROOT / 'site'
PAGE = SITE / 'site-ledger.html'

# The owner explicitly chose the original, unredacted JPEGs. These hashes pin the exact
# supplied bytes; the gallery must not silently substitute resized or redacted images.
IMAGES = (
    ('Screenshot_2027-01-01-15-17-20-815_com.universalrp.sitekanakku.jpg',
     '4c50ff70f604fe52ad49e1697b7c085882ebc122f6d7aaf6decdcfce21426ff7'),
    ('Screenshot_2027-01-01-15-17-28-674_com.universalrp.sitekanakku.jpg',
     'be1e1c7ce2c3ec92bb6a8c4c8e64fb1a24537a8f4dc7e428d81afe8b4fba6496'),
    ('Screenshot_2027-01-01-15-17-33-610_com.universalrp.sitekanakku.jpg',
     '86c00013b18564cc86d6db94ec855403170d21e5d7ea9394b1324bc3968a5489'),
    ('Screenshot_2027-01-01-15-17-35-948_com.universalrp.sitekanakku.jpg',
     'e1c9d16a341d8088cf5f74c45e89d20a877db9499019f5a35ab841d65cb327ef'),
    ('Screenshot_2027-01-01-15-18-28-287_com.universalrp.sitekanakku.jpg',
     '6e03434eee017c24aeebad2511dfdd9f9902b12b58312da62ef7708f97866cd7'),
    ('Screenshot_2027-01-01-15-18-31-614_com.universalrp.sitekanakku.jpg',
     'ec7908cc7dfbed9718533a38448d02568fc38a783535149d36e22719483179b4'),
    ('Screenshot_2027-01-01-15-18-33-134_com.universalrp.sitekanakku.jpg',
     '5e893b32f2228a54cff9c3355985f4e5c4732213062e08f714cf574ae7b898de'),
    ('Screenshot_2027-01-01-15-18-37-961_com.universalrp.sitekanakku.jpg',
     '8f9cd95929e95e47117f70cdd9b130252e3ccd8c3581e3087ff0b922f41a9c63'),
)


class SiteLedgerPageTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.source = PAGE.read_text(encoding='utf-8')

    def test_all_eight_original_images_are_linked_and_byte_exact(self):
        gallery = self.source.split('id="gallery"', 1)[1].split('</section>', 1)[0]
        sources = re.findall(r'<img[^>]+src="([^"]+)"', gallery)
        links = re.findall(r'<a href="([^"]+)" aria-label="Open full-size screenshot', gallery)
        expected = [f'images/site-ledger/{name}' for name, _ in IMAGES]
        self.assertEqual(sources, expected)
        self.assertEqual(links, expected)
        for name, expected_hash in IMAGES:
            path = SITE / 'images/site-ledger' / name
            self.assertTrue(path.is_file(), name)
            self.assertEqual(sha256(path.read_bytes()).hexdigest(), expected_hash, name)
        self.assertNotIn('<script', gallery)
        self.assertNotIn('src="http', gallery)

    def test_release_coordinates_match_the_public_receipt(self):
        receipt = __import__('json').loads(
            (ROOT / 'docs/site-ledger-1.0-publication-receipt.json').read_text()
        )
        apk_url = ('https://github.com/universalrp2003/RP-Android-Apps/releases/download/'
                   'site-ledger-v1.0/Site-Ledger-v1.0.apk')
        self.assertIn(f'href="{apk_url}"', self.source)
        self.assertIn(receipt['sha256'], self.source)
        self.assertIn(f"{receipt['bytes']:,} bytes", self.source)
        self.assertIn('site-ledger-v1.0', self.source)
        self.assertIn('tree/main/sitekanakku', self.source)
        self.assertIn('site-ledger-1.0-publication-receipt.json', self.source)
        self.assertEqual(receipt['rebuilt'], False)
        self.assertEqual(receipt['physical_phone_tested'], False)
        self.assertEqual(receipt['play_protect_clearance'], False)

    def test_main_page_and_sitemap_link_the_official_listing(self):
        index = (SITE / 'index.html').read_text(encoding='utf-8')
        sitemap = (SITE / 'sitemap.xml').read_text(encoding='utf-8')
        header = index.split('<header>', 1)[1].split('</header>', 1)[0]
        hero = re.search(r'<div class="hero-links">(.*?)</div>', header, re.S).group(1)
        card_start = index.index('<h2 id="app-site-ledger"')
        card = index[card_start:index.index('</article>', card_start)]
        self.assertNotIn('New · Site Ledger', hero)
        self.assertNotIn('href="site-ledger.html"', hero)
        self.assertIn('href="site-ledger.html"', card)
        self.assertIn('Site Ledger', card)
        self.assertIn('https://universalrp2003.github.io/RP-Android-Apps/site-ledger.html', sitemap)


if __name__ == '__main__':
    unittest.main()
