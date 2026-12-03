"""Source contracts for the unreleased calculator-mode candidate, not a security audit."""
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
APP = ROOT / 'secretmessage/wifi-test/app'
KOTLIN = APP / 'src/main/java/com/rpideas/secretmessage/wifitest'
ANDROID = '{http://schemas.android.com/apk/res/android}'

class CalculatorPresentation(unittest.TestCase):
    def test_app_info_is_calculator_but_launcher_has_both_modes(self):
        app = ET.parse(APP/'src/main/AndroidManifest.xml').getroot().find('application')
        self.assertEqual(app.get(ANDROID+'label'), '${appLabel}')
        self.assertEqual(app.get(ANDROID+'icon'), '@drawable/ic_calculator')
        aliases = {x.get(ANDROID+'name').rsplit('.', 1)[-1]: x for x in app.findall('activity-alias')}
        self.assertEqual(aliases['SecretMessageLauncher'].get(ANDROID+'label'), '${normalLauncherLabel}')
        self.assertEqual(aliases['CalculatorLauncher'].get(ANDROID+'label'), 'Calculator')
        self.assertEqual(aliases['CalculatorLauncher'].get(ANDROID+'enabled'), 'false')
        build = (APP/'build.gradle.kts').read_text()
        self.assertIn('manifestPlaceholders["appLabel"] = "Calculator"', build)
        self.assertIn('manifestPlaceholders["normalLauncherLabel"] = "Secret Message"', build)

    def test_mode_changes_refresh_existing_notifications_without_channel_reset(self):
        activity = (KOTLIN/'WifiTestActivity.kt').read_text()
        self.assertIn('NotificationAppearance.refresh(this)', activity)
        self.assertIn('updateTaskAppearance()', activity)
        self.assertIn('if (calculatorEnabled && calculatorLocked)', activity)
        service = (KOTLIN/'ChatConnectionService.kt').read_text()
        rings = (KOTLIN/'Rings.kt').read_text()
        for source in (service, rings):
            self.assertIn('NotificationAppearance.discreet(context)', source)
            self.assertIn('NotificationAppearance.title(context)', source)
            self.assertIn('manager.createNotificationChannel(channel)', source)
            self.assertNotIn('deleteNotificationChannel', source)
        self.assertIn('if (discreet) tr("Background connection active") else tr(text)', service)
        self.assertIn('if (discreet) tr("Tap to open")', rings)
        self.assertIn('.setOnlyAlertOnce(true)', rings)

    def test_screenshot_exception_is_debug_emulator_only(self):
        activity = (KOTLIN/'WifiTestActivity.kt').read_text()
        self.assertIn('BuildConfig.DEBUG &&', activity)
        self.assertIn('Build.HARDWARE in setOf("ranchu", "goldfish")', activity)
        self.assertIn('com.rpideas.secretmessage.TEST_SCREENSHOTS', activity)
        self.assertIn('window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)', activity)
        self.assertIn('ScreenshotPolicy.secure(', activity)
        self.assertIn('secure || !screenForeground || (calculatorEnabled && calculatorLocked) || appLock.locked', activity)
        policy = (KOTLIN/'ScreenshotSettings.kt').read_text()
        self.assertIn('.getBoolean(ALLOW, false)', policy)
        self.assertIn('!foreground || locked || (!allowed && !syntheticEmulator)', policy)
        for screen in ('ConnectScreen.kt', 'GuideScreen.kt'):
            self.assertNotIn('LanguageToggle()', (KOTLIN/screen).read_text())
        self.assertIn('LanguageToggle()', (KOTLIN/'AppSettings.kt').read_text())

    def test_scope_and_limitations_are_not_suppressed(self):
        settings = (KOTLIN/'CalculatorSettings.kt').read_text()
        self.assertIn('Android App info always says Calculator', settings)
        self.assertIn('permissions and microphone use', settings)
        self.assertIn('There is no PIN recovery', settings)
        self.assertIn('not a security audit', settings)

if __name__ == '__main__': unittest.main()
