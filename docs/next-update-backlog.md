# Queued Next-Update Items

## Completed in Live Guard `2.61` (`versionCode = 66` — Device & Play Protect Verified on 22 October 2026)

- [x] **Live Guard Home-Screen Widget — 4th `காட்சி` (`View`) Mode (`மழை & புயல்` / `Rain & storm`), Dedicated `CleanSweepWeatherWidget` `2×2` Preset, Urgent Storm Brief Line Across All Views, and Smart `Open` (`திற`) Deep-Link Navigation** (`CompactWidgetPolicy.kt`, `CleanSweepWidget.kt`, `WeatherAlertStore.kt`, `MainActivity.kt`, `CompactWidgetPolicyTest.kt`).
- [x] **Google Search Console Dual Verification (`HTML tag` + `site/google07eb97f28234915c.html`)** deployed inside `site/`.

## Minor Polish Spotted During `2.61` Screenshot Review (Bundle into Next Future Code Update)

- [x] **Decode numeric HTML/XML character entities (`&#x1f537;`, `&#8217;`, etc.) in RSS news headlines (`NewsPolicy.kt`)** so external news feeds containing hex/decimal HTML entities render real Unicode symbols (`🔷`, `’`) cleanly on the Home news banner.
  - **Already implemented before this queue entry went stale** — `NewsPolicy.decodeEntities` (`cleaner/src/main/java/com/universalrp/cleansweep/data/NewsPolicy.kt:106`) handles decimal, hexadecimal and named references, is applied in both `cleanTitle` (line 130) and `feedDescription` (line 164), and was covered by `NewsPolicyTest.decodeEntitiesHandlesMixedReferencesDirectly` and `rssDoubleEncodedEntitiesDecodeToReadableHeadlines`.
  - **One real gap found while verifying it, now fixed (8 December 2026):** the pattern accepted only lower-case `&#x…;` while the decoder had an upper-case `#X` branch, so `&#X1F537;` — a legal numeric reference — reached the banner undecoded and that branch was unreachable. `ENTITY_PATTERN` now accepts `[xX]`.
  - Tests added and executed on CI (run 48063324383 attempt 2; the “Verify required CleanSweep regression suites” step parses the real JUnit XML and fails on any failure, error, skip or count mismatch, and it passed at the new count of 26): astral-plane decimal/hex/upper-case decoding, one reference reaching a parsed headline, unrepresentable references (`&#xD800;`, `&#x110000;`, `&#0;`, malformed, unknown names) left byte-for-byte untouched, and single-pass decoding so `&amp;#8217;` stays escaped instead of collapsing.
  - The regression-count pins were moved in the same commit, as the gate requires: `EXPECTED` entry for
    `NewsPolicyTest` 22 → 26 in `tools/verify_cleaner_regressions.py`, the total 966 → 970 in
    `tools/verify_cleaner_next_update_source.py`, and the matching assertion in
    `tools/tests/test_liveguard_295_corrections.py`. Those three are the whole enforcement chain that
    exists: the `EXPECTED` table, the `require(sum == 970 and len == 94)` in
    `tools/verify_cleaner_next_update_source.py`, and that one test assertion. Nothing else compares
    them, so they can only be moved together — which is worth knowing before the next suite is added.
    `len(EXPECTED)` stays 94 because the fix added cases to an existing suite, not a new one.
    (`test_liveguard_294_serving_signal.py` and `test_liveguard_300_publication_boundary.py` read the
    same table for their own historical pins and were checked unchanged.)
  - **Status: source change only.** `versionName`/`versionCode` stay `3.14`/`119` deliberately — shipping this needs a Live Guard 3.15 candidate, the owner's phone test, and the usual pins. It is not published and not on any phone. No CHANGELOG entry, because nothing was published.

## Queued 8 December 2026 from the AI-news screening — inventory is now a CI gate

`tools/crypto_posture_inventory.py` generates `docs/crypto-posture-inventory.json` from the tree, and
`tools/tests/test_crypto_posture_inventory.py` pins it in CI (the whole-suite step in `build-apk.yml`).
The document therefore cannot drift into describing an older repository. Context and reasoning:
[docs/investigations/2026-12-08-ai-news-screening.md](investigations/2026-12-08-ai-news-screening.md).

- [ ] **Decide the TLS key-exchange posture (owner).** Recorded facts: no module depends on Conscrypt; no
      production Kotlin file mentions `SSLContext`, `ConnectionSpec`, `namedGroups`, `ProviderInstaller` or
      a trust manager; OkHttp is a single `4.12.0` pin; the `minSdk` floor is 26, so Android 8.0/8.1 devices
      receive no Mainline TLS updates at all. Options: state classical-only honestly in `SECURITY.md`
      (which currently never mentions TLS), bundle `conscrypt-android` behind a *scoped* provider for the
      long-life paths only, or wait for the platform flag. Never `Security.insertProviderAt` — it breaks
      AndroidKeyStore-backed keys, and Play Services' `ProviderInstaller` can displace a bundled provider.
      The harness now exists — `python3 tools/probe_tls_key_exchange.py` on a machine with OpenSSL 3.5+
      on a normal network — but it has never produced a usable reading, because every machine available
      here rejects the hybrid group. It records `usable_as_posture: false` rather than a number, by
      design; see `docs/investigations/2026-12-08-ai-news-screening.md`.
- [x] **`TomOrrowLink.OFFICIAL_PAGE` points at `https://www.tom-orrow.io/` — resolved 8 December 2026,
      the constant was already right.** Checked live: `www.tom-orrow.io` is Tomorrow.io's own campaign
      domain — the page title is "Tom Orrow — The man who knows the weather | Tomorrow.io", it links
      "Born and raised at Tomorrow.io" to `https://www.tomorrow.io/`, it links the company's own Facebook
      and LinkedIn, and the owner's screenshot shows the same creative inside the vendor's own app package
      `co.climacell.climacell`. "Tom Orrow" is the brand reading *tomorrow* as a person's name, so the
      hyphen is intentional. It now sits in `OFFICIAL_PAGE_HOSTS` with a `OFFICIAL_PAGE_HOST_PROOF` entry,
      and `OFFICIAL_PAGE_KNOWN_EXCEPTIONS` is empty by design.
      Two corrections to how this item was first written: it was **not** a lookalike, and it **was**
      covered by a test — `tools/tests/test_liveguard_rain_shortcut.py` asserts this exact URL; the
      original grep only looked at `WeatherUpgradeAndBannerTest`.
      The gate got stricter rather than quieter: `official_page_allow_list_is_fully_proved` now fails if
      any allowed host is not the vendor's own registrable domain **and** has no recorded proof, so
      widening the vendor set without evidence is what goes red. It caught its own first abuse — the bare
      apex `tom-orrow.io`, which nobody fetched, is therefore not allowed. No app source changed.
- [ ] **11 sensitive-tier endpoints are described nowhere in `PRIVACY.md` (owner wording).** Including
      `api.duckduckgo.com`/`html.duckduckgo.com` — Live Guard's web lookup sends the user's question text —
      and `api.bigdatacloud.net`/`nominatim.openstreetmap.org` — reverse geocoding sends coordinates.
      The comparison accepts provider names as well as hostnames, so hosts disclosed as "MalwareBazaar",
      "Open-Meteo" or "the selected TTS provider" are already counted as described and excluded from the
      list. Shrinking the list is always allowed; growing it is a decision.
- [ ] **Take the two TLS measurements the inventory deliberately does not guess.** (1) Run
      `tools/probe_tls_key_exchange.py` from a normal network on a machine with OpenSSL 3.5+ and keep the
      resulting `tls-key-exchange-probe.json` only if `usable_as_posture` is true — server-side
      capability, which says what a host *would* negotiate. (2) The question that actually matters is
      device-side, and no OpenSSL run answers it: capture the negotiated group from a phone (e.g. a
      TLS-terminating lab server the owner's device connects to, or `adb` + a proxy the owner controls)
      for one long-life path. `docs/crypto-posture-inventory.json` records no negotiated-group fact and
      `test_tls_key_exchange_probe.py` fails if it ever starts reading the probe or if a workflow begins
      running it, so neither measurement can quietly become a recorded posture claim.
- [ ] **CI reliability: two measured problems, both owner-decision (8 December 2026 numbers).**
      (a) **`build-apk` cannot tell its branches apart.** Of 55 `Build APK` runs today: 30 green, 17
      cancelled, 6 failed. **Every one of the 17 cancellations was on an `arena/*` branch — 8 on
      `9be5e4ce`, 8 on `d64b1cd7`, 1 on `5b116b6e` — and none was on `main`.** Cause: `build-apk.yml`
      declares `concurrency: { group: build-apk, cancel-in-progress: false }`, one global group, while
      every other substantive workflow in the repo scopes its group by `${{ github.ref }}`. With three
      sessions pushing in parallel, a queued run is superseded by any push on any branch, so a commit
      can sit with no full green run and nothing looks red on its own branch. Fix is one line
      (`group: build-apk-${{ github.ref }}`); it raises concurrent runner usage, which is why it is
      asked rather than done.
      (b) **`:cleaner:testDebugUnitTest` re-downloads one 151 MB Robolectric jar on every run and CI
      caches nothing.** The failures are always the same single artifact —
      `org.robolectric:android-all-instrumented:14-robolectric-10818077-i7` — reported as
      `AssertionError: Failed to fetch maven artifact` by 136 to 181 tests at a time across
      `data`/`notify`/`widget`, which is why a Maven blip looks like a mass test failure. Facts:
      `cleaner/build.gradle.kts:112` uses Robolectric 4.14.1 (appdisabler and tvguard pin 4.13), no
      `robolectric.properties` exists anywhere in the tree, 15 test files request SDK **34 and 35** via
      `@Config`, and `build-apk.yml` has no cache step for `~/.m2/repository/org/robolectric`. Options:
      cache that directory, pre-populate it with `robolectric.dependency.dir` + `robolectric.offline=true`,
      or pin tests to one SDK so a single jar is needed. The 6 failed runs today are 1 mine plus 5 on
      other branches, whose causes have not been read — do not attribute them to this artifact.
- [ ] **Oor family relay host is invisible to the inventory.** It comes from
      `BuildConfig.FAMILY_SERVICE_URL`, so a location-sharing endpoint that users are told about in
      general terms has no recorded destination. Put the deployed host in `PRIVACY.md` and in the
      curated tiers, or move it to a checked-in constant.
- [ ] **Secret Message post-quantum suites.** When the documented `libcrux-kem` 0.0.9 / `hpke-rs` 0.7 /
      OpenMLS 0.9.0 blocker clears upstream, decide whether a hybrid suite is worth enabling;
      `mls-rs`' AWS-LC provider marks post-quantum suites experimental and they stay disabled. Keep the
      "never patch cryptographic dependencies locally" rule intact.
- [ ] **Live Guard 3.15 candidate for the entity-decode fix above** — build, owner phone test, then the
      usual pins (`verify_live_three_releases.py` receipt + historical tag in the same PR).

## Queued for the next Tamilan Store build — DONE and PUBLISHED as Store 0.17 (bundled with Vasanthi AI 1.1.6, 24 November 2026)

**Owner instruction, 24 November 2026: when the next new application is built, fix the Store also.** The next new
app build was Vasanthi AI 1.1.6, so the items below were bundled into that build cycle as Tamilan Store 0.17 /
versionCode 19 (same package, same release key, in-place upgrade over the public 0.16). They are implemented,
unit- and instrumentation-tested, built by `store-017-candidate.yml`, phone-tested by the owner on 24 November 2026
(in-place over 0.16) and **published as exact candidate bytes** with his approval (release `tamilan-store-v0.17`,
`docs/tamilan-store-0.17-publication-receipt.json`).

- [x] **In-progress download not restored after relaunch when it was started from a shorter live feed
      (`ManagedApkDownload.restore()`).** `restore()` now parses the saved snapshot with `Catalog.parseLive(text)`
      (1..17 entries, each still validated field by field); `begin()` stays strict. Covered by
      `CatalogTest.aShorterSavedSnapshotRestoresTheSameAppWithoutLooseningEntryValidation` (JVM) and
      `RetainedTransferTest.aDownloadKeptFromAShorterLiveFeedIsRestoredAfterRelaunch` (emulator, 15-entry snapshot).
- [x] **The About screen's app count is derived, not typed.** Already `${model.apps.size}` in 0.16; the Python gate
      keeps any literal count out of the About block.
- [x] **The About screen's bundled-catalog date is derived from the catalog.** 0.16 replaced one typed date with
      another typed date ("13 November 2026"). 0.17 reads `updated` from `catalog.json` (`Catalog.updated`), exposes it
      on `StoreModel.bundledUpdated`, and renders it in English and Tamil through `Catalog.catalogDay`; there is no
      date literal left in the Store UI source, and `test_bundled_catalog_date_is_derived_from_the_catalog_never_typed`
      fails if one comes back. The line also names the Store version the list shipped with.
- [x] **Count and catalog cannot disagree.** Both come from the same parsed catalog; covered by the test above and by
      `CatalogTest.bundledUpdatedIsDerivedFromTheCatalogAndRenderedInBothLanguages`.

## Known gap: update awareness (owner asked 13 November 2026)

- [ ] **System App Disabler and Android TV Guard have no update check.** Twelve of the fourteen apps
      show the once-a-day foreground "Update available" dialog; Secret Message has none in its shipped
      build either. The Disabler and TV Guard therefore cannot tell a user that a newer release exists.
      Add the shared `AppUpdates.Control` / `DailyWebsiteUpdateNotice` path to both (read-only,
      foreground-only, opens the official site, never downloads or installs), and add each to
      `AppUpdates.ids`. This needs a Disabler 0.3.0 and a TV Guard 1.6.0, so build, owner-test, pin,
      then publish — never a rebuild of untested bytes.
- [ ] **A suspended app can still have a running process.** The 0.3.0 candidate shows
      `suspended — may still run` rather than claiming that it is fully off. The running list and
      suspension list can overlap, and the `turned off` count includes suspensions; make that count
      clear without implying the process has stopped. Verify state on each actual device.
- [ ] **Suspension differs from disable and the local record may become stale.** The app attempts
      disable first, then suspension if disable fails. A reported successful suspend is not evidence
      that a process is stopped or cannot restart. The app stores its own successful-action record,
      which may become stale if state changes elsewhere; don't treat it as a live OS check. On the
      owner's HyperOS device, the enabled/disabled package lists did not reveal suspension.
- [ ] **Suspension cannot be inferred from enabled/disabled lists.** On the owner's HyperOS
      device a reported suspension stayed in the `-e` list, and the inspected `flags=` line did not
      expose it. The newer candidate queries the public suspension API on Android 10+ and shows
      unknown when unavailable; keep checking real-device compatibility and external state changes.
- [ ] **Persistent flag and suspension need cautious wording.** HyperComm on the owner's phone
      has `FLAG_PERSISTENT` and was observed running after suspension and force-close. The flag alone
      does not prove it is always running, cannot be disabled or uninstalled, or that disabling is
      safe. The app now distinguishes reported suspension from disable and avoids those claims;
      the saved suspension record can become stale. Verify actual behaviour on the device.
- [ ] **Joyose description overclaims that it cannot be stopped.** Owner reported it was not
      running after suspension; Settings showed Force stop greyed out on 14 November 2026. The
      UAD-derived row description says "can't be stopped". Review and replace that categorical
      claim with device-dependent wording, without assuming it stays stopped after a reboot.

### App Disabler: suspension research and state correctness

- Source now verifies requested suspension results, queries `PackageManager.isPackageSuspended(packageName)` on API 29+, shows unknown on failures/older versions, offers recovery, and separates counts. Unit and device testing remains necessary, especially external/multiple suspenders and user profiles. Don't publish newly rebuilt bytes as the previous owner-tested candidate. See [suspension research](appdisabler-suspension-research.md).
- Prototype synchronous restriction writes only with disposable fixtures and privileged access; compare immediate-reboot baselines, restore and OEM behavior before claiming a persistence fix. Do not equate suspension with disable or automatically uninstall protected apps.

- [ ] **Unlisted user apps must not automatically read “Safe to disable.”** Owner screenshots of
      the hash-matched corrected candidate show Aadhaar, AadhaarFaceRd and an IDBI app with that
      green label; they are absent from the bundled UAD list and the loader defaults non-system
      apps to SAFE. Design a neutral, understandable classification and test it before rebuilding;
      functionality and importance depend on the user's needs. Do not publish rebuilt bytes as
      though they were the current owner-tested APK.
- [ ] **Overlapping states need clear row text.** In the owner's suspended filter Earphones appears
      with a “disabled” row. The counts and filters intentionally permit disabled and suspended to
      overlap, but the row only displays one status. Consider displaying both where both are known.

### Agreed follow-up: unlisted apps and persistence lab

- Source now treats every package missing from UAD as Unlisted, offers an explicit Google AI link
  on the row and detail/confirmation, and warns that AI answers may be wrong and Google receives
  the app name and package. The user decides; no answer is fetched or applied automatically.
  Verify on stock emulators and the owner's phone before release.
- Source now displays both disabled and suspended when both are observed. Verify the overlap with
  a disposable fixture and on-device before release.
- `appdisabler-persistence-lab.yml` tests flags-0 baseline, synchronous disable, suspend baseline,
  and suspend plus hidden flush, with an inert fixture on stock Android 15/16 only. It is research,
  not shipped behavior or a guarantee; no OEM or physical reboot is covered.

- [ ] **AI answers are speculative.** The owner opened Google AI for Live Guard and IDBI in the
      hash-matched 0.3.0 candidate. Google speculated about OEM/carrier/enterprise origins for this
      project's own `com.universalrp.cleansweep` and gave categorical banking safety claims. Keep
      AI opt-in and warn users that answers can be wrong; do not use generated text as a rating or
      auto-disable recommendation.
- [ ] **Compact and unclipped status rows.** In the owner's 0.3.0 screenshots the unlisted cards
      are tall from stacked actions, and the “disabled and suspended — tap Enable to restore”
      status is clipped. Shorten or wrap the status and reduce vertical waste in a future candidate;
      preserve rating colors and both state labels. Any rebuild needs fresh owner hash-matched tests.

### Current continuation

- Compact unlisted rows now move the AI link into the content column beside the existing action
  column, and the dual status is shortened to `disabled and suspended`. Candidate `d09ab49e…`
  passed stock smoke and fixture cycles (with infrastructure retries). The owner identified the
  matching hash and checked the UI and a delayed reboot/restore cycle with an inert user-app fixture
  on a Redmi 13 5G. This does not establish immediate-reboot or system-package persistence.
- The Shizuku persistence experiment is isolated to an emulator-only debug activity and a fixed
  disposable fixture. The candidate pipeline checks that its activity is absent from the release
  manifest and DEX. Experimental results must not be described as a shipped persistence fix.

## Third-party page review (pasted by the owner, 24 November 2026) — triage

The review described a six-app page; the live page lists 18 apps (17 regular + the optional Store). Already present, so no action: category filter buttons (Security / Audio & media / Finance & notes / Utilities & store), a jump-to-app selector, the latest-releases table with links to every card, APK sizes in the table and on every card, one-tap SHA-256 copy buttons, and an Install help & FAQ section (sideloading, Play Protect, uninstall, what SHA-256 proves, help). Done in this change: FAQ answers on which phones can install the APKs (Android minimum, ARM-only builds vs. no-native-code apps, target API 36 — Secret Message 1.1.3 still targets 35 — release-key signed), on background voice alerts and battery settings, and on how Live Guard / Ramesh Radio / Oor Arivippu alerts differ (rain alerts are optional per app; Oor Arivippu is travel announcements, not weather).

App ideas from the same review — **owner decision, 24 November 2026: not to be built.** The five suggestions (an offline Tamil Nadu bus stop/fare tracker, an offline Tamil OCR document scanner, a smart charger and battery logger, an offline Tamil/English voice-note transcriber, and a QR/link safety inspector) were the reviewer's own ideas, not requests from the owner. They are kept here only as a record so that nobody re-queues them as if they were approved work; the owner asked for bugs and improvements to the existing apps and site only.
