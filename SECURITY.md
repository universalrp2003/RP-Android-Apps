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

Several non-Store app modules still configure their `debug` build to use the stable release
signer while retaining the production `applicationId`. For those modules, a downloadable debug APK
can install as a same-signer update and replace the installed release app and its private data.
Some CI workflows upload debug APKs as internal artifacts; treat those APKs as development-only,
never as release assets or user updates.

**Voice Notes is the first isolated migration:** its release keeps `com.universalrp.voicenotes` and
the stable release signer, while debug uses `com.universalrp.voicenotes.debug` and Android's
debug signer. CI checks this identity. This is deliberately a staged change, not evidence that the
other app modules have already migrated.

Tamilan Store's debug variant uses Android's generated debug key; its signed-upgrade harness checks
that it cannot replace the release-signed app (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`). Any further
signing or package-ID migration must update the affected upgrade checks and workflows together.
`tools/tests/test_release_signing_boundaries.py` guards the published-release-only upload list and
these explicit package/signing boundaries; it does not certify every candidate APK as safe for
end-user installation.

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
