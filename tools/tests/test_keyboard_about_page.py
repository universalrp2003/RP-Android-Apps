"""Keyboard About is offline and links to each current website app, not typing data."""
from pathlib import Path
import json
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
        # Every current website app must be listed in the Keyboard About page, and every
        # listed slug must resolve to a real website anchor (no missing apps, no dead links).
        # This is the standing guard the owner asked for: a new app on the website fails here
        # until the About list includes it.
        self.assertEqual(website - set(slugs) - {'tamilan-keyboard'}, set())
        self.assertEqual(set(slugs) - website, set())
        self.assertIn('tamilan-keyboard', website)
        self.assertIn('https://universalrp2003.github.io/RP-Android-Apps/', source)
        self.assertIn('https://github.com/universalrp2003/RP-Android-Apps', source)
        self.assertIn('Rameshprathap R', source)
        self.assertIn('Arena.ai Agent Mode', source)
        self.assertEqual(source.count('Rameshprathap R'), 1)
        self.assertIn('தமிழன் செயலி அங்காடி', source)
        self.assertIn('cannot automatically check or verify', source)
        self.assertIn('WEBSITE + "#app-tamilan-keyboard"', source)
        self.assertIn('Latest public version: v1.22', site)
        # 1.6 fixes the heading the immutable 1.5 APK shipped as 1.4; the About page must now name
        # the version the module actually declares, not a typed older number.
        gradle = (ROOT / 'tamilkeyboard/app/build.gradle.kts').read_text()
        version = re.search(r'versionName\s*=\s*"([^"]+)"', gradle).group(1)
        self.assertIn(f'Tamilan Keyboard {version}', source)
        self.assertIn(f'Installed version: {version}.', source)
        self.assertNotIn('Tamilan Keyboard 1.4', source)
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

class AboutPagesStayCurrentTest(unittest.TestCase):
    def test_apps_about_doc_covers_every_current_app(self):
        # docs/apps-about.md is linked as the setup/about guide from the website cards and
        # from in-app About screens. Every app in the live catalog (plus Tamilan Store, which
        # cannot list itself in the catalog) must have a section there; a new app that is
        # missing here fails the gate until its section is added.
        doc = (ROOT / 'docs/apps-about.md').read_text()
        catalog = json.loads((ROOT / 'site/catalog-v13.json').read_text())
        names = [a['name'] for a in catalog['apps']] + ['Tamilan Store']
        for name in names:
            with self.subTest(app=name):
                self.assertIn('## ' + name, doc)

    def test_announcer_and_voice_about_titles_read_the_installed_version(self):
        # Both About screens once shipped a hardcoded older version in the title
        # (Announcer said 0.13 in 0.14; Voice Engine said 0.9 in 0.10). Titles must derive
        # the version from the installed package, like the Speech Engine header and the
        # Smart Gallery About screen already do.
        for path in ('announcer/src/main/java/com/universalrp/announcer/MainActivity.kt',
                     'voiceengine/src/main/java/com/universalrp/voiceengine/MainActivity.kt',
                     'speechengine/src/main/java/com/universalrp/speechengine/MainActivity.kt'):
            with self.subTest(file=path):
                source = (ROOT / path).read_text()
                self.assertNotRegex(source, r'Text\("[^"]*• \d+\.\d+')
                self.assertIn('getPackageInfo(packageName,0).versionName', source)
