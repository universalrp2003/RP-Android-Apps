# Phone to Phone — separate application candidate

> **Published 1.3.7:** the exact signed APK is public at [phone-to-phone-v1.3.7](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/phone-to-phone-v1.3.7), 74,763,386 bytes, SHA-256 `2b9030082d6e5bffc1de2f61461d2127e111dca9f491663b465af09079587768`. Candidate run `52511196528` was published without rebuilding by publisher run `52516175535`; see the [publication receipt](phone-to-phone-1.3.7-publication-receipt.json). The historical candidate notes below are retained for context.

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
- Test same-Wi-Fi, Wi-Fi-to-mobile-data, and mobile-data-to-mobile-data paths where available; repeat after a network transition. Note whether chat signaling works separately from voice media. Direct WebRTC voice uses STUN without TURN, so restrictive NAT/firewall/carrier networks can prevent a media path. No paid TURN service is authorized; do not infer that messages working means voice will work.
- Reopen the app and confirm the separate install retains its own settings/remembered peer state. Do not clear app data or uninstall any existing Secret Message install as part of this test.

The owner reports that the required checklist above is complete on the refreshed candidate; detailed results for each device/network combination were not provided here. Phone to Phone remains a signed candidate until its separate release package and public catalog changes are published. Video/camera testing is out of scope for version 1.0.0 and must wait for a later, separately tested release.

## Published 1.3.6 TURN and connection-evidence follow-up

The historical 1.0.0 checklist above predates the later voice/video diagnostics and TURN support. Current 1.3.6 source keeps TURN off by default, exposes setup only in Phone to Phone, and now persists the on/off choice and the user's credential across restarts. The URL/username/password are encrypted with a non-exportable Android Keystore AES-GCM key in private app preferences. Turning TURN off retains the credential; Freeze does not change it. Each new call snapshots the setting, while existing calls keep their original ICE servers.

The connection check now distinguishes full STUN-observed public endpoints, the actual live relay socket peer, Android link/gateway/DNS facts, fresh Android/Cloudflare/Google DNS answers, RDAP network-registration evidence and WebRTC's selected candidate pair. It does not guess a `.1` gateway, present a fresh lookup as a socket peer, draw DNS as a message-forwarding hop, or claim that an RDAP registration identifies the subscriber. Sanitized selected ICE endpoints are kept in memory for the call details; raw candidate strings, SDP, credentials and media are not retained. Phone to Phone 1.3.6 is now publicly released and exact-byte verified; public Secret Message remains unchanged. Free-tier limits, credential handling and the physical test procedure are documented in [phone-to-phone-turn-test.md](phone-to-phone-turn-test.md). The owner reported a physical voice/video pass and a successful BSNL fibre call on 8 December 2026; the screenshots show relay-selected connected media and increasing counters, but the exact installed APK version/hash was not captured.

### Verified CI candidate (not published)

GitHub Actions run [47969615994](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47969615994) passed for source commit `60897f3cebd6b3e58fab6d9aa1bfc1db928a5ddb`. It compiled the Kotlin sources, ran the JVM tests, built the four-ABI native libraries, signed and checked Phone to Phone 1.3.6 / version code 10 with the pinned RP Ideas release certificate, and passed the Android 15 emulator and Android 10 download checks.

The signed artifact is `phone-to-phone-signed-candidate-1390` (artifact ID `16128720643`). Its APK is 113,050,267 bytes with SHA-256 `64dae77fe07a8e9e252da1740bfac4a9db618ebc301dfe2e58fac7a248cd0a20`; the signer certificate SHA-256 is `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`. The artifact ZIP is 44,219,620 bytes with SHA-256 `c06fb4d45e1b362f0305e6f0d2175eb60995b3e558ee05f7065ee05a5ef42254`. The downloaded APK's package, version, minimum SDK and certificate fingerprint were checked locally. This is build/signature evidence only, not a physical TURN or cross-network call pass.

### Recovery and capture-lifecycle candidate — 8 December 2026

GitHub Actions run [48024632333](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48024632333) passed for source commit `8fa728ee17621ca6ea9d9fa13fa54969b769bbcf`. The first attempt passed compilation, JVM tests, signing and the Android 15 smoke test but failed at the unrelated Android 10 download test's APK install step; the failed-job rerun passed that check. The final run compiled the production Kotlin, passed 343 Secret Message JVM tests in 61 classes and 442 Phone to Phone JVM tests, built the four-ABI native libraries, signed the release candidates, and passed both emulator gates.

The final signed Phone to Phone 1.3.6 / code 10 artifact is `phone-to-phone-signed-candidate-1394` (artifact ID `16154995610`). Its APK is 113,050,267 bytes with SHA-256 `8f4f8fac94b5a34d3e925cc5c3d3f724ac03af91b79f2436021428accbe80582`; the signer certificate SHA-256 remains `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`. The artifact ZIP is 44,223,530 bytes with SHA-256 `7db18f6d94a49a3d6512b942a3c244ca91c9cf52bf542a029eaabf381f6d9d88`. The stale first-attempt artifact was removed so the publisher sees exactly one signed candidate for this run.

This candidate adds bounded recovery for brief disconnections, generation-guarded asynchronous camera work, explicit capture-executor ownership/rejection handling, and failure cleanup checks. On 8 December 2026 the owner reported **“Voice video both worked huge success.”** The phone screenshots show TURN configured, connected ICE/DTLS, a selected local relay pair, received audio and 130 encoded video frames. The camera-less TV screenshots show TURN off, connected ICE/DTLS, a selected remote relay pair, received audio rising from 1006 to 1108, received video packets rising from 676 to 1108, and 223 decoded frames in one sample. The phone screen shows its local preview and `Other device has no camera`, so this was two-way audio plus phone-to-TV video, not two-camera video. The exact installed APK version/hash was not captured; this is owner-reported candidate evidence, not independent exact-byte attestation or proof of every carrier path. If the earlier “Phone to Phone isn’t responding” dialog recurs, capture logcat or a bug report before attributing it to ANR, camera, WebRTC or process death.
