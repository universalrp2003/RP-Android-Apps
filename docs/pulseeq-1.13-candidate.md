# PulseEQ 1.13 candidate — folder picker and seek slider

Owner request, 13 December 2026, with three phone screenshots (kept private, not committed): the player
only offered Android's multi-file picker, so a queue of 82 songs had to be ticked one song at a time, and
there was no way to move to a wanted time inside a song. Asked for a folder option and a manual seek slider.

**Status: held candidate 1.13 / code 14. Public PulseEQ stays 1.12 / code 13.** Nothing was published,
no publish marker was pushed, and no website, catalog, Store or README pointer was changed. Publishing
needs the owner's explicit go-ahead.

## What changed

| Area | Change |
| --- | --- |
| `ui/PlayerScreen.kt` | `Choose a folder` button (`ActivityResultContracts.OpenDocumentTree()`), kept beside `Choose audio files`. The `Position m:ss / m:ss` text line became a Material 3 `Slider` with the current and total time under it. |
| `audio/AudioFolder.kt` | `AudioFolder.listSongs` walks the picked tree with `DocumentsContract`: the folder's songs, then sub-folders depth-first, each level sorted by `AudioFolderRules.compareNames`. Bounded to 1,000 songs, 3 levels and 200 folder listings. |
| `audio/PlayerSeek.kt` | Pure seek arithmetic: clamp to the song, landed position, position after N frames. |
| `audio/PlayerEngine.kt` | `seekTo(ms)` posts a request; the audio thread applies it. |
| `EqViewModel.kt` | `playFolder(treeUri)` lists on `Dispatchers.IO`, then starts the queue; `seekTo(ms)`. |
| `shared/.../AppLanguage.kt`, `AppGuides.kt` | Tamil strings and both guide topics. The guide no longer says a drag-to-seek control is missing. |

## How the seek works

The decode loop owns the extractor, codec and `AudioTrack`, so the UI never touches them. `seekTo` stores
the target in an `AtomicLong` and wakes the pause lock. At the top of its loop the audio thread then:

1. calls `extractor.seekTo(target, SEEK_TO_CLOSEST_SYNC)`; if the extractor refuses, the song simply carries on;
2. calls `codec.flush()` and clears `inputDone` / `outputDone`, so a seek after the decoder reached the end of the file still works;
3. releases the `AudioTrack` and builds a new one, which drops the sound already buffered and restarts the playback head at zero;
4. resets the 20-band filters with `eq.flush()`;
5. takes the new position from `extractor.sampleTime` — the place it really landed — and counts frames on from there.

Details that are easy to break:

- **A seek is only applied once the first `AudioTrack` exists.** Flushing a codec before its first output can lose the codec-specific data, so an earlier request stays pending.
- **A paused song stays paused.** `holdWhilePaused` ends its wait when a seek arrives, the jump is applied, and the rebuilt track is started only `if (!paused)`. `tools/verify_continuous_playback.py` pins that line.
- **The end-of-song drain compares against `framesInTrack`,** the frames written to the *current* track, because a rebuilt track's playback head starts at zero again. Comparing with the song-wide `framesWritten` would wait out the full five-second deadline after any seek.
- **A repeated `INFO_OUTPUT_FORMAT_CHANGED` keeps the track** unless the sample rate changed; before, a second one would have leaked an `AudioTrack`.
- `positionMs` reports a pending target straight away, so the thumb does not snap back while the decoder catches up. A request is cleared when a song ends, so it cannot leak into the next song.
- The slider is disabled when Android reports no duration, or when nothing is playing or paused.

## Data flow and security notes

- **No new permission and no manifest change.** Access comes only from the folder the user picks in the system picker.
- One persisted **read-only** grant on the tree replaces one grant per song. Write access is never taken.
- Only document id, display name and MIME type are read from the provider; names are used for sorting and never logged. Song URIs are stored in the existing private `player_queue` preferences, as before.
- Provider data is untrusted: the walk is bounded (songs, depth, folder count), hidden entries and playlists are skipped, and a provider exception becomes "Could not read that folder." instead of a crash.
- Nothing is copied, modified, deleted or uploaded. INTERNET is still used only for the daily release-metadata check.

## Verification

Source checks on the branch (all at the same baseline as before the change; the remaining failures are
this sandbox's missing git tags and YAML module, unrelated to PulseEQ):

- `python3 tools/verify_apps_localization.py`, `python3 tools/verify_continuous_playback.py`
- `python3 -m unittest discover -s tools/tests -p 'test_*.py'`
- New JVM tests: `AudioFolderRulesTest` (6 cases), `PlayerSeekTest` (4 cases). The name comparator was also transcribed to Python and brute-forced for antisymmetry and transitivity, since an inconsistent comparator makes `sortWith` throw.
- Three new mutation cases in `tools/tests/test_continuous_playback.py`: removing the folder picker, making the seek cosmetic, and restarting a paused track after a seek each fail the gate.

CI on source `ffd05b3`:

- [app-candidates run 49082955661](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49082955661): equalizer job passed the source gates, `:equalizer:testDebugUnitTest`, `:equalizer:assembleRelease`, and the APK capability and identity checks.
- [Build APK run 49082955626](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49082955626): attempt 1 failed in "Build the APKs"; attempt 2 on the same commit passed every step, with the publish step skipped. The first attempt's log could not be read from the agent sandbox, so that failure is unexplained.
- [Build APK run 49085034802](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49085034802) on `0504d17` (the same app code plus these notes): passed on its first attempt, publish step skipped.
- Candidate bytes from run 49085034802 (artifact `pulseeq-apk`): `PulseEQ-v1.13.apk`, 12,214,945 bytes, SHA-256 `e55016fff4a69104271a29909a52221930cda3164cac0a1b50650d2cd711bd39`. It is signed with the stable key, so it installs over 1.12 in place for a phone test.
- Builds are not byte-reproducible: run 49082955626 produced `90d7046e…` from the same app code. Every Build APK run rewrites `docs/candidate-build-digests.md`, so publication must promote the bytes of the run that was phone-tested, not a rebuild.

**Not verified:** this build has not been installed on a phone. CI compiles it, runs the JVM tests and
inspects the APK; it cannot hear audio or drive the system folder picker.

## Phone checklist before publication

1. Player → `Choose a folder` → `Downloads/YTDLnis/Audio` → `Use this folder` → `Allow`. All songs queue; the count shown beside `Continuous` matches the folder.
2. Songs play in file-manager name order; `Next song` / `Previous song` follow that order.
3. Drag the slider while playing: the left time follows the finger, sound jumps once on release, and there is no burst of the old position.
4. Pause, drag, then `Play / pause`: it resumes from the new time and did not start playing by itself.
5. Drag to the very end: the next song starts (with Continuous on).
6. Seek, then let the song finish normally: the next song starts within about a second, not after a five-second gap.
7. Force-stop the app, reopen, `Play / pause`: the saved folder queue opens without asking for access again.
8. An `.m4a`, an `.mp3` and, if available, an `.opus` or `.flac` each seek correctly.
9. Tamil language: both buttons and the help text fit without clipping.
