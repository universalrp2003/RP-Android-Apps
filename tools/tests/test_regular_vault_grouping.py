from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[2]

class RegularVaultGroupingTest(unittest.TestCase):
    def test_daily_vault_stays_regular_and_store_is_separate(self):
        source = (ROOT/'shared/src/main/java/com/universalrp/updates/SisterApps.kt').read_text()
        ids = re.findall(r'id = "([^"]+)"', source)
        # Tamilan Store stays the separate optional app; TV Guard and System App Disabler are regular apps.
        self.assertEqual(ids[-1], 'tamilanstore')
        self.assertIn('dailyvault', ids[:-1])
        self.assertIn('tvguard', ids[:-1])
        self.assertIn('appdisabler', ids[:-1])
        # All 26 regular apps plus the separate Store = 27 directory entries.
        self.assertEqual(len(ids[:-1]), 26)
        self.assertIn('byId("tamilanstore")?.let { "தமிழன் / Tamilan Store — official download" to releaseUrl(it) }', source)
        self.assertIn('byId("dailyvault")?.let { "தினக்கணக்கு / DailyVault — official download" to releaseUrl(it) }', source)
        site = (ROOT/'site/index.html').read_text()
        regular = re.search(r'aria-label="26 regular Android applications">(.*?)</section>', site, re.S)[1]
        optional = re.search(r'aria-label="Optional Tamilan Store">(.*?)</section>', site, re.S)[1]
        self.assertEqual(len(re.findall(r'<article class="card"[^>]*>', regular)), 26)
        self.assertIn('id="app-phone-to-phone"', regular)
        self.assertIn('id="app-tv-guard"', regular)
        self.assertIn('id="app-system-app-disabler"', regular)
        self.assertIn('id="app-daily-vault"', regular)
        self.assertIn('id="app-kurippu"', regular)
        self.assertNotIn('id="app-tamilan-store"', regular)
        self.assertNotIn('id="app-daily-vault"', optional)
        self.assertEqual(len(re.findall(r'<article class="card"[^>]*>', optional)), 1)
        self.assertIn('544750a851eb7c15ec539fdc756f86947971366398cd9614cf334e5a8f2b8936', regular)
        readme = (ROOT/'README.md').read_text()
        self.assertEqual(len(re.findall(r'^### ', readme, re.M)), 26)
