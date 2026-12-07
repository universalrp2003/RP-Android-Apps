"""Video audio route setup must happen only during consented media setup and before WebRTC opens."""
import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]

class VideoAudioRouteSetupTest(unittest.TestCase):
    def test_speaker_route_is_set_before_peer_start_and_released(self):
        holder = (ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest/VideoCallHolder.kt').read_text()
        factory = holder.split('VideoCallCoordinator.MediaFactory {', 1)[1].split('}, audio, { next ->', 1)[0]
        self.assertLess(factory.index('applyVideoSpeaker(true)'), factory.index('VideoMediaPeer.start('))
        self.assertIn('if (!RingPresentation.isTelevision(app)) applyVideoSpeaker(true)', factory)
        self.assertIn('if (!next.connecting && !next.connected) applyVideoSpeaker(false)', holder)
        self.assertIn('!closed.get() && state.value.connected && applyVideoSpeaker(enabled)', holder)
        panel = (ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest/VideoCallPanel.kt').read_text()
        self.assertIn('holder?.setSpeaker(!speaker)', panel)
        self.assertIn('Audio: system routing', panel)
        self.assertIn('applyVideoSpeaker(false)', holder.split('override fun close()', 1)[1])
        coordinator = (ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest/VideoCallCoordinator.kt').read_text()
        setup = coordinator.split('private fun startMedia()', 1)[1]
        self.assertIn('!current() || !audio.held() || !allowed()', setup)

    def test_native_video_test_checks_audio_rtp_both_directions_without_claiming_playout(self):
        test = (ROOT / 'secretmessage/wifi-test/app/src/androidTest/java/com/rpideas/secretmessage/wifitest/VideoMediaIntegrationNativeTest.kt').read_text()
        self.assertIn('No audio packets sent by video peer', test)
        self.assertIn('No audio packets received by camera-less peer', test)
        self.assertIn('No return audio packets sent by camera-less peer', test)
        self.assertIn('No return audio packets received by video peer', test)
        self.assertIn('not prove audible speech or speaker routing', test)
