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

## Transport encryption

Every app's HTTPS and WebSocket traffic uses the Android platform TLS stack. No module depends on
Conscrypt, and no production code configures TLS directly — there is no custom `SSLContext`,
connection spec, named-group selection, or trust manager anywhere in the tree. OkHttp is pinned at
a single version (currently 4.12.0) in every module that uses it.

**The consequence, stated plainly:** TLS key exchange in these apps is classical today. The
platform stack does not yet offer a post-quantum hybrid group (`X25519MLKEM768`) to apps by
default — bundled `conscrypt-android` 2.10.0 already defaults to it, but the platform (Mainline)
Conscrypt still gates that default behind an unreleased flag (`tlsPqcDefaultNamedGroups`) — and
our minimum SDK is 26, so Android 8.0/8.1 devices receive no Mainline updates at all and can
never gain it from the OS. This is true per connection, not per app: a page opened in a WebView
follows the Chromium stack, which may already negotiate a hybrid group, while the same app's
OkHttp and `HttpURLConnection` traffic does not; OkHttp 4.12's `ConnectionSpec` has no
named-groups API, so for app traffic the provider is the only route, which is why this section
exists instead of a settings tweak.

What is being accepted is "harvest now, decrypt later" for the paths whose data stays sensitive
for years — the opt-in cloud HD voice text and Secret Message / Phone to Phone sessions — while
TLS 1.3 with classical key exchange remains strong against classical attackers. Release downloads
are additionally bound by pinned SHA-256 digests and signer certificates, so a later-decrypted
channel cannot substitute an APK.

The generated, CI-pinned record behind these statements — every endpoint, its tier, and the
checks — is [`docs/crypto-posture-inventory.json`](docs/crypto-posture-inventory.json), derived by
`tools/crypto_posture_inventory.py`. If this section and the inventory ever disagree, the
inventory is the source of truth and this section is stale.

**Revisit triggers.** This posture is revisited when the platform default ships past its flag, or
if a deliberate candidate decision is made to bundle `conscrypt-android` behind a *scoped*
provider for the long-life paths only. Two documented traps bound that future choice: a globally
inserted provider (`Security.insertProviderAt`) breaks AndroidKeyStore-backed keys, and Play
Services' `ProviderInstaller` can silently displace a bundled provider with `GmsCore_OpenSSL`,
which does not offer the hybrid. Bundling would also change the bytes of currently published apps
(roughly 3–4 MB of native libraries per APK), so it is a candidate build with owner device
testing, never a quiet edit. The separate measurement harness
(`tools/probe_tls_key_exchange.py`) got its first usable server-side reading on 25 December 2026
(owner-run on-device, OpenSSL 4.1.1: 23 of 63 sensitive-tier hosts measured, all 23 negotiating
the post-quantum hybrid group X25519MLKEM768; kept as `tls-key-exchange-probe.json`). The device-side capture followed the same day (owner-run PCAPdroid capture filtered to
Live Guard, HD-voice test to `speech.platform.bing.com`): the phone's platform stack offered
only the classical groups X25519, secp256r1 and secp384r1 and the server selected secp384r1 —
no post-quantum hybrid was offered (extracted handshake evidence, raw capture not kept in-tree:
`docs/tls-device-capture-2026-12-25.json`).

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

**Voice Notes and PulseEQ are the first isolated migrations:** each release retains its existing
application ID and stable signer, while its debug build uses a `.debug` application ID and Android's
debug signer. CI checks both identities. This is deliberately staged; other app modules have not
yet migrated.

Tamilan Store's debug variant uses Android's generated debug key; its signed-upgrade harness checks
that it cannot replace the release-signed app (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`). Any further
signing or package-ID migration must update the affected upgrade checks and workflows together.
`tools/tests/test_release_signing_boundaries.py` guards the published-release-only upload list and
these explicit package/signing boundaries; it does not certify every candidate APK as safe for
end-user installation.

Adopting post-quantum APK signing is deferred by recorded decision, not by oversight: final
NIST IR 8547 (October 2026) deprecates classical signature algorithms after 2030 at every
key size, so a stronger classical key would buy nothing against those dates, and Android 17's
hybrid v3.2 scheme (classical + ML-DSA) is the recorded migration path once the CI toolchain
(JDK 24+, build-tools 37+) is ready. Current keys and fingerprint pins stay unchanged until a
recorded trigger fires; see [`docs/signing-key-agility-decision.md`](docs/signing-key-agility-decision.md).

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
