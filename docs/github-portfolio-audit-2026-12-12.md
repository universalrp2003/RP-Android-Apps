# GitHub portfolio security audit — 12 December 2026

## Executive summary

I reviewed the three public repositories visible on the account: `RP-Android-Apps`, `InternetRadio`, and `universalrp2003.github.io`. The legacy `InternetRadio` repository contained a public release-signing keystore and its unlock password. The owner archived that repository on 12 December 2026; GitHub now reports it as read-only. Archiving reduces the risk of new releases being published there, but the signing identity remains permanently exposed and must not be reused.

The initial audit found vulnerable npm packages in both the Secret Message and Oor Arivippu family relay development/CI dependency trees, plus mutable GitHub Action references; these have now been fixed on this branch. The remaining finding is the separate encrypted Secret Message signing keystore tracked in the main public repository, which the owner chose to keep unchanged. This was a static and targeted review, not a full independent penetration test or cryptographic audit.

## Scope and method

Reviewed current public default-branch snapshots as of this audit:

- `universalrp2003/RP-Android-Apps` — `25df90f36f7a6d170bc00a4bad7e20e21a3a74e7` (same commit as this task branch's base)
- `universalrp2003/InternetRadio` — `1fde6c59732be8ec5c7eaa1fd0598c3f6d73168a` (repository archived by owner on 12 December 2026)
- `universalrp2003/universalrp2003.github.io` — `d0b24db91073c1c8732136300ad482fe0e96ca43`

The review included tracked signing material and history references, release workflows and token permissions, action references, Android manifest network/permission declarations, the static website, targeted secret-pattern scans, npm dependency audit, and available project tests. After the owner archived `InternetRadio`, this branch was updated to record the archive and the remaining legacy-client caveat. Follow-up fixes updated relay development dependencies and pinned external workflow actions; no app or signing files were changed.

## Findings

### High — Legacy signing identity remains permanently exposed (repository archived)

**Repository:** `InternetRadio`
**Evidence:** `ci-keystore/release.p12`; `.github/workflows/build-apk.yml` contains the signing password in keystore creation and certificate verification (around lines 185–193 and 403); `.github/workflows/oorarivippu-release.yml` also refers to the tracked keystore (around line 110). The repository was public while these were present.

Both the private signing material and its unlock value were retrievable without authentication. The key can produce APKs Android recognizes as signed by the legacy app identity. That alone does not deliver a malicious APK to users; an attacker would also need a distribution/update path or user acceptance. It does mean that the legacy signing identity is no longer trustworthy as proof of provenance for packages still using that certificate. This is consistent with the exposure already documented in `RP-Android-Apps/docs/signing-key-exposure-2026-10-28.md`.

The owner archived `InternetRadio` on 12 December 2026. The screenshot states it is read-only, and GitHub's API now reports `archived: true`. This closes the repository's active write/release path, but does not revoke the key or remove it from public history and clones.

**Recommended action:** Keep the repository archived, never use the exposed key for new builds, preserve existing releases as historical records, and revoke/delete any no-longer-needed credential that can write to the old repository. Do not rewrite history on the assumption that public copies disappear. Continue the documented fresh-install signing migration for packages affected by the exposed identity.

### Resolved — Relay toolchain's high npm audit findings (development/CI only)

**Repository:** `RP-Android-Apps/secretmessage/relay`
**Initial finding:** `wrangler` 4.151.1 and `ws` 8.22.0 in the development dependency tree produced four high-severity npm audit entries through `wrangler`, `miniflare`, `undici`, and `ws`.

**Fix on this branch:** updated exact development dependencies to `wrangler` 4.173.1 and `ws` 8.23.0, refreshed `package-lock.json`, and raised the declared Node floor to 22.19.0 to match the updated toolchain's transitive requirements. Full `npm audit` reports zero vulnerabilities; all 11 local Workers-runtime relay checks pass. These packages remain development/test/deployment tools, not production dependencies bundled into the Cloudflare Worker.

### Resolved — Oor Arivippu family relay toolchain vulnerabilities (development/CI only)

**Repository:** `RP-Android-Apps/oorarivippu/family-relay`
**Initial finding:** `wrangler` 4.151.1 produced four npm audit entries (three high, one moderate) through `miniflare`, `undici`, and `ws`.

**Fix on this branch:** updated the exact development dependency to Wrangler 4.173.1 and refreshed `package-lock.json`; raised the declared Node floor to 22.19.0 to match the updated toolchain's transitive requirements. `npm audit --audit-level=low` reports zero vulnerabilities; all 19 family-relay unit tests pass.

### Resolved — Website usability-test dependency audit (development/CI only)

**Repository:** `RP-Android-Apps/tools/website-tests`
**Initial observation:** an earlier audit output reported four entries despite no Wrangler dependency appearing in `package.json`.

**Follow-up:** reinstalled exactly from the committed lockfile with `npm ci`, confirmed `npm ls wrangler miniflare undici ws --all` has no such dependency tree, and reran `npm audit --json`: **0 vulnerabilities**. No dependency change was needed. The browser usability suite itself could not run in this container because its packaged Chromium binary requires the missing system library `libnspr4.so`; this is an environment limitation, not a reported test pass.

### Moderate — Secret Message release keystore is committed in the main public repository

**Repository:** `RP-Android-Apps`
**Evidence:** tracked file `secretmessage/signing/secretmessage-release.p12`; signing workflow and `secretmessage/wifi-test/README.md` document the password as a GitHub Actions secret rather than a repository literal. Project documentation describes PKCS#12 encryption as PBES2/PBKDF2-HMAC-SHA256/AES-256 and explicitly acknowledges that the file is public.

I found no matching plaintext password in the repository scan. This is not the same confirmed condition as the legacy `InternetRadio` key/password pair. Still, the encrypted private-key container is available for offline password guessing, and deleting it from the latest commit would not erase public history. **Owner decision after review:** keep the current signer and key placement as-is; no relocation or rotation is authorized. Retain the password only in the existing GitHub Actions secret, keep signing workflow changes restricted, and record this as a knowingly retained residual risk. Do not rotate this signer casually: it is already used for published builds and rotation may break in-place updates.

### Resolved — GitHub Actions pinned to immutable commit SHAs

**Repository:** `RP-Android-Apps`
**Initial finding:** 118 workflow files had 498 `uses:` references that relied on mutable version/tag refs.

**Fix on this branch:** all **498** external-action references across the **118** workflow files now use full commit SHAs. Each line retains the upstream release ref in a comment for readability. The two `setup-python` uses were also advanced from v5/Node 20 to v6/Node 24 before pinning. The workflow-hygiene tests now reject non-SHA or unrecognized action pins, and the full Python test suite passes. Every workflow still declares a top-level `permissions` block; 53 workflows grant one or more write scopes, primarily for publishing or maintenance.

## Positive controls observed

- The main project has a detailed security policy and privacy inventory, documents the known signing compromise and fresh-install migration, and explicitly warns that Secret Message has not received an independent security review.
- All 118 main-repository workflow files declare top-level token permissions; write permissions are explicit rather than inherited accidentally from an omitted workflow-level block.
- Where explicitly configured in the reviewed main-repository manifests, cleartext traffic is disabled for most apps; Ramesh Radio is the documented exception (`radio/src/main/AndroidManifest.xml`) for legacy HTTP station streams. Other manifests rely on Android's target-SDK defaults and were not treated as explicit opt-outs.
- The username-site repository is a minimal static redirect page with no forms or JavaScript found in the reviewed snapshot.
- No additional obvious plaintext API-token assignment was identified by the heuristic source scan. This does not guarantee every secret, including encoded or historical values, is absent.

## Validation performed

- `python3 -m unittest discover -s tools/tests -p 'test_*.py'` — **1,121 tests passed** after providing the repository's YAML parser dependency and complete tag history.
- Secret Message relay local Workers-runtime checks — **11/11 passed** against Wrangler 4.173.1; full `npm audit` — **0 vulnerabilities**.
- Oor Arivippu family relay — **19/19 tests passed** after the Wrangler update; full `npm audit` — **0 vulnerabilities**.
- Website usability-test dependencies — after `npm ci`, full `npm audit` — **0 vulnerabilities**; `npm ls` found no Wrangler/Miniflare tree. Browser suite execution was blocked because Chromium could not load missing system library `libnspr4.so`.
- These checks cover all three `package.json` projects found in the repository.
- Recent GitHub Actions runs inspected for the main repository included successful repository checks and the latest stable-release workflows. This is evidence of those CI runs, not an independent rebuild or a guarantee about every workflow or released artifact.
- After the owner's screenshot, GitHub's repository API confirmed `InternetRadio` as archived; the public Releases API still returned its historical release records.

## Limitations and follow-up

- Android Gradle builds and JVM/device tests were not re-run locally because this environment has no Java runtime. Public GitHub CI results were inspected instead.
- GitHub API calls to inspect repository Actions settings and branch-protection/ruleset configuration returned 403. I could not verify required reviews/checks, Actions allow-lists, secret-scanning settings, or ruleset enforcement; check these in repository settings with an account that has the required access. The repository's archived status was separately verifiable and is confirmed.
- I did not inspect Cloudflare account controls/log retention, Google Play or Play Protect decisions, deployed release artifacts on physical devices, or app behavior across every Android version.
- This report does not certify cryptographic protocol implementation, Secret Message security, app-store compliance, privacy-law compliance, or release provenance.
