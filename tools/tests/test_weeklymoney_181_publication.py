import json
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
SHA = '72acbd140b95f570ce3361c8efaf422327ea95f7f48104bcf1df0d9332b84154'
URL = 'https://github.com/universalrp2003/RP-Android-Apps/releases/download/weekly-money-v1.8.1/Weekly-Money-v1.8.1.apk'

class WeeklyMoney181PublicationTest(unittest.TestCase):
    def test_receipt_matches_all_current_catalogs_and_public_website(self):
        receipt = json.loads((ROOT/'docs/weekly-money-1.8.1-publication-receipt.json').read_text())
        self.assertEqual((receipt['version'], receipt['version_code'], receipt['apk_sha256'], receipt['url']), ('1.8.1', 21, SHA, URL))
        self.assertFalse(receipt['owner_reported_phone_test'])
        self.assertFalse(receipt['phone_apk_hash_verified'])
        self.assertFalse(receipt['rebuilt'])
        for path in ('site/catalog-v3.json', 'site/catalog-v4.json', 'tamilanstore/src/main/assets/catalog.json'):
            apps = json.loads((ROOT/path).read_text())['apps']
            entry, = [a for a in apps if a['id']=='weeklymoney']
            self.assertEqual((entry['version'], entry['url'], entry['sha256'], entry['size']), ('1.8.1', URL, SHA, receipt['bytes']))
            # The only internet use is the optional manual update check, so it is not offline-only.
            self.assertFalse(entry['offlineOnly'])
        site = (ROOT/'site/index.html').read_text()
        pages = (ROOT/'.github/workflows/pages.yml').read_text()
        self.assertIn(URL, site)
        self.assertIn(SHA, site)
        self.assertIn(('("weekly-money-v1.8.1", "Weekly-Money-v1.8.1.apk", 1429609, "' + SHA + '")'), pages)
        self.assertNotIn('Weekly-Money-v1.8.1.zip', pages)
        self.assertIn('weekly-money-v1.8.1', (ROOT/'site/weekly-money-guide.html').read_text())

    def test_about_version_is_from_the_tested_apk_not_hardcoded(self):
        app = (ROOT/'weeklymoney/app/src/main/java/com/universalrp/weeklymoney/MainActivity.kt').read_text()
        gradle = (ROOT/'weeklymoney/app/build.gradle.kts').read_text()
        self.assertIn('RpIdeasAboutSection(', app)
        self.assertIn('versionName = BuildConfig.VERSION_NAME', app)
        self.assertIn('versionCode = BuildConfig.VERSION_CODE', app)
        about = app.split('testTag("aboutPage")', 1)[1].split('testTag("closeInformation")', 1)[0]
        self.assertNotRegex(about, r'APPLICATION_ID|packageName|weeklymoney\.preview')
        self.assertIn('applicationId = "com.universalrp.weeklymoney.preview"', gradle)
        self.assertIn('applicationIdSuffix = if (sampleBuild) ".sample" else ".notebook"', gradle)
        self.assertIn('versionName = "1.8.1"', gradle)
        self.assertIn('versionCode = 21', gradle)

if __name__ == '__main__':
    unittest.main()
