"""Keep the Disabler's local, read-only update handoff narrow and fail-closed."""

import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
MODULE = ROOT / "appdisabler/app/src/main"
NOTICE = MODULE / "java/com/universalrp/appdisabler/ui/AppDisablerUpdateNotice.kt"
VERSION = MODULE / "java/com/universalrp/appdisabler/data/UpdateVersionComparison.kt"
ACTIVITY = MODULE / "java/com/universalrp/appdisabler/ui/MainActivity.kt"
GRADLE = ROOT / "appdisabler/app/build.gradle.kts"
SISTER = MODULE / "java/com/universalrp/updates/SisterApps.kt"


class AppDisablerUpdateNoticeTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.notice = NOTICE.read_text(encoding="utf-8")
        cls.version = VERSION.read_text(encoding="utf-8")
        cls.activity = ACTIVITY.read_text(encoding="utf-8")
        cls.gradle = GRADLE.read_text(encoding="utf-8")
        cls.sister = SISTER.read_text(encoding="utf-8")

    def test_notice_is_installed_once_at_the_root_and_uses_device_language(self):
        self.assertEqual(self.activity.count("AppDisablerUpdateNotice(tamilFirst = taFirst)"), 1)
        self.assertIn('SisterApps.byId("appdisabler")', self.notice)
        self.assertIn('it.packageName == context.packageName', self.notice)
        self.assertIn("AppDisablerUpdateNotice(tamilFirst: Boolean)", self.notice)

    def test_version_and_release_identity_match_the_current_candidate(self):
        self.assertRegex(self.gradle, r'versionCode\s*=\s*11\b')
        self.assertRegex(self.gradle, r'versionName\s*=\s*"0\.5\.5"')
        self.assertRegex(self.sister, r'tagPrefix\s*=\s*"system-app-disabler", version = "0\.5\.5", publishedVersion = "0\.5\.5"')
        self.assertIn('System-App-Disabler-v$version.apk', self.notice)

    def test_catalog_is_bounded_and_validated_before_comparing(self):
        for required in (
            'catalog-v2.json', 'instanceFollowRedirects = false', 'responseCode == HttpURLConnection.HTTP_OK',
            'MAX_CATALOG_BYTES', 'root.getInt("schema") == 1', 'matches.size == 1',
            'entry.getString("packageName") == packageName', 'isValidVersion(version)',
            'entry.getString("releaseUrl")', 'entry.getString("url")',
            'entry.getLong("size") in 1..200_000_000L',
            'entry.getString("sha256").matches(Regex("[a-f0-9]{64}"))',
        ):
            with self.subTest(required=required):
                self.assertIn(required, self.notice)

    def test_check_is_daily_foreground_only_and_fail_silent(self):
        self.assertIn('event == Lifecycle.Event.ON_RESUME', self.notice)
        self.assertIn('"last_attempt"', self.notice)
        self.assertIn('now - lastAttempt < CHECK_INTERVAL_MS', self.notice)
        self.assertIn('24L * 60 * 60 * 1000', self.notice)
        self.assertIn('catch (_: Exception)', self.notice)
        self.assertNotIn('DownloadManager', self.notice)
        self.assertNotIn('ACTION_INSTALL_PACKAGE', self.notice)
        self.assertIn('does not download or install APKs', self.notice)

    def test_update_comparison_handles_large_segments_without_integer_overflow(self):
        self.assertIn('left.length.compareTo(right.length)', self.version)
        self.assertIn('value.length > 64', self.version)
        self.assertNotRegex(self.version, r'toInt\s*\(')


if __name__ == "__main__":
    unittest.main()
