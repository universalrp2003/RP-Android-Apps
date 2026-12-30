# Project guidance and owner decisions

For editable work labels, use `YYYY-MM-DD HH:mm IST · N — subject` with the start time and a sequential count starting at 1. Keep platform-assigned branch names unchanged. Do not include personal contact details in test evidence.

[Archived November development notes](docs/archive/sms-guard-development-2026-11.md)

## Mandatory Pre-PR Checklist (All AI Agents)

Every agent (Arena, Antigravity, Codex, any other) must verify all of these before opening a PR. CI enforces most of them automatically; the rest are review-time duties.

1. **Branch fresh from latest `origin/main`.** `git fetch origin` and branch from `origin/main`; never stack on a stale arena branch. One app per round: name the app in every commit and in the PR title (`[<app>-<version>-only]`, `[publish-<app>]`).
2. **`site/catalog-v13.json` honesty.** Never touch it without checking each changed app's `offlineOnly` against its manifest's `INTERNET` permission — true means no INTERNET, false means INTERNET (enforced by `tools/tests/test_offline_only_truth.py`). If you flip a flag, also add the build-catalog override in `tools/build_store_catalog.py` and update every live catalog, or Pages regeneration reverts it.
3. **Run the tests before the PR.** Unit tests for the touched app plus the full policy suite: `python3 -m unittest discover -s tools/tests` and `python3 tools/verify_apps_localization.py`. All green locally first; do not open a PR (or merge) on red.
4. **`tr(en, ta)` argument order.** The shared `tr()` helper takes English first, Tamil second. Swapped arguments are the classic wrong-language bug — check every touched `tr(...)` call.
5. **Destructive actions need friction.** Deleting or overwriting user data requires a bilingual confirmation dialog, and Edit/Delete (or similar) icons must be real `IconButton`s with minimum 48 dp touch targets so a tap on Edit can never land on Delete.
6. **Unified RP Ideas About contract.** Every release/version bump keeps the dynamic `BuildConfig.VERSION_NAME`, both contributors, Website/GitHub/Latest-Release links, the numbered `SisterApps.all` list, the Guide link, the honest offline/online disclosure, and “Do not bypass an Android security warning.” (enforced by `tools/tests/test_about_page_contract.py`).
7. **Release security posture.** Every active app manifest explicitly sets `android:usesCleartextTraffic="false"` and `android:allowBackup="false"`; native-library apps ship ARM-only `abiFilters` (`arm64-v8a`, `armeabi-v7a`); every FileProvider subdirectory is covered in the paths XML; `dataSync`/`mediaProcessing` services override `onTimeout`; every wakelock acquire has a timeout (all enforced in `tools/tests/`).
8. **Publish only verified bytes.** Candidate first, publish after its own checks pass; never reuse a tag or overwrite an asset; update website/catalog/digest pointers only after the public asset's size and SHA-256 are verified; merge via PR to `main` and confirm the Pages deployment itself (branch build success is not deployment).

## Standing rule — one app per round, owner direction 14 December 2026

- Owner's words after the PulseEQ 1.14 publication: "We are publishing pulseeq but why you check and run on emulator expense tracker, tamilan store, sms guard etc etc its time and energy waste … if i asked you to build and publish just do for that one application dont touch anything in future". This is a standing instruction and repeats the 13 December "make it all separate" decision.
- What had happened: a release round also edits `shared/`, `tools/`, the website, the Store catalog and the second copy of `SisterApps.kt`. Those paths started 17 workflows of other apps on the branch push, and many of them again on the pull request and on the merge to `main`. The agent also dispatched `Build APK` with app `all` and reran four failed checks of other apps. None of that was asked for.
- **Name the app in every commit of a round and in the pull-request title:** `[<app>-<version>-only]`, for example `[pulseeq-115-only]`, `[smsguard-1127-only]`, `[tvguard-1511-only]`, `[liveguard-320-only]`. A publish marker (`[publish-pulseeq]`, `[publish-smsguard]`, …) scopes the run the same way. Workflows of other apps then show as "skipped"; no runner starts. Create the pull request with the marker already in its title (`gh pr create --title "… [pulseeq-115-only]"`): `gh pr merge --merge` copies the title into the merge commit, which is what keeps the push to `main` to one app. Do not quote a marker of another app in a commit message; the guard reads the whole message.
- The rule lives in `tools/ci_scope.py` (`GUARDS`: workflow → app words) and each guarded workflow carries the generated job-level `if`. `tools/tests/test_ci_scope.py` fails when a workflow that another app's round can start is neither guarded nor in the short `ALWAYS_ON` list (Repository checks, website checks, Pages deploy, the Store publisher that already asks for its own marker). **A new app workflow that watches `shared/`, `tools/` or a pointer file must be added to `GUARDS`.** App words: `pulseeq`/`equalizer`, `liveguard`/`cleaner`/`cleansweep`, `radio`, `vocalremover`, `launcher`, `podcast`, `vasanthi`, `appdisabler`, `expensetracker`, `oorarivippu`, `secretmessage`/`phonetophone`, `smsguard`, `tamilanstore`, `voicenotes`. TV Guard needs no guard word: its workflows start only from `tvguard/**`.
- **Agent conduct in a one-app round:** do not dispatch `Build APK` with `all`; do not start, wait for or rerun a workflow of another app; when another app's check fails or is skipped, say so in one line and leave it. Check only the named app's runs plus Repository checks, the website checks and the Pages deploy.
- Known cost, accepted by the owner's instruction: a change in `shared/` made for one app is not compiled against the other apps in that round. A break shows at the next build of the other app. **Do not dispatch `Build APK` with `all` to cover it**; the older advice to do so (13 December) is withdrawn.
- **A push without a marker (changed in the CI audit below):** the seven stable release workflows (Expense Tracker, Elderly Launcher, Oor Arivippu, Tamil Podcast Player, SMS Guard, Vasanthi AI, Voice Notes) no longer build. They build only when the commit message names their app. Every other workflow still follows its path filter, so an unmarked `shared/` change still starts the test builds of the apps that compile it.

## NON-IGNORABLE RELEASE RULE: Unified RP Ideas About Page

On EVERY app release or version bump, the app MUST:

1. Use `RpIdeasAboutSection` (from `:shared`) — or, for standalone modules that do not depend on `:shared`, match every required section itself: dynamic `BuildConfig.VERSION_NAME`, Contributors with Ramesh prathap .R + Arena.ai Agent Mode, Official Website + GitHub + Latest Release links, numbered sibling apps list synced with `SisterApps.all`, Guide link, honest offline/online disclosure, and "Do not bypass an Android security warning."
2. Keep `SisterApps.all` version and `publishedVersion` synced with the released version and `site/catalog-v13.json`.
3. Never skip this rule for any release PR.

Enforcement: `tools/tests/test_about_page_contract.py` (run by `tools/check_repository.sh`) fails any change that drops a required About element from `SuiteAbout.kt`, un-adopts a module in `ADOPTED_ABOUT_MODULES`, reintroduces hardcoded version literals into `SisterApps.projectLinks()`, desyncs a `SisterApps.all` published version from `site/catalog-v13.json`, or removes this section from `AGENTS.md`/`PUBLISHING.md`.

## CI audit — dead, duplicate and unwanted rules removed, 14 December 2026

- Owner request: "investigate fully anything look like unusual unwanted rules there ? find it and fix it make everything perfect and clean", with no time and energy wasted. Measured first: the last 1,000 workflow runs (12 December 01:02 UTC to 14 December 14:00 UTC) took **56.9 hours** of runner time across 56 of 118 workflows.
- **Stable release workflows build only when named.** `expensetracker-release.yml`, `launcher-release.yml`, `oorarivippu-release.yml`, `podcast-release.yml`, `smsguard-release.yml`, `vasanthi-release.yml` and `voicenotes-release.yml` carried deny-lists (`paths-ignore`): every file not on the list started them. "Remove stale Weekly Money app ordinal from README" (12 December) ran seven signed release builds; each of the seven ran 51 or 52 times in 2.5 days. Now: no path filter, and the job runs on a push only when the message has `[<app>-…-only]` (candidate) or `[publish-<app>]` (publish); Voice Notes also keeps `[candidate-voicenotes]`. "Run workflow" always works. Any other push lists the workflow as "skipped" for a second and starts no runner. **To get a signed candidate of one of these seven apps, the commit must carry the app's marker.** `RELEASES` in `tools/ci_scope.py`.
- **No workflow runs for a pull request except Repository checks.** Eleven workflows ran the same commit a second time for the pull request (524 of 3,414 runner minutes). Every pull request comes from an `arena/**` branch of this repository and the push has already run. Do not add a `pull_request` trigger to an app workflow.
- **24 workflow files deleted because nothing could make their job run:** the old Tamilan Store candidates 0.18, 0.19, 0.20, 0.22, 0.23, 0.24 and 0.25 and `publish-tvguard-1-5-6.yml` (every job `if: false`, triggers still live: about 170 "skipped" runs in 2.5 days), and 16 publishers and checks whose job required a session branch that no longer exists (Kurippu 1.0, 1.3 and 1.4, Tamilan Store 0.15 to 0.18, Animal Sounds 0.21 and 0.22, Weekly Money 1.0 and 1.2 to 1.5, `weeklymoney-preview.yml`, `liveguard-radio-timeout.yml`). Their scripts under `tools/` and their past runs stay. Git keeps the files.
- `refresh-stations.yml` had a path filter and no branch filter. GitHub does not apply a path filter to a tag push, so **every release tag started a station refresh on the tag** (16 runs, 8 failed). It now names its branches.
- `Build APK` ignored only four of the sixteen app folders it does not build, so a push that changed only `tvguard/` or `launcher/` built Live Guard, Radio, PulseEQ and Vocal Remover. All sixteen are listed now and checked against `settings.gradle.kts`. Three ignore entries for workflow files that no longer exist are gone. Its job had no time limit (GitHub's default is six hours); it has 90 minutes. **Do not add `AGENTS.md`, `docs/**` or `**/*.md` to that ignore list:** the PulseEQ publish commits edit only those and `releases/`.
- `radio-candidate.yml` watched `tools/**`: any change to any tool or test started a signed Radio build. It now watches the two tools it runs.
- `secret-message-mls-spike.yml` and `secret-message-mls-rs-candidate.yml` failed on every run on record (8 of 8 and 11 of 11, about 12 and 20 minutes each) and started on their own. They are manual now. The cause is their RustSec audit step (see "Open, with the cause known" below); repair them in a Secret Message round and restore the push trigger then.
- **`live-voice-check.yml` had never run its test.** Every weekly run from 1 November to 13 December 2026 failed within a minute with no result file. The workflow now writes Gradle's reason as an annotation, which showed: `Test.getTestClassesDirs() is null`. The `testLiveStudioVoice` task in `cleaner/build.gradle.kts` was registered without test classes or a classpath. It now borrows both from `testReleaseUnitTest` (cleaner's tested build type), lazily, so no other build resolves them. First run that reached the test: 49310704283 (2 min 34 s in Gradle, result artifact uploaded); run 49311943042 on `08146cb3` wrote the notice "The voice service answered. tests=1 skipped=0 failures=0 errors=0". The task has `ignoreFailures`, so the run stays green when the voice service does not answer; the counts are written to the run page as a notice or a warning. Nothing in the Live Guard app changed.
- A run whose job is skipped no longer joins a publication queue (`QUEUES` in `tools/ci_scope.py`: `Build APK` and the seven release workflows). GitHub keeps one waiting run per concurrency group and cancels the older waiting one, so a skipped run could cancel a publication that was waiting its turn.
- `secret-message-preview.yml`, `secret-message-relay.yml` (it deploys the relay on a push), `secret-message-mls-upstream-candidate.yml` and `dailycollection-candidate.yml` carry the one-app guard now: each watches its own file, so an edit to the file started it.
- Three documents told the agent to dispatch `Build APK` with `all` after a `shared/` change (this file, `PUBLISHING.md`, `docs/github-release-rules.md`), against the owner's instruction of the same day. Corrected.
- `tools/tests/test_workflow_hygiene.py` (`WorkflowWasteTest`) and `tools/tests/test_ci_scope.py` now fail on: a job with no `timeout-minutes`, a workflow that is switched off but still triggered, a job bound to one `arena/<id>` branch, a push trigger without `branches`, a `pull_request` trigger outside Repository checks, a new schedule, an unguarded workflow that starts when its own file is edited.
- **Left as they are, with the reason:** 27 manual tools whose push trigger names a deleted branch (only "Run workflow" starts them; they cost nothing); the three schedules (`cleanup-artifacts.yml` every six hours, about one minute; `live-voice-check.yml` weekly; `refresh-stations.yml` monthly); the build on `main` after a merge; the three workflows that each build Radio (`Build APK`, `app-candidates.yml`, `radio-candidate.yml`).
- **Repaired the same day (second pass):**
  - **The station refresh only adds.** It rebuilt the whole list from the directory each time. That deleted 240 stations and all 103 reviewed rows on 1 December, and after reviewed rows were preserved it still dropped the reviewer's notes from the one annotated row whose `source` is `directory` (Punnagai Radio): eight runs from 5 to 14 December stopped with "evidence 83->82". Now a listed station stays where it is, unchanged; stations the list does not have are appended while fewer than `MAX_TOTAL` (560) generated rows exist; nothing new means no file change and no commit. The workflow fails when any listed row was changed, moved or removed, and runs the three station-list test files before it commits. Run 49321172350 was the first green one and appended 47 rows (616 → 663). Four of them were Mexican stations under Tamil FM: the name search for "oli" matches inside "Colima" and "Radiópolis". The fetcher (`tamil_claim`, used for directory rows and for the codec re-check) now refuses a station whose only claim to be Tamil is the search word unless that word is a word of the station's name or, when longer than three letters, begins one. The four, and "Maayboli Marathi" which a later run brought, were taken out before the merge. Run 49324977376 was stopped by the list's own tests before its commit step, as designed. **Result on this branch: 663 rows, the first 616 identical to the audited list, 47 appended (34 in Tamil categories, 9 India news, 4 world news), all marked verified by the directory's own check. The list is full (560 of 560 generated rows), so a refresh adds nothing more until `MAX_TOTAL` is raised or rows are removed.** A full list is not sent to the directory at all (the run on `main` after the merge, 49329340073, spent seven minutes asking and probing to add nothing; it ends in seconds now). None of the 47 is in a released app yet; they ship with the next Radio release. **Removing a station is a hand edit in a commit, never the refresh.** Until that edit is committed, `test_the_guard_actually_runs_and_passes_on_the_shipped_seed` fails: it compares the file with `HEAD`.
  - **Found, not changed: the list in the published Radio 1.33 has nine Mexican stations and one Greek one under Tamil FM** for the same reason (`LA KEBUENA …`, `EXA FM …`, `Alexandroupolis Dee Jay 94.8`, …). Removing them shifts the rows that `catalogue-audit-receipt.json` pins by position, so it belongs in a Radio round with a new audit receipt.
  - Three release workflows (`expensetracker`, `vasanthi`, `voicenotes`) created the release without `--target`, so the tag could land on the tip of `main` instead of the built commit. All 18 `gh release create` commands name the commit now (tested).
  - `smsguard-test-apk.yml` queues per branch. `store/fdroid/` names this repository and the current tags (not test-built with the F-Droid tools, nothing submitted).
- **Open, with the cause known:** the two Secret Message research lanes stop at their RustSec audit step: `libcrux-kem` 0.0.9 (RUSTSEC-2026-0620, through the OpenMLS graph) and `libsqlite3-sys` 0.35.0 (from the pin `rusqlite = "=0.37.0"` in `secretmessage/native-mls-rs/Cargo.toml`). Neither crate is linked into the Secret Message app. The gate is doing its job: do not add ignore entries or remove the step; upgrade the research dependencies in a Secret Message round. `dailycollection-candidate.yml` "failed 4 of 8 runs on 12 December" was history: the next commits on that branch passed. The scripts of the 24 deleted workflows are still under `tools/` and `tamilanstore/tools/`.
- Cost of the new rule, stated plainly: every push now lists the seven release workflows as "skipped" (grey, about one second, no runner). GitHub cannot filter on a commit message before a run exists.

## PulseEQ 1.14 — LED spectrum removed, named saved curves, song ranges, 14 December 2026 (published)

- Owner report: the TV's processor reached 100% after a few songs in PulseEQ. The source review found no processor bug in Android TV Guard and named PulseEQ's LED spectrum as the most likely cause. **Nothing was measured.** Owner decision, 14 December 2026: "build pulseeq without spectrum remove that process eating battery drain feature completely", add "save custome 20 band equaliser setting save option with name", and "maybe show which frequency is high and which frequency is low on this song".
- **The LED spectrum must not come back, also not behind a switch.** `ui/LedSpectrum.kt`, the analyser in `EqEngine` (`BandPassFilter`, `levels`, `peaks`), the switch, both brightness sliders and the two preference keys are removed. Do not add any per-sample analysis or per-frame drawing to PulseEQ. A flat or bypassed engine does no per-sample work.
- Named curves: `audio/SavedCurves.kt` holds the rules (30 curves, 24-character names, built-in names and `Custom` reserved, same name replaces, tab-separated storage in the private `pulseeq` preferences). `Save` on the Bands page, `Save current` and the `Your saved curves` list on the Presets page. Wherever a curve name is derived, use `SavedCurves.nameFor`, not `Presets.matchName`. A saved name is the user's own text: show it with the plain Material `Text` (`PlainText`), never through the translation wrapper.
- "This song's sound": `audio/SongTone.kt` takes 8192 frames once per second of music, before the equalizer, runs one FFT and averages over the song so far; six ranges, the strongest reads 0 dB. `ui/SongToneCard.kt` shows two lines and, after a tap, six plain bars. Keep it without animation and keep the player page short (the 13 December rule: no long help text, the song list keeps its room).
- Also in this candidate: `PlayerEngine.writeToTrack` returns false on a failed output and the loop opens a new `AudioTrack` (three failures in a row end the song) instead of decoding at full speed into nothing; the 16-bit buffer is reused; the battery-optimisation check runs every 15th tick. The 1.13 player rules below still hold.
- `tools/tests/test_pulseeq_theme_contract.py` still pins `LevelTools` in `ui/EqualizerScreen.kt`: the `Save` row sits before the `Shift the whole curve` row, and nothing may be added after the two `IconChip`s.
- Evidence on source `a2b1fc9f`: candidate verification run 49263408016 SUCCESS (equalizer job: source gates, `:equalizer:testDebugUnitTest` with the new `SongToneTest` and `SavedCurvesTest`, `:equalizer:assembleRelease`); Build APK run 49263407872 SUCCESS on its first attempt, PulseEQ only, publish step skipped. **Current candidate: artifact `pulseeq-apk` of run 49263407872, `PulseEQ-v1.14.apk` 12,231,329 bytes, SHA-256 `74847e9329e73ccc99080d26e834ee25c8686a82833eb05fe5bae02c22bf698b`, artifact expires 21 December 2026.** `System App Disabler Candidate APK Build` run 49263407935 failed on attempt 1 and passed on attempt 2 of the same commit; cause not established (logs are unreadable from the agent sandbox). Not verified: no phone or TV install, no audible check, no processor measurement.
- **Owner's device test, 14 December 2026 (candidate of run 49263407872 on a phone and on a TV; private screenshots, do not commit them):** "Now processing is player stop 6% song playing time max 27%". The screenshots show no spectrum on the Bands and More pages, the saved curve `My curve 1` on the Presets page and in the status chip, and `This song's sound` with its six bars on phone and TV. These are the owner's readings on one TV, not a controlled before-and-after measurement; one TV photo (Bands page) shows 49% on the TV Guard pill and was not explained. Not reported: deleting a saved curve, the Tamil layout, reopening the app.
- **Owner approval to publish, 14 December 2026:** "You can publish now everywhere". This approves PulseEQ 1.14 only. Publish with the standard `[publish-pulseeq]` marker; `Build APK` builds the release APK in the publishing run, so the public file is a fresh build of the device-tested source and the release note says so. Before the publish commit, Build APK run 49273643620 (`workflow_dispatch`, app `all`, no publication) passed on `f3a6b294`: all four apps compile and pass their suites with the changed `shared/` files.
- **Published, 14 December 2026:** marker commit `dc9f963c`, Build APK run 49276195880, tag `pulseeq-v1.14` on that commit, release id 481543069 public at 2026-12-14T11:34:26Z. API-reported asset: `PulseEQ-v1.14.apk`, 12,231,329 bytes, SHA-256 `720ccf9254b704b7f92054d8b2160ef645d1aef0d405501aae9e7838211b808b` (the candidate had the same size and a different digest). **Public PulseEQ is now 1.14 / code 15; `SisterApps` carries `publishedVersion = "1.14"`.** Pointers advanced in the follow-up commit: catalogs (site v1–v8 and the Tamilan Store asset), website card (first card and first table row; the spectrum wording is gone; the note "screenshots are from an earlier version" stood until the owner sent five 1.14 screenshots on 14 December 2026, which now are `site/images/pulseeq.jpg` (Bands, 720×1640) and `site/images/pulseeq/1–4.jpg` (Presets, Player song sound, Player controls, Background & coverage; 400×911, metadata stripped). The Tamilan Store's bundled `pulseeq-1…4.jpg` are still the older pictures with the spectrum; they change with a Store round), structured data, Pages APK mirror (1.13 replaced by 1.14), release dates, root and module README, changelog, published-digest ledger and the three test pins. **Never push another `[publish-pulseeq]` for 1.14.** Still open: the website screenshots show the removed spectrum (the owner's 1.14 screenshots are private and were not used); the stale F-Droid recipe; the 700 ms ticker that still runs in the background, the `EqService` callback overwrite and audio focus (found in the CPU review, undecided).
- "Expense Tracker stable release" run 49276195799 failed on the marker commit in its Gradle step on attempt 1; that commit changed documentation only and the same sources had passed on `a2b1fc9f`. The rerun of the failed job (attempt 2, no change) passed. Cause not established (logs are unreadable from the agent sandbox).
- What follows in this line describes the hold before approval and is history. Held candidate 1.14 / code 15; public PulseEQ stays 1.13 / code 14. `SisterApps` carries `version = "1.14"` with `publishedVersion = "1.13"` (the appdisabler copy must stay byte-identical). No publish marker, no website, catalog, Store or README pointer change until the owner approves. Details, the not-verified list and the device checklist: [docs/pulseeq-1.14-candidate.md](docs/pulseeq-1.14-candidate.md).

## PulseEQ 1.13 — folder picker and seek slider, 13 December 2026

- Owner request with three private phone screenshots: the player made the owner tick 82 songs one by one in Android's file picker, and had no way to move to a wanted time in a song. Asked for a folder option and a manual seek slider. Do not commit the screenshots.
- Implemented as candidate 1.13 / code 14 and **published on 13 December 2026 after owner approval (see the publication line below); public PulseEQ is now 1.13 / code 14.** `SisterApps` carries `version = "1.13"` with `publishedVersion = "1.13"` (the appdisabler copy must stay byte-identical). What follows in this line describes the hold before approval. No publish marker was pushed and no website, catalog, Store or root README pointer changed. The request asked for the feature, not for publication: publish only after the owner says so, and then follow the usual marker, digest and pointer steps.
- Player tab: `Choose a folder` (`OpenDocumentTree`) sits beside the kept `Choose audio files`. One read-only persisted grant on the folder replaces one grant per song. `AudioFolder.listSongs` reads the folder then its sub-folders in file-manager order, bounded to 1,000 songs, 3 levels and 200 folder listings; playlists and hidden files are skipped. No new permission, no manifest change, nothing copied or uploaded.
- Seek: `PlayerEngine.seekTo` only posts a request. The audio thread seeks the extractor, flushes the codec, **rebuilds the AudioTrack** and resets the filters. Keep these: a seek waits for the first AudioTrack (an early codec flush can lose codec-specific data); a rebuilt track starts only `if (!paused)`; the end-of-song drain compares against `framesInTrack`, not the song-wide `framesWritten`, because a rebuilt track's playback head restarts at zero.
- Evidence on source `ffd05b3`: app-candidates run 49082955661 SUCCESS (equalizer job: source gates, `:equalizer:testDebugUnitTest`, `:equalizer:assembleRelease`, APK capability and identity checks). Build APK run 49082955626: **attempt 1 failed in "Build the APKs", attempt 2 on the same commit passed** every step (unit tests, CleanSweep and Vocal Remover regression suites, APK verification, digest recording; publish step skipped). Build APK run 49085034802 on `0504d17` (same app code plus these notes) passed on its first attempt. Its candidate, recorded in `docs/candidate-build-digests.md`: `PulseEQ-v1.13.apk` 12,214,945 B, SHA-256 `e55016fff4a69104271a29909a52221930cda3164cac0a1b50650d2cd711bd39` (artifact `pulseeq-apk`, 30-day retention). Builds are not byte-reproducible (run 49082955626 gave `90d7046e…` for the same code) and every Build APK run rewrites that file, so promote the bytes of the run that was phone-tested, never a rebuild. The first failure's log could not be read from the agent sandbox (log and artifact hosts are not reachable), so its cause is unknown; treat it as unexplained, not as proven infrastructure noise, if it comes back.
- **Second round, same day (owner request with two private annotated screenshots of the first phone build — do not commit them):** remove the text buttons and use symbols for everything; use the room for the full song list, scrollable, tap to play; remove the long help text and the `What this player does not do` card. Done in `ui/PlayerScreen.kt`: one symbol row (previous, play / pause, next, stop), one row of mode symbols lit while on (random, repeat, continuous) with the folder and audio-file pickers, then the `Playlist` list. Keep these: the words stay as accessibility labels and each mode change is said in a short message; the list has a bounded height inside the page's own scrolling column (an unbounded nested list crashes Compose); row names come from `audio/PlaylistTitles.kt` and are rebuilt only when `PlayerEngine.queueVersion` changes; `preloadQueue()` shows the saved queue at start but must never start playback. Still version 1.13 / code 14, because 1.13 was never published.
- Phone evidence from the owner's screenshots (first-round build of run 49085034802): a 76-song folder loaded and played, and the slider showed the time. Nothing else from the checklist was reported.
- Second-round evidence: app-candidates run 49090839615 and Build APK run 49090839467 SUCCESS on `6f5ce78`; Build APK run 49096550641 SUCCESS on `47da21d` (same app code), publish step skipped. **Current candidate: artifact `pulseeq-apk` of run 49096550641, `PulseEQ-v1.13.apk` 12,214,945 bytes, SHA-256 `6834f1df5a21e2d0eb09c70c0bc7baf802131a507eb078573a1dc0b1f3ade2b4`, artifact expires 20 December 2026.**
- **Owner approval to publish, 13 December 2026:** after installing the run 49096550641 build (the artifact digests in the owner's screenshot match that run) the owner wrote "All looking good you can publish everywhere". This approves PulseEQ 1.13 only. Publish with the standard `[publish-pulseeq]` marker. `Build APK` builds the release APK in the publishing run and promotes a tested artifact only for Live Guard, so the public APK is a fresh build of the phone-tested source; an earlier line here that said to promote the tested bytes was wrong about what the PulseEQ publisher can do. The release note states this plainly. Not reported by the owner: seeking by drag, Tamil layout, reopen behaviour.
- **Published, 13 December 2026:** marker commit `9c27ca05`, Build APK run 49099036106, tag `pulseeq-v1.13` on that commit, release public at 2026-12-13T10:46:19Z. API-reported asset: `PulseEQ-v1.13.apk`, 12,214,945 bytes, SHA-256 `160d26996421e9a73c9f8e2a5062de19745504755b5bb17bd103707059986a9b`. Pointers advanced in the follow-up commit: catalogs (site v1–v8 and the Tamilan Store asset), website card, table and structured data, Pages APK mirror (1.12 replaced by 1.13), release dates, root and module README, changelog, digest ledger and `SisterApps.publishedVersion`. The website and the public catalog change only when that commit reaches `main` by pull request. The sandbox cannot download release assets, so the digest comes from the release API and the publishing workflow's own check, not from an independent download.
- **Owner decision, 13 December 2026 — separate builds:** on seeing six artifacts (Live Guard, PulseEQ, Radio, Vocal Remover, bundles, test reports) on a PulseEQ run the owner wrote "Why all 6 applications there in build make it all seperate". `Build APK` now builds, verifies and uploads only the apps one run is about; `tools/select_build_apps.py` decides and `tools/tests/test_build_apps_selection.py` pins the rules. End every single-app commit subject with its marker (`[pulseeq-…-only]`, `[liveguard-…-only]`, `[radio-…-only]`, `[vocalremover-…-only]`); without one, a change in `shared/` still builds all four. A one-app run uploads just that app's APK. Every check in `Verify built APKs` is unchanged and sits under a `want <app>` guard; do not delete a guard's contents to make a run pass. (Withdrawn on 14 December 2026 by the owner's one-app rule above: do not dispatch `Build APK` with app `all` in a one-app round.) CI evidence on the session branch: every-app run 49101419935 (push, six artifacts, as before); one-app manual runs 49102326630 PulseEQ (3 min 45 s, artifact `pulseeq-apk` only), 49102697166 Radio (`ramesh-radio-apk` only), 49103112026 Live Guard (`cleansweep-apk` and its `store-bundles`), 49103709070 Vocal Remover (`rp-vocal-remover-studio-apks` only); all green. Not exercised: a publication from a one-app run. The publish step changed in two places only (it requires the selected app's APK instead of all four, and re-reads the Live Guard APK path only for a Live Guard publication); the first real publication after this change is its first run.
- Unexplained CI event: `radio-candidate.yml` failed twice on `6f5ce78` in its Gradle step after 28 seconds, before any test, at the same log line; the same sources passed elsewhere and the workflow passed on `47da21d`. Cause not established (logs are unreadable from the agent sandbox). `radio-candidate.yml` now tees the Gradle log and prints the failing task as bounded `::error` annotations.
- Not verified: the second-round build has had no phone install; no audible check by the agent, and the system folder picker was never driven by a test. Seeking depends on the phone's extractor and decoders. The phone checklist and design notes are in [docs/pulseeq-1.13-candidate.md](docs/pulseeq-1.13-candidate.md).

## Live Guard2.92 — screenshot corrections and optional beep, 3 November2026

- Owner clarifies short Read text at top, no headline squeeze/truncation; replace SIM bars with colour-coded percentage; remove Tomorrow.io widget text and use spare space for available fresh disaster details. Shorten rain notification: town once/no state/PIN repetition; preserve forecast qualification and accepted cyclone speech/saved coordinates/siblings.
- Percent is Android's relative0–4 mapped0/25/50/75/100, never invented89% or dBm-derived precision. Unknown invalid readings stay unknown. Widget uses bounded verified saved-home-region report cache from existing news checks, source/time/non-local qualifier, fresh/home/OFF checks; no new disaster poller or consumed delivery ledger.
- Optional no-signal beep ASK_FIRST/defaultOFF with Enable/Not now, existing radio service/status only. Default data SIM, stable30s service then15s confirmed zero/out-of-service, once per episode and30s recovery. Never for unknown/no-SIM/airplane, calls, quiet/silent places/hours, silent/vibrate/DND, media/voice or muted media; never raises volume/voice master.10% ToneGenerator gain/120ms is relative, not physical loudness proof. Android/OEM lifetime/modem limitations remain.
- Held private2.92/code97; public2.89 immutable/no publication approval.Verified source6dbd126c8525ae699753c2e44ce54d8f6b7bef4a, CI41568790465/job125696603508 SUCCESS:858 executed required JVM/82suites,343Python,1427bilingual keys, build/lint/signer/full permission continuity, exact2.89 same-UID preserved-data update/native short Read/beep Not now and all5 Android35 tests (including actual widget report inflation/control bounds). Artifact13200768389; APK14745351B/SHAee274ccc85565f303148d219498d27ca26d8f8201563f454285ff9c2c7ffeeb2. Source/docs are not executed or audible/device proof. See docs/live-guard-2.92-candidate.md. No raw screenshots, sample uploads, new permissions or dependencies.

## Live Guard2.91 — compact home / rollover / opt-in silent updates, 3 November2026

- Owner accepts concise cyclone speech: preserve it unchanged. New compact home Read news text control, folded mobile Details/history, carrier/network/real dBm strip (ping labelled Latency), last-scan JunkMB/observed App-cacheMB, small relevant-permission count hidden when satisfied. Unknown/inaccessible/filtered-empty cache is not zero or a full-device inventory; no grants for disabled optional GPS/tower/Wi-Fi features.
- Fix daily split reads and zero-traffic/first-baseline notification refresh; never attribute historical whole-day mobile bytes to an inferred radio.
- Owner explicitly selected SILENT notifications for verified genuinely new advisories from existing disaster-with-news checks. New feature defaults OFF with stable Enable/Not now discovery and Rain & safety switch; no extra speech/poller/permission. Separate bounded durable notification high-water, not spoken ledger; master disaster OFF still blocks/cancels. TC new verified observation only; FL/EQ once per event. Source report tap targets and channel controls validated. See docs/live-guard-2.91-candidate.md for transaction-gap/OS/user-setting limits.
- Held private2.91/code96 only, public2.89 immutable; no new public release approval, site/catalog/sibling APK changes or raw screenshots. Verified sourcec3925de271b0e93581eefea93cac0ea1e93c6b83, CI41561059637/job125671501023 SUCCESS:823 executed required JVM/77suites,339Python,1427bilingual keys, build/lint/signer/full permissions, exact2.89 same-UID saved-data upgrade/native compact/disclosure/ask-first checks and all4 Android35 tests. Artifact13196999874; APK14734343B/SHA90438971b49967a3890132245cb0ab7bee0097fca4e8b411071fbe9eaa317b6c. No physical/audio/provider/Google proof. Prior2.90 receipt is not2.91 proof. Current branch fixed arena/e319d5ab-rp-android-apps; preserve/merge remote work, never reset.

## Live Guard2.90 — concise disaster speech, owner correction 2 November2026

- Owner reports overly long speech repeating locality/postal code three times and listing unavailable data. Speak locality once per news disaster add-on, no PIN/district/state address tail, and only available verified details. Keep one dated observation/source and concise regional-not-local-warning qualification. Missing fields remain unknown in data; never fabricate zeros or all-clear. Saved display labels/coordinates, ledger/advisory cadence, OFF/language/GPS/safety, three-segment D/U and shared notification unchanged.
- Implemented held2.90/code95; public2.89 immutable. This request authorizes the concise-speech correction and private checks, not blanket future publication. Verified Sourcedb527cd9bfdae0dfb1032e168d2c722a5c9308af; CI41473840436/job125374102364 SUCCESS2026-11-02T15:55:06Z:795 required executed JVM/74suites,333Python/1427 bilingual keys, release build/lint/signer/full permission continuity, exact public2.89 same-key preserved-data/same-UID update/native UI and all4 existing Android35 tests. Artifact13156768237, APK14720183B/SHA256f82bc09f5527a5718ae8c2c3188724bf410b0f8ff84acd8c36cb14db68be612c. Archive SHA256244c73b08690b39e07c99ef47b6b3b756864c1c2f119f8b3cfd14303f74d95d4. No repeated accepted phone tests or raw screenshot publication. Current Arena branch is arena/e319d5ab-rp-android-apps (older branch notes below are historical).

## Live Guard2.89 — owner correction and publication approval, 2 November2026

- Owner tested candidate, rejected the dim single D/U LEDs as unusable and explicitly requested restoring the previous three-segment D and U indicators. Restore original34dp meter width, original visible tracks/colours/activity animation; preserve compact shared notification and official cyclone integration. This supersedes earlier single-LED approval only. Others reported working fine, not universal feature/accuracy proof.
- Owner explicitly said “Others are working fine you can build publish”: publication HOLD lifted for the corrected Live Guard-only candidate AFTER fresh automated verification. Promote exact newly tested bytes, not prior single-LED artifact13144399017. Same-key update; no reinstall/data clear; no unrelated apps. Do not repeat accepted phone tests. Screenshots remain private; do not copy raw attachments into Git or release notes.
- Corrected source38b4695 passed CI41456236839/job125313509970:790JVM74suites/327Python/build-lint-sign-permissions/exact2.88 preserved-data same-UID update/native UI/all4 Android35 tests, including all six restored segments active/idle on actual Canvas. Exact artifact13148701222 promoted without rebuild by41458813358/job125322280250 after333 promotion tests: release431535692/APK701965379/14719995B/SHA1eb064d81102c7cc32fb1cb9ea386b6cb3aa235900b1c119b1783b68f342c698; prior public assets unchanged. PR83 merged main08f8cd21fa04e676b152eb278f8ddeb36c7ac6ae. Main Pages41461910400/deployjob125333808884/deployment7494684338 SUCCESS2026-11-02T14:30:10Z: actual deployed metadata and exact2.89 APK/ZIP hashes verified. Follow-up metadata-only CI41459148110 also passed; its different APK067f0aaf… is NOT the public artifact and must not replace public1eb064d8…. Original Store bundled snapshot and accepted sibling APKs unchanged. Earlier790/3-test receipt does not verify this source. IMD live-layout/physical brightness/audio/provider accuracy limits remain.

## Standing security-by-design requirement — owner direction, 1 November 2026

- The owner requests remembering prompt-injection/data-leakage risks, researching security guidance, and applying the agent's security knowledge as broadly as appropriate in future app work. Follow [the researched security baseline](docs/security-by-design.md); refresh authoritative guidance when changing a relevant feature. Use proportionate, evidence-backed controls, not unnecessary features/dependencies.
- Treat external pages, RSS, documents/OCR, repository content, tool results and model output as untrusted data. Separate trusted instructions from evidence, but never rely on prompts, delimiters, regex filters or an LLM shield as the authorization boundary.
- Minimize data sent to models and tools. Do not place secrets/private database dumps in model context. Enforce least privilege and per-user/resource authorization outside the model on every actual tool/backend operation; default to no database/shell/export capabilities. Require real user approval for high-impact actions and validate exact parameters before execution.
- Validate structured output, URLs, rendering and resource/time bounds. Preserve Tamil/English text and measure benign false positives. Add relevant adversarial tests for malicious retrieved content, cross-user access, secret leakage, encoded/multilingual attacks, malformed output, consent withdrawal and safe failure; test actual boundaries, not just the presence of protective prompt strings.
- Apply relevant OWASP MASVS/MASTG Android storage, crypto, auth, network, platform, code and privacy practices alongside AI-specific guidance. Research shield/provider/dependency privacy, license and performance before adoption; do not silently add remote data processing or new permissions.
- For security-sensitive changes, record threat/data-flow assumptions, verified controls, tests and residual gaps. This is a standing development policy, **not a claim that these controls are already implemented suite-wide**, an independent audit, a prompt-injection-proof guarantee or Play Protect clearance.
- This instruction does not supersede scoped publication approvals, immutable APK/signer/data-preservation rules, consent, or the prohibition on unauthorized third-party sample uploads. Do not rebuild/release unrelated apps or add AI/agent/MCP access to private data simply to apply the checklist.

## Live Guard2.89 — additional owner approval, 2 November2026

- Owner agreed to all three recommendations: free official cyclone bulletin retrieval, one compact shared routine notification, and one rate-driven LED per D/U direction. Publication HOLD remains; no release/main/site/catalog change. Earlier750-test receipt only covers prior source6ea5873, not these additions.
- Shared notification coordinator owns ID4201 leases for monitor/radio/news service and WorkManager; separate services retain required foreground calls/types. Explicit detach/release, fallback adoption, stale-owner rejection and generation-guarded WM teardown reconciliation. Stop monitor does not stop radio/news. Urgent/HD alerts remain separate. Compact EN/TA values keep unknown/partial/user-set/not-carrier qualifications.
- One steady cyan D / green U LED: measured independent rates, idle/unknown dim, low/mid/high increasing opacity and high white core, bounded decay. No fake chasing animation or quality-colour interpretation. Charging watt-only/overlay placement/scale and existing switches preserved.
- Official IMD national bulletin discovery plus native PDF text extraction ONLY Android35+ in an unexported isolated no-permission process with a read-only FD, byte/page/text/time limits; no old unmaintained PDF library. Older Android and IMD format/network failures use separately attributed public JTWC text; no key required for these public documents. IMD JSON endpoint checked returned API key missing, not treated as keyless. No private coordinates/keys sent to new hosts. Existing GDACS event catalog ties stable storm identity; no all-provider outage guarantee. Structured observed wind/gust/motion separated from forecasts, issued and observed times distinct; no forecasts used as actual wind. Deterministic Tamil landfall grammar, otherwise explicit unavailable translation. No AI extraction, standalone poller or new permission. Concurrent retrieval stays within existing16s preparation deadline. No replay unlocked by source/distance/wording change.
- New required gate790JVM74suites plus3 Android35 native instrumentation tests (isolated synthetic PDF parsing, invalid-PDF rejection, actual monitor+radio shared foreground/independent stop). Latest full private verification PASS: sourcef9fc4301def1e19fa6e78636a3e57ad5477f6fe5, CI41449403198/job125291117729 completed2026-11-02T13:16:30Z;790 executed JVM/74suites,327Python/1427 bilingual keys, build/lint/sign/permission continuity/exact2.88 same-UID preserved-data update/native UI and all3 required Android35 instrumentation tests passed. Artifact13144399017/APK14720167B/SHAf315d368239daec81a6d85dcbe717c7bd51c7fa5f36c77a0a353912c28fe0e01. Notification permission granted only in synthetic instrumentation, no production auto-grant. Receipt docs/live-guard-2.89-candidate-verification.json supersedes prior750-test receipt. Native PDF layout synthetic, not live bulletin proof. Cancelled fallback cannot retain a lease; legacy expedited charger WorkManager teardown also reconciles remaining owners. Public caches bounded6/2.5MB and2text entries. Publication HOLD remains. No actual provider accuracy, speech, physical-phone or PlayProtect proof. APK/link review still deferred. Raw owner screenshots remain private.

## Live Guard2.89 — owner weather/advisory correction, 2 November2026

- Owner approved implementing the proposed extensions (publication still held): clearer event type/name, source-issued/observation times, verified sustained wind versus movement/direction and labelled landfall forecasts where reliable; exact named reference locality rather than merely “home”; obtain/confirm shared saved-place details for rain/disaster without silently changing existing coordinates. Implement evidence-based security priorities1–3 only; keep later APK/link review deferred. Do not treat example110/50km/h as real cyclone measurements. Prior candidate CI41432422701 SUCCESS does NOT verify these later extensions. Extended gate750JVM/71suites verified in signed CI41439482711 at6ea5873; receipt docs/live-guard-2.89-candidate-verification.json. Movement/landfall remain unavailable until verified integration; never use Windy trial data or fabricate speeds.

- No-key free weather is normal, not a red error. Label forecast estimates honestly; no local rain-measurement/all-clear claim. Keep strict fresh authorized minute-data precision gate; personal key alone does not prove access.
- Owner requested GDACS cadence research and selected **once per new cyclone advisory** (ask_user `once`). Latest verified actual/current JTWC advisory in next successful nonempty news bulletin; no unchanged/older repeats, newer pending details supersede old. No fixed3–4/day guarantee or standalone alarm/new poller. Flood/EQ three-read counters unchanged. All existing voice/HD/quiet/location/OFF gates preserved.
- Owner explicitly replied “Wait we will add more futures” when offered2.89 publication: HOLD publication/merge/site/catalog changes while additional features are discussed. Already-started private verification may finish, but it is not release authorization.
- Candidate2.89/code94, current branch arena/d8c51dc7-rp-android-apps. No new publication approval; public2.88/site/live catalog/siblings unchanged. Separate bounded per-storm advisory high-water ledger; legacy counters preserved. Legacy did not store advisory identity, so latest report may be heard once on upgrade; document audio-to-disk process-death residual. Extended gate750JVM71suites + exact2.88 same-key/native update gates. Run41437840338/source4aecbb2 passed JVM/lint/build/sign/permissions/update; native Not now selector failed (matched explanatory prose). Exact-label selector/synchronization fix verified in final41439482711/job125257937412 SUCCESS:750JVM71suites/325Python/1427 bilingual keys/build-lint-sign-permissions/exact2.88 preserved-data same-UID update/native settings and signer panel. Source6ea5873e5acd3e52459a8d48fb4c1ff89b070b22/artifact13139332042/APK14693679B/SHAe5e44123241c2b947f281cc75009747b2eb6475b5086ca99ce847a8a4e68fb51. CI/API hash evidence only, no independent Arena download. No physical/audio/accuracy/PlayProtect proof. Public2.88 remains unchanged. See docs/live-guard-2.89-candidate.md. No private screenshots in Git or repeated accepted phone tests.

## Live Guard2.88 — owner correction, 2 November2026

- Owner says hidden default-off new features are undiscoverable. Clarified: disaster-news ON by default with one-time notice for never-configured users, preserve explicit OFF; all13 news topics by default, preserve custom subsets/language. This supersedes2.87 default-off only. Future optional features must offer Enable / Not now, not silently enable every new setting. Keep battery Advanced optional and all voice/location safety/consent gates.
- Build2.88/code93. Owner explicitly chose publish2.88 for everyone after automated checks (third clarification). Promote only exact verified Live Guard bytes; update website/live catalog afterward. Exact public2.88 now published by41416558931; prior2.87 and siblings unchanged; metadata only follows receipt. No unrelated release. Implement stable per-feature foreground discovery acknowledgement, actual on/off state and immediate off action, no new notification/permission/background popup. Do not publish the three private screenshots. See docs/live-guard-2.88-candidate.md; 689 JVM/69suites, build/lint/sign/permissions/normal2.87 update/native notice passed41414340270; receipt docs/live-guard-2.88-publication-receipt.json. Not physical/audible proof.

## Live Guard 2.87 — authorized news-integrated disaster follow-up, 2 November 2026

- Owner accepts2.86 “all okay” and explicitly authorizes next Live Guard-only build/publication. This supersedes earlier screen-only/no-publication restriction only for this scoped opted-in news addition, not siblings/standalone disaster speech.
- Clarified: next THREE successful news bulletins per stable nearby event (not together/per day); fresh optional phone GPS else explicitly saved home; wind plus movement only with verified units/time, unavailable honestly. Keep dated report positions, not live/local impact predictions. No repeat of accepted phone checks; automated gates required.
- 2.87/code92 implements separate default-off **Disaster updates with news** opt-in. Owner enables once under Voice → News. Counts survive updates/day/language/home changes, failures/Stop do not consume, concurrent reads reserve IDs, capacity/corruption fail closed. All accepted2.86 functions and unrelated apps preserved. See docs/live-guard-2.87-candidate.md for source schema/threat model/residuals. New CI41407403574/job125152452757 passed669JVM68suites/build-lint-sign-permissions/normal2.82 preserved-data update/native controls. Exact source52b525888631b12ba281e0df328d466013de8f7c/artifact13124038781/APK14670451B/SHA31df0d1314f3e6a5d6d559dfac2dd96ff87a1c0cb60e03176000f4d8c907e715 promoted without rebuild by41409032348 to public2.87/release431191311/asset700956127. Publisher re-downloaded/hashed public bytes and preserved prior public assets. See publication receipt/ledger; no physical2.87/audible/provider-accuracy/Play Protect claim. Website/live Store catalog metadata updated only; siblings not published.

## Live Guard 2.86 narrow follow-up — 2 November 2026

- Owner reports2.85 HD warning gone, no Android unresponsive/force-close window, other features fine. Limited phone acceptance; not universal playback/ANR/accuracy/Play Protect proof. Screenshots show actual three-provider pages and compact/Expand on that phone. Do not repeat accepted physical tests without a regression; no raw screenshots/private home coordinates in Git.
- Remaining news issue: editorial '-' read as minus, especially Tamil numeric suffixes. Speech-only formatting now applied after evidence selection in single Read aloud, bulletin and checkpoint plans; original display/source/keys untouched. Preserve real negative values/subtraction/numeric ranges/dates rather than guessing.
- Provider website location is separate from saved home/API coordinates. Explicitly limited verified public-town URL directory matches BOTH town aliases and geographic area; otherwise country page clearly labelled unlinked. App-place label separate, no home migration, GPS/key injection or same-name geocoding guess. Owner privately clarified district; do not publish private evidence or assume renamed coordinates are correct.
- Cyclone auto-follow optional: no supported GDACS geographic control established; keep actual dated provider map/manual controls rather than invented live following. Owner explicitly accepts manual if unsupported.
- Private2.86/code91 exact sourcefa1ced649dc40337e728c5c88281a1008e92827e passed CI41400810329/job125132020031 in10m2s:309Python/626executed required JVM tests66suites/release build-lint/sign-permissions/preserved-data2.82 update/native UI PASS. Artifact13122440009;APK14654463B/SHA1b79d3fb611549208474882b9d195e26f5e86222f05e00e6cbd3c6873dc25661. CI hash only, no independent download. Actual2.86 pronunciation/phone website-town check remains pending; no repeat of accepted2.85 phone tests required unless regression. Receipt docs/live-guard-2.86-candidate-verification.json. See docs/live-guard-2.86-candidate.md. Normal same-key updates only, public2.82 and accepted siblings unchanged; no publication authority.

## Live Guard 2.85 follow-up — 2 November 2026

- Owner confirmed Android ANR Wait/Close dialog on Read news, plus HD warning after network changes. Source investigation found main-thread selection/checkpoint/cancellation risks and historical automatic-error warning surviving newer success. No phone ANR trace: do not claim a proven unique root cause or physical fix.
- Private 2.85/code90 implements main-safe manual news/selection/start checkpoints, nonblocking history snapshots and off-main player cancellation; bounded validated-route handoff grace and stale-transport relevance; latest-runtime HD warning while retaining historical automatic diagnostics. HD-only remains; no shared engine/other app changes.
- Owner explicitly selected **GDACS, IMD, Tomorrow.io**, not SACHET as third tab. Compact actual-provider viewer with Expand/Compact and per-provider page zoom. Provider map state retained through tabs/Expand only in live window; no unsupported persistent geographic zoom/deep-link promise. SACHET remains separate official browser link. No injected map/GPS/key/bridge; attribution intact.
- 309 Python checks and610 executed required JVM tests/65 suites PASS in CI41395967905/job125117239541 (13m40s), exact APK source d4b49084aec222e7e83dd50dc6f98ee23600c2e3. Release compile/lint/sign/permissions/same-key2.82 preserved-data upgrade/native compact tabs/Expand/page-zoom menu PASS. Artifact13120046127, APK14653079B/SHA84a36c0cc8973122cca069341a3b0bcb81eff6a2b5d932d8ec95657f85cb2f1f. See docs/live-guard-2.85-candidate-verification.json. CI hash, not independent Arena download; no audible/phone ANR/network/accuracy/Play Protect proof. Normal same-key update only, never uninstall/reset. Public2.82/other accepted apps/site unchanged; no publication authority.

## Latest Live Guard owner feedback — 2 November 2026 (supersedes complex 2.83 UI below)

- Owner rejected the crowded 2.83 controls. Normal 100% speech by default; Advanced battery checks OFF and reveal thresholds only when enabled. Preserve call/silent-place/master/quiet-hour protections and no unsupported-zero guessing.
- Place-first setup: confirm and save fixed default town/PIN; preserve existing places. Optional moving GPS is a separate second place, refreshed at checks, never overwrites home. Label every result with place/source/check time and distinguish provider estimates from observations.
- Owner chose STRICT: pause precise 15/30/60-minute rain alerts unless fresh contiguous Tomorrow.io minute data is actually available. Label backup data as general outlook only. Saved key does not prove entitlement. Credentials remain encrypted and only in HTTPS headers; documented POST Timelines; safe denied/quota/hourly diagnostics.
- Owner chose SCREEN ONLY disaster reports. Replace local cyclone sketch/precipitation tiles in the main screen with recent regional GDACS report summaries and actual provider website/map in an isolated app window. IMD/SACHET links remain the official warning path; no unverified CAP ingestion, invented personal map marker, local all-clear or automatic disaster speech.
- Private2.84/code89 exact tested source80757effea6d971c860249f0bff9d041761acb40, CI41390875538/job125101989915 SUCCESS. Artifact13117224512: APK14640383B/SHA c39acc068f0960ad0a19bc18bf049000d3c8321808df1ee7fa23ff5b23842998.302 Python and591 required JVM tests/63 suites, release compile/lint, signer/full permissions, normal same-key public2.82 update and native setup/Advanced/window/history checks PASS. See docs/live-guard-2.84-candidate-verification.json. Blob download unavailable in Arena; hash is CI evidence, not independent local download proof.
- Not publication approval or phone/live-API/map-accuracy proof. Public2.82/other accepted apps and website remain unchanged. Do not reset/uninstall owner data.2.83 receipt and following scope notes are historical; do not resurrect the rejected UI.

## Active Live Guard private candidate —2 November2026

- Owner approved battery estimate controls, unplug-current-percentage/optional early reminder/explicit quiet-hour allowance; news multi-topics and Tamil-only/translation modes; three named independent editable rain watches with history and15/30/60-minute desired lead; small Tamil Nadu Tomorrow.io map and nearby cyclone watch. Accuracy and honest unavailable states take priority over appearance. Owner's new charging result is pending.
- Prepared source2.83/code88 is a **test candidate only**, not authority to replace public Live Guard2.82, Voice Notes1.3.4, Launcher1.7, Radio1.31 or Store0.9. Do not publish unrelated APKs. Public website/catalog metadata stays pinned. See `docs/live-guard-2.83-candidate.md` for evidence and residual gates; source checks are not compilation, phone or weather-accuracy proof.
- No keyless Tomorrow production promise or fake observational radar. Credentials stay in existing encrypted storage and HTTPS headers. Missing sensor/precipitation values are not zero. Forecast tracks/positions must be dated and separate from observations; GDACS is supplementary, IMD/RSMC the regional warning authority. No invented landfall, filler news, jobs or jokes.

## Active project scope

- Maintain the thirteen published non-Store products: `cleaner` (Live Guard), `radio`, `equalizer` (PulseEQ), `vocalremover`, `oorarivippu`, `smsguard`, `voicenotes`, `expensetracker`, `vasanthi`, `podcast`, `launcher`, `dailyvault`, and the separately released `secretmessage/wifi-test` product. Keep Tamilan Store separate. The four legacy batch modules remain cleaner/radio/equalizer/vocalremover; standalone products keep their own release workflows. Only publish owner-authorized changed apps; do not combine all twelve into one release batch.
- The isolated `secretmessage/product` preview remains a non-shipping local-only development target, distinct from the published `secretmessage/wifi-test` app. The following dated preview/test notes are historical constraints, not a claim that the released app is still unpublished. Integrate only approved WhisperPad product modules after verifying their real boundaries; preserve MLS, signing and release requirements. Do not claim secure messaging or equate preview expiry with recipient-view expiry.
- WhisperPad is the owner's product/UI specification for Secret Message, not a separate app. The owner's Drive document *New WhisperPad P2P Android Agent Blueprint (MLS-Compatible Edition)* is the current version.
  - 0.2.0-preview integrated its input deck, synthesized tones, RAM-only timers, optional BiometricPrompt app lock and permission-removal rules behind `SecretMessageMlsTransport`.
  - On 16 October 2026 the owner tested 0.2.0-preview on two phones (each on its own) and reported that it works as expected, then asked for a drawing pad about half the screen tall. 0.2.1-preview adds it; keep that size and make sure the pad controls stay on-screen. The owner then tested 0.2.1-preview and reported liking the larger pad.
  - The test-only LAN APK (0.3.0-lan-test, run 38850979289) shows a 20-digit safety code from the MLS group's RFC 9420 epoch authenticator; both people must confirm it before any test message flows. It verifies the session only: identities are temporary and MLS validation still uses `BasicIdentityProvider`. Do not shorten the code without a reviewed commitment step, and keep persistent identity keys, Keystore protection, pinning and key-change warnings as open gates. On 16 October 2026 the owner ran it twice between the OPPO and the Xiaomi; both phones showed identical codes each time, and both phones' copied reports from a third run show the same confirmed code (48823 54812 01786 89819) and LAN PASS. The “Codes differ” stop path has not been tried on phones.
  - Test APK 0.4.0-lan-test (run 38884976838) keeps one Keystore-wrapped software identity per install (random device ID in the credential label), remembers phones after a PASS, and shows new/remembered/changed-key status, with a red warning for a changed key. Never accept a changed key silently, and store a new key only after another confirmed comparison; the code is still compared every time in this test. Hardware-backed identity keys, a reviewed storage and recovery design, and product integration remain open. On 16 October 2026 the owner's copied reports from both phones showed: first run new/new, code 77142 61696 27037 77629, PASS; after the OPPO's key reset (device ID kept), the Xiaomi flagged the OPPO's key as changed, code 29646 94449 88457 19632, PASS, with the new key replacing the old one. The OPPO listed the Xiaomi as new in that run (its list was empty; a key reset does not clear it; whether “Forget remembered phones” was used was asked but not confirmed). A third run showed the remembered (KNOWN) status on both phones; its stop-path attempt failed because the connection had already closed during the comparison (the Android 16 Xiaomi reported a connection abort), so the stop path is still unconfirmed on phones.
  - Test APK 0.5.0-lan-test (run 38984840619) adds typed test messages after a PASS: MLS application messages with encrypted delivery acknowledgments and an end marker, a 10-minute limit and at most 1,000 UTF-8 bytes (300 characters on screen). Never store or log typed text and never put it in the copied report (counts only); keep the TEST ONLY wording and the warning not to type anything private. The app keeps the screen on during a LAN test because Android 15+ cuts an app's connections a few seconds after it leaves the screen. When the LAN protocol changes, bump the native `PROTOCOL_TAG` (`secretmessage-lan-test/N`) and the Java `INVITE_VERSION` together. On 17 October 2026 it passed on a Samsung SM-M346B and the Xiaomi (both Android 16; the Xiaomi's reinstall gave it the new device ID bd5a 886f 1680 2fb5): code 43474 11998 54203 56034, new/new, and one typed message from the Xiaomi delivered to the Samsung and acknowledged. Two more runs that day, without reinstalling: KNOWN on both phones, PASS, and **End typed test** on the Samsung reported on both phones with matching counts after 11 s; a message from the Samsung to the Xiaomi is still not shown. In the third run the Xiaomi's person tapped Codes differ while the Samsung's had not answered, and the stop never reached the Samsung, because 0.5.0 read the other phone's answer only after its own person had answered. Leaving the app to share or paste the invite before **Join** is fine (the host must be back on screen when the other phone joins).
  - Test APK 0.5.1-lan-test (run 39003431137, protocol `secretmessage-lan-test/6`) keeps reading the connection while the person compares the code, so Codes differ on either phone stops both phones at once and withdraws the other phone's question; a phone that does not confirm sends its answer, lingers at most two seconds and shows STOPPED, and an unanswered comparison sends an encrypted no-answer marker. Never show the other phone's confirmation before this phone's person answers (it could nudge them). Its in-app notice says that leaving the app before **Join** is fine. Each CI build still has its own debug signing key, so testers uninstall the old test APK first, which resets the identity and remembered phones. On 17 October 2026 a fixed test signing key was offered (a committed test keystore or a repository secret); it awaits the owner's decision, so do not add one without approval. On 17 October 2026 the owner ran 0.5.1 on the Xiaomi and a motorola moto g57 power (Android 17/API 37). First run: new/new, code 07186 64085 49114 69344, PASS, and one typed message delivered in each direction; 38 s into the typed test the Motorola reported a connection reset, most likely because the Xiaomi left the app to paste its report, so End was not reached. Second run (both phones' app data had been cleared, most likely by reinstalling): the Xiaomi tapped Codes differ, and the Motorola, whose person had not answered, showed the other phone's STOPPED status, so the stop path works on phones. The no-answer path is covered only by host tests. Any product chat must expect people to switch apps (a content-free foreground service, or a clear end of the chat).
  - GitHub's `ubuntu-latest` runners move to Ubuntu 26 from 19 October 2026 (runner notice in run 38984840619); if a Secret Message lane breaks after that, check the runner image first.
  - In the preview, that transport's only implementation (`UnavailableMlsTransport`) sends nothing.
  - Keep the blueprint's excluded parts out: custom crypto, shared-secret pairing, WebRTC with its own encryption, signaling server, auto-release/generated signing keys, and hardware transcript signing.
  - Keep notification posting deferred until an authenticated transport exists.
  - Do not connect MLS or add network permissions to the preview (`secretmessage/product`) until the security-design gates pass. The one owner-approved exception is the Secret Message app built from `secretmessage/wifi-test` (below).
  - Secret Message Wi-Fi TEST (`secretmessage/wifi-test`, `com.rpideas.secretmessage.wifitest`, 0.3.0-wifi-test) was approved by the owner on 17 October 2026: the unchanged product screens plus a same-Wi-Fi connection through the mls-rs LAN session (`WIFI_CHAT` profile, protocol `secretmessage-wifi-chat/1`, invites `secretmessage://chat?…&v=1`). Keep it debug-only, labelled not security-reviewed, unpublished and out of the release and bundle tasks. When its protocol changes, bump the native `WIFI_CHAT` tag and `InviteLink.VERSION` together. The owner chose to keep a chat connected while a person switches apps: a `connectedDevice` foreground service whose notification shows only "Secret Message" and the chat state, never names or messages. Its build script enforces the exact permission set and a JNI export for every `NativeBridge` function. Payloads are a versioned binary format, Base64 inside MLS application messages, bounded when decoded and checked by the product's `PayloadValidator`; never log or store message content. Run 39030739655 passed (APK SHA-256 0c6c8f6860b9d97537cbd18338dc8f98499020ec57ee0f1147351156ee084359). On 17 October 2026 the owner's first two-phone run passed (Xiaomi, Android 16, host; motorola moto g57 power, Android 17, guest; code 60287 06713 31275 51096): three messages each way, including drawn letters and a picture, all delivered, viewed and removed from both phones by their timers, and End reached both phones. The owner then confirmed that the drawings looked right and that the chat stayed open while a phone switched apps.
  - Secret Message TEST 0.4.0-internet-test (same package, label "Secret Message TEST"; run 39045202127) adds the Internet path, relay-first by owner approval: a TLS WebSocket (OkHttp) to the test relay `secretmessage/relay` (Cloudflare Worker + Durable Object on the owner's free account, `wss://secretmessage-relay.universalrp2003.workers.dev`). The native session runs unchanged over a local socket pair (`open_relay_pipe`, no unsafe code), and invites are `v=2` (`relay=<room>` or `host`/`port`). The relay must only forward: never store, log or inspect payloads. It deploys only through `secret-message-relay.yml` with the `CLOUDFLARE_API_TOKEN` secret (an account token; wrangler finds the account, and the `CLOUDFLARE_ACCOUNT_ID` secret is not used). Never ask for Cloudflare tokens in chat. On 17 October 2026 the owner's first Internet run passed on a Jio LS1542QWN (Android 12, armeabi-v7a) and the Xiaomi (Android 16): two chats with each phone hosting once, codes 95508 24454 99188 19691 (NEW/NEW) and 22980 56377 50429 76070 (KNOWN/KNOWN), text and pictures both ways, all delivered and viewed, End reached the other phone, nothing refused. The networks used and app switching were not reported. The owner then confirmed both phones on mobile data and Wi-Fi with mobile data, and that switching apps kept the chat open. The report wording for relay chats was fixed in 1.0.0.
  - Secret Message 1.0.0 (`com.rpideas.secretmessage`) was published on 17 October 2026 at the owner's explicit request (ask_user: "Publish it now" with "A new private key", then "Publish as soon as all automatic checks pass") without an independent security review. The app (start screen and About) and its release notes say so plainly: never call it secure, audited or independently reviewed. It is built from `secretmessage/wifi-test` (the Kotlin package `com.rpideas.secretmessage.wifitest` stays because of the JNI export names; debug builds are `com.rpideas.secretmessage.debug`, "Secret Message (debug)"). Releases come only from `.github/workflows/secret-message-wifi-test.yml`, on a push to `arena/d4fb2344-internetradio` whose commit message contains the Secret Message publish marker (`publish-secretmessage` in square brackets). Never write that marker in any other commit message: commit a8253a2 described it literally, and that run failed closed without publishing. For each release, raise `versionCode` by one and `versionName` (the last part for fixes, the middle part for new features), update `EXPECTED_CODE`/`EXPECTED_VERSION` in that workflow, and add `secretmessage/releases/secret-message-v<version>.md`. Tags are `secret-message-v<version>` and assets `Secret-Message-v<version>.apk`; never overwrite a tag. The release key (`secretmessage/signing/secretmessage-release.p12`, password in the owner's `SECRETMESSAGE_SIGNING_PASSWORD` secret, certificate SHA-256 `58e370e417cf6f33234689acd5bf379474f5a8c55f79181d9e892a321bc04f08`) was created once in CI and must never be replaced. 1.0.0 was published by [run 39052903146](https://github.com/universalrp2003/InternetRadio/actions/runs/39052903146): `Secret-Message-v1.0.0.apk`, 29,345,617 bytes, SHA-256 `17ecabe0af808a48c790f631c6a069d39d107ff948fe99ed5e2ee32f164038f7`. Changes from 0.4.0 (bigger keyboard, short texts, launcher icon, release package) were not phone-tested before release; the owner then confirmed 1.0.0 works on two phones. 1.1.0 / code 2 was published on 18 October 2026 by [run 39101002517](https://github.com/universalrp2003/InternetRadio/actions/runs/39101002517) (commit `e928819`) after the owner tested its test builds on two phones: remembered phones call each other through doorbell inboxes on the relay (encrypted rings; no Google services), KNOWN keys confirm the safety code automatically, local names and online status, Tamil-first interface (keyboard stays English), a Tamil and English guide, About with credits, RP Ideas links and a verified updater forked into the app and pinned to this app's certificate (the shared updater is unchanged), and compact drawing-pad controls with Picture as the default. `Secret-Message-v1.1.0.apk`: 29,443,977 bytes, SHA-256 `cc9a69d0022e49c1f653291e033bca8de0e1c4e0477731df1741cc3ddfbc5e10`, byte-identical to the phone-tested build of run 39098419129. The relay's inboxes (`/v1/inbox/<id>`) must, like its rooms, only forward: never store, log or inspect rings.
- Retired standalone app modules have been removed from the active build, CI and store metadata at the owner's request. Preserve their already-published GitHub Releases, tags and APK assets as historical records; do not rebuild or publish them.
- The owner chose **RP Ideas** as the umbrella brand and `RP-Android-Apps` as the active source/release repository. The owner archived `InternetRadio` on 12 December 2026 after confirming it is no longer needed as a backup. Never publish to or attempt to unarchive it without a new explicit owner decision. Its historical releases remain read-only. Some already-installed app versions may still query its exact URL as a secondary updater source; do not claim that legacy client fallback has been removed unless separately changed and verified. See `docs/source-migration.md` and `docs/repository-migration.md` for the archive record. Oor Arivippu's historical releases on both repositories remain documented; all new releases belong only in `RP-Android-Apps`.
- The owner reported that the four existing apps worked on their phone on 13 October 2026. On 15 October, the owner reported successful Oor Arivippu testing on two devices, authorized publication, and later confirmed the stable app is working. Owner-provided screenshots show the 1.0.0 (code 2) package, Play Protect's “This app looks safe” screen, and the running app's version/update status. This is owner-reported device feedback, not independent certification or hash-linked validation: the screenshots do not show the APK SHA-256. Do not claim the exact stable APK bytes were device-tested unless that hash is matched. The owner then device-tested the debug APK from Actions run 38776902130 (Plus Code filtering and the Tamil/English Android TTS voice picker; it reported 1.0.0) and authorized a new release; 1.0.1 / code 3 was published from the same app source by run 38826899278. After publication, the owner also installed the debug APK from Oor test run 38826564762 (exact 1.0.1 source; package 1.0.1 (3); Play Protect “This app looks safe”; updater showed no newer release) and reported it works. Debug builds cannot share the stable bytes; the exact published 1.0.1 APK was not device-tested or hash-matched. On 16 October, the owner asked for 1.0.2 / code 4 (place and district announcements without the repeated “Entering” / “தற்போது … வந்துள்ளீர்கள்” filler) to be published without a device test; run 38840264469 published it after Oor test run 38840000191 passed. No build of the 1.0.2 source has been device-tested.

## Shared app and release requirements

- 19 October 2026 (owner request): every app carries a built-in Tamil + English guide, shown as
  short topic titles that open when tapped ("click and expand"). The text for the five apps that
  compile `shared/` lives in one file, `shared/src/main/java/com/universalrp/updates/AppGuides.kt`,
  rendered by `GuideScreen.kt` in the same package; never hard-code a second copy in an app. Any
  step that changes on a phone (a settings path, a notification name) is corrected there, in
  **both** languages. Secret Message is a separate Gradle build that cannot see `shared/`, so it
  keeps its own longer 1.1.0 text in `secretmessage/wifi-test/.../GuideScreen.kt` and must use
  the same tap-to-open shape. The guide must never claim something the app does not do.
- The five active app UIs are Tamil-first with an in-app English option. When adding visible text, add both translations, preserve dynamic placeholders, and run the localization checks.
- Do not label any contributor “Author.” About pages credit shared contributors accurately, include Ramesh prathap .R (`universalrp2003@gmail.com`) and Arena.ai Agent Mode as software assistance (no invented contact), link to current release pages and use the official website/browser update handoff described above.
- **Current update-flow direction (owner decision, 29 October 2026):** All thirteen non-Store apps perform a read-only public release-metadata check at most once per rolling 24 hours when opened/resumed. Show an in-app notice only when a newer stable version is available. Its Update action opens that app's section on the official website; the user downloads in the external browser and continues through Android's normal user-confirmed install flow. Non-Store apps must never download or install APK updates themselves, request package-install permission, or route into Tamilan Store. Tamilan Store's own installer/update behavior is unchanged and out of scope. Checks depend on app use, connectivity and release metadata and are not guaranteed to succeed. PulseEQ, DailyVault and Expense Tracker have INTERNET only for their read-only metadata check; do not send audio, vault data, SMS or ledger content. Disclose normal request metadata such as IP address. For any future Play-distributed app, verify Play policy and update/signature compatibility before linking to external APK downloads.
- Oor Arivippu uses package `com.oorarivippu.voiceannouncer`; its current public release is 1.1.9 / code 14 (`Oor-Arivippu-v1.1.9.apk`). The prepared 1.1.10 / code 15 release must use the owner-backed fresh-install signer, its standalone release workflow, and a new tag. Android will not update old-key installs; warn of uninstall/reinstall and possible local-data loss. Do not overstate exact-byte device testing or Play Protect clearance.
- Oor Arivippu must continue to suppress place/destination announcements when internet is unavailable. Its selectable offline-status reminders are Off/5/10/15/30 minutes (default 5 since 1.1.0 at the owner's request; 15 before); use an on-device TTS voice when a local voice exists, otherwise a short local beep. Do not use network TTS for offline reminders.
- Keep package IDs and existing released asset bytes unchanged. The owner selected a fresh-install signer migration on 29 October 2026 because the legacy key was exposed: future eligible APKs must use the pinned owner-backed signer documented in `docs/fresh-install-signing-migration.md` and fail closed if its Actions secrets or fingerprint check fail. Do not use the legacy key. Existing installs require uninstall/reinstall and may lose local data; include that warning before publication. Secret Message retains its separate key. Tamilan Store updater logic remains unchanged. Use a new app version/tag for changed APK bytes; never overwrite an existing version's asset.
- The Live Guard release permission-delta gate is mandatory. A device evidence record is required when a release adds a dangerous permission; fail closed if the previous release cannot be inspected. App-op/signature permissions are not runtime-dangerous permissions. If evidence exists, publish only the exact tested APK bytes. Never describe CI as a phone test or claim Play Protect approval.
- The repository currently supports direct APK sideloading. Any store listing or certification claim must be separately verified.

## Oor Arivippu (Place Announcer)

- Keep connectivity-loss status explicit, suppress place/destination speech while offline, and offer only the configured periodic offline-status reminder. The reminder uses a verified local TTS voice or a short notification-stream beep; it must not invoke online geocoding/voice for offline-status speech.
- Keep tracking user-controlled and visible in the ongoing foreground notification. Preserve the optional headset “Where am I?” control and avoid announcing while call audio is active.
- The service field declaration is `private val travelDetector = TravelStateDetector()`; preserve that exact declaration when making related edits.
- Owner-requested fixes (16 October 2026, after 1.0.2), done in 1.1.0: do not announce the geocoder's “Unnamed Road” placeholder (Tamil “பெயரில்லாத சாலை”) as an area, and do not announce the same town again when the geocoder only switches its script (for example ஆலங்குடி, then Alangudi about a minute and a half later). 1.1.0 filters such placeholders (`PlaceDataPolicy.isPlaceholder`), compares Tamil and English spellings by their consonant sounds (exact match within one script), and does not repeat a town announced in the last 10 minutes (`RecentPlaces`). Further 1.1.0 owner requests (18 October): destination chooser listing every geocoder match with district, state, PIN code and distance (never silently use the first match; speak the chosen place's name), same-town next area off by default, all Android voices of the language best quality first with speech speed, long texts folded behind Details, compact language rows, and a Secret Message link in About. Place announcements speak only the names since 1.0.2; keep them free of filler such as “Entering” or “தற்போது … வந்துள்ளீர்கள்”.
- About content must include the project and AI-assistance credits, source/download repository links, current app release links, and the verified updater. Keep the updater language synchronized with the app's Tamil/English preference.

## Live Guard (CleanSweep)

- 19 October 2026 (owner request): nothing may be spoken while the phone is ringing or a call
  is active. Live Guard answers the question at the instant of speaking — `CallGuard` reads
  `AudioManager` mode and `TelephonyManager` call state, with no listener and no cached flag —
  and `VoiceDeliveryPolicy.Stage.CALL_IN_PROGRESS` outranks every other gate, including a
  manual test. Oor Arivippu already queued its announcements until the call ended; Ramesh
  Radio, PulseEQ, Vocal Remover Studio and Secret Message have no speech path. Keep it that way;
  do not swap this for a broadcast-driven flag.
- 19 October 2026 (owner request): a daily 4G allowance for prepaid plans (1.5 / 2 / 3 GB,
  `0` = off). Nothing is stored per day: "today" is measured from local midnight in
  `DataUsageTracker`, so the counter returns to zero every morning by construction. Do not add
  a midnight reset job or a manual reset button for it.
- 20 October 2026 (owner request): Live Guard must give **Location** so the Mobile screen can
  show the nearby cell towers, and the 4G/5G card and watch must not show their own "left"
  figures beside the measured pack remainder. Android hides `CellInfo` from every app without
  **Precise** location, on every API level, so `ACCESS_COARSE_LOCATION` is declared beside
  `ACCESS_FINE_LOCATION` (Android 12+ ignores a Precise-only request) and both are asked for
  from one card on the Mobile screen. Keep the prompt on that screen only — never in the
  background, never from the Wi-Fi screen on Android 13+. **Publishing this in a Live Guard
  release adds a dangerous permission (`ACCESS_COARSE_LOCATION`), so the release needs a
  recorded physical-device install before the permission gate will allow publication.**
- 20 October 2026 (owner request, Live Guard 2.51): a prepaid pack ends on the operator's
  clock, not at a generic midnight. **Jio** counts validity from the recharge moment (63 days
  recharged at 5:00 pm ends at 5:00 pm on the last day; a "1 day" data pack is 24 hours).
  **Airtel**'s terms say every validity expires at midnight, and a 1-day pack bought at 11:50 pm
  dies nine minutes later; **Vi** and **BSNL** behave the same way. `PlanPolicy.expiryMoment`
  therefore takes the recharge time, the operator's rule and the day count together, and the app
  never invents an hour it was not told: with no time, the pack stays valid through the end of
  the last day. When the operator is unknown the default is *same time as recharge*, because an
  early warning is harmless and a late one means the SIM has already stopped. Never display a
  24-hour clock for this (the localization gate rejects it); use `PlanPolicy.formatTime`.
- 20 October 2026 (owner request, Live Guard 2.51): a booster carries a first and a last day, and
  a booster whose last day has passed must stop adding to the allowance even if its switch is
  still on — the owner's own case, where a forgotten 3 GB booster turned a 6 GB pack into
  "9.0 GB". `PlanPolicy.boosterActive` is the only authority; the mirrored pack limit is repaired
  downwards as well as upwards, but only while the mirror still holds a value `PlanStore` wrote.
- 20 October 2026 (owner decision): **only the app that changed may be published.** The owner's
  words: *"No need to push all applications only bug fixed updated one must need published why
  this unwanted update user will get irritation they will hate my application."* The publish step
  filters the four bundled versions down to those whose release tag is not public yet, skips the
  rest, and exits successfully when nothing is new. Never re-introduce a rule that bumps all four
  versions for one app's fix.
- 20 October 2026 (owner request, Live Guard 2.51): a booster is a **separate pool**. Android
  measures every byte the radio carries, but the operator charges the booster's days to the
  booster. `PlanPolicy.usageAgainstAllowance` subtracts the bytes measured inside the booster's
  date range whenever the booster is not running, and adds them back while it is. This is what
  made Live Guard say "1.05 GB left" while Airtel said "4.3 GB left" — do not "fix" it by showing
  the raw measured total again.
- 20 October 2026 (owner request, Live Guard 2.51): the app must offer **selectable colour
  themes** — *"we need themes to choose same color are boring."* Themes are palettes
  (`ui/theme/Palettes.kt`); the colour names in `ui/theme/Theme.kt` are getters over
  `Palette.current`, so a new theme is one palette entry and no screen edits. Keep every theme
  dark, keep body text at >= 7:1 contrast on its own background, and keep good/warn/danger
  recognisably green/amber/red — `verify_cleaner_next_update_source.py` checks all three.
- 20 October 2026 (owner request, Live Guard 2.51): screens are **grouped by subject** in the side
  menu (Cleaning · Phone · Network & data · Security · Assistant · Live Guard), reachable by an
  edge swipe anywhere and by the Home menu button. The owner's words: *"organise intelligently
  important items in first page not very long scrolling page, mobile signal tower are same place,
  network quality related in one place."* Keep related network screens together and keep Home's
  order: storage, scan, plan, help.
- 20 October 2026 (owner request): My plan can be filled from the operator's SMS **by copy and
  paste only**. `RechargeSmsParser` is pure, is unit-tested, and never reads the inbox; the app
  still declares no SMS permission. Nothing is saved until the user taps "Use these values", and
  a message that states no plan must be refused rather than half-filled.
- Preserve the no-notification/message-reading production design. Do not restore the retired notification listener, Accessibility, SMS, contacts/call-log, or device-admin capabilities without a fresh owner decision and policy/device review. Do not bypass or disable Play Protect to address an install block.
- Show battery, CPU, RAM, network and age estimates only from truthful available measurements; label OEM-dependent/unavailable readings honestly. A saved review date must be a real completed review, never invented by opening a screen.
- The 44 °C owner setting is a warning, not an automatic pause threshold. Do not add a processing pause at that temperature without separate rationale.
- Respect opt-in monitoring/history, saved OFF settings and the current compact Battery/Data/Phone launcher-widget choices. Do not silently enable persistent monitoring, permissions or deletion.
- Home news is for the phone's local day with real publication timestamps; do not synthesize “today” headlines or repeat read items automatically. Keep security review separate from news.
- Owner-approved Live Guard news plan (30 October 2026): balanced up-to-eight stories = Tamil Nadu 3 + India 1 + world 1 + science/invention 1 + cyber/mobile safety 1 + environment/nature 1. Rotate specialist subtopic preferences only after completed playback; never fill missing categories with old news or tips. Reject hourly roundup/topic-list titles like the owner's “Today Headlines 2 PM | …” screenshots. AI may edit conservatively from source evidence, not invent news, merge away headlines or block the deterministic fallback. The 2.78 candidate uses exact-source-sentence selection rather than unverified generated translations. Keep the full headline and source identity. The owner confirmed 2.77 prepares and reads; preserve its prepare-all playback and Stop cancellation. Prepared current-day audio may continue without connectivity but must expire on a local-day/timezone change. No publication marker without further owner authorization.
- AI/web requests must be bounded, cancellable and user-controlled, with explicit disclosure of what leaves the phone. Do not invent current prices, live-web success, audible speech or OEM background guarantees. Keep the confirmed voice behavior: alternate the two selected/previewed voices between answers, read each answer once, and never infer gender from Android voice metadata.

## Daily Vault — 30 October 2026 owner-approved redesign

- Owner explicitly requested a substantial Tamil/English redesign, build and publication of Daily Vault only; remove app-opening passwords/authentication and allow screenshots. Password entry is for portable backup export/restore only, with a one-time legacy-file recovery exception needed to read previously password-only encrypted records. Do not erase or silently replace an unreadable old vault.
- Normal local opening is automatic with an Android-Keystore-wrapped device-local credential. Keep private atomic encryption and the existing portable TDV v1 AES-GCM/PBKDF2 format; backup passwords are chosen per export and do not become app login passwords. Validate/authenticate restores before atomic replacement, require explicit replacement confirmation, retain drafts on failed saves and preserve existing records.
- Restore credential persistence is transactional with data safety: never replace an existing wrapper before the atomic file commit. If a missing/unavailable wrapper cannot be saved after commit, the restored file must remain recoverable with the known backup password, with an explicit warning and one-time completion of recovery. Keep the exact-release emulator file-write/wrapper-write fault checks; never substitute an unstored random key.
- Screenshot/recording/recents blocking and biometric permission are deliberately removed by owner choice. Disclose anyone using the unlocked phone can view/capture records. This is not independently security-audited. Same-key 0.4 upgrades must not require uninstall/clear-data; older key-mismatched installations need an exported/tested backup before any migration, never a blind uninstall.
- Publication remains Daily Vault-only, no publish marker; do not alter other app binaries or old immutable release assets. Daily Vault 0.5 is public at `daily-vault-v0.5`; public pointers must match SHA-256 `8842606659442a1e2b8c7d28fd2affac56bb40c0bc679acf86785f3167903d55`. Keep future pointers unchanged until their verified candidate is actually public.

## Maintenance and deployment

- **30 October 2026 owner release approval:** The owner accepted the Live Guard 2.79 candidate UI and supplied three screenshots, then explicitly authorized the current branch merge and release completion (including Store if applicable), superseding the earlier website-only PR/held-source merge restriction. Live Guard 2.79 was promoted without a rebuild from run41049481796/artifact12974397087/source8bd7cf9 by run41052024326; SHA-256 `95a050510786f1e4a34746cb0b3dcf5d3a3a032ec61052a94745d8f7719941ac`. The installed hash is not independently matched and the screenshots are not playback or Play Protect proof. Tamilan Store0.6 was already public and its module has no delta against main; do not invent another Store release or replace its public assets. Website/current catalogs must reference the verified2.79 asset while preserving historic files and compatibility endpoints. Main merge and actual Pages deployment still require their own green CI/status checks.

- Website branch workflow build success is not deployment success: Pages deploys only from `main`. Confirm the deploy job and deployment source before saying changes are live.
- Archive resolved CI failure excerpts under `docs/archive/ci/`, preserving source/run context. Do not delete release digests, device evidence, signing material or active preflight scripts as scratch files.
- Explicit artifact retention is required for new uploads: 30 days for APKs/candidates, 14 days for transient reports/logs. Existing shorter policies may remain; release assets are not CI artifacts. Keep required candidate bytes/evidence before any deletion or expiry.

## Audio apps

- **RP Vocal Remover Studio:** never upload selected audio or use an external audio-processing service. Model delivery over the internet is allowed; processing stays on-device. The first pass creates an instrumental WAV and never alters the original. A second reduction pass is optional and user-started after listening. Offer separate 320 kb/s CBR MP3 export, disclose that MP3 is lossy, and retain the WAV.
- Keep Slow/Medium/Fast on the main processing screen; support pause/resume and durable long jobs. Low-RAM pauses may auto-resume only after recovery; user, thermal, storage and Android service-limit pauses remain manual. Use a foreground service/wake lock for background processing, with a keep-screen-awake option; do not promise Android battery-optimization exemptions.
- Report CPU temperature, RAM and load only when available, and label OEM-dependent/missing values. Do not apply the Live Guard 44 °C warning as an automatic pause threshold.
- **Ramesh Radio / PulseEQ:** process local audio locally. Describe any external-player or system-wide effect as device/ROM-dependent; do not imply universal system-wide equalization.
- 20 October 2026 (owner request, Ramesh Radio): opening the app starts the station that was
  played last (`resumeLast()` once per app process from `attachController`), with a saved
  switch in **More** to turn it off. Never restart audio that a widget, notification, headset
  or background session is already playing, and never let the resume pause it. Keep the search
  row one line tall: the station-list action is an icon square beside the field, not a labelled
  chip inside it, and the hint text is single-line/ellipsised so Tamil cannot stretch it.

## Verification before release

- Run `python3 tools/verify_cleaner_localization.py`, `python3 tools/verify_apps_localization.py`, `python3 tools/verify_cleaner_core_manifest.py`, `python3 tools/verify_cleaner_next_update_source.py`, and `python3 -m unittest discover -s tools/tests -p 'test_*.py' -v` when relevant. Also run Oor Arivippu unit tests, lint, and a signed release build for its standalone release.
- CI must build the four legacy batch modules, run their unit tests and required CleanSweep regression suites, verify package/version/minimum SDK/permissions/signature/assets, and compare GitHub release-asset sizes and SHA-256 values before and after publication. Oor Arivippu is verified/published by its dedicated workflow; require both repositories to serve the same signed APK before considering publication complete.
- Give an honest validation summary and call out any remaining real-device tests. User reports, static checks, CI builds and release metadata are distinct kinds of evidence.

## Tamilan Store — 31 October 2026 owner defect report

- Owner reports Daily Vault 0.5 working and supplies phone UI captures, but Store downloads fail before installer handoff and existing 0.3 cannot update. The initial Android Update screen does not prove completed install or previous-record preservation; installed signer/hash is unverified.
- Confirmed source defect: Store's archive/inventory pin remained retired 9e30… while current replacement APKs use owner-backed 7366…. Candidate Store 0.7/code7 corrects the pin, keeps Secret Message separate and preserves installed-signer/downgrade checks. Never trust both keys to pretend Android supports cross-key updates; never uninstall/clear user data or bypass Play Protect.
- Public Store0.6/DailyVault0.5 and immutable assets/pointers remain unchanged until an authorized, verified new publication. Candidate 0.7 is not a published fix. New emulator fixtures must be isolated synthetic CI installs with pinned public bytes; confirmation is not installation success, and emulator evidence is not OEM/phone clearance.

### 31 October 2026 — current Store/Vault publication and grouping

- Owner reports Store0.7 working and explicitly authorizes Store and Vault publication, with DailyVault the normal thirteenth non-Store app and Store separate (14 total). This supersedes older12+2 presentation/candidate holds, not signing/data-preservation safeguards.
- Store0.7 was promoted **without rebuild** from source710cf71/run41147678511/artifact13021219269 by main run41156733738 after all12 final PR70 checks passed. Public release429650592:16,929,208 bytes, SHA-256 `b6618ea5e101c23ce4aada39b28820e9840bd1eede03140ff2582255fe4fd8fe`; current signer7366… matches public0.6. Archive/manifest/APK identity, no permission expansion, draft digest and re-downloaded public bytes passed. Never overwrite this APK/tag.
- DailyVault0.5 was already public; retain its exact11,712,552-byte `8842606659442a1e2b8c7d28fd2affac56bb40c0bc679acf86785f3167903d55` APK. Regroup it; do not invent a new Vault build/version or clear records. Website metadata must use verified Store0.7 and13 regular apps plus optional Store, then pass its own CI and actual main Pages deployment.
- Emulator recovery is CI-only, not a phone compatibility claim. Store probes cancel confirmation; phone APK hash is not independently matched. No Play Protect bypass/security clearance or universal OEM claim.

### 31 October 2026 — SMS Guard / Oor screenshot corrections (candidates)

- Owner reports Live Guard 2.80 did announce while charging, but fewer stories than expected. Six new screenshots show an eight-item prepared selection followed by a two-item selection with missing/filtered/rejected/untranslated categories. These are not completed-playback counts. Unplugged screen-off testing remains pending; keep the exact 631ecd43 candidate receipt and do not publish or merge on this report alone.
- SMS Guard 1.1.12/code18: never confuse causal “due to” with a payment deadline or borrow unrelated transaction/statement/expiry dates. Add negative and genuine-bill regression cases. Previously stored known transaction-status false reminders stay visible for review but cannot trigger daily/immediate/manual bill alerts; do not delete SMS, clear records or change manual reminders to make the fix appear to work. Separate the source label from bill-card action buttons.
- Oor Arivippu 1.1.11/code16: owner travelled in a circle, so preserve legitimate town revisits and the existing movement/same-town controls. Keep district and town roles separate; never promote subAdminArea to a town. Speak the district suffix explicitly, retain combined event labels in history, and don't invent a district or claim a verified boundary crossing. About uses the shared public-release directory and removes the legacy InternetRadio repository link (not the active Ramesh Radio app).
- These SMS/Oor changes are build/test candidates, not publication authorization. Use the existing owner-backed signer for in-place updates from public SMS1.1.11/Oor1.1.10. Public release assets/site pointers and the owner's exact LG2.80 test artifact remain unchanged.

### 31 October 2026 — Live Guard repeated-prefix report, superseding 2.80 playback assumptions

- Owner now reports actual repeated first-story audio in 2.80, sometimes only the first story, sometimes more. Do not dismiss this as a repeated prepared-selection UI. Its ten-minute recovery checks are not the selected30m interval, and Settings reopen pulled overdue retries forward.
- Candidate2.81/code86 keeps prepare-all and uses per-story final-clip completion checkpoints, synchronously persisted before the next clip. Completed-only dedupe now means **completed stories**, not all-or-nothing bulletin consumption. An incomplete story is never marked read; full-success timestamp/rotation advance only when the entire read completes. Keep the bounded current-day keys large enough for normal full-day use (1,024).
- A separate actual-audio-activity timestamp suppresses automatic re-reading until the selected interval after interrupted audio without claiming bulletin success. No-sound preparation failures still get ten-minute recovery. Do not write story-read keys or full-success timestamps at playback start. Preserve Settings retry deadlines unless the owner explicitly changes the interval.
- Do not treat Live Guard's own between-clip media tail as another app's audio. Preserve initial external-media gating and call/screen/quiet/day/Stop gates during playback. Add diagnostics separating completed stories, full bulletin completion and actual audio activity from prepared selection.
- This is a new candidate, not authorization to publish/merge or overwrite2.80/public2.79. The owner's old LG test artifact and prior SMS/Oor candidate links remain separate immutable references. Real repeated-prefix and unplugged/all-interval phone tests remain required.

### 31 October 2026 — owner authorizes SMS/Oor code audit during frozen LG2.81 phone test

- Keep the owner's exact LG2.81/source08c33944/run41181427941/artifact13035561625 unchanged; changes to shared candidate-directory versions must not silently substitute another LG APK. No publish/main merge authorized.
- Owner screenshots show SMS1.1.12 Play Protect “Harmful app blocked”, followed by About1.1.12; this is unresolved, not cleared by CI/signing or the later About screen. Do not suggest protection bypass or call it a confirmed false positive. New SMS1.1.13/code19 and Oor1.1.12/code17 are distinct audit candidates; retain public versions and prior candidate bytes.
- SMS scanner must not convert failed HTTP/redirect/threat-intel/configured Safe Browsing checks into green SAFE results. HEAD-only redirect probes cannot read/fetch bodies or fall back to GET; check every hop before visiting. No raw-IP DNS-filter evasion. “No threat detected” is not a safety guarantee. Disclose URL tokens/request metadata and optional Google URL checks, not just “no SMS body upload”.
- MMS delivery remains an empty placeholder, and incoming broadcast network-time limits need further work. Disclose the MMS limitation in setup/Controls; do not recommend replacing a full default messaging app yet. Remove blanket restricted-settings unlocking advice; never treat native App Info access as bypass instructions.
- Oor destination search must also keep district/town roles separate, preserve explicit district labels when names overlap and reject invalid coordinate ranges. Preserve journey settings/history and legitimate circular returns. See docs/investigations/sms-oor-audit-2026-10-31.md; source findings/CI are not device acceptance or a Google review.

### 31 October 2026 — latest owner LG publication authorization / deferred app scope

- Owner accepted LG2.81 and explicitly authorized preparing/publishing it, deferring Oor/SMS investigation. This supersedes the LG publication hold only. Exact approved source08c33944/run41181427941/artifact13035561625, SHA c851a09f20a0799a49789047d970f2ca512d71a53d16699cd19c36ef57517805; promote without rebuild.
- Main release integration is now deliberately Live Guard-only: SMS/Oor production/test modules restored to existing main/public versions, with all unshipped investigation work retained in immutable commit c96dd9e9df5969be81ed414600803780e921b2b7. Their historical notes above are not current shipping source. Restore/reapply the held app files and associated owner-contract tests from that commit only when the owner resumes investigation, retaining subsequent LG release/site work. Do not reset/revert the active branch or replace signing keys. No work is lost; the referenced commit remains reachable in this branch history.
- SMS Play Protect/MMS/background-work issues remain unresolved. LG publication is not their clearance. Public SMS1.1.11 and Oor1.1.10 remain unchanged. See docs/live-guard-2.81-owner-acceptance.md for approval/evidence limits.

### Live Guard2.81 public immutable receipt — latest

- Exact-artifact promotion41186750835 succeeded: public release429825220, asset694885172, published2026-10-31T08:59:10Z;14,500,707 bytes/SHA c851a09f20a0799a49789047d970f2ca512d71a53d16699cd19c36ef57517805. Source08c33944/run41181427941/artifact13035561625, no rebuild; signer7366… verified; no dangerous permission addition against public2.79. Re-downloaded/hash-checked in publisher CI. Never overwrite this release or rebuild a replacement2.81 APK. No phone-installed hash or Google clearance is implied.
- Associated main/website/Store-feed metadata updates may now point to2.81, retaining13 non-Store apps plus separate Store. Older releases remain immutable. SMS/Oor production scope stays at existing public versions pending resumed investigation; held c96dd9e9 remains reachable, with no authorization to publish those apps.

### 31 October 2026 — owner resumes SMS/Oor fixes after LG completion

- Owner now asks to find solutions and fix SMS Guard / Oor Arivippu. Resume the held c96dd9e9 app fixes selectively; keep all published LG2.81 bytes, public metadata, other apps and owner records unchanged. Current Arena branch is arena/9e83fc74-rp-android-apps; no branch reset/switch.
- New distinct candidates: SMS1.1.14/code20 and Oor1.1.13/code18. Preserve public SMS1.1.11/Oor1.1.10 and all previous candidate bytes. No authorization to publish or merge these candidates yet; build/sign/test on this branch, then obtain acceptance.
- SMS broadcast processing must not perform remote link probes. Use a committed extracted-URL queue and network-constrained WorkManager retries with bounded/fair URL batches; no message body/key/URL in WorkManager inputs or logs. Pending is not safe; preserve local threats, bill review gates, manual reminders and all existing records. Respect block/mute/quiet/internet settings during deferred completion.
- Incoming MMS remains unimplemented: block *new* default-role requests and explain companion mode. Preserve manifest/package/signer and the existing native switch-back action for existing default users; no uninstall, clear-data or protection bypass. This is not a full MMS implementation or a claimed Play Protect fix.
- Play Protect 1.1.12 harmful block remains unresolved until exact-artifact evidence and Google review/phone outcome establish otherwise. Do not use signing/package churn, security-warning overrides or CI success as clearance. See docs/investigations/sms-oor-resumed-2026-10-31.md.

### 31 October 2026 — Ramesh Radio catalogue/content and tab-order request

- Owner installed SMS1.1.14/Oor1.1.13 but awaits natural SMS/travel; keep their selected1fb1ba41 artifacts frozen and their public releases unchanged. New radio work does not authorize their publication or main merge.
- Owner identifies Tamil80’s Radio (Tamilradios logo), psrlive2.listenon.in/80, playing an uninstall/use-the-provider-app announcement. Hold that shared psrlive*.listenon.in provider family for content review, preserving favourites/history/custom URLs. Do not assert all related stations were heard or all Tamilradios-logo stations are bad. Do not strip audio, spoof first-party app headers, renew access tokens or invent same-name alternate streams.
- Radio candidate1.30/code30 retains public1.29. Full catalogue audit must cover every shipped entry, distinguish audio-metadata reachability from listening/content review and retain transient/unreachable records for review, not silently delete owner data. New discovery candidates need actual probe evidence; do not claim universal region/device support or no promotions.
- Owner asked for whole-tab ordering. Provide persisted independent ordering of bottom navigation and station category tabs with accessible earlier/later controls and per-list reset. Keep all tabs reachable and the selected tab/playback unchanged. No uninstall or signing-key change.

### 31 October 2026 — owner clarifies direct whole-category dragging

- Owner's category-chip screenshots and “move free this whole tap” request mean long-press/drag the actual horizontal category chips, not only the More editor. Owner reports a few1.30 stations played; do not generalize this into whole-catalogue/content verification or publication approval.
- New distinct Radio1.31/code31 candidate: preserve exact1.30 APK; retain package/signer, all532 seed records, existing provider holds and existing stable-ID order preferences. No SMS/Oor/LG/site/Store changes or publication/main merge authorization.
- Direct reorder covers all17 Radio category tabs in one continuous horizontal strip, with edge auto-scroll, drop-only persistence, cancellation without a partial save, unchanged active selection/playback and shared News-category order. Keep accessible arrows/reset/editor and custom accessibility actions; bottom navigation remains editable there. Native build/tests and actual phone gesture/persistence checks are separate evidence.

### 31 October 2026 — owner accepts Radio1.31 and authorizes publication

- Owner screenshot of direct-drag UI plus “Its super now you can publish now” authorizes exact Radio1.31/source691d176cc00adb59702e53bbae3e99bfc2663ec5, artifact13044417700/run41205378161. Promote15179972B/SHA fceac7c50758990eaa33228a3ec375f38fb9a307bca8452566eb84d037a5dc22 without rebuild; no installed-phone hash/full listening/post-restart trace claimed. See docs/radio-1.31-owner-acceptance.md.
- Radio-only integration deliberately restores SMS/Oor app files and related contracts to main/public versions. All held work remains immutable/reachable at47717f9b0072c8e50a6b4a9e32d537603840b950; selected SMS/Oor artifacts remain1fb1ba41. Reapply selectively only when owner resumes those tests, retaining all newer Radio/release/site work. No branch reset or unauthorized app publication.
- Keep13 ordinary apps plus separate Store. Update Radio public website/Store feed only after exact release promotion succeeds, merge only after current CI passes, then watch main Pages deployment.13 provider holds and42 unresolved stream endpoints remain explicit limits.

### Radio1.31 public immutable receipt

- Promotion41207596858 SUCCESS; release429967173, APK asset695516209, published2026-10-31T13:53:48Z. Exact accepted15179972B/SHA fceac7c50758990eaa33228a3ec375f38fb9a307bca8452566eb84d037a5dc22 from691d176/run41205378161/artifact13044417700. Package/code/minSDK/nondebuggable, established signer vs1.29, no-new-dangerous permission comparison, draft re-download/hash and public digest passed. No rebuild or previous-asset overwrite. Initial41207339658 draft-tag REST lookup failure recovered by pinning exact draft IDs, not weakening provenance checks.
- Main/Pages/Store-feed integration may now advertise Radio1.31 while retaining all13 ordinary apps +separate Store. Frozen SMS/Oor source at47717f9 and selected1fb artifacts remain held; their production source remains restored to public versions for this Radio-only PR.

### 31 October 2026 — SMS Play Protect research after Radio acceptance

- Owner confirms Radio installed/working; asks to research SMS Guard's Play Protect installation warning. Oor1.1.13 travel test is deferred until tomorrow morning; leave its exact selected bytes and records unchanged. Current active branch is arena/45c89326-rp-android-apps. No new SMS/Oor build/publication/appeal authorized by this research request.
- Research: docs/investigations/sms-play-protect-research-2026-10-31.md. Fetched immutable1fb1ba41 source without restoring app modules. Re-downloaded retained SMS1.1.14 APK only into/tmp and independently matched12808116B/SHA946077ea5733da40a4266c5135c39846a05a3708e2571c02d7d6de43722111e6; actual nondebuggable package/code20/manifest checked. Google's precise historical1.1.12 warning cause and current1.1.14 phone verdict remain unknown.
- New confirmed source findings: privacy policy's never-upload-to-cloud statement contradicts online neural speech of SMS-derived text; full normal-message/sender and bank-amount scripts can go to Microsoft speech. Sent rows skip OTP classification and manual sent replay sends raw first180 chars through the speech route, bypassing the incoming planner's redaction. This is a source-established risk, not evidence of actual owner secret transmission or Google's classifier reason. Require shared speech privacy boundary, accurate disclosure and explicit cloud consent before appeal; do not silently remove HD voice or other core features.
- Distinguish sensitive-permission sideload fraud block from Harmful app blocked. Core READ_SMS/RECEIVE_SMS are actually declared; removing them loses automatic inbox access and does not prove a fix for a harmful-app verdict. Permission minimization, default-MMS completeness, Play-policy eligibility and Google's classification review are separate issues. No security bypass, package/key churn, notification-listener substitute, uninstall/data reset or blanket safety guarantee.
- Official appeal form was read only: it requests package, email, SHA256 of APK uploaded to VirusTotal and <=1000 supporting characters, with reCAPTCHA; it states no response/future-design guidance. No Google appeal, CAPTCHA action, APK upload, email or external sample submission occurred. Ask for exact latest affected version/expanded warning without forcing a retry or including private SMS/OTP/account data.

### 31 October 2026 — new SMS warning screenshots identify current block category

- Owner reports older versions also blocked; screenshots show installer identities1.1.8/code14 and1.1.9/code15 plus two Play Protect dialogs: “App blocked to protect your device” / “This app can request access to sensitive data. This can increase the risk of identity theft or financial fraud.” This matches Google's documented internet-sideload/sensitive-permission fraud-protection block, not the separate Harmful app blocked or scan-recommended category. Do not keep asking for the warning wording or ask for further uninstall/reinstall trials.
- Block dialogs omit version/hash: preserve owner-reported comparison but do not invent per-file verdict/hash mappings, proof that every version is blocked, malware classification or safety clearance. Exact backend decision is unknown. Core READ_SMS/RECEIVE_SMS declarations are actually present in selected1.1.14 and consistent with Google's documented mechanism; runtime-prompt/voice/bill fixes alone do not remove those declarations.
- Continue legitimate compliance/privacy/redaction remediation and exact-APK review route; no security bypass, alternate-install-source workaround, package/key churn or silent loss of automatic SMS features. No new APK built/published and no appeal/sample upload submitted. Oor travel test and accepted Radio release stay unchanged. Research note updated with the evidence and revised plan.

### 31 October 2026 — owner authorizes SMS bug-fix build and publication despite warning

- This supersedes the earlier SMS publication hold only. Owner explicitly requests latest SMS fixes and public release for family/friends with clear warning and public audit access. Oor remains held for tomorrow's travel test; accepted Radio1.31 is unchanged. Do not accept “Google always blocks SMS apps” as fact or promise installability/clearance. No Play Protect bypass, package/key change, uninstall/data reset, Google appeal or external sample upload authorized.
- Selectively reapplied held SMS changes from1fb1ba413e4d00cdf78f48e5e1ab6b4ae55a8714, not Oor. New distinct SMS1.1.15/code21 adds full-body/final speech screening, sent OTP classification, separate default-off cloud consent (also upgrades), on-device-only fallback without consent, revocation/send-time transport gates and optional point-of-use contacts/SIM/send permissions. Preserve HD via explicit opt-in; detection remains heuristic, not a universal secret detector. Corrected privacy policy and bilingual warning/audit documents.
- Build/test/signature/permission/hash evidence and exact-byte publication are still pending; no native/device/Google success may be inferred from source. Publish only after current automated gates pass; keep13ordinary+separateStore and update public metadata after successful release.

### SMS1.1.15 immutable publication receipt

- Owner-authorized exact-byte publisher41214912314 SUCCESS, release430017209/APK695734163/checksum695734161, published2026-10-31T15:27:31Z. Source71c2cd915a78c45092ae2a7091dfe57e1b603ded; candidate41214460439/artifact13047597952.12,824,500B/SHA ca6f4e80a7e417c2f86d25ec7f496f120f6f9f0d44525a2b8af04b5bbf4ee01e. Established signer/package/code21/min26/nondebuggable and built permission delta vs1.1.11 passed; draft exact asset re-download/hash and public metadata matched. No rebuild/old asset overwrite.
- Play Protect block remains unresolved; no exact-new-build phone/natural-SMS/cloud-choice UI test, safety/Google clearance, external sample upload or appeal. Current local source suite251 passes; selected source passed79 deterministic release JVM regressions and1 synthetic actual HD failover. Docs disclose cloud sharing/heuristic/storage/MMS limits; source availability is audit access, not certification. Public site/Store feed may now advertise1.1.15 with a prominent warning; retain13ordinary+Store, all other public APKs, Oor held candidate and installed data. CI-before-merge and main Pages/live verification remain integration gates.
- First publisher41214868800 failed before artifact download/release creation because the queued four-app aggregate was superseded by a docs push. Recovery pins completed SMS/shared gates; no provenance/security/permission/artifact guard was bypassed. Do not rerun publication or replace the now-public APK.

### 31 October 2026 — owner reports successful SMS1.1.15 Play Protect scan/install

- Current session branch: arena/08d2984e-rp-android-apps. Owner says “Google not blocking now”;21:17 screenshot explicitly says “This app looks safe” for SMS Guard, with SMS-Guard-v1.1.15.apk visible behind the dialog.21:18 screenshot shows the app running. Record successful owner-observed scan/install-and-open on this phone; stop describing this phone as currently blocked. Installed version/code/hash is not independently measured; no universal Google clearance, natural SMS/voice/consent/offline/MMS test is established.
- The large1.1.15 unresolved-status card is static release-time UI, not a live Play Protect result. A future correction should describe historical/device-dependent warnings, not a universal blocked or approved state. This informational update does not request a new APK or publication. Keep published bytes/signing identity, records, Radio and held Oor unchanged.
- Updated local warning/verification documents with this scoped post-publication result. Do not publish the Messages screenshot or copy its personal SMS/financial details into docs; textual non-sensitive evidence is enough.

### SMS1.1.16 authorized: SMS-only default chooser and banner removal

- Owner reports another Store uninstall/reinstall and requests fixing the default-SMS button, removing the banner, building and publishing. Store screenshot shows installation in progress, not a completed/hash-matched install. The running app shows the deliberate1.1.15 MMS/default guard, not a Google block.
- Clarification result: owner explicitly selected “Allow SMS-only default mode with an explicit warning,” not full MMS implementation. Restore the actual Android ROLE_SMS/legacy chooser only after a one-time persisted MMS-loss acknowledgement; respect cancellation, preserve previous default, keep companion mode and switch-back controls. No full MMS claim. A content-free incoming-MMS notice/count may warn but cannot download/recover content, and switching afterward may not restore missed MMS.
- New distinct1.1.16/code22, same package/signer and records, no permission expansion. Remove static Play Protect Messages card; keep accurate limits/privacy/audit in Controls/About/docs. Retain cloud speech consent/redaction and optional permissions. No new safety badge, security bypass, uninstall/reset, external review upload, Radio/Oor changes or rebuilding/replacing public1.1.15 bytes.
- Add exact signed APK Android35 emulator coverage of disclosure decline, real chooser/cancel/role grant, acknowledgement restart persistence, synthetic SMS receive and normal update retention. Emulator checks are not physical-phone/carrier MMS/Google verification. Tests/publication receipts must use actual successful evidence. CI-before-merge, main Pages/live catalogue verification and13ordinary+Store remain required.


### SMS1.1.16 exact publication and integration

- Owner-selected SMS-only default mode implemented; code22, same key/package/permissions. Exact APK Android35 emulator verified warning decline, real role chooser/cancel, persisted acknowledgement, system-UI ROLE_SMS grant, incoming synthetic SMS and normal same-key update retention. Native tests/lint/signature/hash passed candidate41219146110/artifact13049163137; source8bc7f5e620c7f3656e17017dd263c6f059a9b544. Selected-source stable41219130630 and HD41219130682 passed;253Python tests passed.
- Publisher41219792154 SUCCESS, release430049093/APK695875803/checksum695875811, public2026-10-31T16:28:10Z;12,824,500B/SHA db279d30f2ff32606cf808172c91686b3641cdf2f07eb113813a03ddd74ba2df. Exact archive/evidence/package/code/minSDK/signer/permission delta vs1.1.15/draft re-download/public metadata verified. No rebuild/overwrite; prior releases preserved. Public website/feeds/Store metadata now1.1.16; CI-before-merge/main Pages/live verification still required.
- No real-phone/Google/carrier test of1.1.16; owner’s1.1.15 safe-scan evidence is not universal approval. Large static Play Protect card removed, no replacement approval badge. MMS unsupported; one-time disclosure and content-free notice do not deliver/recover MMS. Normal same-key update; do not uninstall/reset. Radio/Oor untouched.


### 1 November2026 — authorized Store0.8 and listing refresh

- Active branch arena/12712f7b-rp-android-apps. Owner explicitly requests fetching DailyVault screenshots from Drive folder1VI4I3PxoNlJiou7Baib5UX5mfASGu99u, beautifying Tamilan Store with scrolling text/animation, build/publication, website update and verification.7 empty/blank DailyVault screens fetched using Drive connector; raw originals only `/tmp`.6 privacy-reviewed SMS images and7 Store website images prepared earlier; inbox/finance source images excluded,3 embedded thumbnail areas explicitly opaquely masked. Do not commit originals or publish personal records.
- Store0.8/code8 keeps package/key/permissions/installer/downgrade guards and data. Static gradient and gentle bilingual marquee only; persistent pause, system reduced-motion, touch-exploration and foreground guards; no flashing/autoplay/network feed. All13 ordinary app galleries, now including7 DailyVault images. Exact signed candidate Android35 update/language/pause/gallery smoke required plus existing archive/installer instrumentation. No phone/Google clearance for0.8 assumed.
- Only Store0.8 is authorized for a new APK. Preserve exact SMS1.1.16, DailyVault0.5, Radio1.31, LG2.81, all other public assets and held Oor candidate. Public Store pointers stay0.7 until0.8 exact-byte publication succeeds. CI-before-merge/main-only Pages/live verification.


### Store0.8 exact publication receipt

- Candidate source478a6fa77ec988575b3df3e4e13c70c830325e72/run41255179187/job124696719729/artifact13063301085; signed release tests/lint/hash/signer and exact Android35 update/language/pause/gallery proof PASS. Preview41255580040 (compiled-input-equivalent bc3551364f71f1d423b3ab81b5272d2d1dc590a3) and PR41255585030 PASS after initial failed attempt; failure assertion not weakened.257Python/source/bilingual PASS.
- Publisher41256209522/job124699801279 SUCCESS; release430268186/APK696852937/checksum696852940/public2026-11-01T00:19:21Z;19,276,334B/SHA 3fae24373a6ead0bab0c0b2ad56a80a3b191de7a44ca69b50561deac3eea8474; blob5fe4d5f903e11a0788a2847cea02d88fec37773d. Archive/evidence/source/package/code/minSDK/nondebuggable/signer/full no-new-permission comparison vs0.7/draft+public re-download checks passed. Exact bytes, no rebuild/overwrite; downloaded only `/tmp`. Source website pointers now0.8; ordinary13 app feeds unchanged. CI-before-merge/main Pages/live verification remain required.
- All14 website cards now real screens, earlier-source captions where needed; SMS privacy-reviewed6, Drive DailyVault7 empty/blank, Store7 with3 explicit opaque thumbnail masks. All13 Store app galleries present. Motion is only gentle marquee with saved pause/system/accessibility/lifecycle guards; no flash. No0.8 phone/Google approval, no Oor trip acceptance.

### Owner evidence and UI follow-up — 1 November2026

- Owner confirms Oor1.1.13 works correctly in observed travel use. Earlier awaiting-travel-feedback status is superseded; do not repeat accepted travel scenarios. Installed hash/all scenarios not independently established. Public Oor remains1.1.10 unless separately authorized to promote; preserve accepted candidate/data.
- Store0.8 installation warning **not cleared**: owner supplied “Harmful app blocked” and confirms unresolved. Later running new UI is not Google clearance. SMS Guard's earlier no-warning owner result had no proven causal/code-controlled Google-clearing method. Store/SMS source comparison and exact0.8 ZIP/hash audit found no transferable SMS-specific fix; review draft only in docs/tamilan-store-play-protect.md. No third-party APK submission/appeal, no evasion/repackaging or unneeded rebuild. Do not call this a proven false positive or universal block.
- Website all28 table/card APK buttons now consistently include their actual linked version; fix narrow mobile wrapping and add bilingual Store warning. All public APK/feed/version/hash pointers unchanged.267 local tests/15 real browser checks pass before CI. See docs/2026-11-01-owner-follow-up.md; deployment gates pending actual CI/main Pages, never claim prepared source deployed.

### 1 November2026 — owner-authorized three-app health/voice/Store release

- Owner confirms Store works and authorizes research, fixes, build/publication of **Store, Voice Notes and Live Guard only**. This supersedes the previous candidate-only Store0.9 restriction, not privacy/immutable-assets/security rules. Older Store harmful-app evidence remains unresolved; working report is not Google clearance. No reset/uninstall/downgrade loop, third-party APK submission or unrelated publication. Keep held Oor and accepted Radio/SMS/other public APKs unchanged.
- Voice Notes1.3.4/code8 fixes measured oversized-request/short-timeout risk with <=300-character sequential HD clips,45s total/15s per voice and completion-aware playback. Keep saved notes, consent and HD-only/no robotic fallback. Synthetic native release-target Tamil/English playback and all production long-note chunks passed. No claim to know the screenshot's precise runtime cause or to have listened on the owner's phone.
- Live Guard2.82/code87: persistent low slider10–40%/default20, both full paths require prior documented battery-current support,100%+FULL+sustained near-zero, no unsupported-zero guessing. Current is battery-side, not adapter input. Remove unreliable raw OEM processor-zone speech, preserve battery heat speech. No overnight/all-OEM proof; interrupted monitoring/unsupported sensors can intentionally stay silent.
- Exact signed health candidate41290393202/source184df48396cf5797bcfdf9880e307673631efd7d PASS. Same-key Android35 update/UID/private fixture/preferences/restart, JVM/lint/signer/full permission equality and native Voice Notes HD passed. Exact-byte publisher41291004476 SUCCESS: VN release430463361/APK697811787,13,135,195B/SHA1aa2ea8eb1037098881ce4a0a4329b6164f77a77e0ab31112610fa2d03f8094a; LG release430464154/APK697815080,14,505,867B/SHA3964b17235b107db1c7a07d92bd5d32fbe0bf29127eafcdd97d7f50f9aa677f5. Draft/public downloads and old baselines verified; never republish/overwrite these tags. See docs/2026-11-01-battery-voice-releases.md and digest ledger.
- Store stable0.9/code11 sourcee8aacc05eddb356c4c66d230b9c4a70782a6b725: signed candidate41291274414/job124802862505 and native41291274381/job124802862268 SUCCESS. Android35 same-key0.8 update preserves UID/private file/language/motion/restart, rejects debug-over-release; real archive/installer/native compact UI tests pass. No physical/Google proof. Exact candidate19,309,106B/SHA6b19a94be83e47e54093f9f73f9b4798d736857fc4cd16e4e7f10c7424350bab; artifact13077013499/ZIP17,898,073B/SHA7a91e6c5a2af793abf29dc9d6491c1fc402898076bf1df933aa792062eaa9e2d. Approved separately for immutable promotion; public0.8 pointers stay until publication succeeds. Do not substitute old0.9-rc1 bytes.287Python tests pass; final publication/CI/main-only Pages/live verification still required.

### Store0.9 immutable publication — complete

- Publisher41291859681/job124804572690 SUCCESS. Release430469827/APK697837606/checksum697837603, public2026-11-01T09:09:44Z,19,309,106B/SHA6b19a94be83e47e54093f9f73f9b4798d736857fc4cd16e4e7f10c7424350bab. Draft/public exact bytes independently downloaded/verified; old0.8 release/asset digests and IDs unchanged. No rebuild/replacement. Only three newly authorized apps published. Never rerun pinned publisher against public tags or substitute/relabel RC1.
- Public metadata can now advance Store0.9 with LG2.82/VN1.3.4 and actual hashes/dates; all14APK-button versions and13-app/legacy12-app feed contracts remain mandatory. Keep historical galleries identified as earlier-source screens. Normal same-key updates, no reset. ExactRC→stable runtime test not executed (same signer/higher code compatibility only). No physical/Google proof; historical Store harmful-app warning unresolved.287Python source tests pass; CI-before-merge/main-only Pages/live verification still required.
- Final integration source292Python/localization/14-app-version-link gates PASS. Main Pages now has a bounded post-deployment live HTML/date/feed and all three exact APK/ZIP hash verifier; its observed result, not source presence, is deployment proof. Corrected the signing guard's obsolete unconditional reinstall advice: same-key updates are normal; never reset as a workaround. Current SMS JSON-LD now accurately calls its warning historical rather than contradicting the owner's later successful-install report. Actual CI/main/Pages results still pending at this commit.

### 1 November2026 — accepted three releases; Launcher home follow-up

- Owner reports Store0.9, Voice Notes1.3.4 and Live Guard2.82 all work after the earlier publication and supplied private screenshots. Treat as owner acceptance, not independent installed-hash/all-hardware/Google proof. No more changes/rebuild/publication of those accepted apps unless requested. Do not publish their private voice-note screenshots/text. Prior PR79 merged/e19da467 and main Pages41293871401 live metadata/three exact APK+ZIP gate passed.
- Active branch arena/485365dd-rp-android-apps. New request concerns **Elderly Launcher only**: smaller battery/charging text,12-hour AM/PM time, favourite application add option below favourite contacts, and adjacent easy +/− volume controls with a level indicator. Prepare distinct unpublished1.6/code7, preserve public1.5/code6 and all older bytes. No new publication explicitly requested in this follow-up.
- App favourites store only up to8 local package identities, separate from contact favourites, with explicit add/open/remove. No new permissions, uploads, arbitrary deep links, automatic app launch, uninstall/reset, emergency call or home-role bypass. Volume retains Android's contextual hardware-like adjustment; display actual ring/media indices, not decibels or a guessed active stream; do not override DND. Font scaling remains respected and the home has one scroll owner. Synthetic signed-update/native/font200% tests are required before runtime success is claimed; no physical-phone/Google proof.


### 1 November2026 — Launcher owner feedback on1.6

- Owner reports overall UI is fine but −/+ only shows Android's panel without changing volume, and asks for a compact app layout with removal inside add/manage. Private screenshots show saved contacts/apps and the new clock/status; do not publish images or personal contact names, or infer installed hash/actual audible output.
- Prepare distinct unpublished1.7/code8, preserving public1.5, exact1.6 APK311982ea… and existing contact/app preferences. Replace suggested-volume delegation with explicit Media/Ringtone one-index adjustment and honest readback; add only normal MODIFY_AUDIO_SETTINGS, no new dangerous permission or DND access. No silent/vibrate transition or policy bypass. Signed native tests must click the controls and verify actual index changes, not just panel presence.
- Two-column icon/name tiles on home and picker; shortcut removal only inside Add/manage, including unavailable entries. Keep one vertical scroll owner, growing text/targets, saved data and emergency confirmation. Accepted Store/VN/LG/public bytes unchanged; no new publication/merge authority inferred. Candidate checks and phone feedback remain distinct.

### 1 November2026 — Launcher1.7 accepted and publication authorized

- Owner says “Its perfect you can publish now” and supplies screens for website/Store gallery. Promote exact c4331d91/source/run41309213845/artifact13085047634,11,521,755B/SHA13ce20550e9493f6492a399e5bfad72d8fdd95af9e7d0838b7fd0219f543bfec without rebuilding. See docs/launcher-1.7-owner-acceptance.md. No installed-phone hash, actual emergency-call trace, Google clearance or all-OEM proof inferred.
- This supersedes Launcher publication/merge hold only. Preserve accepted Store/VN/LG/other public assets and old1.5/1.6 bytes. Crop owner screens to exclude contacts/status bars, do not publish originals. Store0.9 galleries are bundled: stage new screenshot assets for its next authorized build; do not rebuild/replace public0.9 just for pictures. Update website/public feeds after successful promotion, current CI before merge and verify main-only actual Pages deployment/live files.

### Launcher1.7 exact publication — complete; website/gallery integration

- Promotion41312659562/job124866111589 SUCCESS. Public release430611845/APK698463228/checksum698463220 at2026-11-01T13:44:12Z, exact11521755B/SHA13ce20550e9493f6492a399e5bfad72d8fdd95af9e7d0838b7fd0219f543bfec. Sourcec4331d91/artifact13085047634, no rebuild. Draft/public downloads verified; prior public asset identities/digests preserved. Never rerun this now-completed publisher or replace public tag/assets.
- Website/feeds/source directory advance only after this successful publication. Three manually reviewed owner screenshot crops exclude all contacts/status/navigation bars and strip EXIF; matching Store assets staged for a future authorized Store build only. Current public Store0.9 and other accepted APKs remain unchanged. Gallery byte pins/provenance in docs/launcher-1.7-gallery-review.json. No raw owner screenshots added.
- Main-only Pages verification now checks live HTML/date/12+13-app feeds, all four exact public APK/ZIP pairs and all three safe Launcher gallery images. Source302Python/localization checks passed; final branch CI/merge/deployment/live result must still be observed before claiming website complete. Owner acceptance is not independent installed-phone hash, actual hardware audio, emergency call, Google or all-OEM proof.

## Live Guard — owner UI corrections, 9 December 2026

- Owner reviewed live-phone screenshots of the Rain & safety screen, the widget and the notification path,
  and gave five direct instructions. Recorded here because two of them supersede earlier standing lines.
- **"Remove that word everywhere" — the regional/local qualifier is off every user-facing disaster
  surface.** Applies to the spoken add-on (`NewsDisasterPolicy.speech`), the silent notification body
  (`DisasterUpdateNotifier`), the widget rows and state lines (`DisasterWidgetCache`,
  `CompactWidgetPolicy`), the what's-new copy (`FeatureUpdatesNotice`) and the weather screen
  (`SimpleWeatherScreen`). **This supersedes** the "keep one concise regional-not-local qualification"
  requirement in the 2 November 2026 disaster-speech correction above.
- Asked in the same review, immediately after: **"remove `not an all-clear` / `ஆபத்தில்லை என்பதல்ல`
  also"** — done on all four widget states, the weather screen line and the IMD fallback note. The two CI
  gates (`test_liveguard_293_corrections.py`, `test_liveguard_signal_followup.py`) used to require those
  literals; they now require the **state names** instead ("No matching GDACS reports in this check",
  "unavailable", "need refresh", "cached report") and additionally assert the removed wording is absent.
  So the surviving property is behavioural rather than a slogan: a widget state must always say *what the
  check was*, and must never render silence as a result. The older line above — "no local
  rain-measurement/all-clear claim" — still forbids asserting safety either way, and the code comment on
  `DisasterWidgetCache.display` keeps that rule where the next reader will find it.
- **Cyclone speech shape, exactly as asked:** place named once with the distance from it — "ஆலங்குடியில்
  இருந்து 800 கிலோமீட்டர் தொலைவில் இருக்கிறது. அங்கு காற்றின் வேகம் 76 கிலோமீட்டர்." No "சேமித்த இடம்" and no
  "கைப்பேசி இருப்பிடம்" lead: how the fix was obtained is our pipeline detail, not user information. Source
  and dated position stay, so the numbers remain checkable.
- **Rain graph: no plot when nothing is falling.** A window whose samples are all `0.0 mm/h` drew an empty
  framed chart on the screen and in the widget. Decision is one function, `RainChartPolicy.allDry`, used by
  both surfaces. An empty window is NOT dry and a non-finite/negative rate is NOT dry: "no data" and "no
  rain" stay different statements.
- **Status pill: no `W` letter.** The Wi-Fi reading is a bare percentage now, told apart from the SIM only
  by coming first and by the shared dBm scale. The instrumentation test asserts that order.
- **Tamil day preamble is now implemented** (10 December 2026) — see the subsection below. This was the
  last open item from this review.

### 10 December 2026 — Tamil calendar line opens the day's first news bulletin

Owner's request, 9 December 2026, in his words: "இன்று 10 டிசம்பர், கார்த்திகை 24 வியாழன்
தேய்பிறை ... according to that day, then start news; if அம்மாவாசை or பௌர்ணமி, need to
say". Implemented as `cleaner/src/main/java/com/universalrp/cleansweep/data/TamilDayPreamble.kt`, spoken
from `NewsHeadlinesVoiceWatcher.playBatch` via `bulletinLeadAndDayPreamble(app, tamil)`.

- **Once a day, not once a bulletin.** `pendingOpening` peeks, `markOpened` commits, and the commit sits on
  the same `if (spoken)` condition that consumes headlines. Two consequences worth knowing: a bulletin that
  never plays (TTS unavailable, cancelled, user in another app) does NOT burn today's line, and the two
  callers that only test whether a script would be blank cannot spend it either. That is why
  `prependWeatherSafetyLead` stayed side-effect-free instead of being folded into the new helper — it has
  three call sites, two of which are blankness checks.
- **Trust is split by part, and the split is in the code comments.** Tamil solar month/day number and
  weekday are arithmetic over a published 2026-2027 sankranti table (`MONTH_STARTS`); the owner's own
  example falls out of it (Karthigai 1 = Tue 17 Nov 2026, so 10 Dec 2026 = Karthigai 24, Thursday). Paksha
  is a mean-synodic approximation, measured here against the almanac: one day late on the 9 Dec new moon,
  within hours of the 24 Dec full moon. Amavasai/pournami are **never computed** — only read from
  `LUNAR_DAYS`, where each entry carries its own `source` string, because two published 2026 almanacs
  disagree on whether the new moon was 8 or 9 December. A date absent from that table says nothing.
- **An unresolved disagreement, asked about rather than guessed.** The owner's example sentence says
  "10 டிசம்பர் ... தேய்பிறை", but 10 December 2026 is the day after the 9 December amavasai, i.e. the
  first day of வளர்பிறை (waxing) in the amanta convention this repo assumes. The app therefore says
  வளர்பிறை for that date. Either the example's phase word was illustrative rather than a claim about
  that specific day, or the owner reads paksha by the temple/panchangam sequence. Raised with him on
  10 December 2026; if he confirms the second reading, the fix is one line in `isWaxing`'s caller, not a
  rewrite. Do not "correct" the app to match the example sentence without his confirmation.
- **Extending it is a data edit.** `MONTH_STARTS` and `LUNAR_DAYS` are the only places to touch for 2028.
  A date outside both degrades to "இன்று 5 மே, ஞாயிறு" (Gregorian date + Tamil weekday) instead of
  inventing a month boundary.
- **Test and gate moves, same commit:** new `TamilDayPreambleTest` (6 cases) is pinned in
  `tools/verify_cleaner_regressions.py` (95 suites / 976 declarations), mirrored in
  `tools/verify_cleaner_next_update_source.py` and `tools/tests/test_liveguard_295_corrections.py`;
  `tools/tests/test_liveguard_news_voice.py` gained three assertions pinning the peek/commit rule and kept
  the original `if (spoken) markHeadlinesAnnounced(app, batch, tamil)` needle untouched.
  `tools/promote_verified_liveguard_297.py` still pins 940/92 on purpose — that is the evidence for the
  RELEASED 3.14 APK and is re-based at publish time, not now.
- **Not verified here:** no JDK/Gradle in this workspace, so `Ran 123 tests / OK` is the python gates only.
  CI is the first execution of `TamilDayPreambleTest`, and for spoken Tamil the owner's ear is the real
  acceptance test.

- **Correction, same day: `fce80e1` broke the build and it stayed broken through `b3d39a7`.** CI's
  published excerpt (`git show <ci-bot commit>:ci-build-failure.md`) shows `:cleaner:testDebugUnitTest`
  failing on `NewsDisasterPolicyTest.placeIsNamedAndItsSourceIsNeverAnnounced` and
  `cycloneHasNameReferencePlaceAndFieldSources` - both still required the qualifier that commit deleted.
  Fixed alongside `TamilDayPreamble.kt`'s adjacent-string-literal syntax error (legal in Java, not Kotlin).
  Two standing rules follow:
  1. Kotlin does not concatenate adjacent string literals. Always write the `+`.
  2. `python3 -m unittest discover -s tools/tests -p 'test_liveguard_*.py'` proves nothing about Kotlin.
     After editing `cleaner/src/**/*.kt`, fetch and read the newest `ci-build-failure.md` and treat a red
     `build` check as unfinished work. `cfade1a` built green; `fce80e1` did not - so "the python gates pass"
     is never a reason to call an Android change done.

### 10 December 2026 — wind disclaimer removed, and distances use whichever location is accurate

- **"remove the இது உள்ளூர் காற்றல்ல also"** — `OfficialCycloneBulletin.speech` no longer appends
  "; இது உள்ளூர் காற்றல்ல" / ", not local wind" in either language. His 9 December "remove that word
  everywhere" did reach this phrase, so my 10 December hesitation was overruled rather than answered. The
  sentence now carries the meaning by itself: it opens "புயல் நிலை:" / "Observed at", so the figure is
  plainly the storm's reported wind at its reported position. `OfficialCyclonePolicyTest`
  `englishAndTamilNeverClaimLocalWind` kept its original Tamil and English needles with the polarity
  flipped, so it proves absence instead of presence — the needles were copied from production, which is why
  nothing had to be retyped.
- **"For the location which is accurate tell that one"** — refines the standing line at the 234 bullet
  ("fresh optional phone GPS else explicitly saved home"): the fix must be fresh *and* accurate.
  `NewsDisasterUpdates.pickFix` ranks fresh device fixes by `accuracyM`, newest only as a tie-break, and
  rejects anything fuzzier than `REFERENCE_MAX_ACCURACY_M` (250 m). Before this, `maxByOrNull { it.time }`
  let a 900 m network fix from a minute ago beat a 20 m GPS fix from four minutes ago, and the announcement
  could name a town the phone was not in. The home widget had its own branch inside `prepare()` that forced
  the saved home town even when the news path used the phone; that branch is gone and both surfaces resolve
  one origin.
- **What did NOT change, and why it matters:** the saved home place is still the fallback whenever no fix
  qualifies, and a device fix is only used when a place name within 1.2 km confirms it. The bulletin speaks
  a town name, so the distance and the town must be the same point — an unnamed accurate fix would make the
  announcement say a distance from a place it cannot name.
- **Gates moved in the same commit:** `test_liveguard_293_corrections.py` used to pin
  `if (widgetOnly) WeatherAlertStore.savedPlace(c)` as proof that the widget path stayed independent; it now
  pins the unified `NewsDisasterUpdates.origin(c, now)` call, the presence of `pickFix`, and the ABSENCE of
  the old hard-wiring. `NewsDisasterUpdatesTest` gains four `pickFix` cases (41 → 45) — total 980
  declarations / 95 suites in `verify_cleaner_next_update_source.py` and
  `tools/tests/test_liveguard_295_corrections.py`.
- **Still unverified locally, as always:** no JDK here. `tools/verify_apps_localization.py` and the 123
  python gates pass, but the Kotlin only executes on CI — and `git fetch && git show <ci-bot
  commit>:ci-build-failure.md` is the only proof that `pickFix`, the flipped test polarity and the Tamil
  string surgery actually compiled.

### 10 December 2026 — refinement round: rain axis auto-scales, widget goes rain-only when there is no threat

Asked what "only the graph and widget need to refined" should mean, the owner chose **better scale for
light rain** (graph) and **storm rows only when relevant** (widget). Both are now in, and both reverse a
decision this file used to defend, so the reversals are named:

- **The rain axis is per-window, not fixed.** `RainChartPolicy.axisMax` snaps the axis top to the smallest
  of `AXIS_STEPS` (0.5, 1, 2.5, 5, 7.5, 10 mm/h) that contains the window's peak. Previously a 0.4 mm/h
  window filled 4% of the frame, i.e. the same flat line at the floor that `allDry` was introduced to stop
  drawing. Three limits, and they are the whole design: never above the old 10 mm/h cap (heavy rain still
  looks heavy and still earns the cap warning), an all-zero/NaN/empty window keeps the full axis rather
  than collapsing into a maximally-zoomed nothing, and **the axis value is printed** on all three renderers
  (`axisLabel` in words on the screen, a tick label in the widget and notification bitmaps) because a
  zoomed axis is only honest if the reader can see the zoom.
- **`fixedAbsoluteIntensityDoesNotMagnifyDrizzle` was renamed** to `fixedAxisStillMapsIntensityAbsolutely`
  and keeps its arithmetic: the absolute mapping still exists and the legends still quote it. That test
  used to argue that magnifying drizzle was wrong; the owner has decided the opposite for the chart, so do
  not restore the fixed axis "for comparability" without asking him again.
- **`heightFraction`/`clipped` no longer default their axis.** There are three renderers of this one chart
  (`ui/RainForecastChart`, `widget/RainWidgetImage`, `work/RainChartImage`) plus the widget's text summary.
  A default argument would have let two of them scale and two stay flat, which is the exact inconsistency
  the owner is looking at on his home screen.
- **Widget storm rows: present only when something threatens the saved place.**
  `DisasterWidgetCache.display` now returns `RAIN_ONLY` (an internal empty-string marker, named so the
  python gates pin the decision rather than a sentence) when the check **completed** and found nothing in
  range, and `CleanSweepWidget` skips the section instead of reserving a row for an empty TextView. The
  sentence "No matching GDACS reports in this check" is gone from the product. **What did not change:** every
  unclean state still names itself - no home set, fetch failed, news off, scope moved, stale, some feeds
  unavailable. That is where the December 2026 "silence must not read as safety" duty now lives, and
  `test_liveguard_293_corrections.py` / `test_liveguard_signal_followup.py` were moved to assert
  `RAIN_ONLY` plus the absence of the removed sentence.
- **Origin resolution is split on purpose, and a comment in `NewsDisasterUpdates.prepare` says why.** The
  spoken bulletin measures from `pickFix` - the most accurate fresh device fix (owner: "For the location
  which is accurate tell that one"). The widget keeps the saved home town, because
  `DisasterWidgetCache.save()` clears its whole cache when a bulletin origin is >1.2 km from home. A first
  attempt unified both and would have blanked his home widget every time he travels; that is reverted in
  `cbd1d31` and the 293 gate now pins both halves so neither drifts back.
- **Paksha question CLOSED, no code change.** Asked whether the day after the 9 December amavasai is
  வளர்பிறை or தேய்பிறை, the owner confirmed **வளர்பிறை** - the amanta reading the implementation
  already uses (fortnight begins the day after the new moon). His 9 December example sentence's phase word
  was therefore illustrative, not a claim about that date. Do not "match the example" by flipping
  `isWaxing`; the question is answered.
- **Counts moved with the code:** `NewsDisasterUpdatesTest` 41→45 (`pickFix`), `DisasterWidgetCacheTest`
  15→16 (rain-only + broken-states split), `RainChartPolicyTest` 7→11 (axis ladder, caps, labels) - totals
  981 declarations / 95 suites in `verify_cleaner_next_update_source.py` and
  `tools/tests/test_liveguard_295_corrections.py`.

## Live Guard — the Tamil calendar line is computed, not tabulated — 11 December 2026

Owner asked for the almanac content to come from the sky over the user's own place instead of dates typed
into the app: **"actually you can use the same data from that websites. it must be for that place."**
`data/Panchangam.kt` is new and `TamilDayPreamble.kt` no longer holds a single dated table.

- **Astronomy, not a table.** Meeus' low-precision solar theory (~0.01°), the principal terms of his ch.47
  lunar theory (~0.1°), Lahiri ayanamsa. New-moon instants land within **1–4 minutes** of the greatest-eclipse
  times of 8 Apr 2024, 12 Aug 2026 and 6 Feb 2027, and within a minute of the 14 Mar 2025 total lunar eclipse.
  Those are published facts, not almanac opinion, and `PanchangamTest` asserts them.
- **Both of the tables' failure modes are gone.** `MONTH_STARTS` stopped at 2027 and `LUNAR_DAYS` held two
  dates; past their end the line went stale, then silent, with nothing to show it had gone wrong. Every
  expected value in the tests was read from a printed almanac (or NASA), never from this code.
- **The Tamil day runs sunrise to sunrise, and that is the whole trick.** The Sun enters Dhanu (மார்கழி)
  at 00:37 IST on 17 December 2026 — before that morning's sunrise — so the printed almanac calls
  **16 December** Margazhi 1. A calendar-date comparison of the ingress says 17 and is wrong for four of the
  twelve months. `Panchangam.sunriseUtcMillis` is therefore part of the calendar, not decoration: all twelve
  2026-27 month starts reproduce exactly, including Karthigai 17 Nov–15 Dec and `கார்த்திகை 24` on
  10 December, the owner's own example.
- **Amavasai / pournami name the civil date the syzygy falls on, not the tithi at sunrise.** The 30th tithi
  runs out about **five minutes** before Chennai sunrise on 9 December 2026, so a tithi-at-sunrise rule is
  a coin toss that a truncated lunar series cannot call — and it prints 8 December while every Tamil almanac
  read so far prints 9. Naming the day of the instant gives 9 December 2026, 24 December 2026 (also
  `மார்கழி 9`, as the almanac has it), 8 January 2027, 24 November 2026, 8 April 2024, 12 August 2026
  and 6 February 2027 — seven independent dates, all matching.
- **The paksha and the named day can no longer contradict each other.** `isWaxing` compares the newest
  amavasai with the newest pournami instead of reading a mean-synodic moon age, so the fortnight is bounded
  by the same two instants that produce the spoken word அமாவாசை. The old mean model put the
  December 2026 new moon a day late and could have called the amavasai day itself வளர்பிறை.
- **The answer is read for the saved home place** (`placeFor`): its latitude/longitude decide sunrise, the
  device zone decides which civil date an instant falls on, and Chennai (+05:30) is only the fallback when
  nothing is saved yet. Kanyakumari, Chennai and Delhi agree on 16 December 2026 = மார்கழி 1, which is
  the expected result for places inside one zone; the mechanism is the same one that moves the answer for a
  place whose sunrise falls the other side of an ingress.
- **`LunarDay.source` became `LunarDay.detail`.** A table's provenance was an almanac's name; a computed
  day's provenance is the instant it was named for ("new moon at 06:14 local time on 2026-12-09"), so a
  day that looks wrong is re-checked against the sky instead of argued about.
- **Counts:** new suite `data.PanchangamTest` with 8 own-line cases, `data.TamilDayPreambleTest` stays at 6
  (rewritten for the place-aware API) — totals **989 declarations / 96 suites** in
  `verify_cleaner_regressions.py`, `verify_cleaner_next_update_source.py` and
  `tools/tests/test_liveguard_295_corrections.py`. `docs/crypto-posture-inventory.json` regenerated
  (707 → 708 Kotlin files). 123 python gates OK, localization PASS.
- **How this was verified without a Kotlin toolchain:** the arithmetic was prototyped in Python first, then
  the finished Kotlin was transcribed *back* into Python statement for statement — same loop bounds, same
  sunrise scan starting a day before the ingress — and the almanac assertions were run through that
  transcription. Two port bugs were caught that way (a forward-only sunrise scan that lost the after-midnight
  ingress, and a search window too short to bracket a synodic month). Still not proof of compilation:
  `build` on CI is the only Kotlin signal.
- **A sunrise is anchored to the local date that was asked for, not to a raw Meeus day number.** The first
  version returned the right clock time on the wrong day: `sunriseUtcMillis(CHENNAI, 2026-12-24)` gave
  2026-12-23 06:27 IST, because `n = floor(jd − 2451545.012 + lon/360)` is anchored to midnight at
  Greenwich and at east longitudes its first candidate is the previous evening's transit. `sunriseUtcMillis`
  now tries `n-1 … n+2` and returns the candidate whose local date matches; the per-candidate arithmetic
  lives in `sunriseForTransitDay` and is unchanged. **Keep the `localDateOf(candidate) == date` check** — it
  is the assertion the old code failed.
- **Why that bug survived the Python transcription:** the prototypes only ever printed `HH:mm`, and a Chennai
  sunrise is 06:27 on both 23 and 24 December. The twelve month starts were unmoved because `monthStart`
  scans four candidate sunrises and keeps the last at or before the ingress, so a uniformly-early sunrise
  landed inside that window and the scan answered the same day. **A wrong instant that cancels downstream is
  still wrong**: assert the date of a computed instant, not just its clock string, and re-run the dependent
  table when the routine underneath changes even if the immediate test numbers are unchanged.
- **Verified on CI, 9 December 2026:** `build` = success (`:cleaner:testDebugUnitTest`, 989 declarations) and
  `verify` = success (`tools/tests` + `verify_apps_localization`) on `d12b8dd`. An earlier `verify` failure on
  `8d367ef` was in the `radio` job's lint/assemble step, not in the python gates, and did not recur; its log
  blob had expired before it could be read, so treat it as self-clearing unless it comes back.
- **Sunrise spot-checks after the fix** (computed, compared with published times, all within a minute):
  Chennai 06:27 on 23 Dec, 06:27 on 24 Dec, 06:28 on 25 Dec, 05:43 on 21 Jun, 06:34 on 15 Jan, 05:56 on 14 Apr.
  Delhi 07:10, Kanyakumari 06:29, Dubai 07:01, Singapore 07:02, New York 07:17 for 24 December (within five
  minutes; Kanyakumari is the loosest of them).

### 13 December 2026 — SMS Guard 1.1.26 candidate: a received SMS is read aloud, on time

- **Owner report (five screenshots):** an ICICI Bank debit SMS stayed on the lock screen for nine minutes and
  was never read aloud; other messages were read aloud "a long time after". Voice on, quiet hours not active,
  downloaded voice (Valluvar/Lessac, medium) selected, MIUI phone. "Find and fix."
- **Causes, found by reading the code — no log from the phone exists, so these are inferred, not observed:**
  1. `SmsVoiceAnnouncer.speak()` only queued work on a background thread; the SMS broadcast then finished and
     the incoming-check wake lock was released. Nothing kept the CPU on or the process unfrozen while a
     downloaded voice was loaded and synthesised. Speech resumed whenever the app next ran.
  2. The 1.1.3 "screen on stops the voice" receiver also fired for the notification's own lock-screen wake,
     cancelling the announcement of the message that caused it. With a cold process the model load always
     outlasted that wake, which is why it was usually silent and only sometimes spoke.
  3. System TTS was given 2.5 s to bind; Stop did not cancel audio still being prepared; a clip whose play
     position never advanced blocked the single voice thread for ever.
- **Fix (candidate, session branch only):** wake lock plus a short `mediaPlayback` foreground service
  (`SmsAnnouncementService`, silent "Reading message aloud" notice with Stop, no message content) for exactly
  the length of an announcement; a 4 s grace so the notification's own screen wake is ignored
  (`AnnouncementStopPolicy`); cancellable sherpa playback with a bounded wait; 8 s for system TTS to start;
  and a "Recent voice announcements" list on the Controls screen that records time and outcome only.
- **Use `startService`, never `startForegroundService`, for that service.** The latter crashes the app if
  `startForeground` does not follow within seconds — including when the announcement ends first. An ordinary
  start is permitted during SMS delivery (default SMS app is temp-allow-listed) and may simply fail elsewhere.
- **This reverses the earlier "SMS Guard declares no foreground-service permission" position** and adds
  `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MEDIA_PLAYBACK` (no prompt). WorkManager's own foreground
  component stays removed. The owner has not yet been asked to accept the two permissions as such; say so
  plainly when reporting, and do not publish before the owner's phone test and explicit approval.
- **Not fixed, by choice:** a message arriving during a call is still dropped, not deferred; the quiet-hours
  morning read-out is started by an inexact alarm, for which Android may refuse the foreground notice.
- The emulator gate (`smsguard/tools/default-role-smoke.py`) now sends an SMS with the screen off, wakes the
  screen, and requires the announcement not to be cancelled and the worker to start within 5 s. The emulator
  has no sound device: it is not evidence that a speaker produced sound.
- **Published 13 December 2026** after the owner's phone test of the candidate ("Yes its working now you can
  publish everywhere"): release `sms-guard-v1.1.26`, `SMS-Guard-v1.1.26.apk`, 56,731,287 bytes, SHA-256
  `e5fc5b8ffe8d088d22fab5da0e99735abe4485f938fa7bfc3541899a42c98708`, run 49125460097 from marker commit `319ab4bf`. The owner tested run 49120313755's build
  (`b0ba853f…`); the published bytes are a separate build of the same app source. The owner's approval is
  taken as accepting the two permissions, which were named in the report they answered.
- **The tag `sms-guard-v1.1.26` points at `3ae6391` (1.1.25 source), not at the build commit.**
  `smsguard-release.yml` called `gh release create` with no `--target`, and GitHub then tags the default
  branch. It was published from the session branch, so the tag missed. Not moved (tags are never moved);
  recorded in the release note, CHANGELOG and digest ledger; the workflow now passes `--target "$GITHUB_SHA"`.
  **The same gap exists in `expensetracker-release.yml`, `vasanthi-release.yml`, `voicenotes-release.yml`
  and `publish-verified-2026-12-06-candidates.yml`** — fix each before publishing that app from a branch
  other than `main`. Never run **SMS Guard stable release** again for 1.1.26.

## Android TV Guard 1.5.9 candidate — data use on the pill (13–14 December 2026)

- **Request:** download/upload next to the internet-quality word (`500 MB ↓ 345 MB ↑`), today's and this
  month's totals kept in the app, month restarting on the 1st. Candidate only: version 1.5.9 / code 16,
  `publishedVersion` stays `1.5.7`. Notes for the owner: `docs/tvguard-1.5.10-candidate.md`.
- **Owner's TV test of the first build (1.5.8 / code 15, 14 December):** the pill reading worked
  (`31 KB ↓ 24 KB ↑` right of `good`), but "Where to find total usage there is no extra menu in settings".
  The totals were a 13sp grey line under the `Pill: …` row. **Lesson: on a TV, anything the owner is meant
  to find must be a card that takes focus, not a line of text.** 1.5.9 replaced the line with a
  **Data usage** card (first card in Tools while the pill is on, `tools-data-usage`) and a screen
  (`TvDataUsageView`, `ToolsSubView.DATA_USAGE`) with Today / This month × Download, Upload, Total.
  `TvRemoteFocusTest` now has **eight** cases; the new one is pinned in `tvguard-candidate.yml` and
  `signed_candidate_smoke.sh` like the other seven.
- **Source of the numbers is `TrafficStats` (whole TV, since boot), on purpose.** `NetworkStatsManager`
  would need the usage-access page, which many TV boxes lack. Consequences that must stay stated wherever
  the feature is described: local-network traffic is included; it is not the provider's figure.
- **All counting rules live in `network/DataUsage.kt` (`DataUsageRules.advance`), free of Android classes,
  and `DataUsageRulesTest` has one case per rule.** Do not "simplify" these three:
  1. a reading dated before `EARLIEST_PLAUSIBLE_MS` (1 Dec 2026) is ignored — TV boxes without a clock
     battery boot in 1970 and would otherwise wipe the month at every power-on;
  2. a counter that got smaller is **not** proof of a restart (interfaces drop out of the total); only a
     changed `Settings.Global.BOOT_COUNT` or uptime going backwards is. Treating a drop as a restart adds
     everything since boot a second time;
  3. an amount that cannot be placed in a day or month is left out, never estimated.
- **The data-use cell has no switch of its own.** The strip is one switch (`STATUS_OVERLAY`); the
  per-reading switches were removed at the owner's request and must not come back.
- **Pill cell widths are `cellWeight(key)` in `StatusOverlayService.kt`**, proportional to each cell's
  longest text. `OverlayRenderTest` lays out the real views; change a weight or a text and run it.
- **CI repair made in the same change:** `tvguard-candidate.yml`'s signed job depended on three artifacts
  of earlier runs. The differently-signed debug APK (run 42930753694) had already expired and the 1.5.4 /
  1.5.5 candidates expire on 30 December 2026. The job now builds and re-signs the differently-signed APK
  itself and updates from the public 1.5.3 and 1.5.7 **release assets**, which do not expire. When a new
  version is published, add its release asset there; never depend on a run artifact again.
- Publishing TV Guard still goes through `tools/publish_approved_tv_candidates.py`, which is pinned to
  1.5.7. It was not touched. Do not publish 1.5.9 before the owner has tested the candidate on the TV.

## Android TV Guard 1.5.10 candidate — the browser remote (14 December 2026)

- **Request:** "the tv remote on browser … installed another tv ut shows same my tv applications it need
  to read from that tv and show also need touch pad plus power off restart button", then "Inspect fully
  make it perfect". Candidate only: 1.5.10 / code 17, `publishedVersion` stays `1.5.7`. Owner notes:
  `docs/tvguard-1.5.10-candidate.md`.
- **Cause:** the remote card had four hard-coded app buttons and `launchAppByName` mapped them to fixed
  package lists. **Never put a package name of a particular app into the hub again**
  (`HubRemoteTest.theAppListIsWhateverThisTvHasAndNothingElse` checks the page, script and server).
- **Where things are.** The remote page is three files in `tvguard/app/src/main/assets/hub/`
  (`remote.html`, `remote.css`, `remote.js`), placed into the dashboard by `LocalWebTransferServer`.
  Every rule that needs no Android is in `web/HubRemote.kt` (commands, limits, origin check, page text).
  `web/HubShell.kt` runs a command by root, then Shizuku. `web/PointerOverlay.kt` draws the pointer.
- **The script is tested by `tvguard/tools/hub_remote_test.js`** (run by `test_hub_remote_js.py`, by the
  push job and the signed job). No compiler runs that script: change it and run
  `node tvguard/tools/hub_remote_test.js`. The count ("20 of 20" from 1.5.11) is pinned in the Python wrapper.
- **Rules that must stay:**
  1. every route that changes the TV is in `HubRemote.POST_ONLY` and is refused as GET (405);
  2. a non-GET request whose `Origin` is not the hub's own address is refused (403);
  3. `HubFeatures.allows` closes everything under `/api/` unless the remote switch is on;
  4. replies carry a fixed reason word (`HubRemote.reply`), never browser text;
  5. only apps the page listed (`listedApps`, the launcher list without hidden apps) can be opened or
     have an icon served;
  6. an app launch is reported as done only if Android will really do it
     (`HubRemote.canStartActivities`): from Android 10 a background start is dropped **without an error**.
- **Shizuku is now used by the remote**, not only by the read-only diagnostics screen. The published
  store text, website and `shizuku_*` strings describe Shizuku as read-only diagnostics; extend them when
  this is published. If the owner does not want it, remove `HubShell.viaShizuku`.
- **Never send `/api/power?action=restart` or `off` in an emulator test**; it ends the job. The tests use
  an unknown word (400), GET (405) and a foreign Origin (403) instead.
- `tvguard-shizuku-integration.yml` only triggers on another session's branch; dispatch it by hand
  (`gh workflow run tvguard-shizuku-integration.yml --ref <branch>`). Its test now also runs the remote's
  key, click and app-launch commands through real Shizuku.
- Real-Shizuku emulator run for this change: 49224246851 (success). Signed candidate: run 49225817824 on
  `59c3b81`, APK SHA-256 `86abb798d7170e6e4c94fb4a314f0e3d0fa8111db696b91c6543e165d64d3e74`.
- **Not tried on any real TV:** restart, power off, the pointer, Shizuku for the remote, touch-pad feel.

### TV Guard 1.5.10 published (14 December 2026)

- The owner installed the candidate on one TV box (RockChip, Android 14) and wrote "Its working you can
  publish everywhere now". Published as `tvguard-v1.5.10`: `Android-TV-Guard-v1.5.10.apk`, 11,932,404
  bytes, SHA-256 `86abb798d7170e6e4c94fb4a314f0e3d0fa8111db696b91c6543e165d64d3e74`, release 481291328,
  published 2026-12-14T08:14:18Z. The same file as the candidate; nothing was rebuilt.
- **How it was done, in this order** (repeat it for the next TV Guard version):
  1. PR #302 moved the `tvguard` pin in `tools/publish_approved_tv_candidates.py` to the tested run, added
     `docs/tvguard-v1.5.10-publication-authorization.json` and `releases/tvguard-v1.5.10.md`. Merge with
     a **merge commit**, never squash: the publisher requires the source commit to be an ancestor of `main`.
  2. `gh workflow run publish-approved-tv-candidates.yml --ref main -f app=tvguard -f publish_release=false`
     (run 49241760624, verification only).
  3. `git tag tvguard-v1.5.10 <source commit>` and `git push origin refs/tags/tvguard-v1.5.10`. The
     workflow cannot create the tag; it only accepts one that points at the pinned source.
  4. The same dispatch with `publish_release=true` (run 49242125292). **Never run it again for this tag.**
  5. Only then the website, `site/catalog-v2…v8.json`, `pages.yml`, `site/release-dates.json`,
     `publishedVersion` in both `SisterApps.kt`, README, CHANGELOG and the digest ledger, with the size
     and date read from the release. The TV Guard card and table row move to the top of the page
     (newest first is tested). `site/catalog.json` only gets the same `updated` date; the Store's bundled
     `tamilanstore/src/main/assets/catalog.json` stays frozen.
- The publisher's pin now has `physical_device_test` per app, and the authorization file must describe
  the test when it is true. Do not set it to true for a candidate nobody installed.
- **Left for the next version** (changing them would have changed the tested file); **all three are in the 1.5.11 candidate, see the next section**:
  1. in-app `shizuku_subtitle` and `shizuku_ready` (English and Tamil) still say read-only diagnostics;
     website, store text and release notes already say the remote uses Shizuku;
  2. on the owner's phone the remote page was wider than the screen (sideways scrolling);
  3. the Sleep/Wake button's icon showed as an empty box on the owner's phone.
- Not reported by the owner either way: Power off, a second TV, Shizuku on a real TV.

### TV Guard 1.5.11 candidate — the hub page on a phone (14 December 2026)

- Version 1.5.11 / code 18. **Published on 15 December 2026 (section "TV Guard 1.5.11 published" below).** Notes and measurements: `docs/tvguard-1.5.11-candidate.md`.
- **The "page wider than the phone" was the browser's "Desktop site" mode**, which lays every page out about 980 px wide whatever the page asks for. Rebuilt and measured in headless Chromium: at 980 px the page has 2 / 3 / 8 columns and draws 12 px text at 4.8 px, which is the owner's screenshot; at 393 px it was already one column. Not seen: the setting itself on the owner's phone.
- `assets/hub/fit.js` (in the page head, always, also when the remote is off) enlarges the page by `page width / screen width` when the screen is under 600 px and the page is more than 1.3 times wider. `window.hubFit` is that factor; `remote.js` divides finger travel by it (`finger()`).
- **Do not put a `@media (max-width …)` rule into the hub page or `remote.css`.** In that mode the browser answers 980 px. Columns use `repeat(auto-fit, minmax(min(Npx, 100%), 1fr))`; the file tables use a container query on the card. `HubPageFitsAPhoneTest` in `tvguard/tools/test_hub_remote_js.py` holds this.
- A file name without spaces made the page 1026 px wide on a 393 px phone; names break now.
- **Do not use U+23FB, U+23FC, U+2B58 or similar signs on a button**: the owner's phone drew an empty box. Sleep / Wake and Power off carry an inline SVG (`.rc-icon`). Tested in `hub_remote_test.js`.
- `shizuku_subtitle`, `shizuku_ready`, `shizuku_disabled` (English, Tamil) say that the browser remote also uses Shizuku. The card subtitle must stay short: `TvActionCard` is 92 dp high.
- The signed-candidate job now updates from the public 1.5.10 file (size and SHA-256 pinned) instead of 1.5.7, and from 1.5.3.
- **Signed candidate:** run [49325010316](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49325010316) on `dd304483` (10 minutes): artifact `tvguard-1.5.11-stable-signed-tested-candidate` (id 16775416221, kept until 13 January 2027), APK SHA-256 `b4eae3764081c892c3b57c87a84f4a7fb46a81ccc006c5846a140cb126b72672`. 120 release unit tests; on the emulator a differently signed copy was refused, the synthetic old version and the public 1.5.3 and 1.5.10 files were updated in place with their data kept, eight TV focus tests passed. The push build on the same commit (49324977520) passed. Tried by the owner on 15 December 2026 (below).
- **How the page was measured** (nothing of it is in the repository): `@sparticuz/chromium` and `puppeteer-core` from npm run in the sandbox once the libraries from the package's `al2023.tar.br` are on `LD_LIBRARY_PATH`; the page is rebuilt from the `append(…)` lines of `LocalWebTransferServer.kt`; `Emulation.setDeviceMetricsOverride` with `width: 980, screenWidth: 393, mobile: true` stands in for the desktop mode.
- **Owner's test and approval, 15 December 2026.** A first set of screenshots was of 1.5.10 (the website's file; told apart by the empty box before Sleep / Wake, the old Shizuku sentences and the file name in the TV's Download list). **Ask for the About screen with every TV test**: it shows the version. The second set is of the candidate (About: "Version 1.5.11"): page in one column, heading on one line, drawn icons, file list as blocks, new Shizuku texts. The owner wrote "I two times switched desktop and mobile mode on brave everything is fine you can publish now". Seen and left: "Sleep / Wake" breaks onto two lines in its button. Not reported: touch pad with the enlarged page, Restart / Power off in this version, another browser. Full account: `docs/tvguard-1.5.11-candidate.md`, section "The owner's test".
- `tools/publish_approved_tv_candidates.py` is pinned to 1.5.11 since 15 December 2026 (run 49325010316, source `dd304483`, artifact 16775416221 with archive SHA-256 `8060fa9d5eee7f6febb4c81e9935483c13d20e571c797bd673a1ce25eac9aed1`); authorization `docs/tvguard-v1.5.11-publication-authorization.json`, notes `releases/tvguard-v1.5.11.md`. Publication follows the order written under "TV Guard 1.5.10 published".


### TV Guard 1.5.11 published (15 December 2026)

- Published as `tvguard-v1.5.11`: `Android-TV-Guard-v1.5.11.apk`, 11,950,971 bytes, SHA-256 `b4eae3764081c892c3b57c87a84f4a7fb46a81ccc006c5846a140cb126b72672` (GitHub's asset digest agrees), release 482521709, asset 882605343, published 2026-12-15T01:07:17Z. The same file as the candidate of run 49325010316; nothing was rebuilt. The tag points at the source commit `dd304483`.
- Order followed (the one written under "TV Guard 1.5.10 published"): PR #310 (pin, authorization, release notes; merge commit `48c28bb7`) → verification-only run 49435231891 → tag pushed by hand → publication run 49435334595 (dispatched once) → website and records.
- Public places changed with it: `site/index.html` (card and table row first on the page), `site/tv-guard-guide.html`, `site/catalog-v2.json`–`v8.json`, `site/release-dates.json`, the Pages mirror tuple in `.github/workflows/pages.yml`, both `SisterApps.kt`, `README.md`, `tvguard/README.md`, `docs/published-release-digests.md`, fastlane changelog `18.txt` (English, Tamil). `tamilanstore/src/main/assets/catalog.json` is frozen and was not touched.
- **What the owner's test covers:** one TV box (RockChip, Android 14) and Brave on one phone; version 1.5.11 on the About screen; the page in one readable column; drawn icons; file list as blocks; the new Shizuku texts; the owner's sentence that mobile and Desktop site mode are both fine.
- **Open, for the next TV Guard version:** "Sleep / Wake" breaks onto two lines in its button on the owner's phone. Not reported for 1.5.11: touch pad and mouse pointer in the enlarged page, Sleep / Wake, Restart and Power off pressed, Tamil texts, another phone or browser, a second TV. The installed file's hash was not read back.
- **Seen in the owner's screenshots and not looked into (no decision from the owner yet):** RAM Boost answered "Available memory changed by 0 MB"; Hardware Truth shows "Possible storage mismatch: /data reports 34.36 GB, while candidate /sys/block/mmcblk0/size reports 15.76 GB".
- The next TV Guard candidate must update in place from public 1.5.11 as well: add it to the baselines of `.github/workflows/tvguard-candidate.yml` in that round.

### Smart File Manager — new app (owner request, 15 December 2026)

- The owner asked for a file manager named "Smart File manager" and chose, in answers of the same
  day: free, open source, no advertising, no account; phone first; version 1 = folders, tabs,
  background copy/move/delete, recycle bin, search, home with categories, bookmarks, memory card
  and USB, ZIP/7z/TAR, checksums and Wi-Fi transfer to a computer browser.
- It is `filemanager/app/` (module `:filemanager`, package `com.universalrp.smartfiles`, commit
  marker `[filemanager-…-only]`). The record is `docs/smart-file-manager.md`.
- **0.5 is published on GitHub and listed on the website (15 December 2026); Tamilan Store 0.27
  carries it in its list and is published too (`tamilan-store-v0.27`, run 49513230357; never
  dispatch `new-apps-public-release.yml` with `publish=true` for 0.27 again).** The website and Store round is recorded in
  `docs/smart-file-manager.md` ("The website and the Tamilan Store"). Until 0.5 it was a
  candidate only.
- Until 0.3 it never requested `REQUEST_INSTALL_PACKAGES`. **The owner reversed that on
  15 December 2026** ("no apk install function it must needed"; asked again, he chose "add the
  permission, show an Install button", after being told that Play Protect blocked Elderly
  Launcher and Podcast Player while they carried it, cause never proven). 0.4 had "Install",
  which handed the file to Android's own installer. **Play Protect then blocked 0.4, and 0.5
  took the permission and the button out again** (see the 0.5 entry below). It must never
  install by itself, silently, or as its own updater. The workflow fails when the release file carries a permission that is not in the table
  in `docs/smart-file-manager.md`.
- The Wi-Fi address the phone shows is plain HTTP. The warning on the phone before the start
  button, and the guide topic that repeats it, must stay as long as that is true.
- 0.2 (owner's test of 0.1 on a phone and a TV box, 15 December 2026): language and colours are
  chosen in Settings (default: white by day, dark 19:00–06:00), Extract is the first action and
  works with one tap, `WAKE_LOCK` was added for copies and Wi-Fi transfer with the screen off.
  The phone's Wi-Fi page did not open in the owner's TV browser and **the cause is not known**;
  the Wi-Fi screen now says whether another device reached the phone.
- 0.3 (owner's pictures of 0.2, 15 December 2026, "The https auto fill problem"): the cause on
  the owner's TV is that its browser uses https for the typed address. The server now answers
  https on the same port with a self-signed certificate made at every start
  (`core/SelfSigned.kt`, `core/TlsChannel.kt`); the browser shows a certificate warning that the
  person has to accept. This is encryption without verification: never describe it as secure,
  never drop the plain-HTTP warning because of it, and never add a trust-all client or an
  outgoing use to those two files (`tools/crypto_posture_inventory.py` lists them under
  `inbound_tls_server` and its tests fail on a third file). The owner's TV browser is TV Bro,
  which puts `https` in front of every typed address; by its source its WebView engine offers
  "Details" → "Continue. I understand the risk" at the warning and its GeckoView engine offers
  no way on. That was read, not run, and the owner has **not yet reported** a try of 0.3 on the
  TV; ask for that result before building further on it.
- 0.4 (owner's try of 0.3 with TV Bro, and his removal of CX File Explorer from the TV,
  15 December 2026): a "Download" button per file on the Wi-Fi page with ten-minute download
  tickets (`/api/ticket`, `/dl?ticket=`; in TV Bro over https the downloaded file travels
  plain, and the page says so); "Install" for app files; built-in picture viewer, audio player
  and text editor (`Viewers.kt`, `core/TextFiles.kt`); the four tools inside the home grid;
  the scroll place and the remote's cursor come back after a return (`returnFocus` in `Ui.kt`);
  a television launcher entry; and a file chooser for other apps (`PickActivity.kt`), which
  answers "open a document" only on a device where nothing else does (`Picker.kt`). The
  owner's PulseEQ playlist on the TV held addresses of CX File Explorer and cannot play again;
  he has to add the songs again. **None of 0.4 was tried on his TV or in TV Bro**; ask for
  that result first. PulseEQ was not changed.
- **0.5 (15 December 2026): Play Protect blocked 0.4 on the owner's phone** ("Harmful app
  blocked", only "OK"; the first installation had passed without a warning). He had written
  "you can publish everywhere"; nothing was published, and asked what to do he chose a test
  build without the install permission. 0.5 does not request `REQUEST_INSTALL_PACKAGES`, has
  "Open with another app" instead of "Install" (Android's installer is left out of that list),
  and shows three links in About (he crossed out the DailyVault download and the legacy
  mirror; the filter is in this app only). **Do not publish until he reports that Play Protect
  accepts 0.5 on the phone.** Do not put the permission back without a new decision by him and
  a way past Play Protect. If 0.5 is blocked too, ask him to open the 0.3 file again before
  changing anything else. APK install on his TV stays open (appeal to Google, or a separate
  file for his TV only: his decision). When it is published he has offered screenshots: ask
  him for them then.
- **0.5 accepted by Play Protect and approved for publication (15 December 2026).** On the
  owner's phone Play Protect scanned 0.5 and showed "This app looks safe"; he wrote "All ok …
  you can publish now everywhere … use this wanted screenshot for website and tamilan
  application store". Published as `smart-file-manager-v0.5` with the `filemanager` pin of
  `tools/publish_approved_tv_candidates.py` (same file as candidate run 49496818187; the
  publisher refuses `REQUEST_INSTALL_PACKAGES`); order as for TV Guard. **Done: release
  482924454, published 2026-12-15T09:01:35Z, 8,845,770 bytes, SHA-256 `c3039848…424aa6`
  (publication run 49503219285; never dispatch `filemanager` for this tag again). The website
  listing and Tamilan Store 0.27 followed the same day on his words "you can publish website and
  new application store build and publish it".** **He also reported that
  "Open with another app" only showed the inside of the APK** (it went to CX File Explorer,
  which shows a handed app file as an archive). Next version: correct or remove that button and
  its sentence, and ask him about installation through Shizuku; he needs APK install on the
  TV. **Done in 0.7 (published 15 December 2026, release 483222628, publication run
  49544231025, SHA-256 `c0f7e652…310650`; never dispatch `filemanager` for this tag again):**
  the sentence is corrected, and the Wi-Fi transfer address is sent by message as a link of
  the website page `site/wifi.html` (keep that page and its address rule in step with
  `core/WifiInvite.kt`; published apps depend on it). Shizuku: he answered "Leave 3 now", so
  it stays out until he asks. 0.6 was a candidate only. **0.8 / code 8 is published (15 December 2026, release 483399824, publication run
  49568917511, PR #330; never dispatch `filemanager` for this tag again; the owner installed
  the candidate on his phone and wrote "All perfect you can publish both everywhere"):** the ticked row is kept in view above the actions, every action says
  "done" (`Tone`, `doneText`, `tellFinished`), the Wi-Fi page explains the hotspot and "Share"
  for a device without a common network, and a video player (`VideoScreen.kt`, platform
  `MediaPlayer`, no new permission) is built in. An FTP server and a transfer over the internet
  were asked about and not built; the reasons are in `docs/smart-file-manager.md`. The
  workflow's update test starts from the published 0.7. Candidate run 49552119628 (commit
  `ed69a5c3`, SHA-256 `abe42851…812f79`, 8,878,538 bytes): 111 unit tests and 25 emulator tests
  passed. On his phone the owner showed the ticked rows, the "done" line and the Wi-Fi page; the
  video player and the hotspot way were not reported from a real device. The next version is
  0.9 / code 9; the workflow's update test still starts from the published 0.7 and may be
  moved to 0.8 then. A new app id is refused by `LiveCatalog.validate` of an older Store, so each new app
  needs a new feed (`catalog-v9.json` for this one) and a new Store version; `write_catalogs`
  pins the counts (20 for v9, 19 for v8). His pictures of 0.5 show his own file counts, the
  phone's home address and a transfer code; he wrote that nothing in them needs hiding, and six
  are on the website and in the Store.
- **Animal Sounds 0.23 / code 23 is published (15 December 2026, release 483418254,
  publication run 49571581863 of `publish-approved-tv-candidates.yml -f app=animalvoice`, pin
  in PR #332; never dispatch `animalvoice` for this tag again; the owner installed the
  candidate on his phone and wrote "All perfect you can publish both everywhere").** The owner reported its update notice as silent. Cause: 0.21 and 0.22 ask
  `catalog-v2.json`, which does not name `animalvoice`, so the "exactly one entry" check fails
  and a failed check shows nothing. `updateFeedFor` now sends `animalvoice` and `filemanager`
  to `catalog-v9.json`; `tools/tests/test_store_live_catalog.py` fails for any app whose
  notice reads a feed that does not name it, and repeats every check of
  `websiteReleaseVersion` on the feed in the repository. An installed 0.21 or 0.22 can never
  announce an update; those users install 0.23 once by hand. Workflow
  `.github/workflows/animalvoice-candidate.yml` (marker `[animalvoice-023-only]`; counts 26
  unit and 17 emulator tests are exact; the emulator part reads the live feed, so it needs
  the network; update test from the published 0.22). `DailyWebsiteUpdateNotice.kt` is compiled
  into Animal Sounds, DailyVault, Smart File Manager and Secret Message: the other three get
  the same text at their next build and behave as before. Candidate run 49556626299 (commit
  `304ad825`, SHA-256 `a253d85d…6c86e6`, 52,813,729 bytes) passed. The notice card itself has not been seen
  anywhere; it can first appear when 0.24 is published, so look for it then. The feeds
  `catalog-v4.json` to `catalog-v9.json` name 0.23 (edited by hand; the Store's bundled list
  still names 0.22 and changes with the next Store version). The next version is 0.24 / code
  24; move the workflow's update test from 0.22 to 0.23 then.
- Left for later versions, each needing an owner decision first: `Android/data` through Shizuku,
  storage analysis and clean-up tools, a list of installed apps, a PDF viewer,
  answering "choose a folder" for other apps (a documents provider), network drives, cloud
  storage, RAR, archive passwords.

### TV Guard — owner instruction for the next build (15 December 2026)

- The owner wrote on 15 December 2026: "We will investigate on next build store the instruction the boost not working, the storage details also". **Both belong to the next TV Guard version (after 1.5.11). Do not start a TV Guard build for them on their own; take them up when the owner opens the next TV Guard round, and say so at its start.**
- **1. RAM Boost "not working".** Evidence: on the owner's TV box (RockChip SYNOVO, Android 14, TV Guard 1.5.11) RAM Boost answered "Available memory changed by 0 MB". Not investigated. Start at `tvguard/app/src/main/java/com/universalrp/tvguard/memory/MemoryTrimmer.kt` and `RunningAppsManager.kt`. Questions to settle before changing anything: what the boost actually asks Android to do without root or Shizuku (an ordinary app may only ask for cached background processes of other apps to be ended, and Android may end none); whether it uses root or Shizuku when one is available (the owner's TV shows Shizuku connected); how and when "available memory" is measured before and after; whether 0 MB is the true result or a measuring fault. If Android really frees nothing, the screen must say that plainly instead of looking broken. Do not promise a speed-up the app cannot produce.
- **2. Storage details.** Evidence: Hardware Truth showed a red box "Possible storage mismatch: /data reports 34.36 GB, while candidate /sys/block/mmcblk0/size reports 15.76 GB" on the same TV. Not investigated. Start at `tvguard/app/src/main/java/com/universalrp/tvguard/hardware/HardwareAuditor.kt` (string `storage_issue_mismatch`). Questions: which block device really backs `/data` on this box (another device than `mmcblk0`, for example a second eMMC, an SD card or a USB disk adopted as internal storage); whether `/data` is 34.36 GB of real space or a firmware that reports more than the chip holds (the case this check exists for); what the status strip and the storage screens show for the same TV. Ask the owner what capacity the box was sold with, and for a screenshot of Android Settings → Storage. The answer decides whether the warning is right (then keep it and explain it better) or a false alarm (then correct the choice of device).
- Both need the owner's TV: the emulator cannot reproduce either. Ask for the About screen with every test picture (it shows the version).
