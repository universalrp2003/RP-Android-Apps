### What's new in 1.1.21

- **Optional downloadable Tamil + English offline voices (sherpa-onnx):** SMS Guard can now use a downloaded on-device neural TTS voice instead of the phone's built-in robo voice. Choose **System TTS (default)** or **Downloaded voice** in Controls.
- **Curated voice packs (download once, works offline):** Tamil Valluvar (medium), English Amy (low/fast), English Lessac (medium, recommended), English Ryan (medium, male), English LibriTTS-R (medium, multi-speaker), English Kokoro INT8 (high quality).
- **Privacy unchanged:** SMS text is never uploaded. Only the selected voice model file is downloaded once; speech is generated on-device. If a downloaded voice is missing, SMS Guard falls back to the system voice.
- **Fix:** official domains such as `uidai.gov.in` are no longer falsely reported as “Suspicious dead or unregistered domain” when DNS resolution is temporarily unavailable; unresolved DNS is now treated as “not verified yet” instead of an unsafe false positive.
