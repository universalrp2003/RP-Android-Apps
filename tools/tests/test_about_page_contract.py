"""Non-ignorable unified RP Ideas About page contract.

Pins the owner release rule in AGENTS.md/PUBLISHING.md ("NON-IGNORABLE RELEASE RULE:
Unified RP Ideas About Page"): the shared RpIdeasAboutSection keeps every required
element, projectLinks() never hardcodes release versions again, SisterApps published
versions stay synced with site/catalog-v13.json, adopted modules do not regress, and
both rule documents retain the section. Run by tools/check_repository.sh.
"""
import json
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SHARED_SISTER = ROOT / 'shared/src/main/java/com/universalrp/updates/SisterApps.kt'
APP_SISTER = ROOT / 'appdisabler/app/src/main/java/com/universalrp/updates/SisterApps.kt'
SUITE_ABOUT = ROOT / 'shared/src/main/java/com/universalrp/updates/SuiteAbout.kt'

# Modules that have adopted the unified About standard (shared section or SuiteAbout).
# Add a module here in the same change that migrates it; never remove one to pass.
ADOPTED_ABOUT_MODULES = {'oorarivippu', 'equalizer', 'expensetracker', 'launcher', 'podcast', 'weeklymoney', 'dailycollection', 'vocalremover'}

RULE_TITLE = 'NON-IGNORABLE RELEASE RULE: Unified RP Ideas About Page'


def project_links_body(text):
    start = text.index('fun projectLinks()')
    rest = text[start:]
    end = rest.find('\n    /**')
    return rest if end == -1 else rest[:end]


def sister_entries(text):
    entries = {}
    for chunk in re.findall(r'SisterApp\((.*?)\)\s*,', text, re.S):
        app_id = re.search(r'\bid\s*=\s*"([^"]+)"', chunk)
        version = re.search(r'\bversion\s*=\s*"([^"]+)"', chunk)
        published = re.search(r'\bpublishedVersion\s*=\s*"([^"]+)"', chunk)
        if app_id and version:
            entries[app_id.group(1)] = (version.group(1), published.group(1) if published else version.group(1))
    return entries


class AboutPageContract(unittest.TestCase):
    def test_project_links_derive_versions_dynamically(self):
        for path in (SHARED_SISTER, APP_SISTER):
            with self.subTest(copy=path.parent.parent.name):
                body = project_links_body(path.read_text())
                # No stale hardcoded release tags may return.
                self.assertIsNone(re.search(r'tamilan-store-v\d', body), body[:200])
                self.assertIsNone(re.search(r'daily-vault-v\d', body), body[:200])
                self.assertIn('byId("tamilanstore")', body)
                self.assertIn('byId("dailyvault")', body)
                self.assertIn('releaseUrl', body)
                self.assertIn('OFFICIAL_WEBSITE_URL', body)
                self.assertIn('GITHUB_REPO_URL', body)

    def test_sister_published_versions_match_live_catalog(self):
        catalog = json.loads((ROOT / 'site/catalog-v13.json').read_text())
        live = {app['id']: app['version'] for app in catalog['apps']}
        for path in (SHARED_SISTER, APP_SISTER):
            entries = sister_entries(path.read_text())
            self.assertGreaterEqual(len(entries), 20, path)
            self.assertEqual(len(entries), len(set(entries)), 'duplicate SisterApp ids')
            for app_id, (_version, published) in entries.items():
                if app_id in live:  # where published in the current feed
                    self.assertEqual(published, live[app_id], f'{path.name}:{app_id}')

    def test_shared_section_has_every_required_element(self):
        source = SUITE_ABOUT.read_text()
        self.assertIn('fun RpIdeasAboutSection(', source)
        for required in (
            'Ramesh prathap .R',
            'universalrp2003@gmail.com',
            'Arena.ai Agent Mode',
            'OFFICIAL_WEBSITE_URL',
            'GITHUB_REPO_URL',
            'SisterApps.all',
            'SisterApps.releaseUrl',
            'Latest public',
            'Our RP Ideas apps',
            'Guide — how to use this app',
            'Web guide & redacted screenshots',
            'Open official website',
            'Do not bypass an Android security warning.',
            'mailto:',
            'offlineOnly',
            'privacyNote',
            'webGuideUrl',
            'onOpenGuide',
            'versionCode',
        ):
            self.assertIn(required, source)
        # Both honest disclosure variants must stay.
        self.assertIn('100% offline', source)
        self.assertIn('once a day for public release metadata only', source)
        # SuiteAbout itself renders the standard section.
        suite = source[source.index('fun SuiteAbout('):]
        self.assertIn('RpIdeasAboutSection(', suite)

    def test_adopted_modules_keep_the_standard(self):
        for module in sorted(ADOPTED_ABOUT_MODULES):
            with self.subTest(module=module):
                candidates = [ROOT / module / 'src/main/java', ROOT / module / 'app/src/main/java']
                main = next((c for c in candidates if c.is_dir()), candidates[0])
                self.assertTrue(main.is_dir(), module)
                hits = [p for p in main.rglob('*.kt')
                        if 'RpIdeasAboutSection' in p.read_text() or 'SuiteAbout(' in p.read_text()]
                self.assertTrue(hits, f'{module} no longer uses the unified About standard')

    def test_release_rule_stays_in_both_documents(self):
        for name in ('AGENTS.md', 'PUBLISHING.md'):
            with self.subTest(document=name):
                text = (ROOT / name).read_text()
                self.assertIn(RULE_TITLE, text)
                self.assertIn('RpIdeasAboutSection', text)
                self.assertIn('SisterApps.all', text)
                self.assertIn('Do not bypass an Android security warning.', text)
                self.assertIn('Never skip this rule for any release PR.', text)


    def test_tamilan_store_about_matches_standard_manually(self):
        # Standalone module (no :shared dependency): its Help/About block must carry
        # every standard element by hand. The main catalog list is the sibling
        # directory, so About does not duplicate a numbered list.
        source = (ROOT / 'tamilanstore/src/main/java/com/universalrp/tamilanstore/MainActivity.kt').read_text()
        about = source[source.index('if (showAbout)'):]
        for required in ('Free and open-source · No ads · No tracking.',
                         'Project development: Ramesh prathap .R · universalrp2003@gmail.com',
                         'AI software assistance: Arena.ai Agent Mode',
                         'Latest public Tamilan Store release',
                         'Do not bypass an Android security warning.',
                         'mailto:universalrp2003@gmail.com',
                         'RP-Android-Apps Official Website',
                         'RP-Android-Apps GitHub Repository'):
            self.assertIn(required, about)


if __name__ == '__main__':
    unittest.main()
