# Published 7 December 2026 — Live Guard 3.14 and Tamilan Keyboard 1.10

Both apps the owner approved are live on the same release pages the other apps use, from the exact
signed APKs he installed on his phone. Nothing was rebuilt.

## Download links

- **Live Guard 3.14** — <https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v3.14/CleanSweep-v3.14.apk>
  - 14,853,603 bytes · SHA-256 `047c60dfde5e7cd75e85554fb372cec80c8bf639ffc619596557bf3ba4b315e1`
  - 3.14 / code 119 · signer `7366d76d…9747d` · published 2026-12-07T05:18:04Z
- **Tamilan Keyboard 1.10** — <https://github.com/universalrp2003/RP-Android-Apps/releases/download/tamilan-keyboard-v1.10/Tamilan-Keyboard-v1.10.apk>
  - 193,776 bytes · SHA-256 `0dfade77c0982159f373656e81cf58e56857f5d32a4c0961663bb2ff3aeb6da0`
  - 1.10 / code 20 · same signer · published 2026-12-07T04:46:30Z

Release pages: <https://github.com/universalrp2003/RP-Android-Apps/releases/tag/live-guard-v3.14> and
<https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamilan-keyboard-v1.10>. The website
(<https://universalrp2003.github.io/RP-Android-Apps/>) lists both at the top of the latest-releases table
and in their app cards, and the Store's live catalogues serve the same two versions.

## What is on the keyboard in 1.10

- Bottom row: **?123 · தமிழ் · , · space · . · ↵** (Tamil mode shows `?123 · EN · …`).
- One pencil, in the toolbar; no pencil in the bottom row.
- Draw pad header: **⌨** (keyboard switch) and **🌐** (IME picker) at the full left, then the title and the
  notice, which now has room for two lines and is no longer covered.
- Draw pad buttons: **Undo · Clear · Send · Paste**. Send puts the drawing into the chat, and when the app
  cannot take a picture it copies it and says so; Paste finishes it into the message box.

## What is on Live Guard in 3.14

- The pill keeps the SIM percentage and the gauge, and adds the **Wi-Fi signal percentage computed from
  dBm** on the same scale (`percent = 2 × (dBm + 100)`, 0–100).
- No new or removed Android permission against 3.13.

## Why publication needed more than a dispatch

1. A `workflow_dispatch` publisher only exists on the default branch, so the pins and the publisher were
   merged to `main` first (PR #247).
2. A workflow token may not create a tag at a chosen commit — `target_commitish` and `POST /git/refs` were
   both refused with 403 while a release against an existing tag was allowed. `live-guard-v3.14` was
   therefore pushed from the maintainer side at the pinned commit `8750a1b`, and the publisher now refuses
   to run if the tag is missing or points anywhere else.
3. The publisher creates, uploads, re-downloads, re-hashes and un-drafts the release through explicit REST
   calls, because `gh release create` was refused while identical REST calls succeeded.

Receipts: `docs/live-guard-3.14-publication-receipt.json`,
`docs/tamilan-keyboard-1.10-publication-receipt.json`, and `docs/approved-2026-12-06-candidates.json`
carries a `published` block for each.
