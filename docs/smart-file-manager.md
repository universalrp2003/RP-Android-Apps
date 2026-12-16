# Smart File Manager

A file manager for Android phones and televisions: Tamil first, English as an option, free, open source, no
advertising and no account. Requested by the owner on 15 December 2026.

**Current release: 0.9 (version code 9)** — [Smart File Manager 0.9](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/smart-file-manager-v0.9): [`Smart-File-Manager-v0.9.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/smart-file-manager-v0.9/Smart-File-Manager-v0.9.apk), 18,415,119 bytes; SHA-256 `88325122011d26458163838d2a6f0ef9715c07f1e9fdcd0992dd997f75adf5bc`. Published 2026-12-16T02:47:59Z (release 484187194, asset 888317391, publication run 49704549285). Exact candidate from run 49702555583, source `e4b6e1cea52a9389cc205349c52cabc8940f4c32`.

[Changes and precautions](../releases/smart-file-manager-v0.9.md) · [Publication receipt](smart-file-manager-v0.9-publication-receipt.json). The website and Tamilan Store 0.27+ feed (`catalog-v9.json`) use the same APK. The previous test build was tried by the owner; a physical phone or TV test of the exact published 0.9 file was not reported.

**Settings and privacy:** Built-in viewers default to on. When off, Android opens a compatible installed viewer with read access to the chosen file. Usage Access is optional and only used to include app data and cache in Top 10. Android handles biometric or device authentication. The lock does not prevent screenshots or encrypt shared files. Private vault holds AES-256 ZIP copies in app-private, non-backed-up storage. Originals remain in place; clearing app data or uninstalling removes the copies. Keep backups. ZIP entry names are not encrypted.

**Previous release: 0.8 (version code 8) is published on GitHub since 15 December 2026, 14:55 UTC** as [`smart-file-manager-v0.8`](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/smart-file-manager-v0.8) (release 483399824, publication run 49568917511; never dispatch `filemanager` for this tag again). The website, the Pages mirror and `catalog-v9.json` previously named 0.8. The owner installed the candidate on his phone and wrote "All perfect you can publish both everywhere" (the other one is Animal Sounds 0.23). What follows in this paragraph is the history of 0.7 and 0.5. 0.7 (version code 7) was published the same day, 12:52 UTC, as [`smart-file-manager-v0.7`](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/smart-file-manager-v0.7) (release 483222628, publication run 49544231025). The owner tested the 0.7 candidate on his phone and wrote "Its works now you can publish it everywhere"; installation through Shizuku is left out on his word ("Leave 3 now"). What follows in this paragraph is the history of 0.5. 0.5 (version code 5) was published the same day as [`smart-file-manager-v0.5`](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/smart-file-manager-v0.5). **On the website since 15 December 2026** (card, table row, Pages mirror, `catalog-v9.json`) and in **Tamilan Store 0.27**, published the same day as [`tamilan-store-v0.27`](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamilan-store-v0.27) (run 49513230357; 24,863,214 bytes; SHA-256 `086e5153…5b2a`). See "The owner's test of 0.5 and its publication". The owner tried 0.4, asked for
publication, and Play Protect blocked 0.4 on his phone; 0.5 is the test of whether the install
permission was the cause (see "The owner's test of 0.4"). Version 0.5 was built before the app had an entry in `SisterApps.kt`, so its daily update check
does nothing; a later version is the first that can announce an update. The notice of 0.5 also reads
`catalog-v2.json`, which is held at the 13 apps of Store 0.13 and does not name this app. The
0.6 candidate corrects both (see "Version 0.6").

| | |
| --- | --- |
| Folder | `filemanager/app/` |
| Gradle module | `:filemanager` |
| Package | `com.universalrp.smartfiles` |
| Workflow | `.github/workflows/filemanager-candidate.yml` |
| Commit marker | `[filemanager-…-only]` |
| Android | 8.0 (API 26) and later |

## Version 0.8 (published 15 December 2026)

**The owner's test of the 0.8 candidate (four pictures, 20:10; one phone, dark theme, English).**
The folder "Download" with two folders ticked, both in view above the actions, "2 selected · 0 B"
and their names written over Copy, Move, Delete, Compress and Details; the same folder with the
green line "Done / Moved to the recycle bin: 1 item"; the recycle bin with "Done / Restored:
1 item"; the Wi-Fi page with the block "No Wi-Fi router? Other ways" and the button "Open the
hotspot settings". He wrote "All perfect you can publish both everywhere". Not shown: the video
player, a transfer over a hotspot, the hotspot button pressed, a copy, an extract, a rename, a
failure line, the Tamil texts, a television, Play Protect's answer for 0.8. The pictures show
his own folder names; they are not on the website (he was not asked).

Publication: pin and notes in PR #330; tag `smart-file-manager-v0.8` on `ed69a5c3`;
verification-only run 49568674268; publication run 49568917511 (once); release 483399824,
published 2026-12-15T14:55:31Z. The published file is the candidate's file, byte for byte.

The candidate: workflow run 49552119628 on
15 December 2026, commit `ed69a5c3`, passed at its first attempt: 111 unit tests, lint, the nine
permissions, the signer, 25 emulator tests on Android 15 (19 of the screens, 4 of the engine, 2
of the file chooser) and the update from the published 0.7 without removing it. Signed file
`Smart-File-Manager-v0.8.apk`: 8,878,538 bytes, SHA-256
`abe42851a2eea3787edaf6814015d5127413ff5db5044077c10c5e992e812f79`; artifact
`Smart-File-Manager-0.8-candidate` (id 16886085608, zip SHA-256
`33a04bf95351fd0aada97f62985f05c02a1bcd98d6b2e44cfd18ef829b6be7e3`), kept 30 days.

The owner wrote on 15 December 2026, 18:36, with pictures of 0.7 on his phone (folder
"Download", one `.zip` file ticked): the ticked file "hiding behind the option selection menu";
"every action done need to show done message"; "If no wifi how to transfer files other way? like
ftp are somthing for transfer file via internet maybe hotspot"; "Maybe you can add video player
also". (His fifth point, the silent update notice of Animal Sounds, is another app and has a
round of its own.)

1. **The ticked row stays in view.** The actions take the lower third of the screen and the
   list gets shorter by that much, so a row near the bottom lay out of view. `KeepTickedInView`
   (`Ui.kt`) moves the list when its height changes or another row is ticked, until the row
   that was ticked last stands above the actions. A finger that scrolls afterwards is left
   alone. "Select all" moves nothing. The same holds in the lists of one kind of file, the
   recent files and the search. The names of what is ticked (the first three) also stand in a
   line above the actions (`selectionNames`), so an action is never taken blind.
2. **Every action says "done".** The line at the bottom of the screen has three tones
   (`Tone` in `Ui.kt`): a plain word (grey, four seconds), **done** (green, a tick, the word
   "Done" / "முடிந்தது" and what was done, six seconds), and a failure (the colour of an error,
   "This did not work"). Copy, move, delete, move to the bin, restore, empty the bin, extract
   and compress answer through `MainActivity.tellFinished` and `doneText`; rename, new folder
   and bookmark answer where they happen. In 0.7 only extract and compress said anything
   ("Ready: name"), in the grey of every other line, and a copy that ended said nothing. When
   every file of a copy was skipped the line says that nothing was changed, not "done". A
   screen reader reads the line by itself. On the Tasks page the line stays away as before:
   that page shows each task's end.
3. **Without a Wi-Fi router.** Nothing in the transfer had to change: since 0.1
   `Device.localAddress` also takes the address of the phone's own hotspot, so the transfer
   works over a hotspot with no router and no internet. The owner could not know that; the page
   only said so after a failed start. The Wi-Fi page now has a block "No Wi-Fi router? Other
   ways" (`wifiOtherWays`) with three ways: this phone's hotspot, the other phone's hotspot,
   and "Share" for a device that shares no network or is far away (Bluetooth or Quick Share
   beside you; WhatsApp, e-mail or Drive far away). A button opens Android's page with the
   hotspot switch (`Opening.hotspotSettings`; the app cannot switch the hotspot on itself and
   holds no permission for it). Over a hotspot the link of the message works only when the
   other device has internet through the phone's mobile data; otherwise the address is typed.
   **Not built, and why:** an FTP server (browsers no longer open FTP, so the other device
   would need an FTP app; FTP sends its password and the files unencrypted; the browser page
   already takes and sends files); a transfer of this app's own over the internet (two phones
   on mobile data cannot reach each other directly, so it needs a server in between that
   somebody runs and pays for and through which the files pass; the project has none, and
   GitHub Pages cannot be one).
4. **A video player** (`VideoScreen.kt`). A tap on an MP4, M4V, 3GP, WebM, MKV or MOV file
   plays it inside the app with Android's own `MediaPlayer` on a `SurfaceView`: no library, no
   new permission, nothing leaves the phone. Play and pause, a bar to jump, the time, next and
   previous video of the folder, "Open with". A tap on the picture shows or hides the buttons;
   while it plays they go away after five seconds and Android's bars with them, so the picture
   has the whole screen. The screen stays on while it plays. It pauses when the app leaves the
   screen and when a call or another player takes the sound. Turning the phone goes on from the
   same place (`ui.videoPlace`). A file the device cannot decode says so and offers another
   app; AVI, FLV, WMV and MPEG files go to another app at once. It does not play in the
   background, has no subtitles, no choice of sound track and no speed setting.

The permissions are the same nine. The update test of the workflow now starts from the
published 0.7 (it started from 0.5).

**Tested by the workflow (emulator, Android 15):** a copy, a move to the bin and a rename each
show the green line with their own words; a row at the bottom of a folder of fifty files is
ticked and then stands above the actions, with its name over them; a six-second H.264 video
starts by itself, pauses, shows its length and its place in the folder, goes to the next one,
and a file that only has a video's name says so and offers another app; the Wi-Fi page shows
the block of other ways and the hotspot button. **Not tested by the workflow:** a real phone
or television (for the owner's phone see above). The video player has played one small H.264 file on an emulator
only; which of a phone's own videos it plays depends on that phone's decoders. The hotspot way
was not tried on any device: the emulator has no hotspot, and the claim rests on the address
rule in `Device.kt`. The hotspot settings button was not pressed on a real phone; a phone
without that page gets Android's network page instead.

## Version 0.7 (published 15 December 2026)

**The owner's test of the 0.7 candidate (two pictures, 18:13).** WhatsApp ("Message yourself"):
the file `Smart-File-Manager-v0.7.apk` forwarded at 18:12 and, a minute later, the message of
"Address and code" with a link preview of the website page, the whole first line as one link,
"Code: 564 777" and the plain address last (again with only its numbers linked). Brave on the
same phone: `192.168.10.100:8080` with the phone's own Wi-Fi page asking for the code. The
device name on that page is `2406ERN9CI`. So the link, the website page and the step on to the
phone work in WhatsApp and Brave on that phone. Not shown: a second device, an SMS app, the
code entered, a file taken, Play Protect's answer for 0.7.

Publication: pin and notes in PR #326; tag `smart-file-manager-v0.7` on `3c265c57`;
verification-only run 49544120295; publication run 49544231025 (once). The published file is
the candidate's file, byte for byte.


**The owner's test of the 0.6 candidate (15 December 2026, two pictures, 17:31 and 17:36).** He
installed the 0.6 candidate on the phone. The Wi-Fi transfer page shows both new buttons, and
"Address and code" sent the message to WhatsApp twice (codes 679 305 and 142 983); a third
message held the address alone. In all three WhatsApp made a link of `192.168.10.100` only: the
`http` before it and the `:8080` after it stayed plain text. A press on that link asks the
phone at port 80, where nothing answers. His words: "not easy click and open, need to cut the
text then paste". The sharing works; the link does not.

What 0.7 changes:

- **The message begins with a link of the official website**, for example
  `https://universalrp2003.github.io/RP-Android-Apps/wifi.html#192-168-10-100-8080`. A message
  app makes one whole link of an https address with a name. The page `site/wifi.html` reads the
  part after `#` in the browser and goes on to `http://192.168.10.100:8080/`.
- The part after `#` is never sent to the website (a browser keeps it to itself), and the page
  fetches nothing. The page accepts only an address of a home network (10.x, 172.16 to 172.31,
  192.168.x) with a port from 1024 up, so the link cannot send anyone to another website.
  `core/WifiInvite.kt` holds the same rule; an address outside it is sent as in 0.6.
- The plain address is still in the message, in the last line, for a device without internet:
  the website's page cannot load there. WhatsApp will again make a half link of it; the line
  says to type it.
- The page uses `location.replace`, so the browser's Back button returns to the message.
- Limits: the receiving device needs internet for the link, must be on the same Wi-Fi, and the
  transfer must be on. When the phone cannot be reached the browser shows its own error page,
  not a page of ours.
- Why not another way: a port below 1024 (so that the half link would work) needs root; a name
  service such as nip.io puts a third party between the two devices and many routers refuse
  its answers; a `.local` name is not resolved by most Android browsers.

Tests: 111 unit tests (six for the message and the link). Six browser tests in
`tools/website-tests/usability.mjs` drive `wifi.html` in headless Chromium: it goes on to the
phone's address (also when the page is served under the website's https address), accepts the
three home ranges, refuses 25 other inputs without any request outside the website, is readable
at four widths and at 200% text, passes the accessibility rules, and without JavaScript tells
the person to type the address. Run in this workspace on 15 December 2026: 30 of 30 browser
checks passed. Not tested anywhere: WhatsApp or an SMS app showing the new link, and a real
phone browser going from the website page to a real phone.

**Candidate run 49538673584** (15 December 2026, commit `3c265c57`): 111 unit tests, lint, the
same nine permissions, the signer check, 22 emulator tests on Android 15 and the update from
the published 0.5. File `Smart-File-Manager-v0.7.apk`, 8,845,770 bytes, SHA-256
`c0f7e652c45ae14f95117ea03713b48a824260ac02d358d9ddeafca93f310650`; artifact
`Smart-File-Manager-0.7-candidate` (id 16879099616, kept 30 days). Website checks run
49538673583 on the same commit: 30 browser checks. The 0.6 candidate is replaced by this one and
is not to be published.

## Version 0.6 (candidate, not published)

Asked for by the owner on 15 December 2026 (16:29, with a picture of the Wi-Fi transfer page and
the address circled): the address must go out through SMS, WhatsApp or any other app, so that
the other person presses it instead of typing it.

- **Wi-Fi transfer page, two new buttons under the address and the code.** "Share the address"
  (`wifiShare`) sends the address without the code; "Address and code" (`wifiShareCode`) sends
  both. Android's own chooser lists the apps. The words come from `core/WifiInvite.kt`: the
  address stands alone on the first line, because a message app makes a link only of an address
  it can find the end of. A note under the buttons says who can see the folder when both are
  sent. Two buttons, not one: the code is the only lock on the page, and a message can be
  forwarded; the person who sends decides.
- **Limits that the button does not change.** The address works only on the same Wi-Fi (or the
  phone's own hotspot) and only while the transfer is on. A person in another place cannot open
  it. Some message apps make no link of an address that begins with `http` and a number; then
  the receiver copies the line into the browser.
- **"Open with another app" for an app file: the words are corrected.** 0.5 said the other app
  "can install it". On the owner's phone CX File Explorer only showed what was inside. The
  dialog and the guide now say that the other app may offer to install or may only show the
  inside, and that the phone's own file app is the way to install. The function is unchanged.
- **The update notice can work for the first time.** `DailyWebsiteUpdateNotice` reads
  `catalog-v9.json` for this app (`updateFeedFor`); `catalog-v2.json` stays at 13 apps and never
  named it. All other apps read the same feed as before. 0.6 is the first version built with
  the `SisterApps.kt` entry. Proven only by reading the code: a notice appears only when a
  version newer than the installed one is in the feed, so 0.6 can first show one for 0.7.
- **The workflow now updates the published 0.5 to the candidate** on the emulator (same owner
  id before and after, all files access kept, the app opens) instead of a fresh install only.
- Not in 0.6: installing app files (through Shizuku or otherwise). The owner answered on
  15 December 2026 ("Leave 3 now"): leave it out for now. Do not ask again unless he raises it.

**Candidate run 49530137007** (15 December 2026, commit `a66b6e30a4ce7de49894bcd2e354ffb0417a55fc`):
108 unit tests, lint, the permission check (the same nine as 0.5, `REQUEST_INSTALL_PACKAGES`
absent), the signer check, 22 emulator tests on Android 15 (EngineOnDeviceTest 4, ScreensTest
16, PickTest 2) and the update from the published 0.5. File `Smart-File-Manager-v0.6.apk`,
8,845,770 bytes, SHA-256 `ce9e1ef9155aeefa135b89a45e81a05b5ff819c814ab7103197e90ecb7809451`;
artifact `Smart-File-Manager-0.6-candidate` (id 16875545518, kept 30 days). The size is the same
number as 0.5 to the byte; the hash differs, and the workflow read version code 6 and name 0.6
from the file. The artifact could not be downloaded into this workspace, so the file was not
opened here.

Two earlier runs failed in the new update step and nowhere else: 49526176824 and 49528158522.
Android's question about notifications, left open by the first start of 0.5, stayed on top of
the app's task, and the start after the update brought only that question forward. The script
now grants the notification permission before the first start, as a person would answer. Each
run builds its own file with its own hash (`fb0328cf…`, `13c67550…`, `ce9e1ef9…`); only the
file of run 49530137007 is the candidate.

What the emulator test does and does not show for the new buttons: both buttons are on the page
when the transfer is on, and the words of the message are unit-tested. The buttons were **not
pressed** in the test (the chooser belongs to Android and leaves the app), so no message was
sent, and no message app has shown whether it makes a link of the address. The owner's phone is
the test for that.

## What version 0.5 does

- Shows folders with a path bar: a tap on any step jumps there.
- Up to eight tabs.
- Copy, move, delete and rename in the background, with progress, pause, resume and stop.
- Asks when a name is already there: keep both, skip, or replace.
- Recycle bin, kept for 7, 15 or 30 days, or until emptied (chosen in Settings). One tap on a
  row restores an item or deletes it for good; a tap on the row ticks several.
- Search by name, with `*` and `?`.
- Home screen with a card for each storage, bookmarks under it, and one block of coloured round
  badges: the file kinds, Downloads, recent files, and (0.4) the recycle bin, Wi-Fi transfer,
  tasks and Settings, three to a line.
- Remembers the place (0.4): the home screen, every folder, every list of one kind of file and
  the search come back where they were left, and with a TV remote or a keyboard the cursor
  returns to what was opened.
- Opens pictures, audio files and text files inside the app (0.4); text can be changed and
  saved. Everything else goes to another app, and "Open with" sends any file there.
- Shows the name, version and package of an app file (`.apk`) and hands it to another app that
  can install it (0.5). The "Install" button of 0.4 is gone; see "The owner's test of 0.4".
- Appears on a television's home screen and works with a remote control (0.4).
- Lets another app ask the person for files (0.4); see "Choosing files for another app".
- Memory card and USB drive, when Android has mounted them.
- Opens and extracts ZIP, 7z, TAR, TAR.GZ, TAR.BZ2 and TAR.XZ. Makes ZIP, 7z, TAR and TAR.GZ.
  Extract is the first action when an archive is ticked: one tap puts everything into a new
  folder in the same place.
- File details with MD5, SHA-1, SHA-256 and SHA-512.
- Wi-Fi transfer: a page that a computer, a TV or another phone on the same network opens in
  its browser. A browser that changes the address to https by itself is answered too (0.3).
  Every file on that page has a "Download" button (0.4).
- Colours, chosen in Settings: white by day and dark from 19:00 to 06:00 by the phone's clock
  (the default), or the phone's own dark mode, or always white, or always dark.
- Language (Tamil or English) is chosen in Settings; the permission page of the first start has
  its own language button.

## What it does not do

- It does not install apps and cannot open Android's installer: it does not request
  `REQUEST_INSTALL_PACKAGES` (0.4 did, and Play Protect blocked 0.4). On a device with no other
  app that installs, such as a television without a file app, an app file cannot be installed
  from here.
- It has no PDF or office viewer; those files open in another app. Its video player (0.8) plays
  what the device's own decoders play, in the foreground only, without subtitles.
- It has no FTP server and no transfer of its own over the internet (see "Version 0.8" for why).
- Its audio player stops when the page or the app is left. It does not play in the background,
  has no playlist of its own, no equalizer and no notification.
- It does not offer a whole folder to another app (Android's "choose a folder" question).
- It cannot open `Android/data` and `Android/obb`. Android closes them to every app.
- It does not open RAR files.
- It does not open password-locked ZIP files and does not make password-locked archives.
  It opens a 7z file that has a password.
- On Android 8 to 10 it can read a memory card but cannot change it.
- It has no cloud storage and no network drives (SMB, FTP, WebDAV).
- It has no screen made for a television only: a television shows the phone's screens, moved
  through with the remote control.
- It has no storage analysis, no duplicate finder and no list of installed apps.

## Permissions

**Why Play Protect accepted Tamilan Store but blocked 0.4 (the owner's question, 15 December
2026).** Google does not publish the rule, so this is the likely reason and not a known one.
Tamilan Store holds the install permission with three ordinary ones (internet, notifications,
and the old storage permission that Android 11 and later ignore). 0.4 held the install
permission together with all files access (`MANAGE_EXTERNAL_STORAGE`). An app that can read
every file and can also start installations has the shape of an app that fetches and installs
other apps unseen. What is measured: 0.4 with both was blocked, 0.5 without the install
permission passed on the same phone, the same day, with the same signing key. One test with one
change supports the explanation; it does not prove it.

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

`REQUEST_INSTALL_PACKAGES` was in 0.4 only. It must not come back without a new decision by the
owner and a way past Play Protect; the workflow fails when the release file carries it.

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
- A download uses a ticket (0.4): a word that names one file for ten minutes and nothing else.
  See "Download tickets".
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
- `Device.kt`, `Store.kt`, `Hub.kt`, `JobService.kt`, `Media.kt`, `Opening.kt`, `Thumbs.kt`,
  `Picker.kt`: the Android side without screens.
- `Ui.kt`, `MainActivity.kt`, `HomeScreen.kt`, `BrowseScreen.kt`, `ListScreens.kt`,
  `ToolScreens.kt`, `Viewers.kt` (picture, audio, text): the screens (Jetpack Compose).
- `PickActivity.kt`: the file chooser that other apps open.
- `SmartGuide.kt`: the built-in guide in Tamil and English. It lives in the app, not in
  `shared/…/AppGuides.kt`, so that a change to it does not rebuild the other apps.

Archives use Apache Commons Compress and XZ for Java. Both are plain Java, with no native code.

## Tests

- 108 unit tests in `src/test/` (105 in 0.5; counted by `@Test` in the sources) cover the words
  of the Wi-Fi invitation (0.6), names, copy and move, the recycle bin, search, archives
  (including unsafe paths inside an archive), the Wi-Fi server in its plain and its https form
  (with the download tickets of 0.4), the certificate, the day and night hours, reading and
  saving text files, and the kinds of file another app may ask for.
- 25 tests in `src/androidTest/` (22 until 0.7; 0.8 adds the "done" line, the ticked row above
  the actions, and the video player) run on an Android 15 emulator in the workflow: the engine on the
  phone's real storage (including a 2 MB file sent and taken over https with Android's own TLS
  code), the screens driven by taps (with the three viewers, the install dialog, the home
  block and the returning cursor), and the file chooser as another app opens it.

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

Run for 0.4: workflow run 49488162886 on 15 December 2026 (commit `bad4b12f5`): 104 unit tests,
lint, the permission and signer checks, and all 22 emulator tests passed (4 engine, 16 screens,
2 file chooser). The signed file of that run is 8,845,730 bytes, artifact
`Smart-File-Manager-0.4-candidate`; it carries the nine permissions of 0.3 and
`REQUEST_INSTALL_PACKAGES`. Two runs before it failed: 49486247572 did not compile (the new
parameter of a list row took the place of the row's trailing buttons), and 49486716398 passed
everything except one new screen test, which pressed Back before the opened screen was drawn
and so closed the app; the test now waits, the app was not changed for it. What the emulator
showed: a WAV file played and paused in the built-in player, a PNG was shown and stepped, a
text file was changed and saved, the install dialog asked for Android's permission page, the
home page kept its scroll place, the cursor returned to the opened folder and to the opened
storage card when the emulator was put out of touch mode, and the chooser gave back exactly
the ticked files with read access. What it did not show: Android's installer itself, any
real television, a remote control, TV Bro, or PulseEQ taking songs from the chooser.

Run for 0.5: workflow run 49496818187 (commit `23a54eb76`), first attempt: 105 unit tests, lint,
the permission check (nine permissions, `REQUEST_INSTALL_PACKAGES` absent), the signer check
and 22 emulator tests (EngineOnDeviceTest 4, ScreensTest 16, PickTest 2). File
`Smart-File-Manager-v0.5.apk`, 8,845,770 bytes, SHA-256
`c3039848194d6c4358db01245f5b19abc931d1bf649cf9d6dd5b1c4d0c424aa6`; artifact
`Smart-File-Manager-0.5-candidate` (id 16859261456). The emulator has no Play Protect, and
"Open with another app" was not pressed in the test (it leaves the app): the owner's phone is
the test for both.

An emulator run is not a phone test. The emulator cannot show whether the phone's Wi-Fi page
opens on the owner's TV, what the TV's browser does at the certificate warning, nor how the
colours look on a real screen.

## The owner's test of 0.5 and its publication (15 December 2026)

The owner opened `Smart-File-Manager-v0.5.apk` from CX File Explorer on the phone, over the
installed 0.4, and sent thirteen pictures (14:13 to 14:16):

- CX's dialog: "com.universalrp.smartfiles 0.5 (5), Installed version 0.4 (4)", "UPDATE"; the
  checksum file with `c3039848…424aa6`.
- **Google Play Protect: "App scan recommended. Play Protect hasn't seen this app before"**, and
  after "Scan app": **"This app looks safe. You can continue to install it."**
- In the app: the home grid, the built-in picture viewer, Settings, About with "Version 0.5",
  the new permission sentence and three links, the Wi-Fi transfer page before and after it was
  switched on, the app-file dialog with "Open with another app".

He wrote: "All ok but without apk installation how its not useful our like case , i will do
multiple apk installation thats ok now you can publish now everywhere after few days use google
play maybe remove the warning , use this wanted screenshot for website and tamilan application
store". And then: "If i click apk than open with another app it just opens look inside".

What this shows:

- The build without `REQUEST_INSTALL_PACKAGES` was accepted where the one with it was blocked,
  on the same phone on the same day. That is strong evidence that the permission was the cause;
  it is one phone and one day, not a statement by Google.
- **"Open with another app" is of little use on his phone.** The last picture is CX File
  Explorer showing the folders inside the APK. So the file went to CX (as the only other app that takes
  an app file, or chosen from a list; he did not say), and CX showed what is inside it instead
  of offering to install, although CX does install an app file tapped in its own list.
  Smart File Manager did what it was written to do, but the sentence in its dialog
  ("another app that can install it") promises more than that. **For the next version:**
  correct the sentence, or take the button out; and decide with the owner whether to offer
  installation through Shizuku, which needs no install permission (he uses Shizuku with TV
  Guard already). He needs APK installation on the TV; 0.5 does not give it.

Publication of 0.5 as `smart-file-manager-v0.5`, the same file as the candidate:
`tools/publish_approved_tv_candidates.py` has a `filemanager` pin (run 49496818187, source
`23a54eb7`, artifact 16859261456, archive SHA-256 `c26c90a9…5bd18e`), the record is
`docs/smart-file-manager-v0.5-publication-authorization.json`, the notes are
`releases/smart-file-manager-v0.5.md`. The publisher refuses a file that carries
`REQUEST_INSTALL_PACKAGES`. The order is the one of TV Guard (`AGENTS.md`, "TV Guard 1.5.10
published"): merge with a merge commit, verification-only dispatch, tag by hand, one
publication dispatch, then the website.

**Done on 15 December 2026:** PR #319 (merge commit `503543c1`) → verification-only run
49503079301 → tag `smart-file-manager-v0.5` pushed by hand onto `23a54eb7` → publication run
49503219285, dispatched once. Release 482924454, published 2026-12-15T09:01:35Z; asset
`Smart-File-Manager-v0.5.apk` (id 884232975), 8,845,770 bytes, GitHub's digest
`sha256:c3039848…424aa6`, equal to the candidate. **Never dispatch the publisher for this tag
again.**

**The website and the Tamilan Store (15 December 2026, same day).** The owner wrote: "no need to
hide anything in screenshot you can use it its just wifi ip address and phone storage details you
can publish website and new application store build and publish it". Done in one round, because
the two belong together: the website's cards are checked against the Store feed, and the
published Store 0.26 refuses a feed that names an app it does not know
(`LiveCatalog.validate`).

- New feed `site/catalog-v9.json` with 20 apps; `catalog-v8.json` keeps the 19 apps of Store 0.26
  (`tools/build_store_catalog.py`, `test_store_v9_adds_only_smart_file_manager`).
- Tamilan Store 0.27 (version code 29): reads `catalog-v9.json` and falls back to v8, v7, v6, v5;
  bundled list of 20 apps; `<queries>` entry for `com.universalrp.smartfiles`; six of the owner's
  pictures in `tamilanstore/src/main/assets/screenshots/filemanager-0.5-*.jpg`. Nothing else in
  the Store changed. Candidate workflow `store-027-candidate.yml`; the emulator test
  `tamilanstore/tools/signed-upgrade-027-smoke.py` installs the published 0.26, updates to 0.27
  and looks for "Smart File Manager" in the list.
- Website: card and table row in `site/index.html` (first, as the newest release), JSON-LD item,
  `site/release-dates.json`, the Pages mirror in `pages.yml`, category in `site-controls.js`,
  `site/images/smart-file-manager/` and `social-preview-v23.png` (21 apps). No guide page.
- Both `SisterApps.kt` copies, `OfficialReleaseVersion.kt` and `AppUpdates.kt` name the app.
- The seventh picture (the dialog of an app file) is not used: its sentence "hands this file to
  another app that can install it" did not hold on the owner's phone.
- **The owner did not install Store 0.27 before it was published.** He asked for build and
  publication in one message. Before publication it was tested on the Android 15 emulator only.
- **The owner's test after publication (15 December 2026, four screenshots, "everything fine"):**
  Store 0.27 downloaded from the website in Brave ("File verified") and installed; Play Protect
  "This app looks safe"; the Store lists "Smart File Manager, 0.5 · 8.8 MB" and shows "File
  verified. Tap Install to open Android's confirmation." after the download; the website card
  shows the six screenshots. The Store showed "Not installed" for Smart File Manager at that
  moment although 0.5 had been on the phone two hours earlier. **Closed:** the owner wrote at
  16:29 that he had uninstalled it himself to test the installation from the Store. The Store's
  answer was correct.

## The owner's test of 0.4 (15 December 2026) and what 0.5 changes

The owner installed 0.4, sent eleven pictures from the phone and wrote: "Everything works
perfectly you can publish everywhere". He wrote nothing separate about the TV, the remote,
TV Bro or PulseEQ.

Seen in his pictures:

- The home grid with the four tools; the app-file dialog with "Install" and, after a press,
  "Open the permission page".
- Wi-Fi transfer in both directions. The phone's list shows a second device (192.168.10.104)
  signing in over https, taking `tvbro-3.1.0-generic-geckoExcluded.apk` (listed twice) and sending
  `uptodown-app-store-7-34.apk`. Brave on the phone opened that device's page
  (`192.168.10.104:8081`), pressed "Download", got Brave's notice "File can't be downloaded
  securely" with "Discard" and "Keep", and after "Keep" the 4.04 MB file was complete. Why Brave
  shows that notice was not looked into further (the page is https with the device's own
  certificate); it is the browser's notice, and "Keep" works.
- **Google Play Protect: "Harmful app blocked. Smart File Manager. This app may be harmful."**,
  with "More details" and only "OK", at 13:39. The dialog stands over another file app that
  shows the folder `Smart-File-Manager-0.4-candidate` (`badging.txt`, `signer.txt`), so it
  came when the 0.4 file was opened there. By the owner's answer, the first installation of
  0.4 (before 13:22) went through without any warning. So Play Protect's judgement came after
  the app was already on the phone. What "More details" says is not in the picture.

This is the risk that was named before the "Install" button was added. Publishing 0.4 would
have given other people a file that their phones refuse, so nothing was published. Asked what
to do, the owner chose: **a test build without the install permission first**.

| | 0.4 | 0.5 |
| --- | --- | --- |
| `REQUEST_INSTALL_PACKAGES` | requested | not requested |
| Tap on an app file | "Install", "Look inside", "Close" | "Open with another app", "Look inside", "Close" |
| About, links | five | three: Tamilan Store, the website, the GitHub repository (the owner crossed out "DailyVault — official download" and "Legacy Mirror Repository" in a picture) |

"Open with another app" shows the other apps that take an app file. Android's own installer is
left out of that list, because it answers only an app that holds the permission; choosing it
would do nothing. When no other app is there, the dialog says so. The filter for the links is in
this app's About screen only; `SisterApps.projectLinks()` and the other apps are unchanged.

What is known and what is not:

- Known: the owner tried 0.3 (without the permission) and reported no block; 0.4 (with it) was
  blocked. Elderly Launcher and Podcast Player were blocked while
  they carried the same permission.
- Not known: whether the permission is the cause. 0.4 also added the file chooser for other
  apps, the television entry and a `<queries>` entry, and 0.5 keeps all of them and adds one
  more `<queries>` entry (which apps take an app file). Not known either: whether Play
  Protect's judgement now holds for the package name or the signing key whatever the file
  contains. **The owner's try of 0.5 on the phone decides this**: accepted means the permission
  was very probably the cause; blocked means it was not the only cause, and the next test is
  to open the 0.3 file again on the same phone.
- The owner's wish for APK install on the TV stays open. Ways that remain, each for him to
  decide: an appeal to Google for the version with the permission; a separate file with
  "Install" for his own TV only; nothing.

## The owner's test of 0.3 (15 December 2026) and what 0.4 changes

The owner tried 0.3 with the TV's browser (TV Bro) and sent eight pictures, then one photo of
PulseEQ on the TV. In his words: the page "shows error and connected" (the certificate warning,
then the page), "it send files but how to copy the files from phone to tv", "no apk install
function it must needed", "need built in image audio player and text view and edit", "move this
tools to that line", and later: "I removed cx file explore now pulseeq on tv after that song not
playing", "everytime click any folder and come back to home it again go to top", "it need to
replace all cx file explorer functions".

| Asked | Change in 0.4 |
| --- | --- |
| How to copy a file from the phone to the TV | Every file row of the Wi-Fi page has a "Download" button, as visible as "Send files"; a tap on the name does the same. The page stays on the list and says "Download started: … Look in the downloads of this browser." |
| APK install | "Install" in the dialog of an app file; see "Installing app files". |
| Picture viewer, audio player, text viewer and editor | `Viewers.kt`; see "The built-in viewers". |
| Tools in the same block as the kinds of files | Recycle bin, Wi-Fi transfer, Tasks and Settings are cells after "Recent": twelve cells, four full lines. The separate "Tools" list is gone. |
| Coming back goes to the top | The place is kept; see "Remembering the place". |
| Songs do not play in PulseEQ on the TV | See "PulseEQ on the TV after CX File Explorer was removed". |
| Replace all functions of CX File Explorer | See the table "CX File Explorer's functions". |

Also changed without being asked: the sign-in page of the Wi-Fi page said "not encrypted" when
it was served over https; it now says which of the two it is.

### Download tickets (Wi-Fi page)

TV Bro fetches a download with its own code, not with the page that showed the certificate
warning, and that code does not accept the phone's own certificate (read in its source, not
run). So a download link that needs the https session would fail there. 0.4 gives each download
a ticket:

- `POST /api/ticket?path=<file>` (signed in, same origin, page secret) answers
  `{"ticket":"<32 hex digits>"}`. It answers 401 without sign-in, 405 for GET, 403 for a wrong
  page secret or a foreign origin, and 404 for a folder, a hidden, a missing or an outside file.
- `GET /dl?ticket=<word>` sends that one file without a cookie, over http or https. A ticket
  names one file, opens no list, lasts ten minutes, and ends at sign-out, at "New code" and when
  Wi-Fi transfer stops. A `path` beside the ticket is ignored.
- A page served over https inside a browser of TV Bro's kind sends the download to the plain
  `http` address with the ticket, and says so under the list: **in that browser the downloaded
  file itself travels without encryption**; the rest of the page stays encrypted. Over a
  hand-typed `http` address everything is plain, as before.

Walked with a headless Chromium against the test server in four forms (https and http, inside an
embedded browser view and in an ordinary one): a 3,000,000-byte file and a file with a Tamil
name arrived with the same bytes and the right names. **Not tried in TV Bro and not on the
owner's TV.**

### Installing app files (0.4 only; taken out in 0.5)

**This part describes 0.4. Play Protect blocked 0.4 on the owner's phone, and 0.5 does not have
the permission or the "Install" button.**

The owner chose this on 15 December 2026, knowing the risk named below; it reversed the earlier
rule that the app never requests `REQUEST_INSTALL_PACKAGES`.

- A tap on an `.apk` file shows its name, version and package (read from the file; nothing is
  run) and three buttons: "Install", "Look inside", "Close".
- "Install" first looks whether Android has allowed Smart File Manager as a source of apps. If
  not, the dialog says so and offers "Open the permission page"
  (`Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES`). The person switches it on there and presses
  "Install" again.
- Then the file goes to Android's own installer (`ACTION_VIEW`, a FileProvider address, read
  access to that one file). The installer shows the app and asks the person. The app never
  installs by itself, never uses a silent path and never installs its own updates.
- **Risk, told to the owner before he chose:** Play Protect can warn about or block an app that
  can ask for installations. Elderly Launcher and Podcast Player of this project were blocked
  while they carried this permission; that the permission was the cause was never proven. If
  Smart File Manager is blocked on a phone, this is the first thing to take out again.

### The built-in viewers

- **Pictures** (JPEG, PNG, WebP, GIF as a still picture, BMP, HEIC): turned as the camera held
  them, enlarged by pinching, by a double tap, or with "Larger" and "Smaller" (for a remote
  control); arrows go to the next and the previous picture of the folder. A picture is read no
  larger than 4096 points on its longer side.
- **Audio** (MP3, M4A, AAC, FLAC, WAV, OGG, Opus, AMR, MIDI, with Android's own decoder): play,
  pause, a bar to jump, next and previous; the next file of the folder starts when one ends.
  The sound stops when the page or the app is left. Other audio kinds go to another app.
- **Text** (`.txt`, `.md`, `.json`, `.xml`, `.csv`, `.log`, source files and the like; any file
  through "Open as text"): shown up to 2 MB. It can be changed when it is at most 256 KB and
  valid UTF-8. Saving writes a new file beside the old one and puts it in its place in one
  step, so a failure leaves the old file whole; the line endings and a byte-order mark stay as
  they were. If something else changed the file meanwhile, the app asks before it replaces
  that. Leaving with unsaved changes asks: save, leave without saving, or keep editing.
- **Video** (0.8: MP4, M4V, 3GP, WebM, MKV, MOV, with Android's own decoder): see "Version 0.8".
- "Open with" (in the viewer's bar, and among the actions of a ticked file) always shows the
  list of other apps.

### Remembering the place

- The home screen's scroll place lives in the app's state (it was lost each time the screen
  was left).
- Folders kept their place already; lists of one kind of file, the recent files and the search
  (with what was typed) keep it since 0.4.
- With a remote control or a keyboard, the row or cell that was opened is remembered, and the
  cursor is put back on it at the return (`Modifier.returnFocus` in `Ui.kt`). A finger has no
  cursor; there it does nothing.

### Television

The manifest now names the app for a television's home screen (`LEANBACK_LAUNCHER`, a banner,
touch screen not required). The screens are the phone's screens. Enlarging a picture works with
two buttons; moving an enlarged picture sideways needs a finger.

### Choosing files for another app

`PickActivity` is what another app opens to ask the person for files.

- "Attach a file" (`ACTION_GET_CONTENT`): Smart File Manager is one of the choices, on every
  device.
- "Open a document" (`ACTION_OPEN_DOCUMENT`): on a phone Android's own Files app answers it, and
  Smart File Manager stays out. Its entry for this (`.PickDocument`) is off in the manifest;
  `Picker.settle` switches it on at the start of the app only when no other app on the device
  answers that question, and off again when one does. Settings says which of the two holds.
- The asking app gets read access to exactly the ticked files (at most 500), with the right to
  keep that access after a restart. It gets no folder, no list and no write access. The access
  ends when Smart File Manager is removed.
- "Choose a folder" (`ACTION_OPEN_DOCUMENT_TREE`) is not answered. That needs a documents
  provider, which is a larger piece of work and was not asked for by name.

### PulseEQ on the TV after CX File Explorer was removed

The owner's photo shows "Could not play that file … No content provider:
content://com.cxinventor.file.explorer.fileprovider/root/storage/emulated/0/Download/Songs/…",
"Playlist · 81".

- What is known: PulseEQ keeps the addresses that the file chooser gave it. These 81 addresses
  were given by CX File Explorer and are served by it. With CX removed nothing answers them.
  The songs themselves are still in `Download/Songs`.
- What follows: the saved playlist cannot play again, whatever is installed. The songs have to
  be added again in PulseEQ.
- What is not known: whether the TV has a file chooser of its own. That CX answered suggests it
  has none, or that CX was chosen from a list. If it has none, PulseEQ's "add songs" opened
  nothing after CX was removed; with 0.4 installed and opened once, it opens Smart File
  Manager's chooser. PulseEQ's "play a folder" asks for a whole folder, which 0.4 does not
  answer.
- PulseEQ itself was not changed (no 1.15 without the owner asking for it). Songs added through
  Smart File Manager have the same weakness as before: they stop playing if Smart File Manager
  is removed. A PulseEQ that reads the music folder by itself would not depend on any file
  manager; that is a PulseEQ change for the owner to decide.
- **Nothing of this was tried on the TV.**

### CX File Explorer's functions

Taken from the app's public description, not from its code. "Yes" means present in 0.4 and
covered by the tests named above, not tried on the owner's TV.

| Function | In 0.4 |
| --- | --- |
| Browse, copy, move, rename, delete, new folder, search | Yes |
| Recycle bin | Yes |
| ZIP, 7z, TAR: open, extract, make | Yes (no RAR; no password-locked ZIP) |
| Memory card and USB drive | Yes |
| Install an app file | No (0.5). 0.4 did it through Android's installer and was blocked by Play Protect. 0.5 hands the file to another app that installs, if the device has one |
| Picture viewer | Yes |
| Audio player | Yes, a simple one (no background play) |
| Text viewer and editor | Yes |
| File chooser for other apps (files) | Yes |
| File chooser for other apps (a whole folder) | No |
| Video player | No: opens in another app |
| Transfer from a computer or another device | Yes, through the Wi-Fi page in a browser (CX uses FTP) |
| Network drives (SMB, FTP, SFTP, WebDAV) and cloud storage | No |
| Storage analysis | No |
| List of installed apps (uninstall, save the app file) | No |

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

Not taken in 0.2: opening an APK with Android's installer. Since Android 8 that needs
`REQUEST_INSTALL_PACKAGES`. The owner asked for it after trying 0.3, and 0.4 has it (see
"Installing app files").
The review's remark that the whole storage is shared over Wi-Fi does not hold for the default:
the app shares the Downloads folder unless the person chooses another folder or "everything".
