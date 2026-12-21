# Smart Gallery (ஸ்மார்ட் கேலரி)

Browse local photos and videos. Save edits as a copy.<br>
படங்களையும் காணொளிகளையும் பார்க்கலாம். திருத்திய படத்தை நகலாகச் சேமிக்கவும்.

- **Package:** `com.universalrp.smartgallery`
- **Android:** 8.0+ (API 26+)
- **Gradle module:** `:smartgallery` (source in `smartgallery/app/`)
- **Current public release:** 0.10 — download link, size and SHA-256 are generated in the
  [root README](../README.md) and `site/catalog-v13.json`; this file does not duplicate them.
- **Release notes:** <https://github.com/universalrp2003/RP-Android-Apps/releases/tag/smart-gallery-v0.10>

## Build

```sh
./gradlew :smartgallery:testDebugUnitTest :smartgallery:assembleDebug
```

Local builds are unsigned/debug-signed when no release keystore is present; that is expected.
See [CONTRIBUTING.md](../CONTRIBUTING.md) before changing signing, versions or release workflows.

Privacy: see [PRIVACY.md](../PRIVACY.md). No account, ads or app analytics.
