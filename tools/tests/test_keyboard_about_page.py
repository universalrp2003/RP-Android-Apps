"""Keyboard About is offline and links to each current website app, not typing data."""
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'tamilkeyboard/app/src/main/java/com/universalrp/tamilkeyboard'

class KeyboardAboutTest(unittest.TestCase):
    def test_about_links_match_published_site_cards(self):
        source = (JAVA / 'AboutActivity.java').read_text()
        app_block = source.split('String[][] APPS = {', 1)[1].split('    };', 1)[0]
        slugs = re.findall(r'\{"[^"\n]+", "([a-z-]+)"\}', app_block)
        site = (ROOT / 'site/index.html').read_text()
        website = set(re.findall(r'<h2 id="app-([a-z-]+)"', site))
        self.assertEqual(len(slugs), len(set(slugs)))
        # This immutable Keyboard release predates the separate Phone to Phone card.
        self.assertEqual(website - set(slugs) - {'tamilan-keyboard'}, {'phone-to-phone'})
        self.assertIn('tamilan-keyboard', website)
        self.assertIn('https://universalrp2003.github.io/RP-Android-Apps/', source)
        self.assertIn('https://github.com/universalrp2003/RP-Android-Apps', source)
        self.assertIn('Rameshprathap R', source)
        self.assertIn('Arena.ai Agent Mode', source)
        self.assertEqual(source.count('Rameshprathap R'), 1)
        self.assertIn('தமிழன் செயலி அங்காடி', source)
        self.assertIn('cannot automatically check or verify', source)
        self.assertIn('WEBSITE + "#app-tamilan-keyboard"', source)
        self.assertIn('Latest public version: v1.5', site)
        # The immutable 1.5 APK's About heading accidentally retains 1.4.
        self.assertIn('Tamilan Keyboard 1.4', source)
        self.assertIn('test build can be newer', source)
        self.assertIn('CATEGORY_BROWSABLE', source)
        self.assertIn('only when tapped', source)
        manifest = (ROOT / 'tamilkeyboard/app/src/main/AndroidManifest.xml').read_text()
        self.assertNotIn('android.permission.INTERNET', manifest)
        self.assertIn('android:name=".AboutActivity" android:exported="false"', manifest)
        setup = (JAVA / 'SetupActivity.java').read_text()
        service = (JAVA / 'KeyboardService.java').read_text()
        self.assertIn('About and guide / அறிமுகம் மற்றும் வழிகாட்டி', service)
        self.assertIn('new Intent(this, AboutActivity.class)', service)
        self.assertIn('guide.setOnClickListener(v -> openAbout())', setup)
