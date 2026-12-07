# Tamilan Keyboard 1.8 — test APK for the owner

Your WhatsApp report is fixed in this build. The bottom row you see on the phone is unchanged from
1.7 — **தமிழ் · ?123 · , · space · . · ↵** — and the top bar is still **🌐 · ✎ · ▦ · ⚙**.

**Download the ZIP (works from the phone):**

https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47738688590/artifacts/16025860347

Run page (Artifacts → `Tamilan-Keyboard-1.8-send-signed-candidate`):

https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47738688590

## The exact file

- `Tamilan-Keyboard-v1.8.apk` — **192,912 bytes**,
  SHA-256 `74737feb5884110fcda6be79bce3a0ce029072b9cfcbd665b5a7b6c8939500dc`.
- `Tamilan-Keyboard-v1.8.sha256` and `verification.json` beside it.
- Package `com.universalrp.tamilkeyboard.experimental`, **1.8 / versionCode 18**, same signing key as
  1.5 and 1.7, so it installs straight over 1.7 without uninstalling or clearing data.

## What changed about Send

You reported: *"If I draw inside WhatsApp chat and send it opens contact list. If draw in Play Store it
opens share menu — that was correct?"*

- **Inside a chat: the drawing now goes to that chat, not to a chooser.** Send hands the picture to
  WhatsApp itself, exactly like WhatsApp's own attach → gallery, so the drawing lands in the
  conversation you were already writing in. The "Send to…" contact list (a *new* conversation) was
  Android's chooser offering WhatsApp's share entry — it is not used when you are typing in a chat.
- **In Play Store's search box (no chat): the system chooser still appears — that behaviour was
  correct and is kept.** A drawing made where there is no chat has no chat to belong to.
- The picture is still put on the clipboard as a backup, and if nothing at all can take it the pad
  stays open with your drawing instead of closing.
- The hand-off picture is now checked to be a real PNG before the keyboard says "sent", and it is
  handed over as `image/png` from one place. That removes a class of "chat says it can't use this
  picture" failures after the keyboard claimed success.

## What to try, in this order

1. Open a WhatsApp chat (or Message yourself), tap **✎**, draw, tap **Send**. The chat's own picture
   flow should come up with your drawing — and it should stay inside that chat.
2. Draw in a place with no chat, e.g. Play Store search or a browser page, tap **Send**. The share
   chooser is the expected, correct result.
3. If a chat does not accept pictures at all, the pad should stay open with the drawing and tell you
   rather than dropping back to the letters.

## What CI proved about this exact file

- Unit tests (43, including the new routing rules) + lint; Phone to Phone's embedded copy matches.
- Signed 1.8 / 18, same certificate, **no new Android permission**.
- Android 8.1 and Android 15: signed install over the published 1.5 with settings kept, the bottom
  row order, a single toolbar pencil, the pad with only Undo/Clear/Send, a blank Send saying so, a
  drawn Send producing a real 1:1 PNG plus a pasteable clipboard entry, the letter keys never coming
  back with nothing sent, and landscape.
- The installed APK's hash matches the file CI tested.

Not proven by CI: WhatsApp's own behaviour on your phone — that is exactly what your test decides.

Say **publish** when 1.8 behaves, and I release these exact bytes as `tamilan-keyboard-v1.8`, then
update the site card, catalog, `SisterApps` and the receipts in one pass. Live Guard 3.14 is still
pinned and waiting for your go-ahead.
