"""Static contracts for the GitHub Pages APK-only mirror set.

The Pages artifact is capped at 1 GB. APKs are required downloads, but duplicate ZIP
copies of the same APK are forbidden because they double storage without adding a
new download. Historical APKs stay on their immutable GitHub release pages.
"""
from pathlib import Path
import json
import re
import unittest

ROOT = Path(__file__).resolve().parents[2]
PAGES = (ROOT / '.github/workflows/pages.yml').read_text()
VERIFIER = (ROOT / 'tools/verify_live_three_releases.py').read_text()
SITE = (ROOT / 'site/index.html').read_text()

MIRROR = re.findall(r'\("([^"]+)", "([^"]+\.apk)", (\d+), "([0-9a-f]{64})"\)', PAGES)
# Everything the live verifier pins by asset name; historical APKs stay on GitHub.
VERIFIED_ASSETS = set(re.findall(r"\('([\w.\-]+\.apk)',\s*(?:json\.loads|store|health)", VERIFIER))


class SiteMirrorBudgetTest(unittest.TestCase):
    def test_deployment_window_leaves_time_for_strict_live_checks(self):
        deploy = PAGES.split('\n  deploy:\n', 1)[1]
        job_minutes = int(re.search(r'timeout-minutes: (\d+)', deploy).group(1))
        action_ms = int(re.search(r'uses: actions/deploy-pages@368f82528645a54fb793d4d04e342629a3f51346\s+# v5 \(SHA-pinned\)\s+with:\s+timeout: (\d+)', deploy).group(1))
        self.assertEqual(action_ms, 600_000)
        self.assertGreaterEqual(job_minutes * 60_000 - action_ms, 600_000)
        self.assertIn('run: python3 tools/verify_live_three_releases.py', deploy)
        self.assertNotIn('continue-on-error:', deploy)

    def test_current_store_catalog_and_site_pin_the_same_downloads(self):
        catalog = json.loads((ROOT / 'site/catalog-v13.json').read_text())
        for app in catalog['apps']:
            with self.subTest(app=app['id']):
                asset = app['url'].rsplit('/', 1)[1]
                tag = app['releaseUrl'].rsplit('/', 1)[1]
                self.assertEqual(SITE.count(f'data-name="{asset}" data-sha="{app["sha256"]}"'), 2)
                if app['id'] in {'secretmessage', 'speechengine'}:
                    self.assertEqual(SITE.count(f'data-apk="{app["url"]}"'), 2)
                else:
                    self.assertIn((tag, asset, str(app['size']), app['sha256']), MIRROR)
        self.assertNotIn('tamilanstore', {app['id'] for app in catalog['apps']})

    def test_apk_mirror_set_is_current_releases(self):
        self.assertGreaterEqual(len(MIRROR), 17)
        self.assertEqual(len(MIRROR), len({tag for tag, _, _, _ in MIRROR}), 'duplicate mirrored tag')
        self.assertEqual(len(MIRROR), len({asset for _, asset, _, _ in MIRROR}), 'duplicate mirrored asset')
        current = set(re.findall(r'data-release-tag="([^"]+)"', SITE))
        self.assertEqual(len(current), 25, 'the site no longer names one release per app')
        self.assertGreaterEqual(len(VERIFIED_ASSETS), 10, 'the live verifier pins fewer assets than expected')
        mirrored_tags = {tag for tag, _, _, _ in MIRROR}
        for tag, asset, size, digest in MIRROR:
            self.assertGreater(int(size), 0, tag)
            self.assertRegex(digest, r'^[0-9a-f]{64}$', tag)
            self.assertTrue(tag in current or asset in VERIFIED_ASSETS,
                            f'{tag} is neither the current release of an app nor a byte-checked historical pin')
        # Secret Message and Speech Recognition are deliberately direct-to-GitHub; every other current app keeps its APK mirror.
        direct_github = {'secret-message-v1.3.0', 'rp-speech-recognition-engine-v0.10'}
        self.assertEqual(current - direct_github, mirrored_tags)
        self.assertIn('releases/download/secret-message-v1.3.0/Secret-Message-v1.3.0.apk', SITE)
        self.assertIn("current_names.discard('Secret-Message-v1.3.0.apk')", VERIFIER)
        # Every asset the live verifier fetches from the Pages mirror must actually be mirrored;
        # a stale current pin here is what 404ed the 24 December 2026 deploy (Smart-Gallery-v0.10).
        verifier_current = set(re.findall(r"current_names\.add\('([^']+\.apk)'\)", VERIFIER))
        mirrored_assets = {asset for _, asset, _, _ in MIRROR}
        self.assertLessEqual(verifier_current, mirrored_assets)
        self.assertGreaterEqual(len(verifier_current), 10, 'the live verifier pins fewer current mirrors than expected')
        self.assertIn("if name not in current_names:", VERIFIER)
        self.assertIn("validate_apk(data, pin['bytes'], pin['apk_sha256'])", VERIFIER)

    def test_duplicate_zip_mirrors_are_forbidden(self):
        self.assertNotIn('zipfile', PAGES)
        self.assertNotIn('ZIP_STORED', PAGES)
        site_html = '\n'.join(path.read_text() for path in (ROOT / 'site').rglob('*.html'))
        self.assertNotRegex(site_html, r'apks/[^"\']+\.zip')
        self.assertNotIn('btn-zip', site_html)
        self.assertFalse(list((ROOT / 'site/apks').glob('*.zip')), 'an APK ZIP mirror is checked into the site')
        self.assertNotIn('validate_zip', VERIFIER)
        self.assertNotRegex(VERIFIER, r"apks/[^\n']+\.zip")
        self.assertIn('assert not list(out_dir.glob("*.zip"))', PAGES)
        self.assertIn('APK ZIP mirrors are forbidden', (ROOT / 'docs/github-release-rules.md').read_text())
        self.assertIn('Never create a duplicate APK ZIP mirror', (ROOT / 'PUBLISHING.md').read_text())

    def test_presence_checks_match_the_apk_list_exactly(self):
        checked = re.findall(r'test -s site/apks/(\S+)', PAGES)
        expected = [asset for _, asset, _, _ in MIRROR]
        self.assertEqual(sorted(checked), sorted(expected), 'the presence checks drifted from RELEASES')
        self.assertTrue(all(name.endswith('.apk') for name in checked))
        for tag, asset, size, digest in MIRROR:
            self.assertEqual(PAGES.count(f'("{tag}", "{asset}", {size}, "{digest}")'), 1, tag)

    def test_apk_bytes_stay_inside_the_pages_budget(self):
        budget = int(re.search(r'APK_BUDGET = ([\d_]+)', PAGES).group(1).replace('_', ''))
        self.assertLess(budget, 1_000_000_000, 'the Pages upload limit is 1 GB')
        mirrored = sum(int(size) for _, _, size, _ in MIRROR)
        self.assertLessEqual(mirrored, budget,
                             f'{mirrored:,} B exceeds the {budget:,} B APK mirror budget; prune an older mirror')
