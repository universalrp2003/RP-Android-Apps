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
        self.assertIn('button(KeyLayoutPolicy.DRAW_KEY_LABEL', controller)
        # The language key lives on the bottom key row, not the toolbar, so the toolbar carries no
        # EN/தமிழ் button. The keyboard-switch globe is back as the toolbar's first key ("you removed
        # keyboard switch globe, it need to be placed keyboard top left first place before pencil"),
        # so the picker call belongs in the controller again, ahead of the pencil.
        self.assertNotIn('button(tamil ? "தமிழ்" : "EN"', controller)
        globe = controller.index('button(KeyLayoutPolicy.IME_PICKER_LABEL, this::chooseKeyboard)')
        pencil = controller.index('button(KeyLayoutPolicy.DRAW_KEY_LABEL')
        self.assertLess(globe, pencil, "the globe must be the first toolbar key, before the pencil")
        self.assertIn('showInputMethodPicker()', controller)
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
        self.assertIn('root.setPadding(0, dp(3), 0, dp(effectiveBottomPaddingDp()))', self.source,
                      "side padding puts a visible empty strip down both edges of the keyboard")
        self.assertNotIn('root.setPadding(dp(3), dp(3), dp(3)', self.source,
                         "the 3 dp side margins are what the owner asked to be removed")

    def test_symbols_key_owns_the_left_edge_and_language_follows_it(self):
        # 7 December 2026, after using v1.8 on the phone: "Still தமிழ் /EN button and ?123 on same
        # placed i asked swap the keys place". The row is now ?123 · தமிழ் · , · space · . · ↵: the
        # symbols key takes the far-left key, the language switch sits immediately to its right, and
        # no pencil sits on the row at all.
        # The bottom row is the last row the renderer builds, after the letter rows.
        row = self.source.split('LinearLayout r = row();', 2)[2]
        row = row.split('updateSuggestions();', 1)[0]
        symbols = row.index('symbols ? "ABC" : "?123"')
        language = row.index('Button languageKey = add(r,')
        comma = row.index('add(r, ",",')
        space = row.index('add(r, "space", 5.2f')
        self.assertLess(symbols, language, "?123 leads the bottom row")
        self.assertLess(language, comma, "தமிழ் sits immediately right of ?123")
        self.assertLess(comma, space)
        self.assertNotIn('DRAW_KEY_LABEL', row, "the bottom pencil was removed: the toolbar has one")
        self.assertEqual(row.count('KeyLayoutPolicy.languageLabel(tamil)'), 1)
        policy = (ROOT / 'tamilkeyboard/app/src/main/java/com/universalrp/tamilkeyboard/'
                          'KeyLayoutPolicy.java').read_text()
        self.assertIn('{"symbols", "language", "space", "period", "enter"}', policy)
        self.assertIn('symbolsLeadsTheBottomRow', policy)
        embedded_policy = (P / 'src/main/java/com/universalrp/tamilkeyboard/KeyLayoutPolicy.java').read_text()
        self.assertEqual(policy, embedded_policy,
                         "the embedded copy must use the same pinned key order")

    def test_pad_key_and_globe_share_the_toolbar(self):
        """One draw-pad glyph must not mean two different things, and the globe is back first."""
        self.assertEqual(self.source.count('KeyLayoutPolicy.DRAW_KEY_LABEL'), 1,
                         "the pencil is drawn once, on the toolbar; the bottom row has none")
        # 6 December 2026: "you removed keyboard switch globe, it need to be placed keyboard top
        # left first place before pencil" — the picker is a toolbar key again, ahead of the pencil.
        self.assertIn('button(KeyLayoutPolicy.IME_PICKER_LABEL, this::chooseKeyboard)', self.source)
        self.assertIn('manager.showInputMethodPicker()', self.source)
        globe = self.source.index('KeyLayoutPolicy.IME_PICKER_LABEL, this::chooseKeyboard')
        pencil = self.source.index('Button draw = button(KeyLayoutPolicy.DRAW_KEY_LABEL')
        self.assertLess(globe, pencil, "the globe must come before the pencil")
        # The setup app still offers "Choose keyboard" — that is Android's own settings page, not
        # a toolbar key inside the keyboard.
        self.assertIn('showInputMethodPicker', (ROOT / 'tamilkeyboard/app/src/main/java/'
                                                'com/universalrp/tamilkeyboard/SetupActivity.java').read_text())

    def test_pad_offers_paste_beside_send_and_keys_at_the_left(self):
        """7 December 2026: "move globe and keyboard switch to full left", "near send also give paste
        button so it will paste instead if not working send"."""
        pad = self.source.split('private void renderDrawPad() {', 1)[1].split('private void chooseKeyboard()', 1)[0]
        paste = pad.index('Button paste = button("Paste"')
        send = pad.index('Button send = button("Send"')
        self.assertLess(send, paste, "Paste sits beside Send")
        self.assertIn('this::pasteDrawing', pad)
        # The two keyboard keys come before the title, at the very left of the pad's header.
        back = pad.index('Button backToKeys = button("⌨"')
        globe = pad.index('switchKeyboard = button(KeyLayoutPolicy.IME_PICKER_LABEL')
        title = pad.index('palette.setContentDescription("Drawing tools")')
        self.assertLess(back, globe)
        self.assertLess(globe, title, "the keys move ahead of the title to the left edge")
        self.assertIn('Drawing copied — paste it in ', self.source)

    def test_draw_pad_panel_uses_three_quarters_of_the_screen(self):
        # 8 December 2026: "drawing size is very small ... show at 75% screen size". Keep the
        # sizing policy in one tested place and reserve the controls inside that same panel.
        sizing = (ROOT / 'tamilkeyboard/app/src/main/java/com/universalrp/tamilkeyboard/'
                          'KeyboardSizing.java').read_text()
        self.assertIn('DRAW_PAD_SCREEN_FRACTION = .75f', sizing)
        self.assertIn('drawPadPanelHeight(int screenHeightPx)', sizing)
        self.assertIn('drawPadHeight(int panelHeightPx, int chromeHeightPx)', sizing)
        pad = self.source.split('private void renderDrawPad() {', 1)[1].split('private void chooseKeyboard()', 1)[0]
        self.assertIn('KeyboardSizing.drawPadPanelHeight(', pad)
        self.assertIn('getResources().getDisplayMetrics().heightPixels', pad)
        self.assertIn('KeyboardSizing.drawPadHeight(panelHeight, chromeHeight)', pad)
        self.assertNotIn('dp(keyHeight) * (landscape ? 2 : 4)', pad,
                         'the old keyboard-row-sized paper must not come back')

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


class DrawingDeckLayoutTest(unittest.TestCase):
    """The owner's second round of pad changes, pinned so they cannot creep back."""

    def setUp(self):
        self.deck = (P / 'src/main/java/com/rpideas/secretmessage/preview/ui/'
                          'CustomInputDeck.kt').read_text()

    def test_line_width_slider_is_gone(self):
        # "remove line size slide set default to 2"
        self.assertNotIn('Slider(', self.deck, "the line-width slider must not come back")
        self.assertNotIn('t("Line {0}"', self.deck, "the slider's label must go with it")
        self.assertIn('val lineWidthDp = DEFAULT_LINE_WIDTH_DP', self.deck,
                      "the pen must be one fixed width")

    def test_letter_size_buttons_are_gone(self):
        # "letter default size is L ... remove s m l selection button"
        self.assertNotIn('DrawnLetterSizePreset.entries', self.deck,
                         "the S / M / L buttons must not be drawn")
        self.assertIn('val letterSizePreset = DrawnLetterSizePreset.DEFAULT', self.deck,
                      "inserted letters use the one size the app chose")
        self.assertIn('val DEFAULT = LARGE', self.deck,
                      "the default is Large, as the owner asked")
        emulator = (P / 'run-preview-on-emulator.sh').read_text()
        self.assertNotIn('wait_for content-desc "Medium letter size"', emulator,
                         "the emulator must not expect a removed selector")
        self.assertIn('find_node content-desc "$size letter size"', emulator,
                      "the emulator checks that size selectors stay absent")

    def test_tools_sit_below_the_pad(self):
        # "The draw pad move that two to bottom": Undo / Clear / Del belong under the pad.
        pad = self.deck.index('DrawingSurface(')
        tools = self.deck.index('label = t("Undo")')
        self.assertLess(pad, tools,
                        "Undo, Clear and Del must be drawn after (below) the pad")

    def test_embedded_keyboard_about_says_phone_to_phone(self):
        # "Change the key board about message now its phone to phone"
        editor = (P / 'src/main/java/com/rpideas/secretmessage/preview/ui/'
                       'EmbeddedTamilanKeyboard.kt').read_text()
        self.assertIn('Built into Phone to Phone', editor)
        self.assertNotIn('Built into Secret Message', editor,
                         "the About dialog must not carry the old brand")


class FreezeAndRestartTest(unittest.TestCase):
    """The owner's two new switches: Freeze, and Start on restart."""

    def setUp(self):
        base = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'
        self.switches = (base / 'AppSwitches.kt').read_text()
        self.freeze = (base / 'Freeze.kt').read_text()
        self.settings = (base / 'AppSettings.kt').read_text()
        self.service = (base / 'ChatConnectionService.kt').read_text()
        self.doorbell = (base / 'Doorbell.kt').read_text()
        self.session = (base / 'LanChatSession.kt').read_text()
        self.activity = (base / 'WifiTestActivity.kt').read_text()

    def test_freeze_refuses_every_outgoing_action(self):
        for action in ('SEND_MESSAGE', 'RING', 'START_CHAT', 'ANSWER_CHAT', 'RECORD_VOICE',
                       'START_CALL', 'ANSWER_CALL', 'RECEIVE_ALERT', 'RECEIVE_CALL_ALERT'):
            self.assertIn(f'{action}(true)', self.switches, f'{action} must quieten while frozen')

    def test_freeze_never_blocks_leaving_or_unfreezing(self):
        for action in ('OPEN_CHAT', 'END_CHAT', 'TURN_FREEZE_OFF'):
            self.assertIn(f'{action}(false)', self.switches, f'{action} must still work while frozen')

    def test_freeze_actually_lets_go_of_the_network(self):
        # The switch is a promise, so the release work must really be wired up.
        self.assertIn('endChat()', self.freeze)
        self.assertIn('ReadyMode.setEnabled(app, false)', self.freeze)
        self.assertIn('ChatConnectionService.stop(app)', self.freeze)
        # And it must not delete anything: freeze is quiet, not a wipe.
        self.assertNotIn('forgetPhones', self.freeze)
        self.assertNotIn('resetKey', self.freeze)

    def test_freeze_is_silent_as_well_as_quiet(self):
        # A frozen phone must not beep for someone else's message or call.
        base = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'
        self.assertIn('AppSwitches.Action.RECEIVE_ALERT', (base / 'MessageAlert.kt').read_text())
        self.assertIn('AppSwitches.Action.RECEIVE_CALL_ALERT', (base / 'VoiceIncomingAlert.kt').read_text())

    def test_a_frozen_app_stops_waking_itself(self):
        # The keep-alive tick is how the app wakes itself every few minutes; freeze must stop that
        # before the wake lock is even taken.
        self.assertIn('if (AppSwitches.frozen(context)) return', self.doorbell)

    def test_a_frozen_app_can_be_started_again_but_does_nothing(self):
        # Android may restart the sticky service; the first thing it does is check Freeze.
        head = self.service.split('override fun onStartCommand', 1)[1].split('val ready', 1)[0]
        self.assertIn('AppSwitches.frozen(this)', head)
        self.assertIn('stopSelf()', head)

    def test_the_restart_switch_is_disabled_while_frozen(self):
        self.assertIn('fun stopOnRestartAvailable(frozen: Boolean): Boolean = !frozen', self.switches)
        self.assertIn('enabled = available', self.settings)

    def test_restart_brings_the_app_back_when_asked(self):
        self.assertIn('RestartPolicy.shouldResumeAfterBoot', self.doorbell)
        self.assertIn('WifiTestActivity::class.java', self.doorbell)
        # Freeze outranks restart, in the receiver as well as in the rule.
        self.assertIn('if (!frozen) ChatConnectionService.ensureReady(app)', self.doorbell)

    def test_both_switches_are_on_the_settings_screen(self):
        self.assertIn('private fun FreezeSection(frozen: Boolean', self.settings)
        self.assertIn('private fun StartOnRestartSection(frozen: Boolean, restart: Boolean', self.settings)
        self.assertIn('FreezeSection(frozen)', self.settings)
        self.assertIn('StartOnRestartSection(frozen, restartOn)', self.settings)

    def test_turning_freeze_on_disables_the_restart_switch_at_once(self):
        # The two sections must read one piece of state; separate copies left the restart switch
        # looking usable until the settings screen was reopened.
        self.assertIn('var frozen by remember { mutableStateOf(AppSwitches.frozen(context)) }', self.settings)
        self.assertEqual(1, self.settings.count('mutableStateOf(AppSwitches.frozen(context))'))
        self.assertIn('enabled = available', self.settings)
        self.assertIn('checked = available && restart', self.settings)

    def test_freezing_leaves_the_screen(self):
        # Compose wraps the context, so a plain cast would silently skip this step.
        self.assertIn('fun activityOf(context: Context): Activity?', self.freeze)
        self.assertIn('Freeze.activityOf(context)?.let { Freeze.leaveScreen(it) }', self.settings)
        self.assertIn('moveTaskToBack(true)', self.freeze)


class ChatGoesQuietTest(unittest.TestCase):
    """The three reports about a chat that stopped working on its own."""

    def setUp(self):
        base = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'
        self.session = (base / 'LanChatSession.kt').read_text()
        self.policy = (base / 'ChatAwayPolicy.kt').read_text()
        self.alarm = (base / 'ChatAwayAlarm.kt').read_text()
        self.voice = (base / 'VoiceNotePanel.kt').read_text()
        self.home = (base / 'MessengerHome.kt').read_text()

    def test_leaving_the_app_no_longer_ends_the_chat_by_itself(self):
        # "if chat not ended and one phone clicks home it goes silent" — the three-minute away
        # timer was ending the chat in the background.
        self.assertIn('if (!endsWhenAway) ChatAwayPolicy.Decision(null, false)', self.session)
        self.assertIn('val endsWhenAway = AppSwitches.stopOnRestart(app)', self.session)

    def test_a_dead_chat_is_released_when_the_person_asks(self):
        self.assertIn('fun checkPeerLiveness', self.session)
        self.assertIn('object PeerLivenessPolicy', self.policy)
        # Silence is not evidence of death: only a positive "gone" answer may end a chat.
        self.assertIn('signal != Signal.GONE', self.policy)
        self.assertIn('Doorbell.Presence.OFFLINE -> PeerLivenessPolicy.Signal.GONE', self.session)
        self.assertIn('session.checkPeerLiveness(now)', self.alarm)
        # The alarm keeps asking while there is a chat and the switch is on.
        self.assertIn('ChatAwayAlarm.scheduleLiveness(context)', self.alarm)

    def test_an_opened_chat_clears_the_background_alert(self):
        # Do not clear the alert until a replay has been committed.
        self.assertIn('AwayInbox.pendingForPeer("${handle.peerId} ${handle.peerKey}")', self.session)
        self.assertIn('if (saved) AwayInbox.acknowledge(entry)', self.session)
        self.assertIn('AwayInboxSweeper.stop()', self.session)
        self.assertIn('ChatNotification.cancelMessages(app)', self.session)

    def test_a_slow_network_is_not_an_answer(self):
        # The liveness question can end a chat, so it must time out into "I do not know".
        self.assertIn('fun presence(inboxId: String, timeoutMillis: Long = PRESENCE_TIMEOUT_MILLIS)',
                      (ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest/Doorbell.kt').read_text())
        self.assertIn('Doorbell.presence(it, Doorbell.PRESENCE_TIMEOUT_MILLIS)', self.session)

    def test_a_silent_chat_reports_why_it_ended(self):
        self.assertIn('PEER_SILENT_NOTE', self.session)
        self.assertIn('stopped answering', self.session)

    def test_an_unreachable_phone_still_opens_something(self):
        # Both row and Chat action open the conversation even without a doorbell card.
        self.assertGreaterEqual(self.home.count('actions.requestChat(contact.deviceId)'), 2)
        self.assertNotIn('contact.card == null -> actions.explainMissingDoorbell(contact.deviceId)', self.home)
        self.assertNotIn('clickable(enabled = contact.card != null || callingYou)', self.home)

    def test_a_voice_note_is_not_lost_on_a_quick_release(self):
        self.assertIn('awaitReadyAndSend', self.voice)
        self.assertIn('READY_ATTEMPTS', self.voice)
        # A double release must not queue the same note twice.
        self.assertIn('if (sending) return', self.voice)
        # A successful send clears only its own generation, never a later recording.
        self.assertIn('capture.discardReady(draft)', self.voice)
        # And a very quick press must say so, rather than reading as a broken recorder.
        self.assertIn('"Hold to record, then release to send"', self.voice)


class Report10PresentationTest(unittest.TestCase):
    """Message #10's second half: one sound, less empty space, text in a drop-down."""

    def setUp(self):
        self.notif = (ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest/ChatNotification.kt').read_text()
        self.home = (ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest/MessengerHome.kt').read_text()
        self.controls = (ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest/ChatFeatureControls.kt').read_text()
        self.chat = (ROOT / 'secretmessage/product/src/main/java/com/rpideas/secretmessage/preview/ui/ChatScreen.kt').read_text()

    def test_a_message_makes_exactly_one_sound(self):
        # "Android already gives a notification for the message, so this makes a double sound."
        # The channel is silent, the app's own tone is the sound, and it plays on every arrival.
        self.assertIn('CHANNEL_MESSAGES = "chat_messages_silent"', self.notif)
        self.assertIn("setSound(null, null)", self.notif)
        block = self.notif.split("fun showMessages(", 1)[1][:1200]
        self.assertIn("if (alert) MessageAlert.play(context)", block)
        # Played before the permission check, so a phone with notifications off still sounds.
        self.assertIn("if (alert) MessageAlert.play(context)\n        if (!allowed(context)) return", block)
        # A message must not vibrate as well as sound: vibration belongs to the call branch only.
        channel = self.notif.split("private fun ensureChannel(", 1)[1].split("runCatching { manager.createNotificationChannel", 1)[0]
        self.assertEqual(1, channel.count("enableVibration(true)"))
        self.assertGreater(channel.index("enableVibration(true)"), channel.index("if (call) {"))

    def test_the_screenshot_state_moved_into_the_switch_row(self):
        self.assertIn("Icons.Default.PhotoCamera", self.controls)
        self.assertIn("Screenshots allowed on this phone", self.controls)
        # It is the fourth item in the same Row as the three switches, not a line of its own.
        row = self.controls.split("Row(", 1)[1]
        self.assertIn("FeatureSwitch(Icons.Default.AttachFile", row)
        self.assertLess(row.index("FeatureSwitch(Icons.Default.VolumeUp"), row.index("Icons.Default.PhotoCamera"))
        self.assertNotIn('Text(tr("Screenshots allowed on this phone")', self.controls)

    def test_the_chat_has_no_wide_bands_of_empty_space(self):
        self.assertNotIn("padding(vertical = 4.dp)", self.chat)
        self.assertIn("contentPadding = PaddingValues(vertical = 2.dp)", self.chat)
        self.assertIn("Arrangement.spacedBy(6.dp)", self.chat)

    def test_the_explanations_are_behind_one_drop_down(self):
        # "Hide call window lot of text to drop down menu."
        self.assertIn('tr("How calling and status work")', self.home)
        # On a fresh install there are no remembered phones; the one line explaining calling used
        # to be hidden until one was, so the emulator walk-through could not find it.
        self.assertNotIn("if (contacts.isNotEmpty()) {", self.home,
                         "the drop-down must be there even with no remembered phones")
        self.assertIn("Icons.Outlined.ExpandMore", self.home)
        # Collapsed by default, and the sentences are still there when it opens.
        self.assertIn("var showDetails by remember { mutableStateOf(false) }", self.home)
        self.assertIn("if (showDetails) {", self.home)
        self.assertIn("A call first connects a verified chat", self.home)


if __name__ == '__main__': unittest.main()
