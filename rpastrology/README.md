# RP Astrology (ஆர்.பி. ஜோதிடம்)

Offline Krishnamurti Paddhati (KP) / stellar astrology for Android 8.0+,
built for accuracy first: every number the app prints is verified against
reference charts before it is shown.

- **100% offline.** No permissions at all (no INTERNET, no location) —
  birth details are typed or picked from built-in place presets.
- **Bilingual.** Tamil-first with an instant English toggle.
- **Status:** preview candidate 0.1.0 (not yet published). Engine +
  charts + KP tables + dasha are in; horary, multi-school tables and the
  prediction (பலன்) engine follow in later phases.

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
  .../kp/                Nakshatra, SubLordTable (243), Vimshottari, names
  .../ui/                Compose screens: birth input, Rasi chart,
                         KP bhava wheel, planet & dasha tables
```

The native layer is deliberately thin and always tropical; the ayanamsa
and everything KP-specific is pure Kotlin, so the astrology logic is
regression-tested on the JVM without a device.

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
