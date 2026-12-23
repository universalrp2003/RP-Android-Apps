# CI workflow consolidation plan

Written 23 December 2026, per owner decision: **plan only**. This document changes no
workflow. Each phase below needs its own approval and its own PR, with the Python guard
suite (1,244 tests) green as the gate.

## Why this exists

There are **107 workflow files** (measured 23 December 2026). The backlog's CI-reliability
item (c) records the cost: a merge that touches `.github/workflows/` fans out roughly
twenty pipelines at once, and Maven Central answers the burst with HTTP 429s that look
like dependency failures. Item (c) is now addressed by ref-scoping (Phase 0 below);
this plan covers the separate, larger question of whether the workflow set itself can be
smaller and simpler to reason about.

Measured facts that shape any consolidation:

- **69 of 107 workflows are referenced by at least one Python guard** (177 references
  across `tools/tests/` and `tools/*.py`). The cost of merging workflows is mostly
  migrating those guards, not rewriting YAML.
- `tools/ci_scope.py` load-bears for the marker conventions (`[<app>-only]`,
  `[publish-<app>]`, `[candidate-<app>]`): its `GUARDS`, `QUEUES` and `RELEASES` maps
  pin workflow names, job `if:` conditions and concurrency text
  (`tools/tests/test_ci_scope.py`). Any rename or merge must migrate those maps in the
  same PR.
- **22 workflows are frozen historical records** (the 13 `liveguard-3xx` candidates plus
  exact `promote-*`/`publish-*` one-shots). Their pins are intentionally stale; they are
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

## Proposed Phase 2 — fold per-app candidates (one app per PR)

29 workflows are per-app candidates, most re-implementing the same
checkout → JDK → Gradle → sign → upload-artefact shape that `app-candidates.yml`
already parametrises. Duplication hotspots by file count:

- **tamil-keyboard: 8 files** (`110-paste`, `111-large-pad`, `112-smart`, `12`,
  `12-focused`, `15-touch`, `experimental`, `release-candidate`) — natural pilot.
- **appdisabler: 11 files** across candidate, TV, lab, stock-device and probe families.
- **radio: 9 files** (candidate, gallery/playback emulators, portrait/catalogue checks,
  three reference probes).

Pilot proposal: fold the tamil-keyboard set into one parametrised workflow (app +
variant inputs), migrate its guards and `ci_scope` entries atomically, and prove it by
dispatching every variant. Only if the pilot is clean should other apps follow, one app
per PR. Signing-secret handling must not widen: jobs that do not sign must not receive
signing secrets in a shared matrix workflow.

## Proposed Phase 3 — dispatch-only research (optional, owner picks)

Pure research/probe labs (`*-research`, `*-probe`, `stock-*`, `voice-incident`) produce
evidence on demand; several have no push value. Converting owner-picked ones to
`workflow_dispatch`-only removes them from merge fan-out entirely. This was the
backlog's third option for item (c); it is deferred here because Phase 0 already removed
the cancellations, and dispatch-only conversion is a per-workflow judgement call.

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

### Per-app candidates (29)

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
| `tamil-keyboard-110-paste-candidate.yml` | P+D | ref | 1 | 0 |
| `tamil-keyboard-111-large-pad-candidate.yml` | P+D | ref | 1 | 0 |
| `tamil-keyboard-112-smart-candidate.yml` | P+D | ref | 1 | 1 |
| `tamil-keyboard-12-candidate.yml` | D | ref | 1 | 0 |
| `tamil-keyboard-12-focused.yml` | D | ref | 1 | 0 |
| `tamil-keyboard-15-touch-candidate.yml` | P+D | ref | 1 | 0 |
| `tamil-keyboard-experimental.yml` | D+P | ref | 1 | 0 |
| `tamil-keyboard-release-candidate.yml` | D+P | ref | 1 | 0 |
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
| `animal-geo-research.yml` | P+D | ref | 1 | 0 |
| `appdisabler-candidate-digest-probe.yml` | D+P | ref | 1 | 1 |
| `appdisabler-digest-probe.yml` | D | none | 1 | 0 |
| `appdisabler-persistence-lab.yml` | D+P | ref | 1 | 1 |
| `appdisabler-phone-fixture.yml` | D+P | ref | 1 | 3 |
| `appdisabler-shizuku-persistence-lab.yml` | D+P | ref | 1 | 1 |
| `appdisabler-stock-disable-cycle.yml` | P+D | ref | 1 | 1 |
| `appdisabler-stock-emulator.yml` | P+D | ref | 1 | 1 |
| `appdisabler-suspension-research.yml` | D+P | ref | 1 | 1 |
| `kurippu-upgrade-check.yml` | P+D | ref | 1 | 0 |
| `liveguard-candidate-upgrade-check.yml` | D+P | ref | 1 | 0 |
| `liveguard-news-source-check.yml` | P+D | ref | 1 | 1 |
| `oor-live-probe.yml` | P+D | ref | 1 | 1 |
| `phone-download-storage-check.yml` | P+D | ref | 1 | 1 |
| `radio-catalogue-audit.yml` | P+D | ref | 1 | 2 |
| `radio-gallery-check.yml` | P+D | ref | 1 | 0 |
| `radio-gallery-emulator.yml` | P+D | ref | 1 | 0 |
| `radio-playback-emulator.yml` | P+D | ref | 1 | 0 |
| `radio-portrait-check.yml` | P+D | ref | 1 | 0 |
| `radio-reference-directory.yml` | D+P | ref | 2 | 0 |
| `radio-reference-probe.yml` | D+P | ref | 1 | 0 |
| `radio-reference-source.yml` | P+D | ref | 4 | 0 |
| `voice-incident.yml` | D | none | 1 | 0 |
| `voiceengine-audition.yml` | P+D | ref | 1 | 1 |

### Site (5)

| Workflow | Triggers | Concurrency | Jobs | Guard refs |
|---|---|---|---|---|
| `kurippu-pages-upgrade.yml` | P+D | ref | 1 | 0 |
| `kurippu-settings-upgrade.yml` | P+D | ref | 1 | 0 |
| `pages.yml` | P+D | global | 2 | 20 |
| `website-usability.yml` | P | ref | 1 | 2 |
| `weeklymoney-page-fix.yml` | P+D | ref | 1 | 1 |

### Frozen historical — do not edit (22)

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
