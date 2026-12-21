# Smart File Manager (ஸ்மார்ட் கோப்பு மேலாளர்)

Browse files, inspect storage and find duplicates.<br>
கோப்புகளை நிர்வகிக்கவும் நகல்களைக் கண்டறியவும்.

- **Package:** `com.universalrp.smartfiles`
- **Android:** 8.0+ (API 26+)
- **Gradle module:** `:filemanager` (source in `filemanager/app/`)
- **Current public release:** 0.10 — download link, size and SHA-256 are generated in the
  [root README](../README.md) and `site/catalog-v13.json`; this file does not duplicate them.
- **Release notes:** <https://github.com/universalrp2003/RP-Android-Apps/releases/tag/smart-file-manager-v0.10>

## Build

```sh
./gradlew :filemanager:testDebugUnitTest :filemanager:assembleDebug
```

Local builds are unsigned/debug-signed when no release keystore is present; that is expected.
See [CONTRIBUTING.md](../CONTRIBUTING.md) before changing signing, versions or release workflows.

Privacy: see [PRIVACY.md](../PRIVACY.md). No account, ads or app analytics.
