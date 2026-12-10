# SMS Guard 1.1.20 / code 26

Publication authorized by the standing "fix both" decision after 1.1.19 shipped two stale About lines (the description still claimed heuristic finance tracking and the privacy card still claimed cloud voice needs separate consent — both features were removed in 1.1.19). Scope: SMS Guard only, same package `com.universalrp.smsguard` and the established replacement signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`.

What changed against 1.1.19:

- The About description now reads "Suspicious-link checks, sender-header analysis and optional voice summaries." — the finance-tracking claim is gone (Tamil line corrected to match).
- The SMS-only privacy card now says voice announcements use the phone's built-in speech engine instead of claiming cloud voice needs separate consent (Tamil line corrected to match).
- Nothing else changed: finance features stay removed, cloud HD voice stays removed, unsafe links keep the warning with Open Anyway (Risky), and the white/light default theme with optional dark stays as published in 1.1.19.

## Verification

- Candidate source: this branch at the prep commit `739cb9c5` (version bump, copy fixes, pins); the marker commit adds only this document.
- Verify-only publisher run on this source, green: [run 48574172100](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48574172100). It ran `tools/verify_apps_localization.py`, the full smsguard JVM unit suite, release lint, assemble of the single signed release APK, aapt badging (`versionCode='26' versionName='1.1.20'`), non-debuggable and apksigner signer checks, and stopped at the marker gate without publishing.
- Local gate at marker time: `python3 -m unittest discover -s tools/tests` = 1112 tests with only the recorded baseline environment failures (4 PyYAML-missing workflow checks), and `python3 tools/verify_apps_localization.py` exits 0.
- Not installed on a phone: these exact bytes have no physical-device test. Every claim above is a source or CI fact.

Receipt (filled by the publish run): see `docs/sms-guard-1.1.20-publication-receipt.json` after publication and the `## Published — SMS Guard 1.1.20` section in `CHANGELOG.md`.
