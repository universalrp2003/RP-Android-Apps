# Bug report #10 — five fixes (1.3.1 candidate)

Owner's report, verbatim:

> Voice message press and relese not working some time send but disappeared both phone,
> If chat not ended one phone user clicked android home button it goes silent no call are
> message nothing notified until end the chat are open the chat window,
> Still not reachable device chat window not opening cant send anything,
> I need freeze on off button if user turn on freeze it must turn off all function if the
> application it need to dead until turn off,
> Also need if freeze turned off than enable the stop on restart application button

Everything below is in `wifi-test/app` and is committed without a build, as the owner asked.
The gate ran green (912 tooling tests, `OK (skipped=1)`); the Kotlin unit tests for the new
rules are written and are compiled by CI, not here — there is no JDK or Android SDK in this
sandbox, so nothing is claimed to have compiled until the signed build runs.

## 1. Press-and-release voice note sent, then disappeared from both phones

Two independent causes, both in `VoiceNotePanel.kt`:

- **A quick release dropped the recording.** The old code sent only if the capture was already
  in `READY`. The recorder finalises its file on its own thread, so a fast press-release
  reached `stopAndSend` while the phase was still `RECORDING`, and the note was discarded with
  a generic "Recording stopped or failed." `awaitReadyAndSend` now waits up to 10 × 120 ms for
  the recorder to finish, then sends. `sending` is a latch, so a double release cannot queue the
  same note twice.
- **A successful send was never acknowledged.** The send callback compared the draft it had to
  `capture.draft()` after the capture had cleared, so the comparison was false and the panel
  kept showing the ready state. The callback now finishes the gesture unconditionally: cleared
  on success, "⚠︎ send failed" with the note still held on failure.

Also: a genuinely too-quick press now says **"Hold to record, then release to send"** instead of
reading like a fault, and recording is refused outright while Freeze is on.

## 2. Home button with a chat open: silence until the chat was opened again

The real cause was `ChatAwayPolicy`: three minutes after the chat screen was left, the chat was
ended in the background. With one chat at a time, that also blocked every new chat. The same
timer now only runs when the person switches "Start on restart" on; by default a chat stays open
as long as they want it to.

Two supporting fixes:

- A chat whose other phone is positively reported gone for three minutes is ended **only when the
  switch is on**, and the end is explained: "The other phone stopped answering, so this chat was
  ended. Start it again when it is back." Silence alone never ends a chat — `UNKNOWN`, a missing
  doorbell card and a failed question all mean "I do not know", and do not count.
- The background alert for messages that arrive while the chat is not on screen now clears
  itself when the chat is opened (`AwayInbox.clearForPeer`), instead of leaving a notification
  counting down messages the person is already reading.

## 3. "Not reachable": the chat window would not open, nothing could be sent

- A remembered phone whose doorbell card was never received used to have a **disabled** row: the
  tap did nothing at all. The row and the Chat button always act now; with no card they explain
  the invite in one shared sentence (`LanChatSession.DOORBELL_MISSING_NOTE`).
- "Not reachable now" is a presence answer, not a barrier. The row stays tappable, and the ring
  is what reports reachability.
- Starting a chat while one is already open now says so — "A chat is already open on this phone.
  End it first, then start this one." — instead of a ring that could not be answered.

## 4. Freeze: the app must be dead until it is turned off

`AppSwitches` holds the rule in one place (`blocked(frozen, action)`), so no screen can forget it:

| Frozen action | Result |
| --- | --- |
| send message, ring, start/answer chat, record voice, start/answer call | refused, with the reason |
| message tone, call ringtone, call notification (including the full-screen one) | not raised |
| keep-alive wake lock and doorbell poke | not taken |
| foreground service restart by Android | `stopSelf()`, `START_NOT_STICKY` |
| boot / package-replaced receiver | does nothing |
| read history, open a chat, end a chat, turn Freeze off | always works |

`Freeze.apply` also lets go of what is already running: it ends the open chat, turns ready mode
off, stops the connection service, silences a ring that is already sounding, and clears the
held-message notification. It deletes nothing — history, remembered phones and the identity key
all come back when Freeze is turned off.

## 5. The restart switch only becomes usable when Freeze is off

`Freeze` and **Start on restart** share one piece of state on the settings screen, so turning
Freeze on disables the restart switch immediately (`enabled = available`,
`available = AppSwitches.stopOnRestartAvailable(frozen)`), with "Turn Freeze off to use this".
Freeze outranks restart everywhere, including in the boot receiver, so a frozen app can never
bring itself back.

## Files

New: `AppSwitches.kt` (both switches and the restart/liveness rules), `Freeze.kt` (what freezing
does), `AppSwitchesTest.kt` (13 unit tests). Changed: `AppSettings.kt`, `LanChatSession.kt`,
`ChatAwayPolicy.kt`, `ChatAwayAlarm.kt`, `ChatConnectionService.kt`, `Doorbell.kt`,
`ChatNotification.kt`, `MessageAlert.kt`, `VoiceIncomingAlert.kt`, `VoiceNotePanel.kt`,
`MessengerHome.kt`, `ConnectScreen.kt`, `WifiTestActivity.kt`, `AwayInbox.kt`, `TamilText.kt`
(Tamil for every new sentence). Guardrails in `tools/tests/` pin each behaviour above.
