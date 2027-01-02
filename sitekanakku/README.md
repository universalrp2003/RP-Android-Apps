# Site Ledger

Site Ledger is an offline Android construction-site attendance and wage ledger with Tamil and English interfaces. It manages sites, maistries, work roles, daily rates, attendance, advances and period settlements. Reports can be shared as text or PDF, and manual JSON backup/restore keeps the ledger portable.

The app stores ledger data in private app storage and declares no INTERNET, advertising, analytics or tracking permission. Opening an official project link uses the device browser, which may receive ordinary request metadata such as an IP address.

## Build and test

```bash
./gradlew :sitekanakku:testDebugUnitTest :sitekanakku:lintRelease :sitekanakku:assembleRelease
```

The signed release is version 1.0 (code 1), package `com.universalrp.sitekanakku`. Publication uses `.github/workflows/sitekanakku-release.yml`: first build a signed candidate with `publish` off, then promote that exact artifact with `publish` on and its run ID. The publisher refuses to rebuild or replace an existing release.

CI evidence is not a physical-phone or Play Protect certification. Keep a manual JSON backup and do not bypass an Android security warning.

## Windows and Linux desktop

[Site Ledger Desktop 1.0](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/site-ledger-desktop-v1.0) provides the same ledger on Windows and Linux x64, with a bundled JRE, Tamil/English and Light/Dark UI, native JSON/CSV/PDF export, and atomic local storage. The four packages and `SHA256SUMS.txt` are in the dedicated desktop release; see [desktop usage and validation](desktop/README.md). The Android app and its release are unchanged.
