# The per-version scripts: 80 files, 5,300 lines, and why they are not refactored

Measured 5 December 2026 at `d772448`. Investigation only — nothing was deleted or merged.

## What is there

148 scripts are invoked from workflows that can never run again (the dormant 162). Two very
different things are mixed in that number, and the audit item "one-off scripts" was really asking
about one of them:

| Kind | Count | Is it dead? |
|---|---|---|
| Per-version release receipts (`publish_*`, `promote_verified_*`, `inspect_*`, `run_*_native`) | 41 | 5,300 lines. **No — see below** |
| Reusable but device-gated tools (emulator smoke tests, Shizuku labs, radio reference fetchers) | 68 | No. They need a phone/emulator, so CI never runs them; a human does |
| Genuinely finished research probes (`animalvoice/research/probe_birdnet_*`) | ~7 | Effectively yes — results are in `docs/` |

## The 41 per-version receipts

`tools/publish_liveguard_312.py` and `tools/publish_liveguard_313.py` differ in eleven lines out of
78, and every difference is a constant: the tag, the APK name, the approval JSON path, the artifact
name, the asserted version, and the version it compares permissions against. That looks like an
obvious refactor into one parameterised tool, and that refactor would be a mistake.

Each script **is** the receipt for one release. It hard-asserts:

- the exact commit the source was captured at, via `git diff --exit-code` against an approval file;
- the artifact name and its SHA-256;
- that the APK is not `application-debuggable`;
- that its permission set is **identical** to the previously published version;
- that the release body exactly equals the checked-in `releases/*.md`.

Rewriting a shipped receipt into a shared tool with parameters would destroy the property that
makes it useful: that the file which is on disk is the file that ran. And the duplication is a
feature when reading a release — you can diff two adjacent versions and see the whole delta.

## What *was* missing, and is now checked

Nothing verified the chain. `publish_liveguard_312.py` compares against **3.05**, not 3.11, because
3.06–3.11 were never tagged — a fact you could only discover by running `git tag` and reasoning
about it. A typo in that one number would have made a shipped release receipt wrong while still
passing every test in the repository.

`tools/tests/test_publish_script_chain.py` now checks, for every `publish_liveguard_*.py`:

- the release tag it names actually exists in this repository;
- the tag agrees with the version in the filename;
- the "previous public version" it asserts against is a real, strictly earlier tag;
- **no published version is silently skipped between the two** — the check that would have caught
  3.06–3.11 being invisible;
- the script verifies the working tree is clean before publishing.

## Recommendation for the owner

1. **Keep the receipts.** They are cheap, they are the audit trail, and they are append-only.
2. If the pile ever becomes annoying, move the superseded ones into `tools/receipts/` in one move
   commit rather than deleting them — the paths are cited in `docs/published-release-digests.md`.
3. The 68 device-gated tools deserve a one-line note each at the top saying what hardware they
   need, so the next person does not assume they are broken because they never run in CI. That is
   a mechanical edit and was not done here.
4. For *new* releases, the pattern that ages well is `phone-to-phone-publish.yml`: `workflow_dispatch`
   with explicit inputs (tag, expected sha256, source run id) instead of a new file per version.
