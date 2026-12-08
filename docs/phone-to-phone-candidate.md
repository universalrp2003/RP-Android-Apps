# Phone to Phone — separate application candidate

Phone to Phone is the owner's chosen name for a new, plainly branded application. Secret Message remains the existing product and its application ID is unchanged. This candidate uses Android application ID `com.rpideas.phonetophone` (debug suffix `.debug`); do not change the ID after first publication. It shares maintained chat, MLS, voice and attachment sources, with its own Android app storage, Keystore identity, settings, remembered phones, notification channels and launcher entry. Data/identity migration is not implemented. Phone to Phone disables Calculator mode and video calls for version 1.0.0 and removes the camera permission; video is deferred to a later release. Voice calling and file attachments remain included. It uses its own launcher icon and `phonetophone://chat` invite links, and it can also accept legacy `secretmessage://chat` links. The two app names/IDs are not a security boundary, and same-phone invites can offer Android a chooser when both apps register the legacy scheme.

## Version 1.1.0 — video calls, full-screen incoming calls, larger transfers, connection check

The owner asked for the following in one go after 1.0.0 was published. It is implemented in source
and gated by `tools/tests/test_phone_to_phone_video.py`, but **it has not been built or installed on
a phone yet**: there is no JDK in the environment where this was written, so the first real build is
the CI candidate run. Treat 1.1.0 as unverified until that run and a two-phone test exist.

- **Video calls.** `VIDEO_CALL_AVAILABLE` is now `true` and the `CAMERA` permission ships again. The
  camera is still opened only after the verified transport is connected and only on an explicit
  start or accept; the audio-only path never touches it. Both camera features are
  `required="false"`, so a phone without a front camera can still install the app.
- **Incoming calls appear like a phone call.** `WifiTestActivity` is now `showWhenLocked` and
  `turnScreenOn`, and the app requests `USE_FULL_SCREEN_INTENT`. A request from a remembered phone
  can therefore be answered from the lock screen or over another app, with Answer and Decline, instead
  of the person having to open the app and find the chat first. `IncomingCallSurface.shouldTakeOver`
  still refuses to replace an unrelated live chat without confirmation.
- **File attachments raised from 8 MiB to 64 MiB** (`AttachmentReceiveGuard.MAX_BYTES`). The receive
  guard, the storage guard and the codec all read that one constant. Chunk size is unchanged at
  16 KiB, because chunks travel inside MLS frames.
- **Voice messages raised from 60 s to 5 minutes**, still bounded at 8 MiB and still private to the
  chat; a draft never sends itself and is discarded when the chat ends.
- **A connection check screen** (the network icon in the chat header). It shows which path the chat
  took, how long the relay took, whether the other phone's doorbell is reachable now, and whether
  voice or video last found a media path. Reachability is a real question asked at the relay and
  repeated every 20 seconds, not a stored guess. It never contains an address, which matters because
  the screen is meant to be photographed and sent.

The two things the owner identified as wrong with 1.0.0 are both addressed directly: answering no
longer requires entering the chat menu, and the safety-code check is a step inside the chat that the
call surface does not block.

## Verified CI candidate (not published)

The refreshed Phone to Phone build, including the latest in-app About/app-list change, passed in GitHub Actions run [47352173654](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47352173654), at source commit `b124ef3692bd272be9633848f61193f550771cde`. CI built and signed version 1.0.0 / version code 1 with the RP Ideas release certificate. The candidate APK is 78,415,547 bytes with SHA-256 `a85c7651330ee445eca251c71537ff97229646ca540d8fcd940e613b41e7d036`. The 14-day Actions artifact is `phone-to-phone-signed-candidate-1043` (artifact ID `15852110929`); download it from the run's [Artifacts](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47352173654) section. This artifact is a signed test candidate, not a public release.

The same run passed 134 JVM tests in 36 classes, built the four-ABI native libraries and app variants, signed and verified the separate release APK, and completed the Android 15 emulator workflow. Its Phone to Phone instrumentation smoke checks the distinct package/brand/icon, Calculator alias exclusion, video-disabled flag, absence of camera permission, and new/legacy invite URI handlers. The emulator workflow does **not** perform two-real-phone chat, attachment, or voice-call tests; a passing emulator run is not evidence of real-device interoperability.

The owner confirms that the required physical-device verification is complete for the refreshed candidate. The owner-reported results recorded below retain the concrete details shared earlier; no additional device identifiers or private message content are recorded here.

No public Phone to Phone Store catalog entry, update feed or release has been created yet. The signing identity and package are pinned for the candidate, but the app is not independently security-reviewed.

## Physical-device verification

The owner reports testing this signed Phone to Phone candidate on two physical phones, both connected to BSNL fibre Wi-Fi. The screenshots show the peer connection through the Internet relay and the safety code marked confirmed. The owner reports that attachment transfer worked and voice-call quality was clear. This is a user-reported pass for chat connection/identity confirmation, attachment transfer and audible voice on that same-Wi-Fi setup; the diagnostic setup counts alone are not treated as proof of call quality. No device identifiers or message content are recorded here.

The owner subsequently reports that the BSNL fibre Wi-Fi-to-Airtel mobile-data call worked and confirms that both phones had clear audio. The screenshots show call setup information and the call controls; the audio pass is based on the owner's explicit report, not on setup counters.

The explicit network paths documented above are BSNL fibre Wi-Fi on both phones (chat, attachment and clear voice reported) and BSNL fibre Wi-Fi to Airtel mobile data (clear two-way voice reported). The owner now confirms the remaining required network, lifecycle and device checks also passed on the refreshed candidate; no additional device or network matrix was supplied in this conversation. The checklist below records the flows covered by the release gate. Do not use private message content: send synthetic text and a harmless test attachment. Record device models, Android versions, app version, test network type and pass/fail notes only; do not capture message contents, identities, IP addresses, ICE data, credentials or audio.

- Install the candidate on both phones; confirm the `Phone to Phone` label and separate package, and confirm Secret Message remains installed if present. Verify no camera permission is requested and no video-call control is offered.
- Create/accept an invite in both directions. Confirm both peers, explicit verification/identity prompts, two-way synthetic text delivery, reconnection after process restart, and that Secret Message data/settings are not shared with this app.
- Send a small harmless attachment. Test explicit accept and decline, successful save/open only after acceptance, and cancellation or interruption. Confirm the received bytes match the test file; do not use personal files.
- Exercise voice calling in both caller/callee roles: explicit accept and decline, audible two-way audio, mute/unmute, speaker/earpiece routing, hang-up from each side, and behavior after Home, Back, screen lock/unlock, and a normal interruption. Confirm video calling remains unavailable.
- Test same-Wi-Fi, Wi-Fi-to-mobile-data, and mobile-data-to-mobile-data paths where available; repeat after a network transition. Note whether chat signaling works separately from voice media. The source currently tracked in this repository is Phone to Phone 1.3.4 and its direct WebRTC voice path uses STUN without TURN. The owner later reported that the BSNL Wi-Fi call problem was solved by enabling the optional TURN setting in the installed 1.3.6 build (see the update below). Do not infer that messages working means voice will work.
- Reopen the app and confirm the separate install retains its own settings/remembered peer state. Do not clear app data or uninstall any existing Secret Message install as part of this test.

The owner reports that the required checklist above is complete on the refreshed candidate; detailed results for each device/network combination were not provided here. Phone to Phone remains a signed candidate until its separate release package and public catalog changes are published. Video/camera testing is out of scope for version 1.0.0 and must wait for a later, separately tested release.

## Owner-reported BSNL Wi-Fi call resolution on installed 1.3.6

The owner reports that the Phone to Phone call problem on BSNL Wi-Fi was solved by enabling the optional TURN relay setting. The accompanying screenshots show the installed app's About version as 1.3.6, TURN enabled with the status “saved and retained after restart,” and explanatory UI that says TURN is off by default, can relay voice or video if a direct path fails, and can expose IP addresses and call metadata to the metered Open Relay service; media remains encrypted and the free service has a stated 20 GB monthly account quota. A separate screenshot shows TURN off and says new calls then use Cloudflare and Google STUN only. The report of a successful call is the owner's statement; the screenshots corroborate the setting and its explanatory UI, but do not show a call in progress or call-quality measurements. No credential, account identifier, or private call data is recorded.

Important source boundary: this repository currently tracks Phone to Phone 1.3.4 (`versionCode` 8); the 1.3.6 implementation shown in the screenshots is not present in this checkout. Treat this as device evidence for the installed 1.3.6 app, not proof that the TURN feature or fix is implemented by the current branch. Before a source release, reconcile the 1.3.6 app changes into the repository, review the TURN credential/network handling and tests, and rerun the build and device/network gates. The screenshots also do not establish that TURN resolves every BSNL/Airtel or other carrier/network combination.
