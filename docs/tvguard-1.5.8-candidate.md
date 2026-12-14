# Android TV Guard 1.5.8 / code 15 — candidate, not published

**Request (13 December 2026):** show download and upload in MB / GB on the top pill next to the
internet-quality word, like `500 MB ↓ 345 MB ↑`, and keep today's and this month's totals in the
app, starting again on the 1st of every month.

## What changed

- The status pill has a sixth reading, directly right of internet quality: **today's** download
  and upload, refreshed about every 5 seconds.
- **Tools & Settings** shows one line under the `Pill: …` row: today's figure and this month's
  total.
- Today starts again at midnight and the month on the 1st, in the TV's own time zone.
- The totals survive closing the app, standby and restarting the TV.
- No new permission. Nothing leaves the TV.
- The pill's cells now share the width according to how long their text is, so the longer
  data-use text fits without making the strip wider.

Details, the table of what is and is not counted, and the limits:
[tvguard-overlay.md](tvguard-overlay.md#data-use-today-and-this-month).

## The candidate APK

- Built by [run 49212489046](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49212489046)
  on 14 December 2026, from the session branch. Open the run page, scroll to **Artifacts**, and
  download `tvguard-1.5.8-stable-signed-tested-candidate` (a zip holding the APK). GitHub asks
  for a signed-in account and deletes the artifact on 13 January 2027.
- APK SHA-256: `e4c57d04d15b1ae2081750964979fb582c8b50232747b7df237901b704ffd8de`
- Signed with the same key as every published TV Guard, so it installs over 1.5.7.
- The run's first attempt failed while a unit-test library was being downloaded (a network
  error, before any TV Guard test ran); the rerun passed. 103 unit tests, lint, and on an
  Android TV emulator: a differently signed APK was refused, updates from public 1.5.3 and
  public 1.5.7 kept the launcher data, and the seven remote-navigation tests passed.

## Decisions made without asking, each easy to change

1. **The pill shows today's figure**, not this month's and not "since the TV was switched on".
2. **Counting needs the status pill switched on.** It is part of the pill, not a separate switch,
   and nothing new runs when the pill is off.
3. **1 GB = 1,000 MB**, as on Android's own data-usage screen.
4. **The month always starts on the 1st**, as asked. A provider that bills from another date
   will show a different monthly figure.
5. **No reset button.**

## What has been checked, and what has not

Checked by unit tests that run in CI on every build:

- the counting rules, one test per situation in the table (`DataUsageRulesTest`);
- the totals come back exactly after being saved (`DataUsageStoreTest`);
- the real pill views are laid out at 1080p and every text fits its cell on one line, with the
  longest values each cell can show (`OverlayRenderTest`).

Checked on a disposable Android TV emulator by the signed-candidate job: the exact candidate APK
installs over public 1.5.3 and public 1.5.7 with the same key and keeps launcher data, and the
remote-navigation tests pass.

**Not checked: a real TV.** In particular nobody has yet seen, on a television,

- whether the six readings are comfortable to read on one line;
- whether the TV's firmware reports the byte counters at all (`-- ↓ -- ↑` means it does not);
- whether the figures agree with the router or the provider;
- whether the totals survive that TV's standby and a power cut.

## How to test on the TV

1. Install the candidate APK over the existing app. Do not uninstall first.
2. **Tools & Settings → Expert settings →** make sure **Status pill over other apps** is on.
3. Look at the top of the screen: after internet quality there should be something like
   `0 KB ↓ 0 KB ↑`. It starts from zero the first time.
4. Play a video for a few minutes. The first number should climb.
5. Open **Tools & Settings**: the line under `Pill: …` should show the same figure for today and
   a total for this month.
6. Switch the TV off and on. Both figures should still be there, and keep climbing.
7. Next morning, today's figure should have started again while the month's total kept its value.
