"""The committed store-latest.json must stay structurally valid and in step with the
pages.yml Store mirror tuple: SelfUpdateCheck.parseLatestJson applies the same rules,
and a drifted file would silently push every phone back to the rate-limited API scan.
"""
import json
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
VERSION = re.compile(r'^[0-9]+(?:\.[0-9]+){1,3}$')
SHA256 = re.compile(r'^[a-f0-9]{64}$')

class StoreLatestFeed(unittest.TestCase):
    def test_feed_shape_and_pins(self):
        data = json.loads((ROOT / 'site/store-latest.json').read_text())
        version = data['version']
        self.assertRegex(version, VERSION)
        tag = f'tamilan-store-v{version}'
        self.assertEqual(data['apkUrl'],
                         f'https://github.com/universalrp2003/RP-Android-Apps/releases/download/{tag}/Tamilan-Store-v{version}.apk')
        self.assertEqual(data['releaseUrl'],
                         f'https://github.com/universalrp2003/RP-Android-Apps/releases/tag/{tag}')
        self.assertRegex(data['sha256'], SHA256)
        self.assertTrue(0 < data['size'] <= 200_000_000)
        self.assertLessEqual(len(data.get('whatsNewEn', '')), 400)
        self.assertLessEqual(len(data.get('whatsNewTa', '')), 400)

    def test_feed_matches_pages_mirror_tuple(self):
        data = json.loads((ROOT / 'site/store-latest.json').read_text())
        pages = (ROOT / '.github/workflows/pages.yml').read_text()
        match = re.search(r'\("tamilan-store-v([0-9.]+)", "Tamilan-Store-v[0-9.]+\.apk", ([0-9]+), "([a-f0-9]{64})"\)', pages)
        self.assertIsNotNone(match, 'pages.yml Store mirror tuple not found')
        self.assertEqual((data['version'], data['size'], data['sha256']),
                         (match.group(1), int(match.group(2)), match.group(3)))

if __name__ == '__main__':
    unittest.main()
