"""Static contracts for the GitHub Pages APK mirror set.

Pages publishes one verified APK per retained release. APK ZIP duplicates are not
published; source-code archives and the reviewed Oor gallery archive are separate assets.
"""
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[2]
PAGES = (ROOT / '.github/workflows/pages.yml').read_text()
VERIFIER = (ROOT / 'tools/verify_live_three_releases.py').read_text()
SITE = (ROOT / 'site/index.html').read_text()

MIRROR = re.findall(r'\("([^"]+)", "([^"]+)", (\d+), "([0-9a-f]{64})"\)', PAGES)
VERIFIED_ASSETS = set(re.findall(r"\('([\w.\-]+\.apk)',\s*(?:json\.loads|store|health)", VERIFIER))


class SiteMirrorBudgetTest(unittest.TestCase):
    def test_deployment_window_leaves_time_for_strict_live_checks(self):
        deploy = PAGES.split('\n  deploy:\n', 1)[1]
        job_minutes = int(re.search(r'timeout-minutes: (\d+)', deploy).group(1))
        action_ms = int(re.search(r'uses: actions/deploy-pages@v5\s+with:\s+timeout: (\d+)', deploy).group(1))
        self.assertEqual(action_ms, 600_000)
        self.assertGreaterEqual(job_minutes * 60_000 - action_ms, 600_000)
        self.assertIn('run: python3 tools/verify_live_three_releases.py', deploy)
        self.assertNotIn('continue-on-error:', deploy)

    def test_mirror_set_is_current_releases_plus_byte_checked_history(self):
        self.assertGreaterEqual(len(MIRROR), 17)
        self.assertEqual(len(MIRROR), len({tag for tag, _, _, _ in MIRROR}), 'duplicate mirrored tag')
        self.assertEqual(len(MIRROR), len({asset for _, asset, _, _ in MIRROR}), 'duplicate mirrored asset')
        current = set(re.findall(r'data-release-tag="([^"]+)"', SITE))
        self.assertEqual(len(current), 21, 'the site no longer names one release per app')
        self.assertGreaterEqual(len(VERIFIED_ASSETS), 10, 'the live verifier pins fewer assets than expected')
        mirrored_tags = {tag for tag, _, _, _ in MIRROR}
        for tag, asset, size, digest in MIRROR:
            self.assertGreater(int(size), 0, tag)
            self.assertRegex(digest, r'^[0-9a-f]{64}$', tag)
            self.assertTrue(tag in current or asset in VERIFIED_ASSETS,
                            f'{tag} is neither the current release of an app nor a byte-checked historical pin')
        # Secret Message remains linked directly to GitHub; the other current releases are mirrored.
        direct_github = {'secret-message-v1.2.0'}
        self.assertEqual(current - direct_github, mirrored_tags)
        self.assertIn('releases/download/secret-message-v1.2.0/Secret-Message-v1.2.0.apk', SITE)
        self.assertIn("current_names.discard('Secret-Message-v1.2.0.apk')", VERIFIER)
        self.assertIn("if name not in current_names:", VERIFIER)
        self.assertIn("validate_apk(data, pin['bytes'], pin['apk_sha256'])", VERIFIER)

    def test_presence_checks_match_apk_mirror_list_exactly(self):
        checked = re.findall(r'test -s site/apks/(\S+)', PAGES)
        expected = [asset for _, asset, _, _ in MIRROR]
        self.assertEqual(sorted(checked), sorted(expected), 'the APK presence checks drifted from RELEASES')
        for tag, asset, size, digest in MIRROR:
            self.assertEqual(PAGES.count(f'("{tag}", "{asset}", {size}, "{digest}")'), 1, tag)

    def test_apk_mirror_budget_counts_only_apks(self):
        budget = int(re.search(r'APK_BUDGET = ([\d_]+)', PAGES).group(1).replace('_', ''))
        self.assertLess(budget, 1_000_000_000, 'the Pages upload limit is 1 GB')
        mirrored = sum(int(size) for _, _, size, _ in MIRROR)
        self.assertLessEqual(mirrored, budget,
                             f'{mirrored:,} B exceeds the {budget:,} B APK budget; prune an older mirror')
        self.assertNotIn('zipfile', PAGES)
        self.assertNotIn('.zip', PAGES)

    def test_apk_zip_alternatives_are_gone_but_source_and_gallery_archives_remain(self):
        self.assertNotRegex(SITE, r'href="apks/[^" ]+\.zip"')
        self.assertIn('Source ZIP · முழுத் தொகுப்பு', SITE)
        self.assertIn('oor-arivippu-1.1.15-redacted-screenshots.zip', (ROOT / 'site/oor-arivippu-guide.html').read_text())
        self.assertIn('validate_apk(get_bounded(image[\'website\']', VERIFIER)
        self.assertNotIn('validate_zip', VERIFIER)
