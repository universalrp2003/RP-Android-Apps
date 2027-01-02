# Changelog — RP Ideas Android apps

This file indexes all published **RP Ideas** Android applications at [`universalrp2003.github.io/RP-Android-Apps/`](https://universalrp2003.github.io/RP-Android-Apps/): actively maintained utilities including **SMS Guard / குறுஞ்செய்தி காவலன்**, **Live Guard / CleanSweep**, **Ramesh Radio / தமிழன் வானொலி**, **PulseEQ**, **RP Vocal Remover Studio**, **Oor Arivippu / ஊர் அறிவிப்பு**, plus **Vasanthi AI**, **Elderly Launcher**, **DailyVault**, and the separately published **Secret Message / இரகசிய செய்தி** (not independently security-reviewed) and **Android TV Guard / டிவி காவலன்** for Android TV. App-specific details, installation notes and verified APK digests are linked below. Historical GitHub Releases, tags and assets remain available even when no longer represented in the active source tree.

## Published — Live Guard 3.24 / code 129 (1 January 2027)

- [Live Guard 3.24](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/live-guard-v3.24): [CleanSweep-v3.24.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v3.24/CleanSweep-v3.24.apk), 2,924,168 bytes, SHA-256 `138199c54f80cbcb0aaef0eedb929f02eea9f6609d5c2c18f3856cb6f99fa58f`. Notes: `releases/live-guard-v3.24.md`.
- The Daily Prices repair. `DailyPricesRepo.parse()` no longer rebuilds the parsed `items` array through a second `JSONArray(…)` — on Android's `org.json` that resolved to an empty copy, so the price screen listed nothing and every briefing stayed silent about prices. A published JSON `null` is read as absent now, so an unpublished bullion row shows `Unavailable — —` instead of a date of `null`.
- Display and preview: one rupee sign per row (`₹107.74 /L`, from `DailyPricesPolicy.priceText`), the sheet fetches by itself on first open or when the cache is stale, and *Preview speech* checks every enabled category rather than only the evening gold/silver window.
- Producer: `tools/fetch_daily_prices.py` converts IBJA's per-10 g gold and per-1 kg silver quotes to ₹ per gram before the sanity check (they were being discarded as mis-parses), falls back to BankBazaar's Tamil Nadu pages on market-open days, reads prices written without cents (`₹45`, `₹73,000` — the reason small onion was null every day), and gives small onion four spellings plus a second market page.
- Tamil names corrected in both the app and the producer, both of which speak them: உருளைக்கிழங்கு, சின்ன வெங்காயம்.
- **0 new permissions, 0 new dependencies**, bilingual Tamil/English. Test gate: 107 required suites / 1108 declarations, including a new Robolectric `DailyPricesParseTest` that runs the published `daily-prices.json` payload through Android's own JSON reader.
- The candidate APK for source `6695356` (run 53123777917) **was installed on the owner's phone and the price screen verified against live rates**; the published zip is a rebuild of the same sources, so these exact bytes were CI-built, unit-tested, badging-checked and hash-verified rather than hand-installed.

## Published — Live Guard 3.23 / code 128 (1 January 2027)

- [Live Guard 3.23](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/live-guard-v3.23): [CleanSweep-v3.23.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v3.23/CleanSweep-v3.23.apk), 2,923,652 bytes, SHA-256 `5f9bd6233099c318197743811c5e8d090f264adfa23aed1ba8b0c3e888429714`. Notes: `releases/live-guard-v3.23.md`.
- The bulletin now manages its own sources: five verified feeds replace nine that had stopped answering, and a feed failing with 403/404/5xx rests for six hours instead of spending mobile data on every cycle. All 38 Tamil Nadu districts count as state news, and the saved Home Place gets a news feed of its own, read first.
- New daily price alerts (fuel, gold, silver, groceries) fetched by [`.github/workflows/liveguard-daily-prices.yml`](.github/workflows/liveguard-daily-prices.yml) into `daily-prices.json` on the `daily-prices` branch — an item is spoken only when its number carries today's date.
- Speech and defaults: no section labels between stories, `FlowRow` playback controls with Replay, night headlines on, price alerts on, earphones-only switch off by default, and the morning briefing no longer reads the battery.
- **0 new permissions, 0 new dependencies**, bilingual Tamil/English. The floating magnifier lens that existed mid-branch was removed before release (`b6dfe3ce3`); nothing in this build can see the screen.
- Not installed on a phone before publication — CI built, tested, badging-checked and hash-verified the published bytes.

## Published — RP Astrology 0.8.27 / code 54 (2 January 2027)

- [RP Astrology 0.8.27](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-astrology-v0.8.27): [RP-Astrology-v0.8.27.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-v0.8.27/RP-Astrology-v0.8.27.apk), 12,451,474 bytes, SHA-256 `90e89044aebd35b12c0e8b8c4718224fe6dac7d0517ae2685092a1b88a577cc2`. Notes: `releases/rp-astrology-v0.8.27.md`.
- Full-Screen Dual View: Live Sky opens edge-to-edge with the Sky dome and an interactive 3D heliocentric Solar System — true Kepler orbits, a toggleable KP Zodiac Ring, an Earth→planet sightline to the geocentric rasi, realistic procedural planet zoom in both views, and a Focus/Follow camera (tap a chip twice, double-tap a planet, or use the Focus pill).
- Touch controls rebuilt: 1 finger rotates (yaw + tilt), 2 fingers pan + pinch anchored to the midpoint, with a pointer-transition guard so lifting one finger mid-pinch never jumps the view.
- Continues from 0.8.23: Porutham Overall Verdict card with plain-language explanations in all 5 boxes, stacked 10-Porutham rows and clear Rajju/Vedha gate pills; compact warm Home with collapsible map/coordinates; separate compact Date/Time and Place dialogs with a no-seconds clock chip.
- Zero new permissions, zero new dependencies, still 100% offline, bilingual Tamil/English. Swiss Ephemeris, KP cusp and Porutham math unchanged.

## Published — RP Astrology 0.8.23 / code 50 (1 January 2027)

- [RP Astrology 0.8.23](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-astrology-v0.8.23): [RP-Astrology-v0.8.23.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-v0.8.23/RP-Astrology-v0.8.23.apk), 12,385,938 bytes, SHA-256 `96d09f24ca28b1ae776e898aa93b2d062b8aa1a8bf34cdf751b237868733e6ec`. Notes: `releases/rp-astrology-v0.8.23.md`.
- Bilingual Porutham explanations for all ten poruthams, the Lagna/Star stellar counts, CSL signifyings and Punarpu, gathered into an Overall Verdict card (Strong / Moderate / Caution) with strengths and watch-outs — on screen and in the PDF. Rajju and Vedha gates are labelled unambiguously (ரஜ்ஜு பொருத்தம் உண்டு · வேத தோஷம் இல்லை).
- Compact warm Home: RP Now ruling planets, Today's Forecast, five quick-tool tiles, a streamlined birth form, compact saved-profile cards, and a sandalwood/indigo palette in Light and Dark.
- Live Sky: the combined Date · Time · Place sheet is replaced by two small dialogs (date/time via the clock chip, place via the place chip), each applying on OK.
- Zero new permissions, zero new dependencies, still 100% offline, bilingual Tamil/English. Swiss Ephemeris, KP cusp and Porutham math unchanged.

## Published — RP Astrology 0.8.22 / code 49 (31 December 2026)

- [RP Astrology 0.8.22](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-astrology-v0.8.22): [RP-Astrology-v0.8.22.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-v0.8.22/RP-Astrology-v0.8.22.apk), 12,353,214 bytes, SHA-256 `7e7d537d4fb56f5112930a98f65645442f7d7a8dcf2ee8c08c8b5122e8b2bf88`. Notes: `releases/rp-astrology-v0.8.22.md`.
- Ten read-only Famous Charts with source badges and milestones, Verify Real Milestones (Vimshottari and KP houses), Find Best Wedding Dates on Porutham matches, in-place profile edit, Save Rectified Time, and the Sky View sound removed.
- Device-test fixes: pre-1900 date pickers (1800–2150), read-only Famous Charts that leave the birth form alone, Tamil switch layout, top-bar pill padding, Tamil PDF file names, English-month PDF dates, no doubled takeaway label, short Rahu/Ketu planet names.
- Zero new permissions, zero new dependencies, still 100% offline, bilingual Tamil/English.

## Published — RP Astrology 0.8.20 / code 47 (31 December 2026)

- [RP Astrology 0.8.20](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-astrology-v0.8.20): [RP-Astrology-v0.8.20.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-v0.8.20/RP-Astrology-v0.8.20.apk): 12,304,062 bytes; SHA-256 `9b9377746c532286c62504de06263c122cd695aee11ef8e13418981e3de57097`; code 47. Notes: `releases/rp-astrology-v0.8.20.md`.
- Moon readout polish (Tamil short prefix, 10.5sp line, ஒளி label); an offline procedural Sky Soundscape, off by default; gold conjunction arcs and eclipse-node proximity; a Panchangam Pulse with sunrise, sunset, hora lord and Rahu Kalam or Yamagandam warnings.
- Zero new permissions, zero audio assets, still 100% offline. Tests added: `SkySoundAndConjunctionTest`.
- Installed and verified by the owner on at least three physical devices.

## Published — RP Astrology 0.8.19 / code 46 (31 December 2026)

- [RP Astrology 0.8.19](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-astrology-v0.8.19): [RP-Astrology-v0.8.19.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-v0.8.19/RP-Astrology-v0.8.19.apk): 12,287,674 bytes; SHA-256 `4b5dd11257694f716867be034485e9a6f449e7d72a0862a06195bb512f3bf788`; code 46. Notes: `releases/rp-astrology-v0.8.19.md`.
- Sky View, BTR and KP Brain state survive tab switches (Sky View resets only on Now / இப்போது); BTR events are saved per profile; the cloud layer is removed; the Moon disc shows its real lit limb with Paksha, Tithi and Illumination; a floating readout, a 10-body quick-jump strip and Open Chart for This Time were added.
- KP Brain: 57 questions in 10 bilingual categories with a search bar; Palan adds a practical takeaway and active-dasha lords. Tests added for the catalogue, BTR round-trip and Moon/focus geometry. Still 100% offline.

## Published — RP Astrology 0.8.18 / code 45 (31 December 2026)

- [RP Astrology 0.8.18](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-astrology-v0.8.18): [RP-Astrology-v0.8.18.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-v0.8.18/RP-Astrology-v0.8.18.apk), 12,271,290 bytes; SHA-256 `5a1d736796499e058fe57d96e7214157b1454d1bb7600e92762ecc3b2747b842`. Published 2026-12-31T05:34:48Z (release 504956257, asset 976182574) by [run 52908601629](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52908601629) from source `6c1817f` on `main`.
- Every foreground colour on a permanently dark surface is now explicit instead of inherited: the Date · Time · Place sheet's search, latitude and longitude fields, its shared `dd/MM/yyyy` and `hh:mm:ss` fields, its place rows and its buttons carry their own palette, so light mode no longer draws the theme's navy `onSurface` `#1B2A4A` (1.25:1) on `#0B1633`. Warning and error copy on dark cards — the 5-Gate badge and clear-answer hero, failed BTR `✗` rows, negative constraints, the running-dasha highlight and the sky's Retrograde/Combust/Direct words — uses light coral `#FFB4A9`, warm amber `#FFD580` and mint, all ≥ 4.5:1, and the verdict pills switch to navy ink on amber (white was 3.1:1). The place picker lists one row per place (normalised name + coordinates rounded to three decimals, with identical points folded across current, profile and frequent sources), search results sit directly under the search box, the frequent-only header hides while typing, and the GeoNames asset loads on open so a first keystroke searches all 18,227 rows in English and Tamil. The BTR tab header is the short `பிறந்த நேர திருத்தம் (BTR)` and `கேதுமற்றும்` is fixed to `கேது மற்றும்`.
- Tested in the publish workflow: unit suite (264 tests, including the new `SkySheetContrastTest` and the extended `PlaceAtlasTest`), release lint, signed release build, package/version/signer verification and the Android 15 emulator Swiss Ephemeris test; the new `tools/tests/test_rp_astrology_0818_readability.py` pins the structure, the exact colours and the Tamil strings. **The exact APK was not installed on a phone**, and none of the new colours was looked at on a real screen. See [release notes](releases/rp-astrology-v0.8.18.md) and [digests](docs/published-release-digests.md).

## Published — RP Astrology 0.8.17 / code 44 (31 December 2026)

- [RP Astrology 0.8.17](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-astrology-v0.8.17): [RP-Astrology-v0.8.17.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-v0.8.17/RP-Astrology-v0.8.17.apk), 12,271,362 bytes; SHA-256 `c663411541a80ea979f5c62ec39e31f17fa864b3e01ed695b2002f28f6933116`. Published 2026-12-31T03:46:19Z (release 504873713, asset 975760414) by [run 52895512253](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52895512253) from source `94b5384` on `main`.
- The Live 3D Sky no longer builds `android.app.DatePickerDialog`/`TimePickerDialog`, which threw `WindowManager$BadTokenException` when the Compose context had no Activity window token: date, time and place are edited in one Compose `ModalBottomSheet` with validated `dd/MM/yyyy` and `hh:mm:ss` fields, an AM/PM toggle, Now / Birth Chart / ±1h ±1d / speed chips and the place search. The home screen is rebuilt around the sky — a two-line glass header with one date-time-place pill, one floating Lagna line, one three-pill mini-bar (camera cycle, Play/Pause, Now) and the unchanged dock — and the dome is centred in the band the measured header and dock leave free instead of at 48 % of the screen height.
- Tested in the publish workflow: unit suite (255 tests, including the new `SlashClockTest`, `SkyViewportTest` and the sky-UI contract test), release lint, signed release build, package/version/signer verification and the Android 15 emulator Swiss Ephemeris test. **The exact APK was not installed on a phone**, and neither the new sheet nor the rebuilt home screen was opened on a device. See [release notes](releases/rp-astrology-v0.8.17.md) and [digests](docs/published-release-digests.md).

## Published — RP Astrology 0.8.16 / code 43 (31 December 2026)

- [RP Astrology 0.8.16](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-astrology-v0.8.16): [RP-Astrology-v0.8.16.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-v0.8.16/RP-Astrology-v0.8.16.apk), 12,254,982 bytes; SHA-256 `daa5f1edf42fa5baa1af751b705192917321188e4e37b8b97a23cf28071f13c0`. Published 2026-12-31T00:52:36Z (release 504726804, asset 975066258) by [run 52873188337](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52873188337) from source `dee9e4a` on `main`.
- The Live 3D Sky is no longer driven by filtered Euler yaw and pitch: each sensor sample becomes a world basis that is smoothed as vectors and re-orthonormalised, so the view stays steady through the zenith, straight down, a full turn and any roll, a five-stop atmosphere keyed on the Sun's altitude runs from day to night with a warm horizon band, and 18 to 24 procedural cloud clusters drift with the displayed time. Birth-time rectification ranks candidates by events passed, then score, then closeness, and every KP Brain answer caps its percentage to the 5-Gate count (95/86/70/52/40) minus up to 8 boundary points, never raises a figure, and prints the reason in Tamil and English under the percentage and in the share text.
- Tested in the publish workflow: unit suite (240 tests, including the new `BtrRankingTest` and `SkyCameraBasisTest`), release lint, signed release build, package/version/signer verification and the Android 15 emulator Swiss Ephemeris test. **The exact APK was not installed on a phone**, and neither the rebuilt sky nor the new confidence line was looked at on a device. See [release notes](releases/rp-astrology-v0.8.16.md) and [digests](docs/published-release-digests.md).

## Published — RP Astrology 0.8.15 / code 42 (30 December 2026)

- [RP Astrology 0.8.15](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-astrology-v0.8.15): [RP-Astrology-v0.8.15.apk](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-v0.8.15/RP-Astrology-v0.8.15.apk), 12,238,598 bytes; SHA-256 `1080307dc094a8311980bddd2c9c330ffc3abd3b26780bf1e766b2fe1c2e8a43`. Published 2026-12-30T23:49:10Z (release 504668450, asset 974782541) by [run 52864314888](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/52864314888) from source `c07bfd4` on `main`.
- Every KP Brain answer now carries a 5-Gate convergence badge: the KP 4-step sub-lord chain, the running Moon Vimshottari dasha/bhukti/antara, the transit Kakshya filter with Sarvashtakavarga strength, a cross-check vote of the Tajaka annual chart, Bhrigu Nandi Nadi rasi trines and Western annual profection with 90° midpoints, and a birth-time boundary check are scored as "N/5 Systems Agree". Boundary warnings name a cusp sub-lord that sits within minutes of its edge, the same scoring appears in the Share-to-AI dossier and the PDF Prediction page, and no wording claims certainty. Moon Vimshottari stays the primary dasha engine; every screen stays Tamil and English; the app still has no internet permission.
- Tested in the publish workflow: unit suite (including the new `FourStepEngineTest`, `AshtakavargaKakshyaTest` and `MultiSystemConvergenceTest`), release lint, signed release build, package/version/signer verification and the Android 15 emulator Swiss Ephemeris test. **The exact APK was not installed on a phone**, and no phone run of the badge screen is claimed. See [release notes](releases/rp-astrology-v0.8.15.md).

## Published — Voice Notes 1.3.5 / code 9 (30 December 2026)

- [Voice Notes 1.3.5](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/voice-notes-v1.3.5): [`Voice-Notes-v1.3.5.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/voice-notes-v1.3.5/Voice-Notes-v1.3.5.apk), 1,952,870 bytes; SHA-256 `913c2f27977a5024377a17ae6160bb9730d292f73b375fbb061139b45102b1fe`. Published 2026-12-30T12:45:20Z (release 503917791, asset 971647975) by run 52751747965.
- Three swapped Tamil/English labels fixed; the recogniser reads the language live, caps dictated text at the note limit and no longer hides save failures; leaving the app cancels dictation at once; deletion now asks for confirmation and Edit/Delete are 48 dp targets; cleartext traffic is disabled and the release APK covers arm64-v8a/armeabi-v7a only. Same package and signer; update in place. HD neural playback still needs the internet. Deterministic tests passed in the publish workflow; no physical-phone test is claimed. See [release notes](releases/voice-notes-v1.3.5.md).

## Published — DailyVault 0.6 / code 6 (30 December 2026)

- [DailyVault 0.6](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/daily-vault-v0.6): [`DailyVault-v0.6.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/daily-vault-v0.6/DailyVault-v0.6.apk), 1,313,236 bytes; SHA-256 `544750a851eb7c15ec539fdc756f86947971366398cd9614cf334e5a8f2b8936`. Published 2026-12-30T12:20:39Z (release 503888776, asset 971523973) by run 52746514229.
- Stale dialog error text is cleared when entry/password dialogs open and dismiss, the interface language now follows the shared Tamil/English choice (migrating the old per-app setting once), entry times follow the phone's 12/24-hour setting, and Help / About now carries the unified RP Ideas links and numbered app list. Same package and signer; update in place. Automated tests, lint and the Android 15 emulator exercised the exact APK in the publish workflow; no physical-phone test is claimed. See [release notes](releases/daily-vault-v0.6.md) and [digests](docs/published-release-digests.md).

## Published — Live Guard 3.21 / code 126 (18 December 2026)

- [Release notes](releases/live-guard-v3.21.md) · [APK](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v3.21/CleanSweep-v3.21.apk) · [Verification](docs/live-guard-3.21-publication-receipt.json). 14,922,211 bytes, SHA-256 `2306e3124927739f53877b5f29d8301285c160acbc3736c61e662f6484fab8cf`. These bytes were not installed on a phone.
- Sunrise news, optional daily summaries with separate mobile and Wi-Fi totals, tomorrow preview and 1/3/7-day speech review.

## Published — Smart File Manager 0.9 / code 9 (16 December 2026)

- [Smart File Manager 0.9](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/smart-file-manager-v0.9): [`Smart-File-Manager-v0.9.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/smart-file-manager-v0.9/Smart-File-Manager-v0.9.apk), 18,415,119 bytes; SHA-256 `88325122011d26458163838d2a6f0ef9715c07f1e9fdcd0992dd997f75adf5bc`. Published 2026-12-16T02:47:59Z (release 484187194, asset 888317391, publication run 49704549285). Exact candidate from run 49702555583, source `e4b6e1cea52a9389cc205349c52cabc8940f4c32`.
- Private vault on Home, configurable built-in document and media viewers, Android Usage Access settings, shortcuts, storage tools, biometric app lock and AES ZIP. See [release notes](releases/smart-file-manager-v0.9.md).
- 112 unit tests, lint, 26 Android 15 emulator tests and upgrade from 0.8. No physical-device test of this exact build.

## Published — Animal Sounds 0.23 / code 23 (15 December 2026)

- **[Animal Sounds 0.23](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/animal-sounds-v0.23)**: [`Animal-Sounds-v0.23.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/animal-sounds-v0.23/Animal-Sounds-v0.23.apk), 52,813,729 bytes, SHA-256 `a253d85db35e4844ae1be5725f3c1237f279d372d9619dadfde4c3f3f16c86e6`. The owner reported that the update notice stays silent. 0.21 and 0.22 asked `catalog-v2.json`, which has no entry for Animal Sounds, so the check failed and showed nothing; 0.23 asks `catalog-v9.json`. **An installed 0.21 or 0.22 cannot announce 0.23:** it is installed once by hand. The shared "Our apps" list in About gained Daily Collection and Smart File Manager and lost Expense Tracker and Tamil Podcast Player. The website card, the latest-releases table, the guide page, the Pages mirror and the lists `catalog-v4.json` to `catalog-v9.json` name 0.23.
- **Tested:** 26 unit tests, lint, the update from the published 0.22 and 17 tests on an Android 15 emulator, among them the feed read from the official website. **The owner's phone (15 December 2026):** three pictures (About with "Version 0.23", an identification in progress, the app list); he wrote "All perfect you can publish both everywhere". **Not seen anywhere:** the "Update available" card, because no newer version exists.

## Published — Smart File Manager 0.8 / code 8 (15 December 2026)

- **[Smart File Manager 0.8](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/smart-file-manager-v0.8)**: [`Smart-File-Manager-v0.8.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/smart-file-manager-v0.8/Smart-File-Manager-v0.8.apk), 8,878,538 bytes, SHA-256 `abe42851a2eea3787edaf6814015d5127413ff5db5044077c10c5e992e812f79`. New, each asked for by the owner after he used 0.7: a ticked file stays in view above the actions and its name is written over them; every action ends with a green "Done" line that says what was done; the Wi-Fi page explains the transfer over the phone's own hotspot and has a button to the hotspot settings; a video player (MP4, M4V, 3GP, WebM, MKV, MOV with Android's own decoder, no new permission). An FTP server and a transfer over the internet were asked about and not built (reasons in `docs/smart-file-manager.md`). The website card, the latest-releases table, the Pages mirror and `catalog-v9.json` (the list Tamilan Store 0.27 reads) name 0.8; no new Store version was needed.
- **Tested:** 111 unit tests, 25 tests on an Android 15 emulator, the update from the published 0.7 on that emulator. **The owner's phone (15 December 2026):** four pictures (two ticked folders above the actions, "Done · Moved to the recycle bin: 1 item", "Done · Restored: 1 item", the Wi-Fi page with "No Wi-Fi router? Other ways"); he wrote "All perfect you can publish both everywhere". **Not reported from a physical device:** the video player, a transfer over a hotspot, a television, the update notice (no newer version exists), what Play Protect says about this file.

## Published — Smart File Manager 0.7 / code 7 (15 December 2026)

- **[Smart File Manager 0.7](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/smart-file-manager-v0.7)**: [`Smart-File-Manager-v0.7.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/smart-file-manager-v0.7/Smart-File-Manager-v0.7.apk), 8,845,770 bytes, SHA-256 `c0f7e652c45ae14f95117ea03713b48a824260ac02d358d9ddeafca93f310650`. New: "Share the address" and "Address and code" on the Wi-Fi transfer page send a message whose first line is a link of the official website (`wifi.html#…`) that takes the browser on to the phone; the dialog of an app file no longer promises an installation by the other app; the daily update notice reads a list that names this app. 0.6 was a test build and was not published. The website card, the latest-releases table, the Pages mirror and `catalog-v9.json` (the list Tamilan Store 0.27 reads) name 0.7; no new Store version was needed.
- **Tested:** 111 unit tests, 22 tests on an Android 15 emulator, the update from the published 0.5 on that emulator, six browser tests of `wifi.html`. **The owner's phone (15 December 2026):** the message in WhatsApp showed the whole link, and the phone's page opened in Brave on that phone; he wrote "Its works now you can publish it everywhere". **Not tested:** the link on a second device, an SMS app, a television, the update notice (no newer version exists), what Play Protect says about this file.

## Published — Tamilan Store 0.27 / code 29, and Smart File Manager 0.5 on the website (15 December 2026)

- **Smart File Manager 0.5** (published earlier the same day as [`smart-file-manager-v0.5`](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/smart-file-manager-v0.5), 8,845,770 bytes, SHA-256 `c3039848194d6c4358db01245f5b19abc931d1bf649cf9d6dd5b1c4d0c424aa6`) now has its card on the website, with six screenshots from the owner's phone, and a place in the Tamilan Store. It is a file manager for phones and Android TV with Wi-Fi transfer through a browser. It does not install apps.
- **[Tamilan Store 0.27](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tamilan-store-v0.27)**: [`Tamilan-Store-v0.27.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/tamilan-store-v0.27/Tamilan-Store-v0.27.apk), 24,863,214 bytes, SHA-256 `086e51536aa060106c641c04c120338c5d0a55a1b6ace050121b2f9e27075b2a`, published by run 49513230357. The only change is the twentieth app in the list. Store 0.26 and older do not show Smart File Manager: they refuse a list with an app they do not know, so they keep their own list of 19 (`catalog-v8.json`), and the new list is `catalog-v9.json`.
- **Tested:** the update from the published 0.26 on an Android 15 emulator (data kept, new app in the list). **Not tested:** Store 0.27 on a phone. The owner asked for build and publication in one message.
- **Owner's test after publication, 15 December 2026 (four screenshots):** he downloaded Store 0.27 from the website in Brave (the page showed "File verified" for `APK · v0.27`, 24.9 MB) and installed it; Google Play Protect showed "This app looks safe" for தமிழன். In the Store, Smart File Manager is listed as "0.5 · 8.8 MB", and after the download the Store showed "File verified. Tap Install to open Android's confirmation." The website shows the Smart File Manager card with the six screenshots. He wrote "everything fine". Not shown: the installation of Smart File Manager from the Store to its end; the Store showed "Not installed" for it at that moment.

## Published — Android TV Guard 1.5.11 / code 18 (15 December 2026)

- **The hub page fits the phone.** On the owner's phone it showed three columns in tiny print and had to be dragged sideways after zooming in. Measured cause: the browser laid the page out 980 px wide, which is what a phone browser does in "Desktop site" mode. The page now enlarges itself to phone size in that case, its columns follow the room there is, and a long file name can no longer widen it (that made the page 1026 px wide on a 393 px phone even in normal mode).
- **Sleep / Wake and Power off draw their own icon.** The Sleep / Wake sign was an empty box on the owner's phone.
- **The Shizuku texts in the app say that the browser remote uses Shizuku too** (English and Tamil). No behaviour changed.
- **Owner's test, 15 December 2026:** installed on one TV box (RockChip, Android 14) and opened in Brave on the phone. The screenshots show version 1.5.11, the page in one column with readable print, the drawn icons, the file list as blocks and the new Shizuku texts; the owner wrote "I two times switched desktop and mobile mode on brave everything is fine you can publish now". Seen and left: "Sleep / Wake" breaks onto two lines in its button. Not reported either way: the touch pad with the enlarged page, Restart and Power off in this version, another phone or browser. Measurements and the full account: [`docs/tvguard-1.5.11-candidate.md`](docs/tvguard-1.5.11-candidate.md). **Published on 15 December 2026** as [`tvguard-v1.5.11`](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tvguard-v1.5.11): `Android-TV-Guard-v1.5.11.apk`, 11,950,971 bytes, SHA-256 `b4eae3764081c892c3b57c87a84f4a7fb46a81ccc006c5846a140cb126b72672`. It is the tested candidate itself; nothing was rebuilt.

## Published — PulseEQ 1.14 / code 15 (14 December 2026)

Published by [Build APK run 49276195880](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49276195880) from marker commit `dc9f963c`: [`PulseEQ-v1.14.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/pulseeq-v1.14/PulseEQ-v1.14.apk), **12,231,329 bytes**, SHA-256 `720ccf9254b704b7f92054d8b2160ef645d1aef0d405501aae9e7838211b808b`, versionCode 15, package `com.universalrp.pulseeq`. Full bilingual notes: [`releases/pulseeq-v1.14.md`](releases/pulseeq-v1.14.md).

The moving LED spectrum is removed together with its switch and brightness sliders; its analysis ran on every sample of sound and its redrawing never stopped. You can save your own 20-band curve under a name (up to 30, on the Bands and Presets pages), and the Player page has a small "This song's sound" section that names the strongest and weakest of six sound ranges of the song. A failed sound output no longer leaves the player decoding the rest of the song without sound. No new permission. The owner installed the candidate of the same source ([run 49263407872](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49263407872), SHA-256 `74847e9329e73ccc99080d26e834ee25c8686a82833eb05fe5bae02c22bf698b`) on a phone and on a TV and read 6% processor use on the TV with the player stopped and at most 27% while a song played, after reporting 100% with 1.13. That is the owner's reading on one TV, not a controlled measurement. The published APK is a fresh build of that source, so its bytes differ from the installed file and were not themselves installed on a device.

## Published — Android TV Guard 1.5.10 / code 17 (14 December 2026)

- Published as [`tvguard-v1.5.10`](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/tvguard-v1.5.10) on 14 December 2026 at 08:14 UTC: `Android-TV-Guard-v1.5.10.apk`, 11,932,404 bytes, SHA-256 `86abb798d7170e6e4c94fb4a314f0e3d0fa8111db696b91c6543e165d64d3e74`. It is the tested candidate file itself (run 49225817824, source `59c3b81`), not a rebuild; publication run 49242125292. It also contains the data-use work listed under 1.5.9 below, which was never published on its own.
- The owner installed the candidate on one TV box (RockChip, Android 14) and wrote "Its working": the data figures on the strip and the Data usage screen, the remote listing that TV's own apps, and Restart. Not reported either way: Power off, a second TV, Shizuku on a real TV.
- Known and not changed in this file: the text inside the app still calls Shizuku read-only diagnostics, although the remote now uses it when its switch is on. The website, the store text and the release notes say so; the in-app text follows in the next version.

- **The browser remote lists the apps of the TV it is opened from.** It showed four fixed buttons (SmartTube, YouTube, DuckDuckGo, TV Settings) on every TV. It now reads that TV's own apps on each page load, with icons and a search box, and names the TV in its heading.
- **Touch pad** (swipe for arrows, or a mouse pointer drawn on the TV), **Restart** and **Power off** (both ask first), media keys, hold-to-repeat, laptop keyboard.
- Android does not let an ordinary app press keys in other apps or switch a TV off. Outside TV Guard's own screen, keys, pointer clicks, restart and power off need a rooted TV or Shizuku running with TV Guard allowed in it; **using Shizuku for the remote is new** (it was diagnostics-only), and the store and website text must say so before publication.
- Faults fixed: controls and file deletion could be triggered by a plain link (now POST only) or by another website open on a phone in the same Wi-Fi (now refused); "Launched" was shown when Android had silently blocked the launch; Delete did not ask; a fast swipe could queue keys; non-English text was half typed.
- Before the owner's test, Restart, Power off, the pointer and the Shizuku path had not been tried on a real TV. Notes, the table of what each kind of TV can do, and test steps: [`docs/tvguard-1.5.10-candidate.md`](docs/tvguard-1.5.10-candidate.md).

## Candidate, never published on its own — Android TV Guard 1.5.9 / code 16 (14 December 2026; included in 1.5.10)

- **Data use on the status pill.** Directly right of the internet-quality word the pill now shows today's download and upload, for example `500 MB ↓ 345 MB ↑`. While the pill is on, Tools & Settings has a **Data usage** card showing today's figure; it opens a screen with download, upload and total for today and for this month. Today starts again at midnight and the month on the 1st, in the TV's time zone; both survive standby and a restart.
- The figures are Android's whole-TV byte counters: every app, local-network traffic included, so a provider's bill can differ. No new permission; nothing leaves the TV. Counting needs the pill switched on. Amounts that cannot be placed in a day or month are left out, not estimated.
- The published version is still **1.5.7**. The owner tried the first test build (1.5.8 / code 15) on the TV on 14 December: the pill reading worked, but the totals, then one small line in Tools, could not be found. 1.5.9 gives them the card and screen; that part has passed unit tests and emulator checks only. Notes and test steps: [`docs/tvguard-1.5.10-candidate.md`](docs/tvguard-1.5.10-candidate.md#data-use-from-158-and-159-unchanged).
- CI: the signed-candidate job no longer depends on artifacts of earlier runs, which GitHub deletes; it updates from the public 1.5.3 and 1.5.7 release assets instead.

## Published — SMS Guard 1.1.26 / code 32 (13 December 2026)

Published by [SMS Guard release run 49125460097](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49125460097) from marker commit `319ab4bf`: [`SMS-Guard-v1.1.26.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/sms-guard-v1.1.26/SMS-Guard-v1.1.26.apk), **56,731,287 bytes**, SHA-256 `e5fc5b8ffe8d088d22fab5da0e99735abe4485f938fa7bfc3541899a42c98708`, versionCode 32, package `com.universalrp.smsguard`. Full bilingual notes: [`releases/sms-guard-v1.1.26.md`](releases/sms-guard-v1.1.26.md).

A received message is now read aloud, and on time. The owner reported a bank SMS that sat on the lock screen and was never read aloud, and other messages read aloud long after they arrived. The app now keeps the phone awake for the length of an announcement and shows a silent "Reading message aloud" notice with Stop; the lock screen lighting up for the notification no longer cancels the voice; and the Controls screen lists what happened to the last five announcements. Two no-prompt permissions were added: `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK`. The owner installed the test build of the same app source ([run 49120313755](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49120313755), SHA-256 `b0ba853f87d564e34f65a13edcce68a92c5e4b089e1e070c0edf7d732547b788`) on their phone and reported "Yes its working now". The published APK is a new build of that source, so its bytes differ from the installed file and were not themselves installed on a phone before publication.

**The tag `sms-guard-v1.1.26` names the wrong commit.** The release workflow created the release without a target, so GitHub tagged the tip of `main` at that moment, `3ae6391`, which still holds the 1.1.25 source. The APK was built from `319ab4bf65904c5c1514235d60e01fada4bc3912`. The tag has not been moved, because published tags are never moved; the "Source code" archives GitHub attaches to that release are therefore the 1.1.25 source. The workflow now passes `--target`.

## Published — PulseEQ 1.13 / code 14 (13 December 2026)

Published by [Build APK run 49099036106](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49099036106) from marker commit `9c27ca05`: [`PulseEQ-v1.13.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/pulseeq-v1.13/PulseEQ-v1.13.apk), **12,214,945 bytes**, SHA-256 `160d26996421e9a73c9f8e2a5062de19745504755b5bb17bd103707059986a9b`, versionCode 14, package `com.universalrp.pulseeq`. Full bilingual notes: [`releases/pulseeq-v1.13.md`](releases/pulseeq-v1.13.md).

The Player tab can open a whole song folder instead of making you tick songs one by one, has a time slider you can drag to move inside a song, shows the full song list (tap a song to play it), and uses symbol buttons. The long help text and the "What this player does not do" card are gone. No new permission. The owner installed the candidate of the same source ([run 49096550641](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49096550641), SHA-256 `6834f1df5a21e2d0eb09c70c0bc7baf802131a507eb078573a1dc0b1f3ade2b4`) on a phone and reported that it looks good. The published APK is a fresh build of that source, so its bytes differ from the installed file and were not themselves installed on a phone; dragging the slider to seek was not separately reported.

## 12 December 2026 — Daily Collection, Live Guard and Tamilan Store

- [தின வசூல் · Daily Collection 1.0 / code 1](releases/daily-collection-v1.0.md) · [APK](https://github.com/universalrp2003/RP-Android-Apps/releases/download/daily-collection-v1.0/Daily-Collection-v1.0.apk) · [SHA-256 and build evidence](docs/daily-collection-1.0-publication-receipt.json)
- [Live Guard 3.19 / code 124](releases/live-guard-v3.19.md) · [APK](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v3.19/CleanSweep-v3.19.apk) · [SHA-256 and build evidence](docs/live-guard-3.19-publication-receipt.json)
- [Tamilan Store 0.26 / code 28](releases/tamilan-store-v0.26.md) · [APK](https://github.com/universalrp2003/RP-Android-Apps/releases/download/tamilan-store-v0.26/Tamilan-Store-v0.26.apk) · [SHA-256 and build evidence](docs/tamilan-store-0.26-publication-receipt.json)

## Published — Live Guard 3.18 / code 123 (11 December 2026)

Published by [Build APK run 48742393621](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48742393621) from commit `92c770e4`: [`CleanSweep-v3.18.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v3.18/CleanSweep-v3.18.apk), **14,870,715 bytes**, SHA-256 `ed59fdcb3f832b33104bd62b7dece2d7c765a9aa972df3f2082d3ff4e36a719e`, versionCode 123, package `com.universalrp.cleansweep`. Full bilingual notes: [`releases/live-guard-v3.18.md`](releases/live-guard-v3.18.md).

## Published — PulseEQ 1.12 / code 13 (11 December 2026)

Published by [Build APK run 48686750975](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48686750975) from marker commit `242a9b9d`: [`PulseEQ-v1.12.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/pulseeq-v1.12/PulseEQ-v1.12.apk), **12,198,561 bytes**, SHA-256 `9e95d7660b07b9a12caf326dc3aed06b9b665ec45480ec224c9cb6c31237d715`, versionCode 13, package `com.universalrp.pulseeq`. Full bilingual notes: [`releases/pulseeq-v1.12.md`](releases/pulseeq-v1.12.md).

Tamil UI text fixes from the owner's screenshots: the two whole-curve chips in the LED spectrum card keep their Tamil labels on a single line (the `Quieter −2 dB` label was shortened to `குறை −2 dB` and the chip already renders with a single-line no-wrap contract), and the Menu status card is fully translated — `System effect` state, the not-started-yet line and the unknown band-information line now appear in Tamil instead of raw English, because the status default was missing the trailing period its catalog key expects. Candidate [run 48683523007](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48683523007) passed unit, lint, browser-update policy, APK identity and digest recording on this source. Not installed on a phone; no physical-device hash matched.

## Published — Tamilan Store 0.25 / code 27 (10 December 2026)

Published by [new-apps-public-release run 48601621713](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48601621713) from marker commit `341fc6bd`: [`Tamilan-Store-v0.25.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/tamilan-store-v0.25/Tamilan-Store-v0.25.apk), **24,168,200 bytes**, SHA-256 `79f5536f2404b11f8a6fe2a52234d0303a262d36dad7f4028a8adac8fa278e10`, signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`, versionCode 27, package `com.universalrp.tamilanstore`. Full bilingual notes: [`releases/tamilan-store-v0.25.md`](releases/tamilan-store-v0.25.md).

This is the release that fixes the store: its bundled catalog carries the published SMS Guard 1.1.20 digest, so `LiveCatalog.validate` accepts the live website feed again (the "Online catalog rejected by validation" banner clears) and SMS Guard downloads from the store pass their hash check. Candidate [run 48599892952](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48599892952) and the publish run both passed build, badging, galleries, the catalog contract checks and the signed 0.22-to-0.25 same-key Android 15 emulator upgrade (same UID, private file, language and motion preferences preserved). Not installed on a phone; no physical-device hash matched. See [publication receipt](docs/tamilan-store-0.25-publication-receipt.json).

## Published — SMS Guard 1.1.20 / code 26 (10 December 2026)

Published by [smsguard-release run 48578667378](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48578667378) from marker commit `b7e6b327`: [`SMS-Guard-v1.1.20.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/sms-guard-v1.1.20/SMS-Guard-v1.1.20.apk), **12,791,772 bytes**, SHA-256 `79d81de9b988a01dab93e00382fdbfd7c91c647d810ed228d4fa63f7f500e755`, signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`, versionCode 26, package `com.universalrp.smsguard`. Full bilingual notes: [`releases/sms-guard-v1.1.20.md`](releases/sms-guard-v1.1.20.md).

A copy-only correction over 1.1.19: the About description no longer claims heuristic finance tracking (the finance engine was deleted in 1.1.19) and the SMS-only privacy card now states that voice announcements use the phone's built-in speech engine instead of claiming cloud voice needs separate consent — fixed in both English and Tamil. Everything else is the 1.1.19 behaviour: finance features removed, cloud HD voice removed, unsafe links open behind a warning with **Open Anyway (Risky)**, white/light default theme with the dark theme optional. Verify-only run [48574172100](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48574172100) was green on this source. Not installed on a phone. See [publication receipt](docs/sms-guard-1.1.20-publication-receipt.json).

## Published — Tamilan Store 0.24 / code 26 (10 December 2026)

Published by [new-apps-public-release run 48583475449](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48583475449) from marker commit `73b13c0c`: [`Tamilan-Store-v0.24.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/tamilan-store-v0.24/Tamilan-Store-v0.24.apk), **24,168,168 bytes**, SHA-256 `f392f287d3ae1b2638aefd94384f9d57db5e304549c42f72c68978625d9339f7`, signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`, versionCode 26, package `com.universalrp.tamilanstore`. Full bilingual notes: [`releases/tamilan-store-v0.24.md`](releases/tamilan-store-v0.24.md).

0.24 was built from source whose bundled catalog still carried a **pre-publication placeholder** for SMS Guard 1.1.20 (the digest integrate had not run yet), so 0.24 itself does not clear the live-catalog validation banner — **superseded by Store 0.25, which bakes in the published 1.1.20 digest.** Candidate [run 48578383861](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48578383861) passed build, badging, galleries and the signed 0.22-to-0.24 same-key Android 15 emulator upgrade (same UID, private file, language and motion preferences preserved, Phone to Phone listed). Not installed on a phone; no physical-device hash matched. See [publication receipt](docs/tamilan-store-0.24-publication-receipt.json).

## Published — Tamilan Store 0.23 / code 25 (10 December 2026)

Published by [new-apps-public-release run 48536428306](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48536428306) from marker commit `59897ee`: [`Tamilan-Store-v0.23.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/tamilan-store-v0.23/Tamilan-Store-v0.23.apk), **24,168,204 bytes**, SHA-256 `3b0a67daa280b194af371f9bde20edfd2504b454fdeb3c2a17dc64880a8d7362`, signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`, versionCode 25, package `com.universalrp.tamilanstore`. Full bilingual notes: [`releases/tamilan-store-v0.23.md`](releases/tamilan-store-v0.23.md).

Save-to-Downloads for every verified APK (public Download folder via MediaStore; Android 10+ needs no prompt, Android 9 and below asks once — the one added permission, `WRITE_EXTERNAL_STORAGE` with `maxSdkVersion 28`), each app card shows its supported Android version beside the current phone's Android version, and the catalog lists the 18 regular apps after Expense Tracker and Tamil Podcast Player were delisted from listings (their past releases remain on GitHub). Candidate [run 48534392627](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48534392627) and the publish run both passed the full JVM suite, lint, signing, badging and the signed 0.22-to-0.23 same-key Android 15 emulator upgrade (same UID, private file, language and motion preferences preserved). Not installed on a phone; no physical-device hash matched. See [publication receipt](docs/tamilan-store-0.23-publication-receipt.json).

## Published — SMS Guard 1.1.19 / code 25 (10 December 2026)

Published by [smsguard-release run 48535720546](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48535720546) from marker commit `9cc8a33`: [`SMS-Guard-v1.1.19.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/sms-guard-v1.1.19/SMS-Guard-v1.1.19.apk), **12,791,772 bytes**, SHA-256 `10c76827f850264927ccf3e27d1d380650ec81c39868b7b572752aeefbc1b3b5`, signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`, versionCode 25, package `com.universalrp.smsguard`. Full bilingual notes: [`releases/sms-guard-v1.1.19.md`](releases/sms-guard-v1.1.19.md).

The four owner-requested modifications: the finance tab, Finance Calculation and Finance Privacy Lock and their engine wiring are deleted (no more bank/UPI spend reading from SMS); the cloud HD voice engine, cloud consent storage and consent UI are deleted in favour of system TTS only (no message text or audio leaves the phone to be spoken); unsafe links open behind a warning that offers **Open Anyway (Risky)** instead of ever being fully blocked; and the theme defaults to the white/regular light look of Oor Arivippu while the dark theme stays an optional choice. Kept: Read Full Normal SMS, Short Announcement for Every SMS, Mute Promotional (-P), Silence Data/Balance/Validity Service SMS, Voice Announcement master, Announce Sender Name Only, Announce OTP sender only, Blocked & Muted Senders. No new permissions. Verify-only runs [48532518431](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48532518431) and [48534392856](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/48534392856) were green on this source. Not installed on a phone. See [publication receipt](docs/sms-guard-1.1.19-publication-receipt.json).

## Published — Live Guard 3.00 / code 105 (12 November 2026)

Published by [liveguard-300 candidate run 43190705826](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/43190705826)/job 131088982460/artifact 13931866643 and [promote-liveguard-3-00 run 43194169438](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/43194169438): [`CleanSweep-v3.00.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v3.00/CleanSweep-v3.00.apk), **14,781,579 bytes**, SHA-256 `286f172054f0a9b10a16d673f49acff1a3bac3d8b3686c9ddf65c27b2b2a5940`, signer `7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d`, versionCode 105. Full bilingual notes: [`releases/live-guard-v3.00.md`](releases/live-guard-v3.00.md).

**The expired-booster bug is fixed:** a booster whose last day had passed kept inflating the stored data limit, so My plan said 2.24 GB left while the floating card said 5.24 GB on the owner's phone. An ended booster now adds zero and both surfaces agree. **My plan is simpler:** one amount + chooser (Daily / Total / Unlimited / Booster with last-day), start-date/day-count/end-date/operator-rule removed (old values ignored, packs untouched), both “count from now” buttons now in one place and really differ, widget no longer prints “3 days left”, no alarm colour on readings, 4G/5G listed separately never added, SIM-signal % moved to Settings as rough estimate. **To update:** install over **2.99** without uninstalling/clearing data — plan/history/settings preserved, same key proven to update over exact published 2.99 APK on Android 15 emulator. 954 JVM tests/93 suites + 16 native checks passed. **Published without requiring a new phone test** per owner authorization *“It was no a major bug so you can publish with test its oky”* (12 Nov 2026). **Owner then installed the published 3.00 APK on a physical phone** — About reads v3.00, screenshots of My plan (65.6 MB used, 2.20 GB left of 2.2 GB total), 4G/5G split (40.74 MB / 24.87 MB never added), pill size 100%→90% and About v3.00 are in [`live-guard-guide.html`](https://universalrp2003.github.io/RP-Android-Apps/live-guard-guide.html) and `site/images/liveguard-v3.00/`. No on-device SHA-256 comparison was taken, so `installed_phone_hash_matched` stays false by design. See [publication receipt](docs/live-guard-3.00-publication-receipt.json) and [pins](docs/live-guard-3.00-publication-pins.json). No new permissions. Not Play Protect clearance.

## Published — Android TV Guard 1.5.1 / code 8 (11 November 2026)

Published by [tvguard candidate run 43012300628](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/43012300628)/artifact `tvguard-1.5.1-stable-signed-tested-candidate` and [publish-tvguard-1-5-1 run 430...](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/43012300628): [`Android-TV-Guard-v1.5.1.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/tvguard-v1.5.1/Android-TV-Guard-v1.5.1.apk), **11,254,309 bytes**, SHA-256 `aea1ae03d2bfe87ee0659cd2cba8104e22365c1c18391587d9ae7b70cae3614b`, signer same as 1.2–1.5, versionCode 8, package `com.universalrp.tvguard`. Release notes: [`releases/tvguard-v1.5.1.md`](releases/tvguard-v1.5.1.md), guide: [tv-guard-guide.html](https://universalrp2003.github.io/RP-Android-Apps/tv-guard-guide.html).

Only two text defects from the 1.5 screenshots fixed (storage note missing space before “(limited to physical disk…)” in EN/TA, Expert switches corrected from “four readings + needs top status bar + 50%%” to “five readings, needs only Display over other apps, strip is 5-reading line”), plus new **RP App Store** card in the phone Wi-Fi hub (opens official download page, no install behaviour change). No pill layout, storage calculation, permission, signing key or feature-switch change. CI: 72 unit tests + 5 D-pad focus tests on Android TV emulator, same-key upgrade preserving favourites/hidden apps/choices + private file, different-signer rejected. **Owner installed this exact build on a physical Sony Bravia and reported it working** — strip read 78% / 996 MB / 11.9 GB / 46.0 °C / good. See [candidate doc](docs/tvguard-candidate-1.5.1.md). Not Play Protect clearance; no other TV model tested.

## Published — Live Guard 2.99 / code 104 (10 November 2026)

[`CleanSweep-v2.99.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v2.99/CleanSweep-v2.99.apk) — see [`releases/live-guard-v2.99.md`](releases/live-guard-v2.99.md). Persistent male/female HD voice rotation across restarts; one voice per bulletin. See [published-release-digests.md](docs/published-release-digests.md) for verified bytes.

## Published — Live Guard 2.98 / code 103 (10 November 2026)

[`CleanSweep-v2.98.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v2.98/CleanSweep-v2.98.apk) — see [`releases/live-guard-v2.98.md`](releases/live-guard-v2.98.md). Clearer Tamil news and current-place weather when no home is saved.

## Published — Live Guard 2.97 / code 102 (7 November 2026)

[`CleanSweep-v2.97.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v2.97/CleanSweep-v2.97.apk), 14,784,299 bytes, SHA-256 `121b2c757996910849c76b70f8aa980548e65a84f5fc1e8e0bd6ffda793e92fe` — see [home-review](docs/live-guard-2.97-home-review.md). Remove home / explicitly save current GPS as home.

## Published — Live Guard 2.96 / code 101 (6 November 2026)

[`CleanSweep-v2.96.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v2.96/CleanSweep-v2.96.apk), 14,771,791 bytes, SHA-256 `92c7b0ffb4a2d714fe8dbcab190161558c06b7cb086754b1cbf61d30b2da384c` — see [rain-review](docs/live-guard-2.96-rain-review.md). Clearer bilingual rain details.

## Published — Live Guard 2.75 / code 80 (30 October 2026)

Published by [Build APK run 40980222254](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40980222254): [`CleanSweep-v2.75.apk`](https://github.com/universalrp2003/RP-Android-Apps/releases/download/live-guard-v2.75/CleanSweep-v2.75.apk), 14,448,087 bytes, SHA-256 `2e7ccf2123695e990c74eeda082109bd3d5ce7a916bb3ecf0465f8098137fcbf`. Full bilingual notes: [`releases/live-guard-v2.75.md`](releases/live-guard-v2.75.md).

The release adds a dedicated, explanatory Permissions screen with live Android grant status and direct request/settings routes; aligns first-install scan defaults and descriptions with the app's actual scope; and expands spoken news briefs to eight headlines every two hours by default. The free assistant remains usable without an API key. The built-permission comparison passed without requiring a device-evidence record. The exact APK was **not installed on a phone**; CI success is not Play Protect clearance.

The APK uses the same replacement signing identity as 2.74 and can update 2.74 in place. Installations signed with the exposed pre-2.74 key still require the warned fresh-install path; uninstalling may erase local data. Users must obtain the official replacement first, back up/export important data, then use Android's normal installer flow. Stop if Play Protect warns; do not bypass it.

## Published — Ramesh Radio 1.26 (25 October 2026)

**Ramesh Radio 1.26 / code 26** was published from the `arena` branch by [Build APK run 40212579939](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40212579939) (`Ramesh-Radio-v1.26.apk`, `15,092,964` bytes, SHA-256 `238dbc22c02bb064b617def1d6ceb8e51425243f4c05cf099dd81466d007fc13`), from source commit `a5eec30`. The list logic was audited and found correct; what this release fixes is that the list was invisible until the second place and that its write was not durable. `0` new permissions over `1.25`.

- The saved-places row is now labelled and drawn from the very first place saved, so a growing list is visible on the main screen instead of being inferable only from the weather card, which shows just the active place.
- The list is written with `commit()` rather than `apply()`. `apply()` reaches disk asynchronously, so Android killing the process first silently lost every place except the newest one on the next launch.
- The list algebra now lives in `addToList()` / `removeFromList()`, which `add()` and `remove()` delegate to, so it is testable without a device. Nine tests cover it: a second and a third place both survive, order is newest first, a re-pick moves rather than duplicates, the same town under two spellings is one chip, the cap keeps the newest, removal leaves the rest in order, and every added place survives the encode/decode round trip.
- `addToList()` was first written to append the new place, which the new test `addingASecondPlaceKeepsTheFirst` caught on `:radio:testDebugUnitTest` before publication. Appending makes the cap discard the newest places and keep the oldest, the opposite of what a capped recently-saved list is for.

**No device test before publication:** the exact published bytes were **not installed on a phone** prior to GitHub release publication, and the release note said so at the moment it was published. The release passed the full CI unit / lint / regression / signature / release-asset checks.

## Published — Voice overhaul follow-ups: Live Guard 2.72, Ramesh Radio 1.25, SMS Guard 1.1.6 & Oor Arivippu 1.1.9 (25 October 2026)

Four apps published on 25 October 2026 from the `arena` branch, each by its own workflow: Live Guard
2.72 and Ramesh Radio 1.25 by [Build APK run 40183935239](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40183935239),
SMS Guard 1.1.6 by [SMS Guard run 40183935196](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40183935196),
and Oor Arivippu 1.1.9 by [Oor Arivippu run 40183935183](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40183935183).
`PulseEQ 1.9`, `RP Vocal Remover Studio 0.1.15` and `Secret Message 1.1.3` were already public at these
versions, so the batch step skipped them and their releases are unchanged.

- **Live Guard 2.72 / code 77** ([`releases/live-guard-v2.72.md`](releases/live-guard-v2.72.md), `CleanSweep-v2.72.apk`, `14,413,927` bytes, SHA-256 `e6664f5d14f7fe31a8a754b5d35bde62ba14d1b6ee894ba2b454f4ab7952fc0b`, [Build APK run 40183935239](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40183935239)): each silent-place slot can now be limited to chosen weekdays, so "Mon-Fri 9 AM-6 PM, Sat 10 AM-2 PM" is two slots instead of five repeated ones; a slot that names no days is impossible and the card no longer claims voice is paused when no slot covers today; a sustained HD-voice outage is visible on the voice screen (wait, then announce - never a quieter fallback voice and never a silent drop); and the dead system text-to-speech code that 2.71 made unreachable is removed. `0` new dangerous permissions over `v2.71` - the manifest is byte-identical, so the permission-delta gate required no device-install record.
- **Ramesh Radio 1.25 / code 25** ([`releases/ramesh-radio-v1.25.md`](releases/ramesh-radio-v1.25.md), `Ramesh-Radio-v1.25.apk`, `15,092,968` bytes, SHA-256 `49f7a4321e2e6facc20c2fccf0bec696a3cf9c7eab833afc3056cfafd3cec634`, [Build APK run 40183935239](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40183935239)): rain and cyclone voice alerts can point at more than one place - a row of chips under the weather banner, one tap to switch, the X forgets a place and promotes the next one, and every place picked from the search box is remembered. Up to 12 places, deduped by coordinates. `SharedWeatherRuntime` is deliberately unchanged, so Live Guard and Oor Arivippu see the new active place exactly as before. `0` new permissions over `v1.24`.
- **SMS Guard 1.1.6 / code 12** ([`releases/sms-guard-v1.1.6.md`](releases/sms-guard-v1.1.6.md), `SMS-Guard-v1.1.6.apk`, `12,428,897` bytes, SHA-256 `3e129c31dd1556fc4cedfdfcd36f50147fda2edb3963ee10575bb244b064b8b8`, [SMS Guard run 40183935196](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40183935196)): a monthly-spend card on the Finance tab - this month against last month, the change in rupees and percent (suppressed when last month had no spending), the running daily average, the projected month end, the days remaining and a plain-language trend. The month ends at the last instant of the calendar month, not midnight on the last day. The card is deliberately the whole calendar month across every account, so it can read larger than the filtered period summary beneath it (on the owner's test phone, ₹10,427 against ₹10,302); the phone test also caught the projected figure wrapping mid-number, so every amount in the card is now a single non-wrapping line. OTP silence unchanged. `0` new permissions over `v1.1.5`.
- **Oor Arivippu 1.1.9 / code 14** ([`releases/oor-arivippu-v1.1.9.md`](releases/oor-arivippu-v1.1.9.md), `Oor-Arivippu-v1.1.9.apk`, `12,794,316` bytes, SHA-256 `6915d597faa0ca9c0665bab695863d02fa04f56675796babcd9ce6446e286679`, [Oor Arivippu run 40183935183](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40183935183)): the announcement list now records what actually happened to each announcement (spoken / held for a call / no internet / GPS off / no voice / not spoken) with a summary line, survives the process being killed, and its empty state says plainly that an empty list means the voice was not delivered. Voice previews are excluded. `0` new permissions over `v1.1.8`.

**No device test before publication (25 October 2026):** the exact published bytes of Live Guard 2.72, Ramesh Radio 1.25, SMS Guard 1.1.6 and Oor Arivippu 1.1.9 were **not installed on a phone** prior to GitHub release publication, and each note said so at the moment it was published. All four passed the full CI unit / lint / regression / signature / release-asset checks before publication.

**Device test after publication (25 October 2026):** the owner installed the published APKs on their own phone and returned screenshots. Play Protect reported "This app looks safe" on Live Guard 2.72 and Oor Arivippu 1.1.9; Ramesh Radio updated in-app from 1.24 to 1.25. Confirmed on screen: Live Guard's silent-place day chips (seven chips, Monday first, all seven selected, "9:00 AM - 6:00 PM" and "+ another slot"), Oor Arivippu's `Version: 1.1.9` About line and the new A5 empty state, and Ramesh Radio's saved place, rain dialog and zero-location-permission message with a live check at Inunganur (Karur district, Tamil Nadu 639205). The owner then confirmed that SMS Guard 1.1.6 was installed as well, so its note now states a real phone install rather than the opposite; the card's figures against a real month of messages are still the open part of that check. The screenshots show no APK SHA-256, so these are owner-reported device results, not hash-matched ones. Still unverified: Ramesh Radio's chip strip, because the phone held exactly one saved place and the strip only appears with more than one.

**Second batch of screenshots (25 October 2026), which settles two of those open points.** Android's App info screen shows SMS Guard at `1.1.6`, installed by the package installer and last updated `2026/10/25 18:11:37`, so the A3 bytes really are phone-installed. And the owner's Ramesh Radio screenshots show the answer to "no option for 2nd place": there is no separate add-place button by design - the search box under "PIN code or place name" is the way in. The owner typed `madurai`, picked Madurai, then typed `alangudi` and got three matches (Alangudi, Tamil Nadu 622301; Alangudi, Tiruvarur district; Alanguudi, Nagapattinam district), and "Saved place" moved from Madurai to Alangudi. Picking from the search results is what fills the list, so the list does hold more than one place. Still not photographed: the chip strip on the main screen, which is the one thing that needs a screenshot to confirm. The same batch caught the SMS Guard update dialog mid-download, where the release notes are intentionally hidden (`else if (verifiedApk == null)`), so the new markdown renderer has still not been seen on a screen.

**Two release-note defects found by that test, both fixed:** the 2.72 note claimed a Monday-to-Friday default silent-place slot that the code does not have (the default is `SilentPlaceSlot(ALL_DAYS, 9..18)`), and none of the four notes carried a `## ` Tamil section, so `AppUpdates.localizedReleaseNotes` showed a Tamil-language owner the English text inside a Tamil app. `tools/verify_apps_localization.py` now requires exactly one Tamil section, requires it to be the last section, and requires the bare `## ` marker with no words after it - `substringAfter` keeps whatever follows the marker, so `## Tamil summary` used to leave the word "summary" as the first line of the Tamil release notes in the app; `releases/pulseeq-v1.9.md` and `releases/rp-vocal-remover-studio-v0.1.15.md` had a mid-note Tamil section that hid their checksum blocks from English readers. Both are fixed, and the six current notes now use the bare marker that 38 older notes already used. The four live release bodies were re-published with the corrected notes; editing a release body does not change the installed APK bytes.

## Published — SMS Guard 1.1.8 / code 14 (25 October 2026)

Published by [SMS Guard run 40208094170](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40208094170): `SMS-Guard-v1.1.8.apk`, `12,445,281` bytes, SHA-256 `de9906eb2e444ccfd38ddb77c44c01a6ac6cfcc42a118114afaa99e743233582`.

Bumped to code 14 / 1.1.8. The third release the owner's phone test has driven.

The owner installed 1.1.7 and the wrap fix held: the projected month-end figure reads
₹12,929.48 on one line. The same screenshots then showed what 1.1.7 had broken beside those
amounts, and what 1.1.6 had been showing in Tamil since the card was new.

Five defects, all repaired:

1. **The trend sentence was clipped.** 1.1.7 gave the "vs last month" row a single
   non-wrapping line, on the assumption it held a number. When last month had no spend it holds
   a sentence, and the owner's phone ran it off the edge of the card: "கடந்த மாதம் செலவு இ" and
   nothing more. The amount now has its own place beside the label and the sentence wraps
   underneath.
2. **"மீதம் நாடகள்"** - நாடகள் means dramas, not days. The card read "6 மீதம் நாடகள்".
3. **"உறியாக்க செலவுகள்"** and **"மாஸம் முடிசெய்யும் பதவிடத்தில் (நிறுமணம்)"** - neither is a
   Tamil phrase.
4. **"பின்னும் மாஸத்தில்"** - பின்னும் means more, not last.
5. **"9 verified credits" / "11 verified debits"** - hardcoded English on a Tamil screen, now
   catalog fields.

A sixth defect surfaced while writing the gate for the first five: **the two app subtitles were
swapped.** The Tamil block named the app "SMS Guard" and the English block named it in Tamil, so
every screenshot the owner sent showed the app bar reading "SMS Guard" in Tamil mode.

`verify_smsguard_bilingual_catalog()` is new. It parses the catalog's declarations and its two
value blocks and requires every declared field to be assigned in both, no Tamil value to be
empty or Latin-only, and no English value to be Tamil. It caught the subtitle swap on its first
run against the real file. 66 tests now cover all seven gates.

The markdown renderer is still unverified on a screen, and the reason is now understood: the
screenshots the owner sent at 20:01 show literal `**bold**` and `- bullets`, but they were taken
while 1.1.6 was installed, and 1.1.6 predates the renderer. 1.1.7 is the first build that has
it, so 1.1.7's own update screen is the first place it can be seen - which needs a release newer
than 1.1.7, which is what this is.

Play Protect blocked the 1.1.7 install with "Harmful app blocked". That is a heuristic false
positive on an SMS-reading app installed from outside Play, not something this release
introduced; the owner tapped "Install anyway" and it installed. It is recorded here because it
is friction the owner will hit on every update until the app reaches Play.

## Published — SMS Guard 1.1.7 / code 13 (25 October 2026)

Published by [SMS Guard run 40202187916](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40202187916): `SMS-Guard-v1.1.7.apk`, `12,428,897` bytes, SHA-256 `b1f01bf25127f1e0e4bd69cea3fc2fda1f9f2f9a59b0ac429c9387e0bf4c1371`. A one-line layout fix and an honest correction, both prompted by the owner's second batch of
screenshots ([`releases/sms-guard-v1.1.7.md`](releases/sms-guard-v1.1.7.md)):

- **The projected month-end figure no longer wraps inside its own digits.** The 1.1.6 card read
  "Rs.12,92" and then "9.48" on the next line, because the long Tamil label beside it left the
  amount no room. Every amount in the card is now a single non-wrapping line and the label wraps
  instead. The figures themselves are unchanged and the card's unit tests are untouched.
- **The claim that the card and the ledger "can never disagree" is withdrawn.** On the owner's
  phone the card read Rs.10,427 and the October summary Rs.10,302, because the card is always the
  whole calendar month across every account while the summary honours the selected account and any
  excluded message. `MonthlySpendPolicy.facts` applies only the genuine-bank/UPI,
  not-a-self-transfer, debit filter; `FinanceLedgerEngine.summarizePeriod` additionally narrows to
  one account and drops excluded messages. Both numbers are correct; they answer different
  questions. The code comment and the note now say so. `0` new permissions over `1.1.6`.

The exact bytes of 1.1.7 were **not installed on a phone** before publication - no device test was
run - and the note says so. What still needs a physical-device check is exactly what this release
is for: that the projected figure sits on one line on a narrow screen in Tamil.

## Unreleased

**Release-note markdown is now rendered instead of printed (unreleased, source change only).** The
third defect the phone test found: every app's in-app update screen showed the raw markup, because
`AppUpdates.kt` put `localizedReleaseNotes(...)` straight into a `Text()` - an owner read the
literal `**bold**`, `## headings` and `- bullets`. A new pure parser plus composable,
`shared/src/main/java/com/universalrp/updates/ReleaseNotesMarkdown.kt`, renders the small subset
the notes actually use (`# title`, `## heading`, `- bullet`, `  - sub-bullet`, `**bold**`,
`*italic*`, backtick code, `[text](url)`), and `LiveGuardUpdateCard.kt` and the shared updater's
card and update-available dialog now call it. Secret Message's updater is a deliberate fork - it
has its own release key and does not compile `shared/src/main/java` - so it carries the same parser
as private declarations in its own copy, as it already does for the rest of that file.
`verify_apps_localization.py` grew `verify_release_notes_markdown_subset()`, which refuses a pinned
note using any construct the renderer would not understand (third-level headings, block quotes,
numbered lists, rules, fences, images, tables, strikethrough, or a sub-bullet nested deeper than
one level), so the notes cannot drift out of the supported subset again. Because there is no JDK,
Gradle or Android SDK here, CI compiles this; no new release was built for it.

**CI verification of that compile.** Two runs were needed. [Build APK 40198820056](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40198820056)
and the SMS Guard Test APK both failed at `:smsguard:compileReleaseKotlin` on a
`'when' expression must be exhaustive` error, because `SubBullet` had been added to the enum
without a branch in the `when (kind)` that strips a line's prefix; then the next attempt failed on
an `import androidx.compose.foundation.layout.weight` that does not exist, `weight` being a
`RowScope` member extension rather than an importable function. Both are fixed, and
`verify_kotlin_when_exhaustiveness()` now reads the sources so neither class of mistake can reach
CI silently again. [Build APK 40200070221](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40200070221)
then passed, as did the SMS Guard Test APK, the OorArivippu test APK, the Secret Message build
(the one that compiles the fork's private parser copy) and the website deploy. The two
live-network neural-voice suites that were red on `130ce8c` and `4e2a728` also passed here with no
Kotlin change to them, which is further evidence those failures were the Azure speech endpoint and
not this branch.

- **SMS Guard 1.1.6 / code 12** ([`releases/sms-guard-v1.1.6.md`](releases/sms-guard-v1.1.6.md)): a monthly-spend card on the Finance tab — this month versus last month, the change in rupees and percent (suppressed when last month had no spending), the running daily average, the projected month end, the days remaining, and a plain-language trend. The month ends at the last instant of the calendar month, not at midnight of the last day. `0` new permissions over `1.1.5`.
- **Ramesh Radio 1.25 / code 25** ([`releases/ramesh-radio-v1.25.md`](releases/ramesh-radio-v1.25.md)): more than one saved place for rain and cyclone voice alerts — a row of chips under the weather banner, one tap to switch, the active chip removes with the next place promoted. Up to 12 places, with dedupe by coordinates. `0` new permissions over `1.24`.
- **Oor Arivippu 1.1.9 / code 14** ([`releases/oor-arivippu-v1.1.9.md`](releases/oor-arivippu-v1.1.9.md)): the announcement list now records what actually happened to each announcement (spoken / held for a call / no internet / GPS off / no voice / not spoken) with a summary line, survives the process being killed, and its empty state explains that an empty list means the voice was not delivered. `0` new permissions over `1.1.8`.

## Published — Weather Accuracy & Privacy Update (`Live Guard 2.70`, `Ramesh Radio 1.24`, `Oor Arivippu 1.1.8`) (24 October 2026)

Coordinated weather-accuracy + privacy update across three apps, published from the `arena` branch by [Build APK run 40101594815](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40101594815) (Live Guard + Ramesh Radio) and [Oor Arivippu run 40098498419](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40098498419) (`PulseEQ 1.9`, `RP Vocal Remover Studio 0.1.15`, and `Secret Message 1.1.3` unchanged; exact candidate bytes were **not installed on a phone** prior to GitHub release publication — no dangerous-permission delta was introduced, so no device-install record is required):

- **Live Guard 2.70 / code 75** ([`releases/live-guard-v2.70.md`](releases/live-guard-v2.70.md), `CleanSweep-v2.70.apk`, `14,419,847` bytes, SHA-256 `8fc9f0a348a958f03c365148c4a8e012e63b85f939cf8eb71933040217beb52c`, [Build APK run 40101594815](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40101594815)): (1) the compact home-screen **widget's rain card now shows the real rain detail** — a "Falling now · X mm/hr" / "Up to X mm/hr in ~N min" brief (Tamil "இப்போது வருகிறது ·" / "~N நிமிடத்தில் X மிமீ/மணி வரை") driven by the observed current and peak 60-minute precipitation rate, instead of a generic quiet-hours note; (2) the shared **rain "starting now" classification now requires a *noticeable* rate** (`NOTICEABLE_RAIN_MM_HR = 0.40` mm/hr on current/peak 60-minute precipitation) across Live Guard, Ramesh Radio and Oor Arivippu, so a faint drizzle no longer announces "rain now". `0` new permissions over `v2.69`.
- **Ramesh Radio 1.24 / code 24** ([`releases/ramesh-radio-v1.24.md`](releases/ramesh-radio-v1.24.md), `Ramesh-Radio-v1.24.apk`, `15,076,580` bytes, SHA-256 `d3454873fc179241f37acd6e7acf5060418091c1ede6b640b14c32e5988b4749`, [Build APK run 40101594815](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40101594815)): **removed the `ACCESS_COARSE_LOCATION` (mobile-tower) location permission** and every location prompt/dialog; rain & cyclone voice alerts now use the saved PIN/Village with zero location access (also benefits from the shared noticeable-rain gate). Net `-1` permission over `v1.23`.
- **Oor Arivippu 1.1.8 / code 13** ([`releases/oor-arivippu-v1.1.8.md`](releases/oor-arivippu-v1.1.8.md), `Oor-Arivippu-v1.1.8.apk`, `12,777,932` bytes, SHA-256 `1e66733e85f0fbbe43e3f34c1f47fa0b1e90a92bdf1a55da0a3a28f10b1b4f77`, [Oor Arivippu run 40098498419](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40098498419)): About-screen sister-app links bumped to Live Guard `2.70`, Ramesh Radio `1.24` and Oor Arivippu `1.1.8` (also benefits from the shared noticeable-rain gate). `0` new permissions over `v1.1.7`.

**Post-publication device confirmation (24 October 2026):** the owner installed the published `CleanSweep-v2.70.apk`, `Ramesh-Radio-v1.24.apk`, `Oor-Arivippu-v1.1.8.apk` and `SMS-Guard-v1.1.5.apk` on their phone and confirmed all four work. The SMS Guard screenshots show version `1.1.5` but no APK SHA-256, so those installed bytes are not hash-matched to the published asset.

## Published — SMS Guard `1.1.5` Bill & Payment Due Reminders — New Bills Tab (24 October 2026)

- **SMS Guard 1.1.5 / code 11** ([`releases/sms-guard-v1.1.5.md`](releases/sms-guard-v1.1.5.md), `SMS-Guard-v1.1.5.apk`, `12,412,513` bytes, SHA-256 `021d86dd573668aaf4e4776327458ad99fef436fc0d5af3cdb8dcbc48705445d`, [SMS Guard run 40048301709](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40048301709)): credit-card, electricity (TNEB), internet/broadband, LPG gas, postpaid mobile, water, insurance and loan-EMI **bill SMS are captured automatically** into a dedicated **Bills (பில்கள்)** tab and are never counted as income/spend in the Finance ledger. You can add your own reminders (biller name, optional amount, due date via a date picker, category) with per-reminder 🔊 voice / 🔔 notification / ✅ mark-paid / 🗑 delete controls, a **\"Read Aloud Now\"** button, a master ON/OFF plus separate voice and notification switches, an adjustable daily maximum (1–5, default 2) and a configurable daily check time (default 9:00 AM). A near-due bill announces and notifies immediately on SMS arrival and again on the daily check; a bill **due within ~2 days or overdue always speaks aloud and posts a notification**, never suppressed by the daily cap. Anti-spoof by design: only verified official (non-promotional, non-personal) senders can create a reminder, payment receipts (\"your bill has been paid\") are ignored, and a random personal number can never manufacture a fake \"electricity due\" reminder. Voice respects the existing Sleep / Quiet Hours, master Voice switch and per-bill 🔊 toggle; the daily check re-arms across reboot and time/timezone changes. **OTP silence is unchanged** — one-time codes are never part of a bill reminder and are never spoken. Adds `1` permission (`RECEIVE_BOOT_COMPLETED`, so the daily bill check survives a reboot); bills are stored only in the app's private storage with no new data collection. The exact `1.1.5` build was published directly after full CI unit / lint / regression / signature / release-asset checks. **Post-publication device confirmation (24 October 2026):** the owner installed `SMS-Guard-v1.1.5.apk` on their phone and reports it works, with the new Bills (பில்கள்) tab present and the About screen showing version `1.1.5`; one phone only, and the screenshots show no APK SHA-256, so the installed bytes are not hash-matched to the published asset.

## Published — Ramesh Radio `1.23` Keep Playing With The Screen Off — In-App Background-Playback Guide (24 October 2026)

- **Ramesh Radio 1.23 / code 23** ([`releases/ramesh-radio-v1.23.md`](releases/ramesh-radio-v1.23.md), `Ramesh-Radio-v1.23.apk`, `15,076,612` bytes, SHA-256 `187d2479c952141d7ee1d2b3278fc3b5106fcf41b7a1011d0c6d04a864f4009b`, [Build APK run 40087097219](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/40087097219)): adds an in-app bilingual (தமிழ் & English) **"keep playing in the background" guide** that appears when the phone's battery optimisation is stopping background playback (Xiaomi/MIUI/HyperOS, realme/Oppo/Vivo, Samsung One UI), with a one-tap **Open app settings / அமைப்புகளைத் திற** shortcut into Autostart / Battery / Recents-lock. The player already runs as a `mediaPlayback` foreground service with a network wake lock, so this adds `0` new permissions over `v1.22`; candidate bytes published directly after full CI localization / manifest / regression / signature / release-asset checks without a pre-publication phone install.

## Published — Live Guard `2.67` Readable News Headlines — HTML/XML Entity Decoding (23 October 2026)

- **Live Guard 2.67 / code 72** ([`releases/live-guard-v2.67.md`](releases/live-guard-v2.67.md), `CleanSweep-v2.67.apk`, `14,330,071` bytes, SHA-256 `ea8eedd2ddb13d5200347da2db580a45ee8fb628634b798183aaf5765650adf4`, [Build APK run 39990781045](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39990781045)): RSS/Atom news headlines that carry HTML/XML character references (`&amp;`, `&#39;`, `&quot;`, `&rsquo;`, `&ldquo;`/`&rdquo;`, `&mdash;`/`&ndash;`, `&hellip;`, `&nbsp;`, `&eacute;` …) now decode to their real characters in the News Strip and the spoken bulletin (Tamil + English) instead of showing literal "R&amp;D" / "It&#39;s". Decoding is a **single pass** (`&amp;lt;` stays `&lt;`, never over-decodes), runs **after** tag-stripping so literal `<`/`>` in comparison headlines like "5 < 10" survive intact, collapses NBSP/Unicode spaces to a normal space, and leaves unknown or out-of-range references untouched (fail-safe). Adds `8` unit tests. `0` new permissions over `v2.66` (no dangerous-permission delta, so no device-install record is required); the exact candidate bytes were published directly after full CI localization / manifest / regression / signature / release-asset checks without a pre-publication phone install.

## Published — Live Guard `2.66` Rich Rain Window, Cyclone/Heavy-Rain News Safety Lead & Cyber-Fraud Headlines (23 October 2026)

- **Live Guard 2.66 / code 71** ([`releases/live-guard-v2.66.md`](releases/live-guard-v2.66.md), `CleanSweep-v2.66.apk`, `14,328,023` bytes, SHA-256 `212fae456b37e8b4aaad9022f3b2d369ecbd8daf0cb1eabe45c4030834ace8da`, [Build APK run 39965508009](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39965508009)): (1) a data-driven **"Rain details" window** on the Rain & Storm screen (opened by tapping the rain notification) showing **current conditions** (temperature / cloud cover / wind gust / rain now), a **"Next precipitation"** 2-hour per-10-minute intensity chart with the peak rate, a plain **"rain will start in ~X min" / "Raining now" / "No rain in the next 2 hours"** headline, and an **active cyclone / storm banner** (name, Red/Orange level, distance, max wind) — with no radar-map dependency and no extra battery drain; (2) the spoken **news bulletin now opens with a bilingual cyclone / very-heavy-rain safety lead** for the user's location (identical wording to the standalone weather alert) on both the automatic screen-OFF bulletin and the manual **Read today's news**; (3) **latest Indian / Tamil-Nadu cyber-fraud headlines** (UPI & OTP scams, fake job offers, digital-arrest calls, etc.) added to the news strip and bulletin in Tamil and English. Adds `0` new permissions over `v2.65` (no dangerous-permission delta, so no device-install record is required); the exact candidate bytes were published directly after full CI localization / manifest / regression / signature / release-asset checks without a pre-publication phone install.

## Published — SMS Guard `1.1.4` Inbox-Sync Fix, Service-SMS Filter, Per-Sender Controls, Compose Contacts & Bank-Amount-Only Voice (23 October 2026)

- **SMS Guard 1.1.4 / code 10** (`releases/sms-guard-v1.1.4.md`, `SMS-Guard-v1.1.4.apk`, `12,379,633` bytes, SHA-256 `37b45394ce776c223b7f089bb1388c450829301ea21fe2b86ed18d29c616203d`, [release run 39949105537](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39949105537)): Real-phone-driven reliability + security update addressing six owner requests and a security audit — (1) **inbox-sync / phantom-notification fix** (notify only when the SMS actually persisted; auto-clear a conversation's notification on read/delete including read/deleted in another app; one retry on the provider insert for OEM flakiness); (2) **service-SMS filter** that silences routine operator data/validity/remaining-SMS dumps in voice + notifications while still storing them in the inbox, with real bank credit/debit always still announced; (3) **per-sender quick actions** (turn notifications off / don't announce aloud / block) from each conversation's ⋮ menu plus a Controls "Blocked & Muted Senders" restore card; (4) the **"all links verified" banner no longer appears on every app open** (only on a manual scan or a real threat); (5) **New SMS compose shows recent contacts inline and resolves the contact name** under the recipient field; (6) **bank voice announces the received/spent amount only — the available/closing balance is never spoken**. Security hardening: closed an OTP-detection gap (bare "your code is 482910" is now kept silent) and restricted the body-bank-name spoof surface to `-T` transactional headers. New unit tests cover the detector, RULE 7.5 silencing, balance suppression, the bare-code OTP silence, and the `-T`-trusted / `-S`-rejected spoof case. Full security catalogue: `smsguard/SECURITY.md`. `0` new permissions over `v1.1.3`.

## Published — Ramesh Radio `1.22` Opt-In Location Trust Polish (23 October 2026)

- **Ramesh Radio 1.22 / code 22** ([`releases/ramesh-radio-v1.22.md`](releases/ramesh-radio-v1.22.md), `Ramesh-Radio-v1.22.apk`, `15,076,612` bytes, SHA-256 `1b1a5d633141d3f278f54419cad3e120be8c103ec0a259661e9a34e649bcca71`, [Build APK run 39933357994](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39933357994)): Removed all automatic `ACCESS_COARSE_LOCATION` runtime prompts on app launch, dialog open, switch toggle, and **Check now** so users never see an unexpected Location dialog; made `📡 Enable Mobile Tower (Optional)` strictly opt-in when explicitly clicked inside **Rain & Cyclone Voice Alert**, with a transparent Tamil & English privacy card explaining Android's Mobile Signal Tower permission grouping and full 100% zero-permission support via saved PIN/Village (`0` permissions added; candidate bytes published directly after CI verification without pre-publication phone install).

## Published — Real-Phone Feedback & Polish Update (`SMS Guard 1.1.3`, `Live Guard 2.65`, `Ramesh Radio 1.21`) (23 October 2026)

Follow-up release addressing physical phone feedback across **SMS Guard**, **Live Guard**, and **Ramesh Radio** (`Oor Arivippu 1.1.7`, `PulseEQ 1.9`, `RP Vocal Remover Studio 0.1.15`, and `Secret Message 1.1.3` unchanged; exact candidate bytes were not installed on a physical phone prior to GitHub release publication):

- **SMS Guard 1.1.3 / code 9** ([`releases/sms-guard-v1.1.3.md`](releases/sms-guard-v1.1.3.md), `SMS-Guard-v1.1.3.apk`, `12,363,249` bytes, SHA-256 `536bafa0665db72783d09205c86ed44cad2dedfd60fd29580122170f6cdb7b3a`, [run 39916519051](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39916519051)): Instant voice auto-stop when turning ON the phone screen (`Intent.ACTION_SCREEN_ON`), compact global `⏹ Stop / நிறுத்து` button across every window whenever voice is playing, strictly newest-messages-at-top (`DESC`) ordering inside opened multi-message threads as well as Inbox/Finance/Shield histories, and default-ON full voice readout + Tamil/English department recognition for Government, Ration Shop (`TNEPDS`), School Education Exam Results (`TNSEDU`), Electricity/Gas/Water utilities, and non-OTP messages (`0` permissions added).
- **Live Guard 2.65 / code 70** ([`releases/live-guard-v2.65.md`](releases/live-guard-v2.65.md), `CleanSweep-v2.65.apk`, `14,312,367` bytes, SHA-256 `7d495ee3208631b930f38f48c5b82f7054f29dcc424a51a90019578543343634`, [Build APK run 39917424951](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39917424951)): News Headlines Voice Announcer enabled **ON by default** at **`3h` (`180` min)** interval (including one-time upgrade activation from `2.64`), `FlowRow` non-wrapping Tamil button layout fixes across `SettingsScreen`, `VoiceScreen`, `HomeScreen`, and `ReadingMovePad` (`← → ↑ ↓ · Auto · Drag`), concise non-duplicated Tamil descriptions, and full village + district voice announcements (`0` permissions added).
- **Ramesh Radio 1.21 / code 21** ([`releases/ramesh-radio-v1.21.md`](releases/ramesh-radio-v1.21.md), `Ramesh-Radio-v1.21.apk`, `15,076,612` bytes, SHA-256 `b5cd68048a05fb52de998401194eabf23c2da8695238bf737e452de520ab033d`, [Build APK run 39917424951](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39917424951)): Automatic runtime `ACCESS_COARSE_LOCATION` mobile-tower permission prompt + 1-tap button, multi-source cell-tower reverse geocoding (`Geocoder` + `Nominatim` + `BigDataCloud`), prominent active weather area card + checked-status place label, and full town/village + district details spoken in every rain/cyclone alert (`0` permissions added).

## Published — Four-App Feature & Reliability Update (`SMS Guard 1.1.2`, `Live Guard 2.64`, `Ramesh Radio 1.20`, `Oor Arivippu 1.1.7`) (23 October 2026)

Published across [SMS Guard run 39905821109](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39905821109), [Build APK run 39905821149](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39905821149), and [Oor Arivippu run 39905170667](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39905170667) (`PulseEQ 1.9`, `RP Vocal Remover Studio 0.1.15`, and `Secret Message 1.1.3` unchanged; exact candidate bytes were not installed on a physical phone prior to GitHub release publication):

- **SMS Guard 1.1.2 / code 8** ([`releases/sms-guard-v1.1.2.md`](releases/sms-guard-v1.1.2.md)): Edge-to-edge reply keyboard visibility (`imePadding` + `navigationBarsPadding` + auto-scroll), NEFT outgoing beneficiary credit classification + recipient transfer voice announcement, clean top `தமிழ் | ENG` language/voice sync button with auto HD Male/Female online & offline system voices, and new `Sender Name Only` + `Read Full Normal SMS` toggles.
- **Oor Arivippu 1.1.7 / code 12** ([`releases/oor-arivippu-v1.1.7.md`](releases/oor-arivippu-v1.1.7.md)): Redesigned ultra-clean Home screen with top `தமிழ் | ENG` + `⚙️ Settings` bar, big Start/Stop button, conditional active-only Rain Alert card, Current City card, live session Traveled Distance (`km`) box, Destination box, and automatic HD Male/Female voices.
- **Ramesh Radio 1.20 / code 20** ([`releases/ramesh-radio-v1.20.md`](releases/ramesh-radio-v1.20.md)): Mobile cell-tower approximate location (`ACCESS_COARSE_LOCATION`) + saved PIN fallback, strictly active-window/playing-only rain & storm alerts, and 20-minute forecast freshness validation across all three weather-enabled apps.
- **Live Guard 2.64 / code 69** ([`releases/live-guard-v2.64.md`](releases/live-guard-v2.64.md)): Smart Screen-OFF News Headlines Voice Announcer (`OFF/ON`, `30m/1h/2h/3h`, silent `10 PM–6 AM`, `CallGuard` + active-media guards, clean prefix/suffix/emoji sanitizer, zero duplicate headlines, plus manual `Read today's news` + `Stop reading`), full Tamil ↔ English news strip & voice synchronization, and 24×7 background rain alert freshness + notification auto-clear (`0` permissions added over `v2.63`).

## Published — Unified 7-App Super About Update (22 October 2026)

Upgrades all seven RP Ideas Android apps (`SMS Guard 1.1.1 / code 7`, `Live Guard 2.63 / code 68`,
`Ramesh Radio 1.19 / code 19`, `PulseEQ 1.9 / code 10`, `RP Vocal Remover Studio 0.1.15 / code 16`,
`Oor Arivippu 1.1.6 / code 11`, and `Secret Message 1.1.3 / code 5`) with unified bilingual Tamil
and English **About** pages containing direct one-tap links to the **RP-Android-Apps Official
Website (`universalrp2003.github.io/RP-Android-Apps/`)**, **RP-Android-Apps GitHub Repository**,
**Legacy Mirror Repository**, and **all 7 RP Ideas apps** (`0` permissions added across all 7 apps).
Verified public APK sizes and SHA-256 digests are recorded in [`docs/published-release-digests.md`](docs/published-release-digests.md).

## Published — Live Guard 2.57 (21 October 2026)

Published alone by Build APK
[run 39585872882](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39585872882)
from commit `8605122` on `arena/12471a95-rp-android-apps`. `CleanSweep-v2.57.apk` is `13,898,564`
bytes, SHA-256 `203548d3dfe3c7b2a04751c70e6192235d2252c81374f1c093fd327731a2d168`. No other app
version was bumped and no Android permission was added. The exact APK was not installed on a phone
before publication.

- **30-minute rain heads-up & zero daily spam:** built-in Open-Meteo `minutely_15` + official GDACS
  cyclone watch (plus optional Android-Keystore-encrypted personal Tomorrow.io 1-minute key) stays
  silent on normal days, warns once ~30 minutes before rain begins, respects Quiet Hours for normal
  rain, and locks until 90 continuous dry minutes pass.
- **24×7 severe storm & cyclone override:** escalations to very heavy rain or cyclonic gusts bypass
  Quiet Hours so dangerous storms announce day or night without skip (still respecting CallGuard).
- **Smart location + Oor Arivippu-style PIN/village picker:** automatic cached/quick GPS when phone
  GPS is ON; saved PIN/village fallback when GPS is OFF (`622301`, `alangudi 622301`) with district
  + state + PIN candidate selection. Shared engine lives in `shared/src/main/java/com/universalrp/weather/`
  ready for Oor Arivippu integration.
- Release notes: [`releases/live-guard-v2.57.md`](releases/live-guard-v2.57.md).

## Published — Live Guard 2.56 (21 October 2026)

Published alone by Build APK
[run 39580876173](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39580876173)
from commit `cd55415` on `arena/12471a95-rp-android-apps`. `CleanSweep-v2.56.apk` is `13,825,964`
bytes, SHA-256 `7bbb11a922860a8019e0a3cfa4fd7cc1538eaa35c4c9722754f2e08049f1dcdb`. No other app
version was bumped and no Android permission was added. The exact APK was not installed on a phone
before publication.

- **4G ⇄ 5G voice announcements:** wired **Announce 4G ⇄ 5G changes** directly to
  `Announcer.Event.RADIO_CHANGE` and master speech output (with a one-time upgrade sync for devices
  where the switch was already enabled), bound `RadioWatchService` to the active mobile-data SIM,
  and tracked both 5G SA and 5G NSA transitions.
- **Nearby cell towers:** filtered Android `CellInfo.UNAVAILABLE` (`2147483647`) and
  `CellInfo.UNAVAILABLE_LONG` (`9223372036854775807`) sentinels out of cell IDs, PCI, TAC/LAC and
  dBm values so hidden fields display cleanly instead of `2147483647`.
- Release notes: [`releases/live-guard-v2.56.md`](releases/live-guard-v2.56.md).

## Published — six app updates (21 October 2026)

Live Guard 2.55 / code 60, Ramesh Radio 1.16 / code 16, PulseEQ 1.8 / code 9 and
RP Vocal Remover Studio 0.1.14 / code 15 were published by Build APK
[run 39544037445](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39544037445);
Oor Arivippu 1.1.2 / code 7 by its standalone workflow in
[run 39547449350](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39547449350) and
Secret Message 1.1.2 / code 4 by its standalone workflow in
[run 39547449434](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39547449434).
Verified public asset sizes and SHA-256 values are in
[`docs/published-release-digests.md`](docs/published-release-digests.md). All six are published on
`RP-Android-Apps` only; no new Android permission was added, and the exact APKs were not installed
on a phone before publication.

- **All six apps:** a direct Guide button on the main screen opens the bilingual, expandable
  in-app guide.
- **Ramesh Radio 1.16:** local audio files can be seeked with a position bar while playing.
- **Oor Arivippu 1.1.2:** compact tap-to-open voice settings and a 0–100% speech-volume slider.
- Release notes: [`releases/live-guard-v2.55.md`](releases/live-guard-v2.55.md),
  [`releases/ramesh-radio-v1.16.md`](releases/ramesh-radio-v1.16.md),
  [`releases/pulseeq-v1.8.md`](releases/pulseeq-v1.8.md),
  [`releases/rp-vocal-remover-studio-v0.1.14.md`](releases/rp-vocal-remover-studio-v0.1.14.md),
  [`releases/oor-arivippu-v1.1.2.md`](releases/oor-arivippu-v1.1.2.md),
  [`secretmessage/releases/secret-message-v1.1.2.md`](secretmessage/releases/secret-message-v1.1.2.md).

## Published — Live Guard 2.54 (21 October 2026)

Published alone by Build APK [run 39526559599](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39526559599).
`CleanSweep-v2.54.apk` is 13,818,416 bytes, SHA-256
`b7de1d35845caa9f7e2a640c0868e7d32512a168a9aff021c4e4053c011af1b1`. The run passed the build,
required unit/regression suites, APK verification and post-publication asset checks. No new Android
permission was added. The owner reports 2.53 worked on an OPPO A3s (3 GB RAM) except for the
zero-entry issue, and that 2.54 now works on an OPPO A3s and Redmi 13 5G; Play Protect reported
“This app looks safe.” The supplied screenshots do not show the installed version or APK SHA-256,
so this post-publication report is not hash-matched to the public asset.

### Live Guard 2.54 — zero-data plans, bidirectional validity and opt-in daily watch

- **Zero data is an explicit choice.** The GB/MB amount dialog offers a one-tap **No data
  (0 GB)** action (typed zero is accepted too). This avoids relying on older numeric keyboards to
  enter zero. Choosing it records a voice-only plan and mirrors a genuine 0 GB quota, instead of
  leaving a stale allowance from an older plan. The booster dialog has its own **Remove booster
  (0 MB)** action.
- **Daily security-risk watch is opt-in.** New installs default to off. On the first 2.54 start,
  existing devices are also switched off once; later manual choices are preserved. The one-time
  **Run the daily check now** action remains available.
- **My plan dates work in either direction.** Pick a start date/time plus the number of days to
  calculate the end, or pick an end date/time plus the number of days to calculate the start.
  Both fields open the Android calendar followed by its time picker; the other date updates from
  the inclusive validity. An explicitly selected end time overrides the carrier default and can be
  cleared to restore the Jio/Airtel/Vi rule. Existing 2.53 plans load unchanged.
- Added policy tests for zero, inclusive reverse date calculation, and end-date/time overrides.
  Version 2.54 / code 59; no new permission.
- Release notes: [`releases/live-guard-v2.54.md`](releases/live-guard-v2.54.md).

### Published — Live Guard 2.53 (20 October 2026)

Released alone by Build APK run 39428035172. `CleanSweep-v2.53.apk` is 13,815,072 bytes, SHA-256
`7d640e044ad62bf5841c38d18a741c8e8ccf06dfe9d0fea2b45e14ddc21104f4`. No device install is claimed
for these bytes.

### Live Guard 2.53 — the volume, the guide, the white box, and three widgets

Owner's list after 2.52, 20 October 2026: the volume slider, *Guide* opening the wrong page, a
status-bar icon that flickers with "a white box", update text taking too much of the first page,
phone age on Home, the assistant as a small symbol, and the widget redesign.

- **One announcement-volume control.** New `AnnouncementVolumePanel` / `AnnouncementVolumeDialog`:
  the Home speaker opens the slider over the page (Done returns without navigating), Settings has
  the same card, and the plan card's private copy of the slider was replaced by it. Saved on
  release; Test speaks a sample sentence at the chosen level.
- **Guide is the guide.** `Screen.GUIDE` added; the menu's Guide row used to call
  `Screen.FEATURE_SETUP` (the permission checklist). Reviewed feature setup keeps its own row.
- **One status-bar icon.** The data watch notification used `R.mipmap.ic_launcher`, which Android
  renders as a white square because only the alpha channel is used; it now uses
  `R.drawable.ic_stat_data`.
- **Update card on Home is one row** (`LiveGuardUpdateCard(compact = true)`), with the full text,
  switch, notes and install steps in its dialog. The About screen keeps the full card.
- **Phone age on Home**, under the storage bar; **assistant is a small symbol** that opens the
  assistant window. The large AssistantCard and its inline question box left Home.
- **Three widgets, three jobs**, still 2×2 with the same View cycle: **Battery & plan**, **Plan &
  days** (data left, days left, today), **Security** (the saved permission review only — no scan).
  Class names, presets and manifest receivers unchanged so existing widgets update in place.
- 12 new Tamil strings. Version 2.53 / code 58. No new permission.
- See [`releases/live-guard-v2.53.md`](releases/live-guard-v2.53.md).

### Published — Live Guard 2.52 (20 October 2026)

Released alone by Build APK run 39419657235. `CleanSweep-v2.52.apk` is 13,811,808 bytes, SHA-256
`19ba3d6c5922062add5ae9480e0b433ffa83be2225e317741d862c7a4118171b`. No device install is claimed
for these bytes.

### Live Guard 2.52 — a short first page, a readable menu, Tamil typography

Owner verdict on 2.51, 20 October 2026: *"i am not satisfied the new design"* — and, asked which
part, *"all above"*: the Home page, the side menu, the themes and the Tamil text.

- **Home is three things now.** The hero card carries free storage, a used/total bar and a
  Battery · RAM · Signal chip row, with **Scan & clean junk** inside the same card. The plan card
  follows. Everything else lives under three tap-to-open section headers — **Cleaning tools**,
  **Phone, network & security**, **Assistant & setup** — each of which remembers whether it was
  open. The readings matrix, the per-kind tiles, the battery/heat line, the status-pill controls,
  the history shortcut, the shortcut grid, the assistant and the feature-setup card are all still
  there, one tap away instead of in the scroll path.
- **Side menu rebuilt.** Banner header, group headings with a rule, icon tile + one-line hint on
  every row, an accent rail on the current screen, and language/theme chips in the footer.
- **Tamil typography.** `CleanSweepTheme` now supplies a language-aware `Typography`: in Tamil every
  style gets a 1.62× line box, zero extra letter spacing and slightly larger glyphs; English keeps
  Material's defaults. `UiMode` is the Compose-observable mirror of `Lang.current`, updated at
  launch and by `setLanguage`, so the switch re-renders immediately.
- **Themes carry further.** `PanelCard` gained an optional colour (an open section is one step
  lighter), and the menu banner and hero use `HeroGradient`, the palette's two signature colours.
- Version 2.52 / code 57. No new permission.

### Published — Ramesh Radio 1.15 (20 October 2026)

Released alone by Build APK run 39415226287. `Ramesh-Radio-v1.15.apk` is 14,543,201 bytes, SHA-256
`b7ef2321f12faaf48f0d21b514a586bc6c906821d672a8f9459e55a706903ce5`. It supersedes 1.14 and carries
its update-card fix as well. No device install is claimed.

### Ramesh Radio 1.15 — the first screen shows stations, not paragraphs

Owner priority for the next Radio pass: *"home page the unnecessary text occupying the space
redesign it … put in drop down text … mostly english ui is looking good only tamil ui the letters
and size placement making the look bad."*

- **Categories** open with the six that matter (தமிழ், Tamil FM, Tamil News, Towns, Favourites,
  Recent); the genre/archive chips live behind **More ▾ / Less ▴**, expanded in place.
- **Header** subtitle is one line and ellipsised, so a long word cannot push the data pill away.
- **Empty state** leads with the action; the explanation is one short line under it.
- **Tamil:** the data pill follows the chosen language ("2.4 GB இன்று" / "2.4 GB Today") instead of
  always printing Tamil; bottom-bar labels are one line, centred and unwrapped so **செய்திகள்** and
  **பாடல்கள்** are not clipped.
- Version 1.15 / code 15. Widget chooser and full restyle remain for 1.16.

### Published — Ramesh Radio 1.14 (20 October 2026)

Released alone by Build APK run 39413564341. `Ramesh-Radio-v1.14.apk` is 14,526,817 bytes, SHA-256
`d3372cbf5c0bcc4a11b260c49d437541fd9a901fd2593dfc61f8da9e4bbe238a` (GitHub's digest of the published
asset). The first attempt (run 39412645425) failed in the Live Guard permission gate, which ran even
though Live Guard was already public; the gate is now scoped to Live Guard publishes. No device
install is claimed for these bytes.

### Ramesh Radio 1.14 — the update card, a quieter first screen and Tamil wording

Owner report, 20 October 2026, with phone screenshots of the More tab: the update block was a wall
of near-black text between two cards, with an empty band under it. Same message: the first screen
carried too much text, "Local" was translated in a way that read like a local radio station, and
English looks fine while Tamil placement does not.

- **Fixed — the update section is a card.** `AppUpdates.Control` now has a title, one short line,
  explicit Material colours and a collapsed **How updates are verified** row. The long explanation
  no longer fills the tab; the switch, the check button and the download/install flow are unchanged.
- **First screen quieter.** The search box is one line until tapped (the live-directory button sits
  at its end and still works from the collapsed row); the sorting explanation is folded into
  **How this list is sorted**.
- **Tamil wording.** `Local` → **பாடல்கள்**, `Local audio` → **என் பாடல்கள்**; the tab no longer
  reads as a local radio station. Tamil added for the search hint, the sorting row and the update
  explanations (shared catalog, 489 entries).
- Version 1.14 / code 14. The shared sister-app list and the Oor Arivippu About links now point at
  `ramesh-radio-v1.14`.

### Published — Live Guard 2.51 (20 October 2026)

Released alone, under the owner's one-app-at-a-time rule, by Build APK [run 39407712230](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39407712230)
from commit `821aa52`. `CleanSweep-v2.51.apk` is 13,793,884 bytes, SHA-256
`260120452041fcbe9d67aa76bd8c71cc1da78a40b2d57cf235a20a387e650ec5` (GitHub's digest of the published
asset). The other five apps kept their existing releases. No device install is claimed for these
bytes; see [`docs/published-release-digests.md`](docs/published-release-digests.md).

### Live Guard 2.51 — themes, a subject menu and "fill my plan from the SMS"

Owner request, 20 October 2026: *"we need themes to choose same color are boring"*, *"change the UI
for side sweep to go other menu organise intelligently important items in first page not very long
scrolling page"*, and (earlier) *"add option to paste recharge sms to fill automatically"*.

- **New — seven colour themes.** Midnight (the old blue, still the default), Saffron, Evergreen,
  Violet, Slate, Black (OLED) and Rose, each with a Tamil name. The choice is saved and applied
  before the first frame. Every screen already read its colours through `Theme.kt`, so the same
  eleven names now resolve against the selected palette — no screen was touched to add a theme,
  and the Material scheme (switches, fields, dialogs) is rebuilt from the same palette.
- **New — side menu, grouped by subject.** Swipe from the left edge anywhere, or tap the menu
  button where the logo used to be. Cleaning · Phone · Network & data (signal, towers, Wi-Fi, My
  plan) · Security · Assistant · Live Guard. Nothing was removed from the app; the screens are
  grouped and reachable in one tap.
- **Home order is by importance.** Storage, then **Scan & clean junk**, then the plan and alerts,
  then help and analysis. About moved into the menu. Three small section titles separate the
  groups, so the long list reads as sections instead of one pile.
- **New — fill My plan from the operator's SMS, without the SMS permission.** The user copies the
  message and pastes it; `RechargeSmsParser` reads the operator, the data allowance, daily vs
  total, the validity days or date and the price. Nothing is saved until **Use these values** is
  tapped, and a message that states no plan (an OTP, a balance reminder) is refused rather than
  half-filled. Ten unit tests pin the shapes the owner receives and the figures that must not be
  guessed; "unlimited 5G" is shown but never turned into an unlimited total.
- **Fixed — a theme switch repaints immediately.** The palette is Compose snapshot state, and
  AppRoot keys its tree on the saved theme, so screens that observe no other state still rebuild.

### Live Guard 2.51 — the booster is a second pool (the 1.05 GB / 4.3 GB disagreement)

Owner question, 20 October 2026: *"Now new problem its counting correctly? I will share
screenshot see"* — My plan said 1.05 GB left of 6 GB while the Airtel app said 4.3 GB left.

Both numbers were right about different pools. Android measured 4.95 GB in the pack window; of
that, 3.25 GB fell inside the 3 GB booster's three days (17–19 Oct). Airtel's app shows only the
base pack once the booster is spent, so it reported 1.7 GB used / 4.3 GB left.

- **Fixed — bytes measured inside the booster's own date range are charged to the booster.** With
  the owner's numbers Live Guard now shows 1.70 GB used and 4.3 GB left of 6 GB, and says
  *"3.25 GB of the measured data was used during the booster's days, so it is not counted against
  this pack."* While a booster is running its bytes stay inside the combined allowance, which is
  also what the operator shows at that time.
- `PlanPolicy.usageAgainstAllowance` is the single rule; two tests pin the owner's exact numbers.
- **Fixed — one rounding rule.** My plan printed "1.1 GB left" while the notification printed
  "1.05 GB" for the same pack; both now use `formatBytesSafe`.
- **New — Valid till.** The date the operator app prints ("Valid Till 10 Dec 2026"). Typing it
  derives the day count, which is how the 84-vs-77 slip on the ₹489 pack cannot happen again:
  25 Sep → 10 Dec is 77 days, not 84.
- **Workflow — only changed apps are published.** The four-app batch used to bump every version
  together, so a Live Guard fix pushed a meaningless update onto PulseEQ and Vocal Remover. The
  publish step now filters to versions whose release does not exist yet, skips the rest, and
  exits cleanly when there is nothing new.

### Live Guard 2.51 — the pack ends when the operator says, and a booster has dates

Owner request, 20 October 2026: *"some provider plan expire exact time of recharge see jio, if we
recharge today 5 pm the plan will expire same after expiry date 5pm, some not like airtel so get
time input also do research and implement best one"* — and, from the same message, the booster
that was "expired yesterday but i forget to turn off".

**What the research says** (kept as comments in `PlanPolicy` so it cannot drift):

| Operator | When the pack really ends |
|---|---|
| Jio | Counts from the recharge moment: 63 days recharged at 5:00 pm ends at 5:00 pm on the last day; a "1 day" data pack is 24 hours, not "until midnight". |
| Airtel | At midnight — its published terms say *"All validities expire at midnight unless otherwise specified"*, so a 1-day pack bought at 11:50 pm dies nine minutes later. |
| Vi / BSNL | Same as Airtel. |

- **New — a recharge time in My plan.** One button opens a small dialog: type `5:00`, pick am/pm,
  done. The time is shown in twelve-hour form everywhere (the app never displays a 24-hour clock).
- **New — the operator, and how it ends the pack.** Four chips (Jio, Airtel, Vi, BSNL) set the
  rule automatically, and the rule can be overridden: *Same time as recharge* or *End of the last
  day*. The screen says which one is in force and why.
- **The summary is exact.** "Ends 2026-12-10, 5:00 pm · Ends today" appears in My plan, and the
  Mobile screen's My plan card now carries the same ending instead of a bare date. The countdown
  is minute-accurate: a pack that dies at 5:00 pm today no longer pretends the day is intact.
- **Unknown operator → the earlier ending.** If no operator is chosen the app assumes the
  recharge time. Warning a few hours early is harmless; warning after the SIM has stopped working
  is not. With no time at all the app keeps the whole last day rather than inventing an hour.
- **New — booster first and last day.** Set both (or use the *Started today* / *Ends today* chips).
  A booster whose last day has passed **stops adding to the allowance even when its switch is
  still on** — the owner's "9.0 GB" was a 6 GB pack plus a forgotten 3 GB booster, so the plan now
  reports 6 GB again and the card says the booster ended on that date. A booster that has not
  started yet does not count either.
- The mirrored pack limit is now repaired in both directions (up when a booster is added, down
  when it expires), but only while the mirror still holds a value this store wrote — a quota set
  by hand is never overwritten.
- Seven new unit tests cover the Jio/Airtel arithmetic, the unknown-operator default, the typed
  time formats, and the expired/not-yet-started booster.

### Release batch 2.50 / 1.13 / 1.7 / 0.1.13 — published 20 October 2026

The four-app batch publishes Live Guard, Ramesh Radio, PulseEQ and RP Vocal Remover Studio
together and refuses to reuse an existing tag, so all four versions move even though only two
apps changed:

| App | Version / code | Change |
|---|---:|---|
| Live Guard (CleanSweep) | 2.50 / 55 | nearby cell towers, one pack number everywhere |
| Ramesh Radio | 1.13 / 13 | last station on launch, compact search row |
| PulseEQ | 1.7 / 8 | no functional change; version raised for the batch |
| RP Vocal Remover Studio | 0.1.13 / 14 | no functional change; version raised for the batch |

Publication: [Build APK run 39355649275](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39355649275).
2.50 adds `ACCESS_COARSE_LOCATION`, so the owner's 12 October 2026 rule required a recorded
physical-device install first: he installed `CleanSweep-v2.50.apk`
(`b4c183c8…6176`) over 2.49 with Play Protect on, Play Protect reported "This app looks safe",
the installer completed the update, and the nearby-cell list then showed four cells with
PCI/TAC/dBm. The published APK carries that same digest, so the released bytes are the installed
ones ([`docs/live-guard-2.50-device-evidence.md`](docs/live-guard-2.50-device-evidence.md)). One
phone only: no second device was tested and the Play Store bundle was not installed anywhere.
Published sizes and digests: Live Guard 13,740,236 / `b4c183c8…6176`; Ramesh Radio 14,526,813 /
`d763d585…92d1`; PulseEQ 11,567,368 / `a75c411d…1c93`; Vocal Remover 63,745,096 / `8f597a7f…e8b9`.

### Live Guard 2.50 — nearby cell towers, and one pack number everywhere (published)

Owner request, 20 October 2026: the Mobile screen said *"No cell tower details: Android only
shares them with Location allowed"* and offered no way to fix it.

- **New — the nearby-cell list actually works.** Android refuses `CellInfo` (the serving cell
  and its neighbours, with PCI/TAC and dBm) to any app without **Precise** location, on every
  API level. `ACCESS_FINE_LOCATION` was declared with `maxSdkVersion="32"`, so from Android 13
  the permission could never be granted at all — that is why the list stayed empty on the
  owner's phone. It is now declared for every version, `ACCESS_COARSE_LOCATION` is declared
  beside it (Android 12+ ignores a request for Precise on its own), and the Mobile screen has a
  **Nearby cell towers** card with its own *Allow location and rescan* button.
- The card says what is and is not happening: location is read only while the Mobile screen
  builds a reading, never in the background, and nothing is uploaded. If the user chose
  *Approximate*, the card says that is not enough for tower ids and points at the app settings.
- The list is sorted the way "nearby" reads: the serving cell first, then the strongest
  neighbours, up to 16. An empty list with location allowed is reported as the phone's or
  carrier's own limit, not as a missing permission.
- The Wi-Fi screen no longer asks for location on Android 13+ (Nearby-devices is enough
  there); the Phone permission button asks for Phone only, so each prompt has one reason.
- **Published only after a recorded device install.** `ACCESS_COARSE_LOCATION` is a dangerous
  permission 2.49 did not ask for, so the release gate required a physical-device record:
  `docs/live-guard-2.50-device-evidence.md` holds the owner's install of the exact APK
  (`b4c183c8…6176`, run 39353706282), including what it does not prove.

### Live Guard — one pack number everywhere (shipped in 2.50)

Owner-reported from the phone on 19 October 2026: My plan said **3.5 GB left of 7.5 GB**
while the Live Guard notification and pill said **488 MB left of 4.5 GB** for the same
recharge, and the 4G/5G card said **3.53 GB left** next to a **488 MB** total remainder.

- **Fixed — the booster is now part of the quota every screen uses.** `PlanStore.save`
  mirrored only `plan.totalMb` to the older screens, while My plan's Today card used
  `PlanPolicy.effectiveTotalMb` (base + booster on a total-only plan). The mirror now stores
  the effective total, so My plan, the ongoing card, the floating pill, the widget and the
  insights screen divide by the same amount. `PlanStore.ensureMirror` repairs the value the
  first 2.49 build wrote, and only while that mirror still equals the old base value, so a
  pack limit the owner re-synced by hand is never overwritten.
- **Fixed — the 4G/5G card and watch no longer show two "left" figures.** The split counters
  start when sampling starts, so subtracting them from the whole pack ignored everything
  used before that and contradicted the measured pack line. The card and the ongoing watch
  now show `4G … used · 5G … used` (plus `5G Unlimited` when that policy is on); the pack
  remainder stays in Live Guard / My plan, where it is measured.
- **Fixed — an unrelated My plan edit can no longer undo a manual reset.** `PlanStore.save`
  compared the start date with the tracker's window, so after a reset any later booster or
  mode change moved the window back and silently re-counted the old usage. It now compares
  with the start date the plan itself last saved.
- The older Home **Set Pack Size** dialog writes through `PlanStore` when a plan exists, so
  it cannot leave My plan on a different total.
- The Live Guard guide now explains My plan and the pill colours in Tamil and English: below
  75% used is normal, 75–90% is amber, 90% and above is red and flashing, and that warning
  follows the number the user entered, not a carrier message.
- Version name/code are unchanged in this source tree (`2.49` / `54`); a release that
  changes the APK bytes still needs its own version bump and device test.

### Ramesh Radio 1.13 — last station on launch, compact search row (published)

Owner request, 20 October 2026.

- **New — opening the app starts the station you played last.** The resume happens once per
  app process, only when nothing is already queued or playing, so a widget or notification
  session is never restarted (and never paused by a duplicate play). **More** has a switch,
  *Start the last station when the app opens*, saved in the app's own preferences and ON by
  default. The "Continue listening" card and `resumeLast()` behave as before.
- **Fixed — the search row is one line tall again.** The station-list action
  ("நிலையப்பட்டியல்") was a labelled chip inside the text field, so it took roughly half the
  width and the Tamil hint wrapped onto three lines, doubling the field's height. It is now a
  compact icon square beside a full-width field, with the hint pinned to a single ellipsised
  line; the same action still opens the live directory, and the section row keeps its
  "Live directory" chip.
- The Radio guide explains both in Tamil and English.

### Guide in every app (Tamil + English)

- **New — the same compact guide in each app.** Before this, only Live Guard and Secret Message
  had help text, and Oor Arivippu only had folded "Details" notes; Ramesh Radio, PulseEQ and
  RP Vocal Remover Studio had none at all. Every app's About screen now opens a guide written
  for that app, in Tamil and English, as short titles that open when tapped — the owner's
  "click and expand" shape. The text lives in one file,
  `shared/src/main/java/com/universalrp/updates/AppGuides.kt`, so a step that changes on a phone
  is corrected once for all five legacy-batch apps; the screen itself is
  `GuideScreen.kt` in the same package. Secret Message keeps its own longer 1.1.0 text in its
  own build (it is a separate Gradle project) and now uses the same tap-to-open list.
- The guide never promises what the app does not do: PulseEQ states plainly that only some
  phones let one app tune other apps' sound, the radio says a live stream cannot be dragged
  forward, Vocal Remover says the seek bar is not there yet, and Secret Message repeats that
  it is not independently security-reviewed.

### Release train v2026.10.19 — guide in every app, published

The guide reached all six apps, but four of them were still carrying the version number that was
already on the release page, so nothing could be published: the batch workflow refuses to reuse a
version for changed APK bytes. This train gives every changed app a new number and its own release
notes.

- **PulseEQ 1.6 (code 7)** — the guide on About; no audio-processing change.
- **RP Vocal Remover Studio 0.1.12 (code 13)** — the guide on About; no processing change.
- **Oor Arivippu 1.1.1 (code 6)** — the guide in its About dialog; voice behaviour unchanged.
- **Secret Message 1.1.1 (code 3)** — the guide, and the narrow-screen layout fix it needed.
- **Ramesh Radio 1.12 (code 12)** and **Live Guard 2.49 (code 54)** were already new versions.
- Release notes for all six live in `releases/` (and `secretmessage/releases/`), in English and
  Tamil, and the Live Guard note states plainly that its exact bytes were not installed on a
  phone during this run.

### Live Guard 2.49 — My plan

- **New — one screen for the whole recharge.** "What is my plan?" used to be answered in three
  places (a pack-size dialog, a daily chip row, a start/expiry screen), and none of them could
  express what the operators actually sell. **Mobile → My plan** now asks the questions in the
  order a person thinks:
  1. *What does this recharge give?* — **No data** (voice only), **Daily** (GB every day) or
     **Total** (whole pack).
  2. *How much?* — preset chips plus **Custom …** everywhere, and the custom box accepts **GB or
     MB** (0.75 GB, 500 MB, 1.2 GB). A typed "1.5 GB" is understood even when MB is selected.
  3. *How long?* — start date and a number of days (28 / 84 / 365 as shortcuts), with the last
     day shown and a warning when the pack has ended.
  4. *Is there a booster?* — on/off, any amount in GB or MB, and **first / after** the daily
     data. The phone cannot see which order the carrier applied, so the app follows the order
     the user states, and says so.
  5. *Is 5G free?* — Auto / On / Off, with the reason in plain words.
- **The arithmetic is a pure policy with tests.** `PlanPolicy` (new) does the amounts, the
  inclusive expiry, the days left and the booster share; `PlanPolicyTest` covers 13 cases
  (1536 MB from "1.5 GB", rejection of 0 / negative / typo'd / absurd values, a booster that is
  spent first versus after the daily allowance, an unlimited total, a voice-only plan).
  `PlanStore` is the only storage, and it mirrors the older keys so the summary card, the widget
  and the insights screen cannot disagree.
- **Fixed — the 4G / 5G Auto / On / Off buttons were unreadable.** All three looked identical on
  the dark theme because only the font weight changed. The chosen one is now filled, outlined and
  marked with a tick.
- **Fixed — the split counters no longer look wrong.** "4G 0.89 MB used" next to "Mobile data
  today 395 MB" was confusing, because the split can only begin when sampling begins. The card
  now says **"Counted since 4:28 PM — earlier usage today is in the mobile total above."**
- Nothing on the new screen resets a counter, and the footer still says the carrier's billing is
  invisible to the phone: this follows what the user enters, it is not a carrier balance.

### Live Guard 2.48

- **New — a daily 4G allowance that looks after itself.** Indian prepaid plans sell data by
  the day (1.5 GB, 2 GB, 3 GB), but the app could only track a whole recharge. Mobile → *Daily 4G
  limit* now offers those three sizes plus **Off**; the card shows how much is left **today**
  with a progress bar that turns red near the end. Nothing is stored per day: "today" is
  already measured from local midnight, so the count returns to zero every morning by
  construction — no reset button, no midnight job that can be missed, no drift after a
  reboot or a time-zone change.
- **New — nothing is spoken while you are on a call.** A call — ringing, dialling, talking or
  a screened call — now outranks every other voice gate, including a manual test. The check
  is made at the instant of speaking (no listener, so no stale flag can either talk over a
  call or silence the app afterwards): `AudioManager` mode covers in-call, VoIP and ringing,
  and `TelephonyManager` call state covers phones that keep the audio mode at normal until
  pickup. The voice screen reports "Blocked: phone call in progress" so the reason is visible.
  Oor Arivippu already queued its announcements until the call ended; Ramesh Radio, PulseEQ,
  Vocal Remover Studio and Secret Message have no speech path at all, so Live Guard and Oor
  Arivippu are now the complete set.
- Release tooling: `verify_cleaner_next_update_source.py` pins 2.48 / code 53, and the
  prepared-test count is 368 across 42 suites in `verify_cleaner_regressions.py`.

### Ramesh Radio 1.12

- **Fix — crash when opening the live station list (நேரடி நிலையப் பட்டியல்).** The directory
  can return the same stream URL twice (relays, the same station under two names). The list
  used the URL as its Compose key, and a duplicate key throws
  `IllegalArgumentException: Key <url> was already used`, which closed the app. That is why
  it only happened *sometimes*: it depended on the answer the directory happened to send.
  `DirectoryClient` now de-duplicates by URL, the visible list is de-duplicated too, and the
  directory list key is `url + name` so a future duplicate cannot take the app down again.
- **New — draggable seek bar in Now Playing.** Recorded audio (local files) seeks anywhere in
  the file; live radio shows a LIVE pill and moves only inside the buffer, because a live
  stream has no "forward".
- About now lists **all six apps** from one shared list (`SisterApps`) — the old hard-coded
  four pointed at the `InternetRadio` repository and left out Oor Arivippu and Secret Message.

### Live Guard 2.47

- **New — 4G and 5G counted separately.** Android keeps one mobile byte counter, so the app
  samples it every 3 seconds and files each delta under the radio that was active. A new
  `RadioWatchService` (foreground, `dataSync`, started only when the feature is on) does this
  and sends the ongoing notification "4G x left · 5G Unlimited".
- **New — 4G ⇄ 5G announcements**, Tamil and English, with their own switch and a 20-second
  minimum gap so a flapping modem cannot narrate every hop. Wi-Fi ⇄ mobile stays a separate
  switch.
- **New — in-app volume slider** for everything the app speaks (0–100 %), applied per
  utterance with `KEY_PARAM_VOLUME`; the phone's own volume is never changed. The old "Louder
  voice" switch still works and is used as the default when the slider has never been moved.
- **New — 5G-unlimited switch (Auto / On / Off)** with the operator's real terms: Jio needs
  ₹349+ **and** 2 GB/day; Airtel needs an eligible ₹349+ pack, the one-time claim in the
  Airtel Thanks app, and is capped at 300 GB per 28-day cycle. The card shows the reason.
- New permission: `FOREGROUND_SERVICE_DATA_SYNC` (Android 14+ requires the service type to be
  declared). `READ_PHONE_STATE` was already granted.
- About now lists all six apps from the shared `SisterApps` list.

### All apps

- One shared list of the six apps (`shared/.../SisterApps.kt`). Oor Arivippu and Secret
  Message already showed six; Live Guard, Ramesh Radio, PulseEQ and Vocal Remover showed
  four with stale `InternetRadio` links.

## Oor Arivippu 1.0.2 — 16 October 2026

- Place and district announcements speak only the place names. The repeated filler is gone: English no longer says “Entering”, and Tamil no longer says “தற்போது … ஊருக்குள் வந்துள்ளீர்கள்” or “… பகுதிக்கு வந்துள்ளீர்கள்” (for example “Alangudi.” / “ஆலங்குடி.”, and “Pudukkottai district.” / “புதுக்கோட்டை மாவட்டம்.”). The Tamil next-area form with “அடுத்த பகுதி” is unchanged, as are announcement timing, offline suppression and reminders, Plus Code filtering and the voice choices. No permissions changed. See [`releases/oor-arivippu-v1.0.2.md`](releases/oor-arivippu-v1.0.2.md).
- Published by standalone [GitHub Actions run 38840264469](https://github.com/universalrp2003/InternetRadio/actions/runs/38840264469) from commit `50bd12b2a2b205d5adfce7bb70b47df23b2ccc16`, after the Oor test workflow passed on the identical app source in [run 38840000191](https://github.com/universalrp2003/InternetRadio/actions/runs/38840000191). The workflow and a separate public-API check confirmed that both repositories serve the same stable APK (`Oor-Arivippu-v1.0.2.apk`, 12,195,401 bytes, SHA-256 `bffdf37f525becc3a631c83988e56ca9881e620b76fd2e60bd7ce5b31efdd78b`) at canonical release and download URLs. The 1.0.0 and 1.0.1 releases and assets are unchanged.
- At the owner's request, 1.0.2 was published without a device test; no build of the 1.0.2 source has been installed on a phone.

## Oor Arivippu 1.0.1 — 16 October 2026

- Oor Arivippu filters Plus Codes and coordinate-only labels, compares normalized place names before speaking, prefers named landmarks such as hospitals/bus stands, and offers up to four Android TTS voices per language where available. Network voices are identified; offline reminders continue to use a local voice or beep. No permissions changed. See [`releases/oor-arivippu-v1.0.1.md`](releases/oor-arivippu-v1.0.1.md).
- Published by standalone [GitHub Actions run 38826899278](https://github.com/universalrp2003/InternetRadio/actions/runs/38826899278) from commit `6f14f65c7cb54ab48c1a3460bab73fb75178951c`, after the Oor test workflow passed on the identical app source in [run 38826564762](https://github.com/universalrp2003/InternetRadio/actions/runs/38826564762). The workflow and a separate public-API check confirmed that both repositories serve the same stable APK (`Oor-Arivippu-v1.0.1.apk`, 12,195,397 bytes, SHA-256 `ec10c7369807748c9a5608f1a5c6a37eff5f8e1f7433cc16e984c75d8958457d`) at canonical release and download URLs. The 1.0.0 releases and assets are unchanged.
- The owner device-tested the debug APK from [run 38776902130](https://github.com/universalrp2003/InternetRadio/actions/runs/38776902130), built from the same app source before the version was raised, and authorized this release. That build reported 1.0.0. After publication, the owner also installed the debug APK of the exact 1.0.1 source from Oor test [run 38826564762](https://github.com/universalrp2003/InternetRadio/actions/runs/38826564762); it reported 1.0.1 (3), passed Play Protect's “This app looks safe” check and showed no newer release, and the owner reports it works. Both test builds were debug-signed; the exact 1.0.1 stable bytes were not device-tested.

## Release-train snapshot — 19 October 2026

All six apps were published on 19 October 2026 from the release-train source. The four-app batch
was built and published by Build APK [run 39272003076](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39272003076),
Oor Arivippu 1.1.1 by its standalone [run 39268547086](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39268547086),
and Secret Message 1.1.1 by [run 39268577963](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/39268577963).
Each publisher re-read its own public release and verified the asset name, size and SHA-256 after promotion.

| App | Version | Release notes | RP-Android-Apps | InternetRadio fallback |
|---|---:|---|---|---|
| Live Guard (CleanSweep) | 2.49 / code 54 | [`releases/live-guard-v2.49.md`](releases/live-guard-v2.49.md) | [live-guard-v2.49](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/live-guard-v2.49) | — (not mirrored; 2.46 remains) |
| Ramesh Radio | 1.12 / code 12 | [`releases/ramesh-radio-v1.12.md`](releases/ramesh-radio-v1.12.md) | [ramesh-radio-v1.12](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/ramesh-radio-v1.12) | — (not mirrored; 1.11 remains) |
| PulseEQ | 1.6 / code 7 | [`releases/pulseeq-v1.6.md`](releases/pulseeq-v1.6.md) | [pulseeq-v1.6](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/pulseeq-v1.6) | — (not mirrored; 1.5 remains) |
| RP Vocal Remover Studio | 0.1.12 / code 13 | [`releases/rp-vocal-remover-studio-v0.1.12.md`](releases/rp-vocal-remover-studio-v0.1.12.md) | [rp-vocal-remover-studio-v0.1.12](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-vocal-remover-studio-v0.1.12) | — (not mirrored; 0.1.11 remains) |
| Oor Arivippu | 1.1.1 / code 6 | [`releases/oor-arivippu-v1.1.1.md`](releases/oor-arivippu-v1.1.1.md) | [oor-arivippu-v1.1.1](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/oor-arivippu-v1.1.1) | — (not mirrored; 1.1.0 and older remain) |
| Secret Message | 1.1.1 / code 3 | [`secretmessage/releases/secret-message-v1.1.1.md`](secretmessage/releases/secret-message-v1.1.1.md) | [secret-message-v1.1.1](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/secret-message-v1.1.1) | — (not mirrored; 1.1.0 and 1.0.0 remain) |

The owner reports that he downloaded and installed all six updates on his phone and that they are
working. That is an owner report from the published release pages: it does not hash-match the
installed bytes to the published digests, and it is not Play Protect approval. The Live Guard 2.49
permission-delta gate found no newly added dangerous runtime permission, so no new physical-device
evidence record was required for publication.

## Published releases — 16 October 2026 snapshot

| App | Version | Release notes | RP-Android-Apps | InternetRadio fallback |
|---|---:|---|---|---|
| Oor Arivippu | 1.0.2 / code 4 | [`releases/oor-arivippu-v1.0.2.md`](releases/oor-arivippu-v1.0.2.md) | [oor-arivippu-v1.0.2](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/oor-arivippu-v1.0.2) | [oor-arivippu-v1.0.2](https://github.com/universalrp2003/InternetRadio/releases/tag/oor-arivippu-v1.0.2) |
| Live Guard (CleanSweep) | 2.46 / code 51 | [`releases/live-guard-v2.46.md`](releases/live-guard-v2.46.md) | [live-guard-v2.46](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/live-guard-v2.46) | [live-guard-v2.46](https://github.com/universalrp2003/InternetRadio/releases/tag/live-guard-v2.46) |
| Ramesh Radio | 1.11 / code 11 | [`releases/ramesh-radio-v1.11.md`](releases/ramesh-radio-v1.11.md) | [ramesh-radio-v1.11](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/ramesh-radio-v1.11) | [ramesh-radio-v1.11](https://github.com/universalrp2003/InternetRadio/releases/tag/ramesh-radio-v1.11) |
| PulseEQ | 1.5 / code 6 | [`releases/pulseeq-v1.5.md`](releases/pulseeq-v1.5.md) | [pulseeq-v1.5](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/pulseeq-v1.5) | [pulseeq-v1.5](https://github.com/universalrp2003/InternetRadio/releases/tag/pulseeq-v1.5) |
| RP Vocal Remover Studio | 0.1.11 / code 12 | [`releases/rp-vocal-remover-studio-v0.1.11.md`](releases/rp-vocal-remover-studio-v0.1.11.md) | [rp-vocal-remover-studio-v0.1.11](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-vocal-remover-studio-v0.1.11) | [rp-vocal-remover-studio-v0.1.11](https://github.com/universalrp2003/InternetRadio/releases/tag/rp-vocal-remover-studio-v0.1.11) |

GitHub Actions [run 38521705254](https://github.com/universalrp2003/InternetRadio/actions/runs/38521705254) passed the four-app build, unit/regression tests, APK and signature checks, and dual-repository publication. Both repositories now serve the four stable APKs. A live public-API check confirmed the destination releases are non-draft/non-prerelease, use canonical release and download URLs, are newer than the bridge versions, and have exactly matching asset sizes and SHA-256 values on both repositories. Owner-provided phone screenshots show update-available notices for all four bridge versions, confirming device-side metadata discovery. They do not show a completed download/install of these exact bytes or identify the supplying repository. The updater source order and selection logic prefer `RP-Android-Apps`. See [`docs/published-release-digests.md`](docs/published-release-digests.md). The build-only hashes in [`docs/candidate-build-digests.md`](docs/candidate-build-digests.md) are from a different run and must not be treated as the published asset digests.

Oor Arivippu's first stable release, 1.0.0 / code 2 ([`releases/oor-arivippu-v1.0.0.md`](releases/oor-arivippu-v1.0.0.md)), was then published separately, outside that four-app batch, by standalone [GitHub Actions run 38748688974](https://github.com/universalrp2003/InternetRadio/actions/runs/38748688974). The public API confirmed that both repositories serve the same stable APK (`Oor-Arivippu-v1.0.0.apk`, 12,179,013 bytes, SHA-256 `b438e0dbe76c0de975a4ce35bf126b8825cd5af0976fe3db93a11ae8b6f6794d`) at canonical release and download URLs. The owner reports successful two-device testing and that the app is working. Supplied screenshots show the v1.0.0 (code 2) package and the app running at v1.0.0, but do not provide the APK SHA-256 or link the installed bytes to the published digest.

## Previous stable bridge releases — 14 October 2026

| App | Version | Release notes | GitHub Release |
|---|---:|---|---|
| Live Guard (CleanSweep) | 2.45 / code 50 | [`releases/live-guard-v2.45.md`](releases/live-guard-v2.45.md) | [live-guard-v2.45](https://github.com/universalrp2003/InternetRadio/releases/tag/live-guard-v2.45) |
| Ramesh Radio | 1.10 / code 10 | [`releases/ramesh-radio-v1.10.md`](releases/ramesh-radio-v1.10.md) | [ramesh-radio-v1.10](https://github.com/universalrp2003/InternetRadio/releases/tag/ramesh-radio-v1.10) |
| PulseEQ | 1.4 / code 5 | [`releases/pulseeq-v1.4.md`](releases/pulseeq-v1.4.md) | [pulseeq-v1.4](https://github.com/universalrp2003/InternetRadio/releases/tag/pulseeq-v1.4) |
| RP Vocal Remover Studio | 0.1.10 / code 11 | [`releases/rp-vocal-remover-studio-v0.1.10.md`](releases/rp-vocal-remover-studio-v0.1.10.md) | [rp-vocal-remover-studio-v0.1.10](https://github.com/universalrp2003/InternetRadio/releases/tag/rp-vocal-remover-studio-v0.1.10) |

Publication run **38501139771** built and verified the four bridge APKs and published them on the old `InternetRadio` endpoint so existing installations could discover an increasing-version update. Those earlier release pages, tags and assets remain available and were not overwritten by the new batch.

The Live Guard permission-delta check for 2.45 found no newly added dangerous permission, so no physical-device evidence record was required. The exact CI-generated bridge APK bytes were not installed on a phone during that publication; no exact-build device test is claimed. CI and release validation are not Play Protect approval or an all-device compatibility claim. On 14 October, the owner reported the bridge apps were working and manual update checks completed without errors. The subsequent 2.46 / 1.11 / 1.5 / 0.1.11 batch has now seeded `RP-Android-Apps`; API/source-selection verification is recorded above and in the migration ledger. On-device retrieval/installation of those latest exact bytes remains a separate grace-period check.

Full APK filenames, byte sizes and SHA-256 digests for the current and previous releases are in [`docs/published-release-digests.md`](docs/published-release-digests.md).

## Previous stable releases — 13 October 2026

| App | Version | Release notes | GitHub Release |
|---|---:|---|---|
| Live Guard (CleanSweep) | 2.44 / code 49 | [`releases/live-guard-v2.44.md`](releases/live-guard-v2.44.md) | [live-guard-v2.44](https://github.com/universalrp2003/InternetRadio/releases/tag/live-guard-v2.44) |
| Ramesh Radio | 1.9 / code 9 | [`releases/ramesh-radio-v1.9.md`](releases/ramesh-radio-v1.9.md) | [ramesh-radio-v1.9](https://github.com/universalrp2003/InternetRadio/releases/tag/ramesh-radio-v1.9) |
| PulseEQ | 1.3 / code 4 | [`releases/pulseeq-v1.3.md`](releases/pulseeq-v1.3.md) | [pulseeq-v1.3](https://github.com/universalrp2003/InternetRadio/releases/tag/pulseeq-v1.3) |
| RP Vocal Remover Studio | 0.1.9 / code 10 | [`releases/rp-vocal-remover-studio-v0.1.9.md`](releases/rp-vocal-remover-studio-v0.1.9.md) | [rp-vocal-remover-studio-v0.1.9](https://github.com/universalrp2003/InternetRadio/releases/tag/rp-vocal-remover-studio-v0.1.9) |

CI publication run **38380663566** built and verified those releases, including CleanSweep regression tests, package/version/signature checks and public-asset size/SHA-256 verification. The Live Guard permission-delta check found no newly added dangerous permission relative to 2.43. The exact Live Guard CI release APK was not installed during that run; CI is not a phone test or Play Protect approval. The owner separately reported installing all four then-current apps and that they worked on their phone on 13 October 2026; that report is not an all-device compatibility claim. Their release pages, tags, APK assets and original SHA-256 records remain unchanged as historical releases.

## Recent Live Guard history

- **2.44 / code 49:** added update verification, safer APK hand-off and contributor/release links. The permission-delta gate found no new dangerous permission relative to 2.43. See [`releases/live-guard-v2.44.md`](releases/live-guard-v2.44.md).
- **2.43 / code 48:** corrected charging measurements so unsupported zero current is unavailable rather than a false zero-watt reading. See [`releases/v2026.10.12-3.md`](releases/v2026.10.12-3.md).
- **2.42 / code 47:** device-health, voice-selection and monitoring refinements; associated device evidence and scope are linked from the release notes. See [`releases/v2026.10.12-2.md`](releases/v2026.10.12-2.md).
- **2.41 / code 46:** honest charging readings, a local 44 °C warning, and bounded AI output/provider checks. The temperature warning is not an automatic pause threshold. See [`releases/v2026.10.12-1.md`](releases/v2026.10.12-1.md).
- **2.40 / code 45:** removed notification/message-reading capability from the app. See [`releases/v2026.10.11-4.md`](releases/v2026.10.11-4.md) and the [Play Protect installation record](docs/live-guard-play-protect-install-block.md).

Older release notes and device-test records remain in `releases/` and `docs/` as historical records. They describe the scope and test process at the time of those versions and are not current feature or build instructions.

## Project scope

The current source, Gradle build and CI cover five active apps: Live Guard, Ramesh Radio, PulseEQ, RP Vocal Remover Studio and Oor Arivippu. The existing four-app batch workflow remains separate from Oor Arivippu's standalone release workflow; store-art preparation currently covers the three apps with store metadata. Releases for retired modules are preserved on GitHub as history and are not part of current builds or future release batches. The repository slug stays unchanged until the staged updater migration is complete; see [`docs/repository-migration.md`](docs/repository-migration.md).
