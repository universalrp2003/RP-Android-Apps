"""Source guardrails; handovers and keyboard layout also require real-phone testing."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
PRODUCT = ROOT / 'secretmessage/product'
WIFI = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'

class NetworkKeyboardGuardrails(unittest.TestCase):
    def test_internal_keyboard_starts_hidden_and_back_closes_it(self):
        deck = (PRODUCT / 'src/main/java/com/rpideas/secretmessage/preview/ui/CustomInputDeck.kt').read_text()
        keyboard = (PRODUCT / 'src/main/java/com/rpideas/secretmessage/preview/ui/EmbeddedTamilanKeyboard.kt').read_text()
        controller = (PRODUCT / 'src/main/java/com/universalrp/tamilkeyboard/EmbeddedKeyboardController.java').read_text()
        self.assertIn('mutableStateOf(false)', deck)
        self.assertIn('BackHandler(enabled = deckVisible) { deckVisible = false }', deck)
        self.assertIn('deckVisible = true', deck)
        self.assertIn('Modifier.height(0.dp).clearAndSetSemantics', deck)
        self.assertIn('if (visible && lifecycle.currentState.isAtLeast', keyboard)
        self.assertIn('KeyboardPreferences.index(prefs, "theme", KeyboardThemes.NAMES.length, 1)', controller)
        self.assertIn('KeyboardPreferences.get(this), "theme", names.length, 1)', controller)

    def test_handover_does_not_reuse_stale_media_or_log_addresses(self):
        doorbell = (WIFI / 'Doorbell.kt').read_text()
        media = (WIFI / 'VoiceMediaPeer.kt').read_text()
        coordinator = (WIFI / 'VoiceCallCoordinator.kt').read_text()
        self.assertIn('onLinkPropertiesChanged', doorbell)
        self.assertIn('connectionPool.evictAll()', doorbell)
        self.assertIn('onLost(network: Network)', doorbell)
        self.assertIn('onLinkPropertiesChanged', media)
        self.assertIn('unregisterNetworkCallback(callback)', media)
        self.assertIn('fail(networkChanged = true)', media)
        self.assertIn('Network changed. Start a new voice call.', coordinator)
        self.assertNotIn('networkAddressSignature(properties).toString()', media + doorbell)
