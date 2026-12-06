# Security policy

## Reporting a vulnerability

Please **do not** open a public issue for an exploitable problem.

- Preferred: GitHub's private vulnerability reporting on this repository
  ("Security" → "Report a vulnerability").
- Or email the maintainer listed in [`PRIVACY.md`](PRIVACY.md).

Please include the app and version (`versionName`/`versionCode`), the Android version and device,
and the smallest reproduction you can manage. You will get an acknowledgement, and the finding will
be documented once a fix ships — this repository keeps a written record of device-test limits, and a
fix report will state plainly what was and was not verified.

## Scope

These are client-side Android apps with no developer-operated backend. Reports are in scope if they
show, for example:

- a way to read or exfiltrate another app's data, or this app's private data, through this app;
- a signature/identity check that can be bypassed (for example the update, Store, or app-lock paths);
- a network request carrying more user data than the app's documentation claims;
- a bundled data file that can be abused to make the app contact an attacker-controlled host.

## Already known and documented

Read these before reporting; they are open, accepted, or partially remediated:

- [`docs/signing-key-exposure-2026-10-28.md`](docs/signing-key-exposure-2026-10-28.md) — legacy
  signing identity exposure and the fresh-install migration that replaced it.
- [`docs/sms-guard-play-protect.md`](docs/sms-guard-play-protect.md) — Play Protect history for SMS
  Guard.
- [`docs/secret-message-security-design.md`](docs/secret-message-security-design.md) — Secret
  Message is **not** independently security-reviewed and must not be described as audited or secure.
- [`PRIVACY.md`](PRIVACY.md) — what each app sends, and to which provider.

Ramesh Radio deliberately keeps cleartext (`http://`) station streams for compatibility; that is a
documented trade-off, not a reportable surprise, so please describe a concrete consequence rather
than the presence of `http://` alone.

## Deliberate trade-offs in release signing

This repository **release-signs the debug build** of the twelve non-Store apps and of Tamilan
Store. That is intentional and it has a real cost, so it is documented rather than treated as a
bug report:

- A debug APK carries the production release key, so it will install over the published app and
  become a valid same-signer update for the Android package manager.
- Debug and release share one package id, so installing a debug build **replaces the release app
  and its private data**.
- Some CI workflows upload debug APKs as downloadable build artifacts.

The property that is enforced instead (`tools/tests/test_release_signing_boundaries.py`) is that no
debug or variant APK is ever uploaded to a GitHub release or to a catalog, and that the Store
upgrade harness keeps asserting a debug build is *rejected* over the published release
(`INSTALL_FAILED_UPDATE_INCOMPATIBLE`). Treat any downloadable debug APK as an internal
development build, never as a release asset, and never hand one to a user as an update.

Separating debug and release signing would be the cleaner design, but it must keep the Store
harness able to prove that a non-release build cannot install over the published app. That is a
signing-workflow change requiring owner review, not a routine tidy-up.

## Secret Message's signing key is committed to the repository

`secretmessage/signing/secretmessage-release.p12` is tracked in git on purpose. CI must sign every
Secret Message version with the same identity, and a password-protected keystore in the tree costs
less than provisioning one on every runner. It is protected as follows:

- The `.p12` is a PKCS#12 file encrypted with a password that is **not** in the repository. It lives
  only in the `SECRETMESSAGE_SIGNING_PASSWORD` repository secret.
- The release certificate is pinned by digest in
  `secretmessage/signing/certificate-sha256.txt`. `.github/workflows/secret-message-wifi-test.yml`
  fails the build if the signed APK's certificate differs, so replacing the keystore cannot silently
  produce a build that will not install over an existing one.
- Committing a signing key is irreversible in the sense that matters: even if the file were deleted
  later, it remains readable in history. Rotating to a *different* key for Secret Message would
  break in-place updates for anyone on the published version, so rotation needs a migration plan —
  the same trade-off recorded in
  [`docs/signing-key-exposure-2026-10-28.md`](docs/signing-key-exposure-2026-10-28.md).

Given that, the rule is for the **next** key rather than this one:
`tools/tests/test_release_signing_boundaries.py` fails if any other `.p12`/`.jks`/`.keystore` becomes
tracked. Adding one is a deliberate edit to that test plus a note here, not a stray commit.

If the password or the `.p12` is ever exposed beyond the repository's existing readers, treat it as
a key compromise and follow the exposure post-mortem rather than quietly replacing the file.
