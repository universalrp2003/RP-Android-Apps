"""SMS Guard's external Android speech path: source contracts, not runtime evidence."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
APP = ROOT / 'smsguard/src/main/java/com/universalrp/smsguard'


class VoiceEngineMigration(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.announcer = (APP / 'service/SmsVoiceAnnouncer.kt').read_text()
        cls.ui = (APP / 'ui/ControlsTab.kt').read_text()
        cls.vm = (APP / 'ui/MainViewModel.kt').read_text()
        cls.gradle = (ROOT / 'smsguard/build.gradle.kts').read_text()

    def test_builtin_engine_is_not_in_build_or_runtime(self):
        self.assertNotIn('sherpa-onnx', self.gradle.lower())
        self.assertNotIn('SherpaOnnx', self.announcer)
        self.assertNotIn('maybeAutoDownloadRecommendedVoices', self.vm)
        self.assertNotIn('SherpaVoiceManager', self.vm)

    def test_voice_selection_only_accepts_reported_offline_language(self):
        block = self.announcer.split('private fun speakViaSystemTtsBlocking(', 1)[1]
        self.assertIn('v.locale.language.equals(targetLocale.language, ignoreCase = true)', block)
        self.assertIn('!v.isNetworkConnectionRequired', block)
        self.assertIn('engine.voice?.isNetworkConnectionRequired != false', block)
        self.assertIn('AnnouncementOutcome.NO_VOICE', block)
        self.assertLess(block.index('engine.voice?.isNetworkConnectionRequired != false'), block.index('engine.speak('))

    def test_test_samples_use_explicit_language_and_not_user_messages(self):
        self.assertIn('vm.testVoiceSample(true)', self.ui)
        self.assertIn('vm.testVoiceSample(false)', self.ui)
        self.assertIn('sampleTamil ?: resolveTargetTamilFlag', self.announcer)
        sample = self.vm.split('fun testVoiceSample(', 1)[1].split('fun stopVoiceNow()', 1)[0]
        self.assertIn('sampleTamil = tamil', sample)
        self.assertNotIn('SmsRepository', sample)

    def test_old_voices_are_deleted_only_on_confirmation(self):
        self.assertIn('if (confirmDelete)', self.ui)
        self.assertIn('vm.deleteLegacyVoices()', self.ui)
        self.assertIn('dismissButton', self.ui)
        deletion = self.vm.split('fun deleteLegacyVoices()', 1)[1].split('fun testVoiceSample(', 1)[0]
        self.assertIn('java.io.File(ctx.filesDir, "tts_voices")', deletion)
        self.assertIn('Files.walkFileTree(root', deletion)
        self.assertNotIn('FOLLOW_LINKS', deletion.replace('NOFOLLOW_LINKS', ''))
        self.assertNotIn('deleteLegacyVoices()', self.vm.split('init {', 1)[1].split('fun deleteLegacyVoices()', 1)[0])

    def test_settings_rebind_is_serialized_with_announcements(self):
        refresh = self.announcer.split('fun refreshSystemEngine(', 1)[1].split('private fun speechAudioAttributes()', 1)[0]
        self.assertIn('speechWorker.execute', refresh)
        self.assertIn('engineGeneration++', refresh)
        self.assertIn('ensureInitialized(appCtx)', refresh)
        self.assertIn('vm.refreshSystemVoiceEngine()', self.ui)


if __name__ == '__main__':
    unittest.main()
