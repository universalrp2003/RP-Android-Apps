# PulseEQ 1.13 candidate — folder picker and seek slider

> **Published on 13 December 2026.** Build APK run 49099036106 from marker commit `9c27ca05`; `PulseEQ-v1.13.apk`, 12,214,945 bytes, SHA-256 `160d26996421e9a73c9f8e2a5062de19745504755b5bb17bd103707059986a9b` (release API). This page is kept as the record of the candidate rounds; the candidate digests below are not the published file.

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
| `ui/PlayerScreen.kt` (second round) | Owner feedback on the first phone build: the five text buttons became symbol buttons (previous, play / pause, next, stop; random, repeat, continuous lit while on; folder and audio-file pickers), the help paragraph and the `What this player does not do` card were removed, and the freed room is a scrolling song list where a tap plays the song. |
| `audio/PlaylistTitles.kt` | Row names. `SongNames` (pure, JVM-tested) takes the file name from a phone-storage document id, so a folder queue is named without asking the provider; songs picked one by one are asked for their display name on `Dispatchers.IO`. |
| `audio/PlayerEngine.kt`, `EqViewModel.kt` (second round) | `queueSnapshot`, `currentIndex`, `queueVersion`, `playAt(index)`; `preloadQueue()` loads the saved queue at start without playing so the list is not empty after a restart. The ViewModel rebuilds the names only when `queueVersion` changes. Each mode change is also said in a short message, because the symbols carry no words. |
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
- Builds are not byte-reproducible: run 49082955626 produced `90d7046e…` from the same app code, and every Build APK run rewrites `docs/candidate-build-digests.md`. A published digest therefore always comes from the publishing run, never from a candidate run.

**Phone evidence (owner's phone, owner reports, not independent checks):**

- First-round build (run 49085034802): a 76-song folder loaded, a song played, and the slider showed `1:16 / 4:59`.
- Second-round build (run 49096550641, the artifact digests in the owner's screenshot match that run): "All looking good". The screenshots show the song list (`Playlist · 76`), the symbol buttons with Continuous lit, and a song playing. Dragging the slider to seek, Tamil layout and the reopen behaviour were not separately reported.

**Owner approval, 13 December 2026:** "you can publish everywhere". Publication uses the standard
`[publish-pulseeq]` marker in `Build APK`. That publisher builds the release APK in the publishing run;
it has a tested-artifact promotion path only for Live Guard. So the public 1.13 APK is a fresh build of
the phone-tested source, not the phone-tested bytes, and the release note says so.

CI for the second round:

- Source `6f5ce78` (the player change): [app-candidates run 49090839615](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49090839615) passed for equalizer and radio; [Build APK run 49090839467](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49090839467) passed, publish step skipped.
- Source `47da21d` (same app code plus a radio workflow diagnostic): [Build APK run 49096550641](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/49096550641) passed, publish step skipped. **This is the current candidate:** artifact `pulseeq-apk`, `PulseEQ-v1.13.apk`, 12,214,945 bytes, SHA-256 `6834f1df5a21e2d0eb09c70c0bc7baf802131a507eb078573a1dc0b1f3ade2b4`. The artifact expires on 20 December 2026.
- The release APK has the same byte count as the first-round build because the package is padded to 16 KB pages; the digest, the debug APK and the bundle all differ.
- Unexplained: the `Ramesh Radio signed candidate` workflow failed twice on `6f5ce78` in its Gradle step after 28 seconds, before any test ran, at the same log line. The same radio and shared sources passed in Build APK and app-candidates on that commit, a rerun of the older commit passed, and the workflow passed on `47da21d`. The log could not be read from the agent sandbox, so the cause is not established. The workflow now writes the failing task as an annotation if it happens again.

## Phone checklist before publication

1. Player → folder symbol → `Downloads/YTDLnis/Audio` → `Use this folder` → `Allow`. All songs queue; the number beside `Playlist` matches the folder.
2. The song list scrolls inside its own area, and the page above it can still be scrolled.
3. Tap a song in the list: it plays, and its row is lit. Long names wrap to two lines without clipping.
4. Let a song finish, or use the next / previous symbols: the lit row moves with the player and stays in view.
5. Random, Repeat and Continuous symbols: each lights up while on, Repeat shows a small 1 for repeat-one, and a short message names the new state.
6. Drag the slider while playing: the left time follows the finger, sound jumps once on release, and there is no burst of the old position.
7. Pause, drag, then play: it resumes from the new time and did not start playing by itself.
8. Drag to the very end: the next song starts (with Continuous on). Seek, then let the song finish normally: the next song starts within about a second.
9. Force-stop the app and reopen: the song list is already shown, nothing plays by itself, and play opens the saved queue without asking for access again.
10. `Choose audio files` (music-library symbol) with several songs: the list shows their names, not numbers or codes.
11. Tamil language: the list heading and the mode messages are in Tamil; TalkBack reads a name for every symbol.
