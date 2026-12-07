# Tamilan Keyboard 1.9 — test APK for the owner

**Download the ZIP (works from the phone):**

https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47745928319/artifacts/16027618901

Run page (Artifacts → `Tamilan-Keyboard-1.9-keys-signed-candidate`):

https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47745928319

## The exact file

- `Tamilan-Keyboard-v1.9.apk` — **193,352 bytes**,
  SHA-256 `1cc2db01bc72f82f0ef216d10e85b112c884b176186ea868bdffd88b2e196070`.
- `Tamilan-Keyboard-v1.9.sha256` and `verification.json` beside it.
- Package `com.universalrp.tamilkeyboard.experimental`, **1.9 / versionCode 19**, same signing key,
  installs straight over 1.8 — do not uninstall, do not clear data.

## Your three points

1. **The keys are swapped now.** Last time I moved them into each other's *neighbourhood* instead of
   exchanging them. The bottom row is now, left to right: **?123 · தமிழ் · , · space · . · ↵** — `?123`
   on the far left, `தமிழ்` immediately to its right.
2. **The pad has keyboard keys.** Its top row is now **✎ Draw · ⌨ · 🌐 · "Draw, then tap Send"**:
   **⌨** goes back to the letter keys, **🌐** opens Android's keyboard switcher, so you never have to
   back out of the pad.
3. **WhatsApp: the picture is copied, not a contact list.** Here is the honest limit, checked against
   how Android works: a keyboard may put a picture into another app **only if that app accepts picture
   input**. WhatsApp's message box does not, for any keyboard — Gboard included. WhatsApp's only other
   door is its "Send to…" share target, which starts a **new** conversation; that is the contact list
   you saw, and no app can force WhatsApp to attach a picture to the chat already open.
   So now, in WhatsApp, Send **copies** the drawing and the pad says
   **"Drawing copied — paste it in WhatsApp to send it"**, keeping your drawing on the pad. Paste into
   the message box and WhatsApp attaches it.
   In Play Store — no chat at all — Send still opens Android's chooser, which is what you said was
   correct, and that is unchanged.

## What to try

1. Bottom row left to right: `?123` first, then `தமிழ்`.
2. Open the pad: `⌨` returns to the letters, `🌐` opens the keyboard switcher.
3. WhatsApp chat → draw → **Send** → expect "Drawing copied — paste it in WhatsApp to send it"; then
   long-press the message box → Paste → the drawing is attached, press WhatsApp's send.
4. Play Store search → draw → **Send** → Android's chooser (unchanged, correct).

## What CI proved about this exact file

- Unit tests (46, including the routing rules) + lint; Phone to Phone's embedded copy matches.
- Signed 1.9 / 19, same certificate, **no new Android permission**.
- Android 8.1 and Android 15: signed install over the published 1.5 with settings kept, `?123` left of
  `தமிழ்` in both languages, exactly one pencil, the pad with `⌨` and `🌐`, only Undo/Clear/Send, a
  blank Send saying "Draw something first", a drawn Send producing a real 1:1 PNG plus a pasteable
  clipboard entry, the letter keys never returning with nothing sent, and landscape.
- The installed APK's hash matches the file CI tested.

If WhatsApp still cannot attach a pasted picture on your phone, that is a WhatsApp behaviour I cannot
change from a keyboard — but the drawing is then on the clipboard, saved nowhere else, and the pad
keeps it so nothing is lost.

Say **publish** when 1.9 behaves and I release these exact bytes as `tamilan-keyboard-v1.9`, then update
the site card, catalog, `SisterApps` and receipts. Live Guard 3.14 is still pinned and waiting.
