# NoiseMasker — experimental Android preview

A manually controlled, offline broadband sound masker for a phone or Android's selected media output (wired or Bluetooth speakers/headphones). It adds sound; it is **not active noise cancellation or soundproofing**, and it cannot ensure sleep, privacy, hearing protection, or speaker protection. An optional, explicitly started five-second foreground microphone scan shows approximate relative frequency bands. The scan does not run during masking, save audio or use the internet. There is no automatic volume adjustment, SPL meter, source recognition, amplifier presets, or automatic restart.

Start with the phone and any amplifier volumes low; use the lowest comfortable level, stop if uncomfortable or distorted, and keep alarms and important sounds audible. Digital level and knob position do not indicate SPL or speaker watts. Long exposures, high bass, clipping and excessive sound can damage hearing/equipment. A calibrated meter and appropriate equipment expertise are needed to assess real exposure and power. The output and behaviour may differ by device, connected speaker and OS. The app stops on audio-focus loss and Android's `AUDIO_BECOMING_NOISY` route warning, but not every route change reliably sends that warning. Check output after connecting or disconnecting devices. Screen-off playback and timer are subject to Android/OEM restrictions, and must be tested on each device.

Pink, brown and white are approximate digitally synthesized colors, not calibrated spectra. The pink filter uses Paul Kellet's well-known approximate filter coefficients; brown is a leaky integrator. The default app level is 10%, default timer 30 minutes. Stop/restart to change the timer. The scan requires microphone permission, checks for the built-in microphone route, ends on timeout or when the app is backgrounded, and does not start playback. It is not a sound meter or noise cancellation; other sound sources may affect the results. Android 13+ notification permission is optional but recommended so the Stop notification is visible. No autoplay at boot or process recreation.

## Build / evidence

`gradle :noisemasker:testDebugUnitTest :noisemasker:assembleDebug` with the root build (Android SDK 36, JDK 17, Gradle 8.14.3). The CI workflow builds a **debug-signed preview**, checks permissions, and runs a basic Android 15 emulator start/screen-off/stop smoke and microphone-scan UI check. See the workflow run for actual outcomes. This is not a release-signed APK and is not published. Emulator smoke does not establish audible output, real Bluetooth/wired routing, timing accuracy, hearing safety, power levels, or physical-phone reliability. User phone testing and separate publication approval remain necessary.

## Research and source review

See [review.md](review.md). The provided Drive screenshots and Android ZIP stay private and are not included in this repository.

## Controlled test-tone source

The optional test screen generates a 500 Hz test tone for up to 15 seconds, with a low digital amplitude and stop button; it stops when leaving the screen or on an audio interruption. Use on a separate phone's built-in speaker; disconnect headphones and Bluetooth audio and set system volume low first. A digital limit is not a calibrated SPL or speaker protection. The app requests and checks the built-in output route but device routing behaviour still needs physical testing. This is a test signal, not an opposite sound or ANC. The user's Redmi scan and Oppo source must be tested in a real room; no cancellation has been implemented.
