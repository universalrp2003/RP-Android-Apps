# The update path in `shared/` has almost no test coverage

Initial measurement: 5 December 2026 at `d772448`. The original investigation changed no source. Current branch follow-up: TV Guard now joins the shared notice, while System App Disabler uses a module-local, bounded catalog adapter because it intentionally avoids compiling the broad shared source tree. Both are candidates only; no release or publication is approved by this change.

## The gap

`shared/src/main/java/com/universalrp/updates/` holds 15 Kotlin files that decide **whether a user
is told an update exists**. `shared/` is not a Gradle module; it is folded into every app with a
`java.srcDir`, so it has no `src/test` of its own and no test task. Result: **zero unit tests**.

What is covered at all:

| Component | Tests |
|---|---|
| `AppUpdates.newer()` — version comparison | 9 assertions across 2 app test sets (`cleaner`, `oorarivippu`) |
| `OfficialReleaseVersion` — the actual release-metadata parser | **none** |
| `ReleaseRepositorySources` — official-page and official-asset URL checks | **none** |
| `UpdateReminderPolicy` — once-per-day gate | **none** |
| `DailyWebsiteUpdateNotice` — the UI that decides to show the notice | **none** |

`OfficialReleaseVersion.latest()` is the most consequential function in the app footprint after the
media players: it fetches the GitHub releases feed, filters drafts and prereleases, matches the tag
against `app.tagPrefix`, checks the asset name, size, `sha256:` digest and download host, and picks
the newest. If it is wrong in the permissive direction, users are told to install a version that
does not exist. If it is wrong in the restrictive direction, they are never told about a release.
Neither is caught anywhere today.

## What the missing tests already hide

I expected inconsistency here and found less than I claimed on the first pass, so the corrections
are recorded rather than quietly dropped.

**Initial measurement (now superseded):** `assetPrefixes` and `ids` agreed on fourteen apps. The
current shared maps agree on fifteen apps, including TV Guard, and each has a root-level
`AppUpdates.Control(...)` call. System App Disabler is intentionally absent from those maps and uses
its local adapter; Tamilan Store has its own Store update flow; Weekly Money has no public
self-update notice. An earlier note in this investigation claimed `official` was a missing entry;
`official` is a *link* entry, not an app id, and that claim was wrong.

**Still true, and still untested:**

1. **Two hand-maintained lists must agree.** The agreement above is a coincidence of care, not of
   construction: the two maps are the same fifteen apps written twice, in opposite directions, and
   nothing fails if one gains an entry the other lacks. `AppUpdates.Control` returns early for an
   unknown prefix, so the failure mode is *silence* — an app that quietly stops telling users about
   updates.
2. **The version shape is specified three ways.** `AppUpdates.newer()` requires
   `[0-9]+(\.[0-9]+){1,3}`; `OfficialReleaseVersion` extracts `([0-9]+(\.[0-9]+){1,3})`; and the CI
   tools parse the same strings in Python. No test asserts that the Kotlin and Python views accept
   the same set of version strings, so a version like `3.13.1` could be accepted by one and dropped
   by the other.
3. **`OfficialReleaseVersion.latest()` is entirely unexercised.** Its branches — draft, prerelease,
   wrong tag prefix, asset not `uploaded`, asset name mismatch, size out of range, missing
   `sha256:` digest, wrong download host, pagination boundary — have no test at all. Both failure
   directions are user-visible: too permissive tells users to install something that does not
   exist, too restrictive means they are never told about a release.

## Why this was not fixed here

`shared/` has no module, so giving it tests means adding a test source set to each consuming app, or
promoting `shared/` to a real Gradle module with `testImplementation(kotlin("test"))`. The second is
the right answer and it is a build-system change across 20 modules — it needs the Android toolchain
to verify, and this sandbox has none (see the toolchain note). Guessing at a `settings.gradle.kts`
change that cannot be compiled is worse than leaving it documented.

The cheap part — a CI-side check that the two prefix maps agree — needed only the Kotlin literals
parsed from Python, which does not require a compiler. That is follow-up 1, and it is done.

## Recommended follow-ups, smallest first

1. ~~A Python test that reads both Kotlin maps~~ — **done** in this pass:
   `tools/tests/test_shared_update_maps.py`. It asserts the two maps name the same apps, that every
   app in `assetPrefixes` is a real `SisterApps` id, that exactly `appdisabler`, `tamilanstore` and
   `weeklymoney` are excluded from the shared path. Update (2026-12-29): the seven
   standalone-module apps — `announcer`, `voiceengine`, `speechengine`, `smartgallery`,
   `kurippu`, `tamilkeyboard`, `phonetophone` — were added to the SisterApps About
   directory only (every public release is now listed in every app's About screen);
   they still have no shared self-update notice wired, so they join the excluded set
   above. No asset prefix embeds a
   version (since `expectedAssetName` appends `-v<version>.apk`). Dropping one entry from either map
   now fails the suite instead of silently muting update notices for that app.
2. **Decide the version-shape contract** between Kotlin and Python (item 2 above): pick one
   grammar for release versions and assert the Python tools agree with it.
3. **Promote `shared/` to a Gradle module** with a `jvmTest`/`test` source set, then move
   `AppUpdates.newer` tests there once instead of duplicating them per app.
4. **Unit-test `OfficialReleaseVersion.latest()`** against a captured, checked-in GitHub releases
   JSON (draft, prerelease, wrong tag prefix, wrong asset name, wrong digest, wrong host, pagination
   boundary). Every one of those branches is currently unexercised.
