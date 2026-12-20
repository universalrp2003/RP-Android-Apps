"""Source-level safeguards; Android and physical-TV behavior still require testing."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]

class MemoryReportingTest(unittest.TestCase):
    def test_memory_change_can_be_negative_and_web_does_not_claim_freed_ram(self):
        memory = (ROOT / 'app/src/main/java/com/universalrp/tvguard/memory/MemoryTrimmer.kt').read_text()
        hub = (ROOT / 'app/src/main/java/com/universalrp/tvguard/web/LocalWebTransferServer.kt').read_text()
        self.assertIn('availableMemoryChangeMb(beforeAvailMb, afterAvailMb)', memory)
        self.assertNotIn('(afterAvailMb - beforeAvailMb).coerceAtLeast(0)', memory)
        self.assertIn('available RAM changed by', hub)
        self.assertNotIn('RAM Boosted! Freed', hub)

    def test_latest_public_baseline_and_permission_delta_are_required(self):
        root = ROOT.parent
        workflow = (root / '.github/workflows/tvguard-candidate.yml').read_text()
        verifier = (ROOT / 'tools/verify_signed_artifacts.sh').read_text()
        smoke = (ROOT / 'tools/signed_candidate_smoke.sh').read_text()
        self.assertIn('tvguard-v1.5.11', workflow)
        self.assertIn('public-1511-badging.txt', verifier)
        self.assertIn('EVIDENCE-REQUIRED: (yes|no)', verifier)
        self.assertIn('require device evidence before publication', verifier)
        self.assertIn('require physical-device', (root / 'docs/tvguard-home-controls-candidate.md').read_text())
        self.assertIn('adb install "$public1511"', smoke)
        self.assertIn('Android-TV-Guard-1.5.12-signed-candidate.apk', smoke)

if __name__ == '__main__':
    unittest.main()
