# SMS Guard 1.1.27: RP Voice Engine migration — candidate in progress

Owner direction: remove SMS Guard's built-in downloadable speech engine, offer RP Voice Engine via an official website link, and add simple bilingual setup, language-specific sample tests, honest availability/fallback information and an explicit choice about old voice files. This is an SMS Guard-only candidate; it is not release approval.

## Existing behavior and important risks

- SMS Guard 1.1.26 selects between system TTS and its own Sherpa engine. Its ViewModel can automatically download recommended voices on a fresh install. Removing only the cards would not remove either the download or the embedded engine.
- Incoming SMS speech uses a foreground service, wake lock, screen-wake grace period, cancellation and bounded playback. Preserve these reliability measures and the existing speech privacy filtering, call, quiet-hour and volume policies.
- The system path uses the Android default TTS engine and filters out voices reporting that they require a network. RP Voice Engine 0.8 is an Android `TextToSpeechService` and reports installed Tamil and English voices as offline. Installation alone does not make it the Android default or prove that both voices are installed. Third-party voice metadata is not independent proof of privacy; do not claim that arbitrary system engines cannot transmit text.
- Existing voice packs live under app-private `filesDir/tts_voices`. They cannot be assumed to transfer to RP Voice Engine. Do not delete them silently; implement explicit confirmation and limit cleanup to the legacy voice directory. Preserve other app data.
- RP Voice Engine 0.8 is ARM64 only. SMS Guard also supports 32-bit ARM; retain system TTS with clear guidance for devices that cannot install RP Voice Engine.
- The existing language choice, preferred system voice and system-engine selection logic must be considered when building samples; sample language must not be silently overridden by saved language preferences. Never use a real SMS as a test sample.

## Implementation and remaining verification

The source now routes speech through Android TTS, removes the bundled Sherpa implementation and automatic downloads, offers the official RP Voice Engine link and system settings, and has separate synthetic Tamil and English tests. Older voice files stay until an explicit confirmation. An offline voice advertised by the selected engine is required; this is not proof of the engine provider’s privacy behavior. Android CI and emulator checks passed as recorded below. Real-phone checks remain outstanding.

## Verification and follow-up

1. Design a reliable migration from legacy Sherpa selections to Android TTS, with an explanation on upgrade. Remove all runtime, UI, download and build dependency paths for the embedded engine without deleting stored packs. Audit old guide, privacy and release descriptions.
2. Provide the official website link and Android TTS setup instructions; do not assert readiness based only on app installation. Check current engine and offline voice availability separately for Tamil and English, updating after return from settings. Report unavailable or unverified states honestly.
3. Add separate Tamil and English synthetic voice tests using the same offline-only speech path, clear failure feedback and existing Stop controls. Keep existing user preferences and privacy protections.
4. Add a clearly explained, separately confirmed cleanup action for legacy voice files; handle failures and avoid touching any other data.
5. Add focused unit/source and native upgrade tests: both languages, missing voice, no network voice selection, migration, saved settings, cleanup cancellation/confirmation, screen-off arrival, restart, cancellation and delayed engine initialization. Verify real behavior on the owner's phone before seeking publication approval. Emulator results do not prove audible phone output.
6. Build and test the scoped SMS Guard candidate only. Record source, exact artifact, signer, permissions and verification limitations. Do not publish without explicit owner approval.

This document is not evidence of an Android build, device test or publication.

## Candidate verification

Source commit `69ba3b39796e182c0ad1e7257aeadb5caf5a0c41`: [SMS Guard Test APK run 50495779496](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/50495779496) passed signed release unit tests, lint, package/role/signer verification and Android emulator upgrade from public 1.1.16 with synthetic SMS and screen-wake coverage. Candidate artifact `SMS-Guard-signed-candidate` (id 17313541114): `SMS-Guard-v1.1.27.apk`, 12,788,209 bytes, SHA-256 `07b61e346f2cd220c7aec69cf0e9f3fd260d306a0a54e4b9d177e8b937cd36ac`. The workflow reported system speech completion with screen off, but explicitly did not test audible sound. Owner approval: 19 December 2026. After the candidate was offered, the owner supplied screenshots of the voice controls and wrote “Its working you can publish everywhere”. The installed APK hash was not independently measured; the screenshots and report do not establish which engine was selected, audible output in each language, or an incoming SMS test. Preserve these exact candidate bytes for testing.

Repository checks run 50495779497: source contracts passed, obsolete upstream voice checksum job failed because this candidate removed its catalog. The stale job and downloader check are removed in this follow-up; no security check for a remaining SMS Guard voice download was removed.
