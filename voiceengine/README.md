# RP Voice Engine (குரல்)

Read text aloud offline. This is the text-to-speech engine, not the dictation app.<br>
எழுத்துகளைக் குரலில் கேட்கலாம்.

- **Package:** `com.universalrp.voiceengine`
- **Android:** 8.0+ (API 26+), ARM64
- **Current public release:** 0.9 — download link, size and SHA-256 are generated in the
  [root README](../README.md) and `site/catalog-v13.json`; this file does not duplicate them.
- **Release notes:** <https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-voice-engine-v0.9>
- **Pair with:** RP Speech Recognition Engine (`speechengine/`) for speech-to-text, and
  Tamilan Keyboard (`tamilkeyboard/`) for voice typing.

## Build

```sh
./gradlew :voiceengine:testDebugUnitTest :voiceengine:assembleDebug
```

Local builds are unsigned/debug-signed when no release keystore is present; that is expected.
See [CONTRIBUTING.md](../CONTRIBUTING.md) before changing signing, versions or release workflows.

Privacy: see [PRIVACY.md](../PRIVACY.md). No account, ads or app analytics.
