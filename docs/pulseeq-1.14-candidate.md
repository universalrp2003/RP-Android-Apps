# PulseEQ 1.14 candidate — LED spectrum removed, named saved curves, "This song's sound"

> **Published on 14 December 2026.** Build APK run 49276195880 from marker commit `dc9f963c`; `PulseEQ-v1.14.apk`, 12,231,329 bytes, SHA-256 `720ccf9254b704b7f92054d8b2160ef645d1aef0d405501aae9e7838211b808b` (release API), release public at 2026-12-14T11:34:26Z. This page is kept as the record of the candidate; the candidate digests below are not the published file.

Owner report and request, 14 December 2026: the TV's processor reached 100% after a few songs in
PulseEQ. After the source review named the LED spectrum as the most likely cause, the owner wrote:
build PulseEQ without the spectrum and remove that feature completely; add a way to save a custom
20-band setting under a name; and maybe show which frequencies are high and low in the current song.

**Status: published as 1.14 / code 15 on 14 December 2026, after the owner's device test and approval
(see below).** Until that approval this was a held candidate: nothing was published, no publish marker
was pushed, and no website, catalog, Store or README pointer was changed.

**What is and is not known about the processor load:** the spectrum was the largest always-running
cost found by reading the source. The owner's TV test of this candidate (below) read 6% with the player
stopped and at most 27% while playing, where the report before had been 100% after a few songs. That is
one owner reading on one TV, not a controlled before-and-after measurement, and it does not separate
the spectrum from the other changes in this version.

## What changed

| Area | Change |
| --- | --- |
| `ui/LedSpectrum.kt` | Deleted. It redrew a 20-column canvas on every display frame for as long as a page that showed it was open. |
| `audio/EqEngine.kt`, `audio/Biquad.kt` | The analyser is removed: 20 band-pass filters ran on every sample to feed the display, even with a flat curve or with bypass on. `BandPassFilter`, `levels` and `peaks` are gone. A flat curve with no preamp, or a bypassed engine, now does no per-sample work at all. |
| `ui/EqualizerScreen.kt`, `ui/PlayerScreen.kt`, `ui/SettingsScreen.kt` | The spectrum, its switch and both brightness sliders are removed. |
| `audio/EqSettings.kt` | `led_animation` and `led_brightness` are deleted from the preferences on first start. New key `saved_curves`. |
| `audio/SavedCurves.kt` (new) | Pure rules and storage format for named curves: at most 30 curves, names of at most 24 characters, control characters removed, built-in preset names and `Custom` reserved, same name (ignoring capital letters) replaces. One tab-separated line per curve; a damaged line is skipped, not the whole list. |
| `EqViewModel.kt` | `saveCurve`, `applySaved`, `deleteSaved`, `suggestedCurveName`. The curve name on screen comes from `SavedCurves.nameFor`: built-in preset, else saved curve, else `Custom`. |
| `ui/SavedCurvesUi.kt` (new), `ui/PresetsScreen.kt`, `ui/EqualizerScreen.kt` | Name dialog (pre-filled with a free `My curve N`, so one press is enough on a TV remote), `Your saved curves` list above the built-in presets, delete with a confirmation. `Save` on the Bands page, `Save current` on the Presets page. |
| `audio/SongTone.kt` (new) | The measurement behind "This song's sound"; see below. |
| `ui/SongToneCard.kt` (new), `ui/PlayerScreen.kt` | A collapsed section in the place the spectrum had: two lines (strongest and weakest range with their faders); a tap opens six plain bars. No animation. |
| `audio/PlayerEngine.kt` | Feeds `SongTone` before the equalizer. `writeToTrack` reports a failed output; the loop then opens a new `AudioTrack` instead of decoding the rest of the song at full speed into nothing. The 16-bit output buffer is reused. |
| `EqViewModel.kt` ticker | The battery-optimisation system call runs every 15th tick (about 10 s), not every 700 ms. |
| `shared/.../AppLanguage.kt`, `AppGuides.kt` | Tamil strings; LED strings removed; guide topics `Presets`, `Reset and bypass`, and the new `This song's sound`. |

## How "This song's sound" is measured

- The audio thread hands every decoded block to `SongTone.feed` **before** the equalizer. Most calls only count frames. Once per second of music, 8192 frames (about a sixth of a second) are copied, windowed and transformed with one FFT.
- The FFT bins are added up per fader band (half-octave bands, the same 20 centre frequencies as the faders) and the bands are grouped into six ranges: Deep bass (31–45), Bass (63–180), Low middle (250–500), Middle (710–2k), Upper middle (2.8k–5.7k), Treble (8k–20k). The level of a range is its energy per band, so pink noise reads flat.
- The energies are summed over the song so far. The strongest range is shown as 0 dB and the others as the distance below it, floored at −60 dB. Nothing is shown before three pieces were measured; digital silence is not counted; a range the sample rate cannot carry is not listed.
- A new song starts a new measurement; a seek inside a song keeps it; Stop clears it.
- The UI reads the result in the ViewModel's existing 700 ms tick. Compose only redraws the section when a new result object arrives, about once per second while a song plays, and not at all while paused.
- Cost: one 8192-point FFT per second of music (about 53,000 butterflies) against the removed 20 biquads on each of 44,100–48,000 samples per second plus a canvas redraw on every frame.

It describes the recording, not the room or the speakers, and it is a rough guide: it does not weigh
loudness the way hearing does.

## Data flow and security notes

- **No new permission and no manifest change.**
- Saved curves live in the existing private `pulseeq` preferences file. They hold a name the user typed, 20 gains and a preamp. They are not logged, exported or uploaded. Names are stored as typed after control characters are removed; in the UI they are shown with the plain Material `Text`, not passed through the translation catalogue.
- Stored data is treated as untrusted when read back: gains and preamp are clamped to the equalizer's limits, the list is cut at 30, and a line that does not parse is dropped.
- `SongTone` only reads samples the player already decoded. Nothing is recorded, kept after the song, or sent anywhere. There is still no microphone permission.
- INTERNET is still used only for the daily release-metadata check.

## Verification

Source checks on the branch:

- `bash tools/check_repository.sh`, `python3 -m unittest discover -s tools/tests -p 'test_*.py'`, `python3 tools/verify_apps_localization.py`, `python3 tools/verify_continuous_playback.py`.
- New JVM tests: `SongToneTest` (9 cases: pure tones land in the right range, a loud bass with a quiet high tone ranks both, silence, the three-piece minimum, reset on a new song and on stop, low sample rates, odd block sizes) and `SavedCurvesTest` (10 cases: name cleaning, reserved names, replace and full list, delete, suggested name, naming the current curve, storage round trip, damaged storage, the size limit). `EqEngineTest` and `EqSettingsCodecTest` lost their LED cases; the engine test now checks that a sample-rate change clears filter state.
- The `SongTone` arithmetic was also run as a Node transcription before the Kotlin was written: 1 kHz reads Middle, 40 Hz Deep bass, 12 kHz Treble; pink noise is flat within 1.2 dB across the six ranges; white noise rises by about 5 dB per range.

CI on source `a2b1fc9f` (first compile of this code; the agent sandbox has no Kotlin compiler):

- [Candidate verification run 49263408016](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49263408016) (`app-candidates.yml`): the `equalizer` job passed the source gates, `:equalizer:testDebugUnitTest` (which includes the new `SongToneTest` and `SavedCurvesTest`) and `:equalizer:assembleRelease`. Artifact `equalizer-candidate`.
- [Build APK run 49263407872](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49263407872): passed on its first attempt, PulseEQ only (`[pulseeq-114-only]`), publish step skipped. The APK checks passed: version 1.14 / code 15, the equalizer classes and `EqService` present, no install permission.
- **Candidate file:** artifact `pulseeq-apk` of run 49263407872 (expires 21 December 2026): `PulseEQ-v1.14.apk`, 12,231,329 bytes, SHA-256 `74847e9329e73ccc99080d26e834ee25c8686a82833eb05fe5bae02c22bf698b`, as recorded by that run in `docs/candidate-build-digests.md`. It is signed with the stable key, so it installs over 1.13 in place. The agent could not download it, so the digest was not recomputed independently.
- Unrelated flake on the same commit: `System App Disabler Candidate APK Build` run 49263407935 failed in "Test and assemble" on attempt 1 and passed on attempt 2 with no change. The only System App Disabler file this commit touches is the copied `SisterApps.kt` (one version string and a comment). The first attempt's log could not be read from the agent sandbox, so the cause is not established.
- Builds are not byte-reproducible. If 1.14 is published, the public file is a fresh build with its own digest.

**Device evidence (owner's phone and TV, owner reports and private screenshots, not independent checks;
the screenshots are not committed):**

- Build: the candidate of run 49263407872, installed on a phone and on a TV, 14 December 2026.
- Owner's words: "Now processing is player stop 6% song playing time max 27%".
- Phone screenshots (English UI): `This song's sound` collapsed (`Strongest: Middle (710–2k)`, `Weakest: Treble (8k–20k)` at 0:19 of a song) and opened with the six bars (`Strongest: Bass (63–180)` at 0:39). The result moved between the two because it is the average of the song so far.
- TV photos: the Bands page with no spectrum, the status chip `MY CURVE 1` and the `Save this curve` row; the Presets page with `Your saved curves` holding `My curve 1` (preamp −4.0 dB) above `Built-in presets`; the More page with no LED brightness card; the Player page with the six bars while a song plays.
- The processor figure of the Android TV Guard status pill, visible in the TV photos, is 20%, 24% and 27% on three pages and 49% on the Bands page photo. The owner's stated figures are 6% and 27%; the 49% photo is recorded here as seen and was not explained.
- Not reported: deleting a saved curve, the Tamil layout, reopening the app, a long listening session.

**Owner approval, 14 December 2026:** "You can publish now everywhere". This approves PulseEQ 1.14 only.
Publication uses the standard `[publish-pulseeq]` marker in `Build APK`. That publisher builds the
release APK in the publishing run, so the public 1.14 APK is a fresh build of the device-tested source,
not the device-tested bytes, and the release note says so.

Before the publish commit, `Build APK` was dispatched once with app `all` on the candidate source
(`f3a6b294`), because `shared/` changed and Live Guard and Vocal Remover had not been compiled with it:
[run 49273643620](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49273643620) passed
for all four apps, with no publication.

**Publication, 14 December 2026:** marker commit `dc9f963c`, [Build APK run 49276195880](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49276195880)
(PulseEQ only), tag `pulseeq-v1.14` on the marker commit, release public at 2026-12-14T11:34:26Z. The
release API reports `PulseEQ-v1.14.apk`, 12,231,329 bytes, SHA-256
`720ccf9254b704b7f92054d8b2160ef645d1aef0d405501aae9e7838211b808b`. The size equals the candidate's;
the digest differs, as expected for a separate build. On the same commit "Expense Tracker stable
release" run 49276195799 failed in its Gradle step on attempt 1 and passed on attempt 2 with no change;
the commit changed documentation only, and the cause was not established.

**Not verified:** no audible check by the agent; no controlled processor measurement; the dialogs were
not driven by a UI test; the output-failure recovery cannot be triggered in a unit test and has not
been seen working on a device.

## Device checklist for the owner

1. Install the candidate over 1.13 (same key, no uninstall). The queue, curve and settings should still be there.
2. Play several songs in a row on the TV and watch the processor reading that showed 100% before.
3. Bands page: no light display, no LED switch, no brightness slider. Settings page: no LED brightness card.
4. Move some faders, tap `Save`, keep or change the suggested name, save. The status chip should show the name.
5. Presets page: the curve is under `Your saved curves`. Tap a built-in preset, then tap the saved curve: the faders should return to the saved shape. Delete it with the bin symbol.
6. Close and reopen the app: saved curves are still listed.
7. Player page: a few seconds after a song starts, `This song's sound` shows a strongest and a weakest range. Tap it for the six bars. Try a bass-heavy song and a speech recording; the result should differ in a way that matches what you hear.
8. Tamil and English: every new label is translated; a saved name is shown exactly as typed.
