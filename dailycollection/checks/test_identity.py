"""Source contract checks only; these do not replace Android compilation/device tests."""
import json
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
ANDROID = '{http://schemas.android.com/apk/res/android}'


class IdentityChecks(unittest.TestCase):
    def test_published_identity(self):
        identity = json.loads((ROOT / 'dailycollection/app-identity.json').read_text())
        self.assertEqual(identity['status'], 'published')
        self.assertEqual(identity['versionName'], '1.1')
        self.assertEqual(identity['publishedVersion'], '1.1')
        self.assertEqual(identity['releaseUrl'], 'https://github.com/universalrp2003/RP-Android-Apps/releases/tag/daily-collection-v1.1')
        self.assertEqual(identity['updatePackage'], 'com.universalrp.dailycollection.preview.notebook')
        self.assertEqual(identity['plannedProductionPackage'], identity['updatePackage'])
        build = (ROOT / 'dailycollection/app/build.gradle.kts').read_text()
        self.assertIn('applicationId = "' + identity['previewPackage'] + '"', build)
        self.assertIn('versionCode = 2', build)

    def test_offline_and_no_platform_backup(self):
        root = ET.parse(ROOT / 'dailycollection/app/src/main/AndroidManifest.xml').getroot()
        self.assertEqual({p.get(ANDROID + 'name') for p in root.findall('uses-permission')},
                         {'android.permission.USE_BIOMETRIC', 'android.permission.INTERNET', 'android.permission.POST_NOTIFICATIONS'})
        app = root.find('application')
        self.assertEqual(app.get(ANDROID + 'allowBackup'), 'false')
        self.assertEqual(app.get(ANDROID + 'fullBackupContent'), 'false')
        entry = app.find("meta-data[@" + ANDROID + "name='com.universalrp.portfolio.NUMBER']")
        self.assertIsNone(entry)

    def test_system_biometric_label_is_clean_and_demo_stays_distinct(self):
        build = (ROOT / 'dailycollection/app/build.gradle.kts').read_text()
        self.assertIn('manifestPlaceholders["dailycollectionLabel"] = if (sampleBuild) "தின வசூல் · DEMO" else "தின வசூல்"', build)
        manifest = ET.parse(ROOT / 'dailycollection/app/src/main/AndroidManifest.xml').getroot()
        self.assertEqual(manifest.find('application').get(ANDROID + 'label'), '${dailycollectionLabel}')
        activity = (ROOT / 'dailycollection/app/src/main/java/com/universalrp/dailycollection/MainActivity.kt').read_text()
        self.assertIn('BuildConfig.VERSION_NAME', activity)
        self.assertNotIn('Test preview', activity)
        self.assertNotIn('Collector exchange is unfinished', activity)
        self.assertIn('isDebuggable = false', build)

    def test_resources_parse(self):
        for path in (ROOT / 'dailycollection/app/src/main/res').rglob('*.xml'):
            ET.parse(path)

    def test_dedicated_module(self):
        settings = (ROOT / 'settings.gradle.kts').read_text()
        self.assertEqual(settings.count('include(":dailycollection")'), 1)
        self.assertIn('file("dailycollection/app")', settings)


if __name__ == '__main__':
    unittest.main()
