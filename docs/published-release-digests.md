## Live Guard 3.24 · 1 January 2027

`CleanSweep-v3.24.apk` · 2,924,168 bytes · SHA-256 `138199c54f80cbcb0aaef0eedb929f02eea9f6609d5c2c18f3856cb6f99fa58f` · [verified publication](live-guard-3.24-publication-receipt.json)

- Published 2027-01-01T10:36:49Z (release 506365212, asset 983175505) by [Build APK run 53125483881](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/53125483881) (`build-apk.yml` dispatched from `main` at merge `ab02f04` of [PR #606](https://github.com/universalrp2003/RP-Android-Apps/pull/606) with `app=cleaner publish=true`). GitHub's own asset digest was compared byte-for-byte against the APK that run built.
- Code 129, `minSdk 26`, `targetSdk 36`, package `com.universalrp.cleansweep`. **0 dangerous permissions added** over `live-guard-v3.23` — the manifest is untouched — so the permission-delta gate needed no device-install record, and `releases/latest-tag.txt` already named the published 3.23 as its baseline.
- This release is the Daily Prices repair. The reader rebuilt the parsed `items` array through a second `JSONArray(…)` call, and Android's own `org.json` resolves that to an empty copy, so the price screen had nothing to show. It also printed the rupee sign twice per row, rendered a published JSON null as the word `null`, fetched nothing until you tapped Refresh, and *Preview speech* checked only the evening gold/silver window. `tools/fetch_daily_prices.py` gained per-10 g / per-1 kg bullion conversion with BankBazaar Tamil Nadu fallbacks, and the number pattern finally reads a price without cents — which is why small onion was `null` on every day since the feature shipped.
- **The owner installed the candidate APK for source `6695356` ([run 53123777917](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/53123777917)) on a phone and screenshotted the price screen working: 11 items, `₹107.74 /L`, `₹99.55 /L`, `₹48.41 /kg`, bullion and small onion as `Unavailable — —`.** The published zip is a rebuild of those same sources, so these bytes are the installed file's twin rather than the installed file; CI compiled, unit-tested, regression-gated (107 suites / 1108 declarations), badging-verified and hash-verified them.
- Not verified on hardware: the in-app update from 3.23, and the two bullion publishers' current markup — the first re-run after publication ([daily prices run 53126669330](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/53126669330), 10:37 UTC) proved the conversion end to end by publishing silver at `₹230.42 /g` from IBJA's per-1 kg quote while gold stayed null on a market holiday.
- After publication the same run exposed a producer mis-read that is **not** in these bytes: with `PRICE` able to read whole rupees, Koyambedu's mandi range table answered `₹64` for tomato, onion *and* potato at once. The pointer sweep therefore asks the government FCAI table first for every grocery item and makes `validate()` reject a number that three grocery items share from one source, so a cell read across a column boundary can never be spoken as a price. 3.24 itself is unaffected — an item with no credible number already shows `Unavailable`.
- Bilingual notes: [`releases/live-guard-v3.24.md`](../releases/live-guard-v3.24.md). `releases/latest-tag.txt` advanced to `live-guard-v3.24` for the next permission delta.

## Site Ledger 1.0 · 1 January 2027

`Site-Ledger-v1.0.apk` · 11,713,875 bytes · SHA-256 `43c3b56bad3ad22c02601a6587d8750cf81c3b30312a6eb0824e333e76b5340a` · [release](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/site-ledger-v1.0) · [verified publication](site-ledger-1.0-publication-receipt.json) · exact signed candidate (run 53122552131, artifact 18395041347) promoted without rebuilding by [run 53123103789](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/53123103789); no physical-phone installation or Play Protect clearance is claimed.

## Live Guard 3.23 · 1 January 2027

`CleanSweep-v3.23.apk` · 2,923,652 bytes · SHA-256 `5f9bd6233099c318197743811c5e8d090f264adfa23aed1ba8b0c3e888429714` · [verified publication](live-guard-3.23-publication-receipt.json)

- Published 2027-01-01T09:00:07Z (release 506294604, asset 982797625) by [Build APK run 53114327742](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/53114327742) (`build-apk.yml` dispatched from `main` at merge `1af1a6cf4` of PR #603 with `app=cleaner publish=true`). GitHub's own asset digest was compared byte-for-byte against the APK built in that run, which is why this line names 5f9bd623 rather than the candidate digest `afc4e53b…` recorded for source `b6dfe3ce3` in [run 53111043922](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/53111043922): same 2,923,652 bytes, repacked zip timestamps.
- Code 128, `minSdk 26`, `targetSdk 36`, package `com.universalrp.cleansweep`. **0 dangerous permissions added** over `live-guard-v3.22` — the manifest is unchanged — so the permission-delta gate needed no device-install record; the baseline it compares against had to be corrected first ([PR #604](https://github.com/universalrp2003/RP-Android-Apps/pull/604)), because `releases/latest-tag.txt` still pointed at `pulseeq-v1.15`.
- This release **removed a feature before shipping it**: the floating on-screen magnifier lens built on this branch (`da0db862b`) was deleted again in `b6dfe3ce3`. Android 16 presents a per-session "share one app" MediaProjection consent dialog, so a lens that must follow a finger would interrupt every reading. Six files unlinked, every manifest/VM/settings/boot reference stripped, and `tools/tests/test_liveguard_323_review_contracts.py` now fails if any of it returns.
- The exact published bytes were **not installed on a phone**; CI compiled, unit-tested, regression-gated (106 suites / 1096 declarations), badging-verified and hash-verified them. Not verified on hardware: the six-hour feed cooldown, the Google News district feed response shape, spoken bulletins on a real voice engine, the price sheet against live publishers, `FlowRow` wrapping at large font scales, and the in-app update from 3.22.
- Bilingual notes: [`releases/live-guard-v3.23.md`](../releases/live-guard-v3.23.md). `releases/latest-tag.txt` advanced to `live-guard-v3.23` for the next permission delta.

## RP Astrology 0.8.27

- [RP-Astrology-v0.8.27.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-v0.8.27/RP-Astrology-v0.8.27.apk): 12,451,474 bytes; SHA-256 `90e89044aebd35b12c0e8b8c4718224fe6dac7d0517ae2685092a1b88a577cc2`; code 54. [Release](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-astrology-v0.8.27) · notes: `releases/rp-astrology-v0.8.27.md`
- Published 2027-01-02T02:34:22Z (release 507157491, asset 987192595) by [run 53235774172](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/53235774172) (`rp-astrology-release.yml` dispatched from `main` with `publish=true` on merge `5c44187` of PR #615). The size and SHA-256 were read from the release API after publication.
- The candidate run for source `2f019a3` (`53232501915`) passed before the merge, and the owner verified that candidate on a phone (Full-Screen Dual View gestures, 3D tilt, procedural zoom, HUD layout).

## RP Astrology 0.8.23

- [RP-Astrology-v0.8.23.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-v0.8.23/RP-Astrology-v0.8.23.apk): 12,385,938 bytes; SHA-256 `96d09f24ca28b1ae776e898aa93b2d062b8aa1a8bf34cdf751b237868733e6ec`; code 50. [Release](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-astrology-v0.8.23) · notes: `releases/rp-astrology-v0.8.23.md`
- Published 2027-01-01T15:34:12Z (release 506614104, asset 984457814) by [run 53158761683](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/53158761683) (`rp-astrology-release.yml` dispatched from `main` with `publish=true` on merge `87ffab3` of PR #613). The size and SHA-256 were read from the release API after publication.
- The candidate run for source `7acd09a` (`53154998997`) passed before the merge, and the owner verified that candidate on a phone. Test count: the unit suite runs in CI; the total is recorded in that run's log.

## RP Astrology 0.8.22

- [RP-Astrology-v0.8.22.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-v0.8.22/RP-Astrology-v0.8.22.apk): 12,353,214 bytes; SHA-256 `7e7d537d4fb56f5112930a98f65645442f7d7a8dcf2ee8c08c8b5122e8b2bf88`; code 49. [Release](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-astrology-v0.8.22) · notes: `releases/rp-astrology-v0.8.22.md`
- Published 2026-12-31T14:26:45Z (release 505458548, asset 978484177) by [run 52980784826](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52980784826) (`rp-astrology-release.yml` dispatched from `main` with `publish=true` on merge `b27eba0` of PR #601). The size and SHA-256 were read from the release API after publication.
- The candidate run for source `d46658a` (`52979432791`) passed before the merge. Test count: the unit suite runs in CI; the total is recorded in that run's log.

## RP Astrology 0.8.20

- [RP-Astrology-v0.8.20.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-v0.8.20/RP-Astrology-v0.8.20.apk): 12,304,062 bytes; SHA-256 `9b9377746c532286c62504de06263c122cd695aee11ef8e13418981e3de57097`; code 47. [Release](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-astrology-v0.8.20) · notes: `releases/rp-astrology-v0.8.20.md`
- Published 2026-12-31T08:54:08Z (release 505123017, asset 976984168) by [run 52933938493](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52933938493) (`rp-astrology-release.yml` dispatched from `main` with `publish=true` on source `73f3566`). The size and SHA-256 were read from the release API after publication.

## RP Astrology 0.8.19

- [RP-Astrology-v0.8.19.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-v0.8.19/RP-Astrology-v0.8.19.apk): 12,287,674 bytes; SHA-256 `4b5dd11257694f716867be034485e9a6f449e7d72a0862a06195bb512f3bf788`; code 46. [Release](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-astrology-v0.8.19) · notes: `releases/rp-astrology-v0.8.19.md`
- Published 2026-12-31T07:23:34Z (release 505043288, asset 976616356) by [run 52922414191](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52922414191) (`rp-astrology-release.yml` dispatched from `main` with `publish=true` on source `ff0a686`). The public asset's size and SHA-256 were read from the release API after publication and match the values above.

## RP Astrology 0.8.18

- [RP-Astrology-v0.8.18.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-v0.8.18/RP-Astrology-v0.8.18.apk): 12,271,290 bytes; SHA-256 `5a1d736796499e058fe57d96e7214157b1454d1bb7600e92762ecc3b2747b842`; code 45. [Release](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-astrology-v0.8.18) · notes: `releases/rp-astrology-v0.8.18.md`
- Published 2026-12-31T05:34:48Z (release 504956257, asset 976182574) by [run 52908601629](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52908601629) (`rp-astrology-release.yml` dispatched from `main` with `publish=true` on source `6c1817f`): the workflow ran the unit suite (264 tests), release lint, the signed release build, `aapt` badging on `versionCode='45' versionName='0.8.18'`, the signer check and `tools/verify_release_signing_policy.py --fresh-install`, then published the APK it built. The public asset's size and SHA-256 were re-read from the release API after publication and match the values above. The pre-merge candidate ([run 52906637318](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52906637318)) passed the unit suite, the NDK Swiss Ephemeris build, the permission gate and the Android 15 emulator engine test.
- **No physical-phone test of these bytes is recorded.** The contrast tokens, the re-drawn place rows and the shorter BTR tab header were never seen on a device; what is verified is the arithmetic of every colour pair and the structure of the picker, both pinned by tests.

## RP Astrology 0.8.17

- [RP-Astrology-v0.8.17.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-v0.8.17/RP-Astrology-v0.8.17.apk): 12,271,362 bytes; SHA-256 `c663411541a80ea979f5c62ec39e31f17fa864b3e01ed695b2002f28f6933116`; code 44. [Release](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-astrology-v0.8.17) · notes: `releases/rp-astrology-v0.8.17.md`
- Published 2026-12-31T03:46:19Z (release 504873713, asset 975760414) by [run 52895512253](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52895512253) (`rp-astrology-release.yml` dispatched from `main` with `publish=true` on source `94b5384`): the workflow ran the unit suite, release lint, the signed release build, `aapt` badging on `versionCode='44' versionName='0.8.17'`, the signer check and `tools/verify_release_signing_policy.py --fresh-install`, then published the APK it built. The public asset's size and SHA-256 were re-read from the release API after publication and match the values above. The pre-merge candidate ([run 52894215863](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52894215863)) also passed the unit suite (255 tests), the NDK Swiss Ephemeris build, the permission gate and the Android 15 emulator engine test.
- [RP-Astrology-v0.8.16.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-v0.8.16/RP-Astrology-v0.8.16.apk): 12,254,982 bytes; SHA-256 `daa5f1edf42fa5baa1af751b705192917321188e4e37b8b97a23cf28071f13c0`; code 43. [Release](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-astrology-v0.8.16) · notes: `releases/rp-astrology-v0.8.16.md`
- Published 2026-12-31T00:52:36Z (release 504726804, asset 975066258) by [run 52873188337](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52873188337) (`rp-astrology-release.yml` dispatched from `main` with `publish=true` on source `dee9e4a`): the workflow ran the unit suite, release lint, the signed release build, `aapt` badging on `versionCode='43' versionName='0.8.16'`, the signer check and `tools/verify_release_signing_policy.py --fresh-install`, then published the APK it built. The public asset's size and SHA-256 were re-read from the release API after publication and match the values above. The pre-merge candidate ([run 52872088566](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52872088566)) also passed the unit suite (240 tests), the NDK Swiss Ephemeris build, the permission gate and the Android 15 emulator engine test.
- **No physical-phone test of these bytes is recorded.** The rebuilt Live 3D Sky and the new confidence line under the KP Brain percentage were not looked at on a phone.

## RP Astrology 0.8.15

- [RP-Astrology-v0.8.15.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-v0.8.15/RP-Astrology-v0.8.15.apk): 12,238,598 bytes; SHA-256 `1080307dc094a8311980bddd2c9c330ffc3abd3b26780bf1e766b2fe1c2e8a43`; code 42. [Release](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-astrology-v0.8.15) · notes: `releases/rp-astrology-v0.8.15.md`
- Published 2026-12-30T23:49:10Z (release 504668450, asset 974782541) by [run 52864314888](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52864314888) (`rp-astrology-release.yml` dispatched from `main` with `publish=true` on source `c07bfd4`): the workflow ran the unit suite, release lint, the signed release build, `aapt` badging on `versionCode='42' versionName='0.8.15'`, the signer check and `tools/verify_release_signing_policy.py --fresh-install`, then published the APK it built. The public asset's size and SHA-256 were re-read from the release API after publication and match the values above. The pre-merge candidate ([run 52794537445](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52794537445)) also passed the unit suite, the NDK Swiss Ephemeris build, the permission gate and the Android 15 emulator engine test.
- **No physical-phone test of these bytes is recorded.** The new 5-Gate badge was not looked at on a phone, and the PDF section was not opened.

## Voice Notes 1.3.5

- [Voice-Notes-v1.3.5.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/voice-notes-v1.3.5/Voice-Notes-v1.3.5.apk): 1,952,870 bytes; SHA-256 `913c2f27977a5024377a17ae6160bb9730d292f73b375fbb061139b45102b1fe`; code 9.
- Published 2026-12-30T12:45:20Z (release 503917791, asset 971647975) by [run 52751747965](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52751747965) (`[publish-voicenotes]`): deterministic unit tests, lint and signed build in the publish workflow, then published; the public asset digest matches the built APK. The separate live HD playback lane was not part of this publication proof. Notes: `releases/voice-notes-v1.3.5.md`. No physical-phone test of these bytes is recorded.

## DailyVault 0.6

- [DailyVault-v0.6.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/daily-vault-v0.6/DailyVault-v0.6.apk): 1,313,236 bytes; SHA-256 `544750a851eb7c15ec539fdc756f86947971366398cd9614cf334e5a8f2b8936`; code 6.
- Published 2026-12-30T12:20:39Z (release 503888776, asset 971523973) by [run 52746514229](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52746514229) (`[publish-dailyvault]`): full Python suite (1293 tests), signed build, package/version/signer badging verified, exact APK exercised on the Android 15 emulator in the same workflow, then published; the public asset digest matches the built APK. Notes: `releases/daily-vault-v0.6.md`. No physical-phone test of these bytes is recorded.

## PulseEQ 1.15

- [PulseEQ-v1.15.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/pulseeq-v1.15/PulseEQ-v1.15.apk): 1,449,946 bytes; SHA-256 `8d7f5317949636fcfee5e5d184036161d1b5f0ee41e5c404de34515ea7af9e70`; code 16. [Authorization](pulseeq/approved-1.15.json)
- Published without rebuilding from signed candidate run 52619258371 by publisher run 52620444905, after verify-only run 52620310914. The exact bytes passed the publisher's run, artifact, receipt, signer and badging assertions, plus CI unit tests and the 1.14 to 1.15 permission-delta check in the candidate lane. No phone or TV install of this exact build is recorded.

## Kurippu 1.5

- [Kurippu-v1.5.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/kurippu-v1.5/Kurippu-v1.5.apk): 1,206,530 bytes; SHA-256 `67f5652bca8291ad3b9530c233afedefb87b76b0af6cb2b5524b4a833658300c`; code 12. [Authorization](kurippu/approved-1.5.json)
- Published without rebuilding from signed candidate run 52591715133 by promotion run 52593794350, after the emulator-verified 1.4 to 1.5 in-place upgrade (notes, totals and calculator history preserved). No physical-phone test of this exact build is recorded.

## Secret Message 1.3.1 — CI-built, signed and published 29 December 2026

- [Secret-Message-v1.3.1.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/secret-message-v1.3.1/Secret-Message-v1.3.1.apk): 40,597,933 bytes; SHA-256 `9b495320492bdc18c7435ee7f03b5226eda4c6e06c1373b3709711008ff02c3d`; code 9.
- Published 2026-12-29T12:00:48Z (release 502324048, asset 964839954) by run 52511196528 (dispatch on `main`, `publish=true`): built, signed, unit-tested (358 tests) and exercised in the Android 15 emulator in the same workflow, then published and digest-verified against the built APK. Release APKs are now ARM-only (arm64-v8a/armeabi-v7a abiFilters), roughly half the 1.3.0 size. Not physical-device tested. [Release notes](../secretmessage/releases/secret-message-v1.3.1.md).

## Phone to Phone 1.3.7 — exact signed candidate published without rebuilding

- [Phone-to-Phone-v1.3.7.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/phone-to-phone-v1.3.7/Phone-to-Phone-v1.3.7.apk): 74,763,386 bytes; SHA-256 `2b9030082d6e5bffc1de2f61461d2127e111dca9f491663b465af09079587768`; version 1.3.7, code 11, minimum Android 10 (API 29); signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`.
- Exact signed candidate from [run 52511196528](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52511196528), artifact `phone-to-phone-signed-candidate-1687` (`18140189186`), published without rebuilding by [run 52516175535](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52516175535). The publisher re-downloaded the artifact, verified size/hash/package/version/minimum SDK/non-debuggable/v2 signer, verified the draft asset digest, then published and re-verified the public asset. Release `502325511`, APK asset `964845865`, checksum asset `964845870`, public `2026-12-29T12:02:00Z`. [Receipt](phone-to-phone-1.3.7-publication-receipt.json).
- CI passed 358 shared-app JVM tests, the separate Phone to Phone JVM suite, signing, Android 15 smoke and Android 10 download checks; the release APK is ARM-only (arm64-v8a/armeabi-v7a). No physical-device test was reported for 1.3.7. [Release notes](../secretmessage/phone-to-phone/releases/phone-to-phone-v1.3.7.md).

## Tamilan Keyboard 1.21

- [Tamilan-Keyboard-v1.21.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/tamilan-keyboard-v1.21/Tamilan-Keyboard-v1.21.apk): 927,038 bytes; SHA-256 `b398ab7d76bb9a800ec9b91436f29193c21a1987a91bd17eb10a4eaef5b60615`; version 1.21, code 31; signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`. [Receipt](tamilan-keyboard-1.21-publication-receipt.json)
- Published 2026-12-25T15:17:24Z (release 497444216, asset 941262696) by publisher run 51805763444 (dispatch on `main`, `publish=true`) after verify-only run 51805643724. Exact signed candidate from run 51801538154 (artifact 17855273064, source `97dd8b6aa97fd512781563ca647ac623422123a2`), published without rebuilding; the published asset digest matches the candidate. The owner installed these exact bytes on a Redmi phone on 25 December 2026 and reported the draw-pad Save/Share row working perfectly (drawing sent from WhatsApp; keyboard back at the bottom with the original −/+ height buttons after the free-resize slider and free move were removed in PR #492). Installed bytes not independently hashed. Authorization record: `docs/tamilan-keyboard-1.21-authorization.json`; notes: `releases/tamilan-keyboard-v1.21.md`.

## Tamilan Keyboard 1.20

- [Tamilan-Keyboard-v1.20.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/tamilan-keyboard-v1.20/Tamilan-Keyboard-v1.20.apk): 926,710 bytes; SHA-256 `b74205125a997f60d38eca52c0e9ba15a681da636ca83886e3411db444fcf1c3`; version 1.20, code 30; signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`. [Receipt](tamilan-keyboard-1.20-publication-receipt.json)
- Published 2026-12-25T11:19:52Z (release 497247865, asset 940218520) by publisher run 51776823555 (dispatch on `main`, `publish=true`) after verify-only run 51776580321. Exact signed candidate from run 51774309543 (artifact 17845075847, source `23d80a84fd1a7f36ee7f915b1c96e48696236a5d`), published without rebuilding; the published asset digest matches the candidate. The owner tested the feature-identical Stage 1 + Stage 2 build on a Redmi phone on 25 December 2026 (keyboard directly above the navigation buttons with no double gap; live offline voice words in English and Tamil; final text retained after the fix); the exact 1.20 bytes differ only by the version bump and bundle staging and were not installed on the phone. Authorization record: `docs/tamilan-keyboard-1.20-authorization.json`; notes: `releases/tamilan-keyboard-v1.20.md`.

## RP Speech Recognition Engine 0.10

- [RP-Speech-Recognition-Engine-v0.10.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-speech-recognition-engine-v0.10/RP-Speech-Recognition-Engine-v0.10.apk): 265,627,800 bytes; SHA-256 `151eff96e97549e376ec8e4bbcba92069fc40f122018242a9175b4507aa167e1`; code 10. [Receipt](rp-speech-recognition-engine-v0.10-publication-receipt.json)
- Published 2026-12-25T11:18:56Z (release 497246917, asset 940213160) by publisher run 51776670641 (dispatch on `main`, `publish=true`) after verify-only run 51776489028. Published without rebuilding from candidate run 51758845377 (artifact 17838096855, source `b274720917c9be0d87f3dc557a2fb76ba94d5c3d`); the published asset digest matches the candidate. The owner installed these exact bytes on a Redmi phone on 25 December 2026 and dictated English and Tamil sentences with live offline words appearing while speaking. Pins: `docs/rp-speech-recognition-engine-v0.10-publication-pins.json`; notes: `releases/rp-speech-recognition-engine-v0.10.md`.

## Secret Message 1.3.0 — owner-tested candidate, CI-rebuilt publish

- [Secret-Message-v1.3.0.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/secret-message-v1.3.0/Secret-Message-v1.3.0.apk): 78,801,832 bytes; SHA-256 `5326ddee64c14c8555402b98174cbc3b9dad88b1cb7a481d395b1e45408bbc31`; code 8.
- Published 2026-12-24T05:35:09Z (release 495672126, asset 932574831) by run 51514693222 (dispatch on `main`, `publish=true`): built, signed, unit-tested and exercised in the Android 15 emulator in the same workflow, then published and digest-verified against the built APK. Candidate run 51467635019 (source `7d29e45f17185659e0212ea050324c0a4a7979eb`) was device-tested by the owner on 24 December 2026 (Play Protect scan passed; messages and a hand-drawn message exchanged and viewed; About shows 1.3.0); the `secretmessage/` tree is identical between the candidate source and the publish source. [Release notes](../secretmessage/releases/secret-message-v1.3.0.md); the notes' checksum block was appended from the verified published digest after the run.

## Smart Gallery 0.11 — owner-tested exact candidate bytes

- [Smart-Gallery-v0.11.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/smart-gallery-v0.11/Smart-Gallery-v0.11.apk): 8,815,115 bytes; SHA-256 `c31259c97d55db30aad79d110018839907dc74e0edb9411c31c3e7d8c6a496ce`; code 11. Published 2026-12-24T05:06:01Z (release 495648520, asset 932464263) by run 51514584710 (dispatch on `main` at `1644724b`), after verify-only run 51514513581. Exact candidate bytes from run 51511075341 (artifact 17737004678, source `1229e21497a60e635d70b899097e5faf7129c141`), published without rebuilding; the published asset digest matches the candidate. The owner device-tested these exact bytes on one phone on 24 December 2026 (Play Protect passed; Settings shows 0.11 after the hardcoded-version fix; scroll retention fixed after the first candidate's device test). Authorization record: `docs/smart-gallery-v0.11-publication-authorization.json`; notes: `releases/smart-gallery-v0.11.md`.

## Ramesh Radio 1.35

- [Ramesh-Radio-v1.35.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/ramesh-radio-v1.35/Ramesh-Radio-v1.35.apk): 2,774,741 bytes; SHA-256 `f27eb7adb96dc356e63a951e2500a6ddfd8f8c10838bf607b5910f59e578c0f4`; code 35. [Receipt](ramesh-radio-v1.35-publication-receipt.json)
- Published without rebuilding from signed candidate run 52581734839 by promotion run 52584614400. No physical-phone test of this exact build is recorded.

## Ramesh Radio 1.34

- [Ramesh-Radio-v1.34.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/ramesh-radio-v1.34/Ramesh-Radio-v1.34.apk): 15,248,932 bytes; SHA-256 `1080eda0fe507e9147a24a01c119e1af21882175a853c836dc810b42bad8d774`; code 34. [Receipt](ramesh-radio-v1.34-publication-receipt.json)
- Published without rebuilding from signed candidate run 50612027293 by promotion run 50615007856. The owner reported version 1.34 works on one phone; installed bytes were not independently hash-matched.

## RP Speech Recognition Engine 0.9

- [RP-Speech-Recognition-Engine-v0.9.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-speech-recognition-engine-v0.9/RP-Speech-Recognition-Engine-v0.9.apk): 266,283,574 bytes; SHA-256 `8d74c92d13cc092c1151e92fb4e21ffacb1954a055923657044d88ef7f38cc9f`; code 9. [Receipt](rp-speech-recognition-engine-v0.9-publication-receipt.json)

## Tamilan Keyboard 1.19

- [Tamilan-Keyboard-v1.19.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/tamilan-keyboard-v1.19/Tamilan-Keyboard-v1.19.apk): 940,418 bytes; SHA-256 `7b2cd6c5c008d332bd26433396abebcab428b946af46d5a24b242f967cf68d09`; version 1.19, code 29; signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`. [Receipt](tamilan-keyboard-1.19-publication-receipt.json)

## Phone to Phone 1.3.6 — persistent TURN and observed connection evidence

- [Phone-to-Phone-v1.3.6.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/phone-to-phone-v1.3.6/Phone-to-Phone-v1.3.6.apk): 113,115,827 bytes; SHA-256 `0d11015010cb84e9f71798dd1664ffe4caa70164e16f882744bf0b76162fff0b`; version 1.3.6, code 10, minimum Android 10 (API 29); signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`.
- Exact signed candidate from [run 48056892945](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48056892945), artifact `phone-to-phone-signed-candidate-1405` (`16167176204`), published without rebuilding by [run 48062174756](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48062174756). The publisher re-downloaded the artifact, verified size/hash/package/version/minimum SDK/non-debuggable/v2 signer, verified the draft asset digest, then published and re-verified the public asset. Release `473718824`, APK asset `850411366`, checksum asset `850411371`, public `2026-12-08T12:41:43Z`. [Receipt](phone-to-phone-1.3.6-publication-receipt.json).
- CI passed 358 shared-app JVM tests, the separate Phone to Phone JVM suite, four-ABI native builds, signing, Android 15 smoke and Android 10 download checks. The owner reported a physical voice/video pass and a BSNL fibre call on 8 December 2026; the exact installed APK hash was not captured, and a camera-less TV does not prove two-camera video. [Release notes](../secretmessage/phone-to-phone/releases/phone-to-phone-v1.3.6.md).

## Tamilan Keyboard 1.11 — owner-tested 75% draw-pad release

- [Tamilan-Keyboard-v1.11.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/tamilan-keyboard-v1.11/Tamilan-Keyboard-v1.11.apk): 193,952 bytes; SHA-256 `eda826c15f9730e16abfdd4a64e74fae9ff515bf545df9567a0972a07f8a8b58`; version 1.11, code 21; signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`.
- Built and exercised in the Android 8.1 and 15 emulators in [run 48087519789](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48087519789) (artifact 16180711695). The owner installed this exact signed APK, confirmed the 75% draw pad and a drawing sent through WhatsApp, and asked for publication. Published without rebuilding by [run 48095041861](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48095041861); release `473952650`, APK asset `851091616`. [Receipt](tamilan-keyboard-1.11-publication-receipt.json) · [Release note](../releases/tamilan-keyboard-v1.11.md)

## Tamilan Keyboard 1.10 — previous owner-tested signed release

- [Tamilan-Keyboard-v1.10.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/tamilan-keyboard-v1.10/Tamilan-Keyboard-v1.10.apk): 193,776 bytes; SHA-256 `0dfade77c0982159f373656e81cf58e56857f5d32a4c0961663bb2ff3aeb6da0`; version 1.10, code 20; signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`.
- Built and exercised in the Android 8.1 and 15 emulators in [run 47748698791](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47748698791) (artifact 16030205690); the owner installed this exact signed APK, confirmed the pad’s Send and Paste with WhatsApp, and asked for publication. Published by [run 47751575484](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47751575484) without rebuilding. [Release note](../releases/tamilan-keyboard-v1.10.md)

## Live Guard 3.17 — CI-built release, not phone-tested

- [CleanSweep-v3.17.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v3.17/CleanSweep-v3.17.apk): 14,867,783 bytes; SHA-256 `18ff12e67537cb4ab3ca9f3ea14cba3e704017e33319c0fd195dbd370014d195`; version 3.17, code 122; signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`.
- [CleanSweep-v3.18.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v3.18/CleanSweep-v3.18.apk): 14,870,715 bytes; SHA-256 `ed59fdcb3f832b33104bd62b7dece2d7c765a9aa972df3f2082d3ff4e36a719e`; version 3.18, code 123; signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`. CI build; no phone install.
- The owner's 10 December request: no date before sunrise, and sunrise/sunset in the line. A pre-sunrise bulletin now reads headlines only (`TamilDayPreamble.dayHasTurned`), the day is not spent, and the line carries `சூரிய உதயம் காலை 6:20, சூரிய அஸ்தமனம் மாலை 5:42` computed for the saved place. Green candidate [48464474189](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48464474189) after one compile fix (`kotlin.math.floor`); published by [48466319231](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48466319231). No new permission against 3.16. [Release note](../releases/live-guard-v3.17.md)
- **Same caveat as 3.15/3.16**: a CI build of source that has not run on a phone.

## Live Guard 3.16 — CI-built release, not phone-tested

- [CleanSweep-v3.16.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v3.16/CleanSweep-v3.16.apk): 14,867,371 bytes; SHA-256 `914c13a4f590e9369573a7def50b5d580ec7f80aa5961d17fae23568451f4c0d`; version 3.16, code 121; signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`.
- One fix: the Tamil calendar line said today's weekday before sunrise. The owner reported it on 9 December 2026 — "If today news announcement started before sunrise, or before 6 am, it would say Thursday as Wednesday". A Tamil day opens at the place's sunrise, so `TamilDayPreamble.tamilDayFor` now returns yesterday before it, and the news watcher asks for that instead of `LocalDate.now()`. Green candidate run [48434088862](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48434088862); published by [48438352075](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48438352075). No new permission against 3.15. [Release note](../releases/live-guard-v3.16.md)
- **Same caveat as 3.15**: a CI build of source that has not run on a phone, not an exact-byte promotion of an installed APK.

## Live Guard 3.15 — CI-built release, not phone-tested

- [CleanSweep-v3.15.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v3.15/CleanSweep-v3.15.apk): 14,866,907 bytes; SHA-256 `ad806078e1d233000d39b5f8ee544ab8f399d75a2495bec4cb86bea4081f0779`; version 3.15, code 120; signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`.
- Built, signed and published in [run 48350007790](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48350007790) from source `8408c3a`, on the owner's instruction "Publish it". The same source's candidate run [48344548751](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48344548751) was green first. No new permission against 3.14.
- **This differs from 3.14 and every release before it**: those were exact-byte promotions of the APK the owner had installed. This one is a CI rebuild of untested-on-device source. Unit tests, lint, the 989-declaration regression gate, built-APK identity, the signer and the permission delta all passed; none of that says the APK behaves correctly on a phone. The release note states it is not installed on a phone. [Release note](../releases/live-guard-v3.15.md) · [Publication record](published-2026-12-09-liveguard-3.15.md)

## Live Guard 3.14 — owner-tested signed release

- [CleanSweep-v3.14.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v3.14/CleanSweep-v3.14.apk): 14,853,603 bytes; SHA-256 `047c60dfde5e7cd75e85554fb372cec80c8bf639ffc619596557bf3ba4b315e1`; version 3.14, code 119; signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`.
- Built in [run 47681603001](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47681603001) (artifact 16000979934) and published without rebuilding by [run 47755200494](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47755200494). The owner installed this exact APK, confirmed the Wi-Fi percentage beside the SIM percentage, and asked for publication; the identical bytes passed the Android 15 emulator and in-place upgrade tests. [Release note](../releases/live-guard-v3.14.md)

## Secret Message 1.2.0 — owner-authorized About/catalog update

- [Secret-Message-v1.2.0.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/secret-message-v1.2.0/Secret-Message-v1.2.0.apk): 78,457,786 bytes; SHA-256 `076e15bb9968a84b89829f20cb94cfaaa3d691a24c9ae6c4f72bbffbcc440ada`.
- Built, signed, unit-tested and exercised in the Android 15 emulator in [run 47352173654](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47352173654); the exact artifact was published and hash-verified on the RP-Android-Apps release page by the same workflow. Phone to Phone remains a separate unreleased candidate. [Release notes](../secretmessage/releases/secret-message-v1.2.0.md).

## Live Guard 3.13 — owner-authorized signed release

- [CleanSweep-v3.13.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v3.13/CleanSweep-v3.13.apk): 14,849,199 bytes; SHA-256 `925d5ee1019d31249ff7be8bfd8043d5ee084e91b31809d4d84746151393cece`.
- Exact signed candidate published without rebuilding; synthetic Android 15 and in-place upgrade tests passed. Automatic real-world refresh and this APK have not been physically tested. [Receipt](live-guard-3.13-publication-receipt.json).

## Live Guard 3.12 — owner-authorized signed release

- [CleanSweep-v3.12.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v3.12/CleanSweep-v3.12.apk): 14,842,795 bytes; SHA-256 `b863a278811ed268d429877619ec73d62a2838669e53e89dfe9570123f7fc511`.
- Published without rebuilding from verified candidate run 46838512665 by run 46839788518. The owner confirmed an earlier 3.12 candidate on one phone; About/guide text changed afterwards, and the final installed hash was not independently checked. Android 15 public 3.05 and candidate 3.11 upgrade and synthetic feature checks passed. [Receipt](live-guard-3.12-publication-receipt.json).

## Owner-authorized releases — 30 November 2026

- [Tamilan Keyboard 1.5](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamilan-keyboard-v1.5): 180,284 bytes; SHA-256 `ed319798467416e3930cb25920b1d159d93283e24ca60c514bafc5d748b690b5`. [Receipt](tamilan-keyboard-1.5-publication-receipt.json).
- [Tamilan Keyboard 1.4](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamilan-keyboard-v1.4): 180,256 bytes; SHA-256 `33cea40ce3c7dd312839c8c7641699981669c523c3ba99ae9ec69f21e7990ac3`. [Receipt](tamilan-keyboard-1.4-publication-receipt.json).
- [Android TV Guard 1.5.6](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tvguard-v1.5.6): 11,899,863 bytes; SHA-256 `e0594a4e8f921e913a1cd73c63028ab164fd1842e3e68271617565e3d8abb633`. [Receipt](tvguard-v1.5.6-publication.json).
- [Tamilan Store 0.20](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamilan-store-v0.20): 23,159,237 bytes; SHA-256 `78785e881b62eedc4be20a6c48200d892840a301e8e247815914c8a95373f0e0`. [Receipt](tamilan-store-0.20-publication-receipt.json).

Each public asset matches the exact signed, emulator-tested candidate, without a rebuild. The owner reports the candidates work; installed-device hashes were not independently checked. The separate broad keyboard test failed to find its settings control. Store's bundled fallback still pins Keyboard 1.1; the live catalog advances independently after deployment.

## Live Guard 3.05 — owner-authorized signed release

Ramesh Radio 1.33 / code 33: [public release](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/ramesh-radio-v1.33), asset `Ramesh-Radio-v1.33.apk`, 15,231,296 bytes, SHA-256 `2be7401b03f054fd985a39d791713c09fa56b207dcbd6747b0a604148c574290`; release 461507946, asset 804315871. [Promotion run 46139916692](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/46139916692) published the exact signed candidate from source `ed65d011eeea1ad94433a4fcade519f27847e38c`. The weather-off setting persisted across emulator restart; these release bytes were not tested on a physical phone.

Ramesh Radio 1.32 / code 32: [public release](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/ramesh-radio-v1.32), asset `Ramesh-Radio-v1.32.apk`, 15,231,296 bytes, SHA-256 `3f0973d1fa56c322171d4e34908624f41e68688d1f81cc1dde972faf23c70033`; release 461480563, asset 804186766. [Promotion run 46136124785](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/46136124785) verified and published the exact signed candidate from source `17dae9d7d54841bef01634cb68c87c175d7aacc3`. No physical-phone test of these bytes.

- [CleanSweep-v3.05.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v3.05/CleanSweep-v3.05.apk): 14,813,623 bytes; SHA-256 `304c31b778b4020b136dbb24ba2c96fb6f6172c921ba0da268a69585e4e2c42b`.
- Published without rebuilding by run 45975945605 from signed build 45975418127. Package, version, signer and permissions were checked; no phone or emulator installation, upgrade or audible playback was tested. [Receipt](live-guard-3.05-publication-receipt.json).

## System App Disabler 0.5.1 — exact tested candidate

- [System-App-Disabler-v0.5.1.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/system-app-disabler-v0.5.1/System-App-Disabler-v0.5.1.apk): 11,685,141 bytes; SHA-256 `d2336e614f52cfb035a64fa3cbf739bbc823d6b67d6c5c32951ac7dde9ae230a`.
- Published without rebuilding by run 45964801250 from candidate run 45963927491. Same-key 0.5.0 upgrade and TV navigation passed on an emulator; no real package was disabled and this exact APK has not been physically tested. [Receipt](system-app-disabler-v0.5.1-publication.json).

## Live Guard 3.04 — exact authorized candidate

- [CleanSweep-v3.04.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v3.04/CleanSweep-v3.04.apk): 14,811,119 bytes; SHA-256 `e68d03392796fac7bee4296016e1fb87ab311a9b12799fecce8690c3e4c0610d`.
- Published without rebuilding by run 45936320099 from candidate run 45934079949; same signer and 3.02-to-3.04 in-place emulator checks passed. Physical-phone install and audible playback have not been independently confirmed. [Receipt](live-guard-3.04-publication-receipt.json).

## Tamilan Store 0.27 — Smart File Manager in the list

- [Tamilan Store 0.27](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamilan-store-v0.27): `Tamilan-Store-v0.27.apk`, 24,863,214 bytes; SHA-256 `086e51536aa060106c641c04c120338c5d0a55a1b6ace050121b2f9e27075b2a`. Published 2026-12-15T10:03:01Z by run 49513230357 (dispatch on `main` at `99aa24d59709d11382e01b3be4f3c39017462007`, app `tamilanstore`, `publish=true`); release id 483004043, asset id 884466603. The run built and signed the file, updated the published 0.26 to it on an Android 15 emulator (same UID, private file and settings kept, "Smart File Manager" found in the list), published it and compared the downloaded public file with the built one. Candidate run before the merge: 49511224412. **Not installed on a phone before publication**; the owner asked for build and publication in one message on 15 December 2026. **After publication, the same day,** the owner downloaded it from the website in Brave (the page's check said "File verified") and installed it on one phone; Play Protect showed "This app looks safe"; the Store listed Smart File Manager 0.5 and verified its downloaded file. The hash of the installed file on the phone was not read separately. [Receipt](tamilan-store-0.27-publication-receipt.json).

## TV Guard 1.5.11 — exact owner-tested candidate

- [Smart File Manager 0.9](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/smart-file-manager-v0.9): [`Smart-File-Manager-v0.9.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/smart-file-manager-v0.9/Smart-File-Manager-v0.9.apk), 18,415,119 bytes; SHA-256 `88325122011d26458163838d2a6f0ef9715c07f1e9fdcd0992dd997f75adf5bc`. Published 2026-12-16T02:47:59Z (release 484187194, asset 888317391, publication run 49704549285). Exact candidate from run 49702555583, source `e4b6e1cea52a9389cc205349c52cabc8940f4c32`.
- [Smart File Manager 0.7](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/smart-file-manager-v0.7): `Smart-File-Manager-v0.7.apk`, 8,845,770 bytes; SHA-256 `c0f7e652c45ae14f95117ea03713b48a824260ac02d358d9ddeafca93f310650`. Published 2026-12-15T12:52:15Z (release 483222628, asset 885113599). Candidate run 49538673584 (source `3c265c57e78570104235fde6ae01f6dbad2eb96c`, artifact 16879099616, archive SHA-256 `e6a93a1d8e77ad83530203c7004f1317e041cb45c58daacefb06bc55c2163d46`), verification-only run 49544120295, published without rebuilding by run 49544231025. The size equals that of 0.5 to the byte; the hashes differ. Never dispatch `filemanager` for this tag again.
- [Smart File Manager 0.8](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/smart-file-manager-v0.8): `Smart-File-Manager-v0.8.apk`, 8,878,538 bytes; SHA-256 `abe42851a2eea3787edaf6814015d5127413ff5db5044077c10c5e992e812f79`. Published 2026-12-15T14:55:31Z (release 483399824, asset 885623643). Candidate run 49552119628 (source `ed69a5c3cc4099b74e886a943506e665d2b531ee`, artifact 16886085608, archive SHA-256 `33a04bf95351fd0aada97f62985f05c02a1bcd98d6b2e44cfd18ef829b6be7e3`), verification-only run 49568674268, published without rebuilding by run 49568917511. Never dispatch `filemanager` for this tag again.
- [Smart File Manager 0.5](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/smart-file-manager-v0.5): `Smart-File-Manager-v0.5.apk`, 8,845,770 bytes; SHA-256 `c3039848194d6c4358db01245f5b19abc931d1bf649cf9d6dd5b1c4d0c424aa6`. Published 2026-12-15T09:01:35Z. Candidate run 49496818187 (source `23a54eb76a48cae5c4379b61dcfde4a07d4c9887`, artifact 16859261456, archive SHA-256 `c26c90a963bb726853627826813c73da83778dab53b153817117aa4e225bd18e`), published without rebuilding by run 49503219285 (release 482924454, asset 884232975; GitHub's asset digest agrees). First public version; no install permission. The owner installed this file on one phone, where Play Protect scanned it and showed "This app looks safe". Not on the website or in the Tamilan Store yet.
- [Android TV Guard 1.5.13](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tvguard-v1.5.13): `Android-TV-Guard-v1.5.13.apk`, 10,605,585 bytes; SHA-256 `58a2c02d59ed12d5315201337e006fab0e3baf9db048840cf171028c55223cae`. Published 2026-12-29T17:23:12Z (release 502753343, asset 966442320). Candidate run 52570772933, source `b3a028adea9e959b096bd234bfeca113c533a9ed`, artifact 18166583897, archive SHA-256 `8b9a2e9b465d0657800f1d6fa64bb3a76d6cfe2eda1086c85081a04c78fed157`, publication run 52573962750; no rebuild. GitHub's asset digest matches. No physical-device test of this candidate was made before publication; the installed-file hash was not checked on a TV. [Authorization](tvguard-v1.5.13-publication-authorization.json).
- [Android TV Guard 1.5.12](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tvguard-v1.5.12): `Android-TV-Guard-v1.5.12.apk`, 12,086,119 bytes; SHA-256 `929b475573c822133803a2a6258f619f0231e0c76dce05061fe86ca50b15658b`. Published 2026-12-21T04:53:49Z (release 490720483, asset 914061193). Candidate run 50725340912, source `890d41070c66e5a28d3b616ebda8752c92673e3f`, artifact 17407041014, verification-only run 50731157983, publication run 50731208622; no rebuild. GitHub's asset digest matches. The owner reported the linked candidate works on one TV; the installed-file hash was not checked on the TV. [Authorization](tvguard-v1.5.12-publication-authorization.json).
- [Android TV Guard 1.5.11](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tvguard-v1.5.11): `Android-TV-Guard-v1.5.11.apk`, 11,950,971 bytes; SHA-256 `b4eae3764081c892c3b57c87a84f4a7fb46a81ccc006c5846a140cb126b72672`. Published 2026-12-15T01:07:17Z. Candidate run 49325010316 (source `dd3044830848fe71675333fbc390168d2f0a0883`, artifact 16775416221, archive SHA-256 `8060fa9d5eee7f6febb4c81e9935483c13d20e571c797bd673a1ce25eac9aed1`), verification-only run 49435231891, publication run 49435334595, release 482521709, asset 882605343; no rebuild. GitHub reports the asset digest `sha256:b4eae3764081c892c3b57c87a84f4a7fb46a81ccc006c5846a140cb126b72672`. The tag points at the source commit of the build. [Authorization](tvguard-v1.5.11-publication-authorization.json). The owner installed the candidate on one TV box, opened the hub page in Brave on a phone in mobile and in Desktop site mode, and reported that everything is fine; the installed file's hash was not read back on the TV.

## TV Guard 1.5.10 — exact owner-tested candidate

- [Android TV Guard 1.5.10](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tvguard-v1.5.10): `Android-TV-Guard-v1.5.10.apk`, 11,932,404 bytes; SHA-256 `86abb798d7170e6e4c94fb4a314f0e3d0fa8111db696b91c6543e165d64d3e74`. Published 2026-12-14T08:14:18Z. Candidate run 49225817824 (source `59c3b819ba43287a01953ea4f4178bee923655d7`, artifact 16723552439), verification-only run 49241760624, publication run 49242125292, release 481291328, asset 878569275; no rebuild. The tag points at the source commit of the build. [Authorization](tvguard-v1.5.10-publication-authorization.json). The owner installed the candidate on one TV box and reported it working; the installed file's hash was not read back on the TV.

## TV Guard 1.5.3 — exact approved candidate

- [Android TV Guard 1.5.3](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tvguard-v1.5.3): 11,900,631 bytes; SHA-256 `1d7452ce651551c1e1fd5c4a4dcc73764a6f317ac58a1d69cb71bd9e719ac3c1`. Candidate run 45558877424, publication 45562138924, release 457738965, asset 790395214; no rebuild. [Receipt](tvguard-v1.5.3-publication.json). Owner reported the candidate working on one TV; the installed hash was not independently read back.

## TV safety releases — exact owner-authorized candidates

- [Android TV Guard 1.5.2](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tvguard-v1.5.2): 11,855,823 bytes; SHA-256 `66acfaa601394bed85b3628e22214b56903427c2cd37c042c36a285f22251443`. Signed candidate run 45546027796; release 457652999; asset 790046579. [Receipt](tvguard-v1.5.2-publication.json).
- [System App Disabler 0.5.0](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/system-app-disabler-v0.5.0): 11,685,145 bytes; SHA-256 `1f9846d8d995520530ea1d9b2602daf16f8856c4371191c8d0561cba3d97b920`. Signed candidate run 45546028062; release 457654445; asset 790052792. [Receipt](system-app-disabler-v0.5.0-publication.json).

Publisher run 45547302204 rechecked signed tested candidates and their draft and public bytes without rebuilding. The owner reported earlier candidates worked with their TV and remote; the corrected published APKs were not retested on the physical TV. No physical installed-hash, real disable/recovery or settings-link verification is claimed. No new permissions versus previous public versions. Earlier public release assets were preserved.

## Live Guard 3.02 — review fixes

- [CleanSweep-v3.02.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v3.02/CleanSweep-v3.02.apk): 14,808,499 bytes; SHA-256 `1422d1efca59f78f2a541d127d406695931b62fc7a65894010be071f2849854f`.
- Exact signed APK passed 1,011 JVM tests, lint, and both 3.01 in-place emulator upgrade paths in run 45745935102; published without rebuild in run 45746975012. Owner reported that a preceding 3.01 candidate worked on their phone; installed hash was not verified. These exact 3.02 bytes have not been physically phone-tested. [Receipt](live-guard-3.02-publication-receipt.json).

## Live Guard 3.01 — radio timeout fix

- [CleanSweep-v3.01.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v3.01/CleanSweep-v3.01.apk): 14,781,231 bytes; SHA-256 `b5850343f4788d9c499024da8ea53b534a20e317bf57b071d855e565a360174f`.
- Exact signed artifact from Android 16 emulator run 43881834720; same-key 3.00 update and synthetic data preservation verified. Publisher 43893930297; no rebuild. The exact 3.01 APK has not been tested on a physical phone. [Receipt](live-guard-3.01-publication-receipt.json).

## Oor Arivippu1.1.15 — owner-authorized exact configured APK, 3 November2026

- Public [Oor-Arivippu-v1.1.15.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/oor-arivippu-v1.1.15/Oor-Arivippu-v1.1.15.apk): **12891952 bytes**, SHA256 `ec625cbfb6faa1bab680b71e4184d945913908662e56f898e695dea932c1abe5`.
- Native CI41644644026/job125947282795/sourceb5cdd433d36e9abbbee7cbb52238f4a276b627a7/artifact13234478573; archiveSHA `b4a35d24ac6114373588cd1c9c92ddcf2fc4cdcfa7097daee9d6f27c514fc3f7`. Stable signer, unchanged full permission set vs public1.1.10 (`7a526fc54ac2ed07a5f972cfa030b9eb71ac77c5d1a16151c50803e9b0d7ceaa`). 30familyJVM/19backend/360Python/2Android35 logical paired-store native tests, lint, exact installed emulator hash and same-key selected saved-data/restart continuity passed. No rebuild for publication.
- Publisher41650005746/job125965340754 SUCCESS; release432774743/APK705821389/checksum705821391; public2026-11-03T14:04:12Z. Independently checked pinned native run/steps, safe artifact/archive/APK hashes, identity/signer/permissions/baseline, draft AND public downloads; all older public release assets unchanged. Rechecked live isolated relay with synthetic clients; no service deployment or sibling APK publication.
- Owner reports1.1.15 installed/working, with private screenshots of main family member/town and saved ON; not independent physical installed-hash, audible-playback, all-OEM/security or PlayProtect proof. Keep candidate receipt historical flags; separate authorization/publication receipt: `docs/oor-family-1.1.15-publication-receipt.json`. Do NOT rerun the guarded publisher now its tag exists. Main Pages integration/live guide/catalog/APK+ZIP checks still pending at this entry's creation.

# Verified published Android APK digests

## Android TV Guard 1.5.1 — first TV release, owner-installed

Public [Android-TV-Guard-v1.5.1.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/tvguard-v1.5.1/Android-TV-Guard-v1.5.1.apk): **11,797,331 bytes**, SHA256 `aea1ae03d2bfe87ee0659cd2cba8104e22365c1c18391587d9ae7b70cae3614b`. Published by [run 43016497454](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/43016497454); release `441634493`, asset `735368182`, public `2026-11-11T12:00:01Z`.

No rebuild: candidate [run 43012300628](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/43012300628), artifact `tvguard-1.5.1-stable-signed-tested-candidate`, source `c72d40f`. The publisher re-downloaded the draft and then the public asset and hashed both, and confirmed that every earlier release's assets were unchanged. Package `com.universalrp.tvguard`, code 8, version 1.5.1, non-debuggable, established signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`, no new permissions versus 1.5.

72 release unit tests, five TV D-pad focus tests on the exact APK, a synthetic same-key code 1 to code 8 update that preserved favourites, hidden apps, feature choices and a private file, and a different-signer install rejected without deleting the old app's data. **The owner reports installing this exact build on a Sony Bravia and reports it working**, with the strip reading `78% / 996 MB / 11.9 GB / 46.0 °C / good` and the storage audit line reading `11.87 GiB free of 14.68 GiB (limited to the physical disk…)`. The on-TV hash was not read back independently, and there is no Play Protect clearance or any claim about other TV models.

Byte-count note: 11,254,309 was the size of the *artifact ZIP*, not the APK. The publisher now takes the APK size from the signed candidate receipt and keeps the SHA-256 as the hard pin, so a swapped artifact still cannot pass.

## Live Guard2.93 — owner-authorized dBm, About and widget correction

Exact source663521675a7bb3a7b5a67eda1489b1de77ee4079, [candidate41574228784](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/41574228784)/job125713908983, artifact13202943297. 876 executed JVM tests/83suites,352 Python checks, build/lint/signer/full permission equality, exact public2.89 same-key/same-UID/saved-data update and all5 Android35 native tests passed. This includes real widget report/control bounds at400×250dp and explicit missing-report state at400×165dp.

[Publisher41575729325](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/41575729325)/job125718668800 extracted and verified the pinned archive/receipt, package2.93/code98/min26, established signer, permission equality and independently downloaded draft/public bytes. Release432264587/APK704212734, published2026-11-03T04:02:56Z: **14,747,343 bytes**, SHA256 `9f8e7936ae98ed5fb43e9087acf6a6de87dc5837fd66c9a97faa0216aa55f012`. No rebuild/overwrite; all prior public asset IDs/digests unchanged. [Publication receipt](live-guard-2.93-publication-receipt.json). No physical-device, audible-output, all-OEM, live-provider accuracy or Play Protect clearance proof. Same-key update only; do not uninstall or clear data. Public Store0.9 APK/embedded2.82 fallback and all siblings remain unchanged; only website/live feed metadata advances after separate CI/main Pages proof.


## Live Guard2.88 — discoverable defaults, exact verified bytes

Owner explicitly authorized disaster-news default ON with one-time notice (preserve explicit OFF), all13 default topics (preserve custom/language), future opt-in introductions and publication after checks. [Signed run41414340270](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/41414340270)/job125174416840 passed689 required JVM tests/69suites, build/lint/sign/full-permission continuity, normal public2.87 saved-data update and native notice/Turn off/persistent acknowledgement/relaunch/all13 reset plus accepted controls. Exact sourceec25204b64fdce2e83ed83e3e50c7a66caf9c882/artifact13127658323/archiveadb33b4aa7026d127f911b0719d37c2062360d7288838bf5b0920a3dd6326ccf.

[Publisher41416558931](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/41416558931)/job125181717278 verified APK identity2.88/code93/min26/nondebuggable, established signer7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d and unchanged permissions; draft/public bytes re-downloaded and hashed. Public release431241194/asset701116629 at2026-11-02T08:55:53Z: **14,680,987 bytes**, SHA256 `87be21168e9f7d619ee8709163f632ebfd79b1a731d2b45e8b4d6618ca43a70c`. No rebuild/overwrite; prior public assets unchanged. [Receipt](live-guard-2.88-publication-receipt.json). No new physical/audible/provider-accuracy/Play Protect proof. Normal same-key update; do not uninstall/clear data. Store0.9 source/embedded2.82 fallback and all sibling APKs unchanged; only Live Guard website/live catalog metadata advances.

## Ramesh Radio1.31 — exact owner-accepted candidate published

Published by [promotion41207596858](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/41207596858), public release429967173 / asset695516209, published2026-10-31T13:53:48Z. `Ramesh-Radio-v1.31.apk`: **15,179,972 bytes**, SHA-256 `fceac7c50758990eaa33228a3ec375f38fb9a307bca8452566eb84d037a5dc22`. [Public release](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/ramesh-radio-v1.31).

No rebuild: candidate source691d176cc00adb59702e53bbae3e99bfc2663ec5/run41205378161/job124549323422/artifact13044417700; archive347be4eadcc9e24635b470bb8660ba8f0c130edca0c0fc03c93175df79a5098d. Established signer7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d matches public1.29; package/code/minSDK/nondebuggable and actual permission delta passed, no new dangerous permissions. Promotion verified the selected ZIP/APK hash, authenticated draft digest, re-downloaded/hash-checked the exact draft APK, then published and verified the public API digest. The first attempt41207339658 created this exact draft but stopped because a draft has no public tag lookup; the successful recovery pinned its numeric release/asset IDs and never replaced or re-uploaded the APK.

Owner accepted the direct-drag UI and authorized publication after reporting a few stations played. No independent installed hash, whole-catalogue listening, absence-of-promotions guarantee or separately traced restart/persistence test.532 catalogue records;13 shared-provider holds;42 unresolved endpoints. Tamil80’s normal programme not restored/bypassed. Previous releases and SMS/Oor selected test artifacts remain untouched. See [owner acceptance](radio-1.31-owner-acceptance.md).

## Tamilan Store 0.7 — exact tested candidate published

Published by [main promotion run 41156733738](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/41156733738), release `429650592`, target `aae7c9d5987b9e9f5a7965f5c5a342080c9a5e3a` at `https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamilan-store-v0.7` (2026-10-31T01:44:06Z). `Tamilan-Store-v0.7.apk`: **16,929,208 bytes**, SHA-256 `b6618ea5e101c23ce4aada39b28820e9840bd1eede03140ff2582255fe4fd8fe`. The main-only workflow authenticated artifact13021219269 / source710cf71 / archive0915caff33ffe1847dcd086635ea957af6006b1084e0e7bbd31b94fae025625e, checked package/code/minSDK/non-debuggable status, current signer7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d against public0.6, and found no added permissions of any protection level. It verified the draft API digest, then re-downloaded the public APK and unchanged checksum manifest and verified both. **No rebuild, tag replacement or old-asset overwrite.**

The owner reports Store working on a phone and authorizes publication. The phone hash is not independently matched. Native probes confirm Install/Update prompts but cancel them; they do not claim all-device compatibility, Play Protect clearance or a security audit. DailyVault0.5 remains the same immutable8842606659442a1e2b8c7d28fd2affac56bb40c0bc679acf86785f3167903d55 APK, now presented as the normal thirteenth non-Store app; Store is separate (14 total). Do not uninstall or clear records to bypass signing errors.

## Daily Vault 0.5 — redesigned, direct opening and encrypted backups

Published by [promotion run 41100372958](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/41100372958), release `429318029`, at `https://github.com/universalrp2003/RP-Android-Apps/releases/tag/daily-vault-v0.5`. `DailyVault-v0.5.apk` is **11,712,552 bytes**, SHA-256 `8842606659442a1e2b8c7d28fd2affac56bb40c0bc679acf86785f3167903d55`. Its `.sha256` sidecar is public too. The workflow checked the pinned archive/APK and draft digest before publication, then re-downloaded the public APK/manifest and verified their bytes. The workflow summary/GraphQL check confirms SUCCESS; REST run reporting lagged.

No rebuild: source `c41ccdb9d0e6b9b3c3663397f96fadaa0c3e268a`, successful signed/emulator run `41096269759`, immutable artifact `12996159002`, archive SHA-256 `e17d7a8ae72510478bb6dffd3f69c0484e8bba89312be5663b852d84e80eb4b3`. The tag targets main commit `a3512abca9add95d3ffb7ff93fc2ff87371ddcf4`; the promotion rejects any changed Daily Vault/shared/Gradle compiled inputs relative to the candidate. Signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d` matches immutable public 0.4. Built permission comparison added **no dangerous permission**.

215 Python source tests, localization, 14 release JVM tests, release lint/build/identity/signing checks and the exact-release Android15 synthetic expense/note/restart/legacy/backup/wrong-password/independent-password restore flow passed. Screenshots and font-scale1.3 capture passed. Injected file-write failure preserved both records and the credential wrapper; injected wrapper-persistence failure remained recoverable with the known backup password, followed by password-free restart. These do **not** establish physical-phone/OEM/PlayProtect clearance or a security audit. Opening is intentionally unauthenticated; unlocked-phone/capture exposure is disclosed. Preserve existing installs/records; never uninstall or clear data to bypass a signer conflict. All older release assets, Store0.6 and other apps remain unchanged.

## Verified replacement-key APKs — 29 October 2026

SMS Guard 1.1.11 / code 17 (`SMS-Guard-v1.1.11.apk`) was published by [run 40843672129](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40843672129) at `universalrp2003/RP-Android-Apps/releases/tag/sms-guard-v1.1.11`. GitHub reports **12,444,613 bytes** and SHA-256 `9fd0aa043eaf261c061b214a27d4427dc73d66eee8a1a23c9dd3697d9f6f0604`, matching the workflow's local-APK digest check.

Vasanthi AI 1.1.5 / code 8 (`Vasanthi-AI-v1.1.5.apk`) was published by [run 40846720080](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40846720080) at `universalrp2003/RP-Android-Apps/releases/tag/vasanthi-ai-v1.1.5`. GitHub reports **45,777,962 bytes** and SHA-256 `4b3c98a446f040d5e754eeee22065412ec1e6e756bf427001418e3b100182fa6`, matching the standalone workflow's APK verification.

Oor Arivippu 1.1.10 / code 15 (`Oor-Arivippu-v1.1.10.apk`) was published by [run 40854800838](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40854800838) at `universalrp2003/RP-Android-Apps/releases/tag/oor-arivippu-v1.1.10`. GitHub reports **12,842,800 bytes** and SHA-256 `7a526fc54ac2ed07a5f972cfa030b9eb71ac77c5d1a16151c50803e9b0d7ceaa`, matching the Oor workflow's local and public-asset checks. The workflow published to RP-Android-Apps only; the source fallback repository was not writable by the configured token and was not changed.

Tamil Podcast Player 1.6 / code 8 (`Tamil-Podcast-Player-v1.6.apk`) was published by [run 40856359350](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40856359350) at `universalrp2003/RP-Android-Apps/releases/tag/tamil-podcast-v1.6`. GitHub reports **11,967,239 bytes** and SHA-256 `f654c5966d59daf5ff1489e503f97db53e20e202c93eacee91cb5b12597e04ec`, matching the standalone workflow's APK verification.

DailyVault 0.4 / code 4 (`DailyVault-v0.4.apk`) was published by [run 40858134703](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40858134703) at `universalrp2003/RP-Android-Apps/releases/tag/daily-vault-v0.4`. GitHub reports **12,532,289 bytes** and SHA-256 `39ff7b7bcabb9f8a53b329d9f244b0d6e754d9a49159f5f3afac00469d5a0dc1`, matching the selected-app workflow's APK verification. The release also includes a `.sha256` sidecar asset.

Tamilan Store 0.6 / code 6 (`Tamilan-Store-v0.6.apk`) was published by [run 40859576371](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40859576371) at `universalrp2003/RP-Android-Apps/releases/tag/tamilan-store-v0.6`. GitHub reports **16,929,204 bytes** and SHA-256 `7a87496f70977cbc8b3085f5af442247b52abf59fab2723c0290de9b4659653f`, matching the selected-app workflow's APK verification. The release also includes a `.sha256` sidecar asset; Tamilan Store updater logic remains unchanged.

Expense Tracker 1.2 / code 3 (`Expense-Tracker-v1.2.apk`) was published by [run 40861057750](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40861057750) at `universalrp2003/RP-Android-Apps/releases/tag/expense-tracker-v1.2`. GitHub reports **11,564,299 bytes** and SHA-256 `286ea8027042b014fb2f8a28198ee01b569eb270577993189c2f5d7be3277108`, matching the standalone workflow's APK verification.

Elderly Launcher 1.5 / code 6 (`Elderly-Launcher-v1.5.apk`) was published by [run 40862085273](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40862085273) at `universalrp2003/RP-Android-Apps/releases/tag/elderly-launcher-v1.5`. GitHub reports **11,498,427 bytes** and SHA-256 `c4cb41847576be63e78270672fee80b40b872fa5c9a3984482643233988b5f39`, matching the standalone workflow's APK verification.

Voice Notes 1.3.3 / code 7 (`Voice-Notes-v1.3.3.apk`) was published by [run 40863878094](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40863878094) at `universalrp2003/RP-Android-Apps/releases/tag/voice-notes-v1.3.3`. GitHub reports **13,135,195 bytes** and SHA-256 `71aba878bc85419933f6d8050626bcf19056f76c4cac7806e8f899efca404d35`, matching the standalone workflow's APK verification.

Live Guard 2.74 / code 79 (`CleanSweep-v2.74.apk`) was published by [Build APK run 40865365438](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40865365438) at `universalrp2003/RP-Android-Apps/releases/tag/live-guard-v2.74`. GitHub reports **14,432,883 bytes** and SHA-256 `c7b45a11e6a41ca5850e1edf3fa6e37388009e563975fcb30b03f50d74f794fa`, matching the workflow's package, signer and asset verification.

Live Guard 2.75 / code 80 (`CleanSweep-v2.75.apk`) was published by [Build APK run 40980222254](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40980222254) at `universalrp2003/RP-Android-Apps/releases/tag/live-guard-v2.75`. GitHub reports **14,448,087 bytes** and SHA-256 `2e7ccf2123695e990c74eeda082109bd3d5ce7a916bb3ecf0465f8098137fcbf`, matching the selected-app workflow's package, signer and release-asset verification. The exact APK was not installed on a phone; this is not Play Protect clearance.

Ramesh Radio 1.29 / code 29 (`Ramesh-Radio-v1.29.apk`) was published by [Build APK run 40866988270](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40866988270) at `universalrp2003/RP-Android-Apps/releases/tag/ramesh-radio-v1.29`. GitHub reports **15,141,600 bytes** and SHA-256 `11cdb90c4919a13ca23247cf9ba505a13b63b3185f78afa2a5568c79a1af210d`, matching the workflow's package, signer and asset verification.

PulseEQ 1.11 / code 12 (`PulseEQ-v1.11.apk`) was published by [Build APK run 40868591421](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40868591421) at `universalrp2003/RP-Android-Apps/releases/tag/pulseeq-v1.11`. GitHub reports **12,165,793 bytes** and SHA-256 `bcfb6a606d831ad935efe024bae4960ed33ececcb67157ae408f57c596c43e4a`, matching the workflow's package, signer and asset verification.

PulseEQ 1.12 / code 13 (`PulseEQ-v1.12.apk`) was published by [Build APK run 48686750975](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48686750975) at `universalrp2003/RP-Android-Apps/releases/tag/pulseeq-v1.12`. GitHub reports **12,198,561 bytes** and SHA-256 `9e95d7660b07b9a12caf326dc3aed06b9b665ec45480ec224c9cb6c31237d715`, matching the workflow's package, signer and asset verification.

SMS Guard 1.1.26 / code 32 (`SMS-Guard-v1.1.26.apk`) was published by [SMS Guard release run 49125460097](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49125460097) at `universalrp2003/RP-Android-Apps/releases/tag/sms-guard-v1.1.26` on 2026-12-13T15:08:46Z. GitHub reports **56,731,287 bytes** and SHA-256 `e5fc5b8ffe8d088d22fab5da0e99735abe4485f938fa7bfc3541899a42c98708`, the same values the workflow printed after its package, signer and version checks. The owner phone-tested the test build of the same app source from run 49120313755 (SHA-256 `b0ba853f87d564e34f65a13edcce68a92c5e4b089e1e070c0edf7d732547b788`); the published file is a separate build and its digest was read from the release API, not from a download. The APK was built from commit `319ab4bf65904c5c1514235d60e01fada4bc3912`; the tag points at `3ae6391d2eac78b75c5443b372b478fc84589802` (the tip of `main` at publication, 1.1.25 source) because the workflow passed no `--target`. The tag was left where it is.

PulseEQ 1.13 / code 14 (`PulseEQ-v1.13.apk`) was published by [Build APK run 49099036106](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49099036106) at `universalrp2003/RP-Android-Apps/releases/tag/pulseeq-v1.13` on 2026-12-13T10:46:19Z. GitHub reports **12,214,945 bytes** and SHA-256 `160d26996421e9a73c9f8e2a5062de19745504755b5bb17bd103707059986a9b`, matching the workflow's package, signer and asset verification. The owner phone-tested the candidate of the same source from run 49096550641 (SHA-256 `6834f1df5a21e2d0eb09c70c0bc7baf802131a507eb078573a1dc0b1f3ade2b4`); the published file is a separate build and its digest was read from the release API, not from a download.

PulseEQ 1.14 / code 15 (`PulseEQ-v1.14.apk`) was published by [Build APK run 49276195880](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49276195880) at `universalrp2003/RP-Android-Apps/releases/tag/pulseeq-v1.14` on 2026-12-14T11:34:26Z. GitHub reports **12,231,329 bytes** and SHA-256 `720ccf9254b704b7f92054d8b2160ef645d1aef0d405501aae9e7838211b808b`, matching the workflow's package, signer and asset verification. The tag points at the marker commit `dc9f963cf7728605627489afd944a768c323935c`. The owner tested the candidate of the same source from run 49263407872 on a phone and a TV (SHA-256 `74847e9329e73ccc99080d26e834ee25c8686a82833eb05fe5bae02c22bf698b`, also 12,231,329 bytes); the published file is a separate build with a different digest, and that digest was read from the release API, not from a download.

RP Vocal Remover Studio 0.1.16 / code 17 (`RP-Vocal-Remover-Studio-v0.1.16.apk`) was published by [Build APK run 40870213211](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40870213211) at `universalrp2003/RP-Android-Apps/releases/tag/rp-vocal-remover-studio-v0.1.16`. GitHub reports **65,163,821 bytes** and SHA-256 `6d0b04cd63f18bcb82bd2512d71c0985737268752007d96ccc4327558d38489e`, matching the workflow's package, signer and asset verification.

RP Vocal Remover Studio 0.1.17 / code 18 (`RP-Vocal-Remover-Studio-v0.1.17.apk`) was published by [Build APK run 52783170270](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52783170270) at `universalrp2003/RP-Android-Apps/releases/tag/rp-vocal-remover-studio-v0.1.17` on 2026-12-30T15:49:22Z. GitHub reports **22,773,778 bytes** and SHA-256 `025975e7938cd139ea8c803b2ae2568d7b85495049b90bb7d1555b70fe1959bb`, matching the workflow's package, signer and asset verification. This exact APK was not installed on a physical phone before publication.

Elderly Launcher 1.5 is the only release with validated phone-tested candidate provenance; do not describe the other exact replacement APKs as phone-tested. The website links and Pages mirror inventory are updated in this branch; deployment still requires the change to reach `main`. No Play Protect clearance is claimed. The older releases and assets remain intact.

The four-app legacy stable batch was built, verified and published by GitHub Actions run **38521705254**, from source commit `838122db61ef7c177977f04595af0f4a1452bb8a`. That workflow checked package, version, minimum SDK, signing certificate, local SHA-256 and release-asset metadata before promoting the four APKs to `universalrp2003/RP-Android-Apps` and `universalrp2003/InternetRadio`; Oor Arivippu was intentionally outside that batch.

Oor Arivippu 1.0.0 / code 2 was published separately by the standalone stable workflow in [run 38748688974](https://github.com/universalrp2003/InternetRadio/actions/runs/38748688974), from source commit `921038e68e1c9d440f52c696816bc24882ac06fc`. The run passed release unit tests and lint, checked the package/version/minimum SDK and pinned signer, then verified identical public stable APK assets, sizes, SHA-256 digests and canonical URLs in both repositories. This standalone publication did not change the four-app batch.

Oor Arivippu 1.0.1 / code 3 was published on 16 October 2026 by the same standalone workflow in [run 38826899278](https://github.com/universalrp2003/InternetRadio/actions/runs/38826899278), from source commit `6f14f65c7cb54ab48c1a3460bab73fb75178951c` (app source identical to the candidate that passed the Oor test workflow in [run 38826564762](https://github.com/universalrp2003/InternetRadio/actions/runs/38826564762)). The run repeated the release tests, lint, package/version/minimum-SDK and pinned-signer checks, then verified identical draft and public assets in both repositories. A separate post-publication API check confirmed both releases are public, stable and canonical with identical size/digest, and that the 1.0.0 releases and assets are unchanged.

Oor Arivippu 1.0.2 / code 4 was published later on 16 October 2026 by the same standalone workflow in [run 38840264469](https://github.com/universalrp2003/InternetRadio/actions/runs/38840264469), from source commit `50bd12b2a2b205d5adfce7bb70b47df23b2ccc16` (app source identical to the candidate that passed the Oor test workflow in [run 38840000191](https://github.com/universalrp2003/InternetRadio/actions/runs/38840000191)). The run repeated the release tests, lint, package/version/minimum-SDK and pinned-signer checks, then verified identical draft and public assets in both repositories. A separate post-publication API check confirmed both releases are public, stable, marked latest and canonical with identical size/digest, and that the 1.0.0 and 1.0.1 releases and assets are unchanged.

Oor Arivippu 1.1.0 / code 5 was published on 18 October 2026 by the same standalone workflow in [run 39105539892](https://github.com/universalrp2003/InternetRadio/actions/runs/39105539892), from source commit `fbdcc1b`, after Oor test [run 39105368624](https://github.com/universalrp2003/InternetRadio/actions/runs/39105368624) passed on the same app source. At the owner's request it was published as soon as the automatic checks passed, without a device test. The run passed the release unit tests, lint, signed build and package/version/minimum-SDK/signature checks, then verified identical draft and public assets in both repositories. The 1.0.2 assets are unchanged.

Secret Message 1.0.0 / code 1 was published on 17 October 2026, at the owner's request and without an independent security review, by `.github/workflows/secret-message-wifi-test.yml` in [run 39052903146](https://github.com/universalrp2003/InternetRadio/actions/runs/39052903146), from source commit `8b7aee99ba975ef79543d97ef32aee49758fbb9d`. The run passed the unit tests, the four-ABI native build and the debug and release APK checks. It signed the release APK with the project's own key (certificate SHA-256 `58e370e417cf6f33234689acd5bf379474f5a8c55f79181d9e892a321bc04f08`), checked the pinned certificate, package, version, debuggable flag and minimum SDK, and passed the emulator smoke on the signed APK through the live relay. It then verified identical draft and public assets in both repositories. No build of the 1.0.0 source has been installed on a phone, so its digest below is not device-tested or hash-matched; the test builds that preceded it were. GitHub now shows it as the latest release of both repositories; the app updaters choose releases by their own asset names, so the other apps are unaffected, and the Oor Arivippu 1.0.2 assets are unchanged.

Secret Message 1.1.0 / code 2 was published on 18 October 2026 by `.github/workflows/secret-message-wifi-test.yml` in [run 39101002517](https://github.com/universalrp2003/InternetRadio/actions/runs/39101002517), from source commit `e928819`, at the owner's request after a two-phone test of the 1.1.0 test builds (Xiaomi 2406ERN9CI and motorola moto g57 power). The run passed 23 unit tests, the four-ABI native build, the signing and package checks and the emulator smoke on the signed APK through the live relay, then verified identical draft and public assets in both repositories. Its SHA-256 equals that of the phone-tested build from run 39098419129, so the published APK is the tested one. Like 1.0.0 it has not been independently security-reviewed. It is the latest release of both repositories; the other apps' updaters choose releases by their own asset names.

On 19 October 2026 that release train was completed: Live Guard 2.49 / code 54, Ramesh Radio 1.12 / code 12, PulseEQ 1.6 / code 7, RP Vocal Remover Studio 0.1.12 / code 13, Oor Arivippu 1.1.1 / code 6 and Secret Message 1.1.1 / code 3 were published from `main`. Every app gained the compact bilingual in-app guide; Live Guard also gained **My plan**, and Secret Message gained the guide plus a narrow-screen layout fix. The app versions that were already public (2.46, 1.11, 1.5, 0.1.11, 1.1.0, 1.1.0) kept their release pages and assets unchanged.

## Previously active stable releases — as of 25 October 2026 (before signer migration)

Later on 25 October 2026 four apps were published from the `arena` branch, each by its own workflow: **Live Guard 2.72 / code 77** (`CleanSweep-v2.72.apk`, `14,413,927` bytes, SHA-256 `e6664f5d14f7fe31a8a754b5d35bde62ba14d1b6ee894ba2b454f4ab7952fc0b`, [Build APK run 40183935239](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40183935239)) and **Ramesh Radio 1.25 / code 25** (`Ramesh-Radio-v1.25.apk`, `15,092,968` bytes, SHA-256 `49f7a4321e2e6facc20c2fccf0bec696a3cf9c7eab833afc3056cfafd3cec634`, same run) by the four-app batch; **SMS Guard 1.1.6 / code 12** (`SMS-Guard-v1.1.6.apk`, `12,428,897` bytes, SHA-256 `3e129c31dd1556fc4cedfdfcd36f50147fda2edb3963ee10575bb244b064b8b8`, [SMS Guard run 40183935196](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40183935196)) by the standalone SMS Guard workflow; and **Oor Arivippu 1.1.9 / code 14** (`Oor-Arivippu-v1.1.9.apk`, `12,794,316` bytes, SHA-256 `6915d597faa0ca9c0665bab695863d02fa04f56675796babcd9ce6446e286679`, [Oor Arivippu run 40183935183](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40183935183)) by the standalone Oor Arivippu workflow. Live Guard's silent-place slots can now be limited to chosen weekdays and a sustained HD-voice outage is visible instead of silent; Ramesh Radio keeps a list of saved places for rain and cyclone alerts (up to 12, deduped by coordinates, with the shared weather runtime left unchanged); SMS Guard adds a monthly-spend card to the Finance tab; Oor Arivippu records the real outcome of every announcement and persists the list. Live Guard added `0` dangerous permissions over `v2.71` — its manifest is byte-identical — so the permission-delta gate required no device-install record. The exact candidate bytes of all four were **not installed on a phone** prior to publication, so publication itself carries no device test for them. `PulseEQ 1.9`, `RP Vocal Remover Studio 0.1.15` and `Secret Message 1.1.3` were already public and were skipped by the batch step, so their releases are unchanged. `releases/latest-tag.txt` advanced to `live-guard-v2.72`.

**SMS Guard 1.1.7 / code 13 (25 October 2026)** was published from the `arena` branch by the
standalone SMS Guard workflow ([SMS Guard run 40202187916](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40202187916)), with `SMS-Guard-v1.1.7.apk` (12,428,897 bytes, SHA-256 `b1f01bf25127f1e0e4bd69cea3fc2fda1f9f2f9a59b0ac429c9387e0bf4c1371`) carrying the layout fix and the honest
wording. The owner's second batch of screenshots is what prompted it: the 1.1.6 card's projected
month-end figure wrapped inside its own digits ("Rs.12,92" then "9.48"), and the card read
Rs.10,427 while the October period summary read Rs.10,302 - which disproved the note's claim that
the two can never disagree, because `MonthlySpendPolicy.facts` deliberately ignores the account and
per-message exclusions that `summarizePeriod` applies. `0` new permissions over `1.1.6`. The exact
bytes were **not installed on a phone** before publication.

**Post-publication device test, 25 October 2026.****Post-publication device test, 25 October 2026.** The owner installed the published APKs on their own phone and returned screenshots. Play Protect reported "This app looks safe" on Live Guard 2.72 and Oor Arivippu 1.1.9 and both completed installing; Ramesh Radio updated in-app from 1.24 to 1.25. Live Guard's silent-place day chips render as designed - seven chips, Monday first, all seven selected, with "9:00 AM - 6:00 PM" and "+ another slot" beneath - which also settles the default the 2.72 note had got wrong: the out-of-the-box slot is every day, 9 AM to 6 PM, not Monday to Friday. Oor Arivippu's About screen reads `Version: 1.1.9` and the new A5 empty state shows "No announcements recorded yet. If a trip announced nothing and this list stays empty, the voice was not delivered." Ramesh Radio's saved place, rain dialog and zero-location-permission message all render, and a live check returned "Checked 4:37 PM - Inunganur (Karur district, Tamil Nadu 639205) - Rain expected within ~30 min". SMS Guard 1.1.6 was not among the reported screenshots, so no device result is claimed for it. The screenshots show no APK SHA-256, so these are owner-reported device results and are not hash-matched to the published assets.

Two defects came out of that test, both in the release notes rather than the apps, and both are now fixed in the notes and in the live release bodies: the 2.72 note claimed a Monday-to-Friday default slot the code does not have, and none of the four notes carried a `## ` Tamil section, so `AppUpdates.localizedReleaseNotes` fell through to `substringBefore` and showed a Tamil-language owner the English text inside a Tamil app. `tools/verify_apps_localization.py` now requires exactly one Tamil section and requires it to be the last section, because the same phone test showed the mirror-image failure too: a Tamil section anywhere but the end silently drops every section after it for an English reader, and `releases/pulseeq-v1.9.md` and `releases/rp-vocal-remover-studio-v0.1.15.md` really did have that. Still unverified on a device: Ramesh Radio's chip strip, because the phone held exactly one saved place and the strip only appears once there is more than one.

Later on 26 October 2026 **Vasanthi AI 1.0.1 / code 2** (`Vasanthi-AI-v1.0.1.apk`, `17,355,222` bytes, SHA-256 `5477cfc46f3376207499ea239a8e5edefed0f68d07306cb2df47115ee2e05090`, [Vasanthi AI run 40306761824](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40306761824)) was published from the `arena` branch by its own standalone workflow, the second use of it. It repairs the one real defect in 1.0, found by the owner installing that build on his own Xiaomi: the classifier held the microphone open continuously to feed YAMNet, and the recogniser was asked to start while it still did. A recognition service runs inside another application's process, so Android refused it the microphone, every attempt failed, and after five refusals the engine gave up and the app reported a recogniser it never got to use, while sound naming kept working perfectly. The microphone is now handed over for one attempt at a time and reclaimed by a watchdog, failures back off instead of being retried on a fixed schedule, and the reason is named rather than guessed. It adds `0` permissions over 1.0. The 1.0 build was **installed on a phone by the owner** and its screenshots are what found the defect; **this 1.0.1 build has not been installed on a phone by anyone**, and the microphone handover on a real phone and the recogniser on real Tamil speech still need her Samsung. Its release page is at [vasanthi-ai-v1.0.1](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/vasanthi-ai-v1.0.1).

**Withdrawn on 26 October 2026 - Emergency Alert 1.0 / code 1.** This app was built and published on the same day, as `Emergency-Alert-v1.0.apk` of `17,348,330` bytes, SHA-256 `40144825bf8dbada29c30de924a2df65527fba8eadc377464d0a0aafb8b30538`, by [Emergency Alert run 40360826395](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40360826395). The owner installed nothing and judged the app not useful, and asked for it to be removed from the repository, so the module, its release workflow, its release note, its card on the website and its entry in the shared app directory were all deleted, and the GitHub release and tag were deleted with them. It is recorded here because it was genuinely public for a short while and a digest record that silently omitted a release it had verified would be a record that could not be trusted about the releases it does list. **No build of it was ever installed on a phone.**

**Tamil Podcast Player 1.0 / code 1** (`Tamil-Podcast-Player-v1.0.apk`, `11,912,659` bytes, SHA-256 `f84204f78219a4f8aed7648f9a0a2574de40cc1d22471d33bd19b7bc7f13d94b`) was published on 27 October 2026 from the `arena` branch by its standalone workflow. It plays Tamil podcast shows: four are built in as public RSS feeds so the app is useful the moment it opens, any feed can be added by URL, and playback keeps going with the screen off. It carries no media library and no new dependency - playback is `android.media.MediaPlayer`, which is in the platform and streams an HTTP URL directly - and its RSS reader is hand-rolled specifically so the parsing is testable on the JVM, because Android's `XmlPullParser` lives in the platform stub. The first build failed CI on two real bugs in the date parser: it returned seconds rather than millis, and it ignored the RFC 822 timezone offset, which would have put every episode from a non-UTC publisher hours out of order. Both are fixed and pinned by tests. **This 1.0 build has not been installed on a phone by anyone**, so it has had no device test. Its release page is at [tamil-podcast-v1.0](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamil-podcast-v1.0).

**Elderly Launcher 1.0 / code 1** (`Elderly-Launcher-v1.0.apk`, `11,473,971` bytes, SHA-256 `9fdb5cc700cdf95fb8a113328f72e442098b9dbb5cb8217cf00ed9924be7f23b`) was published later the same day by the same route. It replaces the phone's home screen with eight very large buttons and nothing else - phone, messages, camera, contacts, torch, volume up, volume down, settings - plus a red emergency button on its own and a list of every installed app. There is no settings screen, because a screen for configuring a launcher is a screen somebody has to learn to use, and this launcher exists precisely so nobody has to learn anything. Every button either starts an app or acts on the phone directly and fails quietly, because a launcher that crashes when the camera app is missing is worse than no launcher: the phone becomes unusable. It took four build attempts, each on a real compile error caught locally first and then on the runner: a constant that does not exist, a nullable `onNewIntent` parameter, `LocalContext.current` read inside a non-composable `onClick` lambda, a stray `#` comment marker left by a scripted edit, a bare integer passed to a `Dp` modifier, and a workflow whose generated tag prefix matched no note file. Each is now gated in `tools/_tmp_preflight.py`, which is what should be promoted to a permanent gate. **This 1.0 build has not been installed on a phone by anyone**, so it has had no device test - and a launcher is the one kind of app that cannot be judged from anything but a phone, because being the home screen is the whole feature. Its release page is at [elderly-launcher-v1.0](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/elderly-launcher-v1.0).

**Tamil Podcast Player 1.1 / code 2** (`Tamil-Podcast-Player-v1.1.apk`, `11,916,239` bytes, SHA-256 `ced6b0e5ba0280c65d777dae8b1c63e2969483135e292c80b88c0db1d05e4441`) was published on 27 October 2026 to fix the 1.0 build the owner tested. 1.0 was unusable for two reasons that had the same visible symptom, a screen stuck on "ஏற்றுகிறது..." with dead back and cancel buttons. The real cause was that its four built-in feeds were invented by me and never resolved - a guessed URL is indistinguishable from a working one until a device tries it, and this is the second time that lesson has cost a cycle. 1.1 ships two feeds whose addresses could be cited from public podcast directories, and says so in the code. The second reason was that the fetch ran with no exception handling and a single global busy flag, so any failure left the busy flag set forever; 1.1 loads each show independently and every failure renders an error with a retry and a working back button. **This 1.1 build has not been installed on a phone by anyone**, so it has had no device test. Its release page is at [tamil-podcast-v1.1](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamil-podcast-v1.1).

**Elderly Launcher 1.1 / code 2** (`Elderly-Launcher-v1.1.apk`, `11,497,795` bytes, SHA-256 `a395ca9be8e351e1f42982c2fa3cd5fcc8e368a8ec11c32eb4582b00ab555402`) was published the same day against the same testing report. The owner found three things: it never offered to become the home screen, so they had to find it in Settings by hand; the letters were too large; and there was no one-tap call button for the people who matter. 1.1 asks once on first run by firing the system's own home-app chooser, which is the intent the platform answers with that picker, adds a favourites row of up to eight contacts picked from the phone's own contact list and dialled directly, and cuts the clock from 44sp to 36sp and the labels from 20sp to 17sp. The launcher's app-list back button was also mislabelled - it read "தொலைபேசி" (phone) while meaning back. **This 1.1 build has not been installed on a phone by anyone**, so it has had no device test. Its release page is at [elderly-launcher-v1.1](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/elderly-launcher-v1.1).

**Tamil Podcast Player 1.1.1 / code 3** (`Tamil-Podcast-Player-v1.1.1.apk`, `11,916,067` bytes, SHA-256 `73d4acc9f3052fec1507e1511d825c8f76cc22e5348cde80771eb842a28b3ede`) was published on 27 October 2026, hours after 1.1, to correct the Tamil word for a podcast feed. 1.1 said `நாட்காட்டி` everywhere it meant "feed" - on the tab, on the add button, on the empty state, on every error - and `நாட்காட்டி` means **calendar**. A Tamil speaker opening a podcast player saw a tab reading "calendars", a button reading "add calendar" and an error reading "no calendar at this link". The word for a feed in Tamil is `ஊட்டம்`, confirmed against Tamil Wiktionary, and 1.1.1 uses it with the right case endings on every inflected form: `ஊட்டங்கள்` plural, `ஊட்டத்தில்` locative, `ஊட்டத்தை` accusative, `ஊட்ட இணைப்பு` for "feed URL". The website's own Tamil description had the same word and also still claimed four feeds were built in after 1.1 had cut it to two; both are corrected. The 1.1 loading fix is untouched. Two gates came out of this: `tools/_tmp_preflight.py` now fails a duplicate import (which cost one cycle) and an ALL_CAPS identifier declared nowhere in the module (which cost another), and `verify_apps_localization.py` gained a gate that fails any module whose `versionName` disagrees with its `SisterApps` entry - that list was stale for both new apps while they were being bumped, and nothing was checking it. **This 1.1.1 build has not been installed on a phone by anyone**, so it has had no device test. Its release page is at [tamil-podcast-v1.1.1](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamil-podcast-v1.1.1).

Later still on 26 October 2026 **Vasanthi AI 1.1.2 / code 5** (`Vasanthi-AI-v1.1.2.apk`, `45,773,770` bytes, SHA-256 `04f24d557b5971460b26fb6528554f02f27654c8cb9bac2c587908c6100f7c4f`, [Vasanthi AI run 40347758126](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40347758126)) was published from the `arena` branch by the same standalone workflow. The owner installed 1.1.1 on his own Xiaomi and his sister installed it too, and both work. His instruction was that Vasanthi AI is now an app for everyone rather than one built for a single person, and that it needs an About page with a guide and links to all the other applications. So the line that said it was built for the owner's sister is gone, replaced by who the app is actually for in the same plain terms the guide uses; a வழிகாட்டி button opens a tap-to-open Tamil and English guide with nine topics, living in the shared guide file beside the other apps' guides so a step that changes on a phone is corrected once for every app in both languages; and the About section lists every other app in the suite plus the project links, from the same shared directory every other app's About screen already renders - Vasanthi AI was the one app not rendering it. The official website was also updated the same day: Expense Tracker and Voice Notes had shipped without ever appearing on the page, and both are now listed with full cards, and the header, subtitle and meta description no longer say seven apps when there are ten. It adds `0` permissions over 1.1.1. **1.1.1 was installed on a phone by the owner and by his sister**; **this 1.1.2 build has not been installed on a phone by anyone**, so it has had no device test, and whether the guide reads clearly on a small screen and whether the other-app links open the right pages still need a phone. Its release page is at [vasanthi-ai-v1.1.2](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/vasanthi-ai-v1.1.2).

Later still on 26 October 2026 **Vasanthi AI 1.1.1 / code 4** (`Vasanthi-AI-v1.1.1.apk`, `45,773,770` bytes, SHA-256 `90acaf684a4a36d95786266dba0b1fc1a05cba312163c1530ed89abb9d898e4c`, [Vasanthi AI run 40329592953](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40329592953)) was published from the `arena` branch by the same standalone workflow. The owner installed 1.1 on his own Xiaomi and sent fourteen screenshots and six points, and two of them were about the app not doing the one thing it exists to do. 1.1 had turned both switches on at once, and while sound naming holds the microphone the recogniser is only given the gaps between classifications, so speech was heard in fragments or not at all; speech is now the only thing on by default, which gives the recogniser the microphone outright. He also asked for a permanent notification he could use to turn listening on without searching for the app, and 1.1's notification only existed while the microphone was open, so the service now stays alive with an ongoing notification carrying a toggle, and its foreground-service type follows the microphone so Android 15 does not time it out. The "thanglish" he reported was a real bug: the recogniser returns Tamil with English words left inside it, and 1.1 decided whether to translate by testing whether the whole line was mostly Latin, so a Tamil sentence with one English word in it tested as Tamil and was shown untranslated; the words are now found individually, translated and put back in place. And the interface is much smaller - three cards instead of a full-width button with a paragraph under it, a sound block that printed the sound's English name beside its Tamil one, a loudness block, and a block with two paragraphs of explanation before either switch. It adds `0` permissions over 1.1. **1.1 was installed on a phone by the owner** and its screenshots are what found all of it; **this 1.1.1 build has not been installed on a phone by anyone**, so it has had no device test, and whether speech now keeps up with a television left on and whether the permanent notification survives hours unattended still need her Samsung. Its release page is at [vasanthi-ai-v1.1.1](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/vasanthi-ai-v1.1.1).
Later still on 26 October 2026 **Vasanthi AI 1.1 / code 3** (`Vasanthi-AI-v1.1.apk`, `45,771,966` bytes, SHA-256 `4f9a8d1f3a62a684ac71f6b8cfdffefdc155933ce0861513b2ac2365cc7cd5b6`, [Vasanthi AI run 40318101873](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40318101873)) was published from the `arena` branch by the same standalone workflow. The owner installed 1.0.1 on his own Xiaomi and sent seven screenshots, and they found two things. The app closed by itself after a few minutes: `VasanthiStore.add()` re-read, re-parsed and re-wrote the entire history file for every single line, on the main thread, while `recordSpeech` had no cooldown at all, so a television in the background rewrote the whole file every four seconds until the main thread blocked on disk and the system killed the process. The file is now read once and held in memory, one background thread does the writing, and a repeated sentence is dropped for twenty-five seconds. The recogniser also beeped on every session it started, which the owner called "ding ding ding"; the streams it plays on are now silenced while recognition runs and restored the moment it stops. At his request the on-device recogniser was removed entirely, leaving Google's cloud recogniser as the only mode and the default; the two functions are now separate switches, because they compete for one microphone and turning sound naming off hands it to the recogniser outright; English speech is translated to Tamil on the phone before it is written down; the floating button is 44dp; and the panel text is smaller with a 170dp speech box. It adds `0` permissions over 1.0.1. **1.0.1 was installed on a phone by the owner** and its screenshots are what found the defect; **this 1.1 build has not been installed on a phone by anyone**, and whether it survives a television left on all afternoon, whether the English-to-Tamil model downloads and works on his phone, and whether two switches read clearly on a small screen still need her Samsung. Its release page is at [vasanthi-ai-v1.1](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/vasanthi-ai-v1.1).
Later on 26 October 2026 **Vasanthi AI 1.0 / code 1** (`Vasanthi-AI-v1.0.apk`, `17,355,218` bytes, SHA-256 `c558b5a35875e1b12cb5e00b88cf2e4493505979437223f642ce78a9572511fa`, [Vasanthi AI run 40294069764](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40294069764)) was published from the `arena` branch by its own standalone workflow, which is the first use of that workflow. It is a new app for one person: the owner's sister, who is deaf from birth, cannot speak and reads Tamil. It shows her, in Tamil, what sound is happening in the room and how loud it is, writes down what someone just said, and keeps all of it so she can read it again. Sound classification runs entirely on the phone through YAMNet with 194 of its 521 classes carrying Tamil names; speech recognition defaults to on-device so audio does not leave the phone, with a switch for the cloud recogniser because it is more accurate and the choice belongs to the owner. It adds `7` permissions over nothing, since there is no previous version: `RECORD_AUDIO`, `SYSTEM_ALERT_WINDOW`, `INTERNET`, `VIBRATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE` and `POST_NOTIFICATIONS`. **No build of this app has been installed on a phone by anyone**, and it exists precisely to be used by one particular person, so it needs her Samsung before it can be called anything at all. The candidate build that preceded publication was the same size with a different SHA-256 (`edba8e57800379edf87575a217811d05ea1f3e12fc0a256aa2ef709763b4d9ba`), which is the usual non-reproducibility and not a sign of anything wrong. Its release page is at [vasanthi-ai-v1.0](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/vasanthi-ai-v1.0).

Later on 26 October 2026 **Expense Tracker 1.1 / code 2** (`Expense-Tracker-v1.1.apk`, `11,564,215` bytes, SHA-256 `dd39091be62fba2d725300ced0132ae04a4da5ff528ca0be73638845272ee3f9`, [Expense Tracker run 40277481282](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40277481282)) was published from the `arena` branch, repairing the empty-ledger defect the owner found in 1.0. The inbox scan now runs on an explicit `LaunchedEffect` keyed on the SMS permission instead of only inside a `ContentObserver` callback, `SenderIdentityEngine.identify` is now given the message body as well as the sender address, and the empty state reports how many rows were examined, so a genuinely empty month is distinguishable from never having looked. It adds `0` permissions over 1.0 (`READ_SMS` and `RECEIVE_SMS` only, no `INTERNET`). The owner then installed the published 1.1 APK on their own phone and confirmed it works, returning a screenshot showing October 2026 with `10,376` spent, income `330`, net `10,046` and `10` categorised transactions. The screenshot shows no APK SHA-256, so the installed bytes are owner-reported and not hash-matched to the published asset.

Also on 26 October 2026 **Live Guard 2.73 / code 78** (`CleanSweep-v2.73.apk`, `14,426,215` bytes, SHA-256 `a5c5f0186a9843ca4761fb89b775b8401885283263d90ab9085397611310e05e`) was published with the in-app A3 explainer and a voice on/off button, and **Voice Notes 1.1 / code 2** (`Voice-Notes-v1.1.apk`, `12,047,956` bytes, SHA-256 `171e924c68fdde29c8009f754287303b078a078c068a6a0d351ced76c2543f88`) with the layout fix that makes the recorded list fit the screen. The owner confirmed Live Guard 2.73 works on their phone.

Earlier on 25 October 2026 **SMS Guard 1.1.8 / code 14** (`SMS-Guard-v1.1.8.apk`, `12,445,281` bytes, SHA-256 `de9906eb2e444ccfd38ddb77c44c01a6ac6cfcc42a118114afaa99e743233582`) was published alone with the monthly-spend honesty fix. **Expense Tracker 1.0 / code 1** (`Expense-Tracker-v1.0.apk`, `11,547,831` bytes, SHA-256 `6b7f1248eb22c59aba4a12aa43d213a7133f98afe1ed248c2242b03e0e7025d7`, [Expense Tracker run 40270894296](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40270894296)) was published earlier on 26 October 2026 and superseded the same day by 1.1; its release page and asset remain available at [expense-tracker-v1.0](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/expense-tracker-v1.0).

Earlier on 25 October 2026 **Live Guard 2.71 / code 76** (`CleanSweep-v2.71.apk`, `14,414,007` bytes, SHA-256 `f133ebbae5d6a407baf4258a012034e462c2a714e4466cd4a713aaacb5a0700c`, [Build APK run 40168932746](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40168932746)) was published alone from the `arena` branch. It makes the Studio Ultra-HD neural voice the **only** voice Live Guard uses — the phone's built-in system voice, the system-voice picker card, the system text-to-speech settings shortcut and the offline system-voice fallback are all removed, and an HD clip that is not ready yet is retried and waited for instead of being replaced or dropped — stops all voice functions when the internet is disconnected (requests are held and announced when it returns), adds a **silent place / office profile** with an on/off switch and up to six start/stop hour slots that silence every voice function, makes the main-page announcement-volume slider the single master control for all voice output, and shows a small **Stop voice** button on every screen while an announcement is actually playing. Live Guard added `0` dangerous permissions over `v2.70`, so the permission-delta gate required no device-install record; the exact candidate bytes were **not installed on a phone** prior to publication. `releases/latest-tag.txt` advanced to `live-guard-v2.71` for the next delta. Ramesh Radio, Oor Arivippu, SMS Guard, Secret Message, PulseEQ and RP Vocal Remover Studio kept their verified releases untouched (the "one app at a time" rule: only Live Guard's version changed).

Earlier, on 24 October 2026, a coordinated weather-accuracy + privacy update was published from the `arena` branch: **Live Guard 2.70 / code 75** (`CleanSweep-v2.70.apk`, `14,419,847` bytes, SHA-256 `8fc9f0a348a958f03c365148c4a8e012e63b85f939cf8eb71933040217beb52c`, [Build APK run 40101594815](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40101594815)) shows the real rain rate on the home-screen widget brief and applies the shared noticeable-rain (≥ `0.40` mm/hr) gate; **Ramesh Radio 1.24 / code 24** (`Ramesh-Radio-v1.24.apk`, `15,076,580` bytes, SHA-256 `d3454873fc179241f37acd6e7acf5060418091c1ede6b640b14c32e5988b4749`, same run) removes the `ACCESS_COARSE_LOCATION` permission (net `-1` permission, rain now via saved PIN/Village); and **Oor Arivippu 1.1.8 / code 13** (`Oor-Arivippu-v1.1.8.apk`, `12,777,932` bytes, SHA-256 `1e66733e85f0fbbe43e3f34c1f47fa0b1e90a92bdf1a55da0a3a28f10b1b4f77`, [Oor Arivippu run 40098498419](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40098498419)) bumps its About sister-app links. Live Guard added `0` dangerous permissions over `v2.69`, so the permission-delta gate required no device-install record; the exact candidate bytes were **not installed on a phone** prior to GitHub release publication. `releases/latest-tag.txt` advanced to `live-guard-v2.70` for the next delta. `PulseEQ 1.9`, `RP Vocal Remover Studio 0.1.15` and `Secret Message 1.1.3` kept their verified releases untouched. On 24 October 2026, after publication, the owner installed all four APKs (`CleanSweep-v2.70.apk`, `Ramesh-Radio-v1.24.apk`, `Oor-Arivippu-v1.1.8.apk`, `SMS-Guard-v1.1.5.apk`) on their phone and confirmed they work. The SMS Guard screenshots show version `1.1.5` but no APK SHA-256, so those installed bytes are not hash-matched to the published asset.

Earlier on 24 October 2026 **SMS Guard 1.1.5 / code 11** (`SMS-Guard-v1.1.5.apk`, `12,412,513` bytes, SHA-256 `021d86dd573668aaf4e4776327458ad99fef436fc0d5af3cdb8dcbc48705445d`, [SMS Guard run 40048301709](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40048301709)) was published alone, adding a dedicated **Bills (பில்கள்)** tab that captures bill SMS (credit card, TNEB, broadband, LPG, postpaid, water, insurance, loan EMI) automatically, with user-added reminders, per-reminder 🔊 voice / 🔔 notification / ✅ mark-paid / 🗑 delete controls, a \"Read Aloud Now\" button, a daily voice cap (default 2) that never suppresses a near-due or overdue bill, and anti-spoof rules so only verified official senders can create a reminder. OTP silence is unchanged. It adds `1` normal (non-dangerous) permission, `RECEIVE_BOOT_COMPLETED`, so the daily bill check survives a reboot; no new data collection. The Live Guard permission-delta gate was not triggered and no device-install record was required, so the exact candidate bytes were published directly after full CI unit / lint / regression / signature / release-asset checks. **Post-publication device confirmation (24 October 2026):** the owner installed `SMS-Guard-v1.1.5.apk` on their phone and reports it works, with the new Bills (பில்கள்) tab present and the About screen showing version `1.1.5`; one phone only, and the screenshots show no APK SHA-256, so the installed bytes are not hash-matched to the published asset.

Earlier, on 23 October 2026, following real-device verification of **`Oor Arivippu 1.1.7 / code 12`** (`Oor-Arivippu-v1.1.7.apk`, [run 39905170667](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39905170667)) and physical-phone feedback on **SMS Guard**, **Live Guard**, and **Ramesh Radio**, coordinated follow-up releases were built, unit/lint/regression/signer-verified, and published across [SMS Guard run 39916519051](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39916519051), [Build APK run 39917424951](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39917424951), and [Build APK run 39933357994](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39933357994) (`Oor Arivippu 1.1.7`, `PulseEQ 1.9`, `RP Vocal Remover Studio 0.1.15`, and `Secret Message 1.1.3` kept their verified releases untouched; exact `1.1.3` / `2.65` / `1.22` APKs were published directly after full CI verification without pre-publication physical phone installation):

| App | Version / code | RP-Android-Apps release | Direct Signed APK | Bytes | SHA-256 |
| --- | ---: | --- | --- | ---: | --- |
| SMS Guard (குறுஞ்செய்தி காவலன்) | 1.1.5 / 11 | [sms-guard-v1.1.5](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/sms-guard-v1.1.5) | [`SMS-Guard-v1.1.5.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/sms-guard-v1.1.5/SMS-Guard-v1.1.5.apk) | 12,412,513 | `021d86dd573668aaf4e4776327458ad99fef436fc0d5af3cdb8dcbc48705445d` |
| Live Guard (CleanSweep) | 2.71 / 76 | [live-guard-v2.71](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/live-guard-v2.71) | [`CleanSweep-v2.71.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v2.71/CleanSweep-v2.71.apk) | 14,414,007 | `f133ebbae5d6a407baf4258a012034e462c2a714e4466cd4a713aaacb5a0700c` |
| Ramesh Radio | 1.26 / 26 | [ramesh-radio-v1.26](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/ramesh-radio-v1.26) | [`Ramesh-Radio-v1.26.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/ramesh-radio-v1.26/Ramesh-Radio-v1.26.apk) | 15,092,964 | `238dbc22c02bb064b617def1d6ceb8e51425243f4c05cf099dd81466d007fc13` |
| Ramesh Radio | 1.24 / 24 | [ramesh-radio-v1.24](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/ramesh-radio-v1.24) | [`Ramesh-Radio-v1.24.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/ramesh-radio-v1.24/Ramesh-Radio-v1.24.apk) | 15,076,580 | `d3454873fc179241f37acd6e7acf5060418091c1ede6b640b14c32e5988b4749` |
| PulseEQ | 1.9 / 10 | [pulseeq-v1.9](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/pulseeq-v1.9) | [`PulseEQ-v1.9.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/pulseeq-v1.9/PulseEQ-v1.9.apk) | 12,100,805 | `772880145d0f619f8dc6fd2b703f02186579b8c693d003485b66728a109c4ced` |
| RP Vocal Remover Studio | 0.1.15 / 16 | [rp-vocal-remover-studio-v0.1.15](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-vocal-remover-studio-v0.1.15) | [`RP-Vocal-Remover-Studio-v0.1.15.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-vocal-remover-studio-v0.1.15/RP-Vocal-Remover-Studio-v0.1.15.apk) | 65,032,741 | `16c8b5899f3af8e894c0a89317f84709acf2fa34ef2f129d938fa357176369d9` |
| Oor Arivippu (ஊர் அறிவிப்பு) | 1.1.8 / 13 | [oor-arivippu-v1.1.8](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/oor-arivippu-v1.1.8) | [`Oor-Arivippu-v1.1.8.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/oor-arivippu-v1.1.8/Oor-Arivippu-v1.1.8.apk) | 12,777,932 | `1e66733e85f0fbbe43e3f34c1f47fa0b1e90a92bdf1a55da0a3a28f10b1b4f77` |
| Secret Message (இரகசிய செய்தி) | 1.1.3 / 5 | [secret-message-v1.1.3](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/secret-message-v1.1.3) | [`Secret-Message-v1.1.3.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/secret-message-v1.1.3/Secret-Message-v1.1.3.apk) | 29,460,361 | `2a3baf666490bec882a7f6ff85e5080a72e6c57f2c92e527601a7aca3216007c` |

Later still on 23 October 2026, **Live Guard 2.67 / code 72** (`CleanSweep-v2.67.apk`, `14,330,071` bytes, SHA-256 `ea8eedd2ddb13d5200347da2db580a45ee8fb628634b798183aaf5765650adf4`) was published **alone** by [Build APK run 39990781045](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39990781045) under the "one app at a time" rule — only Live Guard's version changed, so only its tag became public and no other app received an update notice. It decodes HTML/XML character references in RSS/Atom news headlines (`&amp;`, `&#39;`, `&rsquo;`, `&mdash;`, `&hellip;`, `&nbsp;`, `&eacute;` …) to their real characters in the News Strip and spoken bulletin (Tamil + English), with a single-pass decoder (no over-decode), entity decoding after tag-stripping (literal `<`/`>` preserved), NBSP/Unicode-space collapse, and unknown/out-of-range references left untouched; adds `8` unit tests (`0` new permissions over `v2.66`, so the permission-delta gate required no device-install record; the exact candidate bytes were published directly after full CI localization / manifest / regression / signature / release-asset checks without a pre-publication phone install). `releases/latest-tag.txt` advanced to `live-guard-v2.67` for the next permission delta.

Later on 23 October 2026, **Live Guard 2.66 / code 71** (`CleanSweep-v2.66.apk`, `14,328,023` bytes, SHA-256 `212fae456b37e8b4aaad9022f3b2d369ecbd8daf0cb1eabe45c4030834ace8da`) was published **alone** by [Build APK run 39965508009](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39965508009) under the "one app at a time" rule — only Live Guard's version changed, so only its tag became public and no other app received an update notice. It adds the data-driven **"Rain details" window**, the **cyclone / very-heavy-rain safety lead** folded into the spoken news bulletin, and **Indian / Tamil-Nadu cyber-fraud headlines** (`0` new permissions over `v2.65`, so the permission-delta gate required no device-install record; the exact candidate bytes were published directly after full CI localization / manifest / regression / signature / release-asset checks without a pre-publication phone install). `releases/latest-tag.txt` advanced to `live-guard-v2.66` for the next permission delta.

Earlier on 23 October 2026 ([SMS Guard run 39905821109](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39905821109) and [Build APK run 39905821149](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39905821149)), **SMS Guard 1.1.2 / code 8** (`SMS-Guard-v1.1.2.apk`, `12,346,865` bytes, SHA-256 `3a1e425b844efae94e11eb13a5642fc036f522f616eb5a248cfa00c513a14181`), **Live Guard 2.64 / code 69** (`CleanSweep-v2.64.apk`, `14,306,731` bytes, SHA-256 `2e6da0078a0d35278dbc9cd5fcad7e45744a555d317930b11d8293f4bdf15f0f`), and **Ramesh Radio 1.20 / code 20** (`Ramesh-Radio-v1.20.apk`, `15,076,612` bytes, SHA-256 `2c090cce82874168f9fa27c4741bc94a42085948259a6c2049c6843c0ec60a44`) were also published and remain available on the GitHub Releases archive.

### Historical releases (21–22 October 2026)

On 21 October 2026, following the physical-device verification of **Live Guard 2.56 / code 61** ([run 39580876173](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39580876173), commit `cd55415`, `CleanSweep-v2.56.apk`, `13,825,964` bytes, SHA-256 `7bbb11a922860a8019e0a3cfa4fd7cc1538eaa35c4c9722754f2e08049f1dcdb`) and **Live Guard 2.57 / code 62** ([run 39585872882](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39585872882), commit `8605122`, `CleanSweep-v2.57.apk`, `13,898,564` bytes, SHA-256 `203548d3dfe3c7b2a04751c70e6192235d2252c81374f1c093fd327731a2d168`) on **OPPO A3s** and **Redmi 13 5G** (both scanned clean by Google Play Protect — **“This app looks safe”** — with live Airtel 4G/5G cell readings and `Alangudi · Rain expected within ~30 minutes` radar verification), three coordinated stable releases were published at the owner's direction:

- **Live Guard 2.59 / code 64** (`CleanSweep-v2.59.apk`, `13,953,820` bytes, SHA-256 `3668a0b5f1e7dd464a851f3d3224ca87157bbba7c4def38a90ea2935b8ef5b97`) and **Ramesh Radio 1.18 / code 18** (`Ramesh-Radio-v1.18.apk`, `14,641,505` bytes, SHA-256 `8dc0dcca9e19da1943af39119c05511c49b97ce58c98e30b927849c0f288362f`) were built, verified, and published together by Build APK [run 39606864576](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39606864576) from commit `0d87ea2`, and **Oor Arivippu 1.1.4 / code 9** (`Oor-Arivippu-v1.1.4.apk`, `12,342,853` bytes, SHA-256 `11d302800aa0598fc8e3183a29af5bf0e372bae0dc2b33648aab24b55405474f`) was published across both official repositories by `Oor Arivippu stable release` [run 39606864614](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39606864614) from commit `0d87ea2`. **All three APKs (`Live Guard 2.59`, `Ramesh Radio 1.18`, and `Oor Arivippu 1.1.4`) were installed and verified live on physical phone hardware by the owner on 21 October 2026 (`7:58–7:59 PM IST`, Alangudi `622301`)**, confirming accurate real-time `Tomorrow.io` radar agreement across all three apps (`No rain approaching right now — staying quiet` / `Clear / normal — staying silent` / `மழை அறிகுறி இல்லை – அமைதி`).
- **Live Guard 2.60 / code 65** (`CleanSweep-v2.60.apk`, `13,953,756` bytes, SHA-256 `403dbd9bd63b65b7c1117d84315938d597fedc07acb0bb42b8e0dec576f09212`) was then published alone by Build APK [run 39617943653](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39617943653) from commit `119af43` on `arena/12471a95-rp-android-apps` (`Ramesh Radio 1.18`, `PulseEQ 1.8`, `RP Vocal Remover Studio 0.1.14`, `Oor Arivippu 1.1.4`, and `Secret Message 1.1.2` were left untouched) to fix narrow-screen `FlowRow` button wrapping (`Check now` · `Test voice` · `Preview animation`) and full-width `Tomorrow.io` guide link stacking spotted in the Live Guard 2.59 device screenshots. **On 21 October 2026 (`8:16–8:21 PM IST`), the owner upgraded in-app to `CleanSweep-v2.60.apk`, confirmed Google Play Protect scanned clean (“This app looks safe”), and verified the fixed `Rain & cyclone alert` screen layout and launcher widget modes live on phone hardware.**
- **Live Guard 2.61 / code 66** (`CleanSweep-v2.61.apk`, `13,962,740` bytes, SHA-256 `e9321a64b7501aeb79df0943584978a4916f688ab57a6047350f665ccc32cf0e`) was published alone on 22 October 2026 by Build APK [run 39733591941](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39733591941) from commit `97b1cfc` on `arena/377705d8-rp-android-apps` (`Ramesh Radio 1.18`, `PulseEQ 1.8`, `RP Vocal Remover Studio 0.1.14`, `Oor Arivippu 1.1.4`, and `Secret Message 1.1.2` left untouched) to add the 4th **`Rain & storm` (`மழை & புயல்`)** `காட்சி` (`View`) mode across existing home widgets, the dedicated `CleanSweepWeatherWidget` `2×2` launcher preset, automatic urgent storm brief alerts across all widget modes, and per-mode `Open` (`திற`) deep-links. **On 22 October 2026 (`12:04–12:06 PM IST`), the owner upgraded in-app to `CleanSweep-v2.61.apk`, confirmed Google Play Protect scanned clean (“This app looks safe”), and verified the live `Rain & storm` home-screen widget (`30°C · ஆலங்குடி · No rain approaching · Wind 24 km/h · Tomorrow.io · 11:57 AM`) on phone hardware.** All 47 suites / 420 declarations, localization, `0` permission delta, and post-publication GitHub SHA-256 checks also passed.

- **Live Guard 2.62 / code 67** (`CleanSweep-v2.62.apk`, `14,280,379` bytes, SHA-256 `c13a7c256c8752889f86aadea71e958c4bc057f8186a56407638b71193bd177d`, [Build APK run 39794121797](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39794121797)) and **Oor Arivippu 1.1.5 / code 10** (`Oor-Arivippu-v1.1.5.apk`, `12,777,932` bytes, SHA-256 `1b5b5b9ef8134d77cf5565e479cd04610cc218a316baaa8f866d31eeb0f7d5a3`, [Oor Arivippu stable release run 39794121876](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39794121876)) were published on 22 October 2026 from commit `d25dbb3` (`arena/05a52d45-rp-android-apps`) at the owner's direction following physical-device testing of **SMS Guard 1.1.0 / code 6** (`SMS-Guard-v1.1.0.apk`, `12,330,481` bytes, SHA-256 `67567d1f39571edc918c7bf9a810c06e4729fb1b43c40226422230e0f051996c`, [run 39787065119](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39787065119)). Both updates ship **10 Studio Ultra-HD Tamil & English online neural voices (`5 Male HD + 5 Female HD`)** with **automatic daily Male ↔ Female voice rotation turned ON by default** and instant automatic fallback to installed Android system TTS voices offline (`0` permissions added; `Ramesh Radio 1.18`, `PulseEQ 1.8`, `RP Vocal Remover Studio 0.1.14`, and `Secret Message 1.1.2` left untouched; exact `2.62` and `1.1.5` candidate bytes were not phone-installed before publication).

- **Unified 7-App Super About Update (22 October 2026):** All **7** RP Ideas apps (**SMS Guard 1.1.1 / code 7**, **Live Guard 2.63 / code 68**, **Ramesh Radio 1.19 / code 19**, **PulseEQ 1.9 / code 10**, **RP Vocal Remover Studio 0.1.15 / code 16**, **Oor Arivippu 1.1.6 / code 11**, and **Secret Message 1.1.3 / code 5**) were built, unit/lint/emulator/signer-verified, and published on `universalrp2003/RP-Android-Apps` across [SMS Guard run 39813322275](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39813322275), [Build APK run 39816556105](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39816556105), [Oor Arivippu run 39814151234](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39814151234), and [Secret Message run 39813322396](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39813322396) (`0` permissions added across all seven apps; published directly after CI verification without pre-publication phone installation).

| App | Version / code | RP-Android-Apps release | Direct Signed APK | Bytes | SHA-256 |
| --- | ---: | --- | --- | ---: | --- |
| SMS Guard (குறுஞ்செய்தி காவலன்) | 1.1.1 / 7 | [sms-guard-v1.1.1](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/sms-guard-v1.1.1) | [`SMS-Guard-v1.1.1.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/sms-guard-v1.1.1/SMS-Guard-v1.1.1.apk) | 12,346,865 | `d6a7f0b840f75fe3e66707fc92266bd3b2ece0816bf36f6f89f7c5c032deae0b` |
| Live Guard (CleanSweep) | 2.63 / 68 | [live-guard-v2.63](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/live-guard-v2.63) | [`CleanSweep-v2.63.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v2.63/CleanSweep-v2.63.apk) | 14,281,503 | `b4ae60770e19a7fac9fa4605b35da081626fc3a4e45f9ad5b6f643ccda24ca81` |
| Ramesh Radio | 1.19 / 19 | [ramesh-radio-v1.19](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/ramesh-radio-v1.19) | [`Ramesh-Radio-v1.19.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/ramesh-radio-v1.19/Ramesh-Radio-v1.19.apk) | 15,060,196 | `26b70e29798adf1266b0a0d7aeee518e78613b29b1b7a3281561a61f0e931858` |
| PulseEQ | 1.9 / 10 | [pulseeq-v1.9](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/pulseeq-v1.9) | [`PulseEQ-v1.9.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/pulseeq-v1.9/PulseEQ-v1.9.apk) | 12,100,805 | `772880145d0f619f8dc6fd2b703f02186579b8c693d003485b66728a109c4ced` |
| RP Vocal Remover Studio | 0.1.15 / 16 | [rp-vocal-remover-studio-v0.1.15](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-vocal-remover-studio-v0.1.15) | [`RP-Vocal-Remover-Studio-v0.1.15.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-vocal-remover-studio-v0.1.15/RP-Vocal-Remover-Studio-v0.1.15.apk) | 65,032,741 | `16c8b5899f3af8e894c0a89317f84709acf2fa34ef2f129d938fa357176369d9` |
| Oor Arivippu (ஊர் அறிவிப்பு) | 1.1.6 / 11 | [oor-arivippu-v1.1.6](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/oor-arivippu-v1.1.6) | [`Oor-Arivippu-v1.1.6.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/oor-arivippu-v1.1.6/Oor-Arivippu-v1.1.6.apk) | 12,777,932 | `2f8313bc11d93dbc98be4d20ed84eeb2b860655662203e5d8bbba6bc7389d0c4` |
| Secret Message (இரகசிய செய்தி) | 1.1.3 / 5 | [secret-message-v1.1.3](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/secret-message-v1.1.3) | [`Secret-Message-v1.1.3.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/secret-message-v1.1.3/Secret-Message-v1.1.3.apk) | 29,460,361 | `2a3baf666490bec882a7f6ff85e5080a72e6c57f2c92e527601a7aca3216007c` |

The sizes and SHA-256 values are the public release assets' values reported by GitHub after publication, not build-only candidate hashes.

## Live Guard 2.54 — zero-data plans, bidirectional validity and opt-in daily watch (21 October 2026)

The 2.54 release notes are [`releases/live-guard-v2.54.md`](../releases/live-guard-v2.54.md). It adds a direct **No data (0 GB)** action and a separate booster-removal action; supports inclusive validity calculation in either direction with calendar/time selection for both fields; and makes the scheduled daily security-risk watch opt-in, including a one-time opt-out migration for existing installs. The one-time **Run the daily check now** action remains available. No permission was added.

## Live Guard 2.51 — published alone, 20 October 2026

Live Guard 2.51 / code 56 was published by Build APK [run 39407712230](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39407712230),
from `arena/1c17a6e2-rp-android-apps` at commit `821aa52`. This was the first release under the owner's
"one app at a time" rule: only Live Guard's version changed, so only its tag was public after the run.
PulseEQ 1.7, Ramesh Radio 1.13 and RP Vocal Remover Studio 0.1.13 kept their existing release pages and
assets, and Oor Arivippu and Secret Message were not touched.

The run passed the build (both variants), the required unit and regression suites — 44 suites / 400
declarations, including the ten new `RechargeSmsParserTest` cases — the Live Guard permission delta
(no permission added), the APK metadata checks and the post-publication asset check.

| Asset | Bytes | SHA-256 |
| --- | --- | --- |
| `CleanSweep-v2.51.apk` | 13,793,884 | `260120452041fcbe9d67aa76bd8c71cc1da78a40b2d57cf235a20a387e650ec5` |

The digest above is GitHub's own digest for the published asset, read back from the release API after
publication.

**What it contains:** the operator-clock expiry rule, the booster-pool counting fix, seven selectable
colour themes, a subject-grouped side menu with a reordered Home, and the "fill My plan from the
operator's SMS" card (copy and paste only — the app still declares no SMS permission). The local
date-format and twelve-hour-clock rules are unchanged.

**What it does not prove:** this build was not installed on a phone before publication, so no
physical-device result is claimed for these bytes. The previous instance of this section (Live Guard
2.50) is the last release with a recorded owner install. CI checks, a compiled APK and a published
asset are not Play Protect approval, not Play Store review and not an all-device compatibility claim.

## Ramesh Radio 1.14 — published alone, 20 October 2026

Ramesh Radio 1.14 / code 14 was published by Build APK [run 39413564341](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39413564341)
from `arena/1c17a6e2-rp-android-apps`. Only Radio's version changed, so only its tag was released;
Live Guard 2.51, PulseEQ 1.7, Vocal Remover 0.1.13, Oor Arivippu 1.1.1 and Secret Message 1.1.1 kept
their existing releases.

| Asset | Bytes | SHA-256 |
| --- | --- | --- |
| `Ramesh-Radio-v1.14.apk` | 14,526,817 | `d3372cbf5c0bcc4a11b260c49d437541fd9a901fd2593dfc61f8da9e4bbe238a` |

Digest read back from the release API after publication.

**What it contains:** the More tab's update section is a readable card with its long explanation
folded away, the first screen's search and sorting text are one-line rows that open on tap, and the
songs tab now reads **பாடல்கள் / என் பாடல்கள்** instead of "உள்ளூர் ஒலி". No new permission.

**Not claimed:** these bytes were not installed on a phone before publication. CI built every
module, ran the radio unit tests and lint, and checked the APK metadata.

**Workflow note:** this publish needed a fix of its own. The Live Guard permission gate ran even
though Live Guard was already public and compared it against its own latest tag, then failed
closed and published nothing (run 39412645425). The gate now applies only when Live Guard is the
app being published.

## Ramesh Radio 1.15 — the first screen shows stations, not paragraphs (20 October 2026)

Published by Build APK [run 39415226287](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39415226287)
from `arena/1c17a6e2-rp-android-apps`. Only Radio's version changed, so only its tag was released;
Live Guard 2.51 and the other apps kept their releases.

| Asset | Bytes | SHA-256 |
| --- | --- | --- |
| `Ramesh-Radio-v1.15.apk` | 14,543,201 | `b7ef2321f12faaf48f0d21b514a586bc6c906821d672a8f9459e55a706903ce5` |

Digest read back from the release API after publication. It supersedes 1.14, published fifteen
minutes earlier on the owner's instruction to take the Home and Tamil UI first; 1.15 contains the
1.14 update-card fix as well, so a phone that updates once receives both.

**What it contains:** six primary categories with the rest behind **More ▾ / Less ▴**, a one-line
ellipsised header, an action-first empty state, a data pill that follows the app language, and
unwrapped, centred bottom-bar labels for Tamil. No new permission.

**Not claimed:** these bytes were not installed on a phone before publication. CI compiled every
module, ran the radio unit tests, lint and the APK checks.

## Live Guard 2.53 — volume, guide, one status icon, three widgets (20 October 2026)

Published by Build APK [run 39428035172](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39428035172)
from `arena/1c17a6e2-rp-android-apps` (workflow run 39426688658 had already compiled and tested the
same source). Only Live Guard's version changed; Ramesh Radio 1.15, PulseEQ 1.7, Vocal Remover
0.1.13, Oor Arivippu 1.1.1 and Secret Message 1.1.1 kept their releases.

| Asset | Bytes | SHA-256 |
| --- | --- | --- |
| `CleanSweep-v2.53.apk` | 13,815,072 | `7d640e044ad62bf5841c38d18a741c8e8ccf06dfe9d0fea2b45e14ddc21104f4` |

Digest read back from the release API after publication. The release asset is signed and re-packed
by the publishing step, so its digest is not required to equal the candidate build's
(`13db2a88…a0e8`, recorded in `docs/candidate-build-digests.md`).

**What it contains:** one announcement-volume control opened over Home by the speaker button and
also present in Settings and the plan card; **Guide** given its own screen instead of opening the
permission checklist; the status-bar icon fixed to a monochrome glyph; the Home update card
reduced to one row with all detail in its dialog; the estimated phone age on Home; the assistant
reduced to a small symbol that opens the assistant window; and three 2×2 widgets — **Battery &
plan**, **Plan & days** (data left, days left, today) and **Security** (saved review only, no
background scan). No new permission.

## Live Guard 2.52 — short first page, readable menu, Tamil typography (20 October 2026)

Published by Build APK [run 39419657235](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39419657235)
from `arena/1c17a6e2-rp-android-apps`. Only Live Guard's version changed; Ramesh Radio 1.15,
PulseEQ 1.7, Vocal Remover 0.1.13, Oor Arivippu 1.1.1 and Secret Message 1.1.1 kept their releases.

| Asset | Bytes | SHA-256 |
| --- | --- | --- |
| `CleanSweep-v2.52.apk` | 13,811,808 | `19ba3d6c5922062add5ae9480e0b433ffa83be2225e317741d862c7a4118171b` |

Digest read back from the release API after publication.

**What it contains:** Home rebuilt around a hero card (free storage, used/total bar, Battery · RAM ·
Signal chips, scan button inside the card) with the plan card beneath and every other card under
three tap-to-open sections; a rebuilt side menu (banner, group headings with rules, icon tiles with
hints, accent rail on the current screen, language/theme footer); language-aware typography that
gives Tamil a 1.62× line box, no extra letter spacing and slightly larger glyphs. No new
permission.

**Not claimed:** these bytes were not installed on a phone before publication. Two CI compile
failures (a missing `SurfaceC` import and a missing `TextUnit.isSpecified` import) were fixed before
the green run; no device result is claimed for any of them.

## Earlier four-app batch — 20 October 2026 (initial Live Guard 2.50 release)

The four-app batch was rebuilt and published on 20 October 2026 by Build APK [run 39355649275](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39355649275),
from `arena/1c17a6e2-rp-android-apps` at commit `74b22a2`. It published Live Guard 2.50 / code 55,
Ramesh Radio 1.13 / code 13, PulseEQ 1.7 / code 8 and Vocal Remover 0.1.13 / code 14. Later solo
releases that day advanced Live Guard through 2.53 and Ramesh Radio to 1.15; the table below records
this batch's original assets, not today's version matrix. The run passed the build, unit/regression
suites, permission-delta gate, APK checks and post-publication asset checks. Live Guard 2.50 added
`ACCESS_COARSE_LOCATION`, which the gate treats as a newly added dangerous permission, so publication
required a recorded physical-device install: [`live-guard-2.50-device-evidence.md`](live-guard-2.50-device-evidence.md)
records the owner installing the exact `CleanSweep-v2.50.apk` (13,740,236 bytes) over 2.49 with Play
Protect on, Play Protect reporting "This app looks safe", the installer completing the update and the
nearby-cell list then showing four cells. **The published asset's SHA-256 is the tested digest**, so
the released APK is the installed one. That is one phone; no second device and no Play Store bundle
was tested. PulseEQ 1.7 and Vocal Remover 0.1.13 contained no functional change — their versions moved
only because the batch publishes all four apps together. Oor Arivippu 1.1.1 and Secret Message 1.1.1
were unchanged from 19 October 2026.

| App | Version / code | RP-Android-Apps release | APK asset | Bytes | SHA-256 |
| --- | ---: | --- | --- | ---: | --- |
| Live Guard (CleanSweep) | 2.50 / 55 | [live-guard-v2.50](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/live-guard-v2.50) | `CleanSweep-v2.50.apk` | 13,740,236 | `b4c183c876a8da8aff4169c975c1a1111a3229658620e99fed87cb3e645d6176` |
| Ramesh Radio | 1.13 / 13 | [ramesh-radio-v1.13](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/ramesh-radio-v1.13) | `Ramesh-Radio-v1.13.apk` | 14,526,813 | `d763d585d46d29319b18dcbe98fd37bb4ad587062210e44556bc6ae7ab1792d1` |
| PulseEQ | 1.7 / 8 | [pulseeq-v1.7](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/pulseeq-v1.7) | `PulseEQ-v1.7.apk` | 11,567,368 | `a75c411d0e854fe17357d8dc3fc5797b5bc9f4ec5e87cdc5d4d7eb7dc6b91c93` |
| RP Vocal Remover Studio | 0.1.13 / 14 | [rp-vocal-remover-studio-v0.1.13](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-vocal-remover-studio-v0.1.13) | `RP-Vocal-Remover-Studio-v0.1.13.apk` | 63,745,096 | `8f597a7f621dcfdbaf26e2c76c2b32d2585fc447dce0e915576dfb819358e8b9` |
| Oor Arivippu | 1.1.1 / 6 | [oor-arivippu-v1.1.1](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/oor-arivippu-v1.1.1) | `Oor-Arivippu-v1.1.1.apk` | 12,228,161 | `5fe6899685858cbd6a552aa303d7218b10f72af1190da6c72f9b8c054ca9343d` |
| Secret Message | 1.1.1 / 3 | [secret-message-v1.1.1](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/secret-message-v1.1.1) | `Secret-Message-v1.1.1.apk` | 29,460,361 | `35351521a72b4b1fd0f510540e15d588e05baaffd1bdd43a1fd63604ec7ddb85` |

The sizes and digests above are the release assets' own values as reported by the GitHub releases API after publication,
not build-only candidate hashes.

## Previous active stable releases — as of 19 October 2026

All six apps were published on 19 October 2026. The four-app batch (Live Guard, Ramesh Radio, PulseEQ
and RP Vocal Remover Studio) was built, verified and published by Build APK [run 39272003076](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39272003076)
from `main` at merge commit `de624572`; Oor Arivippu 1.1.1 by its standalone [run 39268547086](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39268547086);
Secret Message 1.1.1 by `.github/workflows/secret-message-wifi-test.yml` in [run 39268577963](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39268577963).
Each run checked the package, version, minimum SDK, signing certificate and local SHA-256, promoted the
release, and then re-read its own public release to confirm the asset name, byte size and GitHub-reported
SHA-256. None of the six was mirrored to `InternetRadio`: that repository keeps its earlier releases
(2.46, 1.11, 1.5, 0.1.11, Oor 1.1.0 and older, Secret Message 1.1.0) unchanged, and the updaters still
try `RP-Android-Apps` first.

| App | Version / code | RP-Android-Apps release | APK asset | Bytes | SHA-256 |
| --- | ---: | --- | --- | ---: | --- |
| Live Guard (CleanSweep) | 2.49 / 54 | [live-guard-v2.49](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/live-guard-v2.49) | `CleanSweep-v2.49.apk` | 13,734,860 | `ae85fc1b18267a6808f80c99713978d62b5aff33c3707f61d286dc712a2e511b` |
| Ramesh Radio | 1.12 / 12 | [ramesh-radio-v1.12](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/ramesh-radio-v1.12) | `Ramesh-Radio-v1.12.apk` | 14,526,813 | `ec4d0d1ea0986661fd474f8686b7b042b1afe8f360f29adbc68dafd7e8291274` |
| PulseEQ | 1.6 / 7 | [pulseeq-v1.6](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/pulseeq-v1.6) | `PulseEQ-v1.6.apk` | 11,567,364 | `0cbb29f15ef018903a69b82ae2214db35555474d468e95967253ee05630a6e74` |
| RP Vocal Remover Studio | 0.1.12 / 13 | [rp-vocal-remover-studio-v0.1.12](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-vocal-remover-studio-v0.1.12) | `RP-Vocal-Remover-Studio-v0.1.12.apk` | 63,739,000 | `9c8015f43023099a06067051bc3fe0788eb7cb8e85a81bf483d257111ae9e6d4` |
| Oor Arivippu | 1.1.1 / 6 | [oor-arivippu-v1.1.1](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/oor-arivippu-v1.1.1) | `Oor-Arivippu-v1.1.1.apk` | 12,228,161 | `5fe6899685858cbd6a552aa303d7218b10f72af1190da6c72f9b8c054ca9343d` |
| Secret Message | 1.1.1 / 3 | [secret-message-v1.1.1](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/secret-message-v1.1.1) | `Secret-Message-v1.1.1.apk` | 29,460,361 | `35351521a72b4b1fd0f510540e15d588e05baaffd1bdd43a1fd63604ec7ddb85` |

The Live Guard 2.49 permission-delta gate compared the built APK with the published 2.46 APK and found
no newly added dangerous runtime permission (the new `FOREGROUND_SERVICE_DATA_SYNC` is a normal
foreground-service declaration), so no new physical-device evidence record was required. The owner
reports that he downloaded and installed all six updates on his phone from these release pages and that
they work. That is an owner report; it does not hash-match the installed bytes to the digests above,
and GitHub publication is not Play Protect approval or an all-device compatibility claim.

## Previous active stable releases — as of 18 October 2026

| App | Version / code | RP-Android-Apps release | InternetRadio fallback | APK asset | Bytes | SHA-256 |
| --- | ---: | --- | --- | --- | ---: | --- |
| Secret Message | 1.1.0 / 2 | [secret-message-v1.1.0](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/secret-message-v1.1.0) | [secret-message-v1.1.0](https://github.com/universalrp2003/InternetRadio/releases/tag/secret-message-v1.1.0) | `Secret-Message-v1.1.0.apk` | 29,443,977 | `cc9a69d0022e49c1f653291e033bca8de0e1c4e0477731df1741cc3ddfbc5e10` |
| Oor Arivippu | 1.1.0 / 5 | [oor-arivippu-v1.1.0](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/oor-arivippu-v1.1.0) | [oor-arivippu-v1.1.0](https://github.com/universalrp2003/InternetRadio/releases/tag/oor-arivippu-v1.1.0) | `Oor-Arivippu-v1.1.0.apk` | 12,211,781 | `34858e8c6e4831e725ac7503f6613c96bcb896d659ebbdb588dcd139afc7c8b3` |
| Live Guard | 2.46 / 51 | [live-guard-v2.46](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/live-guard-v2.46) | [live-guard-v2.46](https://github.com/universalrp2003/InternetRadio/releases/tag/live-guard-v2.46) | `CleanSweep-v2.46.apk` | 13,655,296 | `92be908e773d0214c5c8dc0d9bf4254f05541fc791d6494316a0a07cfb6ea80a` |
| Ramesh Radio | 1.11 / 11 | [ramesh-radio-v1.11](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/ramesh-radio-v1.11) | [ramesh-radio-v1.11](https://github.com/universalrp2003/InternetRadio/releases/tag/ramesh-radio-v1.11) | `Ramesh-Radio-v1.11.apk` | 14,494,129 | `e27c408ac7e199fc480b15e7472e4c3bcbf121f79bb6dbddb5d875c0e48594fc` |
| PulseEQ | 1.5 / 6 | [pulseeq-v1.5](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/pulseeq-v1.5) | [pulseeq-v1.5](https://github.com/universalrp2003/InternetRadio/releases/tag/pulseeq-v1.5) | `PulseEQ-v1.5.apk` | 11,534,600 | `1860ad5282e9d2809143e6923678f467b13f55e9bee9c02b1612b7ab0622be5f` |
| RP Vocal Remover Studio | 0.1.11 / 12 | [rp-vocal-remover-studio-v0.1.11](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-vocal-remover-studio-v0.1.11) | [rp-vocal-remover-studio-v0.1.11](https://github.com/universalrp2003/InternetRadio/releases/tag/rp-vocal-remover-studio-v0.1.11) | `RP-Vocal-Remover-Studio-v0.1.11.apk` | 63,671,220 | `aea56a8676ce73339eb8eae4e29b0760676ed8300f47970490223061f876f609` |

The post-publication GitHub API check confirmed that all ten release records are public, stable (not drafts or prereleases), and have canonical release-page and APK-download URLs. For each app, the public assets in both repositories have the same name, byte size and SHA-256 digest; the four legacy destination versions are newer than their bridge versions. The APK updaters check `RP-Android-Apps` first and `InternetRadio` second; when an otherwise-valid version is present in both, the new repository has priority. Owner-provided phone screenshots dated 14 October show update-available notices for all four bridge versions; later screenshots show Live Guard reporting 2.46 installed, Ramesh Radio at Play Protect's safe-to-install screen, and PulseEQ at Android's update confirmation. These confirm device-side discovery and updater hand-off, but do not identify the supplying repository or bind the device state to the published SHA-256 digests; final installation is not shown for every app. On 15 October, the owner supplied Oor Arivippu screenshots showing a local `Oor-Arivippu-v1.0.0.apk` file with app info `com.oorarivippu.voiceannouncer` version 1.0.0 (2), Play Protect's “This app looks safe” screen, and the running app's About/update screen reporting version 1.0.0 and no newer release. The owner reports the app is working and successful testing on two devices. The displayed package/version and rounded file size are consistent with the published release, but the screenshots do not expose the APK SHA-256 or prove that the installed bytes match the published digest above. Keep hash-linked exact-build confirmation distinct from owner-reported tests and screenshots. For Oor Arivippu 1.0.1, the owner tested the debug APK from [run 38776902130](https://github.com/universalrp2003/InternetRadio/actions/runs/38776902130), built from the same app source before the version was raised; screenshots show it running at 1.0.0 with the voice picker and a place announcement. After publication, the owner also installed the debug APK from Oor test [run 38826564762](https://github.com/universalrp2003/InternetRadio/actions/runs/38826564762) (artifact `oorarivippu-test-debug-apk-10`), built from the exact 1.0.1 source; screenshots show package `com.oorarivippu.voiceannouncer` 1.0.1 (3), Play Protect's “This app looks safe” screen, and the updater reporting installed 1.0.1 with no newer release. These debug-signed builds cannot share the stable APK's bytes, and no screenshot shows an APK SHA-256, so the 1.0.1 digest below is not device hash-matched. Oor Arivippu 1.0.2 was published at the owner's request without a device test; no build of the 1.0.2 source has been installed on a phone, so its digest above is not device-tested or hash-matched.

## Previous Oor Arivippu stable releases — 15 and 16 October 2026

The earlier stable Oor releases remain available unchanged on both repositories:

| App | Version / code | RP-Android-Apps release | InternetRadio fallback | APK asset | Bytes | SHA-256 |
| --- | ---: | --- | --- | --- | ---: | --- |
| Oor Arivippu | 1.0.1 / 3 | [oor-arivippu-v1.0.1](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/oor-arivippu-v1.0.1) | [oor-arivippu-v1.0.1](https://github.com/universalrp2003/InternetRadio/releases/tag/oor-arivippu-v1.0.1) | `Oor-Arivippu-v1.0.1.apk` | 12,195,397 | `ec10c7369807748c9a5608f1a5c6a37eff5f8e1f7433cc16e984c75d8958457d` |
| Oor Arivippu | 1.0.0 / 2 | [oor-arivippu-v1.0.0](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/oor-arivippu-v1.0.0) | [oor-arivippu-v1.0.0](https://github.com/universalrp2003/InternetRadio/releases/tag/oor-arivippu-v1.0.0) | `Oor-Arivippu-v1.0.0.apk` | 12,179,013 | `b438e0dbe76c0de975a4ce35bf126b8825cd5af0976fe3db93a11ae8b6f6794d` |

**FTTH download observation — 14 October:** the owner reports that direct Brave downloads from both repositories over BSNL FTTH were very slow. Screenshots show `CleanSweep-v2.46.apk` (13.66 MB) at about 0.33 MB and 0.46 MB downloaded, with Brave estimating seven minutes remaining. This demonstrated the slowdown was not limited to the in-app updater. The owner later reported that restarting the BSNL router resolved it. That points to a transient router/session/network-path issue, but the exact cause was not established. The 31.8 Mbps speed test used a different endpoint and does not establish throughput to GitHub.

For the 14 October bridge releases, build-only runs [38514595315](https://github.com/universalrp2003/InternetRadio/actions/runs/38514595315) and [38523346072](https://github.com/universalrp2003/InternetRadio/actions/runs/38523346072) produced candidate APK hashes that differ from the published bytes. Those historical candidate records remain in Git history; [`candidate-build-digests.md`](candidate-build-digests.md) is a rolling record replaced by later candidate builds. Do not substitute candidate hashes for the published digests above.

## Previous stable bridge releases — 14 October 2026

These versions were published to `InternetRadio` so existing installations could update to a bridge client that knows both repositories. Their release records remain available unchanged:

| App | Release | APK asset | Bytes | SHA-256 |
| --- | --- | --- | ---: | --- |
| Live Guard | [live-guard-v2.45](https://github.com/universalrp2003/InternetRadio/releases/tag/live-guard-v2.45) | `CleanSweep-v2.45.apk` | 13,652,452 | `426340c89dcdb7df2dd817070054141ccb9b0da0bac12dad9a82d308b300aaad` |
| Ramesh Radio | [ramesh-radio-v1.10](https://github.com/universalrp2003/InternetRadio/releases/tag/ramesh-radio-v1.10) | `Ramesh-Radio-v1.10.apk` | 14,494,105 | `4bde78049be431e0e6533a9c69e44f13c90c7c823f449b1e385968fafa2dbd06` |
| PulseEQ | [pulseeq-v1.4](https://github.com/universalrp2003/InternetRadio/releases/tag/pulseeq-v1.4) | `PulseEQ-v1.4.apk` | 11,534,600 | `b1164d8899e75d757c1f6a2f88e14fed2a49654747812158ffd38e1bb11cd290` |
| RP Vocal Remover Studio | [rp-vocal-remover-studio-v0.1.10](https://github.com/universalrp2003/InternetRadio/releases/tag/rp-vocal-remover-studio-v0.1.10) | `RP-Vocal-Remover-Studio-v0.1.10.apk` | 63,668,936 | `ccbedc4565c78541efd44cfdf831b465d261b8eaef505b8ba477326755a5c70e` |

## Previous stable releases — 13 October 2026

These historical release pages, tags and APK assets remain on `InternetRadio`:

| App | Release | APK asset | Bytes | SHA-256 |
| --- | --- | --- | ---: | --- |
| Live Guard | [live-guard-v2.44](https://github.com/universalrp2003/InternetRadio/releases/tag/live-guard-v2.44) | `CleanSweep-v2.44.apk` | 13,632,768 | `6ebe62debf4bdf8c680c9ce39c4af4f59e15de9d2f6a57750031092d9c0fd515` |
| Ramesh Radio | [ramesh-radio-v1.9](https://github.com/universalrp2003/InternetRadio/releases/tag/ramesh-radio-v1.9) | `Ramesh-Radio-v1.9.apk` | 14,491,793 | `322245c30e1c16e937cf0333e02f2f3270966b79105114ca012e58647c70948b` |
| PulseEQ | [pulseeq-v1.3](https://github.com/universalrp2003/InternetRadio/releases/tag/pulseeq-v1.3) | `PulseEQ-v1.3.apk` | 11,533,640 | `fa5a96407ffd5439aee677fa1855c05ef5b9c5f9bee3199ea397707580ddc3cc` |
| RP Vocal Remover Studio | [rp-vocal-remover-studio-v0.1.9](https://github.com/universalrp2003/InternetRadio/releases/tag/rp-vocal-remover-studio-v0.1.9) | `RP-Vocal-Remover-Studio-v0.1.9.apk` | 63,659,576 | `e49ca9fbf96aed66351d13ae63c3d2878280b6b09be42b050c00de9d97e6b208` |

For every release, installation remains under Android's per-app **Install unknown apps** permission and installer confirmation. The updater does not silently install or bypass Play Protect.

## Round 2 releases - 27 October 2026

Verified against the GitHub Releases API asset metadata on 27 October 2026. These are published assets, not candidate-build digests. The owner subsequently reported phone testing of the podcast and launcher; this does not verify every feature or Vasanthi 1.1.3.

- [Tamil-Podcast-Player 1.2 / code 4](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamil-podcast-v1.2): `Tamil-Podcast-Player-v1.2.apk`, 11,916,695 bytes, SHA-256 `d50ae13968e0b1d45d5ce9c286dc2447afa26d0d93246cfa08eeb0d3d1d01814`.
- [Elderly-Launcher 1.2 / code 3](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/elderly-launcher-v1.2): `Elderly-Launcher-v1.2.apk`, 11,497,823 bytes, SHA-256 `029b39e2d03f27aca299cde03650448db8b185dfac3003c4ea7ec4732f18dc09`.
- [Vasanthi-AI 1.1.3 / code 6](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/vasanthi-ai-v1.1.3): `Vasanthi-AI-v1.1.3.apk`, 45,773,770 bytes, SHA-256 `4dd6de04fc4ae121e487521202e7e64184225af5aa8274ae448e0794aeae5f65`.

## Round 3 releases - 27 October 2026

Metadata read from the published GitHub Releases API after each independent release. These digests refer to published APKs, not candidate artifacts. No physical-device test of these exact builds was performed in this session.

- [Tamil-Podcast-Player 1.3 / code 5](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamil-podcast-v1.3): `Tamil-Podcast-Player-v1.3.apk`, 11,950,127 bytes, SHA-256 `15770ec6cfcf671b81cb886bceff7d2b9f3ea620d23f795145f7940b5075bb3e`, published `2026-10-27T08:20:11Z`.
- [Elderly-Launcher 1.3 / code 4](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/elderly-launcher-v1.3): `Elderly-Launcher-v1.3.apk`, 11,514,983 bytes, SHA-256 `33070c5dbd50dc3a4be0d3239ac43eff5ab1e0313e52da8f87d5986816e86745`, published `2026-10-27T08:24:39Z`.
- [Vasanthi-AI 1.1.4 / code 7](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/vasanthi-ai-v1.1.4): `Vasanthi-AI-v1.1.4.apk`, 45,790,702 bytes, SHA-256 `b4646bd856833842d701eacd0761dcbb574636b6ea432b33dba509dbd998bd1e`, published `2026-10-27T08:29:15Z`.


## Phone-tested 1.4 releases - 27 October 2026

Public asset metadata below was read from the GitHub Releases API after publication, not from candidate-build-digests. Both workflows promoted the immutable owner-tested APKs from candidate run 40485186570/source 2dacaf567d0d884e3ad839ecad608c3f456067b3, checked unchanged compiled inputs and receipt/hash, then verified package, version, pinned signer and published SHA-256. The owner supplied version 1.4 Play Protect acceptance screens and reported All good. Offline screenshots directly cover the preceding candidate, with final 1.4 behavior covered by the overall report. This is not an independent security audit.

- [Tamil-Podcast-Player 1.4 / code 6](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamil-podcast-v1.4): `Tamil-Podcast-Player-v1.4.apk`, 11,983,627 bytes, SHA-256 `0232ecd612b04686145abe39191ca42e01c318bf9e7ea741de1e6af09e13a5be`, published `2026-10-27T10:17:56Z`. [Publication run 40486908497](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40486908497).
- [Elderly-Launcher 1.4 / code 5](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/elderly-launcher-v1.4): `Elderly-Launcher-v1.4.apk`, 11,514,811 bytes, SHA-256 `7cfcde5ec9500281d50704cac17c94e9915c07c0e53dc7bdf3daab5c48899232`, published `2026-10-27T10:21:49Z`. [Publication run 40487465425](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40487465425).

## SMS Guard and Voice Notes — 28 October 2026 owner review

Public assets verified through GitHub release metadata; both release workflows succeeded. Owner reports both work on their phone. Screenshots show version/update metadata, SMS OTP sender-only controls and Voice Notes editing, not a hash-matched installation or exhaustive behavior test. Redmi/MIUI inbox refresh remains unvalidated on the friend's device.

| App | Public APK bytes | GitHub SHA-256 | Workflow |
| --- | ---: | --- | --- |
| SMS Guard 1.1.9/code 15 | 12461665 | `7e0f0aac34ced84c3ff608dea1baadb54e57400f63aa9c79e6b1c782142f7fc2` | [40552415159](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40552415159) |
| Voice Notes 1.2/code 3 | 12113492 | `c779d3650af3e9d23e40fd80b05c0d03f7e4189ada31ee20f7bb89df224e28b0` | [40552415178](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40552415178) |

Radio 1.28 publication is separately requested; no public radio digest is claimed here yet.

## Ramesh Radio 1.28 publication verified

[Run 40612310475](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40612310475) completed successfully. GitHub confirms stable public release `ramesh-radio-v1.28`, asset `Ramesh-Radio-v1.28.apk`, 15,158,504 bytes, SHA-256 `9c5a69b82e1a98794c66d4b0b337200b2f6fe61a9379e52e6c97a7bd6b8c2a9c`. Owner-tested candidate behavior is documented separately; installed and publication-rebuilt bytes are not hash-matched. Website download metadata and mirror pin are updated only after this public verification.

## Live Guard 2.79 — 30 October 2026

Published by [immutable promotion run41052024326](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/41052024326) from successful candidate run41049481796/artifact12974397087/source`8bd7cf95393cd4f33e21aa005ed650a4c32a921d`, without rebuilding the APK. [Public release](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/live-guard-v2.79), published at2026-10-30T11:59:51Z.

| File | Bytes | SHA-256 |
| --- | --- | --- |
| `CleanSweep-v2.79.apk` | 14,479,951 | `95a050510786f1e4a34746cb0b3dcf5d3a3a032ec61052a94745d8f7719941ac` |

Version2.79/code84; package`com.universalrp.cleansweep`; minimum API26; pinned replacement signer verified. Both candidate JVM variants passed all510 required regressions. Promotion rechecked artifact/run/source, unchanged compiled inputs, exact size/hash, package/version/non-debuggable state, signer and built-permission delta against public2.75; no dangerous permissions were added. GitHub draft asset digest was checked before publication, the canonical URL checked after publication, and public bytes re-downloaded and hash-checked in CI. No APK was downloaded into the Arena workspace.

Owner-reported acceptance and three UI screenshots are recorded in [the acceptance receipt](live-guard-2.79-owner-acceptance.md). The installed APK hash was not independently measured; no universal device/Play Protect/translation-fidelity claim. Same-key users update normally without uninstalling. Existing release assets and the legacy backup repository remain unchanged.

## Live Guard 2.81 — 31 October 2026

Owner-authorized [exact-artifact promotion41186750835](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/41186750835) succeeded. Public release429825220, published2026-10-31T08:59:10Z; source08c339448a3bc2a286b1340c217eb256c6abdac8, approved signed run41181427941/artifact13035561625. No rebuild.

| Asset | Bytes | SHA-256 |
| --- | ---: | --- |
| `CleanSweep-v2.81.apk` (asset694885172) |14,500,707| `c851a09f20a0799a49789047d970f2ca512d71a53d16699cd19c36ef57517805` |

Packagecom.universalrp.cleansweep; code86; min26/target36; owner-backed signer7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d. Both candidate JVM variants passed548 required regressions. Publisher rechecked provenance, exact bytes/hash/package/version/non-debuggable state/signer and built permission delta against hash-pinned public2.79; seven dangerous permissions unchanged. Optional precise-alarm special access is new relative to2.79, not a new dangerous permission or a universal timing/network/audio guarantee. Draft digest/canonical URL checked before publication; public bytes re-downloaded/hash-checked in CI. No APK stored in the Arena repository.

Owner phone acceptance and publication authorization: [receipt](live-guard-2.81-owner-acceptance.md). Owner reports successful playback, screenshots show14:22 completion→14:52 next check with30m selected; no independently measured installed-phone hash, continuous unplugged trace, universal OEM/all-interval or Google clearance claim. Earlier CI wake failure remains recorded. In-place same-key update; no data reset. SMS/Oor remain unpublished/deferred at commitc96dd9e9; all older release assets unchanged.

## SMS Guard1.1.15 — 31 October 2026, unresolved Play Protect warning disclosed

Owner authorized the latest bug-fix release despite the sensitive-data installation block. [Publisher41214912314](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/41214912314) succeeded with **no rebuild**, promoting selected source `71c2cd915a78c45092ae2a7091dfe57e1b603ded`, signed candidate run41214460439/artifact13047597952. Public release430017209, APK asset695734163 and checksum asset695734161, published `2026-10-31T15:27:31Z`: **SMS-Guard-v1.1.15.apk**, **12,824,500 bytes**, SHA-256 `ca6f4e80a7e417c2f86d25ec7f496f120f6f9f0d44525a2b8af04b5bbf4ee01e`. Package/code/minSDK/nondebuggable, established signer vs public1.1.11, actual no-new-dangerous-permission comparison, selected archive hash, draft asset re-download and final public metadata checks all passed. Existing releases/records/signing identity were not replaced. No exact-build phone/natural-SMS test or Google clearance is claimed. [Warning and audit access](sms-guard-play-protect.md) · [Complete receipt](sms-guard-1.1.15-verification.md).


## SMS Guard1.1.16 — 31 October 2026, informed SMS-only default setup

Owner authorized SMS-only default mode with one-time MMS acknowledgement, banner removal and publication. [Publisher41219792154](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/41219792154) succeeded without rebuild: source `8bc7f5e620c7f3656e17017dd263c6f059a9b544`, candidate41219146110/artifact13049163137; release430049093/APK695875803/checksum695875811, published2026-10-31T16:28:10Z. **SMS-Guard-v1.1.16.apk**, **12,824,500 bytes**, SHA-256 `db279d30f2ff32606cf808172c91686b3641cdf2f07eb113813a03ddd74ba2df`. Packagecom.universalrp.smsguard/code22/min26/target36/nondebuggable/established signer, exact candidate archive and emulator evidence, unchanged compiled inputs, actual no-new-dangerous-permission comparison vs1.1.15, draft re-download/hash and public asset metadata passed. Exact signed APK passed Android35 real chooser/cancel/acknowledgement/incoming synthetic SMS and same-key update retention checks. No physical-phone, carrier MMS or Google verification of1.1.16 claimed. Previous1.1.15 bytes preserved; owner’s earlier safe-scan observation is device-specific. MMS remains unsupported, with explicit loss/resend risk and content-free notice only. [Receipt](sms-guard-1.1.16-verification.md).


## Tamilan Store0.8 — 1 November2026

Owner-authorized exact-artifact [publisher41256209522](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/41256209522) SUCCESS; source478a6fa77ec988575b3df3e4e13c70c830325e72, candidate41255179187/job124696719729/artifact13063301085, archiveSHA68d690803c49714dc9847483c6139195f37919c58c598c9a6695bbb118d911b7. Release430268186/APK696852937/checksum696852940, public2026-11-01T00:19:21Z. **Tamilan-Store-v0.8.apk**, **19,276,334 bytes**, SHA-256 `3fae24373a6ead0bab0c0b2ad56a80a3b191de7a44ca69b50561deac3eea8474`. Same package/code8/min26/target36/nondebuggable/established signer; actual full permission comparison vs immutable0.7 found no added permissions. Exact release emulator update/language/pause/gallery proof, compatible-input preview installer regressions, pinned archive/evidence, draft verification and public re-download/hash passed. No rebuild or replacement. No physical-phone/Google clearance for0.8 claimed. Read [receipt](tamilan-store-0.8-verification.md). Other accepted APKs/held Oor unchanged.

## 1 November2026 — authorized battery/HD fixes (same-key updates)

Publication41291004476/job124802071983 SUCCESS. Source184df48396cf5797bcfdf9880e307673631efd7d; signed candidate41290393202, Android35 updates preserve UID, synthetic private data and prefs/restart; exact Voice Notes release target completed real synthetic Tamil/English MP3 playback and rejected corrupt audio. Full merged permission equality and mandatory dangerous-permission delta passed. ZIP/APK/signers checked again; draft/public bytes re-downloaded and matched. No old release or APK replaced; no physical phone/Google/charger-sensor proof claimed.

| Release / asset | Bytes | SHA-256 |
|---|---:|---|
| live-guard-v2.82 · `CleanSweep-v2.82.apk` | 14,505,867 | `3964b17235b107db1c7a07d92bd5d32fbe0bf29127eafcdd97d7f50f9aa677f5` |
| voice-notes-v1.3.4 · `Voice-Notes-v1.3.4.apk` | 13,135,195 | `1aa2ea8eb1037098881ce4a0a4329b6164f77a77e0ab31112610fa2d03f8094a` |

Live Guard release430464154/APK697815080/checksum697815078, public2026-11-01T09:58:01Z. Voice Notes release430463361/APK697811787/checksum697811788, public2026-11-01T09:57:54Z. Stable certificate7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d. Update current same-key installations; do not uninstall/clear data. The first publisher's draft-tag API404 was resolved by resuming the pinned draft ID without uploading/replacing its assets.

## Tamilan Store0.9 — exact stable signed/native-tested candidate published

Publisher [41291859681/job124804572690](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/41291859681) SUCCESS, release430469827/APK697837606/checksum697837603, published2026-11-01T09:09:44Z. [Tamilan-Store-v0.9.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/tamilan-store-v0.9/Tamilan-Store-v0.9.apk): **19,309,106 bytes**, SHA-256 `6b19a94be83e47e54093f9f73f9b4798d736857fc4cd16e4e7f10c7424350bab`; checksum sidecar89B/SHA `fa48f3ba88e6e0ddb1deb7cd51b7ed78158cd066139b0cfa5728c54ee7f696b3`.

Sourcee8aacc05eddb356c4c66d230b9c4a70782a6b725/code11; signed41291274414 and native41291274381 SUCCESS. Exact artifact13077013499/ZIP17,898,073B/SHA `7a91e6c5a2af793abf29dc9d6491c1fc402898076bf1df933aa792062eaa9e2d`. Stable signer7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d, package/min26/nondebuggable/full permission equality against pinned0.8, native archive/installer/compact UI tests, signed release JVM/lint and exact Android35 normal0.8 update/UID/private file/language/motion/restart all passed. Debug-over-release installation rejected; no bypass/uninstall/clear. RC1 is a historical different artifact, not relabeled stable; RC-to-stable compatibility follows same signer/higher code, not a separately executed exact RC update probe.

Publisher checked both exact source workflows/required steps, ancestor/unchanged compiled inputs, ZIP/APK receipt/signature/permission delta and immutable baseline, then re-downloaded/hashed draft and public APK bytes. Public0.8 release430268186/assets696852937+696852940 unchanged. No rebuild, asset overwrite, tag replacement or unrelated publication.281 source tests passed at candidate preparation; publication-source287 regressions pass after fail-closed promoter and non-destructive signer guidance tests. No physical-phone/PlayProtect/OEM overnight proof of these exact stable bytes. Store harmful-app history remains unresolved; stop if warned, never bypass or reset. Only owner-authorized Store/VN/LG new assets were published.

## Launcher1.7 — exact owner-accepted candidate, 1 November2026

- [Elderly-Launcher-v1.7.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/elderly-launcher-v1.7/Elderly-Launcher-v1.7.apk):11521755 bytes; SHA256 `13ce20550e9493f6492a399e5bfad72d8fdd95af9e7d0838b7fd0219f543bfec`.
- Candidatec4331d91/run41309213845/artifact13085047634; exact-byte publication41312659562/job124866111589 SUCCESS, release430611845/APK698463228/checksum698463220, public2026-11-01T13:44:12Z. No rebuild; draft/public bytes verified, previous public assets unchanged.
- Owner accepted and authorized publication; installed-phone hash/audible output not independently matched. No Google, all-OEM or completed-emergency-call proof. Site gallery uses only privacy-reviewed crops; installed Store0.9 retains its earlier bundled gallery. New Store source gallery waits for a separately authorized release.

## Live Guard2.87 — authorized exact-byte publication, 2 November2026

| Release / APK | Bytes | SHA-256 |
| --- | ---: | --- |
| live-guard-v2.87 · `CleanSweep-v2.87.apk` | 14,670,451 | `31df0d1314f3e6a5d6d559dfac2dd96ff87a1c0cb60e03176000f4d8c907e715` |

Source `52b525888631b12ba281e0df328d466013de8f7c`; code92/package`com.universalrp.cleansweep`/min26; signer`7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`. Build41407403574/job125152452757/artifact13124038781 passed669JVM68suites, lint, signing/full unchanged permissions, normal2.82 saved-data update/native checks. Publisher41409032348/job125157571083 independently verified archive/APK/signature/permissions, re-downloaded draft and public bytes, and preserved all previous public release assets. Release431191311/asset700956127; published`2026-11-02T07:52:14Z`. No rebuild. Owner accepted2.86 and authorized this announcement-only follow-up.2.87 not phone-installed/audibly tested; not provider accuracy/Play Protect clearance. Receipt:docs/live-guard-2.87-publication-receipt.json. Other apps unchanged; Store live catalog metadata only, no Store APK release.

## Live Guard2.89 — corrected owner-approved three-segment meter, 2 November2026

{"publication_authorized": true, "only_app": "cleaner", "default_on_notice_authorized": true, "all_topics_default_authorized": true, "new_phone_test_required": false, "three_segment_revert_authorized": true, "source": "38b469547c0f23a0ff0e7fd3899ae6048bdc60dd", "run_id": 41456236839, "job_id": 125313509970, "artifact_id": 13148701222, "archive_sha256": "574b2f30cb6fc15a85c668e78136959338a1d63d3938c84fc7d59255450516b4", "apk_sha256": "1eb064d81102c7cc32fb1cb9ea386b6cb3aa235900b1c119b1783b68f342c698", "bytes": 14719995, "required_jvm_tests": 790, "required_suites": 74, "required_android35_native_tests": 4, "tag": "live-guard-v2.89", "release_id": 431535692, "asset_id": 701965379, "published_at": "2026-11-02T14:07:01Z", "url": "https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v2.89/CleanSweep-v2.89.apk", "signer": "7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d", "rebuilt": false, "physical_phone_tested": false, "installed_phone_hash_matched": false, "play_protect_clearance": false, "prior_public_assets_unchanged": true, "promotion_run": 41458813358, "promotion_job": 125322280250}

Exact tested bytes promoted without rebuild; prior public releases unchanged. No corrected physical-phone/audio/live-provider/PlayProtect proof.

Live Guard2.89 website completion: PR83/main08f8cd21fa04e676b152eb278f8ddeb36c7ac6ae; Pages41461910400/deployjob125333808884/deployment7494684338 SUCCESS2026-11-02T14:30:10Z. Actual live metadata and exact public APK/ZIP bytes verified. Metadata follow-up CI41459148110 successful but not promoted; public APK remains1eb064d81102c7cc32fb1cb9ea386b6cb3aa235900b1c119b1783b68f342c698.

## Owner-accepted Oor Arivippu1.1.16 — 4 November2026

Exact configured native candidate promoted without rebuilding by41751132736/job126316197572, release433392185/APK707716347/checksum707716348. APK `Oor-Arivippu-v1.1.16.apk`:12891948bytes/SHA256 `3d7119ae7d843ee57c4ca2a69df5ef6bfedf4e90210af20ceb4e74a6f5b42fee`, established signer7366d76…; prior public assets unchanged. Source6858701/native41669768816/artifact13249211486; full publication receipt `oor-about-guide-1.1.16-publication-receipt.json`. Owner says perfect/publish; no independent phone-hash/audio/OEM/security/PlayProtect clearance claim. Public15 and its masked screenshots remain preserved and labelled15.


## Live Guard2.95 — 4 November2026

`CleanSweep-v2.95.apk` — 14764951bytes — SHA256 `b51d355d113511f45a6cf121fffc0765f188b578e69001e11e4f986f0a7eecb7`. Exact verified configured candidate (run41775933822/job126396167317/artifact13297955668, archiveSHA `4b5b59d9db00b0f173f17ada79f8803d9fb4793d5a497599c7f882e62d57e594`) promoted without rebuilding by41777666831/job126401682358, release433537408/APK708318869. Public2.94 and older assets unchanged. Same signer, no permission delta; 923 required JVM tests/89suites/418Python/9Android35 native tests, not physical dual-SIM, OEM-modem, audio or Google clearance proof.
## Live Guard2.94

`CleanSweep-v2.94.apk` — 14762179bytes — SHA256 `c26de0c09022ea5d05169c238f91308de367dc2e0ccb16c902699d17de34c195`. Exact verified configured candidate promoted without rebuild; public2.93 and older assets unchanged. Same signer, no permission delta; Android35 synthetic tests, not physical/audio/dual-SIM/Google clearance proof.

## SMS Guard 1.1.17 — 4 November 2026

Exact tested `SMS-Guard-v1.1.17.apk`: **12,840,884 bytes**, SHA-256 `b9a7befd1e2c2b3afac8272994f374efdf92fa2151b6d4b624e25168566cd8dd`. Source e194b6d9018e0d6a5704f6db738dc91996adf0bd, candidate41827320776, publisher41828474358, release433882628, asset709405003. No rebuild; public1.1.16 IDs/digests preserved. Android35 exact-byte update preserves UID, role and synthetic SMS; full permission equality passed. No phone/audio/Google claim.

## Oor Arivippu 1.1.17 — 5 November2026

Exact configured/tested APK **12,908,336B**, SHA-256 `7b7ad216bc2b5cdbb4c2d1e6323bcd637c49a6365b804e62fa9bd9d1998c708f`, source2d9e7d84e5329c35780481fc32a725b20367bdae, candidate41988266646/artifact13397505454, publisher41989305749. Release434905730/asset712530334. No rebuild; prior public assets unchanged. Same signer/full permissions, public1.1.16 saved-data/Keystore update and bilingual100%/200% home UI passed on Android35. No physical-road/audio/Google claim.

## Tamilan Store0.10 — owner-accepted exact background-download update

Published2026-11-05T16:19:25Z, release435432949/asset714002527. APK **19,476,375B** SHA-256 `d359a17252551a5503cd5814f89da132e3f307205a24f2302436b457c25f488b`. Source d887aad0f9309b387472861502c44312e74bbfae, candidate42060013559/artifact13431762396; native42060013567; archive/installer42060013507; publisher42063138056. No rebuild; all earlier public release asset IDs/sizes/digests checked unchanged. Same-key public0.9 update preserves UID/private file/language/motion/restart and full permissions. Owner reports background downloading works; no independent phone-hash or Google/Doze/all-OEM claim.

## Oor Arivippu1.1.18 — 6 November2026

Exact GPS-verified APK **12,924,720B**, SHA-256 `e224ed2a9db1494c480c14e616821b24fbc73bd2ec48fea05390f401281ef0da`, source02e98aad51e4f72ee8e44c622243d47c61934abd, candidate42163141442/artifact13477479675, publisher42164167011. Release436107627/asset715932949. No rebuild; all previous public assets unchanged. Same signer/complete permissions, saved-data/Keystore upgrade, bilingual100%/200% and three native UI/deadline/cleanup tests passed. Owner explicitly authorized scoped fixes and publication without another phone test. No physical GNSS, reboot-cure or Google-clearance claim.

## Oor Arivippu1.1.19 — synchronous lifecycle guard

12,924,720B, SHA-256 `f00fefa61f8b0c3282746749a32cf9c17d2b9a62b38477a783573b6de9b3bb02`, source10f7d339b5451020bfb5fcb9fbba352ea38bdec1, candidate42169463061, publisher42170377449, release436142996/asset716068902. Four actual native tests, including no-frame pause/destroy cleanup, exact public1.1.18 data/Keystore update and bilingual100%/200% controls. No rebuild/overwrite; earlier public assets unchanged. No physical GNSS/reboot-cure/Google claim.

## Oor1.1.20 and Store0.11 — authorized reported-issue corrections

Oor1.1.20/code25: **12,924,720B**, SHA256 `cf92399ca366e6ceb106cfa276579b7d6bf6980e2014f0af8e3f247de9ced19f`, release436223513/APK716334026. [Verification](oor-1.1.20-location-review.md) and [publisher42182257081](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/42182257081). Retains aged/not-live foreground GPS details without prolonging the30-second request.

Store0.11/code13: **19,476,379B**, SHA256 `1bee9ec8f12bf14e295aae3df05544700d58a88f450d263673fbcf0bfa57655b`, release436230267/APK716355266. [Verification](tamilan-store-0.11-catalog-recovery.md) and [publisher42183336391](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/42183336391). Cache-safe manual catalog refresh and provider-descriptor reads; full integrity and approval protections retained.

Exact signed candidates promoted without rebuilding, no added permissions, previous public release assets unchanged. Same-key upgrade and Android/native proofs are documented separately from unverified physical-phone/OEM/browser/Google outcomes. No user screenshots published. To keep the existing800MB mirror budget, older Store0.10 and Live Guard2.89 APK/ZIP website mirrors are retired; their immutable GitHub APK/checksum release assets remain available. Current14-app downloads and14 explicitly retained historical/current APK/ZIP pairs keep strict live checks.

## Live Guard2.96 — clearer bilingual rain details, 6 November2026

Exact `CleanSweep-v2.96.apk`: **14,771,791B**, SHA256 `92c7b0ffb4a2d714fe8dbcab190161558c06b7cb086754b1cbf61d30b2da384c`. Sourceae3983cdb08be4f94d6db5103ea75fd0f97925c1, signed/native candidate42192308574/job127807050049/artifact13491031759; 927 required JVM cases/90suites, complete permissions/signing, exact public2.95 UID/data/preferences/restart upgrade and10 Android35 tests including bilingual100%/200% rain details passed. [Publisher42194188228](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/42194188228)/job127813226741 published release436304326/APK716589631 at2026-11-06T09:19:58Z, without rebuild or prior-asset changes. [Evidence and limits](live-guard-2.96-rain-review.md). No phone/weather-accuracy/audio/OEM/Google claim. IMD rain warnings are linked, not automatically imported. Website replaces the older2.95 mirror, not its immutable GitHub APK/checksum assets.

## Live Guard 2.97 — home removal and explicit GPS-to-home save

Exact `CleanSweep-v2.97.apk`: **14,784,299B**, SHA-256 `121b2c757996910849c76b70f8aa980548e65a84f5fc1e8e0bd6ffda793e92fe`; signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`. Candidate source `7d532c29bf37d76abbbba56508e156237b6640b9`, run 42378243860, artifact 13577480015. Passed 940 required JVM cases/92 suites, lint, full permission/signature continuity, exact public 2.96 UID/data/preferences/restart upgrade and 14 required Android 35 native tests (including four home-control cases in English/Tamil at normal/double fonts). Published 2026-11-07T13:59:18Z, release 437610698/APK 720860166, without rebuilding or modifying previous public assets. [Evidence and limits](live-guard-2.97-home-review.md). The older 2.96 website mirror is retired to retain the existing 800 MB budget; its immutable GitHub APK/checksum assets remain available. No independent phone GPS/weather/audio/OEM/Google claim.

- Oor Arivippu 1.1.21 / code26: `Oor-Arivippu-v1.1.21.apk`, 12924720 bytes, SHA-256 `e65e1bdbabebc89edbe994894eb1554ce1c7583b8cdb8940aaf0eee054975258`. Publisher run42612605769; configured native geometry run42611582857 passed. Same stable signer, no added permissions; not installed on a physical phone.

- Tamilan Store0.12/code14: `Tamilan-Store-v0.12.apk`, 19476375B, SHA256 `29ad4b2a8b3dc575ef2e6707bc81e27dcfc0541a69bfef350f1a83ddd4298cce`. Exact signed public0.11 update/data/setting/restart checks, Android15 archive/installer and screen-off regression plus retained failed-ID refresh regression passed. Published without rebuild; not installed on a physical phone. Store0.11 GitHub assets retained, superseded Pages duplicate retired to preserve800MB budget.

- Live Guard2.98/code103: `CleanSweep-v2.98.apk`, 14785591B, SHA256 `cab58416b8bbe40f8800b8250b05045d04001055c648ff71ff5b1db112498d44`. Exact signed2.97 upgrade and data preservation,943 JVM/92suite and16 Android35 native tests passed. No permissions added; not installed on a phone, no live AI/GPS accuracy claim. Prior public assets unchanged. Superseded2.94 Pages duplicate retired; GitHub release retained and Store offline LiveGuard2.82 fallback untouched.

- Live Guard 2.99/code104: `CleanSweep-v2.99.apk`, 14785431B SHA256 `d11818d1539d10061bf76060874e84a4bdfc4628c1dee1a5389dd0f89fd88b05`. Exact tested bytes, 943 JVM/92 suites/16 native checks, signed 2.98 upgrade/data continuity; not phone-installed or audio-verified. Prior public GitHub assets unchanged; current releases only mirrored on Pages.
- Live Guard 3.00/code105: `CleanSweep-v3.00.apk`, 14781579B, SHA-256 `286f172054f0a9b10a16d673f49acff1a3bac3d8b3686c9ddf65c27b2b2a5940`, signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`. Exact tested bytes from candidate run 43190705826/job131088982460/artifact13931866643 (archive SHA `adc3eef8576a24f602ef08f7df00485d0f2d3f7fbcc445eefcfe3df93eafb4b8`); 954 JVM tests in 93 suites plus 16 Android 15 native checks green, including a real signed 2.99-to-3.00 upgrade with app data preserved. Publisher run 43194169438 SUCCESS; release 442745969, asset 738911635; public 2026-11-12T09:45:13Z. Owner authorized publishing without a new phone test ("It was no a major bug so you can publish with test its oky"). Not rebuilt. Owner installed it on a physical phone on 12 November 2026 and About reads v3.00; screenshots of My plan, the 4G/5G split and the pill-size control are published in `site/live-guard-guide.html`. No on-device SHA-256 comparison was taken, so the installed-hash claim stays unverified.

- System App Disabler 0.1.0/code1: `System-App-Disabler-v0.1.0.apk`, 11635233B, SHA-256 `0ea5d450266586c5c882e72ccd7f64e0fa16a38de10df8b5d0b548aa1331b734`, signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`, package `com.universalrp.appdisabler`. Exact tested bytes from candidate run 43377851277/artifact 14015117543; publisher run 43378139429 SUCCESS; release 443885601, asset 742539733; public 2026-11-13T06:22:01Z. The candidate ZIP hashes to `48b94498d1740e6a7276b73d33c8508c65604d4e86d223d0df956db376291ae4` and its APK to `0ea5d450…`; the site and both catalogs pin the APK digest, which is what a download actually produces. Not rebuilt, not debuggable, owner-tested on a Xiaomi HyperOS phone (disable with Shizuku plus the suspend fallback) but no on-device hash read-back and no Play Protect clearance.

- Tamilan Store 0.13/code15: `Tamilan-Store-v0.13.apk`, 19906055B, SHA-256 `8efc49af3ab281720dd4a4cfedc9afcc319f8f578211796a16cc5aa5c0fa155b`, signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`. Ships 15 apps (adds Android TV Guard 1.5.1 and System App Disabler 0.1.0) and keeps the frozen twelve-app legacy endpoint working for older Store builds. Exact tested bytes from candidate run 43385879437/artifact 14018727997 (archive SHA `e21a82e22af7f01e5cd310f9c072b4ec37206092ae948e416604bf044f0ec0ee`); publisher run 43387318586 SUCCESS; release 443943792, asset 742749458; public 2026-11-13T07:39:58Z. Android 15 same-key update over public 0.12 preserved data/language/motion/restart, both new apps listed, no permission added; screen-off regression green. Not rebuilt; not installed on a physical phone; no Google clearance.

- System App Disabler 0.2.0/code2: `System-App-Disabler-v0.2.0.apk`, 11651613B, SHA-256 `1f653dd99a68ae5877a5ebd9c178b790e5761866a2dc7c785393d4f298b0b196`, signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`, package `com.universalrp.appdisabler`. Exact tested bytes from candidate run 43410268620/artifact 14028948231; asset uploaded and published by run 43429863393 SUCCESS; release 444232326, public 2026-11-13T13:00:26Z, tag on `e7ee942`. The candidate ZIP hashes to `cfb9ac11e8dd2b087944aef7de2cec3200dae6ac024385ac52a551654382135d` and the APK inside it to the digest above; GitHub's own stored asset digest matches. Not rebuilt, not debuggable, min API 26. Owner-tested on one Xiaomi HyperOS phone from these exact screens; not a Play Protect clearance, and no other phone model was tested.

## Owner-authorized 16 November 2026 publication

- Weekly-Money-v0.10.apk — 10,120,630 bytes — SHA-256 `5f05a9bd070d451b0db51560f3e1304903db2e64cc2c402843f64c6924730494`; exact owner-tested bytes, persistent notebook package/key.
- Tamilan-Store-v0.14.apk — 19,906,251 bytes — SHA-256 `3d804fc152bddb9df75f92d62d9e2bc18ec3c11c32fc6fd81736fd8fbf0181a5`; exact successful Store0.13→0.14 same-key upgrade candidate.
- Detailed publication IDs/provenance: `weekly-money-0.10-publication-receipt.json` and `tamilan-store-0.14-publication-receipt.json`. No published assets were overwritten.

## Weekly Money TEST0.11 — owner approved

- Release: https://github.com/universalrp2003/RP-Android-Apps/releases/tag/weekly-money-v0.11
- Published: 2026-11-16T11:34:21Z; exact artifact14219741171 from successful run43852699502; no rebuild/re-sign.
- APK: 10137014 bytes, SHA-256 `83600bfa2b50a9989cf9cfbffb1a72b1da3f54b27163d5d591e31ba16c3aa2a4`.
- Package/key retained; code11. [Receipt](weekly-money-0.11-publication-receipt.json).

## Weekly Money 1.1 — public

- Release: https://github.com/universalrp2003/RP-Android-Apps/releases/tag/weekly-money-v1.1
- Published: 2026-11-17T01:00:27Z. Promoted from successful run 43991161598 by publisher 43992133375 without rebuilding.
- APK: 7,434,055 bytes, SHA-256 `1ebae14f47b05458376e2346421d9c68b4d20874b8101114abfc9d6a09f887c0`.
- Same package and signing certificate, code 13. Synthetic Android 15 and 1.0 in-place upgrade tests passed; not yet tested on a physical phone. [Receipt](weekly-money-1.1-publication-receipt.json).

## Weekly Money 1.2 — public

- Release: https://github.com/universalrp2003/RP-Android-Apps/releases/tag/weekly-money-v1.2
- Published: 2026-11-17T01:58:33Z. Promoted from successful run 43997105422 by publisher 43999516682 without rebuilding.
- APK: 7,434,059 bytes, SHA-256 `437b5c742c4164477ba16b64bed6aca7bb2e7ca641c46b9f11e17ef65e30c1e5`.
- Same package and signer, code 14. Android 15 and 1.1 in-place synthetic upgrade passed; not physically phone-tested. [Receipt](weekly-money-1.2-publication-receipt.json).

## Weekly Money 1.3 — public

- Release: https://github.com/universalrp2003/RP-Android-Apps/releases/tag/weekly-money-v1.3
- Published: 2026-11-17T02:24:11Z. Exact successful run 44001102380 artifact promoted by publisher 44002563015 (second attempt; the first left a verified draft) without rebuilding.
- APK: 7,434,059 bytes, SHA-256 `ec2606b774f916633d502d1b62f4891034423681f946128efac42c7374c3a416`.
- Same package and signer, code 15. Android 15 and 1.2 in-place synthetic upgrade passed; exact build not confirmed physically phone-tested. [Receipt](weekly-money-1.3-publication-receipt.json).

## Weekly Money 1.4 — public

- Release: https://github.com/universalrp2003/RP-Android-Apps/releases/tag/weekly-money-v1.4
- Published: 2026-11-17T04:08:02Z. Exact tested run 44011689271 artifact promoted by publisher 44014964552 without rebuilding.
- APK: 7,483,207 bytes, SHA-256 `b4e1ac9625d0576691c1a20605b5375f664ecfe3863b52c7821fce6ae4e4ad23`.
- Same package and signer, code 16. Android 15 and 1.3 synthetic in-place upgrade passed; user reports phone features work but installed APK hash not checked. [Receipt](weekly-money-1.4-publication-receipt.json).

## Weekly Money 1.8.1 — public

- [Weekly-Money-v1.8.1.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/weekly-money-v1.8.1/Weekly-Money-v1.8.1.apk): 1,429,609 bytes; SHA-256 `72acbd140b95f570ce3361c8efaf422327ea95f7f48104bcf1df0d9332b84154`.
- Exact signed candidate from CI run 52705909587 published without rebuild by publisher run 52706661709. About page adopted the shared unified section (`RpIdeasAboutSection` from `:shared`) after 1.8 shipped a hand-rolled subset missing required elements; no other behaviour change. Not installed on a physical phone. [Receipt](weekly-money-1.8.1-publication-receipt.json).

## Weekly Money 1.8 — public

- [Weekly-Money-v1.8.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/weekly-money-v1.8/Weekly-Money-v1.8.apk): 1,370,882 bytes; SHA-256 `9029975f04ec82984e96430cdeef3a5b33b42423d51075373146b88b623c2ecc`.
- Exact signed candidate from CI run 52701579266 (unit tests plus `:weeklymoney:assembleRelease`; badging/signer/versionCode 20/versionName 1.8 verified in the workflow) published without rebuild by publisher run 52702280864. The size drop from 1.7 is R8/resource shrinking in the current build (1.7 was built unminified). Not installed on a physical phone; no emulator upgrade run for 1.8. [Receipt](weekly-money-1.8-publication-receipt.json).

## Weekly Money 1.7 — public

- [Weekly-Money-v1.7.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/weekly-money-v1.7/Weekly-Money-v1.7.apk): 7,499,595 bytes; SHA-256 `0dac276f391fb4099fe13ac45d67adfade6fe245b644d634a87a6b6af1cbc81a`.
- Exact signed candidate from CI 45768339537 published without rebuild in run 45771248588; Android 15 UI and synthetic encrypted in-place upgrades from public 1.5 and the 1.6 candidate passed. The owner confirmed the fixes on a phone and authorized publication; the phone's installed APK hash was not independently checked. [Receipt](weekly-money-1.7-publication-receipt.json).

## Weekly Money 1.5 — public

- Release: https://github.com/universalrp2003/RP-Android-Apps/releases/tag/weekly-money-v1.5
- Published: 2026-11-17T09:39:55Z. Exact tested run 44053299356 attempt 2 artifact promoted by publisher 44057582802 without rebuilding.
- APK: 7,499,595 bytes, SHA-256 `b2169439987275201c2a1b85d06f57f39e8791d87a0c782bbe5694d4744a56f6`.
- Same package and signer, code 17. Android 15 UI/search and 1.4 synthetic in-place upgrade passed; user reports phone search works but installed APK hash not checked. [Receipt](weekly-money-1.5-publication-receipt.json).

- Oor Arivippu 1.1.22 / code27: `Oor-Arivippu-v1.1.22.apk`, 12941104 bytes, SHA-256 `5d8777f1f9eb6ed8eeb87fbcf89cd1bffc30d5f7f78cca43e8f93ff7e848bd1d`. Exact candidate build 44217614992, Android 15 upgrade/settings/About 44221838446, publisher 44222418667. Owner reports working on phone; installed hash not independently verified. No new permissions.

- Oor Arivippu 1.1.26 / code31: `Oor-Arivippu-v1.1.26.apk`, 12941104 bytes, SHA-256 `96ff45915749f5f1a851ff246ee9ddcd0b83886b3d1017e6ab5f22661d17d22c`.
- Oor Arivippu 1.1.27 / code32: `Oor-Arivippu-v1.1.27.apk`, 1806523 bytes, SHA-256 `24b4baa8084cb617ff921b3842957e29a1c29d2bd64cc135ff62c9b2728578f1`. Exact signed candidate run 52665227445 at source 904c3fd96; published by pinned publisher runs 52666321468 (verify-only) and 52666380115. Exact signed build 44462974759, Android 15 upgrade and About check 44463364271, publisher 44464312883. Owner liked 1.1.25 on phone; final exact APK has not been independently phone-tested. No added permissions.

## Animal Sounds 0.21 — first public release

- Release: https://github.com/universalrp2003/RP-Android-Apps/releases/tag/animal-sounds-v0.21
- Published: 2026-11-23T11:07:59Z. Exact successful run 45159623048 attempt 1 artifact promoted by publisher 45162292864 without rebuilding.
- APK: `Animal-Sounds-v0.21.apk`, 52,813,729 bytes, SHA-256 `24ba91656e44bbf8f140138bf282e8946af34c35e77ac9ca1ec3267366423a26`, signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`, package `com.universalrp.animalvoice.experimental`, code 21.
- 15 Android 15 emulator tests at 1.0x and 2.0x font scale in English and Tamil plus model smoke tests passed; no in-place upgrade was exercised on an emulator and the 0.21 bytes were not phone-tested before publication (owner accepted 0.20 on a phone). [Receipt](animal-sounds-0.21-publication-receipt.json).

## Tamilan Store 0.15 — public

- Release: https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamilan-store-v0.15
- Published: 2026-11-23T11:39:25Z. Exact successful candidate run 45165949849 attempt 1 artifact promoted by publisher 45167094585 without rebuilding; the public 0.14 assets were verified unchanged afterwards.
- APK: `Tamilan-Store-v0.15.apk`, 20,713,379 bytes, SHA-256 `c9284fbf067c664bf496c39bc0dee9230b8e1510a4882757d933013d9bcfb84b`, same package and signer, code 17. Ships 17 catalog entries (adds Animal Sounds 0.21 experimental); catalog-v4.json with the frozen v3/v2/legacy endpoints.
- Android 15 same-key in-place upgrade over public 0.14: same UID, private marker, language and motion preferences preserved, restart and manual catalog refresh passed, debug-over-release rejected, identical permissions. Not installed on a physical phone. [Receipt](tamilan-store-0.15-publication-receipt.json).

## Animal Sounds 0.26 — public

- Release: https://github.com/universalrp2003/RP-Android-Apps/releases/tag/animal-sounds-v0.26
- Published: 2026-12-30T11:02:24Z (release 503800910, asset 971153787). Exact file of candidate run 52731729814 (source `98e8d7f42997ae818707a63878d91db872bd9e94`, artifact 18232913041, archive SHA-256 `20f2d05235079a850b91c52bc1e927708efebca644f63c19cf257436cf33699b`), published without rebuilding by publisher run 52736258299 from main (merge `b623fef74cd03fb80cce9adc821f815abeff47dc`; tag points directly at the pinned source). Never dispatch `animalvoice` for this tag again.
- APK: `Animal-Sounds-v0.26.apk`, 21,887,356 bytes, SHA-256 `9020cc91d663afbf8bdb2e3885927149984aa4cc5c1da2a31067c35566ce84bb`, signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`, package `com.universalrp.animalvoice.experimental`, code 26. Continuous Field Walk with a timestamped timeline, the opt-in on-device Field Journal, and tap-only licence-verified Wikimedia reference calls; 0.25 was never released, so this bumps straight from 0.24. [Receipt](animal-sounds-0.26-publication-receipt.json)
- 46 unit tests, lint, badging/permission/signer checks and 17 Android 15 emulator tests passed in the candidate (emulator opened the published 0.23 and the 0.26 debug build; the ARM-only release bytes were verified by aapt/apksigner). Not tested on a physical phone; the in-place 0.24→0.26 update was not emulator-tested. The "Update available" card announcing 0.26 has not been seen yet. [Approval](animal-sounds-v0.26-publication-authorization.json)

## Animal Sounds 0.24 — public

- Release: https://github.com/universalrp2003/RP-Android-Apps/releases/tag/animal-sounds-v0.24
- Published: 2026-12-30T10:19:23Z (release 503753264, asset 970944907). Exact file of candidate run 52726923185 (source `63a854e7542100ccd4633f6d0bd26957acf40dfa`, artifact 18231022581, archive SHA-256 `c7083b8fa01cf193db2d38b783a1c446e173250fc740846da8697891e8523324`), published without rebuilding by publisher run 52729437292 from main (tag points directly at the pinned source). Never dispatch `animalvoice` for this tag again.
- APK: `Animal-Sounds-v0.24.apk`, 21,660,956 bytes, SHA-256 `baa7d308be10303fda8b15cc53770d1a07ccfd3102e67b8a64441553bf3caf1a`, signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`, package `com.universalrp.animalvoice.experimental`, code 24. Much smaller than 0.23 (52,813,729) because the release build no longer packages x86/x86_64 TFLite libraries (ARM only). Audit fixes (results/downloads survive backgrounding, partial V3 installs removable) plus Phase 1: 208-species Tamil dictionary with region filter, acoustic call-pattern hints, live spectrogram; live catalogs now mark the app not-offline-only. [Receipt](animal-sounds-0.24-publication-receipt.json)
- 38 unit tests, lint, badging/permission/signer checks and 17 Android 15 emulator tests passed in the candidate (emulator opened the published 0.23 and the 0.24 debug build; the ARM-only release bytes were verified by aapt/apksigner). Not tested on a physical phone; the in-place 0.23→0.24 update was not emulator-tested. The "Update available" card announcing 0.24 has not been seen yet. [Approval](animal-sounds-v0.24-publication-authorization.json)

## Animal Sounds 0.23 — public

- Release: https://github.com/universalrp2003/RP-Android-Apps/releases/tag/animal-sounds-v0.23
- Published: 2026-12-15T15:07:42Z (release 483418254, asset 885680872). Exact file of candidate run 49556626299 (source `304ad825442b9f862c57d4282fc81322f2c90213`, artifact 16887223702, archive SHA-256 `69e7d79604bf2442ed4273c3f92e08eaab5693fbc4ae2e013c6b63200b11ec30`), verification-only run 49571316986, published without rebuilding by run 49571581863. Never dispatch `animalvoice` for this tag again.
- APK: `Animal-Sounds-v0.23.apk`, 52,813,729 bytes, SHA-256 `a253d85db35e4844ae1be5725f3c1237f279d372d9619dadfde4c3f3f16c86e6`, signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`, package `com.universalrp.animalvoice.experimental`, code 23. The length equals that of 0.21 and 0.22 to the byte; the hashes differ. The daily update notice now reads `catalog-v9.json`, which names the app; 0.21 and 0.22 read `catalog-v2.json`, which does not, and stay silent. [Receipt](animal-sounds-0.23-publication-receipt.json)
- 26 unit tests, lint, the update from the published 0.22 and 17 Android 15 emulator tests at 2.0x font scale passed, among them the feed read from the official website. The owner installed the candidate on one phone (three pictures; checksum not reported). The "Update available" card has not been seen: no newer version exists. [Approval](animal-sounds-v0.23-publication-authorization.json)

## Animal Sounds 0.22 — public

- Release: https://github.com/universalrp2003/RP-Android-Apps/releases/tag/animal-sounds-v0.22
- Published: 2026-11-23T12:53:46Z. Exact successful candidate run 45177603476 attempt 1 artifact promoted by publisher 45178555446 without rebuilding; the public 0.21 assets were verified unchanged afterwards.
- APK: `Animal-Sounds-v0.22.apk`, 52,813,729 bytes, SHA-256 `dcabd2d99a922b2634b76af5f4fa26db250a0122c527c68bb00716c985cdb708`, signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`, package `com.universalrp.animalvoice.experimental`, code 22. Same package and signer as 0.21, so it installs over 0.21 in place. Tamil text is drawn at the English visual size, Settings shows every detail without collapsibles, About keeps only the website and GitHub links with the app list plain (Store, DailyVault first), reference photos default on (a persisted off is respected), and the Store entry name drops the experimental tag. [Receipt](animal-sounds-0.22-publication-receipt.json)
- Unit tests, lint and 15 Android 15 emulator tests at 2.0x font scale in English and Tamil passed; no in-place upgrade was exercised on an emulator and the 0.22 bytes were not phone-tested before publication (owner reported the 0.21 screens this release fixes). [Approval](approved-animal-sounds-0.22.json)

## Tamilan Store 0.16 — public

- Release: https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamilan-store-v0.16
- Published: 2026-11-23T16:26:43Z by publisher run 45216512529. Exact successful candidate run 45205877709 attempt 2 artifact promoted without rebuilding; the public 0.15 assets were verified unchanged afterwards. Not installed on a phone before publication.
- APK: `Tamilan-Store-v0.16.apk`, 20,713,343 bytes, SHA-256 `7bf87fc4508db6f3e034ddc86fbef2121ce12593259f086efc5e8dadac27c552`, package `com.universalrp.tamilanstore`, code 18. Same signer as 0.15, so it installs over 0.15 in place.

## Verified publications — 24 November 2026

Tamilan Store 0.17 / code 19 (`Tamilan-Store-v0.17.apk`) was published by [run 45346064452](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/45346064452) at `universalrp2003/RP-Android-Apps/releases/tag/tamilan-store-v0.17`. GitHub reports **20,713,347 bytes** and SHA-256 `c38bed526fc53e0276f64c853665b60f29ad9cc687b623b3e1c7bf6013be66c7` — the exact candidate from run 45331600676 (source `97d252e`), promoted without rebuilding; the owner installed these bytes on his phone on 24 November 2026. Receipt: `docs/tamilan-store-0.17-publication-receipt.json`.

Vasanthi AI 1.1.6 / code 9 (`Vasanthi-AI-v1.1.6.apk`) was published by [run 45346272162](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/45346272162) at `universalrp2003/RP-Android-Apps/releases/tag/vasanthi-ai-v1.1.6`. GitHub reports **45,794,346 bytes** and SHA-256 `5b59ba8dbe7cf2624ac3e50000547350dd6b6af846f38a39010e2ba5feadc829`, matching the standalone workflow's APK verification. The publish run rebuilt from the `[publish-vasanthi]` commit `52cc795` (tag target `main` at `3a0254e`; the `vasanthi/` and `shared/` sources are identical); the owner phone-tested the earlier candidate from run 45331600666 (source `97d252e`, same app source), which is a different file.

SMS Guard 1.1.18 / code 24 (`SMS-Guard-v1.1.18.apk`) was published by [run 45380209608](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/45380209608) at `universalrp2003/RP-Android-Apps/releases/tag/sms-guard-v1.1.18`. GitHub reports **12,873,680 bytes** and SHA-256 `22c3f7ed4dee0533679022a9099cfe0a55da2a1bc60099ebd3bd5a28f6997222` (the server-side asset digest is identical). The publish run rebuilt from the `[publish-smsguard]` commit `e63cf69`, whose tree differs from the phone-tested source `0d0f3e3` only in the release note and AGENTS.md; the owner installed the candidate from run 45376638202 (source `0d0f3e3`) on 24 November 2026 and confirmed "Delivered ✓✓" on a Vodafone Idea SIM — a different file from the published one, same source and key. Receipt: `docs/sms-guard-1.1.18-verification.md`.

- Tamilan-Store-v0.18.apk — SHA-256 `e7e84269975c2aa0aa3e5e05d01c424c4dc6d515e40deb910231f7ecf06468b4` (21,304,916 bytes), exact emulator-tested signed artifact.

- Tamilan-Keyboard-v0.6.apk — SHA-256 `d4d74573a1ae661338a231781ed869044a49a0cc4b1d48fa67fa450c9b0941a8` (165,184 bytes), exact Android 15 emulator-tested signed artifact.
- Tamilan-Store-v0.19.apk — SHA-256 `90f6d1a914e5e8180da4f8b4aad93cc65d6db5d0b3ccd35d68cccca046336100` (21,716,972 bytes), exact signed upgrade-tested artifact.

- `Daily-Collection-v1.0.apk` · 7499563 bytes · SHA-256 `a3a8cdf1d8f7a4d3d7e1997198d0a21582813d7f1426de6fcb50db4853564bd3` · [verification](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48953764110)

- `Daily-Collection-v1.1.apk` · 12358510 bytes · SHA-256 `ffd62194fed411bb7c97bab674dcbee68ef28ded4e135c534751038ac88360f8` · [verification](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52718760559)

- `CleanSweep-v3.19.apk` · 14871143 bytes · SHA-256 `8ceeadd1162385d9fbc949711cf2e33208abf039f963975db7639759e849cce9` · [verification](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48953764115)

- `Tamilan-Store-v0.26.apk` · 24151940 bytes · SHA-256 `73c685b22ad05cc8184be458801f064de3da3a7212c58922df31fdfcc2df9d19` · [verification](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48954635072)

## Live Guard 3.21 · 18 December 2026

`CleanSweep-v3.21.apk` · 14,922,211 bytes · SHA-256 `2306e3124927739f53877b5f29d8301285c160acbc3736c61e662f6484fab8cf` · [verified publication](live-guard-3.21-publication-receipt.json)

## Live Guard 3.22 · 29 December 2026

`CleanSweep-v3.22.apk` · 2,892,852 bytes · SHA-256 `a264b39d39f59227a41906fdde692051c97b147bc1f3cda7da335f8bbb96e0d3` · [verified publication](live-guard-3.22-publication-receipt.json)

## SMS Guard 1.1.28 · 29 December 2026

`SMS-Guard-v1.1.28.apk` · 1,901,697 bytes · SHA-256 `5bbbd803ee4bfab7b34e1d7b6ef4689dc558b7ae4618339ee6fe2a6014a997b4` · [verified publication](sms-guard-1.1.28-publication-receipt.json) · published by [run 52430356134](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52430356134) after the owner phone-tested the same-source test build; the published file is a separate build and its installed hash was not independently measured.

## RP Smart Announcer 0.14 · 29 December 2026

`RP-Smart-Announcer-v0.14.apk` · 1,921,868 bytes · SHA-256 `d9baca11f089f535a28534e2f6b97c3bd81e7268dc9a2e8f5af60a4cb184db4f` · [verified publication](rp-smart-announcer-0.14-publication-receipt.json) · exact candidate (run 52434492545, artifact 18109435117) promoted by [run 52435563029](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52435563029); no physical-device test of this build — the owner instructed publication everywhere on 2026-12-29.

## Tamilan Keyboard 1.22 · 29 December 2026

`Tamilan-Keyboard-v1.22.apk` · 927,370 bytes · SHA-256 `596475c3e4cedfe514f24c721601c38cc502904166431880f8a80356bf965917` · [verified publication](tamilan-keyboard-1.22-publication-receipt.json) · exact candidate (run 52445184741, artifact 18112004701) promoted by [run 52450715939](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52450715939); no physical-device test of this build — the owner instructed publication everywhere on 2026-12-29.

## RP Speech Recognition Engine 0.11 · 29 December 2026

`RP-Speech-Recognition-Engine-v0.11.apk` · 265,627,832 bytes · SHA-256 `21445e74613984928c2e12d475cd153112adf3ed72541388e414bbf35d596df2` · [verified publication](rp-speech-recognition-engine-v0.11-publication-receipt.json) · exact candidate (run 52445179078, artifact 18113023212) promoted by [run 52450798727](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52450798727); no physical-device test of this build — the owner instructed publication everywhere on 2026-12-29.

## RP Voice Engine 0.10 · 29 December 2026

`RP-Voice-Engine-v0.10.apk` · 26,910,366 bytes · SHA-256 `db02ea325ae03916bee0a54a81828189107d87b539a9032b44a0f26c9359e8a3` · [verified publication](rp-voice-engine-v0.10-publication-receipt.json) · exact candidate (run 52445181565, artifact 18114387622) promoted by [run 52450962513](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52450962513); no physical-device test of this build — the owner instructed publication everywhere on 2026-12-29.

## Tamilan Keyboard 1.23 · 29 December 2026

`Tamilan-Keyboard-v1.23.apk` · 927,578 bytes · SHA-256 `e0a032b554bca45dfd5a257d37a7b9114bc45012cd0df7dc12e3b9854e263535` · [verified publication](tamilan-keyboard-1.23-publication-receipt.json) · exact candidate (run 52459231078 attempt 2, artifact 18119047858) promoted by [run 52463466712](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52463466712); no physical-device test of this build — the owner instructed verifying and updating every About page on 2026-12-29. This release adds the 8 missing website apps to the About page and removes 2 dead links.

## RP Smart Announcer 0.15 · 29 December 2026

`RP-Smart-Announcer-v0.15.apk` · 1,921,868 bytes · SHA-256 `9fc81bba7f0bae9e7ddaaae8a87592b1d828ea5970fe4d5ece0a7a1c25e2a123` · [verified publication](rp-smart-announcer-0.15-publication-receipt.json) · exact candidate (run 52459237457, artifact 18117894773) promoted by [run 52463473828](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52463473828); no physical-device test of this build — the owner instructed verifying and updating every About page on 2026-12-29. About and home header now show the installed version instead of a hardcoded older number.

## RP Voice Engine 0.11 · 29 December 2026

`RP-Voice-Engine-v0.11.apk` · 26,910,366 bytes · SHA-256 `8967ccc19c483af5ecc05ff07ec68966ef1b5158fb9eee0beb20013f1f4a3259` · [verified publication](rp-voice-engine-v0.11-publication-receipt.json) · exact candidate (run 52459234338, artifact 18118013130) promoted by [run 52463470289](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52463470289); no physical-device test of this build — the owner instructed verifying and updating every About page on 2026-12-29. About title now shows the installed version instead of a hardcoded older number.

SMS Guard 1.1.27 / code 33 was published from the exact candidate artifact without rebuilding ([promotion run 50498284732](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/50498284732)). GitHub reports 12,788,209 bytes and SHA-256 `07b61e346f2cd220c7aec69cf0e9f3fd260d306a0a54e4b9d177e8b937cd36ac`. The owner reports the offered candidate works; the installed APK hash was not independently measured.

### RP Voice Engine 0.9 (20 December 2026)

`RP-Voice-Engine-v0.9.apk` · 34,379,314 bytes · SHA-256 `d43683659c7e7891e36cabacf33586a8827e64c92feab75f8d18f76a8850a14d` · exact candidate promoted without rebuild in run 50593896240. Owner reports the SPICOR-free version works; installed APK digest not independently checked. See `docs/rp-voice-engine-v0.9-publication-receipt.json` and release notes for voice-license caveats.

## Vasanthi AI 1.1.7 · 30 December 2026

`Vasanthi-AI-v1.1.7.apk` · 38,508,151 bytes · SHA-256 `f1a8a6ca4c45a5d13e967ef5970346a92896ee8fc313b0eab84a2678fbbe3606` · [release](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/vasanthi-ai-v1.1.7) · published by [run 52692480766](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52692480766) from the `[publish-vasanthi]` marker commit `95bbcb0614274cce3d01e3d6d0db9ba0eedd36b1` on the `arena` branch (tree identical to the merged PR #568 source `a51fc748b`); pre-merge candidate verified by [run 52691753294](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52691753294). The publish run rebuilt from source rather than promoting the candidate file. **This build has not been installed on a physical phone by anyone**; no device test has been done, so speech recovery, the live main-screen switches and the foreground-service behaviour on a real phone still need one.
