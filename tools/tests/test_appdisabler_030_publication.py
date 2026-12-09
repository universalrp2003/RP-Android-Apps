import json
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]


class AppDisabler030Publication(unittest.TestCase):
    def test_historical_fallback_and_current_release_receipts(self):
        receipt = json.loads((ROOT / 'docs/appdisabler-0.3.0-publication-receipt.json').read_text())
        self.assertEqual(receipt['candidate_run'], 43557688697)
        self.assertFalse(receipt['rebuilt'])
        self.assertEqual(receipt['apk_sha256'], 'd09ab49e57e7ac3daed7e4edac4a9d8b7fc9292ccbce6ff2a4b48065977f30a0')
        fallback = json.loads((ROOT / 'tamilanstore/src/main/assets/catalog.json').read_text())
        old = next(app for app in fallback['apps'] if app['id'] == 'appdisabler')
        self.assertEqual((old['version'], old['sha256'], old['size']),
                         ('0.5.1', 'd2336e614f52cfb035a64fa3cbf739bbc823d6b67d6c5c32951ac7dde9ae230a', 11685141))
        current = json.loads((ROOT / 'site/catalog-v7.json').read_text())
        app = next(app for app in current['apps'] if app['id'] == 'appdisabler')
        self.assertEqual((app['version'], app['sha256'], app['size'], app['url']),
                         ('0.5.5', 'bb5c75c2d3258346b0d7352537ebd73fc8e1b133fc22f7f59101ae3d90fad7a0', 11701525, 'https://github.com/universalrp2003/RP-Android-Apps/releases/download/system-app-disabler-v0.5.5/System-App-Disabler-v0.5.5.apk'))
        pages = (ROOT / '.github/workflows/pages.yml').read_text()
        self.assertIn('("system-app-disabler-v0.5.5", "System-App-Disabler-v0.5.5.apk", 11701525, "bb5c75c2d3258346b0d7352537ebd73fc8e1b133fc22f7f59101ae3d90fad7a0")', pages)
        dates = json.loads((ROOT / 'site/release-dates.json').read_text())
        self.assertEqual(dates['releases']['system-app-disabler-v0.5.5'], '2026-12-09T02:09:11Z')
        site = (ROOT / 'site/index.html').read_text()
        self.assertIn('bb5c75c2d3258346b0d7352537ebd73fc8e1b133fc22f7f59101ae3d90fad7a0', site)
        self.assertIn('recovery is not guaranteed', site)
        self.assertIn('a suspended app may still run', site)
