"""Static guardrails alongside the Kotlin transport-policy tests; not physical call evidence."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'

class DirectCallRecoveryPolicy(unittest.TestCase):
    def test_recovery_is_initial_only_bounded_and_does_not_change_audio_route(self):
        policy = (SRC / 'InitialMediaTransport.kt').read_text()
        self.assertIn('waiting = generation', policy)
        self.assertIn('Action.Wait(generation)', policy)
        self.assertIn('const val GRACE_MS = 8_000L', policy)
        self.assertIn('if (waiting != token) return false', policy)
        self.assertIn('terminal?.let { return Action.Stop(it) }', policy)
        self.assertNotIn('hasConnected', policy)
        for name in ('VoiceMediaPeer.kt', 'VideoMediaPeer.kt'):
            source = (SRC / name).read_text()
            self.assertIn('InitialMediaTransport()', source)
            self.assertIn('transport.expired(action.token)', source)
            self.assertIn('pendingGrace?.cancel(false)', source)
            # Disposing native media must never be silently cancelled by executor shutdown.
            self.assertNotIn('setExecuteExistingDelayedTasksAfterShutdownPolicy(false)', source)
            self.assertIn('worker.execute { dispose() }', source)
        video = (SRC / 'VideoMediaPeer.kt').read_text()
        self.assertIn('camera?.suspendFrames()', video)
        self.assertIn('if (!connected.get() || !permitted()) return@synchronized false', video)

    def test_distinct_voice_failure_categories_do_not_include_addresses(self):
        voice = (SRC / 'VoiceMediaPeer.kt').read_text()
        for code in ('DISCONNECTED_TIMEOUT("M08")', 'TRANSPORT_FAILED("M09")', 'TRANSPORT_CLOSED("M10")'):
            self.assertIn(code, voice)
        self.assertNotIn('candidate.sdp.toString()', voice)
        panel = (SRC / 'VoiceCallPanel.kt').read_text()
        self.assertIn('The cause is not known.', panel)
        self.assertIn('No addresses or audio are shown.', panel)

    def test_video_capture_work_is_generation_guarded_and_executor_ownership_is_explicit(self):
        coordinator = (SRC / 'VideoCallCoordinator.kt').read_text()
        for needle in ('private var mediaGeneration = 0L', 'private var startingCapture: Long? = null',
                       'captureCurrent(opened, generation)', 'mediaGeneration++',
                       'ownsCaptureExecutor', 'catch (_: RejectedExecutionException)'):
            self.assertIn(needle, coordinator)
        self.assertIn('opened.startFrontCamera()', coordinator)
        self.assertIn('opened.startAudio()', coordinator)
        # Hardware work must remain outside the coordinator monitor and off the timer thread.
        self.assertIn('val ready = synchronized(this)', coordinator)
        self.assertIn('return submitCapture {', coordinator)
        self.assertNotIn('@Synchronized fun switchCamera', coordinator)
        self.assertNotIn('@Synchronized fun turnCameraOn', coordinator)
        self.assertNotIn('@Synchronized fun turnCameraOff', coordinator)
