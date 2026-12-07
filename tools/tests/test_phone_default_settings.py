"""Source contracts only; Android runtime and notification delivery still need device tests."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
APP = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'

class PhoneDefaults(unittest.TestCase):
    def test_preferences_keep_explicit_values_and_scope_defaults_to_brand(self):
        restart = (APP / 'AppSwitches.kt').read_text()
        capture = (APP / 'ScreenshotSettings.kt').read_text()
        self.assertIn('brand == "Phone to Phone"', restart)
        self.assertIn('prefs.getBoolean(STOP_ON_RESTART_ON, defaultRestart(BuildConfig.APP_BRAND))', restart)
        self.assertIn('brand == "Phone to Phone"', capture)
        self.assertIn('prefs.getBoolean(ALLOW, defaultAllowed(BuildConfig.APP_BRAND))', capture)
        self.assertIn('!foreground || locked', capture)

    def test_update_is_phone_only_foreground_rate_limited_and_marks_only_after_notify(self):
        update = (APP / 'SelfUpdate.kt').read_text()
        activity = (APP / 'WifiTestActivity.kt').read_text()
        self.assertIn('BuildConfig.APP_BRAND != "Phone to Phone" || AppSwitches.frozen(app)', update)
        self.assertIn('CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000', update)
        self.assertIn('Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission', update)
        self.assertIn('if (announce(app, latest)) prefs.edit().putString(KEY_ANNOUNCED, latest.version).apply()', update)
        self.assertIn('override fun onResume()', activity)
        self.assertIn('SelfUpdate.checkInBackground(this)', activity.split('override fun onResume()', 1)[1].split('override fun onPause()', 1)[0])
