# Android TV Guard 1.5.10 / code 17 — candidate notes (published 14 December 2026)

> **Published.** The owner installed this candidate on one TV box, wrote "Its working you can publish everywhere now", and the same file was published as [`tvguard-v1.5.10`](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tvguard-v1.5.10) on 14 December 2026 (publication run 49242125292). The notes below are kept as they were written before publication.

Two requests are in this candidate. The published version is still **1.5.7**.

1. **Data use (13 December 2026):** show download and upload in MB / GB on the top pill next to
   the internet-quality word, like `500 MB ↓ 345 MB ↑`, and keep today's and this month's totals
   in the app, starting again on the 1st of every month. Built as 1.5.8 and 1.5.9; unchanged here.
2. **Browser remote (14 December 2026):** "the tv remote on browser it display some applications
   i installed another tv ut shows same my tv applications it need to read from that tv and show
   also need touch pad plus power off restart button also", and "Inspect fully make it perfect".

## The browser remote (new in 1.5.10)

The remote is the page a phone or laptop opens at the address the TV shows for the Wi-Fi file
hub, with **Browser remote controls** switched on in Expert settings.

### What was wrong

The page had four app buttons written into the app itself: SmartTube, YouTube, DuckDuckGo and TV
Settings. Every TV showed the same four, whether or not they were installed. Nothing read the
TV's own apps.

### What it does now

- **Apps on this TV.** The page lists the apps of the TV it was opened from, with their icons
  and a box to find one by name. The list is read from that TV every time the page loads. It is
  the same list TV Guard's home screen shows: apps hidden there are not listed and cannot be
  opened from the browser. The page heading names the TV and its address, so with two TVs it is
  clear which one the page controls.
- **Touch pad**, with two modes:
  - **Swipe = arrows** (the default): swipe to move, tap for OK, hold for a long press, tap with
    two fingers for Back. It works wherever the arrow buttons work.
  - **Mouse pointer**: an arrow appears on the TV and follows the finger; tap to click, hold for
    a long click, two fingers to scroll. For apps made for phones that ignore the arrow keys.
- **Power:** Sleep / Wake, **Restart** and **Power off**. Restart and Power off ask "are you
  sure" first.
- More keys: Rewind, Play/Pause, Forward, Enter. Holding an arrow, volume or delete button
  repeats it. On a laptop the arrow keys, Enter and Esc work as the remote.
- The page says in words what happened ("Opening YouTube", "Volume up") or why it did not.

### What Android allows, and what each TV needs

Android does not let an ordinary app press keys in another app, click in it, or switch the TV
off. TV Guard cannot change that. The remote therefore uses, in this order:

1. **root**, on a rooted TV;
2. **Shizuku**, if it is installed and running on the TV and TV Guard has been allowed in it
   (Tools & Settings → Shizuku diagnostics → Allow TV Guard);
3. neither: Android then only accepts keys while TV Guard itself is on the screen.

| | Rooted TV | Shizuku running and allowed | Neither |
|---|---|---|---|
| List this TV's apps | yes | yes | yes |
| Open an app | yes | yes | yes while TV Guard is on screen, or always if "Display over other apps" is allowed for TV Guard (Android 9 and older: always) |
| Keys, swipe pad, typing | everywhere | everywhere | only inside TV Guard |
| Mouse pointer shown | needs "Display over other apps" | needs "Display over other apps" | needs "Display over other apps" |
| Click with the pointer | everywhere | everywhere | only inside TV Guard |
| Restart, Power off | yes | yes | no; the page says why |

**Using Shizuku for the remote is new.** Until now TV Guard used Shizuku only for the read-only
diagnostics screen, and its descriptions say so. From this candidate, when **Browser remote
controls** is switched on, the remote also sends its keys, clicks, app launches and the restart
or power-off command through Shizuku. The diagnostics screen itself is still read-only. The
switch description in Expert settings now says "by root or Shizuku". If this is not wanted, it
is one function (`HubShell.viaShizuku`) to remove; the store description and website text about
Shizuku must be extended before this is published.

### Other faults found and fixed

- **A link could change the TV.** Keys, typing, app launches and file deletion were accepted as
  plain addresses (GET), so a link, an image on a web page, or a browser loading pages ahead
  could trigger them. Everything that changes something now needs a POST.
- **Another website could press the buttons.** A page from any site, open in the browser of a
  phone on the same Wi-Fi, could send requests to the TV's address. Requests that name a
  different page as their sender are now refused.
- **"Launched" was shown when nothing happened.** From Android 10, an app that is not on the
  screen may not open another app, and Android drops the attempt without an error. The remote
  now checks first, uses root or Shizuku if it has them, and otherwise says that Android blocked
  it and what to allow.
- **Delete had no "are you sure".** It asks now.
- **A fast swipe could keep the TV moving after the finger stopped.** Requests are sent one at a
  time and extra ones are dropped when the TV is behind.
- **Text in Tamil or other non-English letters was half typed or dropped.** Android's typing
  command accepts English letters, digits and symbols only; other text is now refused with that
  explanation. Typing Tamil from the browser is not possible this way.
- The power, pointer, icon and any future control address is closed unless the remote switch is
  on; before, only the addresses someone had listed were closed.
- The page showed key numbers ("Sent key: 23"); it shows names.

### Still true, and stated on the TV

The hub has **no password and no encryption**. With the remote switch on, anyone on the same
network can use everything above, including Power off. Keep the switch off when it is not needed.

### What has been checked, and what has not

Checked in CI on every build:

- 16 tests drive the page's own script (`tvguard/tools/hub_remote_test.js`): each gesture of
  the touch pad in both modes, hold-to-repeat, the queue, the app list and its filter, the
  power questions, typing, the keyboard, and every error sentence;
- unit tests of the server's rules (`HubRemoteTest`, `HubFeaturesTest`): the exact command each
  request becomes, that only two power words exist, that the pointer and scroll stay on the
  screen, that app names cannot break the page, that the page and script agree on names.

Checked on an Android TV emulator by the signed-candidate job, with the exact candidate APK: the
remote page lists exactly the apps that emulator's launcher has, each icon is served, the touch
pad and power buttons are on the page, a plain address or another site's request is refused for
keys, power and delete, an unknown power word is refused, and the pointer answers.

Checked on an Android TV emulator with the **real Shizuku app** installed and started
([run 49224246851](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49224246851),
same source apart from a later change to the page's script and style): the remote's commands run
as Android's shell user, a failed command is reported as failed, a key and a pointer click are
accepted, and opening Android's settings through Shizuku brings them to the front.

**Not checked anywhere, because no test machine can do it:**

- **Restart and Power off were never actually run.** On the emulator they would end the test.
  The commands are Android's standard ones (`svc power reboot`, `svc power shutdown`), but
  whether a particular TV obeys them, and whether "Power off" on that TV means off or standby,
  is unknown until tried.
- **Shizuku on a real TV.** On an emulator it was tried with the real Shizuku app (see above);
  on a real TV, where Shizuku has to be started through wireless debugging or a computer, it
  was not.
- The **mouse pointer** on a real screen: how it looks, how fast it feels, and whether a click
  lands exactly at the arrow's tip on a TV whose picture is scaled.
- How the touch pad feels on a real phone: swipe distance per step and the hold time are first
  guesses (38 pixels, 0.65 seconds).
- The remote on a real TV at all, including the owner's two.

### How to test the remote

1. Install the candidate over the existing app on **both** TVs.
2. On each TV: Tools & Settings → Expert settings → switch on **Wi-Fi file hub** and **Browser
   remote controls**. Note the address each TV shows.
3. On the phone, open the first TV's address. Under **Apps on this TV** there should be that
   TV's apps. Open the second TV's address: the list should be different, and the heading should
   name the other TV.
4. Tap an app: it should open on that TV.
5. Open another app on the TV with its own remote, then tap a different app on the page. If the
   page says Android blocked it, that TV needs "Display over other apps" allowed for TV Guard
   (or root, or Shizuku).
6. Touch pad, **Swipe = arrows**: with TV Guard on the TV screen, swipe and tap. Then try it
   inside another app: on a TV without root or Shizuku the page will say why it cannot.
7. **Restart**, then **Power off**: answer the question. On a TV without root or Shizuku the
   page says it cannot. Please report what each TV did.

## Data use (from 1.5.8 and 1.5.9, unchanged)

### What changed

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

**1.5.10 / code 17** (data use and the new remote):

- Built by [run 49225817824](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49225817824)
  on 14 December 2026 from commit `59c3b81` of the session branch. Open the run page, scroll to
  **Artifacts**, and download `tvguard-1.5.10-stable-signed-tested-candidate` (a zip holding
  the APK). GitHub asks for a signed-in account and deletes the artifact on 13 January 2027.
- APK SHA-256: `86abb798d7170e6e4c94fb4a314f0e3d0fa8111db696b91c6543e165d64d3e74`
- Signed with the same key as every published TV Guard, so it installs over 1.5.7 and over the
  1.5.8 and 1.5.9 test builds.
- Passed on the first attempt: 120 unit tests, lint, and on an Android TV emulator a differently
  signed APK was refused, updates from public 1.5.3 and public 1.5.7 kept the launcher data, and
  the eight remote-navigation tests passed, one of which now also checks the remote page as
  described above.

The earlier build, **1.5.9 / code 16** (data use only, old remote):

- Built by [run 49216784500](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49216784500)
  on 14 December 2026. APK SHA-256:
  `270bd35868187ee5175d5d55d4708f3a4def89d498e5fce33f5dcc5047b858e0`. GitHub deletes that
  artifact on 13 January 2027.
- It passed 104 unit tests, lint, and on an Android TV emulator a differently signed APK was
  refused, updates from public 1.5.3 and public 1.5.7 kept the launcher data, and the eight
  remote-navigation tests passed.

### Decisions made without asking, each easy to change

1. **The pill shows today's figure**, not this month's and not "since the TV was switched on".
2. **Counting needs the status pill switched on.** It is part of the pill, not a separate switch,
   and nothing new runs when the pill is off.
3. **1 GB = 1,000 MB**, as on Android's own data-usage screen.
4. **The month always starts on the 1st**, as asked. A provider that bills from another date
   will show a different monthly figure.
5. **No reset button.**

### History of the data-use builds

- **1.5.8 / code 15** (14 December 2026, run 49212489046, SHA-256 `e4c57d04…04ffd8de`): the
  first test build. The owner installed it on the TV and the pill showed `31 KB ↓ 24 KB ↑` right
  of `good`. The totals were only one small grey line under the `Pill: …` row, and the owner
  could not find them: "Where to find total usage there is no extra menu in settings".
- **1.5.9 / code 16**: the same counting, with the totals moved to a **Data usage** card and
  screen in Tools. The small line is gone.

### What has been checked, and what has not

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

### How to test data use on the TV

1. Install the candidate APK over the existing app (1.5.7, or the 1.5.8 or 1.5.9 test build). Do not
   uninstall first; the totals counted so far are kept.
2. **Tools & Settings → Expert settings →** make sure **Status pill over other apps** is on.
3. Look at the top of the screen: after internet quality there should be something like
   `0 KB ↓ 0 KB ↑`. It starts from zero the first time.
4. Play a video for a few minutes. The first number should climb.
5. Open **Tools & Settings**: the first card is **Data usage** and shows today's figure. Press
   OK on it: the screen shows Today and This month with download, upload and total.
6. Switch the TV off and on. Both figures should still be there, and keep climbing.
7. Next morning, today's figure should have started again while the month's total kept its value.
