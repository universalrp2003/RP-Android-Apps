# Tamilan Keyboard 1.6 — test APK for the owner

**Download (signed ZIP of the artifact, opens in the browser, works on the phone):**

https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47680113703/artifacts/16000746984

Or from the run page (Artifacts → `Tamilan-Keyboard-1.6-drawpad-signed-candidate`):

https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47680113703

## What is inside

- `Tamilan-Keyboard-v1.6.apk` — the signed release build. **191,900 bytes**,
  SHA-256 `e0f044caabf9c1408651dac32bcc5c4e32b49939e64520b4fdf567441e1d151d`.
  Package `com.universalrp.tamilkeyboard.experimental`, versionCode **16**, versionName **1.6**.
- `Tamilan-Keyboard-v1.6.sha256` — the same digest as a file.
- `verification.json` — what CI checked for this exact file.

The APK is signed with the same key as the published 1.5, so it installs **over** the keyboard you
already have: do not uninstall, do not clear data. Android may ask you to allow installs from the
app you opened the ZIP with; use the phone's own Files app if the browser refuses.

## What to look at (the three things you marked)

1. **Bottom row starts with the Tamil/English switch**, then the pencil:
   `தமிழ் · ✎ · , · space · . · ↵ · ?123` — nothing at the bottom right any more.
2. **Top bar starts with the globe** (Android's keyboard chooser), then the pencil, calculator and
   settings: `🌐 · ✎ · ▦ · ⚙`.
3. **The pad has one button, Send.** Draw, tap Send. In an app whose message box accepts pictures,
   the drawing goes straight into that box; otherwise it is copied so you can paste it. A long press
   on the pad offers Share / Save. Undo and Clear are still there. An empty pad says
   "Draw something first".

## What CI proved about this exact file

- Unit tests (34) and lint passed; the Phone to Phone embedded copy matches the source.
- Signed build: version 1.6 / code 16, same certificate, **no new Android permission**.
- Installed over the published 1.5 on **Android 8.1** and **Android 15**, same app UID, settings
  kept, then: bottom-row positions, globe before pencil, pad opens, stroke drawn, Send writes one
  readable picture and closes the pad, nothing typed into the editor, language switch works both
  ways from its new place, landscape still lays out.

Not proven: how a particular chat app (WhatsApp, WeChat) reacts to Send — that depends on whether
it accepts pictures in its own message box. That is the point of your test.

## After you test

Say **publish** and the pinned publication workflow releases these exact bytes as
`tamilan-keyboard-v1.6`, then the site card, catalog and `SisterApps` are updated in one commit.
Nothing has been published yet.
