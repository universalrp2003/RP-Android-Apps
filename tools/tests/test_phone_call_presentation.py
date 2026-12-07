"""Guard the call presentation without changing the physically validated audio route."""
import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
SRC = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'


class PhoneCallPresentationTest(unittest.TestCase):
    def test_compact_controls_include_auto_download_and_existing_switches(self):
        controls = (SRC / 'ChatFeatureControls.kt').read_text()
        section = controls.split('internal fun ChatFeatureControls', 1)[1].split('private fun FeatureSwitch', 1)[0]
        for icon in ('AttachFile', 'Call', 'VolumeUp', 'Download', 'PhotoCamera'):
            self.assertIn('Icons.Default.' + icon, section)
        self.assertIn('File and voice message transfers', section)
        self.assertNotIn('Text(tr("Auto-download files"))', section)

    def test_call_windows_are_full_width_and_video_has_size_toggle(self):
        voice = (SRC / 'VoiceCallPanel.kt').read_text()
        video = (SRC / 'VideoCallPanel.kt').read_text()
        self.assertIn('DialogProperties(usePlatformDefaultWidth = false)', voice)
        self.assertIn('DialogProperties(usePlatformDefaultWidth = false)', video)
        self.assertIn('Text(status, color = Color.White', voice)
        self.assertIn('expandedVideo = !expandedVideo', video)
        self.assertIn('Icons.Default.FullscreenExit', video)
        self.assertIn('Icons.Default.Fullscreen', video)

    def test_wake_flag_is_scoped_to_resumed_active_dialog(self):
        video = (SRC / 'VideoCallPanel.kt').read_text()
        self.assertIn('KeepVideoScreenAwake(active)', video)
        scope = video.split('private fun KeepVideoScreenAwake', 1)[1]
        self.assertIn('Lifecycle.State.RESUMED', scope)
        self.assertIn('FLAG_KEEP_SCREEN_ON', scope)
        self.assertIn('lifecycle.removeObserver(observer)', scope)
        self.assertIn('window?.clearFlags', scope)
        self.assertNotIn('SYSTEM_ALERT_WINDOW', video)


if __name__ == '__main__':
    unittest.main()
