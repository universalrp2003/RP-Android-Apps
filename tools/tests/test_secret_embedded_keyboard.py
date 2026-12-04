"""Source drift/security checks, in addition to the Android keyboard instrumentation."""
from pathlib import Path
import subprocess
import sys
import unittest

ROOT = Path(__file__).resolve().parents[2]
P = ROOT / 'secretmessage/product'

class EmbeddedKeyboard(unittest.TestCase):
    def test_copied_keyboard_is_synchronized_with_original(self):
        subprocess.run([sys.executable, str(P / 'tools/update_embedded_keyboard.py'), '--check'], check=True, cwd=ROOT)

    def test_draw_key_replaces_ime_picker(self):
        controller = (P / 'src/main/java/com/universalrp/tamilkeyboard/EmbeddedKeyboardController.java').read_text()
        editor = (P / 'src/main/java/com/rpideas/secretmessage/preview/ui/EmbeddedTamilanKeyboard.kt').read_text()
        deck = (P / 'src/main/java/com/rpideas/secretmessage/preview/ui/CustomInputDeck.kt').read_text()
        self.assertIn('host.showDrawingPad()', controller)
        self.assertIn('button("✎"', controller)
        self.assertIn('button(tamil ? "தமிழ்" : "EN"', controller)
        self.assertNotIn('showInputMethodPicker()', controller)
        self.assertIn('InternalKeyboardEditor', editor)
        self.assertIn('controller.onDestroy()', editor)
        self.assertIn('AndroidView(modifier = modifier.fillMaxWidth()', editor)
        self.assertIn('EmbeddedTamilanKeyboard(', deck)
        self.assertNotIn('showSoftInput(', editor)

if __name__ == '__main__': unittest.main()
