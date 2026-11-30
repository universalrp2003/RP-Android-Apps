# NoiseMasker prototype and research review (30 November 2026)

Reviewed the 19 screenshots and `NoiseMasker21_Android_Project.zip` supplied in the owner's Drive folder. Screenshots are AI-generated advice and app captures, not independent validation. The earlier pasted HTML was not available in full in the resumed session; the Android ZIP was reviewed directly, so this is **not a line-by-line HTML audit**.

## Findings, highest priority first

1. The screenshots' claim that keeping a 100 W sub channel below a 45–50% knob position protects a 50 W subwoofer is unsupported. Power depends on voltage, load impedance, input level, knob taper, content, frequency and amplifier behaviour. The Android ZIP `AmpTuner.kt` even recommends 75% sub in one mode. The ZIP's `NoiseGenerator.kt` calls its digital tanh function a speaker-protection limiter, which is not justified. Never rely on these values to protect equipment.
2. The ZIP `FftAnalyzer.kt` adds a fixed 92 dB to microphone RMS and labels it approximate SPL; device sensitivity, processing, orientation and calibration differ. It is not a calibrated dB SPL/dBA reading. Frequency-bin estimates and broad bands cannot uniquely identify a sound source; they can also include the app's own output.
3. `MaskingForegroundService.kt` uses that measurement to raise masking gain. Even without directly routing the microphone signal to speakers, the microphone hears the generated sound, potentially causing control feedback and a rise to the cap. A digital cap does not ensure safe SPL. The gain calculation requires its cap to remain above the base floor; the supplied slider's minimum is above that floor, but an invalid configuration below it would fail. Analyzer errors are swallowed and may leave playback or a misleading service status running.
4. The ZIP restarts its mic service with `START_STICKY`, shares mutable generator/filter state between threads, requests the mic for basic playback, and has limited error/focus/route handling. These need testing or redesign, not assumptions of 24/7 operation.
5. The screenshots correctly distinguish masking from simple inverted-mic cancellation, but state overconfident numbers and guarantees: Bluetooth latency varies; open-space active control exists in constrained systems, though ordinary phone/Bluetooth inversion is not a practical general room cancellation system. Small speakers do not categorically fail, matching a noise color is not guaranteed optimal, and speaker placement or a cable does not guarantee zero dropouts. Do not advertise voice privacy, medical benefits or automatic identification as proven.

## Independent research

- NIOSH: [Noise-induced hearing loss](https://www.cdc.gov/niosh/noise/about/noise.html) — risk depends on level and duration; its 85 dBA over 8 hours is an **occupational** recommended exposure limit, not a safe target for overnight masking or a guarantee for every person.
- Riedy et al., *Noise as a sleep aid: a systematic review*, Sleep Medicine Reviews 55 (2021), 101385, [DOI 10.1016/j.smrv.2020.101385](https://doi.org/10.1016/j.smrv.2020.101385): heterogeneous results and very low-quality evidence for improved sleep; continuous noise may also have adverse effects. The preview does not promise sleep improvements.
- [Sound masking vs cancellation](https://www.wirednm.com/wired-blog/sound-masking-is-not-soundproofing-heres-what-it-actually-does): masking adds background sound; it does not block or cancel the source. This commercial source's installation levels/safety claims should not be applied to arbitrary consumer hardware.

## Preview design decisions

Manual pink/brown/white sound, explicit start/stop, bounded digital output with low initial setting, timer, audio focus and notification stop. No mic, auto-adaptation, SPL or amplifier suggestions. These omissions are intentional safeguards, not evidence that all equipment is protected. Real device, route, volume, accessibility and endurance testing still needed before any release. The owner's private source and screenshots are not reproduced here.
