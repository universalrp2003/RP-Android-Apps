# Smart File Manager

A file manager for Android phones: Tamil first, English as an option, free, open source, no
advertising and no account. Requested by the owner on 15 December 2026.

**Status: candidate 0.3 (version code 3). Not published.** It has no entry on the website, in the
Tamilan Store catalogue or in `SisterApps.kt`, so the daily update check does nothing yet.

| | |
| --- | --- |
| Folder | `filemanager/app/` |
| Gradle module | `:filemanager` |
| Package | `com.universalrp.smartfiles` |
| Workflow | `.github/workflows/filemanager-candidate.yml` |
| Commit marker | `[filemanager-…-only]` |
| Android | 8.0 (API 26) and later |

## What version 0.3 does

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
  its browser. A browser that changes the address to https by itself is answered too (0.3).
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
- The session cookie is `HttpOnly` and `SameSite=Strict`, and `Secure` when it was given over
  https. A sign-in made over https is not accepted on the plain form, nor the other way round.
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
- In 0.2 a browser that tried https was turned away at once and the screen said so in red.
  0.3 answers it instead; see the next part.
- The screen stays on while the address is shown, and the service keeps the processor and the
  Wi-Fi awake, so a sleeping phone is no longer a possible cause.
- The server now serves up to 24 connections at a time (8 before) and closes a connection that
  sends nothing for 10 seconds. A browser keeps spare connections open; with 8 workers those
  could shut a real request out.

A browser that uses https by itself (added in 0.3):

- Some browsers change a typed address to https, or fill in the https form from their history.
  A plain server cannot send such a browser back to http: the browser speaks TLS before it says
  anything the server could answer. In 0.2 the only way through was to type `http` by hand.
- 0.3 answers TLS on the same port. The server looks at the first byte of a connection: `0x16`
  begins a TLS greeting, anything else is plain HTTP. `core/TlsChannel.kt` does the encryption on
  top of the open connection with the platform's `SSLEngine`; TLS 1.3 and 1.2 only, AEAD
  ciphers only. No library was added and no permission.
- The certificate (`core/SelfSigned.kt`) is the phone's own: an EC P-256 key and an X.509
  certificate for the phone's Wi-Fi address, signed with that same key, made anew at every
  start, valid for a year, kept in memory only and dropped when Wi-Fi transfer is switched off.
- Nobody outside the phone has signed it, so **the browser shows a certificate warning** and the
  person has to choose "Advanced" and then "Continue" (the words differ between browsers). The
  phone's screen says so while a browser waits there, in the normal colour, not in red, and the
  line goes away as soon as any request is answered. Once https is in use the screen shows the
  certificate's SHA-256, which can be compared with what the browser shows.
- A phone that cannot make the certificate goes on as 0.2 did: plain form only, and the red line.

What does not protect them:

- **The address the phone shows is plain HTTP. It is not encrypted.** Someone on the same network
  who records the traffic can read the code and the files. The phone shows this warning before
  the start button, and the guide repeats it. Use it on a home network or the phone's own hotspot
  only.
- **The https form is encrypted but not verified.** It keeps out someone who only listens. It
  does not keep out someone on the same network who answers in the phone's place with another
  self-made certificate: the browser shows the same warning for both, and only a comparison of
  the SHA-256 would tell them apart. So https is a way in for a browser that insists on it, not
  a reason to use Wi-Fi transfer on a network that is not trusted. The app does not say more
  than that anywhere.
- Accepting the warning teaches a habit that is unsafe on the open internet. The phone's text
  therefore names the reason (the certificate is the phone's own) and the plain address stays
  the first choice.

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

- 86 unit tests in `src/test/` cover names, copy and move, the recycle bin, search, archives
  (including unsafe paths inside an archive), the Wi-Fi server in its plain and its https form,
  the certificate and the day and night hours.
- 13 tests in `src/androidTest/` run on an Android 15 emulator in the workflow: the engine on the
  phone's real storage (including a 2 MB file sent and taken over https with Android's own TLS
  code), and the screens driven by taps.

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

Run for 0.3: workflow run 49474072250 on 15 December 2026 (commit `718540148`): 86 unit tests, lint,
the permission and signer checks, and all 13 emulator tests passed. The signed file of that run
is 8,730,334 bytes, artifact `Smart-File-Manager-0.3-candidate`; the permissions are the same nine
as in 0.2. The run before it (49473271083) built and passed everything except one screen test
that still looked for the text "Version 0.2". The on-device test
`aBrowserThatUsesHttpsIsAnsweredWithThePhonesOwnCertificateOnAndroid` passed in both runs, so the
https answer works with Android 15's own TLS code, not only with the build machine's. Whether
the https lines of the Wi-Fi screen were drawn in the emulator is not known: that part of the
screen test runs only when the emulator has a local network address, and the run's log cannot
be read from here.

An emulator run is not a phone test. The emulator cannot show whether the phone's Wi-Fi page
opens on the owner's TV, what the TV's browser does at the certificate warning, nor how the
colours look on a real screen.

## The owner's test of 0.2 (15 December 2026) and what 0.3 changes

The owner installed 0.2 on the phone and sent ten screenshots and one photo of the TV with the
words "The https auto fill problem". What the pictures show:

- 10:45: "No other device has reached this one yet".
- 10:46 and 10:47: the TV (192.168.10.104) reached the phone (192.168.10.100, port 8080), the red
  https line is shown, no device is signed in. So the TV's browser was sending https.
- 10:48: the phone's sign-in page is open on the TV (a Sony Bravia; which browser is not known).
- 10:49: the TV has signed in and has sent a file. **The red https line is still there.**

So the cause that 0.1 and 0.2 left open is known for this TV: its browser uses https for the
typed address until `http` is typed in full. Two faults followed from that, and 0.3 changes both:

| Seen | Change in 0.3 |
| --- | --- |
| The browser's https try cannot succeed | The phone answers https on the same port with its own certificate (see "A browser that uses https by itself"). |
| The red line stays after a successful sign-in | The line is shown only while a browser is waiting at the certificate warning and nothing has been answered since. |

Decided without asking the owner, because the alternative was to leave the fault as it was: to
answer https with a self-signed certificate at all. Its cost is the browser's warning page. It
can be removed by passing `offerEncrypted = false` in `Hub.startWifi`.

Not known, and not shown by any test here:

- Whether the owner's TV browser lets a person go on past a certificate warning. A browser that
  does not offers no way in over https, and `http` must still be typed by hand there.
- Whether a browser that used to fall back to http silently after a failed https try now stops
  at the warning instead. Desktop Chromium was the only real browser tried (a local run on the
  build machine: it refuses the certificate by default, and the whole page works over https once
  the certificate is accepted).

### The owner's answer: the browser is TV Bro, and `http` was typed by hand

The owner answered after 0.3 was built (not yet after trying it): at 10:48 the page opened
because `http` was typed by hand, and the TV's browser is TV Bro. TV Bro's source
(`github.com/truefedex/tv-bro`, read at commit `56f86b6a`, version 3.2.1; the version on the
owner's TV is not known) explains the pictures:

- `UrlInputResolver.resolve` puts `https` in front of every typed address that has no scheme.
  That is the "https auto fill": it is the browser's rule, not a setting of the phone or the TV.
- With TV Bro's WebView engine a certificate that cannot be verified leads to its page
  "Connection is not secure" with the buttons "Back to safety" (focused first) and "Details".
  "Details" uncovers "Continue. I understand the risk", which loads the page again and accepts
  that one certificate. So 0.3 should open there after those two presses.
- With TV Bro's GeckoView engine the same error page has no way to continue. There `http` must
  still be typed by hand, as with 0.2.
- With 0.2 the https try was closed at once; the browser reports that as a failed handshake and
  shows the same page without "Continue", which matches what the owner met.

This was read, not run: TV Bro was not installed or started anywhere here, and which of its two
engines the owner's TV uses is not known.

`tools/crypto_posture_inventory.py` records the two server-side files under `inbound_tls_server`
and keeps them out of the check that no outgoing connection chooses its own TLS parameters; a
test fails if a third file is exempted or if one of the two starts to act as a client.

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
