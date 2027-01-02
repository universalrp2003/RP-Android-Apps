# RP Astrology (ஆர்.பி. ஜோதிடம்)

Offline Krishnamurti Paddhati (KP) / stellar astrology for Android 8.0+,
built for accuracy first: every number the app prints is verified against
reference charts before it is shown.

- **100% offline.** No permissions at all (no INTERNET, no location) —
  birth details are typed, picked from the built-in place atlas, pasted,
  or shared in from Google Maps.
- **Bilingual.** Tamil-first with an instant English toggle (persisted).
- **Status:** 0.8.22 / code 49 (Phase 15: Famous Charts, wedding-date finder, profile edit). Previous: 0.8.20 / code 47, published 31 December 2026 as a signed
  release (`RP-Astrology-v0.8.20.apk`, 12,304,062 bytes, SHA-256
  `9b937774…de57097`). Phase 14 (0.8.20) is in: a Moon readout polish with
  the Tamil short prefix and ஒளி label, an offline procedural Sky Soundscape
  (off by default, 🔊 toggle), gold conjunction arcs and eclipse-node
  proximity, and a Panchangam Pulse in the Date, Time and Place sheet.
  Previous release: 0.8.19 / code 46. Phases 1–12 are
  in (engine, multi-school tables, offline atlas, saved profiles, Maps
  coordinate paste/share, nine-tab layout, live Ruling Planets, transit
  cuspal links, the bilingual prediction engine, the offline KP Brain, the
  5-Gate Multi-System Convergence architecture, the 0.8.16 work —
  passed-event-first BTR ranking, the 5-Gate confidence fusion that caps and
  explains the answer percentage, and the rebuilt 3D Live Sky camera with the
  dynamic atmosphere and procedural clouds — and the 0.8.17 work: the single
  Compose Date/Time/Place sheet that replaced the platform date and time
  dialogs that crashed, and the home screen rebuilt around the sky with the
  dome centred in the band the header and dock leave free — and the 0.8.18
  readability pass: explicit dark-surface colours for every field, place row
  and button in the sky sheet, coral/amber warning text on dark cards, one
  row per place in the picker with its search results under the search box,
  and the short `பிறந்த நேர திருத்தம் (BTR)` tab header). The published
  0.8.18 bytes passed CI unit tests, release lint, the signed build,
  badging/signer verification and the Android 15 emulator engine test; they
  were not installed on a phone. The horary screen was
  dropped by the owner (its 1-249 engine stays in the codebase).

## Desktop 0.8.27 — Windows and Linux x64

The self-contained Desktop packages bundle a JRE, so no separate Java installation is required.
The Android release and its update catalogs are unchanged.

- [Windows installer (MSI)](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-desktop-v0.8.27/RP-Astrology-Desktop-0.8.27-windows-x64.msi)
- [Windows portable bundle (ZIP)](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-desktop-v0.8.27/RP-Astrology-Desktop-0.8.27-windows-x64.zip)
- [Linux installer (DEB)](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-desktop-v0.8.27/RP-Astrology-Desktop-0.8.27-linux-x64.deb)
- [Linux portable bundle (TAR.GZ)](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-desktop-v0.8.27/RP-Astrology-Desktop-0.8.27-linux-x64.tar.gz)
- [SHA-256 manifest](https://github.com/universalrp2003/RP-Android-Apps/releases/download/rp-astrology-desktop-v0.8.27/SHA256SUMS.txt) · [Bilingual release notes](https://github.com/universalrp2003/RP-Android-Apps/releases/tag/rp-astrology-desktop-v0.8.27)

The open-source Windows installer is unsigned. Verify its digest before using SmartScreen’s
**More info → Run anyway** option.

## How the accuracy is guaranteed

Phase 0 (done before any UI) compiled the official Swiss Ephemeris C
library on a host machine and compared it with five reference charts
(KP Stellar printouts: Rathinam 1957, Ramesh Prathap 1981, Sasikala 1985,
Iniyaneya 2009, Sarvinyā 2015):

- **Ayanamsa (KP New):** the values printed in those charts are *not*
  Swiss Ephemeris' built-in VP291 (≈49″ higher) or KP Old (≈23″ lower).
  A straight line fitted through the five printed values reproduces all
  of them to ≤0.3 arc-seconds over 58 years, and is implemented in
  `engine/Ayanamsa.kt`:
  `23.76657693° + 3.8219002102e-5 °/day × (JD − 2451545)`.
- **Cusps & ascendant:** Swiss Ephemeris Placidus tropical cusps minus
  that ayanamsa match the printouts to ≤1 arc-second (all 12 cusps on
  both fully-verified charts; ascendant ≤1″ on all five).
- **Planets:** geometric (true) positions from Swiss Ephemeris
  (JPL DE431 data files). The reference package evidently uses its own
  internal ephemeris, so individual planets can differ by up to ~35″
  (Sun, Ramesh chart). We keep the astronomically correct values and
  document the difference rather than imitate another package's error.
- **KP tables & dasha:** the sub-lord divisions (9 per nakshatra,
  243 over the zodiac) are generated mathematically (Vimshottari
  proportions) and unit-tested against the
  printouts' star/sub/sub-sub columns and dasha end dates (e.g. Ramesh:
  Sun–Moon ends 24-Oct-1981; Sasikala: Saturn–Ketu ends 29-Sep-1985).
  An on-device instrumented test re-checks the native engine on every
  candidate build.

## Architecture

```
rpastrology/app/
  src/main/cpp/          Swiss Ephemeris C (vendored, AGPL-3.0) + JNI bridge
  src/main/assets/ephe/  sepl_18.se1, semo_18.se1 (1800–2399)
  .../engine/            SwissEphBridge, ChartEngine, Ayanamsa, AstroMath,
                         CoordinateParser (Maps paste/share), ProfileStore
  .../kp/                Nakshatra, SubLordTable (243), HoraryTable (249),
                         Vimshottari, KpSignificatorEngine, KpAspectEngine,
                         PanchangamEngine, Vargas, names, PlaceAtlas,
                         RulingPlanets, BoundarySensitivityEngine,
                         FourStepEngine, TajakaVarshaphalaEngine, BnnEngine,
                         WesternTimingEngine, ConvergenceEngine
  .../ui/                Compose screens: birth input with atlas/Maps paste,
                         saved profiles, Live Ruling Planets (Now) card;
                         the nine-tab result screen; KP bhava wheel;
                         Phase-2/4 sections (panchangam, vargas, links,
                         transit, ruling planets, significators, aspects)
```

The native layer is deliberately thin and always tropical; the ayanamsa
and everything KP-specific is pure Kotlin, so the astrology logic is
regression-tested on the JVM without a device.

## Phase 2 (0.2.0): multi-school tables, aspects, panchangam, vargas

All table engines are pure Kotlin over the Phase-1 `ChartResult`, with
JVM tests (`Phase2EngineTest`) pinned to an independent Python oracle
built from the host-verified Ramesh/Sasikala positions:

- **KpSignificatorEngine** — classic ABCD(E) significators per house and
  per planet, A. Devaraj planet/cusp links with effective links and the
  `+ ^ # $ *` markers, K. Baskaran cusp/planet tables, the Nodes-Represent
  table (conjunction → aspect → star lord → sign lord; the opposite node
  never counts), 3-level Nadi significations, Punarphoo and
  retrograde-star-lord obstruction flags.
- **KpAspectEngine** — the ten KP aspects with the linear weight
  `maxWeight * (1 - orb/maxOrb)`; reproduces the spec's reference cells
  (Conj 1.49°→9.01, Conj 3.22°→7.85, Oppn 4.27°→7.15, Oppn 0°→10.00,
  Trin 2.19°→1.91, Sext 1.74°→2.13, Ssqu 0.49°→0.51) exactly; the printed
  Squr/Qcun cells read 2.00/0.93 from exact longitudes (they were
  computed from rounded display positions).
- **HoraryTable** — the classic 249 entries (243 sub-boundaries plus
  splits at 30/90/150/210/270/330°; 60/180/300° fall exactly on
  sub-lord edges). Screen dropped per owner decision; engine kept.
- **PanchangamEngine** — tithi/yoga/karana from Sun/Moon longitudes,
  weekday lord, hora, Rahu Kalam/Yamagandam/Gulikai windows, the
  Panchapakshi system (bird by birth star, yama + 30/36/48/18/12
  sub-periods, padupakshi resting days) and the Avkahada basics
  (varna/tatwa/nadi/gana by Moon sign/star).
- **Vargas** — D1–D144 sign mapping (Parashari rules; D30 trimsamsa by
  spans). Anchored on Jagannatha Hora's worked example (Saturn 21°55'
  Sagittarius → Leo D3, Gemini D4, Taurus D7, Libra D9, Cancer D10,
  Scorpio D16, Gemini D30, Cancer D60). The D40/D45/D81/D108/D144 seeds
  follow the same family patterns as the classical divisions and are
  flagged in code as pending verification against a reference chart.
- **Dasha UI** — the running chain now drills five levels
  (MD → bhukti → antara → sookshma → prana) with exact end dates.

Known tradition variants, flagged rather than hidden: the Panchapakshi
weekday ruling-bird table follows the IJSR journal exposition (some
lineages differ on the waning-Thursday cell); Avkahada yoni/vashya and
the Ghataka chakra are not yet implemented.

## Phase 3 (0.3.0): offline atlas, persistence, Maps coordinates, colours

- **Place atlas** (`kp/PlaceAtlas.kt`) — ~190 curated places (Tamil Nadu
  towns first, then India, Sri Lanka and world majors) with coordinates
  and IANA timezones; search in English or Tamil, quick chips, and
  nearest-place/timezone inference for arbitrary coordinates. Pallapatti
  and Dindigul keep their exact legacy coordinates.
- **Extended place list** (0.4.0 update, owner request): the bundled
  `assets/places_extended.tsv` (18,227 places from GeoNames, CC BY 4.0 —
  Indian places with population ≥ 2000 plus admin seats, world cities
  ≥ 50000) loads lazily in the background and merges into search and
  nearest-place results behind the curated list.
- **Plus Codes & Maps pickup**: full and short Open Location Codes are
  decoded (short codes resolve against the locality named in the shared
  text, e.g. `WQ6Q+84X Jaipur`); a place name in the shared text labels
  the spot. A "Select Place in Google Maps" button opens Maps so the
  user can long-press the exact birth spot and Share it back — the
  coordinates fill automatically even when numbers cannot be copied.
- **Google Maps coordinates** (`engine/CoordinateParser.kt`) — paste or
  share `10.7236858, 77.8915704`, a `geo:` URI, a Maps URL
  (`@lat,lon`, `?q=`, `?ll=`, `%2C`) or DMS text; the latitude/longitude
  boxes fill automatically and the nearest atlas place names the spot.
  Sharing from Maps (Share, then RP Astrology) lands on the same path via
  ACTION_SEND. Shortened goo.gl links cannot be resolved offline (no
  network permission by design): share the coordinates text instead.
- **Saved profiles** (`engine/ProfileStore.kt`) — named chart profiles
  (name, date/time, coordinates, place, timezone) on-device in
  `filesDir/profiles.json`: save, load, delete, share as text (with a
  maps link), and JSON backup export/import through the paste box.
  Language choice and last-used inputs persist in SharedPreferences.
- **Colours** — headings gold on a lighter band with an accent bar,
  labels pale blue / sky, values near-white, table headers gold on a
  band with zebra rows, input fields filled on surface-variant: the kind
  of text is readable at a glance.

## Phase 4 (0.3.0, part): nine tabs, Ruling Planets, transit links

- The result screen is now the spec's nine-tab layout (Details &
  Panchangam, Kundali, KP Bhava, Cuspal Links, Dasha, Transit Links,
  Significators, Aspects, Prediction). Prediction became the full
  Phase-5 engine in 0.4.0 (next section).
- **Live Ruling Planets (Now)** on the input screen and the birth
  **Ruling Planets** table (Lagna/Moon x sign/star/sub/sub-sub/sub-sub-sub
  lords + Day Lord, `kp/RulingPlanets.kt`), plus special points: Fortuna
  (Asc + Moon - Sun) and secondary-progressed Lagna/Moon (1 day = 1 year)
  at the current age.
- **Transit Cuspal Links** — live/custom transit planets mapped against
  the natal cusps (natal bhava occupied, star/sub lords, Devaraj
  effective links computed in the transit chart).
- Cuspal Links (Devaraj/Baskaran) and Significators (Classic/Nadi/Nodes)
  are separate tabs now, per spec section 4.3.

Still deferred: the full Settings screen (ayanamsa/node/house-system
options), the BTR stepping rectification loop, and the Ghataka chakra.
(Marriage matching and page-wise PDF sharing landed in Phase 6 below.)

## Phase 5 (0.4.0): bilingual prediction engine (பலன்)

- `kp/KpPredictionEngine.kt` implements the spec section 5 rules as
  auditable points/warnings per domain: Marriage (incl. the 1–12
  connection matrix and Punarphoo warning), Career & Business (10th
  70% + 7th 30%), Education (9th/4th), Health & Treatment (5th
  Sub-Lord treatment modality), Children (Jupiter karaka), Property &
  Vehicle (source influence, sale/loss cautions), Foreign (Rahu
  cross-check), Wealth, and Litigation.
- Scoring is the spec's 60% Sub-Lord / 25% Sub-Sub-Lord / 15% Star-Lord
  promise formula over classic A–D signified houses, with the natural
  benefic (+0.20) modifier. Every card explains itself: Akam star/sub
  outcome, negation intensity (Sub-Lord rel. to Star-Lord's house),
  9 Bhava Thodarbu readings, 3/11 protection, Vipareeta neutralisation
  for 6/8/12 cusps, retrograde Sub-Lord obstruction, destiny-override
  planet count, same-team SSL amplification, and karaka delivery flavour.
- **DBAS timing** header: the running Dasha–Bhukti–Antara chain, how
  many of its three levels signify each domain, and the next Antara
  window where all three align (transit alone never triggers).
- Verified against an independent Python oracle on the Ramesh fixture
  (`PredictionEngineTest`); scores: Marriage 57, Career 77, Education
  57, Health 100, Children 54, Property 90, Foreign 68, Wealth 100,
  Legal 100.

## Phase 6 (0.4.0 candidate update): reference methods & page-wise PDF

Owner-requested additions (2026-12-26), built into the same 0.4.0
candidate before approval:

- **Page-wise PDF share**: Share now exports the CURRENT page with its
  full details — Details/Panchangam, Kundali, Bhava cusps, Cuspal links,
  Dasha, Transit, Significators, Aspects, Prediction, and the five new
  pages below — instead of always the same default PDF. The header
  Share button and the per-page button both follow the selected tab.
- **Tarabalam** (`kp/Tarabalam.kt`) — live transit Moon star counted
  from the birth star (Janma…Atimitra with quality and meaning),
  mirroring the reference app's analysis tab.
- **Hora Chart** — the 24 horas from today's sunrise at the birth place
  (12 day + 12 night), current hora highlighted; engine in
  `PanchangamEngine.horas`.
- **Ashtakavarga** (`kp/AshtakavargaEngine.kt`) — Sarvashtakavarga grid
  plus the seven Bhinnashtakavargas (BPHS benefic tables; totals
  48/49/39/54/56/52/39, SAV 337 — pinned in `TraditionalEngineTest`).
- **Shadbala + Bhava Bala** (`kp/ShadbalaEngine.kt`) — simplified BPHS
  sixfold strength per graha (Uchcha, Saptavarga, Kendradi, Drekkana,
  Oja-Yugma, Dig, Kala, Cheshta; max 315 virupas) with bars, plus
  per-bhava strength bars. Nishta/Drik follow other schools and are
  labelled as such in the UI.
- **Porutham** (`kp/PoruthamEngine.kt`) — the Tamil ten-porutham match
  (Dina, Gana, Mahendra, Stree Deergha, Yoni, Rasi, Rasi Athipathi,
  Vashya, Rajju, Vedha) with Rajju/Vedha as separate gates. Partner is
  picked by star & Moon sign or taken from a saved profile (computed
  live). Counts run bride → groom; the native chart is the groom side.
- **Extended Panchangam** at birth: tithi lord, yoga lord, star lord
  and devata, Tamil year (60-year cycle), Tamil month/season, Brahma
  Muhurtham window and Udhayathi Nazhigai.

## Phase 7 (0.4.1 candidate update): daily Panchangam, Porutham window & all-pages PDF

Owner-requested additions (2026-12-26 device feedback), built into the
0.4.1 candidate before approval:

- **Daily Panchangam** (home page tile): a standalone almanac page for
  any date and place — Previous/Next Day, date picker, place search.
  Nakshatra/Thithi/Yoga/Karana at sunrise with end times and the next
  limb, lords and devathas, Thithi Sunya Rasi, Tamil year, Suriya and
  Chandra Matham, season, Gunam, Pancha/Uba Tatvam, star letters,
  Pakshi bird + Seyalpaadu, Hora Adhipathi, sunrise/sunset, Udhayathi
  Nazhigai, Ayanamsam, and Rahu/Yamagandam/Kuligai/Brahma Muhurtham
  windows. Computed with the app's KP New ayanamsa, so end times can
  differ by a few minutes from Lahiri-based almanacs.
- **Porutham window** (home page tile): a separate match screen with
  both partners' full birth inputs (prefilled with the reference pair
  for instant checking), the Tamil ten-porutham score, and the
  **Stellar (KP) matching** — lagna-sign and Moon-sign counts both
  ways with For Male/For Female flags, blessing houses from KP cusp
  sub-lord effective links (7th bhava, Venus/Mars, Lagna, 5th/Jupiter,
  9th, 11th, present dasha/bhukti), and the 5-7-11 / 6-8-12
  relationship grahas (`PoruthamEngine.stellar`).
- **All-pages PDF share**: the header Share button (and the main
  bottom button) now export ONE complete PDF — every page's full
  details plus today's daily Panchangam appendix. The per-page PDF
  remains as a secondary button. A place pick/removal now also shows
  a confirmation line with the filled coordinates, and the
  "Select Place in Google Maps" button falls back to the Google Maps
  web URL when no maps app handles the `geo:` intent.

## Phase 8 (0.4.2 candidate update): device-feedback fixes

From 0.4.1 device testing (2026-12-26 screenshots):

- **Tab order**: Porutham and Hora moved to the front; Prediction
  (பலன்) moved to the last tab. The all-pages PDF follows the same
  order.
- **Panchangam times fixed**: limb end times and sunrise/kaalam rows
  now show HH:mm:ss (they previously showed the date only); the
  Udhayathi Nazhigai fraction is computed in exact double arithmetic.
  Section headers corrected for the daily page.
- **Light theme**: a ☀/🌙 toggle in the header switches between the
  dark scheme and a warm, colourful light scheme (persisted).
- **Expandable Vimshottari**: EVERY dasha row (mahadasha, bhukti,
  antara, pratyantara, sukshma) taps to expand/collapse its
  sub-periods; the running path starts expanded.
- **Porutham window**: no prefilled names — it asks for both
  partners' details, remembers the last matched pair, and can load
  either partner from the saved-profiles list. Score/gates lines now
  format their placeholders correctly.
- **Tamil text fitting**: label/value rows now weight BOTH columns
  (previously long values squeezed Tamil labels into single letters)
  and Tamil sizes are bumped slightly to match English visually; the
  paste field stacks above its buttons on narrow screens.
- **Maps open**: intents carry FLAG_ACTIVITY_NEW_TASK (starting from
  the wrapped context previously threw and read as "not found"), the
  query prefers exact lat/lon, and short links (maps.app.goo.gl) get
  a specific offline guidance message.

## Phase 9 (0.8.15, published 30 December 2026): 5-Gate Multi-System Convergence

One KP answer is only as trustworthy as the number of independent systems
that agree with it. 0.8.15 scores every KP Brain answer with five gates,
all pure Kotlin over `ChartResult` (so they are JVM-tested without a
device) and all bilingual:

1. **KP 4-Step + SSL natal promise** — `kp/FourStepEngine.kt`. Planet →
   Star Lord → Sub-Lord → Star Lord of the Sub-Lord, graded Primary or
   Secondary by the classical rules: a planet is primary for its occupied
   house only when it is *untenanted* or sits in its own star; empty owned
   houses are always primary; Star Lords are automatically primary for
   their occupied and empty owned houses. Conjunction agency at 3.33° and
   the Rahu/Ketu represented houses are folded into the secondary set.
2. **Moon Vimshottari Dasha–Bhukti–Antara** — the same running chain and
   windows the answer card prints; at least two of the three lords must
   promise the question's favorable houses.
3. **KP transit + Ashtakavarga Kakshya** — `AshtakavargaEngine` gains the
   classical 8-Kakshya order per sign (Saturn, Jupiter, Mars, Sun, Venus,
   Mercury, Moon, Lagna; 3°45' each) with `kakshyaIndex`, `kakshyaLord`,
   `kakshyaHasBindu` and `transitKakshyaScore`, so a transit only counts
   when the Kakshya it stands in actually gave that planet a Bindu in this
   natal chart.
4. **Independent cross-check (majority vote)** — `kp/TajakaVarshaphalaEngine.kt`,
   `kp/BnnEngine.kt`, `kp/WesternTimingEngine.kt`:
   * *Tajaka Varshaphala* — the annual solar return solved by
     Newton-Raphson to 0.0001° with the chart's own ayanamsa, the Muntha
     `(natal Lagna sign + completed years) mod 12`, and the 365.25-day
     compressed Mudda Dasha from the annual Moon's Nakshatra balance.
   * *Bhrigu Nandi Nadi* — Lagna-independent Rasi trines (1-5-9),
     forward/backward support (2-12) and opposition/activation (3-7-11)
     from each significator Karaka, plus active Jupiter (12-year) and
     Saturn (30-year) transit trines. Works when the birth time is unsure.
   * *Western timing* — Hellenistic annual profection
     `(completedYears mod 12) + 1` with its Time Lord, and 90°-dial
     midpoints `(mod90(A) + mod90(B)) / 2` hit within 1.5°.
5. **Boundary & birth-time penalty** — `kp/BoundarySensitivityEngine.kt`
   measures the exact distance (degrees and arc-minutes) from the Lagna
   Sub-Lord, the Lagna Sub-Sub-Lord, all twelve cuspal Sub-Lords and the
   Moon's Nakshatra edge, estimates the seconds-to-flip at ≈0.25°/minute
   (≈15″/second) and flags Sub-Lord < 0.10°, Sub-Sub < 0.03° or Moon
   Nakshatra < 0.15°.

`kp/ConvergenceEngine.kt` combines them into a bilingual badge — e.g.
"4/5 Systems Agree" / "4/5 கணிப்புகள் ஒத்துப்போகின்றன" — with the
one-line gate breakdown and any boundary warning. The badge is shown on
the KP Brain answer card, shared with the answer text, written into the
"Share to AI" dossier and printed on the Prediction page of every PDF.
`BrainAnswer` gains `convergenceGatesPassed`, `convergenceSummaryEn/Ta`
and `boundaryWarningsEn/Ta` with safe defaults, so every existing caller
keeps working. Confidence is **not** rewritten by the gates: they inform
the reader, they never inflate a verdict — `WisdomDisclaimer` stays, and
no gate can produce a "100 %" claim. Gates that need the ephemeris
degrade to "not confirmed" with a stated reason rather than guessing.

## License

The module is GNU AGPL-3.0 because it includes Swiss Ephemeris
(Astrodienst AG) — see [LICENSE](LICENSE) in this folder (upstream
notice reproduced verbatim). The About text in the app carries the
required attribution.

## Build

Uses the repository convention plugin (`rp.android.application`) like
every other app here. CI: `.github/workflows/rp-astrology-candidate.yml`
(installs NDK 27 + CMake, runs JVM tests, builds the debug APK, verifies
package/permissions/signer, runs the native smoke test on an emulator,
and uploads the candidate artifact).

## Phase 10 (0.8.16): ranking truth, honest confidence, rebuilt 3D sky

### Birth-time rectification ranks by events passed, not by score

`kp/BtrEngine.kt` now orders every event candidate with one shared
comparator, `candidateRanking(recorded)`: **events passed first**, total
numeric score second, closeness to the entered birth time third. A window
that satisfies 5 of 6 life events therefore always outranks a window that
satisfies 3 of 6, even when the 3/6 window's raw sum is higher — the old
score-first order could put a visibly weaker birth time on top. Both
`scanModeB` and the two-stage solver (including its stage-1 cluster
selection) use the same order, and each candidate now exposes
`passedCount`, `eventCount` and `passRatio`; the candidate card prints
`5/6 ✓ · 82%` so the ranked number can be checked against the ticks under
it. A negative ("did-not-happen") anchor still counts as passed when it is
correctly absent.

### The headline % can no longer contradict the 5-Gate badge

`ConvergenceEngine` gains a deterministic fusion: the answer's confidence is
`min(base, cap) − boundaryPoints`, where the cap is 95% at 5/5, 86% at 4/5,
70% at 3/5, 52% at 2/5 and 40% below that, and the Gate-5 boundary report
contributes at most 8 points. The number is only ever lowered, never raised,
and `BrainAnswer.confidenceNoteEn/Ta` explains the discount on the card
("2/5 systems agree, so the confidence is capped at 52%…"). Risk cards take
their pill and plain-language text from `KpBrainNarrator.riskFraming`, so a
discounted safety percentage can never sit under a green "Low Risk" pill.

Gate 2 also learned the difference between a timing question and a
natal-nature one. "Love or arranged marriage?", "marital harmony", "Punarphoo
check", "second marriage", "job or business?" and "best career fields" are
marked `BrainQuestion.timeless`: their Gate 2 scans the whole Mahadasha ×
Bhukti grid (12 × 9 pairs) and passes when a supporting Dasha–Bhukti pair
exists anywhere in the chart, instead of failing because today's running
Antara happens to be silent. Charts with no supporting pair still fail, so
the gate is not a free pass.

### Live Sky: a real 3D camera, a time bar and a sky with weather in it

* **Gimbal-lock-free 360° camera** — `SkyProjectionEngine.BasisSmoother`
  low-passes the three camera basis vectors (never Euler angles) and
  re-orthonormalises them with Gram-Schmidt after every sample. The screen
  resolves `Sensor.TYPE_ROTATION_VECTOR` through `getRotationMatrixFromVector`
  and `remapCoordinateSystem` (per display rotation) into East-North-Up
  right/up/forward vectors, with the accelerometer + magnetometer path as a
  fallback. Zenith, nadir, full yaw turns and any roll stay smooth; a
  near-opposite sample snaps instead of lerping through the origin, so no
  NaN can reach the renderer. Dragging pauses the sensor, and one tap on the
  🧭 chip ("Live") resumes it from where the touch view was left.
* **Date/Time/Place editing** — 0.8.16 introduced a collapsible bar with any
  past or future date and time, quick chips Now (`இப்போது`), Birth Chart
  (`பிறந்த ஜாதகம்`, when a profile exists), −1d / −1h / Play-Pause / +1h /
  +1d scrubbing, and the place picker. That bar moved into the single
  Compose sheet described under Phase 11 in 0.8.17, because the platform
  date and time dialogs it used could throw `WindowManager$BadTokenException`.
  Every change still recomputes `SkyLiveProvider.snapshot(...)` immediately
  instead of waiting for the next 250 ms tick.
* **Atmosphere and clouds** — `SkyProjectionEngine.atmosphere(sunAltitude)`
  returns a continuous five-stop gradient (day → civil twilight with a warm
  band toward the Sun → nautical indigo → night) so time-lapse sweeps the
  palette instead of switching bands. `SkyCloudField` generates 18–24
  deterministic multi-puff clusters in the 8°–65° altitude band, drifts them
  with the wind, projects them through the same camera basis and tints them
  through `cloudTint` (warm sunlit cream by day, rose-grey at twilight, cool
  slate at night); one chip toggles the layer.
* **Celestial polish** — the Sun gains a halo with concentric rings and the
  warm twilight band, the Moon is drawn with a phase-accurate terminator
  (crescent / half / gibbous / full), the ecliptic ring keeps its nakshatra
  ticks and rasi labels, the 9 grahas keep collision-avoided Tamil/English
  tags and the tap card (degree, rasi, nakshatra-pada, alt/az,
  retrograde/combust), and the standing silhouette's ground shadow is now
  derived from `shadowAzimuthDeg` + `shadowLengthScale` and fades through
  twilight.

Two new JVM test classes pin the contracts:
`BtrRankingTest` (5/6 always beats 3/6 even with a lower raw sum) and
`SkyCameraBasisTest` (`BasisSmoother` stays orthonormal and right-handed
through the zenith, the nadir, full 360° yaw and roll, never emits NaN or a
180° flip; `SkyCloudField` stays deterministic and inside its altitude band
for any date/time/location).

## Phase 11 (0.8.17): a crash-free Date/Time/Place sheet and a home screen built around the sky

### The dialogs are gone, not guarded

The Live 3D Sky built `android.app.DatePickerDialog` / `TimePickerDialog` from
`LocalContext.current`. Inside this app's Compose host that context is a
`ContextWrapper` with no Activity window token, so either dialog could fail
with `WindowManager$BadTokenException` (and does on some MIUI / Android 16
builds). Both classes are removed from the module — a repo contract test fails
if either returns — and nothing else in `rpastrology` ever used a platform
dialog: every other dialog is already Compose, which owns its own window.

### One sheet, one place to edit date, time and place

`SkyDateTimePlaceSheet` is a `ModalBottomSheet` holding

* an editable `dd/MM/yyyy` field (`AutoSlashDateField`) and an editable
  `hh:mm:ss` field (`ClockTimeField`, auto-colons through
  `ClockColonVisualTransformation`), with an **AM / PM** segmented toggle;
* `SlashClock`, the shared 12-hour parser/formatter: 12:00:00 AM is midnight
  and 12:00:00 PM is noon, every minute of the day round-trips, and an
  impossible date or time (29/02/2023, 13:00, 12:60) returns null so it can
  only disable **Apply** — it can never reach the ephemeris or throw;
* quick chips Now, Birth Chart, −1d / −1h / +1h / +1d and the 1h/s · 1d/s
  play speeds;
* the place selector: offline `PlaceAtlas` search, saved profile places,
  frequent places and custom latitude/longitude — in the same sheet, so the
  old separate place dialog and the old time bar are deleted.

### The sky is the screen

* **Two-line glass header** — title + compass (with live heading), clouds,
  theme and language toggles; then a single pill with `dd/MM/yyyy
  hh:mm:ss AM/PM` • `📍 Place ▾` that opens the sheet. Place and coordinates
  are printed nowhere else.
* **Dome centred in the free band** — the header and the bottom bars report
  their measured heights, and `SkyProjectionEngine.skyViewport()` returns the
  unobstructed window (`domeScalePx()` sizes the dome from it) instead of the
  old `h * 0.48f`. Every altitude 0–90° at every azimuth stays inside the band
  at the default zoom, so a zenith planet cannot hide behind the header; sign
  labels, planet tags and compass letters clamp to the same band.
* **One mini-bar, three pills** — camera view (one tap cycles Dome → Horizon
  → Top → Orbit in full Tamil/English, never truncated), Play/Pause and Now
  (lit only for a custom/past/future instant). The duplicated Live/Now, the
  second Play/Pause, the 1h/s and 1d/s pills, the four separate camera rows
  and the extra clouds row are gone; one translucent Lagna line floats above
  them and the 4-button dock is unchanged.

Three test sources pin this: `SlashClockTest` (12-hour round-trip, 12 AM/PM,
leap years, rejected input), `SkyViewportTest` (band centre, clamping, and
every altitude/azimuth inside the unobstructed band on five screen sizes) and
`tools/tests/test_rp_astrology_sky_ui.py` (no platform date/time dialog, one
sheet, the deleted duplicates stay deleted, no coordinates in the header).

## Phase 15 (0.8.22): Famous Charts, wedding-date finder, profile edit

- **Famous Charts (read-only):** ten public reference charts with a source badge and three dated milestones. Opening one shows the Read-Only Reference badge and the Verify Real Milestones card (Vimshottari Dasha–Bhukti–Antara and KP signified houses on each milestone date). Edit, Save and Delete are hidden for these charts. Data lives in `kp/FamousCharts.kt`.
- **Find Best Wedding Dates:** on a Good or Moderate Porutham result, `kp/CoupleMuhurthamEngine.kt` ranks 06:00–12:00 windows (30-minute steps) over 3, 6 or 12 months and returns the top 10. Hard rejects: Chandrashtamam and bad Tarabalam for either partner. Skipped: Rikta tithis 4/9/14, Amavasya, Tuesday, Saturday, Rahu Kalam, Yamagandam and Kuligai. Tamil-months-only (on by default) skips Aadi, Purattasi, Margazhi and Panguni. Scores are planning aids, not guarantees.
- **Profiles:** `ProfileStore.update` edits a saved profile in place and carries its BTR events; the ✏️ button is on saved profiles and the chart header. BTR can save the top candidate's rectified time.
- **Removed:** the Sky View sound (`SkySoundEngine`), its buttons and lifecycle hooks.
- **Fixes:** date pickers accept 1800–2150; PDF file names keep Tamil marks; PDF dates use English month names; the takeaway label is printed once; the Rahu/Ketu planet column uses short names.
- Zero new permissions, zero new dependencies, still 100% offline.

## Phase 14 (0.8.20): Moon polish, Sky Soundscape, conjunctions, Panchangam Pulse

- Moon readout (`moonReadoutLine`): Tamil prefix `சந்:` with `10.5.sp` and 8 dp horizontal padding in Tamil so the Tithi and illumination fit on one line. `PlanetInspector` shows `ஒளி` in Tamil.
- `engine/SkySoundEngine.kt`: procedural 22050 Hz, 16-bit mono PCM through `android.media.AudioTrack`, zero assets, zero permissions. Ambient layers follow `SkyState` (DAY breeze with a 130.81 + 196.00 Hz drone; twilight breeze with a warm fifth; NIGHT 98 + 147 Hz hum). `playGrahaChime` plays a 350 ms bell on quick-jump taps, mapped Sa to Ni.
- `SkyViewState.soundOn` defaults to `false` and lives in `MainActivity`. The top-right 🔊/🔇 toggle sits beside Compass, Theme and EN/த. `ON_PAUSE` and `ON_STOP` stop the worker and release the track; `DisposableEffect` releases it on dispose, so nothing plays in the background or leaks.
- `SkyProjectionEngine.conjunctions(planets, orbDeg = 5.0)`: wrap-safe pairs, Rahu-Ketu excluded. `eclipseHit` and `eclipseProximity(planets, orbDeg = 12.0)`: Sun or Moon within the orb of Rahu or Ketu. The canvas draws a faint gold arc for each conjunction with both grahas above the horizon; the planet card lists `இணைவு` and `கிரகணம்`.
- Panchangam Pulse (`PanchangamPulseCard`): sunrise and sunset from `PanchangamEngine.sunTimesForDay`, the hora lord from `horaLordAt`, and a Rahu Kalam or Yamagandam badge from `kalamWindow`. It runs off the UI thread and needs no new astronomy.
- Tests: `SkySoundAndConjunctionTest` (wrap at 359°/1°, Rahu-Ketu exclusion, node proximity inside and outside 12°, PCM finite and bounded for every `SkyState` and chime pitch).

## Phase 13 (0.8.19): state that survives navigation, Moon disc, quick-jump, 57 questions

- Sky View manual state (time, place, speed, camera mode, play) is hoisted into `MainActivity` and resets only on Now / இப்போது.
- BTR rows, scan range and latest candidates are held per chart and saved per profile in `ProfileStore` (`btr` array, written only when non-empty).
- Live 3D Sky: procedural cloud layer and its toggle removed; Moon disc lit limb from `moonPhaseDeg`, oriented to the Sun's projected direction, with faint earthshine.
- Floating readout (Lagna and Moon lines) above the dock; ten-button quick-jump strip (லக், சூ, சந், செ, பு, கு, சு, சனி, ரா, கே) with a pulsing gold ring and a detail card.
- `Open Chart for This Time` button in the date/time/place sheet opens the full KP Horoscope and KP Brain for that moment.
- KP Brain: 57 questions in 10 bilingual categories with `searchQuestions` (English and Tamil, case-insensitive) and a search bar.
- Palan: each domain adds a practical takeaway and names the active Mahadasha and Antardasha lords; shown on screen and in the PDF.
- Tests: `KpBrainCatalogTest`, `ProfileBtrRoundTripTest`, `SkyFocusAndMoonTest`.
- Known limit: per-domain 5-Gate lines are not inside `KpPredictionEngine.predict`, because it has no transit or active-dasha inputs.

## Phase 12 (0.8.18): readable dark surfaces, one row per place, Tamil polish

### The bug: the sheet is dark, the text followed the theme

The Date · Time · Place sheet is a `ModalBottomSheet` with
`containerColor = CARD_BG` (`#0B1633`) — the same colour in both themes. Its
children, however, resolved their text colour the normal Material way:
`contentColorFor(containerColor)` returns *unspecified* for a colour that is
not in the scheme, so the value fell through to `LocalContentColor` →
`onSurface`. In the light theme that is `#1B2A4A`, i.e. **1.25:1** on the
sheet — labels, values, the search box, the latitude/longitude boxes and the
whole frequent-places list were effectively invisible.

`ui/DarkSurfaceColors.kt` now owns those colours and nothing else changes
them:

| Role | Value | Ratio on `#0B1633` |
| --- | --- | --- |
| Values, place names, row titles | `#F4F7FF` | 16.7 : 1 |
| Field labels, coordinates | `#C2D0E8` | 11.5 : 1 |
| Placeholders | `#9EB0D0` | 8.1 : 1 |
| Headers, focus ring, cursor | `GOLD` `#F5C542` | 11.0 : 1 |
| Error copy / borders | `#FFB4A9` | 10.5 : 1 |
| Resting field border (non-text, 3:1 bar) | `#4D638E` | 2.97 : 1 |

* Every `OutlinedTextField` in `LiveSkyScreen.kt` (search, latitude,
  longitude) passes `colors = skyFieldColors()`; the shared
  `AutoSlashDateField` / `ClockTimeField` accept the same object, and default
  to `adaptiveFieldColors()` so the BTR and snapshot cards keep the theme's
  own scheme.
* Place rows are drawn by `PickerRow` with explicit `#F4F7FF` / `#C2D0E8`,
  a gold tint plus gold text on the selected row, and the sheet's three
  `TextButton`s take `skyTextButtonColors()` — their default is the theme
  `primary`, the light theme's bronze `#9A6200`, 3.5:1 on the sheet.
* Warning/error copy on every dark card moved to the tokens: light coral
  `#FFB4A9` (8.7:1 on `#1B2745`), warm amber `#FFD580` (10.6:1) and mint
  `#7BE0B8` (9.3:1). The 5-Gate badge and the clear-answer hero used to print
  their saturated fill *as text* on a 10–13 % tint of itself (2.6–2.9:1) and
  white on amber (3.1:1); the fills stay, the ink is now navy on amber.

### The picker: one row per place, results where you type

`PlaceAtlas.rowKey()` = normalised name (trim, lower-case, collapsed spaces)
`+ (lat, lon)` rounded to three decimals; `pointKey()` is the coordinates
alone. `dedupeRows(places, seen)` emits a row only if neither key was already
seen, and the sheet threads **one** `seen` set through current place → profile
places → frequent places. Folding by point as well as by name matters: a
profile can store the Tamil label `பள்ளப்பட்டி` where the frequent entry says
`Pallapatti`, and both sit on identical coordinates. The curated atlas has no
two places on the same 3-decimal point, so the point key never merges two
different towns.

The `அடிக்கடி பயன்படுத்தியவை` / `Frequently used` header is rendered
immediately above the frequent rows and only inside the `if (query.isBlank())`
block, so it disappears the moment a query is typed. Search results render
directly under the search box (before latitude/longitude), and the sheet
calls `PlaceAtlas.searchIncludingExtended()` after warming
`loadExtended(context)` on open, so the first keystroke already searches all
18,227 GeoNames rows — English case-insensitively and Tamil by substring —
with prefix hits first and one row per town.

### Tamil

`btr_title` is now `பிறந்த நேர திருத்தம் (BTR)` (the long sentence clipped in
the tab bar), and `KpBrainNarrator` joins two ruling planets as
`கேது மற்றும் …` — the missing space produced `கேதுமற்றும்`.

### Tests

`SkySheetContrastTest` recomputes the WCAG 2.1 ratio of every token pair and
asserts ≥ 4.5:1, and also asserts the *old* combinations fail, so a token
cannot quietly drift back. `PlaceAtlasTest` covers the row/point keys, the
cross-section de-duplication and the search folding. The repo contract test
`tools/tests/test_rp_astrology_0818_readability.py` pins the structure: every
field carries explicit colours, the header order, the single `seen` set, the
coral/amber tokens, and the two Tamil strings.
