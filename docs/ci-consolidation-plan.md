# CI workflow consolidation plan

Written 23 December 2026, per owner decision: **plan only**. This document changes no
workflow. Each phase below needs its own approval and its own PR, with the Python guard
suite (1,244 tests) green as the gate.

## Why this exists

There are **106 workflow files** (measured 23 December 2026; 107 until the Phase 2 pilot below folded the tamil-keyboard debug pair into one). The backlog's CI-reliability
item (c) records the cost: a merge that touches `.github/workflows/` fans out roughly
twenty pipelines at once, and Maven Central answers the burst with HTTP 429s that look
like dependency failures. Item (c) is now addressed by ref-scoping (Phase 0 below);
this plan covers the separate, larger question of whether the workflow set itself can be
smaller and simpler to reason about.

Measured facts that shape any consolidation:

- **69 of 106 workflows are referenced by at least one Python guard** (177 references
  across `tools/tests/` and `tools/*.py`). The cost of merging workflows is mostly
  migrating those guards, not rewriting YAML.
- `tools/ci_scope.py` load-bears for the marker conventions (`[<app>-only]`,
  `[publish-<app>]`, `[candidate-<app>]`): its `GUARDS`, `QUEUES` and `RELEASES` maps
  pin workflow names, job `if:` conditions and concurrency text
  (`tools/tests/test_ci_scope.py`). Any rename or merge must migrate those maps in the
  same PR.
- **27 workflows are frozen historical records** (the 13 `liveguard-3xx` candidates, exact
  `promote-*`/`publish-*` one-shots, and five shipped-version tamil-keyboard candidates — see Phase 2). Their pins are intentionally stale; they are
  evidence, not build entry points. **Do not edit them.**
- The 9 stable-release workflows stay separate: per-app signing secrets, publication
  serialisation through one global marker queue (so two branches can never publish the
  same app concurrently), and per-app receipt guards. Merging them would weaken all
  three for no runtime saving.

## Phase 0 — done 23 December 2026 (owner choice: ref-scope)

- `oorarivippu-test-apk.yml` and `smsguard-security-candidate.yml` were the last
  candidate workflows with a **global** concurrency group (`cancel-in-progress: true`),
  the same defect class as backlog item (a): a push on any branch cancelled another
  branch's build. Both groups are now ref-scoped (`<name>-${{ github.ref }}`).
- `appdisabler-persistence-lab.yml` and `appdisabler-shizuku-persistence-lab.yml` (named
  in the original 429 incident) had no group at all; both gained the standard
  ref-scoped candidate group.
- Everything else global is intentional and stays: the 8 marker-queue publications, the
  exact `promote-*`/`publish-*` one-shots, `pages` (single deploy queue), and the
  scheduled singletons (`cleanup-artifacts`, `live-voice-check`, `refresh-stations`),
  which only ever run from `main` anyway.
- `secret-message-relay.yml` was already ref-scoped; verified, not changed.

Remaining exposure after Phase 0: same-push parallelism is unchanged by design (that is
what the owner chose over dispatch-only labs). A workflow-touching merge still starts
many pipelines; it just can no longer cancel another branch's runs, and stale same-ref
runs supersede cleanly where groups exist.

## Phase 1 — groups for the group-less (done 23 December 2026)

27 workflows had no concurrency group. The 23 push-triggered candidates and labs
below gained the standard ref-scoped group (`cancel-in-progress: true`), so rapid
same-branch pushes supersede stale builds instead of piling up; the other four stay
group-less by design (the `repository-checks` gate, the `monthly-release-health`
schedule, and two dispatch-only probes):

23 workflows qualify:

- `animal-geo-research.yml`
- `appdisabler-candidate-digest-probe.yml`
- `appdisabler-phone-fixture.yml`
- `appdisabler-stock-disable-cycle.yml`
- `appdisabler-stock-emulator.yml`
- `appdisabler-suspension-research.yml`
- `dailycollection-candidate.yml`
- `kurippu-pages-upgrade.yml`
- `kurippu-settings-upgrade.yml`
- `kurippu-upgrade-check.yml`
- `liveguard-news-source-check.yml`
- `oor-live-probe.yml`
- `phone-download-storage-check.yml`
- `radio-catalogue-audit.yml`
- `radio-gallery-emulator.yml`
- `radio-playback-emulator.yml`
- `radio-portrait-check.yml`
- `radio-reference-directory.yml`
- `radio-reference-probe.yml`
- `radio-reference-source.yml`
- `tamil-keyboard-experimental.yml`
- `tamil-keyboard-release-candidate.yml`
- `website-usability.yml`

Explicitly excluded: `repository-checks.yml` (the PR gate must always run to completion
for the head it was queued for), the scheduled monitors, and the dispatch-only probes
`appdisabler-digest-probe` / `voice-incident`. Applied as one suite-gated PR; each
added group is two lines plus its comment.

## Phase 2 pilot — tamil-keyboard (done 23 December 2026)

The pilot's first finding overturns its premise: the eight tamil-keyboard workflows are
**not** fungible variants of one candidate. They are distinct one-shot verifications:

- `112-smart` verifies the **current** 1.19 candidate (versionCode 29 in-tree) — live,
  kept as-is.
- `110-paste` (1.10), `111-large-pad` (1.11), `12-candidate` (1.2), `12-focused`
  (retrieves exact prior 1.2/1.3 artefacts) and `15-touch` (1.5) each pin a shipped
  version's identity, permissions and baseline artefact. Like `liveguard-3xx`, these are
  historical evidence now: **reclassified frozen, files untouched.**
- `experimental` and `release-candidate` were a genuinely fungible pair (same shape;
  debug vs signed-release APK, plus public-upgrade steps). They are folded into
  **`tamil-keyboard-debug-candidate.yml`**: dispatch-only with a `variant` input
  (`experimental` | `release`), release-only steps behind `if:`, artifact name/path
  selected by expression. Their push trigger named deleted branch
  `arena/30198928-rp-android-apps`, so both were dispatch-only in practice; the fold
  keeps that shape honestly. No guard or doc referenced either old filename.

Lesson for later apps (appdisabler ×11, radio ×10): inventory first — most per-app
candidate files are probably shipped-version records, not live variants, and the
foldable residue may be small. Signing-secret handling must not widen in any shared
workflow: jobs that do not sign must not receive signing secrets.

## Phase 2 — appdisabler (done 23 December 2026)

Eleven workflows inventoried. The three candidates are live and purposefully
distinct — **no fold, no reclassification**:

- `appdisabler-candidate` builds and tests the current 0.5.5 (debug + signed
  release), uploads both APKs and commits the release digest for the publisher
  to pin. Push-triggered on `appdisabler/**`.
- `appdisabler-signed-tv-candidate` rehearses the same-key upgrade from public
  0.5.1 and tests the exact signed release bytes on a TV emulator, emitting a
  verification receipt. Deliberately `cancel-in-progress: false`. The publisher
  tooling consumes its receipt — a different pipeline role from the digest lane,
  and its job needs no `contents: write` (the candidate lane's digest commit
  does). Folding the pair would widen permissions or split jobs for no saving.
- `appdisabler-tv-focus` runs the debug connected tests (`TvFocusTest` ×4,
  exact-count asserted in-workflow) on a TV emulator.

The other eight (candidate-digest-probe, digest-probe, persistence-lab,
phone-fixture, shizuku-persistence-lab, stock-disable-cycle, stock-emulator,
suspension-research) are labs, inventoried for Phase 3.
`stock-disable-cycle`'s only version literal is a throwaway fixture manifest it
builds inline — not a shipped-version pin.

## Phase 2 — radio (done 23 December 2026)

Ten workflows inventoried. `radio-candidate` is the single live candidate: it
builds the current 1.34 signed APK, verifies badging and signer, downloads the
previous release (1.33, SHA-pinned) for the permission-delta check, and uploads
a receipt blob. Push-triggered on `radio/**`/`shared/**` (arena branches).
`promote-radio-134` was already frozen. No pair exists to fold; the eight labs
(catalogue-audit, gallery-check, gallery-emulator, playback-emulator,
portrait-check, reference-directory, reference-probe, reference-source) join
the Phase 3 pool. Inventory tables unchanged: no workflow moved category
(frozen stays 27, candidates 23, total 106).

Both apps' candidate workflows pin current version literals (badging greps,
artifact names, receipt fields) that decay at the next bump — the #451 /
keyboard drift-#4 class. `tools/tests/test_candidate_version_pins.py` pins
those literals to each app's build file, so a bump fails the Python suite
locally instead of the lane on its next run.

## Phase 3 — dispatch-only research (done 23 December 2026, owner pick)

Twelve push-triggered labs are now `workflow_dispatch`-only — evidence on
demand, no longer started by merges: `animal-geo-research`,
`appdisabler-candidate-digest-probe`, `appdisabler-stock-disable-cycle`,
`appdisabler-stock-emulator`, `appdisabler-suspension-research`,
`oor-live-probe`, `radio-gallery-check`, `radio-gallery-emulator`,
`radio-playback-emulator`, `radio-portrait-check`, `radio-reference-probe`,
`voiceengine-audition`. Several already named retired arena branches in their
push filters, so conversion changed effective behavior little; the appdisabler
stock lanes and voiceengine-audition lose merge-time runs deliberately —
dispatch them when evidence is wanted. The four appdisabler labs left
`UNGUARDED_SELF_TRIGGER` in `test_ci_scope.py` in the same change (they no
longer start when their own file is edited).

Kept push-triggered by the same pick: the upgrade checks
(`kurippu-upgrade-check`, `liveguard-candidate-upgrade-check`),
`liveguard-news-source-check`, `phone-download-storage-check`,
`radio-catalogue-audit`, `appdisabler-phone-fixture`, the persistence labs,
and the reference generators (`radio-reference-directory`,
`radio-reference-source`) — checks and data other things consume stay
merge-time.

## Non-goals

- No edits to the frozen set (13 `liveguard-3xx` + exact publications).
- No merging of the stable-release workflows (see above).
- `phone-to-phone-publish*.yml` stays exactly as it is; the owner rule stands that
  phone-to-phone publish workflows are not enabled.
- `repository-checks.yml` keeps running ungrouped per head commit.

## Inventory (measured 23 December 2026)

Triggers: `P` push, `PR` pull_request, `D` workflow_dispatch, `S` schedule, `R` release,
`C` workflow_call. Concurrency: `ref` ref-scoped group, `marker-queue` the pinned
publication queue in `tools/ci_scope.py`, `global` one fixed group for all refs,
`scoped-other` scoped by input/SHA/run, `none` no group. Guard refs = number of
`tools/` Python files naming the workflow.

### Gate & schedules (6)

| Workflow | Triggers | Concurrency | Jobs | Guard refs |
|---|---|---|---|---|
| `cleanup-artifacts.yml` | S+D | global | 1 | 2 |
| `live-voice-check.yml` | S+D | global | 1 | 2 |
| `monthly-release-health.yml` | S+D | none | 1 | 1 |
| `refresh-stations.yml` | D+P+S | global | 1 | 4 |
| `repository-checks.yml` | P+PR+merge_group+D | none | 1 | 3 |
| `weekly-all-modules.yml` | S+D | ref | 1 | 2 |

### Stable releases (9)

| Workflow | Triggers | Concurrency | Jobs | Guard refs |
|---|---|---|---|---|
| `build-apk.yml` | P+D | marker-queue | 1 | 16 |
| `expensetracker-release.yml` | P+D | marker-queue | 1 | 3 |
| `launcher-release.yml` | P+D | marker-queue | 1 | 3 |
| `new-apps-public-release.yml` | P+D | scoped-other | 1 | 6 |
| `oorarivippu-release.yml` | P+D | marker-queue | 1 | 4 |
| `podcast-release.yml` | P+D | marker-queue | 1 | 4 |
| `smsguard-release.yml` | P+D | marker-queue | 2 | 4 |
| `vasanthi-release.yml` | P+D | marker-queue | 1 | 3 |
| `voicenotes-release.yml` | P+D | marker-queue | 1 | 3 |

### Per-app candidates (23)

| Workflow | Triggers | Concurrency | Jobs | Guard refs |
|---|---|---|---|---|
| `animalvoice-candidate.yml` | P+D | ref | 1 | 2 |
| `announcer-candidate.yml` | P+D | ref | 1 | 2 |
| `app-candidates.yml` | P | ref | 2 | 3 |
| `appdisabler-candidate.yml` | P+D | ref | 1 | 4 |
| `battery-voice-candidates.yml` | P+D | ref | 1 | 1 |
| `dailycollection-candidate.yml` | P+D | ref | 2 | 1 |
| `dailyvault-preview.yml` | P+D | ref | 1 | 2 |
| `filemanager-candidate.yml` | P+D | ref | 1 | 2 |
| `kurippu-candidate.yml` | P+D | ref | 1 | 1 |
| `oorarivippu-test-apk.yml` | P+D | ref | 1 | 2 |
| `publish-verified-2026-12-06-candidates.yml` | P+D | scoped-other | 1 | 1 |
| `radio-candidate.yml` | P+D | ref | 1 | 3 |
| `smartgallery-candidate.yml` | P+D | ref | 1 | 2 |
| `smsguard-security-candidate.yml` | P+D | ref | 1 | 1 |
| `smsguard-test-apk.yml` | P+D | ref | 1 | 2 |
| `speechengine-candidate.yml` | P+D | ref | 1 | 1 |
| `store-017-candidate.yml` | D | ref | 1 | 1 |
| `store-027-candidate.yml` | P+D | ref | 1 | 4 |
| `tamil-keyboard-112-smart-candidate.yml` | P+D | ref | 1 | 1 |
| `tamil-keyboard-debug-candidate.yml` | D | ref | 1 | 0 |
| `tamilanstore-preview.yml` | P+D | ref | 1 | 9 |
| `voiceengine-candidate.yml` | P+D | ref | 1 | 2 |
| `voicenotes-preview.yml` | P+D | ref | 1 | 4 |

### TV signed candidates (5)

| Workflow | Triggers | Concurrency | Jobs | Guard refs |
|---|---|---|---|---|
| `appdisabler-signed-tv-candidate.yml` | P+D | ref | 1 | 2 |
| `appdisabler-tv-focus.yml` | P+D | ref | 1 | 1 |
| `publish-approved-tv-candidates.yml` | D | scoped-other | 1 | 1 |
| `tvguard-candidate.yml` | P+D | ref | 3 | 2 |
| `tvguard-shizuku-integration.yml` | P+D | ref | 1 | 0 |

### Secret Message standalone (7)

| Workflow | Triggers | Concurrency | Jobs | Guard refs |
|---|---|---|---|---|
| `phone-to-phone-publish-tested.yml` | D | global | 1 | 1 |
| `secret-message-mls-rs-candidate.yml` | D | ref | 1 | 0 |
| `secret-message-mls-spike.yml` | D | ref | 1 | 0 |
| `secret-message-mls-upstream-candidate.yml` | P+D | ref | 1 | 2 |
| `secret-message-preview.yml` | P+D | ref | 1 | 2 |
| `secret-message-relay.yml` | P+D | ref | 2 | 2 |
| `secret-message-wifi-test.yml` | P+D | ref | 2 | 6 |

### Labs / probes / research (24)

| Workflow | Triggers | Concurrency | Jobs | Guard refs |
|---|---|---|---|---|
| `animal-geo-research.yml` | P+D → D | ref | 1 | 0 |
| `appdisabler-candidate-digest-probe.yml` | D+P → D | ref | 1 | 1 |
| `appdisabler-digest-probe.yml` | D | none | 1 | 0 |
| `appdisabler-persistence-lab.yml` | D+P | ref | 1 | 1 |
| `appdisabler-phone-fixture.yml` | D+P | ref | 1 | 3 |
| `appdisabler-shizuku-persistence-lab.yml` | D+P | ref | 1 | 1 |
| `appdisabler-stock-disable-cycle.yml` | P+D → D | ref | 1 | 1 |
| `appdisabler-stock-emulator.yml` | P+D → D | ref | 1 | 1 |
| `appdisabler-suspension-research.yml` | D+P → D | ref | 1 | 1 |
| `kurippu-upgrade-check.yml` | P+D | ref | 1 | 0 |
| `liveguard-candidate-upgrade-check.yml` | D+P | ref | 1 | 0 |
| `liveguard-news-source-check.yml` | P+D | ref | 1 | 1 |
| `oor-live-probe.yml` | P+D → D | ref | 1 | 1 |
| `phone-download-storage-check.yml` | P+D | ref | 1 | 1 |
| `radio-catalogue-audit.yml` | P+D | ref | 1 | 2 |
| `radio-gallery-check.yml` | P+D → D | ref | 1 | 0 |
| `radio-gallery-emulator.yml` | P+D → D | ref | 1 | 0 |
| `radio-playback-emulator.yml` | P+D → D | ref | 1 | 0 |
| `radio-portrait-check.yml` | P+D → D | ref | 1 | 0 |
| `radio-reference-directory.yml` | D+P | ref | 2 | 0 |
| `radio-reference-probe.yml` | D+P → D | ref | 1 | 0 |
| `radio-reference-source.yml` | P+D | ref | 4 | 0 |
| `voice-incident.yml` | D | none | 1 | 0 |
| `voiceengine-audition.yml` | P+D → D | ref | 1 | 1 |

### Site (5)

| Workflow | Triggers | Concurrency | Jobs | Guard refs |
|---|---|---|---|---|
| `kurippu-pages-upgrade.yml` | P+D | ref | 1 | 0 |
| `kurippu-settings-upgrade.yml` | P+D | ref | 1 | 0 |
| `pages.yml` | P+D | global | 2 | 20 |
| `website-usability.yml` | P | ref | 1 | 2 |
| `weeklymoney-page-fix.yml` | P+D | ref | 1 | 1 |

### Frozen historical — do not edit (27)

| Workflow | Triggers | Concurrency | Jobs | Guard refs |
|---|---|---|---|---|
| `finish-voice-draft.yml` | D | global | 1 | 0 |
| `liveguard-302-candidate.yml` | D | ref | 2 | 1 |
| `liveguard-303-candidate.yml` | D | ref | 1 | 0 |
| `liveguard-304-candidate.yml` | D | ref | 1 | 1 |
| `liveguard-305-candidate.yml` | P+D | ref | 1 | 1 |
| `liveguard-306-rain-candidate.yml` | D | ref | 1 | 0 |
| `liveguard-307-rain-candidate.yml` | D | ref | 1 | 0 |
| `liveguard-308-rain-candidate.yml` | D | ref | 1 | 0 |
| `liveguard-309-pill-candidate.yml` | D | ref | 1 | 0 |
| `liveguard-310-pill-candidate.yml` | D | ref | 1 | 0 |
| `liveguard-311-pill-candidate.yml` | D | ref | 1 | 0 |
| `liveguard-312-pill-candidate.yml` | D | ref | 1 | 2 |
| `liveguard-313-rain-candidate.yml` | D | ref | 1 | 0 |
| `liveguard-314-wifi-candidate.yml` | P+D | ref | 1 | 0 |
| `phone-to-phone-publish.yml` | P+D | global | 1 | 1 |
| `promote-dailyvault-0-5.yml` | P | global | 1 | 0 |
| `promote-liveguard-3-00.yml` | P | global | 1 | 1 |
| `promote-radio-134.yml` | D | global | 1 | 1 |
| `promote-tamilan-store-0-7.yml` | P | global | 1 | 1 |
| `promote-verified-store-013.yml` | P+D | global | 1 | 0 |
| `promote-weekly-store-20261116.yml` | P+D | global | 1 | 0 |
| `publish-tvguard-1-5-1.yml` | P+D | global | 1 | 0 |
| `tamil-keyboard-110-paste-candidate.yml` | P+D | ref | 1 | 0 |
| `tamil-keyboard-111-large-pad-candidate.yml` | P+D | ref | 1 | 0 |
| `tamil-keyboard-12-candidate.yml` | D | ref | 1 | 0 |
| `tamil-keyboard-12-focused.yml` | D | ref | 1 | 0 |
| `tamil-keyboard-15-touch-candidate.yml` | P+D | ref | 1 | 0 |
