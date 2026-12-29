# Queued Next-Update Items

## Release-drift check — 23 December 2026: bumps for Secret Message and Smart Gallery only

- [x] **Drift check done (owner decision: patch-bump only apps with genuine fixes/features since their
      last release; no empty bumps).** Method: anchored at each app's release tag, reviewed every later
      commit touching its module in **full history**. A shallow clone silently grafts ancestry and
      invents drift — this check was first run shallow and corrected after deepening (two early
      "manifest-hygiene" candidate sets turned out to be commits that are not ancestors of HEAD at
      all). Toolchain-migration commits (AGP 9, convention plugin, R8 enablement, `:shared`
      extraction, version-catalog migration) and bookkeeping files (`SisterApps.kt` listings,
      proguard/lint rules) were classified as not user-facing drift.
  - **Secret Message 1.2.0 → 1.3.0 (bumped):** extensive real drift in the shipped module
      (`secretmessage/wifi-test` + `secretmessage/native`; 202 non-build commits, 139 files) — TURN
      persistence/diagnostics, connection evidence, call recovery, privacy-safe media diagnostics.
      The tree already carried a prepared-but-unpublished 1.2.1/code 7 (5 December); per the module's
      own rule (x for features), with `EXPECTED_VERSION`/`EXPECTED_CODE` in
      `secret-message-wifi-test.yml` raised together, the bump is 1.3.0/code 8.
      (`secretmessage/product` is a local preview at 0.2.1-preview, not the published app.)
  - **Smart Gallery 0.10 → 0.11 (bumped):** photo/studio/video editing enabled on Android 8–9 via a
      chosen output folder; the candidate workflow's hardcoded `v0.10` artifact names raised with it.
  - **No bump:** Live Guard (test-gate rules only), SMS Guard (smoke-tooling only), System App
      Disabler (sister-catalog syncs inside `MainActivity.kt` + R8 keep rules; the suspension work
      shipped in 0.5.5), Tamilan Keyboard (no module commits since release), Oor Arivippu (relay
      `package.json` pinning only), Voice Notes (debug-variant strings only), RP Vocal Remover
      (Tamil display-name strings only), and toolchain-only: Ramesh Radio, PulseEQ, Vasanthi AI,
      Weekly Money, RP Speech Recognition Engine. No module commits since release: Elderly Launcher,
      DailyVault, Android TV Guard, Animal Sounds, Kurippu, Phone to Phone, Smart File Manager,
      RP Smart Announcer, RP Voice Engine, Tamilan Store. Daily Collection: staged module,
      staging-infra only. Expense Tracker / Podcast are not in the current public release set.
- [x] **Secret Message 1.3.0 — published 24 December 2026.** Candidate run 51467635019 device-tested by
      the owner (installed after Play Protect scan; messages and a drawing exchanged; About shows
      1.3.0). Published by dispatch run 51514693222 on `main`: `Secret-Message-v1.3.0.apk`,
      78,801,832 bytes, SHA-256 `5326ddee…bc31` (release 495672126, asset 932574831); the lane rebuilt
      from the identical `secretmessage/` tree and verified the published asset digest in-run.
      Digests and site/store catalogs updated in the same round.
- [x] **Secret Message 1.3.1 — published 29 December 2026.** Published by dispatch run 52511196528
      on `main` (`publish=true`): `Secret-Message-v1.3.1.apk`, 40,597,933 bytes, SHA-256
      `9b495320…02c3d` (release 502324048, asset 964839954). ARM-only release APK (roughly half
      the 1.3.0 size); CI unit/emulator checks passed, not physical-device tested. Digests and
      site/store catalogs updated in the same round.
- [x] **Phone to Phone 1.3.7 — published 29 December 2026.** Exact signed candidate from run
      52511196528 published without rebuilding by run 52516175535: `Phone-to-Phone-v1.3.7.apk`,
      74,763,386 bytes, SHA-256 `2b903008…7768` (release 502325511, assets 964845865/964845870).
      ARM-only release APK; no physical-device test reported. Digests and site/store catalogs
      updated in the same round.
- [x] **Smart Gallery 0.11 — published 24 December 2026.** First candidate device-tested (two bugs:
      hardcoded 0.10 label, scroll reset), fixed (version derived from the installed package; scroll
      states in a `rememberSaveableStateHolder`), rebuilt (run 51511075341), retested by the owner
      (Settings shows 0.11), and published as exact candidate bytes by run 51514584710:
      `Smart-Gallery-v0.11.apk`, 8,815,115 bytes, SHA-256 `c31259c9…496ce` (release 495648520,
      asset 932464263). Digests and site/store catalogs updated in the same round.
- Owner device test of the 0.11 candidate (24 December 2026): installs cleanly (Play Protect passed)
  and runs, but Settings showed a hardcoded 0.10 and selection lists reset scroll to the top on
  return. Fixed in the follow-up PR (#465): version derived from the installed package, and grid/library
  scroll states held in a `rememberSaveableStateHolder` so positions survive navigation. The rebuilt
  candidate passed the owner's retest the same day and was published (see item above).

## Resolved 22 December 2026: App Disabler signed-TV instrumentation

- [x] **`appdisabler-signed-tv-candidate.yml` was red since #420 enabled release minification for `:appdisabler`** (run `50972013112`, on #420's own head, proves it). Two layers:
  - **Build layer — fixed in tree:** `minifyReleaseAndroidTestWithR8` failed on the missing error-prone annotation class referenced by androidx.test. Fixed with a narrow `-dontwarn com.google.errorprone.annotations.**` in `appdisabler/app/test-proguard-rules.pro` (via `testProguardFiles`). Bundling the real jar was tried and rejected (it drags in `javax.lang.model.element.Modifier` missing references).
  - **Runtime layer — diagnosed and fixed 22 December 2026, proven green on candidate run `51107280846`:** the app mapping renames `kotlin.jvm.internal.Intrinsics` → `w4.j` while the androidTest mapping has no Intrinsics row. AGP applies the app mapping to the androidTest R8 run (`-applymapping`), so test-code references to stdlib classes were rewritten to app-obfuscated names (`Lw4/j;`) that exist in neither the test APK (stdlib keeps real names there) nor the public 0.5.1 app the seed phase installs — hence the identical failure across all test-rules variations. Fix (app-side, `appdisabler/app/proguard-rules.pro`): `-keepnames class kotlin.** { *; }`, so the applied mapping is the identity for stdlib classes and their members (class-only keepnames still renamed methods — run `51041303971` died with `NoSuchMethodError` on `Intrinsics.e`). Evidence: `Disabler mapping lookup` annotations on candidate runs `51039217316` / `51041303971` (the workflow's Surface failures step now resolves unresolved class/member names against both mappings). If a candidate run surfaces a further divergence family, extend the keepnames scope by the same proven mechanism. Separately, the TV step hung at the post-upgrade verify probe: the session produced zero output for its full cap on every run from `51061386153` through `51084346687`, while the seed probe (against the public 0.5.1 app) passed. Chased via force-stops, a launcher-start check, a test-APK reinstall and process snapshots (deterministic zero output; an app-named process present, no test-named process; `kill -3` EPERM even after `adb root`), the fatal block on run `51087976984` named it: the instrumentation process dies in `AndroidJUnitRunner.onCreate` with `NoClassDefFoundError: Failed resolution of: Landroidx/tracing/Trace;` — the runner does not bundle tracing, so Trace comes from the target app, and the candidate renamed it app-side (the same applymapping divergence family as the kotlin fix above). Fix in tree (`appdisabler/app/proguard-rules.pro`): full `-keep class kotlin.** { *; }` plus `-keep class androidx.tracing.** { *; }` plus `-keep class kotlinx.coroutines.** { *; }` plus `-keep class androidx.compose.** { *; }`, `-keep class androidx.collection.** { *; }`, `-keep class androidx.lifecycle.** { *; }` and `-keep class androidx.savedstate.** { *; }`, `-keep class com.google.common.util.concurrent.** { *; }` and `-keep class androidx.concurrent.** { *; }` (widened from a ui.platform-only keep after run `51099559496` hit `MonotonicFrameClock$DefaultImpls` in compose.runtime — per-class keeps cost one candidate run per class). Keepnames alone proved insufficient: run `51090552193` then failed with `NoSuchMethodError` on `FilesKt.readText$default` (used only by the test) — keepnames stops renaming but unused members still shrink app-side, and applymapping strips these trees from the test dex, so test/runner references must exist under real names in the candidate dex. Run `51093200691` (attempt 2) then passed both `SignedUpdateTest` probes and reached `TvFocusTest`, which failed with `NoClassDefFoundError: Failed resolution of: Lkotlinx/coroutines/JobKt;` — the same family, hence the coroutines keep. Run `51097022390` passed both `SignedUpdateTest` probes again and `TvFocusTest` advanced to `NoClassDefFoundError: Failed resolution of: Landroidx/compose/ui/platform/InfiniteAnimationPolicy;` — hence the compose-ui-platform keep. Run `51099559496` passed both `SignedUpdateTest` probes again and `TvFocusTest` advanced to `NoClassDefFoundError: Failed resolution of: Landroidx/compose/runtime/MonotonicFrameClock$DefaultImpls;` — hence the widening to all of `androidx.compose.**`. Run `51102104785` passed both `SignedUpdateTest` probes again and `TvFocusTest` advanced to `NoSuchMethodError` on `mutableIntObjectMapOf` in obfuscated `j.s` (androidx.collection) — hence the collection keep, with lifecycle and savedstate riding along on the compose-rule execution path instead of costing another candidate run each to rediscover. Run `51104668254` passed both `SignedUpdateTest` probes again and `TvFocusTest` ran much longer before dying on `NoClassDefFoundError: Failed resolution of: Lcom/google/common/util/concurrent/ListenableFuture;` — hence the Guava and concurrent-futures keeps. The smoke script retains the watchdog snapshots (pid echoes, ps/dumpsys/logcat fatal capture) and Surface failures leads with them under the ~10-annotation cap. Proven green on candidate run `51107280846` (seed, in-place upgrade, verify, all four TvFocus tests and the exact-bytes check pass). If a further divergence family surfaces, extend the keeps by the same proven mechanism.
  - Resolved: the workflow is green again (run `51107280846`); the red window ran from #420 until this fix. (`testReleaseUnitTest` passed throughout; the failure was only in the on-TV instrumentation step against the minified release.)

## Completed in Live Guard `2.61` (`versionCode = 66` — Device & Play Protect Verified on 22 October 2026)

- [x] **Live Guard Home-Screen Widget — 4th `காட்சி` (`View`) Mode (`மழை & புயல்` / `Rain & storm`), Dedicated `CleanSweepWeatherWidget` `2×2` Preset, Urgent Storm Brief Line Across All Views, and Smart `Open` (`திற`) Deep-Link Navigation** (`CompactWidgetPolicy.kt`, `CleanSweepWidget.kt`, `WeatherAlertStore.kt`, `MainActivity.kt`, `CompactWidgetPolicyTest.kt`).
- [x] **Google Search Console Dual Verification (`HTML tag` + `site/google07eb97f28234915c.html`)** deployed inside `site/`.

## Minor Polish Spotted During `2.61` Screenshot Review — completed in current source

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
  - **Status: shipped in Live Guard 3.15 — provenance verified 23 December 2026.** The fix (commit `df2542ec`, 8 December 2026) reached the public release the next day: Live Guard 3.15 (code 120, commit `09a46688` "the candidate for everything since 3.14") was published 2026-12-09 16:41Z by Build APK runs `48344541849`/`48344548751` at that commit. The same tree checks hold at the 3.19 publish commit `aaafa9aa` (Build APK run `48953764115`, 2026-12-12) and at the current 3.21 candidate commit `83497c8e` (Build APK run `50252964490` → publish run `50258309302`, 2026-12-18): expected `versionName`, the `[xX]`-accepting `ENTITY_PATTERN`, the new `NewsPolicyTest` cases, and `df2542ec` an ancestor throughout. The tree's current version is the public 3.21 (code 126), so nothing is pending. Method note: the build commits' trees were inspected directly and matched to the publishing runs and asset timestamps; the published APK bytes were not downloaded (this sandbox cannot reach the release-asset host), so the proof is source-tree-at-build-commit, by the usual checkout-HEAD mechanics.

## Queued 8 December 2026 from the AI-news screening — inventory is now a CI gate

`tools/crypto_posture_inventory.py` generates `docs/crypto-posture-inventory.json` from the tree, and
`tools/tests/test_crypto_posture_inventory.py` pins it in CI (the whole-suite step in `build-apk.yml`).
The document therefore cannot drift into describing an older repository. Context and reasoning:
[docs/investigations/2026-12-08-ai-news-screening.md](investigations/2026-12-08-ai-news-screening.md).

- [x] **TLS key-exchange posture — decided: classical-only, stated in SECURITY.md (23 December 2026).** Recorded facts: no module depends on Conscrypt; no
      production Kotlin file that makes an outgoing connection mentions `SSLContext`, `ConnectionSpec`,
      `namedGroups`, `ProviderInstaller` or a trust manager (the one inbound exception, Smart File
      Manager's local Wi-Fi page answering https with its own certificate, is listed separately in the
      inventory under `inbound_tls_server`); OkHttp is a single `4.12.0` pin; the `minSdk` floor is 26, so Android 8.0/8.1 devices
      receive no Mainline TLS updates at all. Options: state classical-only honestly in `SECURITY.md`
      (which currently never mentions TLS), bundle `conscrypt-android` behind a *scoped* provider for the
      long-life paths only, or wait for the platform flag. **Decided 23 December 2026:** state classical-only honestly (option a) — `SECURITY.md` now has a Transport encryption section with the posture, the WebView asymmetry, and the revisit triggers, and both it and `docs/security-by-design.md` point at the generated inventory; the inventory's `decisions_open` no longer lists TLS (recorded under `resolved_issues` as `tls-key-exchange-posture`). The two measurements in the next item remain open and are not claimed by this decision. Never `Security.insertProviderAt` — it breaks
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
- [x] **12 sensitive-tier endpoints are now named in `PRIVACY.md` — resolved 23 December 2026.** The count is a
      snapshot — `docs/crypto-posture-inventory.json` → `open_issues` → `sensitive-hosts-not-named-in-privacy-md`
      is the list of record, and the gate fails if it changes undisclosed. Including
      `api.duckduckgo.com`/`html.duckduckgo.com` — Live Guard's web lookup sends the user's question text —
      `api.bigdatacloud.net`/`nominatim.openstreetmap.org` — reverse geocoding sends coordinates — and
      `standard.relay.metered.ca`, the Phone-to-Phone Wi-Fi test's shipped TURN relay, which is the most
      consequential of the twelve: a TURN relay forwards the call's own media, not just metadata about it.
      It was missing before for a structural reason — the scanner only matched `https?://`/`wss?://` and ICE
      URLs have no `//` — see the 8 December correction in the screening document.
      The comparison accepts provider names as well as hostnames, so hosts disclosed as "MalwareBazaar",
      "Open-Meteo" or "the selected TTS provider" are already counted as described and excluded from the
      list. All twelve hosts were named on 23 December 2026 and the gap list is empty; the gate fails if a sensitive host ever becomes unnamed again. Shrinking the list is always allowed; growing it is a decision.
- [x] **TLS measurements — both done 25 December 2026.** (1) Server-side: the owner ran
      `tools/probe_tls_key_exchange.py` from Termux on his phone (OpenSSL 4.1.1, normal network):
      63 sensitive-tier hosts, 23 measured — every measured host negotiated the post-quantum
      hybrid group X25519MLKEM768 — `usable_as_posture: true`; kept as
      `tls-key-exchange-probe.json` at the repo root. The first run also exposed an OpenSSL 4.x
      `-brief` format change (`Negotiated TLS1.3 group:` / `Ciphersuite:`), fixed in the parser
      with a regression test. The 40 inconclusive are mostly conservative probe outcomes
      (wildcard/apex peer-cert names its weak equality check rejects even when the hybrid group
      was negotiated, hosts not offering it, a few timeouts), not measurement failures. (2)
      Device-side: owner-run PCAPdroid capture (target-app filter = Live Guard only, TLS
      decryption off) while triggering the HD-voice test to `speech.platform.bing.com`: in all
      3 parsed connections the phone's platform stack offered only X25519/secp256r1/secp384r1,
      sent an X25519 key share, and the server selected secp384r1 (TLS 1.3,
      `TLS_AES_256_GCM_SHA384`) — no post-quantum hybrid was offered on this device/path.
      Extracted handshake evidence (raw PCAP not committed): `docs/tls-device-capture-2026-12-25.json`.
      `docs/crypto-posture-inventory.json` still records no negotiated-group fact and
      `test_tls_key_exchange_probe.py` still fails if the inventory ever reads the probe or a
      workflow begins running it, so neither measurement became a recorded posture claim beyond
      the honest classical-only statement in `SECURITY.md`.
- [x] **Release signing-key agility — decided: record & defer with triggers (24 December 2026).** The
      inventory's last `decisions_open` item. Facts: two release identities (main `7366d76d…947d`,
      generated October 2026 with secrets-only custody; Secret Message `58e370…bc04f08`, committed
      encrypted `.p12` + pinned cert), the legacy exposed identity permanently gated, and the current
      certificates' algorithms/sizes deliberately not in the tree. Final NIST IR 8547 (27 October 2026)
      deprecates RSA/ECDSA/EdDSA after 2030 at *every* key size and disallows after 2035, with
      verification of existing signatures as legacy use — so a classical→classical rotation buys
      nothing against those dates. **Decided 24 December 2026:** keep both keys and every pin
      unchanged; both algorithms were confirmed on-device from the published APK certificates on
      24 December 2026 (main RSA-3072, Secret Message RSA-4096; fingerprints match the pins) and
      are recorded in the decision doc; migrate via Android 17 v3.2 hybrid ML-DSA signing with lineage
      (build-tools 37+/JDK 24+; CI is JDK 17/36 today) when a trigger fires — the 2029 checkpoint,
      NIST's revised timeline, toolchain readiness, or Android 17 device share — per app, no rollback
      grant, Secret Message on its own schedule. Full record:
      `docs/signing-key-agility-decision.md`; the inventory records it under `resolved_issues` as
      `release-signing-key-agility` and `decisions_open` is now empty.
- [x] **Source-vs-published drift is now watched monthly — added 24 December 2026 (owner choice).**
      `tools/release_drift_watch.py` (workflow `release-drift-watch.yml`, cron `23 4 1 * *`), pinned in
      `test_workflow_hygiene.py`'s schedule allowlist and covered by `test_release_drift_watch.py`, compares
      each published app's source `versionName` with its published version (catalog + release-dates; the
      Store via its `tamilan-store-v*` tag). Source-ahead (bumped, unpublished) is the normal pre-release
      state — reported on one tracking issue (`Release drift watch: source ahead of published`), not a
      failed run — while a broken watch (source behind published, a mapped gradle file missing or
      unparseable, catalog/tag disagreement, a mapping gap in either direction) fails red. Daily
      Collection reports `no_source_in_repo`: published, but this repo holds only its publication receipt.
      Baseline on introduction (24 December 2026, after the Secret Message 1.3.0 / Smart Gallery 0.11
      publications): 24 in sync, 1 no-source, 0 ahead. Honest limit, kept in the tool docstring: version
      equality cannot see code changes that did not bump the version (the December 2026 manifest-hygiene
      case), so this catches bumped-but-unpublished drift within a month and does not replace the
      release-round drift review.
- [x] **CI reliability: three measured problems, all owner-decision (8 December 2026 numbers) — addressed and verified in tree 23 December 2026.**
      (a) **`build-apk` cannot tell its branches apart.** Of 55 `Build APK` runs today: 30 green, 17
      cancelled, 6 failed. **Every one of the 17 cancellations was on an `arena/*` branch — 8 on
      `9be5e4ce`, 8 on `d64b1cd7`, 1 on `5b116b6e` — and none was on `main`.** Cause: `build-apk.yml`
      declares `concurrency: { group: build-apk, cancel-in-progress: false }`, one global group, while
      every other substantive workflow in the repo scopes its group by `${{ github.ref }}`. With three
      sessions pushing in parallel, a queued run is superseded by any push on any branch, so a commit
      can sit with no full green run and nothing looks red on its own branch. Fix is one line
      (`group: build-apk-${{ github.ref }}`); it raises concurrent runner usage, which is why it is
      asked rather than done. **Addressed 23 December 2026:** real runs now queue per
      `github.ref` (`build-apk-{ref}` in `build-apk.yml`/`tools/ci_scope.py`); skipped runs
      keep their own per-run groups as before.
      (b) **`:cleaner:testDebugUnitTest` re-downloads one 151 MB Robolectric jar on every run and CI
      caches nothing.** The failures are always the same single artifact —
      `org.robolectric:android-all-instrumented:14-robolectric-10818077-i7` — reported as
      `AssertionError: Failed to fetch maven artifact` by 136 to 181 tests at a time across
      `data`/`notify`/`widget`, which is why a Maven blip looks like a mass test failure. Facts:
      `cleaner` uses the catalog Robolectric 4.18.1 (appdisabler and tvguard use the same catalog entry), no
      `robolectric.properties` exists anywhere in the tree, 15 test files request SDK **34 and 35** via
      `@Config`, and `build-apk.yml` has no cache step for `~/.m2/repository/org/robolectric`. Options:
      cache that directory, pre-populate it with `robolectric.dependency.dir` + `robolectric.offline=true`,
      or pin tests to one SDK so a single jar is needed. The 6 failed runs today are 1 mine plus 5 on
      other branches, whose causes have not been read — do not attribute them to this artifact. **Addressed 23 December 2026:**
      `~/.m2/repository/org/robolectric` is cached with `actions/cache` (keyed on
      `gradle/libs.versions.toml`) in `build-apk.yml` and `weekly-all-modules.yml`.
      (c) **A merge that touches `.github/workflows/` fans out every workflow at once, and Maven Central
      answers with 429.** Merging `main` into this branch (commit `54395716`) brought in its workflow set,
      and the branch push triggered roughly twenty pipelines simultaneously — Shizuku persistence labs,
      signed-candidate builders, release monitors. Two of them failed on network, not code, and ci-bot
      filed the reports on this branch as `ci-candidate-vasanthi-failure.md` and
      `ci-candidate-equalizer-failure.md`: `Execution failed for task ':vasanthi:checkDebugAarMetadata'`
      → `Could not HEAD 'https://repo.maven.apache.org/maven2/org/tensorflow/tensorflow-lite/2.16.1/…aar'.
      Received status code 429 from server: Too Many Requests`. Same shape as (b): a shared upstream
      rate-limits under self-inflicted concurrency, and the failure names a dependency rather than a
      defect. Aggravating factor for (a): the `Build APK` run for that very merge commit, **48202441230,
      was cancelled while an `arena/9be5e4ce` run held the global `build-apk` group** — the first
      reproduction of (a) after the fix for (a) was written down but not made. Options: scope the
      candidate workflows' concurrency groups by ref as `build-apk` should be, add a Maven retry/backoff
      or a warm dependency cache, or make the heavy lab workflows `workflow_dispatch`-only so a merge
      cannot start them. **Addressed 23 December 2026 (owner choice: ref-scope):** the two
      remaining global candidate groups (`oorarivippu-test-apk`,
      `smsguard-security-candidate`) are now ref-scoped, and the two appdisabler
      persistence labs gained ref-scoped groups. Release workflows intentionally keep
      one global publication queue; same-push fan-out parallelism is unchanged by
      design. Consolidation plan: `docs/ci-consolidation-plan.md`. **Verification (23 December 2026):**
      all three fixes are present and pinned — (a) the per-ref `build-apk` queue in `build-apk.yml`
      (pinned by `tools/tests/test_ci_scope.py`), (b) the Robolectric `actions/cache` entries in
      `build-apk.yml` and `weekly-all-modules.yml`, (c) ref-scoped groups on `oorarivippu-test-apk`,
      `smsguard-security-candidate`, and both appdisabler persistence labs. The 8 December 2026 run
      statistics above remain the historical baseline; they are not a current reading.
- [x] **Oor family relay host is invisible to the inventory — resolved 23 December 2026.** The
      deployed host (`oor-family-relay.universalrp2003.workers.dev`) is now named in PRIVACY.md's
      Oor Arivippu family-sharing bullet (encrypted town/district labels only; coordinates never
      sent) and tiered in `tools/crypto_posture_inventory.py` as a build-time-configured endpoint:
      the new `BUILD_TIME_HOSTS` mechanism exempts it from the stale-entry check only while the
      production value still appears in `oorarivippu-release.yml` and the shape validation in
      `oorarivippu/build.gradle.kts`, so the exemption fails closed if the configuration moves.
      The `build-time-relay-hosts-invisible` open issue is removed; the privacy-gap gate now also
      covers build-time hosts. No build behavior changed (the gradle property still defaults to
      empty for local builds; release workflow already sets the production value).
- [x] **Secret Message post-quantum suites — decided: keep classical, revisit on RFC-named PQ features (23 December 2026).** When the documented `libcrux-kem` 0.0.9 / `hpke-rs` 0.7 /
      OpenMLS 0.9.0 blocker clears upstream, decide whether a hybrid suite is worth enabling;
      `mls-rs`' AWS-LC provider marks post-quantum suites experimental and they stay disabled. Keep the
      "never patch cryptographic dependencies locally" rule intact. **Upstream check, 23 December 2026:**
      the documented gate has cleared on versions — `libcrux-kem` 0.0.12 (9 December 2026), `hpke-rs` 0.8.3
      (17 December 2026, PQ behind `draft-ietf-hpke-pq` features), OpenMLS 0.10.0 (22 December 2026, PQ behind
      the still-draft-named `draft-ietf-mls-pq-ciphersuites` feature). The tree still pins OpenMLS `=0.9.0`
      (`secretmessage/native/Cargo.toml`). **Decided 23 December 2026:** keep the classical X25519 suite and
      revisit enablement when the upstream PQ suites drop their draft feature names (RFC-named/stable);
      enabling today would pin draft APIs (`draft-ietf-mls-pq-ciphersuites`, `draft-ietf-hpke-pq`).
      Recorded in the crypto posture inventory under `resolved_issues` as `secret-message-pq-suite-posture`.
- [x] **Live Guard 3.15 candidate for the entity-decode fix above — done 9 December 2026, verified 23 December 2026.** Live Guard 3.15 (code 120, commit `09a46688`) was published the day after the fix landed (Build APK runs `48344541849`/`48344548751`, asset `CleanSweep-v3.15.apk` created 2026-12-09T16:41:21Z); see the provenance note under the entity-decode item above. The fix is present in every public release since, including current 3.21 — no separate candidate or pin work remains.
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

- [x] **System App Disabler and Android TV Guard update awareness is implemented and CI-tested.** TV
      Guard uses the shared foreground-only read-only notice and validated official release fallback;
      Disabler uses a narrow local adapter because its module avoids the broad shared source tree.
      Disabler 0.5.2 passed its release build/tests and signed Android TV emulator upgrade from public
      0.5.1, including state-preservation and focus checks. TV Guard 1.5.7 passed signed release,
      continuity, and Android TV emulator checks. The owner has now shown both About versions on
      device and reports both candidates work normally. This is a visual/functional smoke report,
      not installed-APK hash read-back or release approval. Candidate links and run-level digests are
      recorded below; do not publish or treat these as released.
- [x] **A suspended app is not necessarily a stopped process.** The row distinguishes `suspended ·
      may still run` from a process visible as `running now`; disabled and suspended count tiles stay
      separate and may overlap. The old `Off` filter also included suspended/recovery-needed packages,
      so 0.5.4 renames it `Needs restore`. Candidate build `48044739291`, signed TV upgrade
      `48044739478`, and standalone TV focus run `48044739591` passed; exact signed candidate SHA-256
      `f6ed3574d84d85f7679cc03c7474cecaa171d031084b2bba90e00ce434878d25`. The owner installed it,
      confirmed About 0.5.4, and shared screenshots showing the selected filter's 15 results, separate
      counts (5 disabled, 11 suspended), and a combined disabled+suspended row. New 0.5.5 owner
      screenshots show Shizuku ready, 67 apps running, and suspended rows also marked `running now`.
      This is live process-state evidence on the owner's HyperOS phone; no package actions, release,
      or publication were performed.
- [x] **Compare and Plan panels removed from System App Disabler — 0.5.6 (code 12), 24 December 2026
      (owner request).** The top-of-screen Compare (baseline snapshot) and Plan buttons, both dialogs,
      the per-row "+ Plan" toggle, `ReviewSnapshot.kt` and its unit test are deleted; the saved-baseline
      record that could go stale therefore no longer exists, and the Apps screen opens straight on the
      status row. The TV focus test is rewritten around the filter row, and the candidate workflows are
      renamed to 0.5.6. The published 0.5.5 record is untouched (site mirror, SisterApps published pin,
      publication tests); the monthly drift watch reports appdisabler as source-ahead until 0.5.6 is
      device-tested and published. The two open suspension-wording items below are unaffected.
- [ ] **Suspension differs from disable and the local record may become stale.** The app attempts
      disable first, then suspension if disable fails. A reported successful suspend is not evidence
      that a process is stopped or cannot restart. The app stores its own successful-action record,
      which may become stale if state changes elsewhere; don't treat it as a live OS check. On the
      owner's HyperOS device, the enabled/disabled package lists did not reveal suspension.
- [x] **Running-process matching includes package-private child processes in source and tests.**
      The shell may report `com.example.app:remote`; comparing only exact package names misses that
      process. Disabler 0.5.5 matches exact package names and Android's `package:name` form in the
      count, running filter, and row status. Candidate build `48049103678`, signed TV upgrade
      `48049103465`, and standalone focus run `48049103345` passed; 25 unit tests passed. Exact
      signed candidate SHA-256 `817f40ec42680a8fbcafd9e24361ada99a1c27ebc8cdd952e1ac0e8bca918ec9`.
      Owner screenshots show Shizuku ready and 67 live-running entries on HyperOS, including
      suspended packages also marked running. The screenshots verify live process status reaches
      the UI but do not expose raw names or isolate a `package:name` child process; custom/shared
      process names and other OEMs remain outside this evidence.
- [x] **Suspension is queried independently of enabled/disabled lists.** On the owner's HyperOS
      device a reported suspension stayed in the `-e` list, and the inspected `flags=` line did not
      expose it. Disabler 0.5.4+ uses the public suspension API on Android 10+; 0.5.4 screenshots
      showed 11 suspended packages with Shizuku off. New 0.5.5 screenshots show Shizuku ready and
      suspended rows labeled `suspended · running now`. This confirms read-only suspension detection
      and the independent live-process indicator on this device/build, not multiple-admin behavior
      or other user profiles; keep those compatibility limits explicit.
- [x] **Persistent flag and suspension wording verified on the device (25 December 2026).** On the
      owner's HyperOS phone, Disabler 0.5.6 for HyperComm (`com.xiaomi.hypercomm`, unlisted):
      with Shizuku off the row reported `suspended · may still run` from the public suspension API
      alone (generic caution, no process claim); with Shizuku running the row changed to
      `suspended · running now` and HyperComm appeared in the running list — its process was
      actually alive while suspended. The detail sheet states the package is marked persistent,
      suspension was reported successful but it may still run or restart, effects vary by device,
      the saved status may be outdated, and the device may refuse a disable. That matches the
      observed behaviour: no claim that suspension stops a persistent process, that the flag
      proves it always runs or cannot be disabled/uninstalled, or that disabling is safe. The
      possible staleness of the saved suspension record stays an explicit in-app caveat; if the
      row/detail wording or HyperOS behaviour changes, re-verify on device before relying on it.
- [x] **Joyose's categorical stop claim is removed from the current UAD asset.** The description
      now says “Effects vary by device.” This corrects the source wording; the owner's observation
      does not prove whether suspension or force-stop persists across devices or reboot.

### App Disabler: suspension research and state correctness

- Source now verifies requested suspension results, queries `PackageManager.isPackageSuspended(packageName)` on API 29+, shows unknown on failures/older versions, offers recovery, and separates counts. Unit and device testing remains necessary, especially external/multiple suspenders and user profiles. Don't publish newly rebuilt bytes as the previous owner-tested candidate. See [suspension research](appdisabler-suspension-research.md).
- Prototype synchronous restriction writes only with disposable fixtures and privileged access; compare immediate-reboot baselines, restore and OEM behavior before claiming a persistence fix. Do not equate suspension with disable or automatically uninstall protected apps.

- [x] **Unlisted user apps no longer inherit a green “Safe to disable” rating.** Missing UAD
      packages are `UNLISTED`, render gray as “Not listed — check first,” and require the user's
      decision. Source-contract tests cover this; the owner has since smoke-tested the 0.5.2
      candidate generally. That smoke does not verify each named Aadhaar/IDBI package on every
      device, and no package should be disabled based on this rating alone.
- [x] **Known disabled and suspended states are both shown on the row.** The current row reports
      combined state and independently calls out a process visible in the live process list. A
      suspended package not present in that list is described as `may still run`, not stopped.
      Disabler 0.5.3 candidate tests cover these combinations; verify on a real suspended app before
      public release because suspension does not prove the process is absent or stopped.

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

- [x] **AI explanations are opt-in and explicitly non-authoritative.** The source warns that answers
      can be wrong and that the app name/package are sent to Google; AI output is not consumed as a
      rating or action. Source tests cover the neutral Unlisted path. The owner's latest general
      smoke report did not specifically exercise an AI response, and such output must never drive
      an automatic disable recommendation.
- [x] **Compact and unclipped status rows.** In the owner's 0.3.0 screenshots the unlisted cards
      are tall from stacked actions, and the “disabled and suspended — tap Enable to restore”
      status is clipped. Disabler 0.5.3 now shortens these labels, explicitly separates live process
      visibility from disabled/suspended state, and allows up to two status lines with ellipsis.
      Candidate CI and TV focus tests passed (run `48038721594`, SHA-256
      `6852419b68508c848129df11e4e56967d2658541a7e50028a47e76bc41b6e9c1`; signed TV run
      `48038721702`). The owner installed the signed candidate, confirmed About shows 0.5.3, and
      reports the rows look perfect; screenshots show the disabled row text fully visible. The
      artifact's SHA sidecar and verification receipt agree with the CI hash. No package actions,
      release, or publication were performed.

### Current continuation

- Compact unlisted rows now move the AI link into the content column beside the existing action
  column, and the dual status is shortened to `disabled and suspended`. Candidate `d09ab49e…`
  passed stock smoke and fixture cycles (with infrastructure retries). The owner identified the
  matching hash and checked the UI and a delayed reboot/restore cycle with an inert user-app fixture
  on a Redmi 13 5G. This does not establish immediate-reboot or system-package persistence.
- The Shizuku persistence experiment is isolated to an emulator-only debug activity and a fixed
  disposable fixture. The candidate pipeline checks that its activity is absent from the release
  manifest and DEX. Experimental results must not be described as a shipped persistence fix.

### Current source audit

- Update awareness is now wired in source: TV Guard calls `AppUpdates.Control` and is present in
  both validated shared maps; Disabler calls its module-local `AppDisablerUpdateNotice`, preserving
  the narrow shared-source boundary. The notices are read-only, once-daily on foreground/resume,
  validate official metadata and open the official website only; they never download or install.
- Disabler 0.5.2 CI: candidate build `48027510484` passed; release-signed candidate `48027510533`
  passed 17 unit tests, signer/version checks, public 0.5.1 in-place upgrade, synthetic data/UID
  preservation, and four TV focus tests. Candidate SHA-256 `f0c93065233e2ea1b1763bd4a14e0f869c4c7643e2334b8ed18feca81d58226e`.
  Artifact: [`appdisabler-0.5.2-stable-signed-tested-candidate`](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48027510533).
- Disabler 0.5.3 CI: build/test/lint and debug/release APK packaging passed in candidate run
  `48038721594`; release-signed candidate `48038721702` passed 21 unit tests, signer/version
  checks, upgrade from public 0.5.1 with synthetic UID/data preservation, and four TV focus tests.
  Exact tested APK SHA-256 `6852419b68508c848129df11e4e56967d2658541a7e50028a47e76bc41b6e9c1`;
  no real package was disabled. The owner downloaded and installed the signed artifact, confirmed
  About reports 0.5.3 and the status row is unclipped, and shared screenshots of the matching SHA
  sidecar and verification receipt. No package actions, release, or publication.
- Disabler 0.5.4 changes the ambiguous `Off` filter to `Needs restore`; the same filter still
  covers disabled, live-suspended, and remembered-but-unknown packages via `needsRestore`. Candidate
  build/lint/test run `48044739291` passed, including release packaging and digest recording;
  signed candidate run `48044739478` passed 21 unit tests, signer/version checks, public 0.5.1
  in-place upgrade with synthetic state preservation, and four focus tests; standalone focus run
  `48044739591` also passed. Exact signed TV-tested APK SHA-256
  `f6ed3574d84d85f7679cc03c7474cecaa171d031084b2bba90e00ce434878d25`; no real package was
  disabled. The owner confirmed About 0.5.4 and reviewed the selected 15-item filter, including
  disabled, suspended, and combined states; Shizuku was not running, so live process visibility
  was not tested. No release or publication.
- TV Guard 1.5.7 signed candidate run `48029897863` passed release tests, signer/version checks,
  and its Android TV mismatch/update/focus cycle. Artifact:
  [`tvguard-1.5.7-stable-signed-tested-candidate`](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48029897863).
  Candidate artifact bytes were not fetched into this sandbox; use its attached SHA sidecar and
  verification receipt. The owner screenshots show About versions 1.5.7 and 0.5.2 and report both
  apps working normally, but do not include installed APK hash read-back. No release or publication.
  The public catalog still lists 1.5.6/0.5.1, so no update-available dialog is expected on these
  newer candidates; the update trigger itself was not visually exercised in this smoke test.
- The broad Build APK run `48026846648` passed build, required regression suites, APK verification,
  and candidate-digest recording. Publication was skipped; “Clear the stale failure report” also
  succeeded on this run, so the earlier exit-128 report-handling failure did not recur. No workflow
  change was needed from the available evidence.
- Disabler's current source already separates disabled and suspended counts, labels an ordinary
  suspended row `suspended — may still run`, and reports a running-process count separately. Its
  enabled/suspension API checks and remembered suspension state do not establish process termination
  or other-admin state. Preserve device-specific validation as an open release criterion.
- Unlisted packages display `Not listed — check first` in gray, rather than the UAD-derived green
  recommendation; the opt-in Google AI action warns in both row and detail context that answers can
  be wrong and the app name/package are sent to Google. No answer is consumed as a rating or action.
- The current Joyose asset text is already qualified: “Effects vary by device.” The old categorical
  wording issue is fixed in source, but the owner's observation does not establish behavior across
  devices or after reboot.
- Disabler 0.5.3 status rows use up to two lines with ellipsis and explicitly qualify process
  visibility (`running now`) separately from disabled/suspended state; absent process-list entries
  do not claim suspension stopped a process. The owner installed the signed candidate, confirmed
  About 0.5.3, reviewed the visible disabled-row status in screenshots, and reported “It's perfect”.
  The signed artifact's included SHA sidecar matches the verification receipt. UI follow-up closed;
  no package action, release, or publication was performed.

## Third-party page review (pasted by the owner, 24 November 2026) — triage

The review described a six-app page; the live page lists 18 apps (17 regular + the optional Store). Already present, so no action: category filter buttons (Security / Audio & media / Finance & notes / Utilities & store), a jump-to-app selector, the latest-releases table with links to every card, APK sizes in the table and on every card, one-tap SHA-256 copy buttons, and an Install help & FAQ section (sideloading, Play Protect, uninstall, what SHA-256 proves, help). Done in this change: FAQ answers on which phones can install the APKs (Android minimum, ARM-only builds vs. no-native-code apps, target API 36 — Secret Message 1.1.3 still targets 35 — release-key signed), on background voice alerts and battery settings, and on how Live Guard / Ramesh Radio / Oor Arivippu alerts differ (rain alerts are optional per app; Oor Arivippu is travel announcements, not weather).

App ideas from the same review — **owner decision, 24 November 2026: not to be built.** The five suggestions (an offline Tamil Nadu bus stop/fare tracker, an offline Tamil OCR document scanner, a smart charger and battery logger, an offline Tamil/English voice-note transcriber, and a QR/link safety inspector) were the reviewer's own ideas, not requests from the owner. They are kept here only as a record so that nobody re-queues them as if they were approved work; the owner asked for bugs and improvements to the existing apps and site only.
