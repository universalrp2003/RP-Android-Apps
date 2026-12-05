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
        # The language key moved off the toolbar and onto the bottom key row, between ?123 and the
        # comma, so the toolbar no longer carries an EN/தமிழ் button.
        self.assertNotIn('button(tamil ? "தமிழ்" : "EN"', controller)
        self.assertNotIn('showInputMethodPicker()', controller)
        self.assertIn('InternalKeyboardEditor', editor)
        self.assertIn('controller.onDestroy()', editor)
        self.assertIn('AndroidView(modifier = modifier.fillMaxWidth()', editor)
        self.assertIn('EmbeddedTamilanKeyboard(', deck)
        self.assertNotIn('showSoftInput(', editor)

class KeyboardLayoutTest(unittest.TestCase):
    """The owner's layout corrections, pinned so a refactor cannot quietly undo them."""

    def setUp(self):
        self.source = (ROOT / 'tamilkeyboard/app/src/main/java/com/universalrp/tamilkeyboard/'
                              'KeyboardService.java').read_text()
        self.embedded = (P / 'src/main/java/com/universalrp/tamilkeyboard/'
                            'EmbeddedKeyboardController.java').read_text()

    def test_keyboard_has_no_side_margins(self):
        # "The key board both left and right side have noticable space expand keyboard."
        self.assertIn('root.setPadding(0, dp(3), 0, dp(bottomPaddingDp))', self.source,
                      "side padding puts a visible empty strip down both edges of the keyboard")
        self.assertNotIn('root.setPadding(dp(3), dp(3), dp(3)', self.source,
                         "the 3 dp side margins are what the owner asked to be removed")

    def test_language_key_sits_between_symbols_and_comma(self):
        # "Move EN / தமிழ் to sit between ?123 and ,".
        row = self.source.split('add(r, symbols ? "ABC" : "?123"', 1)[1]
        language = row.index('add(r, tamil ? "தமிழ்" : "EN"')
        comma = row.index('add(r, ",", .75f')
        self.assertLess(language, comma,
                        "the language key must come before the comma on the bottom row")

    def test_long_press_offers_select_all_copy_paste(self):
        for action, label in (('all', 'Select all'), ('copy', 'Copy'), ('paste', 'Paste')):
            self.assertIn(f'"{label}"', self.source,
                          f"the long-press menu must offer {label}")
        self.assertIn('setOnLongClickListener(view -> { showTextMenu(); return true; })',
                      self.source,
                      "a long press must open the text menu")
        for fragment in ('showTextMenu', 'runClipboardAction'):
            self.assertIn(fragment, self.embedded,
                          "the embedded copy must carry the long-press menu too")

    def test_embedded_switch_icons_are_small(self):
        controls = (ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/'
                           'wifitest/ChatFeatureControls.kt').read_text()
        # "Reduce size of file attach call voice on of symbol to small."
        self.assertIn('modifier = Modifier.size(15.dp)', controls,
                      "the feature icons must be drawn small, not at the Material default")
        self.assertIn('scale(0.62f)', controls,
                      "the switches must be visibly smaller than a stock Material switch")

    def test_peer_name_gets_its_own_row(self):
        screen = (P / 'src/main/java/com/rpideas/secretmessage/preview/ui/ChatScreen.kt').read_text()
        header = screen.split('private fun PreviewHeader(', 1)[1].split('private fun LocalOnlyNotice', 1)[0]
        body = header.split('headerTitle: String) {', 1)[1]
        self.assertIn('Column(Modifier.fillMaxWidth())', body,
                      "the header must be a column so the name is not squeezed by the controls")
        # Row one holds the avatar and the name; the controls belong in the row below it.
        first_row = body.split('// Row two', 1)[0]
        self.assertIn('Modifier.size(36.dp)', first_row,
                      "the name row must hold the avatar and the name")
        self.assertNotIn('headerActions()', first_row,
                         "the controls must not share the name's row")
        self.assertIn('Modifier\n                    .weight(1f)\n                    .padding(start = 10.dp)',
                      first_row,
                      "the name takes all the width the avatar leaves")


if __name__ == '__main__': unittest.main()
