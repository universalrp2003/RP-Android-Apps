# SMS Guard 1.1.19 / code 25

Publication authorized by the standing "build and publish everywhere" instruction after the four owner-requested modifications; there is no separate owner phone test for these exact bytes. Scope: SMS Guard only, same package `com.universalrp.smsguard` and the established replacement signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`.

What changed against 1.1.18, all four owner-requested modifications:

- The finance tab is gone: Finance Calculation, Finance Privacy Lock, the monthly-spend card, the transaction ledger and the finance engine wiring were deleted from the app (full removal, not a hidden row). SMS Guard no longer reads messages to calculate bank or UPI spending.
- Online HD (cloud) voice is gone: `NeuralCloudVoiceEngine`, the cloud consent storage and its consent UI were deleted; announcements use the phone's built-in system TTS only. The live cloud-voice probe and failover workflows (`sms-live-probe.yml`, `hd-voice-failover.yml`) were removed with it. No message text or audio leaves the phone to be spoken.
- Unsafe links open behind a warning instead of a hard block: the warning shows the full destination and offers **Open Anyway (Risky)**. A risky link can always be opened after the warning — never fully blocked, per the owner's explicit instruction that a good link must not become unopenable.
- The theme now defaults to the white/regular light theme, the same look as Oor Arivippu; the dark theme stays an optional selectable choice in settings and was not removed.

Kept exactly as before: Read Full Normal SMS, Short Announcement for Every SMS, Mute Promotional (-P), Silence Data/Balance/Validity Service SMS, the Voice Announcement master switch, Announce Sender Name Only, Announce OTP sender only, and Blocked & Muted Senders.

## Verification

- Candidate source: this branch at the `[publish-smsguard]` marker commit; the tree's SMS Guard sources are identical to the verified candidate commits `6d2fe49` (feature bundle) and `3e074c0`/`1786a39` (test/website fixes that do not touch `smsguard/`).
- Verify-only publisher runs on this source, both green: [run 48532518431](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48532518431) and [run 48534392856](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48534392856). Each ran `tools/verify_apps_localization.py`, the full smsguard JVM unit suite, release lint, assemble of the single signed release APK, aapt badging (`versionCode='25' versionName='1.1.19'`), non-debuggable and apksigner signer checks, and stopped at the marker gate without publishing.
- Local gate at marker time: `python3 -m unittest discover -s tools/tests` = 1112 tests with only the recorded baseline environment failures (8 release-chain git-tag checks that need fetched tags, 4 PyYAML-missing workflow checks), and `python3 tools/verify_apps_localization.py` exits 0.
- Not installed on a phone: these exact bytes have no physical-device test. Every claim above is a source or CI fact.

Receipt (filled by the publish run): see `docs/sms-guard-1.1.19-publication-receipt.json` after publication and the `## Published — SMS Guard 1.1.19` section in `CHANGELOG.md`.

## Publication complete

Published 2026-12-10T11:31:19Z as release `sms-guard-v1.1.19` by [smsguard-release run 48535720546](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48535720546) from marker commit `9cc8a33`: [`SMS-Guard-v1.1.19.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/sms-guard-v1.1.19/SMS-Guard-v1.1.19.apk), 12,791,772 bytes, SHA-256 `10c76827f850264927ccf3e27d1d380650ec81c39868b7b572752aeefbc1b3b5` (release asset digest verified server-side by the publish step), versionCode 25, signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`. The publish run rebuilt these bytes from the same source as the verified candidate runs; the exact bytes remain not installed on a phone. Receipt: [`sms-guard-1.1.19-publication-receipt.json`](sms-guard-1.1.19-publication-receipt.json).
