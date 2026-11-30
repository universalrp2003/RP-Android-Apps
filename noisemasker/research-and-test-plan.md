# Phone, microphone and speaker noise-control research and test plan

Date: 30 November 2026. Scope: Android phone with built-in microphone, Bluetooth or wired amplifier/speakers, and potentially another phone. **Research and a proposed plan, not hardware test results.** The NoiseMasker preview now includes manual masking and an optional brief microphone scan. No ANC has been built or hardware-tested. The owner's 2.1 setup is one example, not a universal hardware assumption.

## Correction and key finding

A phone **can** be used in restricted active-cancellation research; it is too categorical to say an Android phone or Bluetooth can never cancel anything. Gong et al., [Enjoy the Silence: Noise Control with Smartphones](https://miil.kaist.ac.kr/pdf/ICCCN17_Enjoy.pdf), ICCCN 2017, used two phones: a known, steady 500 Hz alarm and a second phone as canceller. They calibrated and searched phase and volume at the canceller microphone. They reported up to about 19 dB reduction at that microphone under their test conditions, not across a room. Their full phase search took around 2.1 seconds; the reduced-sound area and performance varied with position. Their result was **not a demonstration with the owner's phone, MT-21, Bluetooth amplifier, unknown neighbor noise, speech or traffic**, and is not a predicted result for them. The study used a known alarm, not general sound classification. This is a real lead for a tightly limited stationary-tone experiment, not proof of a practical general-purpose ANC app.

A window ANC experiment by Lam et al., [Scientific Reports 2020](https://pmc.ncbi.nlm.nih.gov/articles/PMC7347542/), used a reference microphone, a 24-speaker array, error microphones and a dedicated controller. It measured up to 10 dB energy-averaged reduction for tested recorded broadband noise in a mock-up room. This demonstrates that open-room control can work with carefully designed hardware, not that one phone and a Bluetooth amp can reproduce it.

For unpredictable broadband signals, the [ANC review](https://www.cambridge.org/core/journals/apsipa-transactions-on-signal-and-information-processing/article/recent-advances-on-active-noise-control-open-issues-and-innovative-applications/9E27156562A24026ECD6F6A49A54F53A) explains why a reference must arrive early enough relative to processing and the speaker path. Stable narrowband/periodic sounds are more predictable. Delays, acoustic feedback, motion, and changes to routes or room layout can upset a controller. Bluetooth latency and jitter depend on the actual devices and route; no numeric claim or failure verdict for the Redmi/MT-21 can be made without measuring it.

## Options worth testing

| Approach | Expected effect | Equipment | Important limitation |
| --- | --- | --- | --- |
| Reduce noise at source; close/seal gaps without blocking ventilation | Physically reduces some incoming sound | Room modifications | Different frequencies and sound paths need different treatments. |
| Well-fitting earplugs or headphones with their own built-in ANC | Reduces sound at the ear | Appropriate earplugs or ANC headset | Device-dependent; keep alarms audible. ANC alone is not necessarily certified hearing protection. |
| Manual pink/brown/white masking (current preview) | Adds sound to make some noises less noticeable | Phone and Bluetooth/wired speaker | Not cancellation; can raise total exposure. Benefits differ by listener. |
| Short mic scan, playback stopped, then user chooses masking sound | Describes relative spectrum; can suggest options | Phone microphone and existing speaker | Not ANC or calibrated SPL; band shape cannot uniquely identify a source. Do not automatically raise volume. |
| Fixed-tone local cancellation, phase/amplitude optimization | Potential reduction of one steady tone at one position | Phone, speaker, controlled repeatable tone source; separate measurement preferred | Exploratory only. Frequency/phase/room can change, Bluetooth delay/jitter may frustrate it, and sound may increase elsewhere. Not speech or traffic cancellation. |
| Low-latency feedforward/feedback ANC | Potential control for a carefully designed physical arrangement | Additional reference/error microphones and low-latency wired DSP, possibly multiple speakers | Engineering research; not a simple phone-only feature or guaranteed room-wide. |

A short mic scan should be optional, display a clear active-mic indicator, request permission only when needed, stop and release the microphone on completion/cancellation/error, analyze locally, store no raw audio by default, and never send mic audio directly to the speaker. The actual input and output routes must be shown; a preferred device is not necessarily the device actually routed. Android provides routing APIs ([AudioRecord](https://developer.android.com/reference/android/media/AudioRecord), [AudioRouting](https://developer.android.com/reference/android/media/AudioRouting)); device behaviour must be tested. [UNPROCESSED](https://developer.android.com/reference/android/media/MediaRecorder.AudioSource) is only unprocessed if the device supports it. Relative spectra are not calibrated dB SPL or identity detection.

The preview already has a stop timer and a low initial app level, but those are digital controls only: neither percentage nor compressor can guarantee safe acoustic level or amplifier power. Masking evidence for sleep is mixed and very low quality ([Riedy et al.](https://pubmed.ncbi.nlm.nih.gov/33007706/)); do not claim a sleep treatment.

## Proposed staged tests

### 0. Safety and preparation

- Start with phone and amplifier volumes low. Keep a physical stop/power control available. Stop immediately for discomfort, squealing, distortion, overheating, rattling or an unexpected increase. Do not wear headphones for an experimental feedback/cancellation test and do not attempt unattended or overnight tests. Keep alarms and important sounds audible.
- No claimed "safe" subwoofer knob position, digital cap or nominal wattage is sufficient. Actual SPL and speaker loading are unknown. Never treat these tests as hearing protection.
- Record room, positions, route, model, noise source, settings, time, and test observations; do not publish private recordings. If noise is excessive or the source is unpredictable, stop rather than attempt to overcome it with more sound.

### 1. Baseline and passive comparison — possible now

Use a consistent listening position. Compare the actual disturbance without app sound, with a window/door closed or gaps safely sealed, and with suitable earplugs/ANC headphones if available. Keep ventilation and safety needs intact. Describe type, source and duration. No quantitative test has yet been run. If testing actual changing traffic or speech, repeat comparable periods; a natural sound can change on its own.

### 2. Manual masking — possible with the existing debug preview

Connect the preferred output, verify it, and listen at low volume. Compare sound off, pink, brown and white, choosing the lowest comfortable level. Repeat the same listening position and source in an A–B–A order. Record **subjective disturbance and comfort**, plus whether alarms remain audible. Masking increases added sound, so subjective improvement does **not** prove physical noise reduction. Try the timer, interruption, screen-off and route-disconnect behaviours on the actual device; none has been verified on the owner's phone.

### 3. Optional mic-only diagnostic — implemented; physical testing needed

With playback stopped and permission explicitly granted, take a brief sample and display an uncalibrated relative spectrum and stability estimate. Release mic immediately; no raw audio saved or sent. Compare repeated scans and check that the capture route is the phone mic. A prominent, stable narrow band might justify further investigation; a peak is not proof of a specific source. The Android microphone's gain and processing may vary and cannot establish SPL, exposure or speaker power. Do not turn up sound based on its readings.

### 4. Measure route and timing — requires a separately designed test build

Check actual input/output devices, sample rates and route changes; collect multiple short timing measurements at low volume for phone speaker, Bluetooth amplifier, and a compatible wired path **only if one is actually available**. An acoustic loopback estimate includes speaker-to-mic propagation, device processing and detection uncertainty; it is not the electrical latency alone. Record variation and dropouts, not just a single figure. Never assume a USB-C adapter, headphone jack, Bluetooth mic profile, low-latency mode, or particular measured value. Android says timing varies by device/build and recommends measurement ([Android audio latency](https://developer.android.com/ndk/guides/audio/audio-latency)). Bluetooth output is a valid comparison, not proof of feasibility or infeasibility by itself.

### 5. Offline simulation before real anti-sound

Build a deterministic simulation of stationary tones, random noise, variable delay/jitter and room paths. Verify that a phase search can improve a stationary tone at the intended measurement point, that changing phase/delay can increase it, and that it fails safely on a changing sound. These are algorithm tests, **not** evidence of real-world cancellation. Separate app build and safety review are needed before acoustic testing.

### 6. Restricted fixed-tone experiment — only after the preceding checks

Only if the user chooses it and the implementation has explicit stop, short timeout, conservative amplitude bounds, route-change/error handling and no automatic escalation. Use a controlled steady test tone from a second source, not an important alarm, not a live microphone fed directly to a loudspeaker, and not headphones. Test one frequency and one position first with the phone speaker or wired path if available; Bluetooth is a separate later condition. Check phase stability and speaker response; stop if unstable. A search may temporarily make sound louder, and the controller may optimize at the phone mic, not the listener's ears. No automatic frequency sweeps, unattended operation or promises of speaker/hearing protection. Seek experienced acoustics support and calibrated measurement if conditions are uncertain.

Use a separate calibrated sound-level meter or calibrated external microphone at the listening position if possible. Measure comparable time windows with source ON/controller OFF, ON/controller ON, then OFF again, plus source OFF to characterize background; keep geometry and source level fixed. Repeat at a few nearby positions to check whether improvement is localized or worsens elsewhere. For a steady tone compare the same frequency band, report baseline, controlled value and uncertainty, not only overall dBA or app display. Meter/mic placement and finite background limit the possible measurable reduction. If using the uncalibrated phone alone, report a **relative indicative reading** only and do not infer SPL or hearing safety; varying automatic gain makes even the difference unreliable. [NIOSH's SLM app](https://www.cdc.gov/niosh/noise/about/app.html) is iOS-only and does not validate Android hardware. Objective test success means repeatable reduction in the target band at the independently measured listening point, without worsening at nearby checks; otherwise mark inconclusive or failure, not success.

## Decisions and unknowns

The opt-in scan is implemented in the preview; route diagnostics and an offline cancellation simulator remain future work. Physical testing requires owner participation. Open questions: the primary unwanted sound (steady hum, bass/traffic, speech/TV or other); whether another phone can provide a controlled test tone; whether wired audio output is available; and what meter, if any, can be used independently. No release or extra permissions should be added silently.
