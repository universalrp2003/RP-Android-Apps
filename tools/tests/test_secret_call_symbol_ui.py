"""Guard icon-only call controls without weakening consent and receive warnings."""
from pathlib import Path
import unittest

JAVA = Path(__file__).resolve().parents[2] / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'

class CallSymbolUi(unittest.TestCase):
    def test_call_controls_have_icons_and_accessible_descriptions(self):
        panel = (JAVA / 'VoiceCallPanel.kt').read_text()
        call = panel.split('Dialog(onDismissRequest = { showCall = false })', 1)[1].split('    if (showCallDetails)', 1)[0]
        for icon in ('CallEnd', 'MicOff', 'Mic', 'VolumeUp', 'Close', 'Info'):
            self.assertIn('Icons.Default.' + icon, call)
        self.assertIn('request(Request.ACCEPT)', call)
        self.assertNotIn('request(Request.START)', call)  # chat icon starts the call directly
        header = panel.split('IconButton(onClick = {\n        showCall = true', 1)[1].split('val issue =', 1)[0]
        self.assertIn('VoiceHandshake.Phase.IDLE, VoiceHandshake.Phase.ENDED', header)
        self.assertIn('request(Request.START)', header)
        self.assertNotIn('request(Request.ACCEPT)', header)
        self.assertIn('holder?.hangup()', call)
        self.assertIn('holder?.mute(!state.muted)', call)
        self.assertIn('holder?.setSpeaker(next)', call)
        # The only visible text is the requested peer-loudspeaker privacy warning.
        self.assertEqual(1, call.count('Text('))
        self.assertIn('The other phone has requested loudspeaker.', call)
        self.assertIn('contentDescription = label', panel)
        self.assertIn('contentDescription = status', call)
        self.assertIn('An ongoing call may use the microphone in the background', panel)
        self.assertIn('Direct calls: Cloudflare and Google STUN may see IP addresses', panel)
        self.assertIn('text = { Text(issue) }', panel)  # failures must remain understandable

    def test_attachment_entry_is_plus_but_consent_remains(self):
        # The "+" moved at the owner's request: it is no longer a toggle above the messages but the
        # bottom-right button of the composer, and the microphone lives inside it.
        plus = (JAVA / 'ComposerPlus.kt').read_text()
        self.assertIn('fun ComposerPlus', plus)
        self.assertIn('"+"', plus)
        self.assertIn('onChooseFile', plus)
        # Voice is offered from the same menu, and the recorder itself is unchanged.
        self.assertIn('VoiceNotePanel(session, controller)', plus)
        panel = (JAVA / 'AttachmentPanel.kt').read_text()
        self.assertNotIn('Icons.Default.Add', panel)
        # 1.1.0 changed *when* consent is asked: the switch above the chat is the standing
        # permission, so an offer from the verified peer is accepted automatically, and the panel
        # says so instead of asking per message.
        self.assertIn('Receiving automatically because transfers are on', panel)
        self.assertIn('controller.accept()', panel)
        self.assertIn('controller.decline()', panel)

if __name__ == '__main__':
    unittest.main()
