# Contributing to RP-Android-Apps

This repository holds 25 Gradle app modules that share one Gradle root: the 24 regular apps in
`site/catalog-v13.json` plus Tamilan Store (`:secretmessage` is the local preview module; the
published Secret Message and Phone-to-Phone builds live under `secretmessage/` outside this root).
Read this before changing anything: most build and release behaviour is guarded by scripts and
tests, and a "small" edit can change what a public APK contains.

## Ground rules

1. **Do not change release signing, release workflows, or published tags unless the task is
   specifically about them.** The signing situation is documented in
   [`docs/signing-key-exposure-2026-10-28.md`](docs/signing-key-exposure-2026-10-28.md) and
   [`docs/fresh-install-signing-migration.md`](docs/fresh-install-signing-migration.md).
2. **Never commit a new private key, keystore, password or token.** `ci-keystore/` is
   git-ignored on purpose and CI materialises the signer from Actions secrets.
3. **Do not bump `versionCode`/`versionName` in a module `build.gradle.kts`** unless the task is
   a release: a version bump is what triggers candidate builds and publication gates.
4. **Every user-facing string needs Tamil and English.** See `shared/.../AppGuides.kt`,
   `AppLanguage.kt`, and each app's `res/values-ta/strings.xml`.

## Module map

The Gradle project name does not always match the product name. That mismatch is the main source
of confusion when running commands.

| Gradle path | Directory | applicationId | Product name |
|---|---|---|---|
| `:cleaner` | `cleaner/` | `com.universalrp.cleansweep` | Live Guard / CleanSweep |
| `:radio` | `radio/` | `com.universalrp.tamilnadufm` | Ramesh Radio |
| `:equalizer` | `equalizer/` | `com.universalrp.pulseeq` (release); `com.universalrp.pulseeq.debug` (debug) | PulseEQ |
| `:vocalremover` | `vocalremover/` | `com.universalrp.vocalremover` | RP Vocal Remover Studio |
| `:oorarivippu` | `oorarivippu/` | `com.oorarivippu.voiceannouncer` | Oor Arivippu |
| `:smsguard` | `smsguard/` | `com.universalrp.smsguard` | SMS Guard |
| `:voicenotes` | `voicenotes/` | `com.universalrp.voicenotes` (release); `com.universalrp.voicenotes.debug` (debug) | Voice Notes |
| `:expensetracker` | `expensetracker/` | `com.universalrp.expensetracker` | Expense Tracker |
| `:vasanthi` | `vasanthi/` | `com.universalrp.vasanthi` | Vasanthi AI |
| `:podcast` | `podcast/` | `com.universalrp.podcast` | Tamil Podcast Player |
| `:launcher` | `launcher/` | `com.universalrp.launcher` | Elderly Launcher |
| `:dailyvault` | `dailyvault/` | `com.universalrp.dailyvault` | DailyVault |
| `:tamilanstore` | `tamilanstore/` | `com.universalrp.tamilanstore` | Tamilan Store |
| `:tvguard` | `tvguard/app/` | `com.universalrp.tvguard` | Android TV Guard |
| `:appdisabler` | `appdisabler/app/` | `com.universalrp.appdisabler` | System App Disabler |
| `:weeklymoney` | `weeklymoney/app/` | `com.universalrp.weeklymoney.preview.notebook` | Weekly Money |
| `:sitekanakku` | `sitekanakku/app/` | `com.universalrp.sitekanakku` | Site Ledger / சைட் கணக்கு (offline candidate) |
| `:animalvoice` | `animalvoice/app/` | `com.universalrp.animalvoice.experimental` | Animal Sounds |
| `:kurippu` | `kurippu/app/` | `com.universalrp.kurippu` | Kurippu |
| `:filemanager` | `filemanager/app/` | `com.universalrp.smartfiles` | Smart File Manager (candidate, not published) |
| `:smartgallery` | `smartgallery/app/` | `com.universalrp.smartgallery` | Smart Gallery |
| `:announcer` | `announcer/` | `com.universalrp.announcer` | RP Smart Announcer |
| `:voiceengine` | `voiceengine/` | `com.universalrp.voiceengine` | RP Voice Engine |
| `:speechengine` | `speechengine/` | `com.universalrp.speechengine` | RP Speech Recognition Engine |
| `:tamilkeyboard` | `tamilkeyboard/app/` | `com.universalrp.tamilkeyboard.experimental` | Tamilan Keyboard |
| `:rpastrology` | `rpastrology/app/` | `com.universalrp.rpastrology` | RP Astrology |
| `:rpastrology-desktop` | `rpastrology/desktop/` | — (JVM candidate) | RP Astrology Desktop Phase 1 |
| `:secretmessage` | `secretmessage/product/` | `com.rpideas.secretmessage.preview` | Secret Message (local preview only) |

The published Secret Message app is built from `secretmessage/wifi-test/`, which is **not** a
Gradle module in this root — it has its own workflows.

`shared/src/main/java` is not a Gradle module. Each app adds it with
`sourceSets.getByName("main").kotlin.directories.add(rootProject.file("shared/src/main/java").absolutePath)`, so a change
there affects every app that includes it.

## Build and test

Requirements: JDK 17, Android SDK (compileSdk 36), NDK 27 for the apps that package native code.
Gradle is provided by the committed wrapper (Gradle 9.3.1).

Dependency and plugin versions live in `gradle/libs.versions.toml`. All 25 app modules
(including the root plugins) are migrated to catalog accessors (`libs.…`), guarded by
`tools/tests/test_version_catalog.py` and verified by the weekly all-modules workflow. In a
migrated file, never reintroduce a literal version: the exact exception (vocalremover's JNA
`@aar`) is allowlisted in that test (no proven catalog equivalent yet). SmartGallery's media3-transformer/media3-effect stay on 1.5.1 via
their own catalog version key while the other media3 artifacts pin 1.11.0.

The shared Android conventions (compileSdk/minSdk/targetSdk, Java 17, Kotlin JVM 17, lint
reports, and the owner signing identity from `ci-keystore/release.p12`) live in the
`rp.android.application` convention plugin in `build-logic/`. Migrated modules apply
`alias(libs.plugins.rp.application)` and keep only what differs; their own `android {}`
settings run after the plugin and win. `tools/tests/test_convention_plugin.py` guards the
migration and keeps the build-logic AGP/Kotlin versions equal to the root catalog (bump both
files together). Release minification (R8) is opt-in per module on top of the plugin default
(off): currently `:kurippu` (pilot), `:voicenotes`, `:launcher`, `:announcer`, `:podcast`, `:tamilanstore`, `:expensetracker`, `:radio`, `:equalizer`, `:dailyvault`, `:filemanager`, `:weeklymoney`, `:appdisabler`, `:tvguard`, `:smsguard`, `:oorarivippu`, `:vasanthi`, `:cleaner`, `:vocalremover`, `:animalvoice`, `:smartgallery`, `:voiceengine`, `:speechengine` and `:tamilkeyboard`, each with a narrow `proguard-rules.pro`;
`tools/tests/test_minify_pilot.py` pins the exact set so the rollout stays deliberate. The
shared sources under `shared/` are likewise real library modules (`:shared`, plus
`:shared-voice` for the voice package, which `:shared` builds on — weather announcements speak
through the neural voice engine — and which carries the OkHttp dependency; neither is an extra
app): consumers depend on `project(":shared")` instead of injecting the sources through
`sourceSets`, guarded by `tools/tests/test_shared_module.py` (`:expensetracker` keeps deliberate
source subsets).

```sh
# One app, the way CI does it
./gradlew :radio:testDebugUnitTest :radio:assembleDebug

# The release build of an app that has one
./gradlew :smsguard:testReleaseUnitTest :smsguard:lintRelease :smsguard:assembleRelease

# Use a virtual environment and a clone with the published tags (git fetch --tags).
# Workflow tests parse YAML and release-chain checks read local Git tags.
python3 -m pip install 'PyYAML>=6,<7'
bash tools/check_repository.sh
```

Release signing is skipped automatically when `ci-keystore/release.p12` or
`RP_RELEASE_KEYSTORE_PASSWORD` is absent, so local builds produce unsigned or debug-signed APKs.
That is expected; **do not** commit a keystore to make a local build "look like CI".

## Protecting main

After the first successful PR run, a repository administrator can require **Repository source contracts** on `main`. This check runs for every pull request, uses a read-only checkout and needs no signing secrets. Do not require a path-filtered APK job on all PRs: it can leave unrelated changes waiting indefinitely. Block force pushes and deletion. Before enforcing PR-only changes, migrate automated candidate digest and release receipt pushes to reviewed pull requests or a narrowly authorized GitHub App. Never bypass protection for all workflow tokens.

## Where the behaviour tests live

There are two kinds of test, and they are not interchangeable:

- **`tools/tests/*.py`** — Python guards that read source files, the shipped data files, and the
  release metadata. They run in seconds with no Android toolchain and catch policy drift
  (backup flags, privacy disclosures, station-seed integrity, catalog consistency). Most of the
  repository's safety net is here.
- **`<module>/src/test` and `src/androidTest`** — JVM and instrumented Kotlin tests that exercise
  real behaviour. Several modules set `testBuildType = "release"`, so instrumented tests run
  against the release-signing configuration.

A guard that only greps for a string proves the string exists, not that the feature works. Prefer a
test that runs the function, and when you touch a data file that ships inside an APK (for example
`radio/src/main/assets/stations_seed.json`), add an assertion that would have caught the change.

## Data files that ship inside the APK

| File | Generated by | Guarded by |
|---|---|---|
| `radio/src/main/assets/stations_seed.json` | `tools/fetch_stations.py` (monthly, `.github/workflows/refresh-stations.yml`) | `tools/tests/test_station_refresh_preservation.py`, `test_radio_reference_catalogue.py` |
| `site/catalog-v*.json` | `tools/build_store_catalog.py` | `tools/tests/test_privacy_disclosures.py`, `test_store_*` |
| `tamilanstore/src/main/assets/catalog.json` | `tools/build_store_catalog.py` | `tamilanstore/src/test/.../CatalogTest.kt` |

The station refresh regenerates its file from the public directory. Rows whose `source` is
`reference-directory` or `reference-manual` carry reviewed provenance (`referenceScreen`,
`auditStatus`) that the fetcher cannot rebuild, so the fetcher preserves them; do not "simplify"
that away.

## Pull requests

- Keep one concern per PR; release-tooling changes must not ride along with feature changes.
- State which apps are affected and whether you built them.
- Say explicitly when something was **not** verified (no device, no emulator, no network). The
  docs in this repository consistently mark what was and was not tested, and reviewers rely on it.
- If you change `PRIVACY.md` claims, update the matching guard in `tools/tests/` in the same PR.

## Security issues

Do not open a public issue for an exploitable problem. Contact the maintainer listed in
[`PRIVACY.md`](PRIVACY.md), or use GitHub's private vulnerability reporting on this repository.
Signing-key concerns are covered by [`docs/signing-key-exposure-2026-10-28.md`](docs/signing-key-exposure-2026-10-28.md).

## Daily Collection candidate only

The Daily Collection candidate workflow stages `:dailycollection` from the reviewed
snapshot in `tools/stage_daily_candidate.py` into a disposable checkout. Its package
is **com.universalrp.dailycollection.preview.notebook** (`dailycollection/app/`).
It is not included in normal settings, production catalogs or publication jobs.
To update the snapshot, review the module and inventory delta together. Do not
merge the old branch workflow. Test only synthetic `.dvasool` notebooks; never
convert Weekly Money `.vvasool` data into daily receipts.
