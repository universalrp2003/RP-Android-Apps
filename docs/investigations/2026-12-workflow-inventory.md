# Workflow cleanup: 212 → 111 files

Done 5 December 2026. This replaces the earlier decision-only version of this document.

## Three counts, not one

Two earlier passes got this wrong in opposite directions, so the distinction is spelled out first.

| Kind | Definition | Status |
|---|---|---|
| **Unreachable** | `push`-only, every branch a dead `arena/*` name, **no `workflow_dispatch`** | **101 deleted** |
| **Manual tool** | push to a dead `arena/*` branch, **but also `workflow_dispatch`** | **61 kept** |
| **Live** | pushes to `main` | **29 kept** |
| **No push trigger at all** | `workflow_dispatch` / `schedule` only | **21 kept** |

That accounts for all 212: 101 + 61 + 29 + 21. After the cleanup, 111 files remain, and **not one of
them is unreachable** — every surviving workflow can be started by something: a push to `main`, the
Run button, or a cron schedule.

The first audit said "188 permanently dormant", which swept live release paths into the delete pile —
`build-apk.yml`, `pages.yml` and every per-app release workflow were in it. The second said "162
dormant", which was right about branches but still ignored the Run button: 61 of those 162 are
manual tools that a human can still start today. Only the 101 with no dispatch trigger are genuinely
dead code.

## What was deleted

101 files, 7,111 lines. They are all one-shot "publish exactly this commit" jobs, one-off research
probes, and per-candidate verification runs whose branches were deleted when the work landed. All are
recoverable with `git log --diff-filter=D -- .github/workflows/`, and every one is named in the
commit.

Deleting them removed no capability, because a `push:` trigger bound to a branch that no longer
exists cannot be fired by anything.

## What was deliberately kept

- **61 dispatchable workflows.** `new-apps-public-release.yml`, `appdisabler-phone-fixture.yml`,
  `radio-catalogue-audit.yml`, the `kurippu-*` set, `store-018/019/020-candidate`, the `publish-*`
  one-shots with a Run button, and so on. These still work; they are simply started by hand. The
  hygiene test now asserts that a dead push trigger alone never marks a workflow as dead.
- **Everything that triggers on `main`**, including all release paths and `build-apk.yml` (1,808
  lines).
- **69 per-version release receipts** in `tools/` (`publish_liveguard_*.py`,
  `promote_verified_*.py`, `inspect_*`, `run_*_native`, `verify_*`). They lost their only workflow
  caller but they *are* the audit trail: each hard-asserts the commit, artifact name, SHA-256,
  permission delta and release body of one shipped release. Removing them would delete evidence, not
  code. See `docs/investigations/2026-12-one-off-scripts.md`.
- **25 device-gated tools** (emulator smoke tests, Shizuku labs, BirdNET research probes). They need
  a phone or emulator, so CI never ran them anyway; a human does.

## The five tests that had to change

Five tests read a deleted workflow file directly. Their failure was the useful part of this cleanup:
each asserted a property of a *one-off candidate pipeline* that no longer exists.

| Test | What changed |
|---|---|
| `test_liveguard_294_scope` | workflow assertions now conditional; the native gate assertions (the part that governs behaviour) still run |
| `test_liveguard_295_corrections` | same |
| `test_oor_about_guide` | skips with a reason; the compile/lint-only contract is still enforced for live builds |
| `test_keyboard_1_0_publication` | accepts "disabled with `if: ${{ false }}`" or "retired", rejects re-enabling |
| `test_keyboard_1_1_publication` | same |

Nothing was weakened to make a green suite: in every case the workflow-specific assertion described
a pipeline that is gone, and the assertions about shipped artefacts, receipts and native test gates
are untouched and still passing.

## Doc references repaired

`secret-message-signing-key.yml` was deleted (it was a one-time key-generation job, correctly
not dispatchable now that the key exists). Three documents cited it by path as if it were live:

- `secretmessage/wifi-test/README.md`
- `docs/secret-message-security-design.md`
- `docs/source-migration.md`

All three now say the job was one-time and has been retired. The certificate fingerprint and the
"MUST remain a no-op / never replace the key" warning are unchanged. `build-apk.yml` still lists the
path under `on.push.paths`; that is a harmless trigger filter, not a dependency, and was left alone.

## What is enforced now

`tools/tests/test_workflow_hygiene.py` (6 tests):

- the unreachable backlog is frozen at **0** — any new push-only workflow bound to dead `arena/*`
  branches fails the suite;
- the live release paths must still exist and must never be classified as dead;
- dispatchable workflows must never be classified as dead (the check that keeps the 61 safe);
- every surviving workflow parses as YAML with a `name`;
- every surviving workflow declares `permissions:` — 111 of 111.

## Remaining backlog

Nothing requires action. The 69 receipts and 25 device tools are kept on purpose. The one
outstanding recommendation for *future* releases is to add capability to `build-apk.yml` or use
`phone-to-phone-publish.yml` (`workflow_dispatch` with explicit tag / sha256 / run-id inputs) instead
of a new one-shot file per version — which is exactly what this cleanup would have prevented if it
had existed earlier.
