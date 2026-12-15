# Smart File Manager

A file manager for Android phones: Tamil first, English as an option, free, open source, no
advertising and no account. Requested by the owner on 15 December 2026.

**Status: candidate 0.2 (version code 2). Not published.** It has no entry on the website, in the
Tamilan Store catalogue or in `SisterApps.kt`, so the daily update check does nothing yet.

| | |
| --- | --- |
| Folder | `filemanager/app/` |
| Gradle module | `:filemanager` |
| Package | `com.universalrp.smartfiles` |
| Workflow | `.github/workflows/filemanager-candidate.yml` |
| Commit marker | `[filemanager-…-only]` |
| Android | 8.0 (API 26) and later |

## What version 0.2 does

- Shows folders with a path bar: a tap on any step jumps there.
- Up to eight tabs.
- Copy, move, delete and rename in the background, with progress, pause, resume and stop.
- Asks when a name is already there: keep both, skip, or replace.
- Recycle bin, kept for 7, 15 or 30 days, or until emptied (chosen in Settings). One tap on a
  row restores an item or deletes it for good; a tap on the row ticks several.
- Search by name, with `*` and `?`.
- Home screen with a card for each storage, bookmarks under it, file kinds as coloured round
  badges, Downloads and recent files.
- Memory card and USB drive, when Android has mounted them.
- Opens and extracts ZIP, 7z, TAR, TAR.GZ, TAR.BZ2 and TAR.XZ. Makes ZIP, 7z, TAR and TAR.GZ.
  Extract is the first action when an archive is ticked: one tap puts everything into a new
  folder in the same place.
- File details with MD5, SHA-1, SHA-256 and SHA-512.
- Wi-Fi transfer: a page that a computer, a TV or another phone on the same network opens in
  its browser.
- Colours, chosen in Settings: white by day and dark from 19:00 to 06:00 by the phone's clock
  (the default), or the phone's own dark mode, or always white, or always dark.
- Language (Tamil or English) is chosen in Settings; the permission page of the first start has
  its own language button.

## What it does not do

- It does not install apps and does not request `REQUEST_INSTALL_PACKAGES`.
- It cannot open `Android/data` and `Android/obb`. Android closes them to every app.
- It does not open RAR files.
- It does not open password-locked ZIP files and does not make password-locked archives.
  It opens a 7z file that has a password.
- On Android 8 to 10 it can read a memory card but cannot change it.
- It has no cloud storage, no network drives and no television layout.

## Permissions

The workflow fails when the release file carries any permission that is not in this table.

| Permission | Used for |
| --- | --- |
| `MANAGE_EXTERNAL_STORAGE` | To show, copy, move and delete files on the shared storage (Android 11 and later). The person switches it on in Android's own settings page. |
| `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE` | The same work on Android 8 to 10. Not requested on Android 11 and later (`maxSdkVersion="29"`). |
| `INTERNET` | To serve the Wi-Fi transfer page on the local network. After publication, also to read the release list of the official website at most once a day. No file is uploaded. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` | To keep a long copy, or the Wi-Fi transfer page, running and visible in a notification. |
| `POST_NOTIFICATIONS` | To show that notification on Android 13 and later. |
| `WAKE_LOCK` | Added in 0.2. With the screen off a phone puts its processor and its Wi-Fi to sleep; a long copy then stands still and the Wi-Fi page stops answering. The service holds a wake lock while a task runs, and a Wi-Fi lock while Wi-Fi transfer is on, and lets both go when the work ends (six hours at most). |
| `<package>.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | Added by AndroidX. It grants nothing outside the app. |

Android 15 stops a `dataSync` foreground service after six hours in a day. The app then pauses
its tasks, switches Wi-Fi transfer off and shows a notice.

## Where deleted files go

The recycle bin is a hidden folder named `.SmartFileManagerBin` at the top of the same storage.
Files in it still take room. A file that lies outside the storages Android lists has no bin: the
delete dialog says so, and the file is deleted for good only after the person confirms.

## Wi-Fi transfer

The phone runs a small web server (`core/WifiServer.kt`) while the person keeps Wi-Fi transfer
switched on. The page is in `src/main/assets/wifi/`.

What protects the files:

- The server answers only devices on the local network.
- A six-digit code, shown on the phone, is needed before any file name is shown.
- Five wrong codes lock the page until the person presses "New code" on the phone.
- "New code" signs every computer out.
- The session cookie is `HttpOnly` and `SameSite=Strict`.
- Every change needs a POST request with a token, and the `Origin` and `Host` headers must match
  the phone's address.
- Only the folder that the person chose is visible. A path cannot leave it.
- The recycle bin is never shown.
- An upload never replaces a file: it gets a new name.
- Uploading can be switched off. Renaming and deleting are off until the person allows them.
- A delete from the computer moves the file to the phone's recycle bin.
- The server stops after 30 minutes without a request.
- The phone lists each sign-in and each file taken or sent.

When the address does not open on the other device (added in 0.2):

- The Wi-Fi screen says whether any other device has reached the phone, and from which address.
  "No other device has reached this one yet" means the request never arrived: a different
  network, a router that keeps devices apart, a mistyped address, or a browser that loads pages
  through its own servers. An address on that line means the phone was reached and the fault is
  in the page or the browser.
- A browser that tries `https://` is turned away at once and the screen says so.
- The screen stays on while the address is shown, and the service keeps the processor and the
  Wi-Fi awake, so a sleeping phone is no longer a possible cause.
- The server now serves up to 24 connections at a time (8 before) and closes a connection that
  sends nothing for 10 seconds. A browser keeps spare connections open; with 8 workers those
  could shut a real request out.

What does not protect them:

- **The connection is plain HTTP. It is not encrypted.** Someone on the same network who records
  the traffic can read the code and the files. The phone shows this warning before the start
  button, and the guide repeats it. Use it on a home network or the phone's own hotspot only.

## Code layout

- `core/`: the file engine. It has no Android imports, so the unit tests run on a plain JVM.
- `Device.kt`, `Store.kt`, `Hub.kt`, `JobService.kt`, `Media.kt`, `Opening.kt`, `Thumbs.kt`:
  the Android side without screens.
- `Ui.kt`, `MainActivity.kt`, `HomeScreen.kt`, `BrowseScreen.kt`, `ListScreens.kt`,
  `ToolScreens.kt`: the screens (Jetpack Compose).
- `SmartGuide.kt`: the built-in guide in Tamil and English. It lives in the app, not in
  `shared/…/AppGuides.kt`, so that a change to it does not rebuild the other apps.

Archives use Apache Commons Compress and XZ for Java. Both are plain Java, with no native code.

## Tests

- 72 unit tests in `src/test/` cover names, copy and move, the recycle bin, search, archives
  (including unsafe paths inside an archive), the Wi-Fi server and the day and night hours.
- 12 tests in `src/androidTest/` run on an Android 15 emulator in the workflow: the engine on the
  phone's real storage, and the screens driven by taps.

First complete run: workflow run 49451397825 on 15 December 2026 (commit `d82a5b39c`): 68 unit
tests, lint, the signed file's permission and signer checks, and all 9 emulator tests passed. The
signed file of that run is 8,708,934 bytes and is kept for 30 days as the run's artifact
`Smart-File-Manager-0.1-candidate`. Two builds of the same source do not give the same SHA-256, so
a checksum is only valid for the run it came from. The emulator steps are in
`filemanager/ci/emulator-test.sh`.

Run for 0.2: workflow run 49465963038 on 15 December 2026 (commit `8b88e48fe`): 72 unit tests, lint,
the permission and signer checks, and all 12 emulator tests passed. The signed file of that run
is 8,730,334 bytes, artifact `Smart-File-Manager-0.2-candidate`. The run before it (49465535387)
failed on one lint finding (the window was taken from a cast `LocalContext`; it now comes from
`LocalActivity`).

An emulator run is not a phone test. The emulator cannot show whether the phone's Wi-Fi page
opens on the owner's TV, nor how the new colours look on a real screen.

## The owner's test of 0.1 (15 December 2026) and what 0.2 changes

The owner installed 0.1 on a phone and on an Android TV box (SYNOVO, Android 14). Seen working on
the phone: first start in Tamil, the permission page, home, About, the recycle bin, the name-clash
dialog, the archive view, Wi-Fi transfer switched on. The TV's Wi-Fi page opened in the phone's
browser. **The phone's Wi-Fi page did not open in the TV's browser; the cause is not known.** In a
local run the same server and page work in a desktop Chromium, so 0.2 removes the causes that can
be removed in the app and shows on the phone where a failed try stopped (see "Wi-Fi transfer").
Not yet shown by the owner: a memory card, a USB drive, a computer browser, making archives.

The owner asked for four changes; all are in 0.2:

| Request | Change |
| --- | --- |
| The phone's page does not open from the TV | Reach line and hints on the Wi-Fi screen, screen kept on, wake and Wi-Fi locks, https tries turned away, 24 connections. |
| Extract needs sliding | The actions for ticked items stand in a grid, four to a line, with pictures; Extract is first and works with one tap. |
| Language switch into Settings | Removed from the home bar; a gear on the home bar and a Settings row under Tools lead there. |
| Dull colours; white background; dark at night | White page, stronger colours, coloured round badges; dark from 19:00 to 06:00 by default, with three other choices in Settings. |

The owner also sent a review written by Google Gemini. What was taken from it into 0.2:

- The "keep for" choice is no longer repeated at the top of the recycle bin; one line says how
  long things stay and leads to Settings.
- A long file name is shortened in the middle, so its start and its ending stay readable.
- One-tap Restore and Delete for good on each row of the recycle bin.
- Bookmarks stand right under the storage on the home screen.
- The count on a home badge leaves out index rows whose file is gone, as the list behind it does.
- Theme choice in Settings.

Left for a later version, each needing the owner's decision: a QR code for the Wi-Fi address,
folder sizes and a duplicate finder, built-in text, picture and PDF viewers, batch rename,
`Android/data` through Shizuku, Material You colours.

Not taken: opening an APK with Android's installer. Since Android 8 that needs
`REQUEST_INSTALL_PACKAGES`, which this app must never request (see "What it does not do").
The review's remark that the whole storage is shared over Wi-Fi does not hold for the default:
the app shares the Downloads folder unless the person chooses another folder or "everything".
