# Development handover after Tamilan Keyboard 1.19

**Checkpoint:** main `99b92eb5`, [PR #376](https://github.com/universalrp2003/RP-Android-Apps/pull/376). Publication is complete. No release or rebuild is pending. This is a snapshot, not a release queue or authorization for future changes.

## Starting a new session

1. Read [AGENTS.md](../../AGENTS.md), inspect `git status -sb`, compare with `origin/main` and check `gh pr status`. Use only the branch assigned to that session. Check actual PR state rather than inferring it from old chat notes.
2. Confirm the requested app and current public tag against GitHub Releases, the newest numbered Store feed and [release dates](../../site/release-dates.json). Do not use the older recovery inventory as current versions.
3. Keep unrelated work intact. No builds for a review. For development, work on one app per round. Scope commits **and PR titles** with the appropriate marker from AGENTS.md. Never dispatch an all-app build. Avoid unrelated emulator jobs.

## Public versions at the checkpoint

[Store 0.32](../tamilan-store-0.32-publication-receipt.json) is optional and separate from the 24 regular apps in [catalog v13](../../site/catalog-v13.json). Older feeds intentionally expose subsets. Expense Tracker and Tamil Podcast Player remain archived.

- [Android TV Guard 1.5.11](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tvguard-v1.5.11)
- [Animal Sounds 0.23](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/animal-sounds-v0.23)
- [Daily Collection 1.0](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/daily-collection-v1.0)
- [DailyVault 0.5](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/daily-vault-v0.5)
- [Elderly Launcher 1.8](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/elderly-launcher-v1.8)
- [Kurippu · Note 1.4](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/kurippu-v1.4)
- [Live Guard 3.21](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/live-guard-v3.21)
- [Oor Arivippu 1.1.26](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/oor-arivippu-v1.1.26)
- [Phone to Phone 1.3.6](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/phone-to-phone-v1.3.6)
- [PulseEQ 1.14](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/pulseeq-v1.14)
- [RP Smart Announcer 0.13](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-smart-announcer-v0.13)
- [RP Speech Recognition Engine 0.9](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-speech-recognition-engine-v0.9)
- [RP Vocal Remover Studio 0.1.16](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-vocal-remover-studio-v0.1.16)
- [RP Voice Engine 0.8](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-voice-engine-v0.8)
- [Ramesh Radio 1.33](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/ramesh-radio-v1.33)
- [SMS Guard (குறுஞ்செய்தி காவலன்) 1.1.26](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/sms-guard-v1.1.26)
- [Secret Message 1.2.0](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/secret-message-v1.2.0)
- [Smart File Manager 0.10](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/smart-file-manager-v0.10)
- [Smart Gallery 0.10](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/smart-gallery-v0.10)
- [System App Disabler 0.5.5](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/system-app-disabler-v0.5.5)
- [Tamilan Keyboard 1.19](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamilan-keyboard-v1.19)
- [Vasanthi AI 1.1.6](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/vasanthi-ai-v1.1.6)
- [Voice Notes 1.3.4](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/voice-notes-v1.3.4)
- [Weekly Money 1.7](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/weekly-money-v1.7)

## Tested behaviour and boundaries

- [Keyboard 1.19 receipt](../tamilan-keyboard-1.19-publication-receipt.json): code 29, original candidate run 50485172122. The owner demonstrated colours, shapes, expanded paper and WhatsApp sharing on Redmi 13 5G. No independent hash of the phone installation. Signed upgrade checks from 1.11 passed on Android 8.1 and 15 emulators. [Pages verification](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/50488309167) passed. Do not substitute a later CI rebuild.
- Keep drawing export proportional to the paper, not a fixed square. Expand before drawing to use the larger page. Keep Send and Paste visible. Save to Pictures requires Android 10+. See the [bilingual guide](../../site/tamilan-keyboard-guide.html).
- [Speech Recognition Engine 0.9](../rp-speech-recognition-engine-v0.9-publication-receipt.json) is offline speech **to text** on ARM64; RP Voice Engine is text **to speech**. The keyboard has no microphone or internet permission. Keep the signed inline service, sensitive-field protections, active Tamil/English layout selection and numeric keypad. Stop or a pause inserts text; Cancel discards. Do not reopen another activity or require manual Insert. Earlier Android recognizer attempts failed; mixed/auto selection added delay. Current clips are limited to 20 seconds, not streaming.
- Keep Tamil and English guidance, existing settings and user data. Do not suggest bypassing Play Protect, clearing data or uninstalling as a normal update. Never publish private chats or personal details. New drawing screenshots were not added; request clean, cropped examples if needed.

## Future release checklist

Follow [publishing instructions](../../PUBLISHING.md) and [release rules](../github-release-rules.md). Preserve each package’s signer; Secret Message is separate. Keep secrets out of Git and chat. See the [private backup checklist](PRIVATE-BACKUP-CHECKLIST.md). A repository is not a backup of signing keys.

- Test only the scoped candidate, including upgrade and permission checks. For keyboard changes run `python3 secretmessage/product/tools/update_embedded_keyboard.py --check`. Ask the owner to try the candidate on a phone before publication. Document the actual test limits.
- After explicit approval, pin the exact artifact, source, signer, size and hashes. Use the approved workflow from main after PR review and dry run. Never replay old publication jobs, replace a released asset or retag a release.
- Verify the public asset. Update receipt, digest ledger, Pages mirror pins, bilingual site and guide, relevant compatible catalogs, dates, newest-first order and verification tests. Run `python3 tools/sync_catalog_counts.py` to regenerate README and counts. Edit `tools/render_readme.py` for layout, not the generated README. Run `bash tools/check_repository.sh` with PyYAML available. Merge via PR and verify deployed downloads and feeds, not just the build.
- Monthly release-health checks compare metadata; they are not physical tests or a full dependency audit. Dependabot alerts were enabled by the owner. Do not assume automatic security updates or auto-merge.

## Ideas only — ask before starting

Speech: segmented dictation, configurable silence duration, pause/resume, English accuracy and number formatting. Drawing: zoom, image annotation and text insertion. RP Vision remains paused. None of these is a pending release.
