# Tamilan Keyboard 1.10 — test APK for the owner

**Download the ZIP (works from the phone):**

https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47748698791/artifacts/16030205690

Run page (Artifacts → `Tamilan-Keyboard-1.10-paste-signed-candidate`):

https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47748698791

## The exact file

- `Tamilan-Keyboard-v1.10.apk` — **193,776 bytes**,
  SHA-256 `0dfade77c0982159f373656e81cf58e56857f5d32a4c0961663bb2ff3aeb6da0`.
- `Tamilan-Keyboard-v1.10.sha256` and `verification.json` beside it.
- Package `com.universalrp.tamilkeyboard.experimental`, **1.10 / versionCode 20**, same signing key,
  installs straight over 1.9 — do not uninstall, do not clear data.

## The two changes you asked for

1. **⌨ and 🌐 moved to the full left of the pad's top row.** The row now starts with those two keys,
   then `✎ Draw`, and the status line takes the whole right side and can use two lines — so
   "Drawing copied — paste it in WhatsApp to send it" is never covered by a key any more.
2. **Paste is a button beside Send.** Undo · Clear · Send · **Paste**. Paste finishes the drawing into
   the message box and hands you back to the chat; if that chat cannot accept a picture it copies the
   drawing and tells you to long-press the message box and tap Paste, keeping the pad open with your
   drawing intact.

Nothing else changed: bottom row is still **?123 · தமிழ் · , · space · . · ↵**, one pencil at the top,
WhatsApp still gets the copy-and-paste route (no keyboard can insert a picture into one WhatsApp chat).

## What to try

1. Open the pad: the keys are at the far left, the text on the right is fully readable.
2. Draw → **Paste** in WhatsApp → expect "This app cannot take the picture directly — it is copied,
   long-press the message box and tap Paste" (the pad stays, drawing kept), or the picture lands in
   the box if the app accepts it.
3. Draw → **Send** in WhatsApp → the copy message, as in 1.9; Play Store → **Send** → Android's chooser.

## What CI proved about this exact file

- Unit tests (46) + lint; Phone to Phone's embedded copy matches.
- Signed 1.10 / 20, same certificate, **no new Android permission**.
- Android 8.1 and Android 15: signed install, swapped bottom row in both languages, one pencil, the
  pad's keys at the left edge (**asserted by position**, not just presence), Paste beside Send, a blank
  Send saying "Draw something first", a drawn Send producing a real 1:1 PNG plus a pasteable clipboard
  entry, the letter keys never returning with nothing sent, and landscape.

Say **publish** when this behaves and I release these exact bytes as `tamilan-keyboard-v1.10`, then
update the site card, catalog, `SisterApps` and receipts. Live Guard 3.14 is still pinned and waiting.
