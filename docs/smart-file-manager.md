# Smart File Manager

A file manager for Android phones: Tamil first, English as an option, free, open source, no
advertising and no account. Requested by the owner on 15 December 2026.

**Status: candidate 0.1 (version code 1). Not published.** It has no entry on the website, in the
Tamilan Store catalogue or in `SisterApps.kt`, so the daily update check does nothing yet.

| | |
| --- | --- |
| Folder | `filemanager/app/` |
| Gradle module | `:filemanager` |
| Package | `com.universalrp.smartfiles` |
| Workflow | `.github/workflows/filemanager-candidate.yml` |
| Commit marker | `[filemanager-…-only]` |
| Android | 8.0 (API 26) and later |

## What version 0.1 does

- Shows folders with a path bar: a tap on any step jumps there.
- Up to eight tabs.
- Copy, move, delete and rename in the background, with progress, pause, resume and stop.
- Asks when a name is already there: keep both, skip, or replace.
- Recycle bin, kept for 7, 15 or 30 days, or until emptied.
- Search by name, with `*` and `?`.
- Home screen with storage bars, file kinds, Downloads, recent files and bookmarks.
- Memory card and USB drive, when Android has mounted them.
- Opens and extracts ZIP, 7z, TAR, TAR.GZ, TAR.BZ2 and TAR.XZ. Makes ZIP, 7z, TAR and TAR.GZ.
- File details with MD5, SHA-1, SHA-256 and SHA-512.
- Wi-Fi transfer: a page that a computer on the same network opens in its browser.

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

- The server answers only computers on the local network.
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

- 68 unit tests in `src/test/` cover names, copy and move, the recycle bin, search, archives
  (including unsafe paths inside an archive) and the Wi-Fi server.
- 9 tests in `src/androidTest/` run on an Android 15 emulator in the workflow: the engine on the
  phone's real storage, and the screens driven by taps.

First complete run: workflow run 49451397825 on 15 December 2026 (commit `d82a5b39c`): 68 unit
tests, lint, the signed file's permission and signer checks, and all 9 emulator tests passed. The
signed file of that run is 8,708,934 bytes and is kept for 30 days as the run's artifact
`Smart-File-Manager-0.1-candidate`. Two builds of the same source do not give the same SHA-256, so
a checksum is only valid for the run it came from. The emulator steps are in
`filemanager/ci/emulator-test.sh`.

An emulator run is not a phone test. Nobody has yet run this app on a real phone, with a real
memory card or USB drive, or against a real computer browser.
