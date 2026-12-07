# Tamilan Keyboard 1.7 — test APK for the owner

This is the build with your four corrections from the phone. The 1.6 you tested is withdrawn and will
never be published.

**Download the ZIP (opens in the browser, works from the phone):**

https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47733997126/artifacts/16023192188

Run page (Artifacts → `Tamilan-Keyboard-1.7-layout-signed-candidate`):

https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47733997126

## The exact file

- `Tamilan-Keyboard-v1.7.apk` — **192,040 bytes**,
  SHA-256 `c3d5ec301620abbfdefd89a021c8e32334789438c989822e1648ee4089d73ba4`.
- `Tamilan-Keyboard-v1.7.sha256` and `verification.json` beside it.
- Package `com.universalrp.tamilkeyboard.experimental`, **1.7 / versionCode 17**, signed with the same
  key as your 1.5 and the 1.6 you installed, so it installs straight over it. Do not uninstall, do
  not clear data.

## Your four corrections

1. **?123 moved to the தமிழ் place** — the bottom row is now, left to right:
   **தமிழ் · ?123 · , · space · . · ↵**
2. **தமிழ் moved to the bottom-left pencil place** — it is the first key of the row, on the left edge.
3. **The bottom pencil is gone.** The top bar is **🌐 · ✎ · ▦ · ⚙** — one pencil only, second from the
   left after the globe.
4. **Send no longer closes the pad and drops you back to the letters.** Send now: puts the drawing into
   the chat's own message box when that chat accepts pictures; otherwise opens that chat's own picture
   screen if it has one, otherwise Android's share sheet — and the drawing is on the clipboard either
   way, so you can paste it. If nothing at all can take it, the pad **stays open with your drawing**
   and says so instead of pretending it sent something.

## What CI proved about this exact file

- Unit tests (34) and lint; Phone to Phone's embedded copy matches the source.
- Signed: 1.7 / 17, same certificate, **no new Android permission**.
- Android 8.1: honest install over the published 1.5, same app UID, settings kept, then the corrected
  row (language left of ?123, ?123 left of the space bar, enter closing the row), exactly one pad
  control, the globe before it, the pad with only Undo/Clear/Send, a blank Send saying "Draw something
  first", **a drawn Send leaving a real 1:1 picture file and a pasteable clipboard entry, with the
  letter keys never returning unless something took the picture**, and the language switch working
  both ways from its new place.
- Android 15: the same, plus landscape.
- The installed APK's hash is checked against the file CI tested.

Not proven by CI: how WhatsApp itself reacts to Send on your phone. That is what your test tells me.

## After you test

Say **publish** and the pinned workflow releases these exact bytes as `tamilan-keyboard-v1.7`, then the
site card, catalog, `SisterApps` and receipts are updated in one commit. Nothing is published now.
