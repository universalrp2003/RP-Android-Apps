# Published 9 December 2026 — Live Guard 3.15

Download: <https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v3.15/CleanSweep-v3.15.apk>

- **14,866,907 bytes** · SHA-256 `ad806078e1d233000d39b5f8ee544ab8f399d75a2495bec4cb86bea4081f0779` (GitHub's own asset
  digest).
- 3.15 / **code 120** · signer `7366d76d…9747d` (same key as every previous release; updates in place).
- Published **2026-12-09T16:41:27Z** by run `48350007790` (workflow dispatch, `app=cleaner`, `publish=true`)
  on source `8408c3a`.
- No new or removed Android permission against the published 3.14 — the permission-delta gate ran against
  `releases/latest-tag.txt`, which this branch had to correct first (it still said `live-guard-v2.87`).

## What 3.15 carries

Everything built on this branch since 3.14, from the owner's phone screenshots:

- The day's first news bulletin opens with the Tamil date, computed for the saved home place (no dated tables).
- No rain graph when every sample is 0.0 mm.
- Rain axis scaled to the window's own peak, with the axis top printed on the chart.
- Storm rows in the widget only when something threatens the saved place; otherwise rain only.
- Cyclone announcement reduced to distance and wind.
- No `சேமித்த இடம்` lead, no regional/local disclaimer, no all-clear wording.
- The pill's signal percentage without the W letter.

## How it was published

This is the first Live Guard release in this repository published by a **CI build of the branch source** rather
than by promoting the bytes the owner had installed: 3.14 and everything before it went out from
exact-byte promotion of the phone-tested APK. The owner's instruction here was simply "Publish it", and the
build chain enforces what it can — both test variants, lint, the 989-declaration regression gate, built-APK
identity against source, the same signer, and the permission delta — but **nothing in that chain can confirm
the APK runs correctly on his phone.**

**What no machine has checked:** whether the Tamil calendar line reads and sounds right on a real phone, the
new rain-axis rendering on a real screen, and the widget's storm rows against a live cyclone. The release
note says the APK is not installed on a phone; that stays true until the owner installs 3.15 and reports.
