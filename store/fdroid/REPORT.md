# Store-channel status — written 14 October 2026, recipe table updated 14 December 2026

This report describes repository artifacts, not external store acceptance. Only the recipe table and the
sentences about the recipes were brought up to date in December; the rest is the October text, written when
the repository published four apps.

## Current distribution

- **GitHub Releases:** all four current stable APK releases are public and remain the verified direct-download channel. Their asset names, sizes and SHA-256 digests are in [`../../docs/published-release-digests.md`](../../docs/published-release-digests.md).
- **Google Play:** CI builds AABs for Live Guard, Ramesh Radio and PulseEQ. This repository does not claim that any of those bundles has been submitted, accepted or published. Live Guard uses all-files access; review the current Play policy and app-specific declaration before submitting it. RP Vocal Remover Studio is currently distributed as a standalone APK and is outside the store-art pipeline.
- **F-Droid:** the `metadata/` directory contains prepared recipes for Live Guard, Ramesh Radio and PulseEQ. Recipe files are not proof of an accepted request or live listing. Check the current F-Droid tracker and repository before reporting external status. RP Vocal Remover Studio has no recipe here.
- **Other third-party stores:** no inclusion or approval claim is made by this repository. Check each store's current policy and listing before referring users there.

## Versions currently referenced by prepared F-Droid recipes

| App | Package | Module | Last recipe version / code | Last recipe source tag |
|---|---|---|---:|---|
| Live Guard (CleanSweep) | `com.universalrp.cleansweep` | `cleaner` | 3.19 / 124 | `live-guard-v3.19` |
| Ramesh Radio | `com.universalrp.tamilnadufm` | `radio` | 1.33 / 33 | `ramesh-radio-v1.33` |
| PulseEQ | `com.universalrp.pulseeq` | `equalizer` | 1.14 / 15 | `pulseeq-v1.14` |

The recipes were moved to these tags and to the `RP-Android-Apps` repository on 14 December 2026 (before that they named the archived `InternetRadio` repository and versions 2.44, 1.9 and 1.3). They were not test-built with the F-Droid build tools; they are not evidence that F-Droid has built or published any version. F-Droid builds and signs its own APKs, which may not update a GitHub-signed installation in place. Explain signing-key differences and potential local-data consequences before recommending a channel switch.

## Repository and migration

The updater clients query `RP-Android-Apps` first and `InternetRadio` second; the prepared F-Droid source recipes pointed to the old repository until 14 December 2026 and name `RP-Android-Apps` now. On 14 October, stable releases for all four apps were seeded on both repositories. Public API metadata and source-selection logic were verified for each newer destination release, with identical asset size/SHA-256 records on the old fallback. This is not yet an on-device retrieval/install test of those exact APK bytes. The owner previously confirmed that all four bridge apps work and manual checks complete without errors; the one-to-two-month grace period is in progress. Keep the old repository and historical assets intact; follow [`../../docs/repository-migration.md`](../../docs/repository-migration.md) before making any repository-URL change.
