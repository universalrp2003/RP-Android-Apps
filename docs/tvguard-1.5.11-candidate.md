# Android TV Guard 1.5.11 / code 18 — candidate notes (published 15 December 2026)

> **Published.** The owner installed this candidate on one TV box, opened the hub page in Brave on the phone, wrote "I two times switched desktop and mobile mode on brave everything is fine you can publish now", and the same file was published as [`tvguard-v1.5.11`](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tvguard-v1.5.11) on 15 December 2026 (publication run 49435334595; 11,950,971 bytes, SHA-256 `b4eae3764081c892c3b57c87a84f4a7fb46a81ccc006c5846a140cb126b72672`). The notes below are kept as they were written before publication, with the owner's test added.

When these notes were written the published version was 1.5.10 / code 17. This candidate carries
the three items that 1.5.10 left for the next version, and nothing else.

## 1. The hub page on the owner's phone

**What the owner saw (three screenshots, Brave, 14 December):** the page in tiny print with three
columns side by side; after zooming in to read, it had to be dragged sideways.

**Cause, measured.** The page was rebuilt from the app's own code with the same TV name, apps and
file, and drawn in headless Chromium 158 in five ways:

| Browser gives the page | Columns (cards / remote / apps per row) | 12 px text is drawn at | Wider than the screen |
| --- | --- | --- | --- |
| phone, 393 px (normal mode) | 1 / 1 / 3 | 12 px | no |
| phone, 360 px | 1 / 1 / 2 | 12 px | no |
| phone, 320 px | 1 / 1 / 2 | 10.7 px | **yes, 360 px** |
| **phone in "Desktop site" mode, 980 px** | **2 / 3 / 8** | **4.8 px** | no |
| laptop, 1280 px | 2 / 3 / 8 | 12 px | no |

The fourth row is the owner's third screenshot exactly: the upload card half as wide as the page,
three remote columns, eight apps in the first row, and cards 920/980 of the screen wide. So the
browser was laying the page out 980 px wide, which is what a phone browser does when "Desktop
site" is switched on (Brave: menu → Desktop site, or Settings → Site settings → Desktop site). The
page asked for the phone's width (`width=device-width`); that mode overrides it.

A second fault was found on the way: **a file name without spaces or hyphens made the page 1026 px
wide on a 393 px phone in normal mode** (a table cell cannot break such a name).

**What changed.**

- `assets/hub/fit.js`, in the page head: when the screen is a phone (under 600 px) and the page is
  laid out more than 1.3 times wider than the screen, the page enlarges itself by that ratio. A
  phone in normal mode, a tablet and a laptop are untouched.
- Columns follow the room there really is (`repeat(auto-fit, minmax(min(…px, 100%), 1fr))`) instead
  of a width question to the browser, which answers 980 px in that mode. No `@media (max-width …)`
  is left in the page.
- The touch pad divides finger travel by the same ratio. Otherwise a 5 mm wobble counts as a swipe
  and the mouse pointer moves two and a half times too fast.
- File tables: a long name breaks; under 520 px of card each file is a block (name, size and date,
  buttons). The Download / Install / Delete buttons are 36 px high (were 27 px).
- The heading and the TV-name pill wrap instead of pushing the page wider.

**After, same measurement:** "Desktop site" mode: 1 / 1 / 3 columns, text drawn at 12 px, not wider
than the screen. 320 px phone: not wider than the screen. Long file name on a 393 px phone: 393 px.
Laptop: unchanged, except that the upload card now takes the full row when the maintenance card
beside it is switched off.

**Not established on 14 December (settled on 15 December, see "The owner's test"):** that the
owner's Brave has "Desktop site" on. The screenshots fit it in every
measurable respect and nothing else was found that produces three columns on a phone, but the
setting itself was not seen. The check is the owner's phone: open the hub page; it should be one
column in readable print without zooming. If it is not, the next thing to look at is what
`screen.width` reports in that browser (the script relies on it being the phone's own width).

## 2. Sleep / Wake showed an empty box

The button used the character U+23FB (⏻), which the owner's phone has no drawing for. **Sleep /
Wake** and **Power off** (U+2B58, as rare) now carry a small drawn icon (SVG in `remote.html`)
that needs no font. A test refuses those characters in the page.

## 3. In-app Shizuku text

The diagnostics screen said "Read-only snapshots; nothing is disabled or stopped", and the card
"Optional, read-only process and memory details". True of that screen; but since 1.5.10 the
browser remote, when its own switch is on, sends keys, restart and power off through the same
Shizuku permission, whether or not diagnostics are on. Three strings now say so, in English and
Tamil: `shizuku_subtitle`, `shizuku_ready`, `shizuku_disabled`. No behaviour changed.

## The candidate file

- Signed candidate run [49325010316](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49325010316)
  on commit `dd3044830848fe71675333fbc390168d2f0a0883`, 14 December 2026, 10 minutes, successful.
- Artifact `tvguard-1.5.11-stable-signed-tested-candidate` (id 16775416221), kept by GitHub until
  13 January 2027. It holds `Android-TV-Guard-1.5.11-signed-candidate.apk`.
- APK SHA-256 `b4eae3764081c892c3b57c87a84f4a7fb46a81ccc006c5846a140cb126b72672`.
- From the run: 120 release unit tests passed; on the emulator a copy signed with another key was
  refused, and the synthetic old version, the public 1.5.3 file and the public 1.5.10 file were each
  updated in place with favourites, hidden apps, feature choices and a private file kept; eight TV
  focus tests passed on this exact file.

## The owner's test, 15 December 2026

**A first set of screenshots (05:51 to 05:57) was of 1.5.10, not of this candidate**, and is not
counted. Three things showed it: an empty box before Sleep / Wake; the old Shizuku sentences on the
TV; and `Android-TV-Guard-v1.5.10.apk` (the website's file) in the TV's Download list. They are
still useful: at 05:51:30 the page is in the wide three-column layout and at 05:51:41 the same
page is in the phone layout. 1.5.10 cannot change that by itself, so the browser's mode changed
between the two. In its phone layout 1.5.10 also showed the heading squeezed into three narrow
columns, the "TV Remote" heading squeezed the same way, and Download overlapping Install on TV.

**The second set (06:11 to 06:14, eleven screenshots) is of this candidate.** The TV's Download
list shows `tvguard-1.5.11-stable-signed-tested-candidate.zip` at 10.84 MB, which is the
archive's 11,364,697 bytes.

| Checked | Seen in the owner's screenshots |
| --- | --- |
| Version | About & RP Apps: "Version 1.5.11" |
| Page heading | "Android TV Guard · Wi-Fi File Hub" on one line, the TV name below it |
| "TV Remote" heading | on one line, the TV name below it |
| Power buttons | a drawn icon on Sleep / Wake and on Power off; no empty box |
| File list | one block per file; Download, Install on TV and Delete side by side, not overlapping |
| App list | three apps per row, twelve apps |
| Shizuku card | "Process and memory details; remote uses it too" |
| Shizuku screen, connected | "… If Browser remote controls are on, the remote also sends its keys, restart and power off through Shizuku." |

The screenshots do not show which mode Brave was in. Asked for that check, the owner wrote: "I two
times switched desktop and mobile mode on brave everything is fine you can publish now". That
sentence is the evidence for "Desktop site" mode on the phone, and it is the publication approval.

**One flaw seen and left:** "Sleep / Wake" breaks onto two lines in its button on the owner's
phone. The icon and the words are a little wider than a third of the row.

**Not reported either way:** the touch pad and mouse pointer with the enlarged page; Sleep / Wake,
Restart and Power off pressed in this version; the Tamil texts; another phone or browser; a second
TV. The hash of the installed file was not read back on the TV.

**Also in the screenshots, not part of this version:** RAM Boost answered "Available memory changed
by 0 MB", and Hardware Truth shows "Possible storage mismatch: /data reports 34.36 GB, while
candidate /sys/block/mmcblk0/size reports 15.76 GB". Neither was looked into.

## What has been checked, and what has not

- The page tests: `node tvguard/tools/hub_remote_test.js` → 20 of 20 (16 before), and
  `tvguard/tools/test_hub_remote_js.py` (5 tests). The new touch-pad test fails on the 1.5.10 script.
- The measurements above were made in the sandbox with a headless desktop Chromium told to behave
  like a phone. **Not checked:** Brave on the owner's phone; Safari; Firefox for Android (CSS
  `zoom` needs Firefox 126 or newer; on an older one the page stays as it was in 1.5.10).
- Kotlin was not compiled in the sandbox. The signed-candidate job compiles it, runs the unit
  tests and the emulator checks, and now updates from the public **1.5.10** file (it used 1.5.7,
  which is no longer what TVs run) and from 1.5.3.
- Restart and Power off were not sent in any test.

## How to test on the TV and the phone

1. Install the candidate over 1.5.10 on the TV (it keeps settings).
2. On the phone open `http://<TV address>:8080`. The page should be one column, readable, with
   nothing to drag sideways. Scroll to **Power**: Sleep / Wake and Power off each show a small icon.
3. Touch pad: a short tap sends OK; a swipe moves by arrows; in Mouse pointer mode the pointer
   follows the finger at a steady pace.
4. On the TV: **Tools & Settings → Shizuku diagnostics**. The text mentions the browser remote.
