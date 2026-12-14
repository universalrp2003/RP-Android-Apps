# F-Droid metadata and build recipes

This directory contains source-build recipes for the three apps currently prepared for store metadata: Live Guard, Ramesh Radio and PulseEQ. The recipes point to public release tags in `universalrp2003/RP-Android-Apps` and select each Gradle module with `subdir`.

Prepared recipes:

| App | Metadata file | Source module | Last recipe tag |
|---|---|---|---|
| Live Guard (CleanSweep) | `metadata/com.universalrp.cleansweep.yml` | `cleaner` | `live-guard-v3.19` |
| Ramesh Radio | `metadata/com.universalrp.tamilnadufm.yml` | `radio` | `ramesh-radio-v1.33` |
| PulseEQ | `metadata/com.universalrp.pulseeq.yml` | `equalizer` | `pulseeq-v1.14` |

On 14 December 2026 the three recipes were moved from the archived `InternetRadio` repository and from versions 2.44, 1.9 and 1.3 to this repository and the public tags above (Live Guard 3.19 / code 124, Ramesh Radio 1.33 / code 33, PulseEQ 1.14 / code 15; version and code read from each tag's Gradle file). They were **not** test-built with the F-Droid build tools and nothing has been submitted to F-Droid. The current GitHub APK versions and published hashes are recorded in [`../../docs/published-release-digests.md`](../../docs/published-release-digests.md). RP Vocal Remover Studio is currently a standalone GitHub-release APK and has no recipe here. Recipe presence means only that metadata is prepared; verify the F-Droid issue/merge-request status before stating that an app is accepted or available.

## Build and signing notes

F-Droid builds source and distributes APKs signed with its signing identity. Those APKs are not normally install-over updates for copies signed with this project's key. Anyone switching an installed direct-download app to a separately signed store build may need to uninstall the former copy first; warn users about potential local-data loss and follow the store's current installation guidance. Do not promise signature continuity between channels.

The recipe's `commit` is the source tag for the version declared by that recipe; it can lag the latest GitHub release. When preparing a recipe update, keep its `versionName` and `versionCode` aligned with the module's Gradle configuration and tagged source. Before opening or updating a request, validate the metadata with F-Droid's current tools and policies; do not assume a prior submission state remains current.

## When preparing a recipe update

1. Build and verify the app using the normal CI release workflow. Never change an already published tag or replace its APK.
2. Confirm the source tag contains the exact Gradle module and version referenced by the recipe.
3. Update the corresponding YAML `Builds` entry and `CurrentVersion` fields together.
4. Review permissions, network behavior, bundled assets, licenses and third-party notices against the exact source revision.
5. Submit the metadata using the current F-Droid contribution process, then record any review outcome in [`REPORT.md`](REPORT.md). Do not describe a submitted request as accepted until the repository listing is live.

The recipes name `RP-Android-Apps`, the active source and release repository. The owner archived `InternetRadio` on 12 December 2026; its releases stay readable and some installed app versions may still ask its address as a second update source, so it must not be renamed or deleted. History: [`../../docs/repository-migration.md`](../../docs/repository-migration.md).
