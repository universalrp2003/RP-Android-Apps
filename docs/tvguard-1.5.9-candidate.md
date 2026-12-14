# Android TV Guard 1.5.9 / code 16 — candidate, not published

**Request (13 December 2026):** show download and upload in MB / GB on the top pill next to the
internet-quality word, like `500 MB ↓ 345 MB ↑`, and keep today's and this month's totals in the
app, starting again on the 1st of every month.

## What changed

- The status pill has a sixth reading, directly right of internet quality: **today's** download
  and upload, refreshed about every 5 seconds.
- **Tools & Settings** has a **Data usage** card, the first card on the screen while the pill is
  on. The card shows today's figure. OK opens a screen with **Today** and **This month**, each
  with Download ↓, Upload ↑ and Total.
- Today starts again at midnight and the month on the 1st, in the TV's own time zone.
- The totals survive closing the app, standby and restarting the TV.
- No new permission. Nothing leaves the TV.
- The pill's cells now share the width according to how long their text is, so the longer
  data-use text fits without making the strip wider.

Details, the table of what is and is not counted, and the limits:
[tvguard-overlay.md](tvguard-overlay.md#data-use-today-and-this-month).

## The candidate APK

- Built by [run 49216784500](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49216784500)
  on 14 December 2026, from the session branch. Open the run page, scroll to **Artifacts**, and
  download `tvguard-1.5.9-stable-signed-tested-candidate` (a zip holding the APK). GitHub asks
  for a signed-in account and deletes the artifact on 13 January 2027.
- APK SHA-256: `270bd35868187ee5175d5d55d4708f3a4def89d498e5fce33f5dcc5047b858e0`
- Signed with the same key as every published TV Guard, so it installs over 1.5.7 and over the
  1.5.8 test build.
- Passed on the first attempt: 104 unit tests, lint, and on an Android TV emulator a differently
  signed APK was refused, updates from public 1.5.3 and public 1.5.7 kept the launcher data, and
  the eight remote-navigation tests passed.

## Decisions made without asking, each easy to change

1. **The pill shows today's figure**, not this month's and not "since the TV was switched on".
2. **Counting needs the status pill switched on.** It is part of the pill, not a separate switch,
   and nothing new runs when the pill is off.
3. **1 GB = 1,000 MB**, as on Android's own data-usage screen.
4. **The month always starts on the 1st**, as asked. A provider that bills from another date
   will show a different monthly figure.
5. **No reset button.**

## History of this candidate

- **1.5.8 / code 15** (14 December 2026, run 49212489046, SHA-256 `e4c57d04…04ffd8de`): the
  first test build. The owner installed it on the TV and the pill showed `31 KB ↓ 24 KB ↑` right
  of `good`. The totals were only one small grey line under the `Pill: …` row, and the owner
  could not find them: "Where to find total usage there is no extra menu in settings".
- **1.5.9 / code 16**: the same counting, with the totals moved to a **Data usage** card and
  screen in Tools. The small line is gone.

## What has been checked, and what has not

Checked by unit tests that run in CI on every build:

- the counting rules, one test per situation in the table (`DataUsageRulesTest`);
- the totals come back exactly after being saved (`DataUsageStoreTest`);
- the real pill views are laid out at 1080p and every text fits its cell on one line, with the
  longest values each cell can show (`OverlayRenderTest`).

Checked on a disposable Android TV emulator by the signed-candidate job: the exact candidate APK
installs over public 1.5.3 and public 1.5.7 with the same key and keeps launcher data, and the
remote-navigation tests pass, including one that opens Data usage and moves between its parts.

**Seen on the owner's TV (1.5.8 build):** the pill shows the data-use reading right of the
internet-quality word, so that TV does report its byte counters.

**Not yet seen on a real TV:**

- the Data usage card and screen (new in 1.5.9; walked with the D-pad on the emulator only);
- whether the figures agree with the router or the provider;
- whether the totals survive that TV's standby and a power cut;
- today's figure starting again at midnight and the month's on the 1st.

## How to test on the TV

1. Install the candidate APK over the existing app (1.5.7 or the 1.5.8 test build). Do not
   uninstall first; the totals counted so far are kept.
2. **Tools & Settings → Expert settings →** make sure **Status pill over other apps** is on.
3. Look at the top of the screen: after internet quality there should be something like
   `0 KB ↓ 0 KB ↑`. It starts from zero the first time.
4. Play a video for a few minutes. The first number should climb.
5. Open **Tools & Settings**: the first card is **Data usage** and shows today's figure. Press
   OK on it: the screen shows Today and This month with download, upload and total.
6. Switch the TV off and on. Both figures should still be there, and keep climbing.
7. Next morning, today's figure should have started again while the month's total kept its value.
