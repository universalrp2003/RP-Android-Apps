# PulseEQ

PulseEQ is a Tamil-first audio player and 20-band equalizer with an in-app English option. Its latest published release is **1.13 / code 14**, release package `com.universalrp.pulseeq`, minimum Android 8.0 (API 26). Debug builds use `com.universalrp.pulseeq.debug` and install separately with Android's debug key.

- [Download PulseEQ-v1.13.apk from RP-Android-Apps](https://github.com/universalrp2003/RP-Android-Apps/releases/download/pulseeq-v1.13/PulseEQ-v1.13.apk) · [release notes](../releases/pulseeq-v1.13.md)
- The published 1.13 asset is 12,214,945 bytes, SHA-256 `160d26996421e9a73c9f8e2a5062de19745504755b5bb17bd103707059986a9b`, as reported by the GitHub release API. Published digests are in [`../docs/published-release-digests.md`](../docs/published-release-digests.md). Integrity checks are not Play Protect clearance.
- [Privacy policy](../PRIVACY.md)

## Features and audio privacy

- Twenty-band processing, built-in presets and local audio playback. The published 1.13 also has a moving LED spectrum display.
- 1.14 candidate (not published): the LED spectrum is removed, because its analysis and its redrawing kept the processor busy all the time. New in its place: save your own 20-band curve under a name (Bands tab or Presets tab, up to 30 curves, kept on the device), and a small "This song's sound" section on the Player tab that names the strongest and weakest sound ranges of the song that is playing. See the [1.14 candidate record](../docs/pulseeq-1.14-candidate.md).
- Player tab (1.13): choose a whole folder of songs or pick files, drag the time slider to move inside a song, and tap any song in the song list. Play, previous, next, stop, shuffle, repeat and continuous play are symbol buttons. Folder access is one read-only grant; no storage permission is requested.
- Playback and audio processing happen on the device. Whether an equalizer effect applies to audio outside this app depends on the Android version, audio session and device/ROM; system-wide operation is not guaranteed.
- The app checks public release metadata at most once per day when it is opened and shows a notice when a newer stable version is found. Tapping it opens the official website in the browser; PulseEQ never downloads or installs APKs. INTERNET is used only for this metadata check and may expose ordinary request metadata such as the device IP address. Selected local audio is not uploaded by PulseEQ.

The older 1.10 candidate was blocked by Play Protect. Do not disable protection or use Install anyway. Its cause is unresolved; neither a rebuild nor a signature/digest check is security clearance.

## Build

```sh
./gradlew :equalizer:testDebugUnitTest :equalizer:testReleaseUnitTest
./gradlew :equalizer:assembleRelease
```

The release workflow also produces an Android App Bundle and verifies application identity, version, manifest, signing certificate and release asset digest.

See the [1.10 device report](../docs/2026-10-27-pulseeq-device-review.md) and the [1.13 candidate record](../docs/pulseeq-1.13-candidate.md). The owner installed the 1.13 candidate on a phone before publication; the published file is a separate build of the same source.
