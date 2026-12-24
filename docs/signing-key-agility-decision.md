# Release signing-key agility — decision record

**Status: decided 24 December 2026 (owner).** This closes the last
`decisions_open` item in `docs/crypto-posture-inventory.json`. It changes no
key, no pinned fingerprint, and no workflow — it records *when and how* the
current keys will eventually be migrated, so the choice is deliberate rather
than discovered under deadline pressure.

## Current state (verified from the tree, 24 December 2026)

- **Main identity** — certificate SHA-256
  `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`.
  Replacement PKCS#12 generated in October 2026 for the fresh-install
  migration (PR #57; see `docs/signing-key-exposure-2026-10-28.md` and
  `docs/fresh-install-signing-migration.md`). Private values live only in
  Actions secrets, with an encrypted recovery backup in the owner's private
  Drive; the public checkout holds no private key, and CI verifies this
  fingerprint before signing. This identity signs the main-lane apps,
  Tamilan Store, and the TV candidates (the publisher's `SIGNER` pin).
- **Secret Message identity** — certificate SHA-256
  `58e370e417cf6f33234689acd5bf379474f5a8c55f79181d9e892a321bc04f08`.
  Its encrypted `.p12` is committed deliberately (see `SECURITY.md`,
  "Secret Message's signing key is committed to the repository"); the
  password exists only in the `SECRETMESSAGE_SIGNING_PASSWORD` secret, and
  every build fails if the signed APK's certificate differs from
  `secretmessage/signing/certificate-sha256.txt`.
- **Legacy exposed identity** `9e30f4ea…d55` — permanently gated by
  fingerprint in the workflows. History only; not part of this decision.
- **Pinned digests are today's agility mechanism.** Signer fingerprints are
  pinned across the publisher, the signing workflows, Secret Message's cert
  file, and `tools/tests/test_release_signing_boundaries.py`. Any future
  rotation must move all pins together in one reviewed change set — exactly
  what the October 2026 rotation did.
- **Algorithms confirmed 24 December 2026:** both certificates are RSA with
  SHA256withRSAEncryption — the main identity is **RSA-3072** and Secret
  Message is **RSA-4096**. The owner extracted the public certificates from
  the published APKs (`System-App-Disabler-v0.5.6.apk`,
  `Secret-Message-v1.3.0.apk`) on-device, and both SHA-256 fingerprints
  match the pins above exactly. No key material is in the tree, and none was
  touched for this check — only public certificates from published APKs.
  (Had either key turned out unexpectedly weak — e.g. RSA-1024 — this
  decision would have reopened immediately; at 3072/4096 bits both exceed
  112-bit classical strength, and under final IR 8547 neither changes the
  deferral.)

## Why deferring is the right shape

- **NIST IR 8547 final (27 October 2026)** deprecates RSA, ECDSA and EdDSA
  signatures **after 2030 at every key size** and disallows them after 2035,
  naming ML-KEM / ML-DSA / SLH-DSA as replacements. Plan on deprecation
  applying from 1 January 2031 and disallowance from 1 January 2036. This
  final text removed the November 2024 draft's distinction that only
  112-bit sets (RSA-2048, P-224) were deprecated after 2030: under the final
  report, a P-256 or RSA-4096 key is deprecated on the same day as RSA-2048.
  NIST treats *verifying* existing signatures as legacy use, so installed
  apps and already-published APKs do not stop validating when deprecation
  arrives — the dates govern producing new signatures, not trusting old ones.
- **Therefore a classical→classical rotation buys nothing against the
  2030/2035 dates.** It would move every pin, spend device-test cycles, and
  land on an algorithm class that is deprecated on the same schedule. The
  current keys' classical strength is not a practical 2026 concern; the
  exposure that mattered was custody, and that was remediated in
  October 2026 by fresh-install migration to secrets-held keys.
- **The migration vehicle now exists:** Android 17 (API 37) APK Signature
  Scheme **v3.2** signs with a hybrid classical + post-quantum block
  (ML-DSA-65 or ML-DSA-87), treating the hybrid block as an implicit key
  rotation through the signing lineage, while retaining a classical
  v3.0/v3.1 block for older devices. Self-managed keys rotate by generating
  a *new* classical key plus the PQC key (the old classical key may not be
  reused inside the hybrid block) and issuing lineage proofs with
  `apksigner rotate`. Prerequisites: build-tools 37+ and JDK 24 `keytool`.
  CI today runs JDK 17 with build-tools 36.0.0, so adopting hybrid signing
  is a planned toolchain project, not a flag flip — and not an emergency.

## Decision (owner, 24 December 2026): keep current keys; migrate on triggers

1. **No classical rotation, no pin changes.** Both identities stay exactly as
   they are, under their existing custody and boundary tests.
2. **Confirm the two algorithms** — done 24 December 2026 (see above): main
   RSA-3072, Secret Message RSA-4096; recorded here and in the inventory.
3. **Revisit triggers — any one reopens this as a migration project:**
   - **2029 calendar checkpoint:** a written per-app migration plan
     (lineage files, pin moves, device update tests) must exist by then, so
     rollout can complete before the 2031 deprecation window.
   - NIST publishes the revised, possibly more aggressive timeline it
     announced on 3 December 2026.
   - CI moves to JDK 24 + build-tools 37 for other reasons — a hybrid-signing
     pilot on one app then becomes cheap and should be run to prove the
     toolchain.
   - Android 17 (API 37) devices become a material share of installs.
4. **Migration shape when triggered** (per app, candidate-first, as with
   previous rotations):
   - Generate a new classical key and an ML-DSA-65/87 key; both hybrid
     signers must share ancestry with the app's existing signing lineage.
     Preserve the `apksigner rotate` lineage files with the same care as
     keys (they are recoverable from signed APKs, but originals are safer).
   - Keep the standard classical v3.0/v3.1 block alongside v3.2 so pre-17
     devices keep verifying and updating.
   - Do **not** grant rollback capability to the old key
     (`--set-rollback false`): a rollback-capable classical signer would let
     updates bypass the PQC block and negate the gain.
   - Move every pinned fingerprint together (publisher, workflows, Secret
     Message cert pin, boundary tests, Store verification policy) in the
     same change set as the first hybrid release.
   - Device-test the in-place upgrade over the current public release
     (data intact) before publishing, per the usual candidate discipline.
   - API 26/27 caveat: signing lineage is honoured from API 28, so those
     devices will treat a rotated identity as a different signer and need
     the fresh-install path (the accepted October 2026 precedent), with the
     same advance bilingual warning. `minSdk` is 26 for most apps, 29 for
     some.
   - Secret Message migrates on its own schedule within this decision: its
     committed-`.p12` custody and MLS design are not swept into the main
     lane's rollout, and its certificate pin moves only with its own
     candidate build and device tests.

## What this decision is not

- Not "ignore until 2035": the 2029 checkpoint and the triggers above are
  the commitment. If a trigger fires early, migration starts then.
- Not a claim that classical signatures stop verifying in 2031/2036:
  deprecation/disallowance govern new NIST-conformant signing; platform
  verification of existing APKs continues as legacy use.
- No key material, passwords, or extraction steps belong in this repository
  or in chat — ever (standing rule; see `SECURITY.md` and the Drive
  constraints in the project backlog).

## Evidence and references

- `docs/signing-key-exposure-2026-10-28.md` — exposure finding, remediation
  requirements, and the owner decision (PR #57 fresh-install migration).
- `docs/fresh-install-signing-migration.md` — the 13+ replacement-key
  releases and operating instructions.
- `SECURITY.md` — "Deliberate trade-offs in release signing" and "Secret
  Message's signing key is committed to the repository".
- `tools/tests/test_release_signing_boundaries.py` — publication/signing
  boundary guards that any future rotation must move deliberately.
- NIST IR 8547 final (27 October 2026): classical signatures deprecated
  after 2030, disallowed after 2035, all key sizes; existing-signature
  verification is legacy use.
  <https://postquantum.com/security-pqc/nist-ir-8547-final/>,
  <https://secria.me/blog/nist-ir-8547-explained/>
- Android Open Source Project, APK signature scheme v3.2 (Android 17 hybrid
  classical + ML-DSA-65/87, implicit lineage rotation, pre-17 fallback):
  <https://source.android.com/docs/security/features/apksigning/v3-2>

## தமிழ் சுருக்கம்

தற்போதைய இரு கையொப்பத் திறவுகளும் (`7366d76d…` main, `58e370…bc04f08`
Secret Message) மாறாமல் இருக்கும்; எந்தக் கைரேகையும் மாறாது. இறுதி NIST
IR 8547 (அக்டோபர் 2026) அனைத்து classical கையொப்ப வழிமுறைகளையும் அளவு
வேறுபாடின்றி 2030-க்குப் பின் காலாவதியாக்கி 2035-க்குப் பின் தடை
செய்கிறது; எனவே classical-க்கு-classical மாற்றம் பயனில்லை. Android 17
hybrid (classical + ML-DSA) கையொப்பத்திற்கு மாறுவது 2029 சரிபார்ப்பு மற்றும்
பிற தூண்டுதல்கள் நிகழும்போது நடக்கும். இரு சான்றிதழ்களின் வழிமுறை/அளவு
24 டிசம்பர் 2026-இல் பொது APK-களிலிருந்து உறுதி செய்யப்பட்டது (main
RSA-3072, Secret Message RSA-4096); திறவோ கடவுச்சொல்லோ repo-விலோ
அரட்டையிலோ இடம்பெறாது.
