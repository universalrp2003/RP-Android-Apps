# RP Smart Announcer (அறிவிப்பான்)

Hear spoken alerts without looking at the screen.<br>
அறிவிப்புகளைக் குரலில் கேட்கலாம்.

- **Package:** `com.universalrp.announcer`
- **Android:** 8.0+ (API 26+)
- **Current public release:** 0.13 — download link, size and SHA-256 are generated in the
  [root README](../README.md) and `site/catalog-v13.json`; this file does not duplicate them.
- **Release notes:** <https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-smart-announcer-v0.13>

## Build

```sh
./gradlew :announcer:testDebugUnitTest :announcer:assembleDebug
```

Local builds are unsigned/debug-signed when no release keystore is present; that is expected.
See [CONTRIBUTING.md](../CONTRIBUTING.md) before changing signing, versions or release workflows.

Privacy: see [PRIVACY.md](../PRIVACY.md). No account, ads or app analytics.
