# RP Astrology (ஆர்.பி. ஜோதிடம்)

Offline Krishnamurti Paddhati (KP) / stellar astrology for Android 8.0+,
built for accuracy first: every number the app prints is verified against
reference charts before it is shown.

- **100% offline.** No permissions at all (no INTERNET, no location) —
  birth details are typed or picked from built-in place presets.
- **Bilingual.** Tamil-first with an instant English toggle.
- **Status:** preview candidate 0.2.0 (not yet published). Phase 1's
  engine, charts and dasha plus Phase 2's multi-school tables, aspects,
  panchangam and vargas are in; the horary screen (the 1–249 engine is
  already built), saved records and the prediction (பலன்) engine follow.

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
  .../engine/            SwissEphBridge, ChartEngine, Ayanamsa, AstroMath
  .../kp/                Nakshatra, SubLordTable (243), HoraryTable (249),
                         Vimshottari, KpSignificatorEngine, KpAspectEngine,
                         PanchangamEngine, Vargas, names
  .../ui/                Compose screens: birth input, Rasi chart,
                         KP bhava wheel, planet & dasha tables, and the
                         Phase-2 sections (panchangam, vargas, significators,
                         aspects)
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
  sub-lord edges). Screen arrives in Phase 4.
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
