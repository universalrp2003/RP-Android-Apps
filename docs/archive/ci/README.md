# Historical CI failure excerpts

These are preserved diagnostic evidence, not the current build status.

- [Radio icon candidate compile failure](ci-candidate-radio-failure.md): source `8f52da5`, failed run 40544324236. Resolved by `7de01fe`; subsequent build 40545795673 and public Radio 1.28 publication 40612310475 succeeded. No original log text was removed.

The four `*-appdisabler-0-*.yml` files here are historical publication records, not runnable workflows. Their one-time 0.1.0, 0.2.0 and 0.3.0 tags have already shipped. Do not dispatch them or restore their log-commit steps. Current failures belong in the Actions run summary and retained artifacts.

`publish-weekly-money-1.1.yml` is the retired, branch-bound publisher for Weekly Money 1.1. Weekly Money 1.7 is already public. This archived workflow is not the Daily Collection build.
